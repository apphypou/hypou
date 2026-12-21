package app.hypou.account

import io.ktor.http.Url
import kotlinx.serialization.json.*

/** These routes belong to THIS dev host, not the existing distributed Capacitor app. */
object NativePreviewRedirect {
    const val scheme="app.hypou.nativepreview"
    const val authority="auth-callback"
    internal fun url(route:String):String {
        require(route in setOf("onboarding","reset-password","explorar"))
        return "$scheme://$authority/$route"
    }
    fun accepts(raw:String):Boolean {
        if(raw.length>4096 || '#' in raw || raw.any{it.isISOControl() || it=='\\'})return false
        return raw.substringBefore('?') in setOf(url("onboarding"),url("reset-password"),url("explorar"))
    }
}

/** Use an independent, project-scoped secure store, never the active session slot. */
class AccountPKCE(val verifier:String,val challenge:String)
fun interface AccountPKCEFactory { @Throws(Exception::class) fun make():AccountPKCE }
internal class VerifiedCallback(val code:String,val verifier:String,val purpose:CodePurpose)
class AccountEmailLinks(private val pending:AccountVault,private val factory:AccountPKCEFactory) {
    internal fun forget(){pending.store(null)}
    internal fun start(p:CodePurpose,owner:String?,now:Long,route:String = if(p==CodePurpose.RECOVERY)"reset-password" else "onboarding"):String {
        val pair=factory.make()
        require(Regex("[a-zA-Z0-9._~-]{43,128}").matches(pair.verifier) && Regex("[A-Za-z0-9_-]{43}").matches(pair.challenge))
        pending.store(buildJsonObject { put("purpose",p.wire);put("route",route);put("scheme",NativePreviewRedirect.scheme);put("verifier",pair.verifier);put("issued",now);owner?.let {put("owner",it)} }.toString())
        return pair.challenge
    }
    internal fun consume(raw:String,owner:String?,now:Long):VerifiedCallback {
        if(!NativePreviewRedirect.accepts(raw))fail(AccountIssue.INVALID_CODE)
        // Only exact custom-scheme callbacks owned by this app; reject arbitrary navigation query/redirects.
        val path=raw.substringBefore('?')
        val p=when(path){NativePreviewRedirect.url("onboarding"),NativePreviewRedirect.url("explorar")->CodePurpose.SIGNUP;NativePreviewRedirect.url("reset-password")->CodePurpose.RECOVERY;else->fail(AccountIssue.INVALID_CODE)}
        val query=Url(raw).parameters
        val code=query.getAll("code")?.singleOrNull()?.takeIf { it.isNotBlank() && it.length<=2048 && it.none(Char::isISOControl) } ?: fail(AccountIssue.INVALID_CODE)
        if(query.names()!=setOf("code"))fail(AccountIssue.INVALID_CODE)
        val data=pending.load()?.let {Json.parseToJsonElement(it).jsonObject} ?: fail(AccountIssue.UNAUTHORIZED)
        val issued=data["issued"]?.jsonPrimitive?.longOrNull ?: fail(AccountIssue.UNAUTHORIZED)
        if(now<issued || now-issued>24*60*60){forget();fail(AccountIssue.UNAUTHORIZED)}
        if(data["scheme"]?.jsonPrimitive?.content!=NativePreviewRedirect.scheme || data["route"]?.jsonPrimitive?.content!=path.substringAfterLast('/') || data["owner"]?.jsonPrimitive?.content!=owner || data["purpose"]?.jsonPrimitive?.content!=p.wire)fail(AccountIssue.UNAUTHORIZED)
        val verifier=data["verifier"]?.jsonPrimitive?.content ?: fail(AccountIssue.UNAUTHORIZED)
        forget() // consume before exchanging; interrupted/replayed delivery cannot exchange twice.
        return VerifiedCallback(code,verifier,p)
    }
}
