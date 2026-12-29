package app.hypou.account

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.*

/** Display-only own public-profile data, never any AccountProfile/session fields. */
internal data class OwnPublicProfileShare(val owner:String,val title:String,val text:String,val url:String)
private val unsafePublicName=Regex("[a-z][a-z0-9+.-]*://|(?:access_token|refresh_token|token)=|www\\.",RegexOption.IGNORE_CASE)
private val obviousPublicDomain=Regex("(^|[^A-Za-z0-9-])(?:[A-Za-z0-9-]+\\.)+[A-Za-z]{2,63}($|[^A-Za-z0-9-])",RegexOption.IGNORE_CASE)

/** This receipt is exactly one JSON array containing one two-string-field object.
 * Scan the small fixed grammar and decode each quoted JSON token with kotlinx.
 * The full-object JSON parser would otherwise collapse duplicate keys. */
private class OwnPublicShareRow(private val raw:String) {
    private var at=0
    private fun whitespace(){while(at<raw.length && raw[at] in " \t\r\n")at++}
    private fun punctuation(value:Char):Boolean {
        whitespace()
        if(raw.getOrNull(at)!=value)return false
        at++;return true
    }
    private fun string():String? {
        whitespace()
        if(raw.getOrNull(at)!='"')return null
        val begin=at++
        while(at<raw.length){
            val ch=raw[at++]
            if(ch=='\\'){
                if(at>=raw.length)return null
                at++ // JSON token decoder validates the escape and its Unicode digits.
            } else if(ch=='"'){
                return try {
                    (Json.parseToJsonElement(raw.substring(begin,at)) as? JsonPrimitive)
                        ?.takeIf{it.isString}?.content
                } catch(_:SerializationException){null}
                  catch(_:IllegalArgumentException){null}
            } else if(ch<' ')return null
        }
        return null
    }
    fun exact():Map<String,String>? {
        if(!punctuation('[') || !punctuation('{'))return null
        val result=mutableMapOf<String,String>()
        repeat(2){index->
            val key=string() ?:return null
            if(key !in setOf("user_id","display_name") || key in result || !punctuation(':'))return null
            val value=string() ?:return null
            result[key]=value
            if(index==0 && !punctuation(','))return null
        }
        if(!punctuation('}') || !punctuation(']'))return null
        whitespace()
        return result.takeIf{at==raw.length}
    }
}

/** Public view must confirm the exact selected owner in a single successful row.
 * No private-profile fallback, extra/duplicate fields, coercion or stale data. */
internal fun parseOwnPublicProfileShare(expected:String,reply:AccountReply):OwnPublicProfileShare? {
    if(expected!=expected.lowercase() || !userID.matches(expected) || reply.status!=200 ||
        reply.json.length !in 1..2048)return null
    val row=OwnPublicShareRow(reply.json).exact() ?:return null
    if(row["user_id"]!=expected)return null
    val name=row["display_name"] ?:return null
    if(name!=name.trim() || name.length !in 1..80 || name.any{it.isISOControl()} ||
        (unsafePublicName.containsMatchIn(name) || obviousPublicDomain.containsMatchIn(name)))return null
    return OwnPublicProfileShare(expected,name+" — HYPOU","Veja meu perfil e meus itens no HYPOU.",
        "https://app.hypou.app/usuario/"+expected)
}
