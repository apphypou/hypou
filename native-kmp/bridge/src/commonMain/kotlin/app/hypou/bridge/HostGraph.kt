package app.hypou.bridge

import app.hypou.account.*
import app.hypou.explore.*
import app.hypou.shared.*
import app.hypou.market.*
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.collect

/** Injection seam: separate request-start leases and resources for each identity. A user ID reported by the
 * UI is only a refresh hint; membership always comes from the verified AccountService plus onboarded profile. */
class HostGraph private constructor(
    val config: StagingConfig, val account: AccountService, val gate: SessionGate,
    private val credentials: CredentialSource, private val reader: (AccessTokenProvider?) -> ClientSlot,
    private val closeGraph: () -> Unit
) {
    val accountController = AccountController(account)
    val accountBridge = AccountBridge(accountController)
    fun observeInvalidation(callback:()->Unit):HostObservation {
        val job=CoroutineScope(Dispatchers.Main.immediate + SupervisorJob()).launch(start=CoroutineStart.UNDISPATCHED) { gate.changes.drop(1).collect { callback() } }
        return HostObservation { job.cancel() }
    }
    @Throws(Exception::class)
    suspend fun refresh(refreshHint:String?): HostMember? {
        val check=gate.beginCheck()
        val verified=account.restore()
        val owner=verified?.userId?.lowercase()
        if (refreshHint != null && refreshHint.lowercase() != owner) { gate.invalidate(); return null }
        if (owner == null) { gate.invalidate(); return null }
        val profile=account.profile()
        if (profile?.onboarded!=true || profile.userId.lowercase()!=owner) { gate.invalidate(); return null }
        val lease=gate.bindIfCurrent(check,owner) ?: return null
        val provider=gate.tokenSource(lease,credentials)
        val slot=reader(provider)
        return HostMember(lease, provider, gate.guardTransport(lease,slot.api),slot.close,config)
    }
    suspend fun invalidate() { gate.invalidate() }
    suspend fun close() { gate.invalidate(); closeGraph() }
    companion object {
        /** Independent engines for Account and JSON feature requests; owned by the caller. */
        @Throws(IllegalArgumentException::class)
        fun create(config:StagingConfig, engine:HttpClientEngine, vault:AccountVault, lifecycle:AccountLifecycle,
                   bindCredentials:(AccountService)->CredentialSource):HostGraph {
            val gate=SessionGate()
            val scoped=object:AccountLifecycle by lifecycle {
                override suspend fun clearPrivateData(previousUserId:String?) {
                    gate.invalidate()
                    lifecycle.clearPrivateData(previousUserId)
                }
            }
            val auth=AccountHttp(engine,config.origin,config.publishableKey)
            val service=AccountService(auth,vault,scoped)
            return HostGraph(config,service,gate,bindCredentials(service),{ provider ->
                val http=KtorApiTransport(config.origin,config.publishableKey,provider,engine)
                ClientSlot(http,http::close)
            },auth::close)
        }
        fun injected(config:StagingConfig, account:AccountService, gate:SessionGate,
                     credentials:CredentialSource, reader:(AccessTokenProvider?) -> ClientSlot):HostGraph =
            HostGraph(config,account,gate,credentials,reader,{})
    }
}
class HostObservation internal constructor(private val stop:() -> Unit) { fun cancel()=stop() }
class ClientSlot(val api:ApiTransport,val close:()->Unit)
class HostMember internal constructor(private val lease:MemberLease, private val credentials:AccessTokenProvider,
    val api:ApiTransport, private val release:()->Unit, val config:StagingConfig) {
    val userID=lease.owner
    /** Private scope for the feed, killed on identity change or disappearing signed-in host. */
    private val scope=CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val explore=ExploreController(ExploreReadPort(api,userID,scope,listOf(config.origin)))
    private val closed=kotlinx.coroutines.flow.MutableStateFlow(false)
    @Throws(InactiveSession::class,CancellationException::class)
    suspend fun accessToken():String {
        if (closed.value) throw InactiveSession()
        val t=credentials.accessToken() ?: throw InactiveSession()
        if (closed.value) throw InactiveSession()
        return t
    }
    /** Access only through verified services. Login screen never handles tokens. */
    fun scopedTokens():AccessTokenProvider = AccessTokenProvider { accessToken() }
    fun close() {
        if (closed.compareAndSet(false,true)) { explore.detach(); scope.cancel(); release() }
    }
}
