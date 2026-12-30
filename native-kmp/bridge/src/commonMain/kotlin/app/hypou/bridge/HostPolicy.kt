package app.hypou.bridge

import app.hypou.shared.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Host configuration is developer-provisioned, never accepted from a deep link.
 * No default endpoint or embedded key; legacy/secret keys explicitly unsupported.
 * This is local configuration validation, not server authorization (RLS remains authoritative).
 */
class StagingConfig(origin: String, val publishableKey: String) {
    val origin = origin.removeSuffix("/").lowercase()
    init {
        require(this.origin.matches(Regex("""https://[a-z0-9]([a-z0-9.-]*[a-z0-9])?""")) &&
            this.origin.substringAfter("://").split(".").all { it.isNotEmpty() && it.length<=63 && !it.startsWith("-") && !it.endsWith("-") })
        require(publishableKey.matches(Regex("sb_publishable_[A-Za-z0-9_-]{8,256}")))
    }
}

internal fun validOwner(value: String) = Regex("[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}").matches(value)
class InactiveSession : Exception("A sessão mudou. Entre novamente.")
/** Implement using one identity-checked read of the account session; never UI-supplied tokens. */
fun interface CredentialSource { suspend fun tokenFor(owner: String): String? }

class MemberLease internal constructor(val owner: String) // equality is by object identity, never merely owner ID
class SessionGate {
    private val lock = Mutex()
    // One authoritative identity reference: every existing write is still
    // under lock. A read-only IO witness can observe exact retirement without
    // taking a token, blocking on Main, or introducing a second state source.
    private val activeWitness=MutableStateFlow<MemberLease?>(null)
    private var active:MemberLease?
        get()=activeWitness.value
        set(value){activeWitness.value=value}
    internal fun witnessesCurrent(lease:MemberLease):Boolean=activeWitness.value===lease
    private val invalidations=MutableStateFlow(0L)
    internal val changes=invalidations.asStateFlow()
    private var revision=Any()
    class Check internal constructor(internal val revision:Any)
    suspend fun beginCheck()=lock.withLock { Check(revision) }
    suspend fun bindIfCurrent(check:Check, owner:String):MemberLease?=lock.withLock {
        require(validOwner(owner))
        if (check.revision !== revision) return@withLock null
        val canonical=owner.lowercase()
        if (active?.owner != canonical) { revision=Any(); active=MemberLease(canonical) }
        active
    }
    suspend fun bindVerified(owner: String?): MemberLease? = lock.withLock {
        require(owner == null || validOwner(owner))
        val canonical=owner?.lowercase()
        if (active?.owner != canonical) { revision=Any(); active=canonical?.let(::MemberLease) }
        active
    }
    suspend fun invalidateIfUnchanged(check:Check) = lock.withLock {
        if (check.revision===revision) { revision=Any();active=null;invalidations.value+=1 }
    }
    suspend fun invalidate() = lock.withLock { revision=Any();active=null; invalidations.value+=1; Unit }
    internal suspend fun retire(lease:MemberLease):Boolean=lock.withLock {
        if(active!==lease) return@withLock false
        revision=Any();active=null;true
    }
    suspend fun isCurrent(lease:MemberLease) = lock.withLock { active===lease }
    suspend fun requireCurrent(lease:MemberLease) { if (!isCurrent(lease)) throw InactiveSession() }
    fun tokenSource(lease:MemberLease, source:CredentialSource) = AccessTokenProvider {
        requireCurrent(lease)
        val value=source.tokenFor(lease.owner)
        requireCurrent(lease)
        if (value.isNullOrBlank()) throw InactiveSession()
        value
    }
    fun guardTransport(lease:MemberLease, delegate:ApiTransport) = ApiTransport { request ->
        requireCurrent(lease)
        if(request.headers.any{(k,v)->k.equals("Prefer",ignoreCase=true)&&v=="count=exact"})
            require(isExactMatchCountForOwner(request,lease.owner)){"Conta inválida."}
        if(request.path==listOf("rest","v1","rpc","my_unread_count"))
            require(request==navigationUnreadCountRequest()){"Leitura inválida."}
        val response=delegate.execute(request)
        requireCurrent(lease)
        response
    }
}

internal object PublicExplorePolicy {
    private const val card="id,user_id,name,description,category,condition,location,market_value,item_images!inner(position,image_url,focal_x,focal_y,focal_scale),item_videos(video_url,thumbnail_url)"
    private val itemKeys=setOf("select","status","available_quantity","id","user_id","category","condition","and","or","order","limit","offset")
    fun permits(r:ApiRequest):Boolean {
        if(r.authenticated || r.method!="GET" || r.body!=null || r.headers.isNotEmpty() || r.path.size!=3 ||
           r.path.take(2)!=listOf("rest","v1")) return false
        val q=r.query
        return when(r.path.last()) {
          "public_profiles" -> q.keys==setOf("select","user_id","limit") && q["select"]=="user_id" && q["limit"]=="1" &&
            q["user_id"]?.let { it.startsWith("eq.") && validOwner(it.removePrefix("eq.")) }==true
          "items" -> q["status"]=="eq.active" && q["available_quantity"]=="gt.0" && q.keys.all{it in itemKeys} &&
            q["select"] in setOf(card,"id,item_images!inner(id)")
          else -> false
        }
    }
}
class ProposalTarget private constructor(val listingID:String,val sellerID:String) {
    companion object {
        fun checked(listing:String,seller:String,viewer:String):ProposalTarget? {
            if(!validOwner(listing)||!validOwner(seller)||!validOwner(viewer)||seller.equals(viewer,true))return null
            return ProposalTarget(listing.lowercase(),seller.lowercase())
        }
    }
}

/** Native UI hints can close screens or request verification, not grant membership.
 * The only issuing authority remains HostGraph.refresh after a fresh profile read. */
object HostAdmission {
    fun dropMember(currentOwner:String?, reportedOwner:String?):Boolean =
        currentOwner != null && (reportedOwner == null || !currentOwner.equals(reportedOwner,true))
    fun shouldRefresh(previousOwner:String?, reportedOwner:String?, previousPage:String, page:String, failed:Boolean):Boolean =
        !previousOwner.equals(reportedOwner,ignoreCase=true) ||
            (reportedOwner != null && validOwner(reportedOwner) && !failed && previousPage=="INTERESTS" && page=="HOME")
}
