package app.hypou.account

import io.ktor.http.Url
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.io.encoding.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Neither a nonce nor a decoded token identifies a member. Only the shared service's authenticated
 * exchange and owner-matching profile can do so. These checks are preflight only. */
internal object AndroidSocialPolicy {
    private val client = Regex("[0-9]+-[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com")
    private val nonce = Regex("[a-f0-9]{64}")
    private val originPattern = Regex("https://[a-z0-9]([a-z0-9.-]*[a-z0-9])?")
    fun googleEnabled(enabled:Boolean, webId:String):Boolean = enabled && webId.length<=256 && client.matches(webId)
    fun makeNonce():String = hex(ByteArray(32).also { SecureRandom().nextBytes(it) })
    private fun hex(bytes:ByteArray):String = bytes.joinToString("") { (it.toInt() and 255).toString(16).padStart(2,'0') }
    fun challenge(raw:String):String {
        require(nonce.matches(raw));return hex(MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.US_ASCII)))
    }
    fun hasExpectedNonce(token:String, challenge:String):Boolean = runCatching {
        require(token.length in 3..16384 && nonce.matches(challenge))
        val parts=token.split('.')
        require(parts.size==3 && parts.all { it.isNotEmpty() && it.all { char -> char in 'a'..'z'||char in 'A'..'Z'||char in '0'..'9'||char=='_'||char=='-' } })
        val payload=Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(parts[1]).decodeToString(throwOnInvalidSequence=true)
        Json.parseToJsonElement(payload).jsonObject["nonce"]?.jsonPrimitive?.content == challenge
    }.getOrDefault(false)
    fun browserEnabled(enabled:Boolean,origin:String) = enabled && origin.length<=253 && originPattern.matches(origin)
    /** Only the existing shared AccountHttp-generated Apple URL is accepted. No caller URL,
     * external arbitrary redirect, broad scheme filter or token-in-fragment accepted. */
    fun acceptsAppleAuth(origin:String, raw:String):Boolean = runCatching {
        require(browserEnabled(true,origin) && raw.length<=4096 && raw.none { it.isISOControl() || it=='\\' })
        val uri=URI(raw)
        require(uri.scheme=="https" && uri.rawAuthority==origin.substringAfter("://") && uri.rawPath=="/auth/v1/authorize" &&
            uri.rawUserInfo==null && uri.port == -1 && uri.rawFragment==null)
        val params=Url(raw).parameters
        require(params.names()==setOf("provider","redirect_to","code_challenge_method","code_challenge"))
        require(params.getAll("provider")==listOf("apple") && params.getAll("redirect_to")==listOf(NativePreviewRedirect.url("explorar")) &&
            params.getAll("code_challenge_method")==listOf("s256"))
        val pkce=params.getAll("code_challenge")?.singleOrNull() ?: return@runCatching false
        Regex("[A-Za-z0-9_-]{43}").matches(pkce)
    }.getOrDefault(false)
}
