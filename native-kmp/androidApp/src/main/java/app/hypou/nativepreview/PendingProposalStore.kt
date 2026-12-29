package app.hypou.nativepreview

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import app.hypou.bridge.ProposalTarget
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val reminderUUID=Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

/**
 * Local correlation only, NOT JWT authentication. Caller uses the token from the existing
 * admitted, owner-scoped HostMember. Supabase session_id is a UUID stable across refresh
 * and unique per sign-in. Never persist or return the token itself, and never authorize a server write here.
 */
internal fun proposalReminderSession(token:String,expectedOwner:String):String? = try {
    val parts=token.takeIf{it.length<=65536}?.split('.') ?: emptyList()
    if(parts.size!=3 || parts.any{it.isEmpty() || it.any{c->c !in 'A'..'Z' && c !in 'a'..'z' && c !in '0'..'9' && c!='_' && c!='-'}})null
    else {
        val flags=Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        val payload=Base64.decode(parts[1],flags)
        if(Base64.encodeToString(payload,flags)!=parts[1])null
        else {
            val json=Json.parseToJsonElement(payload.toString(Charsets.UTF_8)) as? JsonObject
            fun claim(key:String)=(json?.get(key) as? JsonPrimitive)?.takeIf{it.isString}?.content
            val sub=claim("sub")
            if(sub!=expectedOwner || !reminderUUID.matches(expectedOwner) || claim("role")!="authenticated")null
            else claim("session_id")?.takeIf(reminderUUID::matches)
        }
    }
}catch(_:Exception){null}

/**
 * Private singleton slot with owner + authenticated session UUID + listing/seller UUIDs +
 * attempt bit. No names, message, price, selected items, tokens or request body. Old v1
 * owner-only records are unverifiable and discarded. The MarketOutbox remains authoritative.
 */
internal class PendingProposalStore(private val prefs:SharedPreferences) {
    constructor(context:Context):this(context.applicationContext.getSharedPreferences("hypou-native-settings",Context.MODE_PRIVATE))
    private companion object {
        const val KEY="hypou:pending-like-item"
        const val DISABLED="hypou:disable-pending-resume"
    }
    // Main-thread host only. If deletion fails, suppress the retired binding in this process.
    // A failed durable deletion is NOT proven across process death within an unchanged Auth session.
    private val retired=mutableSetOf<Pair<String,String>>()
    private data class Entry(val owner:String,val session:String,val draft:PendingProposalReminder)
    private fun owner(raw:String)=raw.lowercase().takeIf(reminderUUID::matches)
    private fun binding(ownerId:String,sessionId:String?)=owner(ownerId)?.let{who->
        sessionId?.takeIf(reminderUUID::matches)?.let{who to it}
    }
    private fun encode(owner:String,session:String,draft:PendingProposalReminder)="v2|"+owner+"|"+session+"|"+draft.target.listingID+"|"+draft.target.sellerID+"|"+(if(draft.attempted)"1" else "0")
    private fun decode(raw:String):Entry? {
        val f=raw.split('|')
        if(f.size!=6 || f[0]!="v2" || !f.subList(1,5).all(reminderUUID::matches) || f[5] !in listOf("0","1"))return null
        val target=ProposalTarget.checked(f[3],f[4],f[1]) ?: return null
        val entry=Entry(f[1],f[2],PendingProposalReminder(target,f[5]=="1"))
        return entry.takeIf{encode(it.owner,it.session,it.draft)==raw}
    }
    fun enabled():Boolean?=try{!prefs.getBoolean(DISABLED,false)}catch(_:Exception){null}
    private fun remove():Boolean=try{prefs.edit().remove(KEY).commit() && !prefs.contains(KEY)}catch(_:Exception){false}
    /** A disable or re-enable is one atomic preference edit, never enables an old slot after a failed clear. */
    fun setReminderDisabled(disabled:Boolean):Boolean=try{
        prefs.edit().putBoolean(DISABLED,disabled).remove(KEY).commit() && enabled()==!disabled && !prefs.contains(KEY)
    }catch(_:Exception){false}
    /** Called only after the host admitted this exact owner and current authenticated session. */
    fun load(ownerId:String,sessionId:String?):PendingProposalReminder? {
        val who=binding(ownerId,sessionId) ?: return null
        return try {
            if(enabled()!=true){remove();return null}
            if(who in retired){clear(ownerId,sessionId);return null}
            val raw=prefs.getString(KEY,null) ?: return null
            val entry=decode(raw)
            if(entry==null || entry.owner!=who.first || entry.session!=who.second){remove();null}
            else entry.draft
        }catch(_:Exception){remove();null}
    }
    /** Exact committed local receipt; never treat an unconfirmed bit as safe to send. */
    fun save(ownerId:String,sessionId:String?,draft:PendingProposalReminder):Boolean {
        val who=binding(ownerId,sessionId) ?: return false
        if(enabled()!=true || ProposalTarget.checked(draft.target.listingID,draft.target.sellerID,who.first)==null)return false
        val value=encode(who.first,who.second,draft)
        return try {
            val saved=prefs.edit().putString(KEY,value).commit() && prefs.getString(KEY,null)==value
            if(saved)retired.remove(who)
            saved
        }catch(_:Exception){false}
    }
    /** A late old owner OR old login cannot delete the newer login's slot. */
    fun clear(ownerId:String,sessionId:String?):Boolean {
        val who=binding(ownerId,sessionId)
        return try {
            val raw=prefs.getString(KEY,null) ?: return true
            if(who==null)return false
            val existing=decode(raw)
            if(existing!=null && (existing.owner!=who.first || existing.session!=who.second))true else remove()
        }catch(_:Exception){false}
    }
    fun retire(ownerId:String,sessionId:String?) {
        val who=binding(ownerId,sessionId) ?: return
        retired+=who
        clear(ownerId,sessionId)
    }
}
