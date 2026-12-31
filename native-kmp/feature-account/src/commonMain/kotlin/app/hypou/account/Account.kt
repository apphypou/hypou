package app.hypou.account

import app.hypou.shared.AccessTokenProvider
import io.ktor.http.encodedPath
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*

/** Paths are relative to the configured, trusted Supabase origin. Transport MUST reject redirects.
 * Caller supplies only the project's public publishable key, never service_role or a secret key.
 * Do not log request bodies, token headers, storage, or backend responses. */
class AccountRequest(val method: String, val path: String, val query: Map<String,String>, val payload: String?,
                     val bearer: String?, val prefer: String? = null)
class AccountReply(val status: Int, val json: String)
interface AccountWire { suspend fun send(request: AccountRequest): AccountReply }
/** Keychain / Keystore protected storage, partitioned by project/environment, never preferences in clear text. */
interface AccountVault {
    @Throws(Exception::class) fun load(): String?
    @Throws(Exception::class) fun store(session: String?)
}
/** Nonthrowing platform callbacks avoid Objective-C throwing/nullable-return ambiguity. */
class AccountVaultReadResult(val available:Boolean,val session:String?)
interface AccountVaultCallbacks {
    fun readSession():AccountVaultReadResult
    fun writeSession(session:String?):Boolean
}
class AccountVaultFromCallbacks(private val callbacks:AccountVaultCallbacks):AccountVault {
    override fun load():String? {
        val result=callbacks.readSession()
        if(!result.available)fail(AccountIssue.UNAVAILABLE)
        return result.session
    }
    override fun store(session:String?){if(!callbacks.writeSession(session))fail(AccountIssue.UNAVAILABLE)}
}
interface AccountLifecycle {
    fun nowEpochSeconds(): Long
    suspend fun clearPrivateData(previousUserId: String?)
    suspend fun devicePushToken(): String?
    suspend fun forgetDevicePushToken()
}
enum class AccountIssue { INVALID_EMAIL, INVALID_CODE, INVALID_PASSWORD, TERMS, INVALID_NAME, INVALID_INTERESTS, UNAUTHORIZED, CONFIRM_EMAIL, DUPLICATE, INVALID_CREDENTIALS, SAME_PASSWORD, RATE_LIMIT, UNAVAILABLE, UNCONFIRMED_WRITE, NEED_APPLE }
class AccountProblem(val issue: AccountIssue) : Exception(issue.name)
internal fun fail(issue: AccountIssue): Nothing = throw AccountProblem(issue)
class PublicAccount(val userId: String, val email: String?, val appleLinked: Boolean)
class AccountProfile(val userId: String, val name: String, val location: String, val bio: String, val onboarded: Boolean)
enum class CodePurpose(val wire: String) { SIGNUP("signup"), RECOVERY("recovery") }
enum class SocialProvider(val wire: String) { APPLE("apple"), GOOGLE("google") }
object AccountRules {
    val interests = listOf("Celulares","Carros & Motos","Moda","Itens de Casa","Imóveis","Videogames","Eletrônicos","Esportes","Livros","Instrumentos","Ferramentas","Outros")
    fun email(value: String): String = value.trim().also { if (!Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""").matches(it)) fail(AccountIssue.INVALID_EMAIL) }
    fun password(value: String) { if (value.length < 12 || value.none { it in 'a'..'z' || it in 'A'..'Z' } || value.none { it in '0'..'9' }) fail(AccountIssue.INVALID_PASSWORD) }
    fun code(value: String) { if (value.length != 6 || value.any { it !in '0'..'9' }) fail(AccountIssue.INVALID_CODE) }
}
private fun obj(vararg fields: Pair<String,String>) = buildJsonObject { fields.forEach { put(it.first,it.second) } }
private fun JsonObject.str(k:String) = (get(k) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content
private fun parsed(s: String): JsonObject = runCatching { Json.parseToJsonElement(s).jsonObject }.getOrElse { fail(AccountIssue.UNCONFIRMED_WRITE) }
internal val userID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
private class Session(val wire: String, val account: PublicAccount, val access: String, val refresh: String, val expires: Long, val knownIdentities: Boolean)
private fun decode(raw: String): Session {
    val j = parsed(raw); val u = j["user"] as? JsonObject ?: fail(AccountIssue.UNCONFIRMED_WRITE)
    val id = u.str("id")?.takeIf { userID.matches(it) } ?: fail(AccountIssue.UNCONFIRMED_WRITE)
    val ids = u["identities"] as? JsonArray
    // Persist only the Supabase session and the identity fields this module consumes.
    // Never retain a provider_token/provider_refresh_token (including in future response additions).
    val minimal=buildJsonObject {
        for(k in listOf("access_token","refresh_token","expires_at")) j[k]?.let { put(k,it) }
        put("user",buildJsonObject {
            put("id",id);u.str("email")?.let { put("email",it) }
            ids?.let { items -> put("identities",buildJsonArray {
                items.forEach { entry -> (entry as? JsonObject)?.str("provider")?.let { add(buildJsonObject { put("provider",it) }) } }
            }) }
        })
    }
    return Session(minimal.toString(),PublicAccount(id,u.str("email"),ids?.any { (it as? JsonObject)?.str("provider") == "apple" } == true),
        j.str("access_token")?.takeIf(String::isNotEmpty) ?: fail(AccountIssue.UNCONFIRMED_WRITE),
        j.str("refresh_token")?.takeIf(String::isNotEmpty) ?: fail(AccountIssue.UNCONFIRMED_WRITE),
        j.str("expires_at")?.toLongOrNull() ?: fail(AccountIssue.UNCONFIRMED_WRITE), ids != null)
}

/** Final Android-only UI choice; legacy/iOS onboardFor remains unchanged. */
enum class AndroidOnboardingChoice { EXPLORE, FIRST_LISTING }
/** No credential or private profile data crosses the Android host route. */
class AndroidOnboardingCompletion internal constructor(val owner:String,val choice:AndroidOnboardingChoice)
internal class AndroidOnboardingPreparation internal constructor(val owner:String,val categories:List<String>)

/** Serializes every identity operation, including slow network responses crossing logout or a change of account.
 * A recovery OTP is never exposed to other features before a password change returns an owner-matching receipt. */
class AccountService(private val wire: AccountWire, private val vault: AccountVault, private val life: AccountLifecycle) : AccessTokenProvider {
    private val mutex = Mutex()
    private class AndroidOnboardingPending(val receipt:AndroidOnboardingPreparation,val session:String,
        var choice:AndroidOnboardingChoice?=null,var dispatched:Boolean=false)
    private var androidOnboardingPending:AndroidOnboardingPending?=null
    // A category replacement whose acknowledgement/readback is uncertain is
    // held before any dispatch. No later tap may replay or change that request.
    private class AndroidOnboardingCategoryAttempt(val owner:String,val session:String,val categories:List<String>)
    private var androidOnboardingCategoryAttempt:AndroidOnboardingCategoryAttempt?=null
    // A native edit with uncertain acknowledgement keeps its exact immutable
    // intent until same-intent readback or an explicit identity installation.
    private enum class AndroidProfileMutationMode { EDIT, ONBOARDING_EXISTING, ONBOARDING_NEW }
    private class AndroidProfileEditAttempt(val owner:String,val session:String,val name:String,
        val bio:String,val location:String,val changed:Boolean,val region:AndroidApproximateRegion?,
        val mode:AndroidProfileMutationMode)
    private var androidProfileEditAttempt:AndroidProfileEditAttempt?=null
    private enum class AndroidAvatarPhase { UPLOAD_DISPATCHED, UPLOAD_CONFIRMED, PROFILE_PATCH_DISPATCHED }
    private class AndroidAvatarAttempt(val owner:String,val session:String,val objectId:String,val selection:Any,
        val established:Boolean,val url:String,var phase:AndroidAvatarPhase)
    private var androidAvatarAttempt:AndroidAvatarAttempt?=null
    private class AndroidInitialProfileProof(val profile:AccountProfile,val raw:String)
    private var androidInitialProfileProof:AndroidInitialProfileProof?=null
    // Object IDs only, never image bytes, URI or provider metadata. A single
    // Android identity cannot dispatch the same storage object twice.
    private val androidAvatarUsedIds=mutableSetOf<String>()

    // A distinct per-project Keychain slot, installed by the staging host before auth UI.
    private var pushVault: AccountVault? = null
    @Throws(Exception::class)
    suspend fun configurePushJournal(journal:AccountVault) = mutex.withLock {
        require((pushVault == null || pushVault === journal) && journal !== androidPushVault)
        pushVault=journal
    }
    private fun checkedPushRecord():Pair<String,String>? {
        val raw=pushVault?.load() ?: return null
        val parts=raw.split(':',limit=2)
        if(parts.size!=2 || !userID.matches(parts[0]) || !validPushHex(parts[1]))
            fail(AccountIssue.UNCONFIRMED_WRITE)
        return parts[0] to parts[1]
    }
    private fun validPushHex(value:String)=value.length in 2..256 && value.length%2==0 &&
        value.all { it in '0'..'9' || it in 'a'..'f' }
    // Supabase types declare both existing RPCs void: accept only a normal empty/null receipt.
    private fun requireVoidPushReceipt(raw:String) {
        if(raw.trim() !in setOf("","null"))fail(AccountIssue.UNCONFIRMED_WRITE)
    }
    private suspend fun removePush(s:Session) {
        val record=checkedPushRecord() ?: return
        if(record.first!=s.account.userId) return // never unregister another owner's device
        requireVoidPushReceipt(call("POST","rest/v1/rpc/unregister_device_token",obj("p_token" to record.second),s.access))
        guardedRequest(s.access){pushVault!!.store(null)}
    }
    @Throws(Exception::class)
    suspend fun disableNativePush(expectedOwner:String) = mutex.withLock {removePush(active(expectedOwner))}
    @Throws(Exception::class)
    suspend fun registerNativePush(expectedOwner:String,tokenHex:String) = mutex.withLock {
        val slot=pushVault ?: fail(AccountIssue.UNAVAILABLE)
        if(!validPushHex(tokenHex))fail(AccountIssue.UNCONFIRMED_WRITE)
        val s=active(expectedOwner)
        val prior=checkedPushRecord()
        if(prior!=null && prior.first!=s.account.userId)fail(AccountIssue.UNAUTHORIZED)
        if(prior!=null && prior.second!=tokenHex)removePush(s)
        // Write before sending: a lost HTTP acknowledgement must still allow cleanup on logout.
        guardedRequest(s.access){slot.store(s.account.userId+":"+tokenHex)}
        requireVoidPushReceipt(call("POST","rest/v1/rpc/register_device_token",obj("p_platform" to "ios","p_token" to tokenHex),s.access))
        Unit
    }
    // Android FCM tokens are opaque native SDK strings, not APNs hex. The two
    // journals are deliberately separate and only the Android staging host can
    // provision this slot at construction, before any identity operations.
    private var androidPushVault:AccountVault?=null
    private var androidPushRegistrationAllowed=false
    constructor(wire:AccountWire,vault:AccountVault,life:AccountLifecycle,
                androidJournal:AccountVault,allowAndroidRegistration:Boolean):this(wire,vault,life) {
        require(androidJournal !== vault)
        androidPushVault=androidJournal
        androidPushRegistrationAllowed=allowAndroidRegistration
    }
    // Existing RPC contract permits 16..4096 characters. FCM registration
    // tokens are opaque; preserve exact printable ASCII bytes including ':'.
    private fun validFcmToken(value:String)=value.length in 16..4096 && value.all { it in '!'..'~' }
    private fun checkedAndroidPushRecord():Pair<String,String>? {
        val raw=androidPushVault?.load() ?: return null
        val parts=raw.split(':',limit=2)
        if(parts.size!=2 || !userID.matches(parts[0]) || !validFcmToken(parts[1]))
            fail(AccountIssue.UNCONFIRMED_WRITE)
        return parts[0] to parts[1]
    }
    private suspend fun removeAndroidPush(s:Session) {
        val record=checkedAndroidPushRecord() ?: return
        if(record.first!=s.account.userId)return
        requireVoidPushReceipt(call("POST","rest/v1/rpc/unregister_device_token",obj("p_token" to record.second),s.access))
        guardedRequest(s.access){androidPushVault!!.store(null)}
    }
    @Throws(Exception::class)
    suspend fun disableAndroidPush(expectedOwner:String)=mutex.withLock {
        removeAndroidPush(active(expectedOwner))
    }
    /** Pure registration foundation; obtaining consent and the actual FCM token are
     * the responsibility of a future explicitly enabled Android SDK integration.
     * Never use this for APNs, fake delivery, or direct client notification sends. */
    @Throws(Exception::class)
    suspend fun registerAndroidPush(expectedOwner:String,rawToken:String)=mutex.withLock {
        if(!androidPushRegistrationAllowed)fail(AccountIssue.UNAVAILABLE)
        val slot=androidPushVault ?: fail(AccountIssue.UNAVAILABLE)
        if(!validFcmToken(rawToken))fail(AccountIssue.UNCONFIRMED_WRITE)
        val s=active(expectedOwner)
        val prior=checkedAndroidPushRecord()
        if(prior!=null && prior.first!=s.account.userId)fail(AccountIssue.UNAUTHORIZED)
        if(prior!=null && prior.second!=rawToken)removeAndroidPush(s)
        // Retain exact owner/token before RPC: an ambiguous receipt must never
        // lose the only revocation record, even after app restart.
        guardedRequest(s.access){slot.store(s.account.userId+":"+rawToken)}
        requireVoidPushReceipt(call("POST","rest/v1/rpc/register_device_token",obj("p_platform" to "android","p_token" to rawToken),s.access))
        Unit
    }
    private var recovery: Session? = null
    private var recoveryOwner: String? = null
    private var links: AccountEmailLinks? = null
    // Multiple services may share one secure vault. A result is usable only while
    // the exact session that started its suspension is still installed.
    private suspend fun <T> whileCurrent(snapshot:String?, work:suspend ()->T):T {
        if(vault.load()!=snapshot)fail(AccountIssue.UNAUTHORIZED)
        val result=try{work()} catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:Exception){if(vault.load()!=snapshot)fail(AccountIssue.UNAUTHORIZED);throw e}
        if(vault.load()!=snapshot)fail(AccountIssue.UNAUTHORIZED)
        return result
    }
    internal suspend fun <T> guardedRequest(token:String,work:suspend ()->T):T {
        val snapshot=vault.load() ?:fail(AccountIssue.UNAUTHORIZED)
        if(decode(snapshot).access!=token)fail(AccountIssue.UNAUTHORIZED)
        return whileCurrent(snapshot,work)
    }
    private suspend fun call(method: String, path: String, body: JsonObject? = null, token: String? = null, query: Map<String,String> = emptyMap(), prefer: String? = null): String {
        val r = whileCurrent(vault.load()){ wire.send(AccountRequest(method,path,query,body?.toString(),token,prefer)) }
        if (r.status in 200..299) return r.json
        val e = runCatching { Json.parseToJsonElement(r.json).jsonObject }.getOrNull()
        fail(when (e?.str("error_code") ?: e?.str("code")) {
            "email_not_confirmed" -> AccountIssue.CONFIRM_EMAIL
            "invalid_credentials", "otp_expired" -> AccountIssue.INVALID_CREDENTIALS
            "same_password" -> AccountIssue.SAME_PASSWORD
            "email_exists", "user_already_exists" -> AccountIssue.DUPLICATE
            "refresh_token_not_found", "refresh_token_already_used", "session_not_found" -> AccountIssue.UNAUTHORIZED
            else -> when (r.status) { 429 -> AccountIssue.RATE_LIMIT; 401,403 -> AccountIssue.UNAUTHORIZED; else -> AccountIssue.UNAVAILABLE }
        })
    }
    private suspend fun install(old: String?, next: Session?) {
        // Fail closed: never expose next credentials before clearing the prior identity's state.
        if(saved()?.account?.userId!=old)fail(AccountIssue.UNAUTHORIZED)
        if(old!=null && next!=null && old!=next.account.userId && checkedPushRecord()?.first==old){
            // Never silently abandon a registered device during an explicit account switch.
            removePush(saved() ?: fail(AccountIssue.UNAUTHORIZED))
        }
        if(old!=null && next!=null && old!=next.account.userId && checkedAndroidPushRecord()?.first==old){
            removeAndroidPush(saved() ?: fail(AccountIssue.UNAUTHORIZED))
        }
        if (next == null || old != next.account.userId) { vault.store(null); whileCurrent(null){life.clearPrivateData(old)} }
        vault.store(next?.wire); androidOnboardingPending=null;androidOnboardingCategoryAttempt=null;androidProfileEditAttempt=null
        androidAvatarAttempt=null;androidAvatarUsedIds.clear();androidInitialProfileProof=null
        recovery = null;recoveryOwner=null;links?.forget()
    }
    private fun saved() = vault.load()?.let(::decode)
    private fun fresh(raw:String): Session = decode(raw).also { if (it.expires <= life.nowEpochSeconds()) fail(AccountIssue.UNCONFIRMED_WRITE) }
    private suspend fun active(expected:String?=null): Session {
        val snapshot=vault.load() ?: fail(AccountIssue.UNAUTHORIZED)
        val old=decode(snapshot)
        if(expected!=null && expected!=old.account.userId)fail(AccountIssue.UNAUTHORIZED)
        if (old.expires > life.nowEpochSeconds() + 60) return old
        return try {
            val s = fresh(call("POST","auth/v1/token",obj("refresh_token" to old.refresh),query=mapOf("grant_type" to "refresh_token")))
            if (s.account.userId != old.account.userId) fail(AccountIssue.UNAUTHORIZED)
            // A refresh is not an identity transition: preserve any pending recovery/PKCE flow.
            vault.store(s.wire); s
        } catch (p: AccountProblem) { if (p.issue == AccountIssue.UNAUTHORIZED && vault.load()==snapshot) install(old.account.userId,null); throw p }
    }
    /** Android explicit security actions may refresh only while their original
     * foreground/form lease and exact raw session remain current. Legacy/iOS
     * active() is deliberately unchanged. An expired-token response cannot
     * install or clear credentials of a retired action. */
    private suspend fun activeAndroidSecurityFor(expected:String,admitted:()->Unit):Session {
        kotlinx.coroutines.currentCoroutineContext().ensureActive();admitted()
        val exact=vault.load() ?: fail(AccountIssue.UNAUTHORIZED)
        val old=decode(exact)
        if(old.account.userId!=expected)fail(AccountIssue.UNAUTHORIZED)
        suspend fun current(){
            kotlinx.coroutines.currentCoroutineContext().ensureActive();admitted()
            if(vault.load()!=exact)fail(AccountIssue.UNAUTHORIZED)
        }
        current()
        if(old.expires>life.nowEpochSeconds()+60L)return old
        val refreshed=try {
            fresh(call("POST","auth/v1/token",obj("refresh_token" to old.refresh),
                query=mapOf("grant_type" to "refresh_token")))
        } catch(p:AccountProblem){
            current()
            if(p.issue==AccountIssue.UNAUTHORIZED)install(expected,null)
            throw p
        }
        current()
        // Foreign refresh receipt is not proof that the old owner lost auth.
        if(refreshed.account.userId!=expected)fail(AccountIssue.UNAUTHORIZED)
        vault.store(refreshed.wire)
        return refreshed
    }
    /** Atomically bind a credential lookup to the expected feature owner. Do not combine restore() then accessToken(). */
    suspend fun tokenFor(expectedUserId:String):String? = mutex.withLock {
        val observed=saved() ?: return@withLock null
        if(observed.account.userId!=expectedUserId)return@withLock null
        val current=active()
        if(current.account.userId==expectedUserId) current.access else null
    }
    override suspend fun accessToken(): String? = mutex.withLock { if (saved() == null) null else active().access }
    /** Local attachment admission only. Compare an already held bearer to the
     * exact installed, unexpired vault record. Never call active(), refresh an
     * auth session, execute AccountWire, log or return any credential. */
    suspend fun matchesLocalCredential(expectedOwner:String,expectedBearer:String):Boolean = mutex.withLock {
        if(expectedBearer.isBlank() || !userID.matches(expectedOwner))return@withLock false
        try {
            val raw=vault.load() ?:return@withLock false
            val session=decode(raw)
            session.account.userId==expectedOwner && session.access==expectedBearer &&
                session.expires>life.nowEpochSeconds() && vault.load()==raw
        }catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){false}
    }
    /**
     * Explicit staged Android owner-metadata read only; no other caller yet.
     * Never acquire or refresh a credential, mutate the vault, expose a bearer,
     * call a provider, sign media, or accept an arbitrary method/path/query.
     *
     * The caller's immutable process-local epoch must retire synchronously
     * before an observed vault store/clear and never be reused. Both callbacks
     * are local, non-suspending and must not acquire this service's mutex or
     * recurse into it. Route/owner/foreground/form/installation admission is
     * independently checked by the host before this method is called.
     *
     * Keep credentials private for this exact read. Release the account mutex
     * during bounded metadata I/O so logout/refresh is not blocked.
     * The dedicated transport has no generic request or refresh fallback.
     * No real host caller is configured. The local post-response check adds a
     * publication guard; the definitive byte cap is enforced by the transport.
     * Revalidate exact raw and epoch under mutex before returning. A GET
     * already admitted for dispatch is not reversible; a retired or rotated
     * credential must never publish a late observation.
     */
    suspend fun readOwnedListingVideoMetadataWithoutRefresh(
        expectedOwner:String, item:String, expectedEpoch:Any,
        credentialEpoch:()->Any?, stillCurrent:()->Boolean
    ):app.hypou.shared.ApiResponse? {
        if(!userID.matches(expectedOwner) || expectedOwner!=expectedOwner.lowercase() ||
            !userID.matches(item) || item!=item.lowercase())return null
        // Deny before callbacks or private vault access when the exact port is absent.
        val metadata=wire as? ListingVideoMetadataWire ?:return null
        fun routeCurrent() = try {
            credentialEpoch()===expectedEpoch && stillCurrent() && credentialEpoch()===expectedEpoch
        } catch(e:kotlinx.coroutines.CancellationException){throw e}
          catch(_:Exception){false}
        fun freshEnough(session:Session):Boolean = try {
            val now=life.nowEpochSeconds()
            now>=0L && now<=Long.MAX_VALUE-60L && session.expires>now+60L
        } catch(e:kotlinx.coroutines.CancellationException){throw e}
          catch(_:Exception){false}
        fun localCurrent(snapshot:String,session:Session):Boolean = try {
            routeCurrent() && session.account.userId==expectedOwner &&
                session.access.isNotBlank() && session.access.none { it.isWhitespace() || it.isISOControl() } &&
                freshEnough(session) && vault.load()==snapshot && routeCurrent()
        } catch(e:kotlinx.coroutines.CancellationException){throw e}
          catch(_:Exception){false}
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        val exact=mutex.withLock {
            if(!routeCurrent())return@withLock null
            try {
                val snapshot=vault.load() ?:return@withLock null
                val local=decode(snapshot)
                if(!localCurrent(snapshot,local))return@withLock null
                snapshot to local
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
              catch(_:Exception){null}
        } ?:return null
        val (snapshot,session)=exact
        // The shared-vault epoch is required in addition to raw equality:
        // replacing and restoring the same bytes must never rearm this read.
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        if(!routeCurrent() || !freshEnough(session) || !routeCurrent())return null
        val reply=try {
            metadata.readOwnedListingVideoMetadata(expectedOwner,item,session.access)
        } catch(e:kotlinx.coroutines.CancellationException){throw e}
          catch(_:Exception){null}
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        val valid=mutex.withLock { localCurrent(snapshot,session) }
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        if(!valid || !routeCurrent() || !freshEnough(session) || !routeCurrent() ||
            reply?.status!=200 || reply.json.length !in 1..65536 || reply.json.isBlank())return null
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        return app.hypou.shared.ApiResponse(reply.status,reply.json)
    }
    // Device settings never authorize a remote operation or return a token.
    internal suspend fun <T> localSetting(expected:String, work:()->T):T = mutex.withLock {
        val session=saved() ?: fail(AccountIssue.UNAUTHORIZED)
        if(session.account.userId!=expected || session.expires<=life.nowEpochSeconds())fail(AccountIssue.UNAUTHORIZED)
        work()
    }
    internal suspend fun <T> scoped(expected:String,work:suspend (String)->T):T = mutex.withLock {
        if(saved()?.account?.userId!=expected)fail(AccountIssue.UNAUTHORIZED)
        val s=active();if(s.account.userId!=expected)fail(AccountIssue.UNAUTHORIZED)
        guardedRequest(s.access){work(s.access)}
    }
    suspend fun configureEmailLinks(links:AccountEmailLinks) = mutex.withLock { this.links=links }
    /** Host opens this URL in its system authentication session, not in a WebView. */
    suspend fun beginOAuth(provider:SocialProvider):String=mutex.withLock {
        val host=wire as? AccountAuthorizationURL ?: fail(AccountIssue.UNAVAILABLE)
        val pkce=links?.start(CodePurpose.SIGNUP,saved()?.account?.userId,life.nowEpochSeconds(),"explorar") ?: fail(AccountIssue.UNAVAILABLE)
        host.authorizationURL(provider,pkce)
    }
    suspend fun consumeAuthCallback(url:String):CodePurpose = mutex.withLock {
        val originalOwner=saved()?.account?.userId
        val callback=links?.consume(url,originalOwner,life.nowEpochSeconds()) ?: fail(AccountIssue.UNAUTHORIZED)
        val s=fresh(call("POST","auth/v1/token",obj("auth_code" to callback.code,"code_verifier" to callback.verifier),query=mapOf("grant_type" to "pkce")))
        if(saved()?.account?.userId!=originalOwner || (originalOwner!=null && s.account.userId!=originalOwner)){
            recovery=null;recoveryOwner=null;fail(AccountIssue.UNAUTHORIZED)
        }
        if(callback.purpose==CodePurpose.RECOVERY){recovery=s;recoveryOwner=saved()?.account?.userId}else{install(saved()?.account?.userId,s)}
        callback.purpose
    }
    internal suspend fun currentOwner(): String? = mutex.withLock { saved()?.account?.userId }
    suspend fun restore(): PublicAccount? = mutex.withLock { if (saved() == null) null else active().account }
    suspend fun login(email:String,password:String): PublicAccount = mutex.withLock {
        val s = fresh(call("POST","auth/v1/token",obj("email" to AccountRules.email(email),"password" to password),query=mapOf("grant_type" to "password")))
        install(saved()?.account?.userId,s); s.account
    }
    /** nil = user still must verify signup code, not authenticated. */
    suspend fun signup(email:String,password:String,terms:Boolean): PublicAccount? = mutex.withLock {
        if (!terms) fail(AccountIssue.TERMS); AccountRules.password(password)
        val registrationEmail=AccountRules.email(email)
        if(registrationEmail.substringAfterLast('.').lowercase() in setOf("test","example","invalid","localhost")) fail(AccountIssue.INVALID_EMAIL)
        val j = buildJsonObject { put("email",registrationEmail);put("password",password);put("data",buildJsonObject { put("display_name",""); put("terms_accepted",true) }) }
        val pkce=links?.start(CodePurpose.SIGNUP,saved()?.account?.userId,life.nowEpochSeconds())
        val payload=if(pkce==null)j else JsonObject(j+mapOf("code_challenge" to JsonPrimitive(pkce),"code_challenge_method" to JsonPrimitive("s256")))
        val raw = call("POST","auth/v1/signup",payload,query=if(pkce!=null) mapOf("redirect_to" to NativePreviewRedirect.url("onboarding")) else emptyMap())
        val r = parsed(raw)
        if (r.containsKey("access_token")) { val s = fresh(raw); install(saved()?.account?.userId,s); s.account }
        else { if (r.str("id")?.matches(userID) != true) fail(AccountIssue.UNCONFIRMED_WRITE); if ((r["identities"] as? JsonArray)?.isEmpty() == true) fail(AccountIssue.DUPLICATE); null }
    }
    suspend fun sendCode(email:String,purpose:CodePurpose) = mutex.withLock {
        val e=AccountRules.email(email)
        when(purpose) { CodePurpose.SIGNUP -> call("POST","auth/v1/resend",obj("email" to e,"type" to "signup"))
            CodePurpose.RECOVERY -> { recovery=null; val pkce=links?.start(CodePurpose.RECOVERY,saved()?.account?.userId,life.nowEpochSeconds());val body=buildJsonObject{put("email",e);pkce?.let{put("code_challenge",it);put("code_challenge_method","s256")}};call("POST","auth/v1/recover",body,query=if(pkce!=null) mapOf("redirect_to" to NativePreviewRedirect.url("reset-password")) else emptyMap()) } }; Unit
    }
    suspend fun verify(email:String,code:String,purpose:CodePurpose): PublicAccount? = mutex.withLock {
        AccountRules.code(code)
        val originalOwner=saved()?.account?.userId
        val s=fresh(call("POST","auth/v1/verify",obj("email" to AccountRules.email(email),"token" to code,"type" to purpose.wire)))
        // A valid OTP is not permission to substitute an unrelated already-signed-in identity.
        // A user who intends to switch accounts must explicitly sign out / sign in instead.
        if(saved()?.account?.userId!=originalOwner || (originalOwner!=null && s.account.userId!=originalOwner)){
            recovery=null;recoveryOwner=null;links?.forget();fail(AccountIssue.UNAUTHORIZED)
        }
        if (purpose == CodePurpose.RECOVERY) { recovery=s;recoveryOwner=originalOwner;links?.forget();null } else { install(originalOwner,s);s.account }
    }
    suspend fun discardRecovery() = mutex.withLock { recovery=null;recoveryOwner=null;links?.forget();Unit }
    suspend fun updatePassword(password:String,fromRecovery:Boolean): PublicAccount = updatePasswordFor(password,fromRecovery,null)
    internal suspend fun updatePasswordFor(password:String,fromRecovery:Boolean,expected:String?): PublicAccount = mutex.withLock {
        AccountRules.password(password)
        val s=if (fromRecovery) {
            if(recoveryOwner!=saved()?.account?.userId){recovery=null;recoveryOwner=null;fail(AccountIssue.UNAUTHORIZED)}
            recovery?.takeIf { it.expires > life.nowEpochSeconds() } ?: fail(AccountIssue.UNAUTHORIZED)
        } else active(expected)
        val r=parsed(call("PUT","auth/v1/user",obj("password" to password),s.access))
        if (r.str("id") != s.account.userId) fail(AccountIssue.UNCONFIRMED_WRITE)
        if (fromRecovery) install(saved()?.account?.userId,s)
        s.account
    }
    suspend fun social(provider:SocialProvider,idToken:String,nonce:String?,providerAccess:String?): PublicAccount = mutex.withLock {
        val originalOwner=saved()?.account?.userId
        if(idToken.isBlank() || nonce.isNullOrBlank()) fail(AccountIssue.INVALID_CREDENTIALS)
        val b=buildJsonObject { put("provider",provider.wire);put("id_token",idToken);put("nonce",nonce); if(provider==SocialProvider.GOOGLE && !providerAccess.isNullOrBlank()) put("access_token",providerAccess) }
        val s=fresh(call("POST","auth/v1/token",b,query=mapOf("grant_type" to "id_token")))
        if(saved()?.account?.userId!=originalOwner || (originalOwner!=null && s.account.userId!=originalOwner)) fail(AccountIssue.UNAUTHORIZED)
        install(originalOwner,s);s.account
    }
    suspend fun logout() = logoutFor(null)
    internal suspend fun logoutFor(expected:String?) = mutex.withLock {
        val s=active(expected)
        removePush(s)
        removeAndroidPush(s)
        guardedRequest(s.access){life.devicePushToken()}?.let {
            call("POST","rest/v1/rpc/unregister_device_token",obj("p_token" to it),s.access)
            guardedRequest(s.access){life.forgetDevicePushToken()}
        }
        call("POST","auth/v1/logout",token=s.access,query=mapOf("scope" to "global"))
        install(s.account.userId,null)
    }
    /** Android-only global sign-out with an honest local-only fallback after
     * exact confirmed device detach. Legacy logoutFor stays strict and unchanged.
     * A sent global request may have reached the server, but pre-observation network
     * failure is never reported as global success.
     */
    internal suspend fun logoutAndroidFor(
        expectedOwner:String,stillCurrent:()->Boolean,retryableNetwork:(Exception)->Boolean
    ):AndroidLogoutReceipt=mutex.withLock {
        fun admitted(){
            if(!userID.matches(expectedOwner) || expectedOwner!=expectedOwner.lowercase() || !stillCurrent())
                fail(AccountIssue.UNAUTHORIZED)
        }
        kotlinx.coroutines.currentCoroutineContext().ensureActive();admitted()
        if(saved()?.account?.userId!=expectedOwner)fail(AccountIssue.UNAUTHORIZED)
        val s=activeAndroidSecurityFor(expectedOwner,::admitted)
        val exact=vault.load() ?:fail(AccountIssue.UNAUTHORIZED)
        val local=decode(exact)
        if(local.account.userId!=expectedOwner || local.access!=s.access)fail(AccountIssue.UNAUTHORIZED)
        // Only a 200/204 with the exact void RPC receipt authorizes removal of
        // its journal entry. A pending, malformed or failed detach is not enough
        // to proceed to global revoke or local-only fallback.
        suspend fun detach(token:String){
            admitted()
            val response=whileCurrent(exact){
                wire.send(AccountRequest("POST","rest/v1/rpc/unregister_device_token",
                    emptyMap(),obj("p_token" to token).toString(),s.access))
            }
            if(response.status !in setOf(200,204))fail(when(response.status){
                401,403->AccountIssue.UNAUTHORIZED
                429->AccountIssue.RATE_LIMIT
                else->AccountIssue.UNCONFIRMED_WRITE
            })
            requireVoidPushReceipt(response.json)
            admitted()
        }
        val native=checkedPushRecord()
        if(native?.first==expectedOwner){
            detach(native.second);whileCurrent(exact){pushVault!!.store(null)}
        }
        val android=checkedAndroidPushRecord()
        if(android?.first==expectedOwner){
            detach(android.second);whileCurrent(exact){androidPushVault!!.store(null)}
        }
        val legacy=whileCurrent(exact){life.devicePushToken()}
        if(legacy!=null){
            if(legacy.isBlank() || legacy.any{it.isISOControl()})fail(AccountIssue.UNCONFIRMED_WRITE)
            detach(legacy);whileCurrent(exact){life.forgetDevicePushToken()}
        }
        if(checkedPushRecord()?.first==expectedOwner || checkedAndroidPushRecord()?.first==expectedOwner ||
            whileCurrent(exact){life.devicePushToken()}!=null)fail(AccountIssue.UNCONFIRMED_WRITE)
        kotlinx.coroutines.currentCoroutineContext().ensureActive();admitted()
        val outcome=whileCurrent(exact){
            if(wire is AccountHttp)wire.revokeAndroidLogout(s.access,retryableNetwork)
            else {
                // The older generic fixture/transport has no pre-header proof.
                // It can confirm global success, but can never offer fallback.
                val r=wire.send(AccountRequest("POST","auth/v1/logout",mapOf("scope" to "global"),null,s.access))
                if(r.status==204 && r.json.isBlank())AndroidLogoutRemote.GLOBAL_CONFIRMED else AndroidLogoutRemote.UNCONFIRMED
            }
        }
        kotlinx.coroutines.currentCoroutineContext().ensureActive();admitted()
        if(vault.load()!=exact)fail(AccountIssue.UNAUTHORIZED)
        val receipt=when(outcome){
            AndroidLogoutRemote.GLOBAL_CONFIRMED->AndroidLogoutReceipt.GLOBAL_CONFIRMED
            AndroidLogoutRemote.RETRYABLE_TRANSPORT_BEFORE_RESPONSE_OBSERVED->AndroidLogoutReceipt.LOCAL_ONLY
            AndroidLogoutRemote.UNCONFIRMED->fail(AccountIssue.UNCONFIRMED_WRITE)
        }
        install(expectedOwner,null)
        receipt
    }
    suspend fun deleteAccount(appleCode:String?, expectedUserId:String) = mutex.withLock {
        if(saved()?.account?.userId != expectedUserId)fail(AccountIssue.UNAUTHORIZED)
        val s=active();if(s.account.userId!=expectedUserId)fail(AccountIssue.UNAUTHORIZED)
        if(!s.knownIdentities) fail(AccountIssue.UNCONFIRMED_WRITE)
        if(s.account.appleLinked && appleCode.isNullOrBlank()) fail(AccountIssue.NEED_APPLE)
        val b=if(s.account.appleLinked) obj("apple_authorization_code" to appleCode.orEmpty()) else obj()
        if (parsed(call("POST","functions/v1/delete-account",b,s.access))["success"] != JsonPrimitive(true)) fail(AccountIssue.UNCONFIRMED_WRITE)
        guardedRequest(s.access){if(checkedPushRecord()?.first==s.account.userId)pushVault?.store(null);if(checkedAndroidPushRecord()?.first==s.account.userId)androidPushVault?.store(null);life.forgetDevicePushToken()}; install(s.account.userId,null)
    }
    /**
     * Explicit Android/Web parity lane. The server schedules deletion; Android
     * does not have an Apple revocation token. Never weaken the existing iOS
     * deleteAccount method or synthesize/send an Apple code. The authenticated
     * endpoint owns caller identity; the body is exactly {} and has no user ID.
     */
    internal suspend fun scheduleAndroidAccountDeletion(
        expectedUserId:String,accepted:Boolean,stillCurrent:()->Boolean
    ):AndroidDeletionReceipt = mutex.withLock {
        fun admitted(){
            if(!accepted || !userID.matches(expectedUserId) || expectedUserId!=expectedUserId.lowercase() ||
                !stillCurrent())fail(AccountIssue.UNAUTHORIZED)
        }
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        admitted()
        if(saved()?.account?.userId!=expectedUserId)fail(AccountIssue.UNAUTHORIZED)
        val session=activeAndroidSecurityFor(expectedUserId,::admitted)
        if(!session.knownIdentities)fail(AccountIssue.UNCONFIRMED_WRITE)
        val exact=vault.load() ?:fail(AccountIssue.UNAUTHORIZED)
        val current=decode(exact)
        if(current.account.userId!=expectedUserId || current.access!=session.access ||
            current.account.appleLinked!=session.account.appleLinked || !current.knownIdentities)fail(AccountIssue.UNAUTHORIZED)
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        admitted()
        // A sent deletion request cannot be recalled; accept its receipt only
        // while the exact authorized local session and UI admission remain
        // current. Retirement cannot reverse a sent request, but must not
        // allow a late receipt to clear or publish into a rebound session.
        val receipt=whileCurrent(exact){
            wire.send(AccountRequest("POST","functions/v1/delete-account",emptyMap(),"{}",session.access))
        }
        if(receipt.status!=200)fail(when(receipt.status){
            401,403->AccountIssue.UNAUTHORIZED
            429->AccountIssue.RATE_LIMIT
            else->AccountIssue.UNAVAILABLE
        })
        val scheduled=parseAndroidDeletionReceipt(receipt.json,session.account.appleLinked)
            ?:fail(AccountIssue.UNCONFIRMED_WRITE)
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        admitted()
        whileCurrent(exact){
            if(checkedPushRecord()?.first==expectedUserId)pushVault?.store(null)
            if(checkedAndroidPushRecord()?.first==expectedUserId)androidPushVault?.store(null)
            life.forgetDevicePushToken()
        }
        if(vault.load()!=exact)fail(AccountIssue.UNAUTHORIZED)
        admitted()
        install(expectedUserId,null)
        scheduled
    }
    private fun profiles(raw:String,id:String):List<AccountProfile> {
        val rows=runCatching { Json.parseToJsonElement(raw).jsonArray }.getOrElse { fail(AccountIssue.UNCONFIRMED_WRITE) }
        return rows.map { val r=it as? JsonObject ?: fail(AccountIssue.UNCONFIRMED_WRITE)
            if(r.str("user_id") != id) fail(AccountIssue.UNCONFIRMED_WRITE)
            AccountProfile(id,r.str("display_name").orEmpty(),r.str("location").orEmpty(),r.str("bio").orEmpty(),(r["onboarding_completed"] as? JsonPrimitive)?.booleanOrNull == true) }
    }
    /** Explicit own-profile share only. Public-view lookup and the synchronous
     * local chooser callback remain inside the same account/service lease.
     * Never return a private-profile fallback or a reusable URL grant. */
    internal suspend fun shareOwnPublicProfile(expected:String,stillVisible:()->Boolean,
        deliver:(OwnPublicProfileShare)->Unit):Boolean = mutex.withLock {
        if(expected!=expected.lowercase() || !userID.matches(expected) || !stillVisible())return@withLock false
        val observed=saved() ?:return@withLock false
        if(observed.account.userId!=expected)return@withLock false
        // active may refresh an expiring token using the existing auth lane. No
        // profile mutation or provider action belongs to this share method.
        val s=active(expected)
        if(!stillVisible())return@withLock false
        val exactSession=vault.load() ?:return@withLock false
        val authorized=decode(exactSession)
        if(authorized.account.userId!=expected || authorized.access!=s.access)return@withLock false
        val reply=whileCurrent(exactSession){
            wire.send(AccountRequest("GET","rest/v1/public_profiles",
                mapOf("select" to "user_id,display_name","user_id" to "eq."+expected,"limit" to "2"),
                null,s.access))
        }
        val share=parseOwnPublicProfileShare(expected,reply) ?:return@withLock false
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        if(!stillVisible() || vault.load()!=exactSession ||
            authorized.expires<=life.nowEpochSeconds())return@withLock false
        // Non-suspending UI callback only: the real caller constructs a plain text
        // Android chooser; it must never call this account service recursively.
        deliver(share);true
    }
    suspend fun profile(): AccountProfile? = profileFor(null)
    internal suspend fun profileFor(expected:String?): AccountProfile? = mutex.withLock {
        val s=active(expected); profiles(call("GET","rest/v1/profiles",token=s.access,query=mapOf("select" to "user_id,display_name,location,bio,onboarding_completed","user_id" to "eq."+s.account.userId,"limit" to "1")),s.account.userId).firstOrNull()
    }
    suspend fun saveProfile(name:String,bio:String,location:String): AccountProfile = saveProfileFor(name,bio,location,null)
    internal suspend fun saveProfileFor(name:String,bio:String,location:String,expected:String?): AccountProfile = mutex.withLock {
        if(name.trim().isEmpty() || name.trim().length>80 || bio.length>500) fail(AccountIssue.INVALID_NAME)
        val s=active(expected)
        val r=profiles(call("POST","rest/v1/profiles",obj("user_id" to s.account.userId,"display_name" to name.trim(),"bio" to bio,"location" to location),
            s.access,mapOf("on_conflict" to "user_id"),"resolution=merge-duplicates,return=representation"),s.account.userId).singleOrNull()
        if(r==null || r.name != name.trim() || r.bio != bio || r.location != location) fail(AccountIssue.UNCONFIRMED_WRITE); r
    }
    internal suspend fun matchesAndroidInitialProfileReceipt(expected:String,profile:AccountProfile):Boolean=mutex.withLock{
        val proof=androidInitialProfileProof ?:return@withLock false
        proof.profile===profile && profile.userId==expected && !profile.onboarded &&
            vault.load()==proof.raw && saved()?.account?.userId==expected
    }
    internal fun supportsAndroidProfileAvatar():Boolean=wire is AndroidAvatarUploadWire
    /** Android explicit save, exact owner/session/form, no arbitrary URL or
     * generic avatar transport fallback. Only the immutable selected object
     * can continue an uncertain attempt, and after PATCH dispatch it may
     * read back but can never send a second mutation. */
    internal suspend fun saveAndroidProfileAvatarFor(expected:String,draft:AndroidAvatarDraft,
        established:Boolean,stillCurrent:()->Boolean):String=mutex.withLock {
        val port=wire as? AndroidAvatarUploadWire ?:fail(AccountIssue.UNAVAILABLE)
        fun admitted(){
            if(!stillCurrent() || !userID.matches(expected) || expected!=expected.lowercase() ||
                !userID.matches(draft.objectId) || draft.objectId!=draft.objectId.lowercase())fail(AccountIssue.UNAUTHORIZED)
        }
        kotlinx.coroutines.currentCoroutineContext().ensureActive();admitted()
        if(!established && androidInitialProfileProof?.let{it.profile.userId==expected && !it.profile.onboarded && it.raw==vault.load()}!=true)
            fail(AccountIssue.UNAUTHORIZED)
        val s=activeAndroidSecurityFor(expected,::admitted)
        val exact=vault.load() ?:fail(AccountIssue.UNAUTHORIZED)
        fun current(){
            admitted()
            if(!established && androidInitialProfileProof?.let{it.profile.userId==expected && !it.profile.onboarded && it.raw==exact}!=true)
                fail(AccountIssue.UNAUTHORIZED)
            val installed=decode(exact)
            if(vault.load()!=exact || installed.account.userId!=expected || installed.access!=s.access ||
                installed.expires<=life.nowEpochSeconds())fail(AccountIssue.UNAUTHORIZED)
        }
        current()
        val expectedUrl=port.expectedAndroidAvatarUrl(expected,draft.objectId)
        val parsedUrl=runCatching{io.ktor.http.Url(expectedUrl)}.getOrNull() ?:fail(AccountIssue.UNCONFIRMED_WRITE)
        if(parsedUrl.protocol!=io.ktor.http.URLProtocol.HTTPS || parsedUrl.host.isBlank() || parsedUrl.user!=null ||
            parsedUrl.password!=null || parsedUrl.fragment.isNotEmpty() || !parsedUrl.parameters.isEmpty() ||
            parsedUrl.encodedPath!="/storage/v1/object/public/avatars/$expected/avatar-"+draft.objectId+".jpg")
            fail(AccountIssue.UNCONFIRMED_WRITE)
        var attempt=androidAvatarAttempt
        val same=attempt?.let{it.owner==expected && it.session==exact && it.objectId==draft.objectId &&
            it.selection===draft.selection && it.established==established && it.url==expectedUrl}==true
        if(attempt!=null && !same){
            // A new explicitly chosen object may replace an unfinished storage
            // attempt only if no profile mutation was ever dispatched. Never
            // change an uncertain profile write into a second mutation.
            if(attempt.owner!=expected || attempt.session!=exact || attempt.phase==AndroidAvatarPhase.PROFILE_PATCH_DISPATCHED ||
                attempt.objectId==draft.objectId)fail(AccountIssue.UNCONFIRMED_WRITE)
            attempt=null
        }
        if(attempt==null){
            if(androidAvatarUsedIds.size>=32 || draft.objectId in androidAvatarUsedIds)fail(AccountIssue.UNCONFIRMED_WRITE)
            val jpeg=draft.copyPayload() ?:fail(AccountIssue.UNCONFIRMED_WRITE)
            try{
                current()
                attempt=AndroidAvatarAttempt(expected,exact,draft.objectId,draft.selection,established,expectedUrl,AndroidAvatarPhase.UPLOAD_DISPATCHED)
                androidAvatarAttempt=attempt;androidAvatarUsedIds+=draft.objectId
                val returned=whileCurrent(exact){port.uploadAndroidAvatar(expected,draft.objectId,jpeg,s.access)}
                if(returned!=expectedUrl)fail(AccountIssue.UNCONFIRMED_WRITE)
                // Record the confirmed object without admitting a retired UI
                // to dispatch the next mutation. No image bytes retained.
                attempt.phase=AndroidAvatarPhase.UPLOAD_CONFIRMED
            }finally{jpeg.fill(0)}
        }
        val bound=checkNotNull(attempt)
        kotlinx.coroutines.currentCoroutineContext().ensureActive();current()
        if(bound.phase==AndroidAvatarPhase.UPLOAD_DISPATCHED)fail(AccountIssue.UNCONFIRMED_WRITE)
        val query=mapOf("user_id" to "eq.$expected","onboarding_completed" to "eq.$established",
            "select" to "user_id,avatar_url,onboarding_completed")
        fun receipt(raw:String):Boolean{
            val row=runCatching{StrictAndroidOnboardingRows(raw).decode().single()}.getOrNull() ?:return false
            return row.keys==setOf("user_id","avatar_url","onboarding_completed") &&
                row["user_id"]==JsonPrimitive(expected) && row["avatar_url"]==JsonPrimitive(expectedUrl) &&
                row["onboarding_completed"]==JsonPrimitive(established)
        }
        fun confirmed():String{
            current()
            if(androidAvatarAttempt!==bound)fail(AccountIssue.UNCONFIRMED_WRITE)
            androidAvatarAttempt=null;return expectedUrl
        }
        if(bound.phase==AndroidAvatarPhase.UPLOAD_CONFIRMED){
            current();bound.phase=AndroidAvatarPhase.PROFILE_PATCH_DISPATCHED
            val result=try{whileCurrent(exact){wire.send(AccountRequest("PATCH","rest/v1/profiles",query,
                obj("avatar_url" to expectedUrl).toString(),s.access,"return=representation"))}}
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:AccountProblem){throw e}
            catch(_:Exception){AccountReply(0,"")}
            kotlinx.coroutines.currentCoroutineContext().ensureActive();current()
            if(result.status==401 || result.status==403)fail(AccountIssue.UNAUTHORIZED)
            if(result.status==429)fail(AccountIssue.RATE_LIMIT)
            if(result.status==200 && receipt(result.json))return@withLock confirmed()
            if(result.status!=0 && result.status!=200 && result.status !in 500..599)fail(AccountIssue.UNCONFIRMED_WRITE)
        }
        current()
        val verified=whileCurrent(exact){wire.send(AccountRequest("GET","rest/v1/profiles",query+("limit" to "2"),null,s.access))}
        kotlinx.coroutines.currentCoroutineContext().ensureActive();current()
        if(verified.status!=200 || !receipt(verified.json))fail(AccountIssue.UNCONFIRMED_WRITE)
        confirmed()
    }

    /** Native Android established-profile edit. An unchanged text label does not
     * touch location or either coordinate. A changed free-text label explicitly
     * clears both; this client has not selected a verified approximate region.
     * The legacy saveProfileFor (including iOS and initial onboarding) is untouched. */
    internal suspend fun saveAndroidProfileEditFor(name:String,bio:String,location:String,
        previousLocation:String,expected:String,stillCurrent:()->Boolean):AccountProfile =
        saveAndroidProfileRegionMutationFor(name,bio,location,previousLocation,expected,null,
            AndroidProfileMutationMode.EDIT,stillCurrent)
    /** Explicit typed suggestion only. The approximate pair is already
     * quantized before entering this service. A new profile uses a plain
     * insert, never a merge/upsert into an unexpectedly existing owner row. */
    internal suspend fun saveAndroidTypedRegionFor(name:String,bio:String,region:AndroidApproximateRegion,
        expected:String,established:Boolean,existing:Boolean,stillCurrent:()->Boolean):AccountProfile =
        saveAndroidProfileRegionMutationFor(name,bio,region.label,"",expected,region,
            if(established)AndroidProfileMutationMode.EDIT else if(existing)AndroidProfileMutationMode.ONBOARDING_EXISTING
            else AndroidProfileMutationMode.ONBOARDING_NEW,stillCurrent)
    /** Android manual onboarding preserves the label or clears both stale
     * coordinates when it changes. Known existing incomplete profile is an
     * exact owner+incomplete PATCH. Known absent profile is a plain INSERT.
     * Never merge into an unexpectedly existing completed account. */
    internal suspend fun saveAndroidInitialTextProfileFor(name:String,bio:String,location:String,
        previousLocation:String,expected:String,existing:Boolean,stillCurrent:()->Boolean):AccountProfile =
        saveAndroidProfileRegionMutationFor(name,bio,location,previousLocation,expected,null,
            if(existing)AndroidProfileMutationMode.ONBOARDING_EXISTING else AndroidProfileMutationMode.ONBOARDING_NEW,
            stillCurrent)
    private suspend fun saveAndroidProfileRegionMutationFor(name:String,bio:String,location:String,
        previousLocation:String,expected:String,region:AndroidApproximateRegion?,mode:AndroidProfileMutationMode,
        stillCurrent:()->Boolean):AccountProfile = mutex.withLock {
        if(name.trim().isEmpty() || name.trim().length>80 || bio.length>500 || location.length>100 ||
            (region!=null && region.label!=location))
            fail(AccountIssue.INVALID_NAME)
        fun admitted(){
            if(!stillCurrent() || !userID.matches(expected) || expected!=expected.lowercase() ||
                saved()?.account?.userId!=expected)fail(AccountIssue.UNAUTHORIZED)
        }
        admitted()
        val s=activeAndroidSecurityFor(expected,::admitted)
        val exact=vault.load() ?:fail(AccountIssue.UNAUTHORIZED)
        fun current(){
            val installed=decode(exact)
            if(!stillCurrent() || vault.load()!=exact || installed.account.userId!=expected ||
                installed.access!=s.access || installed.expires<=life.nowEpochSeconds())
                fail(AccountIssue.UNAUTHORIZED)
        }
        current()
        val held=androidProfileEditAttempt
        if(held!=null && (held.owner!=expected || held.session!=exact ||
            held.name!=name.trim() || held.bio!=bio || held.location!=location ||
            held.region!=region || held.mode!=mode))
            fail(AccountIssue.UNCONFIRMED_WRITE)
        // A remounted UI may display a different baseline. An unresolved edit
        // reuses the originally selected coordinate intent, not a new decision.
        val attempt=held ?: AndroidProfileEditAttempt(expected,exact,name.trim(),bio,location,
            mode==AndroidProfileMutationMode.ONBOARDING_NEW || region!=null || location!=previousLocation,region,mode)
        val changed=attempt.changed
        val established=attempt.mode==AndroidProfileMutationMode.EDIT
        val insert=attempt.mode==AndroidProfileMutationMode.ONBOARDING_NEW
        val fields=setOf("user_id","display_name","location","bio","onboarding_completed")
        val select="user_id,display_name,location,bio,onboarding_completed"+if(changed)",latitude,longitude" else ""
        val query=mapOf("user_id" to "eq."+expected,"onboarding_completed" to "eq."+established,"select" to select)
        val body=buildJsonObject{
            if(insert)put("user_id",expected)
            put("display_name",attempt.name);put("bio",attempt.bio)
            if(changed){
                put("location",attempt.location)
                put("latitude",attempt.region?.let{JsonPrimitive(it.latitude)} ?:JsonNull)
                put("longitude",attempt.region?.let{JsonPrimitive(it.longitude)} ?:JsonNull)
            }
        }
        fun sameCoordinate(value:JsonElement?,number:Double?):Boolean =
            if(number==null)value===JsonNull
            else (value as? JsonPrimitive)?.takeUnless{it.isString}?.doubleOrNull==number
        fun receipt(raw:String):AccountProfile? = runCatching {
            val row=if(attempt.region==null)StrictAndroidOnboardingRows(raw).decode().single()
                else (uniqueBoundedRegionJson(raw) as? JsonArray)?.singleOrNull() as? JsonObject
                    ?:error("Malformed approximate region row.")
            require(row.keys==(if(changed)fields+setOf("latitude","longitude") else fields) &&
                row["user_id"]==JsonPrimitive(expected) && row["display_name"]==JsonPrimitive(attempt.name) &&
                row["bio"]==JsonPrimitive(attempt.bio) && row["onboarding_completed"]==JsonPrimitive(established))
            val label=row["location"] as? JsonPrimitive ?:error("Missing location.")
            require(label===JsonNull || label.isString)
            if(changed)require(label==JsonPrimitive(attempt.location) &&
                sameCoordinate(row["latitude"],attempt.region?.latitude) &&
                sameCoordinate(row["longitude"],attempt.region?.longitude))
            else if(!established)require(label==JsonPrimitive(attempt.location) || (label===JsonNull && attempt.location.isEmpty()))
            AccountProfile(expected,attempt.name,if(label===JsonNull)"" else label.content,attempt.bio,established)
        }.getOrNull()
        fun confirmed(profile:AccountProfile):AccountProfile{
            current()
            if(androidProfileEditAttempt!==attempt)fail(AccountIssue.UNCONFIRMED_WRITE)
            androidProfileEditAttempt=null
            if(!established)androidInitialProfileProof=AndroidInitialProfileProof(profile,exact)
            return profile
        }
        if(held==null){
            current()
            // Reserve before entering the network call. Cancellation or a
            // lost/foreign/malformed response cannot erase this attempt.
            androidProfileEditAttempt=attempt
            val response=try{whileCurrent(exact){wire.send(AccountRequest(if(insert)"POST" else "PATCH","rest/v1/profiles",
                if(insert)mapOf("select" to select) else query,body.toString(),s.access,"return=representation"))}}
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:AccountProblem){throw e}
            catch(_:Exception){AccountReply(0,"")}
            current()
            if(response.status==401 || response.status==403)fail(AccountIssue.UNAUTHORIZED)
            if(response.status==429)fail(AccountIssue.RATE_LIMIT)
            val successStatus=if(insert)201 else 200
            if(response.status==successStatus)receipt(response.json)?.let{return@withLock confirmed(it)}
            if(response.status!=0 && response.status!=successStatus && response.status !in 500..599)
                fail(AccountIssue.UNCONFIRMED_WRITE)
        }
        // Unknown outcome or explicit same-intent retry permits one read-only
        // exact query, never a second PATCH or inferred coordinate receipt.
        current()
        val verify=whileCurrent(exact){wire.send(AccountRequest("GET","rest/v1/profiles",
            query+("limit" to "2"),null,s.access))}
        current()
        if(verify.status==401 || verify.status==403)fail(AccountIssue.UNAUTHORIZED)
        if(verify.status!=200)fail(AccountIssue.UNCONFIRMED_WRITE)
        val verified=receipt(verify.json) ?:fail(AccountIssue.UNCONFIRMED_WRITE)
        confirmed(verified)
    }
    /** Only Android's explicit third step uses these separate operations.
     * The receipt is process-local and object-identity-bound to the exact
     * secure session snapshot; no token crosses the UI or survives a restart.
     */
    internal suspend fun prepareAndroidOnboardingFor(categories:List<String>,expected:String,
        stillCurrent:()->Boolean):AndroidOnboardingPreparation=mutex.withLock {
        if(expected!=expected.lowercase() || !userID.matches(expected))fail(AccountIssue.UNAUTHORIZED)
        val c=categories.distinct().sorted()
        if(c.isEmpty() || c.size!=categories.size || !AccountRules.interests.containsAll(c))
            fail(AccountIssue.INVALID_INTERESTS)
        if(!stillCurrent())fail(AccountIssue.UNAUTHORIZED)
        // A possibly dispatched final completion can only be checked with its
        // original receipt/choice. Do not replace it by starting over.
        if(androidOnboardingPending?.dispatched==true)fail(AccountIssue.UNCONFIRMED_WRITE)
        val attempted=androidOnboardingCategoryAttempt
        if(attempted!=null && (attempted.owner!=expected || attempted.categories!=c))
            fail(AccountIssue.UNCONFIRMED_WRITE)
        // Retain the exact attempt session for a verification-only retry.
        // Do not rotate credentials first and accidentally lose its fence.
        val s=if(attempted!=null)decode(attempted.session) else active(expected)
        val exact=attempted?.session ?:vault.load() ?:fail(AccountIssue.UNAUTHORIZED)
        androidOnboardingCheck(exact,s,stillCurrent)
        androidOnboardingPending=null
        // Never modify an account which has already completed onboarding.
        if(androidOnboardingProfileRead(exact,s,stillCurrent).onboarded)fail(AccountIssue.UNCONFIRMED_WRITE)
        if(attempted==null){
            val body=buildJsonObject {
                put("p_user_id",s.account.userId)
                put("p_categories",buildJsonArray{c.forEach{add(it)}})
            }
            androidOnboardingCheck(exact,s,stillCurrent)
            val marker=AndroidOnboardingCategoryAttempt(expected,exact,c.toList())
            androidOnboardingCategoryAttempt=marker
            val reply=androidOnboardingMutation(exact,s,stillCurrent,AccountRequest(
                "POST","rest/v1/rpc/replace_user_categories",emptyMap(),body.toString(),s.access))
            if(reply.status in 200..299){if(reply.json.trim() !in setOf("","null"))fail(AccountIssue.UNCONFIRMED_WRITE)}
            else if(reply.status!=0 && reply.status<500){
                // A definite HTTP rejection is not an ambiguous mutation.
                if(androidOnboardingCategoryAttempt===marker)androidOnboardingCategoryAttempt=null
                androidOnboardingStatus(reply.status)
            }
        }
        // A normal acknowledgement and an uncertain prior dispatch are
        // reconciled by the same exact owner-scoped read; a later tap after an
        // unconfirmed result is verify-only, never another replacement.
        androidOnboardingCategories(exact,s,c,stillCurrent)
        val receipt=AndroidOnboardingPreparation(expected,c.toList())
        androidOnboardingCategoryAttempt=null
        androidOnboardingPending=AndroidOnboardingPending(receipt,exact)
        receipt
    }
    internal suspend fun discardAndroidOnboarding(receipt:AndroidOnboardingPreparation):Boolean=mutex.withLock{
        val pending=androidOnboardingPending ?:return@withLock true
        if(pending.receipt!==receipt || pending.dispatched)return@withLock false
        androidOnboardingPending=null
        true
    }
    internal suspend fun completeAndroidOnboardingFor(receipt:AndroidOnboardingPreparation,
        choice:AndroidOnboardingChoice,expected:String,stillCurrent:()->Boolean):AccountProfile=mutex.withLock {
        val pending=androidOnboardingPending?.takeIf{it.receipt===receipt && receipt.owner==expected}
            ?:fail(AccountIssue.UNAUTHORIZED)
        val s=decode(pending.session)
        androidOnboardingCheck(pending.session,s,stillCurrent)
        if(s.account.userId!=expected || pending.choice?.let{it!=choice}==true)fail(AccountIssue.UNAUTHORIZED)
        pending.choice=choice
        androidOnboardingCategories(pending.session,s,receipt.categories,stillCurrent)
        val previous=androidOnboardingProfileRead(pending.session,s,stillCurrent)
        // An earlier, uncertain PATCH may already have committed. A fresh
        // explicit check of the same choice can prove completion without resend.
        if(previous.onboarded){
            androidOnboardingPending=null;return@withLock previous
        }
        if(pending.dispatched)fail(AccountIssue.UNCONFIRMED_WRITE)
        val body=buildJsonObject{put("onboarding_completed",true)}
        val request=AccountRequest("PATCH","rest/v1/profiles",
            mapOf("user_id" to "eq."+expected,"onboarding_completed" to "eq.false",
                "select" to "user_id,display_name,location,bio,onboarding_completed"),
            body.toString(),s.access,"return=representation")
        androidOnboardingCheck(pending.session,s,stillCurrent)
        pending.dispatched=true
        val reply=androidOnboardingMutation(pending.session,s,stillCurrent,request)
        val confirmed=when {
            reply.status in 200..299 -> androidOnboardingProfile(reply.json,expected)
            reply.status==0 || reply.status>=500 -> androidOnboardingProfileRead(pending.session,s,stillCurrent)
            else -> androidOnboardingStatus(reply.status)
        }
        if(!confirmed.onboarded)fail(AccountIssue.UNCONFIRMED_WRITE)
        androidOnboardingCheck(pending.session,s,stillCurrent)
        androidOnboardingPending=null
        confirmed
    }
    private suspend fun androidOnboardingCheck(exact:String,s:Session,current:()->Boolean){
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        if(vault.load()!=exact || decode(exact).access!=s.access || s.expires<=life.nowEpochSeconds()){
            // A token refresh or an externally changed vault is not proof an
            // uncertain request never committed. Only explicit install/logout
            // retires held attempts; a non-dispatched preparation may expire.
            if(androidOnboardingPending?.session==exact && androidOnboardingPending?.dispatched==false)
                androidOnboardingPending=null
            fail(AccountIssue.UNAUTHORIZED)
        }
        if(!current())fail(AccountIssue.UNAUTHORIZED)
    }
    private fun androidOnboardingStatus(status:Int):Nothing=fail(when(status){
        401,403->AccountIssue.UNAUTHORIZED
        429->AccountIssue.RATE_LIMIT
        else->AccountIssue.UNAVAILABLE
    })
    private suspend fun androidOnboardingMutation(exact:String,s:Session,current:()->Boolean,
        request:AccountRequest):AccountReply{
        androidOnboardingCheck(exact,s,current)
        val reply=try{whileCurrent(exact){wire.send(request)}}
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:AccountProblem){throw e}
        catch(_:Exception){AccountReply(0,"")}
        androidOnboardingCheck(exact,s,current)
        return reply
    }
    private suspend fun androidOnboardingRead(exact:String,s:Session,current:()->Boolean,
        path:String,query:Map<String,String>):String {
        androidOnboardingCheck(exact,s,current)
        val reply=whileCurrent(exact){wire.send(AccountRequest("GET",path,query,null,s.access))}
        androidOnboardingCheck(exact,s,current)
        if(reply.status!=200)androidOnboardingStatus(reply.status)
        return reply.json
    }
    private fun androidOnboardingRows(raw:String):List<JsonObject>{
        return runCatching{StrictAndroidOnboardingRows(raw).decode()}.getOrElse{fail(AccountIssue.UNCONFIRMED_WRITE)}
    }
    private fun androidOnboardingProfile(raw:String,expected:String):AccountProfile {
        val row=androidOnboardingRows(raw).singleOrNull() ?:fail(AccountIssue.UNCONFIRMED_WRITE)
        if(row.keys!=setOf("user_id","display_name","location","bio","onboarding_completed") ||
            row["user_id"]!=JsonPrimitive(expected) ||
            row["onboarding_completed"] !in setOf(JsonPrimitive(true),JsonPrimitive(false)))
            fail(AccountIssue.UNCONFIRMED_WRITE)
        val profile=profiles(raw,expected).singleOrNull() ?:fail(AccountIssue.UNCONFIRMED_WRITE)
        val name=row["display_name"] as? JsonPrimitive ?:fail(AccountIssue.UNCONFIRMED_WRITE)
        if(!name.isString || name.content.isBlank())fail(AccountIssue.UNCONFIRMED_WRITE)
        for(key in listOf("location","bio")){
            val value=row[key] as? JsonPrimitive ?:fail(AccountIssue.UNCONFIRMED_WRITE)
            if(value!==JsonNull && !value.isString)fail(AccountIssue.UNCONFIRMED_WRITE)
        }
        return profile
    }
    private suspend fun androidOnboardingProfileRead(exact:String,s:Session,current:()->Boolean):AccountProfile =
        androidOnboardingProfile(androidOnboardingRead(exact,s,current,"rest/v1/profiles",
            mapOf("select" to "user_id,display_name,location,bio,onboarding_completed",
                "user_id" to "eq."+s.account.userId,"limit" to "2")),s.account.userId)
    private suspend fun androidOnboardingCategories(exact:String,s:Session,expected:List<String>,current:()->Boolean){
        val rows=androidOnboardingRows(androidOnboardingRead(exact,s,current,"rest/v1/user_categories",
            mapOf("select" to "user_id,category","user_id" to "eq."+s.account.userId)))
        val categories=rows.map{row->
            if(row.keys!=setOf("user_id","category") || row["user_id"]!=JsonPrimitive(s.account.userId))
                fail(AccountIssue.UNCONFIRMED_WRITE)
            val value=row["category"] as? JsonPrimitive ?:fail(AccountIssue.UNCONFIRMED_WRITE)
            if(!value.isString)fail(AccountIssue.UNCONFIRMED_WRITE)
            value.content
        }
        if(categories.size!=expected.size || categories.distinct().size!=categories.size ||
            categories.toSet()!=expected.toSet())fail(AccountIssue.UNCONFIRMED_WRITE)
    }

    suspend fun onboard(categories:List<String>) = onboardFor(categories,null)
    internal suspend fun onboardFor(categories:List<String>,expected:String?) = mutex.withLock {
        val c=categories.distinct()
        if(c.isEmpty() || !AccountRules.interests.containsAll(c)) fail(AccountIssue.INVALID_INTERESTS)
        val s=active(expected)
        call("POST","rest/v1/rpc/replace_user_categories",buildJsonObject { put("p_user_id",s.account.userId);put("p_categories",buildJsonArray { c.sorted().forEach { add(it) } }) },s.access)
        val r=profiles(call("PATCH","rest/v1/profiles",buildJsonObject { put("onboarding_completed",true) },s.access,mapOf("user_id" to "eq."+s.account.userId),"return=representation"),s.account.userId)
        if(r.singleOrNull()?.onboarded != true) fail(AccountIssue.UNCONFIRMED_WRITE)
    }
}
