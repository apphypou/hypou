package app.hypou.nativepreview

import app.hypou.account.NativePreviewRedirect
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest

/** Exact preview callback only. This is not authorization; the shared AccountEmailLinks
 * still checks the persisted owner, route, purpose, expiry, verifier and single-use exchange. */
internal object AccountCallbackPolicy {
    private fun decoded(raw:String?):Pair<String,String>? {
        if(raw==null || !NativePreviewRedirect.accepts(raw))return null
        return runCatching {
            val uri=URI(raw)
            val query=uri.rawQuery ?: return null
            if(!query.startsWith("code=") || '&' in query)return null
            val code=URLDecoder.decode(query.removePrefix("code="),"UTF-8")
            if(code.isBlank() || code.length>2048 || code.any(Char::isISOControl))return null
            uri.rawPath to code
        }.getOrNull()
    }
    fun accepts(raw:String?):Boolean=decoded(raw)!=null
    /** Equivalent percent-encoded values must not re-enqueue the same callback.
     * The fixed canonical route is distinct; the separator cannot occur in a valid code.
     * Return only the hash, never a decoded token or raw URL. */
    internal fun fingerprint(raw:String?):String? {
        val (path,code)=decoded(raw) ?:return null
        return MessageDigest.getInstance("SHA-256")
            .digest(("hypou.android.callback.v1:"+path+"\u0000"+code).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
    }
    /** Session slot uses normalized host <=63 chars. A 64-char digest is disjoint from
     * every allowed session namespace; binds PKCE material to this exact staging origin. */
    fun pendingNamespace(origin:String):String = MessageDigest.getInstance("SHA-256")
        .digest(("hypou.android.pkce.v1:"+origin).toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 255) }
}
/** Deliberately not a data class: no generated toString exposing the one-shot code. */
internal class AccountCallbackDelivery(val raw:String)

/** One callback at a time, and suppress identical delivery replays even if Compose has
 * not observed the intermediate null. Only bounded in-memory hashes; the shared PKCE
 * vault remains the authoritative one-use guard across process death. */
internal class AccountCallbackGate {
    private val recent=LinkedHashSet<String>()
    fun admit(raw:String?,busy:Boolean):AccountCallbackDelivery? {
        if(busy)return null
        val fingerprint=AccountCallbackPolicy.fingerprint(raw) ?:return null
        val accepted=requireNotNull(raw)
        if(!recent.add(fingerprint))return null
        if(recent.size>32)recent.remove(recent.first())
        return AccountCallbackDelivery(accepted)
    }
}
