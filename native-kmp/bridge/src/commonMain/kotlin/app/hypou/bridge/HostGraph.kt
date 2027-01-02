package app.hypou.bridge

import app.hypou.account.*
import app.hypou.explore.*
import app.hypou.shared.*
import app.hypou.market.*
import app.hypou.comms.CallSignaling
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.collect

/** Injection seam: separate request-start leases and resources for each identity. A user ID reported by the
 * UI is only a refresh hint; membership always comes from the verified AccountService plus onboarded profile. */
class HostGraph private constructor(
    val config: StagingConfig, val account: AccountService, val gate: SessionGate,
    private val credentials: CredentialSource, private val reader: (AccessTokenProvider?) -> ClientSlot,
    private val closeGraph: () -> Unit,
    private val makeSettings: ((AccountPreferences)->SettingsBridge)? = null
) {
    val accountController = AccountController(account)
    val accountBridge = AccountBridge(accountController)
    /** Shares the same verified account/wire; no settings are fabricated for an injected graph. */
    fun settings(preferences:AccountPreferences):SettingsBridge? = makeSettings?.invoke(preferences)
    /** Configure only before presenting auth UI and only upon explicit staging opt-in. */
    @Throws(Exception::class)
    suspend fun enablePreviewLinks(pending:AccountVault, factory:AccountPKCEFactory) {
        account.configureEmailLinks(AccountEmailLinks(pending, factory))
    }
    /** Guest services never acquire an account credential. Includes only reads known to the feed. */
    fun guest():GuestExplore {
        val slot=reader(null)
        val api=ApiTransport { request ->
            require(PublicExplorePolicy.permits(request))
            slot.api.execute(request)
        }
        return GuestExplore(api,config.origin,slot.close)
    }
    fun observeInvalidation(callback:()->Unit):HostObservation {
        val job=CoroutineScope(Dispatchers.Main.immediate + SupervisorJob()).launch(start=CoroutineStart.UNDISPATCHED) { gate.changes.drop(1).collect { callback() } }
        return HostObservation { job.cancel() }
    }
    @Throws(Exception::class)
    suspend fun refresh(refreshHint:String?): HostMember? {
        val check=gate.beginCheck()
        val verified=account.restore()
        val owner=verified?.userId?.lowercase()
        if (refreshHint != null && refreshHint.lowercase() != owner) { gate.invalidateIfUnchanged(check); return null }
        if (owner == null) { gate.invalidateIfUnchanged(check); return null }
        val profile=try { account.profile() } catch(e:CancellationException) {throw e} catch(e:Exception) {
            // A foreign/malformed/failed response cannot leave a previously granted lease usable.
            gate.invalidateIfUnchanged(check);throw e
        }
        if (profile?.onboarded!=true || profile.userId.lowercase()!=owner) { gate.invalidateIfUnchanged(check); return null }
        val lease=gate.bindIfCurrent(check,owner) ?: return null
        val provider=gate.tokenSource(lease,credentials)
        val slot=reader(provider)
        return HostMember(lease, provider, gate.guardTransport(lease,slot.api),slot.close,config,
            localCredential={bearer->
                gate.isCurrent(lease) && account.matchesLocalCredential(owner,bearer) && gate.isCurrent(lease)
            })
    }
    @Throws(Exception::class)
    suspend fun retireAfterConfirmedBlock(member:HostMember,peerID:String):Boolean =
        validOwner(peerID) && !member.userID.equals(peerID,true) && gate.retire(member.lease)
    /** Exact member admission for Android's public avatar image boundary.
     * No network, token lookup, account mutation or provider action. */
    fun isCurrentAvatarReadMember(member:HostMember,expectedOwner:String):Boolean =
        witnessesCurrentMember(member,expectedOwner)
    /** Synchronous exact member witness for the optional read-only incoming-call alert.
     * No token acquisition, network, account mutation or media/provider action. */
    fun isCurrentCallReadMember(member:HostMember,expectedOwner:String):Boolean =
        witnessesCurrentMember(member,expectedOwner)
    /** Exact synchronous member witness for committing a navigation badge read. */
    fun isCurrentNavigationReadMember(member:HostMember,expectedOwner:String):Boolean =
        witnessesCurrentMember(member,expectedOwner)
    private fun witnessesCurrentMember(member:HostMember,expectedOwner:String):Boolean =
        expectedOwner==member.userID && member.isOpenForAvatarRead() &&
            gate.witnessesCurrent(member.lease) && member.isOpenForAvatarRead()
    suspend fun invalidate() { gate.invalidate() }
    suspend fun close() { gate.invalidate(); closeGraph() }
    companion object {
        /** Independent engines for Account and JSON feature requests; owned by the caller. */
        @Throws(IllegalArgumentException::class)
        fun create(config:StagingConfig, engine:HttpClientEngine, vault:AccountVault, lifecycle:AccountLifecycle,
                   bindCredentials:(AccountService)->CredentialSource):HostGraph =
            createConfigured(config,engine,vault,lifecycle,null,false,bindCredentials)
        internal fun createConfigured(config:StagingConfig, engine:HttpClientEngine, vault:AccountVault, lifecycle:AccountLifecycle,
                                      androidPushJournal:AccountVault?, allowAndroidRegistration:Boolean,
                                      bindCredentials:(AccountService)->CredentialSource):HostGraph {
            val gate=SessionGate()
            val scoped=object:AccountLifecycle by lifecycle {
                override suspend fun clearPrivateData(previousUserId:String?) {
                    gate.invalidate()
                    lifecycle.clearPrivateData(previousUserId)
                }
            }
            val auth=AccountHttp(engine,config.origin,config.publishableKey)
            val service=if(androidPushJournal==null)AccountService(auth,vault,scoped)
                else AccountService(auth,vault,scoped,androidPushJournal,allowAndroidRegistration)
            return HostGraph(config,service,gate,bindCredentials(service),{ provider ->
                val http=KtorApiTransport(config.origin,config.publishableKey,provider,engine)
                ClientSlot(http,http::close)
            },auth::close,{ prefs -> SettingsBridge(AccountSettings(service,auth,prefs,auth)) })
        }
        fun injected(config:StagingConfig, account:AccountService, gate:SessionGate,
                     credentials:CredentialSource, reader:(AccessTokenProvider?) -> ClientSlot):HostGraph =
            HostGraph(config,account,gate,credentials,reader,{})
    }
}
class GuestExplore internal constructor(api:ApiTransport,origin:String,private val release:()->Unit) {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    val controller=ExploreController(ExploreReadPort(api,null,scope,listOf(origin)))
    private val closed=kotlinx.coroutines.flow.MutableStateFlow(false)
    fun close(){ if(closed.compareAndSet(false,true)){controller.disposeSession();scope.cancel();release()} }
}
class HostObservation internal constructor(private val stop:() -> Unit) { fun cancel()=stop() }
class ClientSlot(val api:ApiTransport,val close:()->Unit)
class HostMember internal constructor(internal val lease:MemberLease, private val credentials:AccessTokenProvider,
    transport:ApiTransport, private val release:()->Unit, val config:StagingConfig,
    private val localCredential:(suspend (String)->Boolean)?=null) {
    val userID=lease.owner
    /** Private scope for the feed, killed on identity change or disappearing signed-in host. */
    private val scope=CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val closed=kotlinx.coroutines.flow.MutableStateFlow(false)
    val api=ApiTransport { request ->
        if (closed.value) throw InactiveSession()
        val response=transport.execute(request)
        if (closed.value) throw InactiveSession()
        response
    }
    private val exploreRead=ExploreReadPort(api,userID,scope,listOf(config.origin))
    val explore=ExploreController(exploreRead)
    /** Profile uses the same guarded catalog without replacing Explore's observer or mutating bookmarks. */
    @Throws(Exception::class)
    suspend fun profileSavedCatalog(expectedOwner:String):List<ExploreAd>{
        if(closed.value || expectedOwner.lowercase()!=userID.lowercase())throw InactiveSession()
        val rows=exploreRead.readSavedCatalog(expectedOwner)
        if(closed.value)throw InactiveSession()
        return rows
    }
    internal fun isOpenForAvatarRead():Boolean=!closed.value
    val profileStats=ProfileStatsReader(userID,api)
    val navigationBadges=NavigationBadgeReader(userID,api)
    @Throws(Exception::class)
    suspend fun accessToken():String {
        if (closed.value) throw InactiveSession()
        val t=credentials.accessToken() ?: throw InactiveSession()
        if (closed.value) throw InactiveSession()
        return t
    }
    /** Exact already-held attachment credential, without token acquisition or
     * network I/O. Verify this particular member before and after the host gate. */
    suspend fun matchesLocalCredential(expectedOwner:String,expectedBearer:String):Boolean {
        if(closed.value || expectedOwner!=userID || expectedBearer.isBlank())return false
        return localCredential?.invoke(expectedBearer)==true && !closed.value
    }
    /** Native media uses this same lease; Swift receives no API credentials from this operation. */
    @Throws(Exception::class)
    suspend fun requireCallMember(expectedOwner:String) {
        if(expectedOwner.lowercase()!=userID)throw InactiveSession()
        accessToken()
    }
    /** A trusted staging-only DNS host, separately provisioned from the account backend.
     * Creates no server call; the only write is later via an explicit user action in CallSignaling. */
    @Throws(Exception::class)
    fun voiceCallSignaling(expectedOwner:String, liveKitHost:String):CallSignaling {
        require(expectedOwner.lowercase()==userID && !closed.value)
        require(config.origin.removePrefix("https://")!=liveKitHost)
        val check:suspend ()->Unit={requireCallMember(expectedOwner)}
        return CallSignaling(userID,api,voiceOrigin(liveKitHost),check,{verifiedCallTerms(userID,api)})
    }
    /** Access only through verified services. Login screen never handles tokens. */
    fun proposalFor(ad:ExploreAd):ProposalTarget? = if(closed.value) null else ProposalTarget.checked(ad.id,ad.sellerId,userID)
    fun scopedTokens():AccessTokenProvider = AccessTokenProvider { accessToken() }
    fun close() {
        if (closed.compareAndSet(false,true)) { explore.disposeSession(); scope.cancel(); release() }
    }
}
