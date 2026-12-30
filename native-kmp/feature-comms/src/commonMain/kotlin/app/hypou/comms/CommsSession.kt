package app.hypou.comms

data class ChatPageKey(val stamp: String, val id: String)
data class CommsThread(val id: String, val name: String, val lastStamp: String, val unread: Int)
data class CommsMessage(val id: String, val thread: String, val sender: String, val stamp: String, val text: String, val kind: String, val deleted: Boolean, val request: String?, val mediaRef:String?=null, val readAt:String?=null) {
    fun caption(): String = when {
        deleted -> "Mensagem excluída"
        kind == "text" || kind == "system" -> text
        kind == "image" -> "Foto"
        kind == "audio" -> "Mensagem de áudio"
        kind == "video" -> "Vídeo"
        else -> "Mensagem não compatível"
    }
}
data class PendingSend(val account: String, val thread: String, val request: String, val content: String)
data class PageRequest(val generation: Long, val sequence: Long, val thread: String?, val cursor: ChatPageKey?, val older: Boolean)
data class ChatSnapshot(
    val threads: List<CommsThread>, val messages: List<CommsMessage>, val thread: String?,
    val mayLoadThreads: Boolean, val mayLoadMessages: Boolean, val pending: PendingSend?, val terms: Boolean?
)

private val uuidPattern = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
/** DB timestamptz is UTC. Pad fractional seconds so that .1 and .100000 compare equally. */
private fun utcSortKey(v: String): String {
    val fraction = v.drop(19).removePrefix(".").takeWhile { it in '0'..'9' }.take(6)
    return v.take(19) + fraction.padEnd(6,'0')
}
private fun validId(id:String):Boolean = uuidPattern.matches(id)
private fun sanitize(raw:String):String = raw.trim { it.isWhitespace() || it == '\uFEFF' || it == '\u200B' }
private fun scalarCount(s:String):Int = s.indices.count { i -> !(i>0 && s[i] in '\uDC00'..'\uDFFF' && s[i-1] in '\uD800'..'\uDBFF') }

/**
 * Main-thread-confined reducer for Compose and SwiftUI. Never stores credentials or calls a service.
 * Generation fences stale responses on back, foreground and logout. Drafts are in-memory and
 * scoped to account and conversation; ambiguous network retries retain exactly one request UUID.
 */
class CommsSession(val account:String) {
    init { require(validId(account)) }
    private var active = true
    private var generation = 0L
    private var sequence = 0L
    private val expected = mutableMapOf<String,Long>()
    private var selected:String? = null
    private var terms:Boolean? = null
    var archived:Boolean = false
        private set
    fun showArchive(value:Boolean):Boolean {
        if(!active || selected!=null || value==archived)return false
        generation++;expected.clear();archived=value;inbox=emptyList();inboxOlder=null;return true
    }
    private var inbox = listOf<CommsThread>()
    private var rows = listOf<CommsMessage>()
    private var inboxOlder:ChatPageKey? = null
    private var messageOlder:ChatPageKey? = null
    private val outbox = mutableMapOf<String,PendingSend>()
    fun snapshot() = ChatSnapshot(inbox, rows, selected, inboxOlder!=null, messageOlder!=null, outbox[selected], terms)
    fun setTerms(accepted:Boolean?) { if(active) terms = accepted }
    fun open(id:String):Boolean {
        if(!active || !validId(id)) return false
        generation++; expected.clear(); selected=id.lowercase(); rows=emptyList(); messageOlder=null; return true
    }
    /** Caller has the exact personal archive receipt; evict that inbox row only.
     * Pending message attempts/history are not acknowledged or discarded. */
    internal fun confirmArchiveReceipt(id:String):Boolean {
        if(!active || archived || !validId(id) || selected!=id.lowercase())return false
        inbox=inbox.filterNot{it.id.equals(id,true)}
        return true
    }
    fun back() { generation++; expected.clear(); selected=null; rows=emptyList(); messageOlder=null }
    fun foreground() { generation++; expected.clear(); terms=null; rows=emptyList(); messageOlder=null }
    fun logout() { back(); active=false; terms=null; inbox=emptyList(); inboxOlder=null; outbox.clear() }
    fun inboxPage(older:Boolean):PageRequest? = begin(null,older,inboxOlder)
    fun messagePage(older:Boolean):PageRequest? = selected?.let { begin(it,older,messageOlder) }
    private fun lane(thread:String?,older:Boolean) = (thread ?: "inbox") + if(older) ":older" else ":head"
    private fun begin(thread:String?,older:Boolean,cursor:ChatPageKey?):PageRequest? {
        if(!active || (older && cursor==null)) return null
        val key=lane(thread,older)
        if(older && expected[key]!=null) return null
        sequence++; expected[key]=sequence
        return PageRequest(generation,sequence,thread,if(older)cursor else null,older)
    }
    private fun current(r:PageRequest):Boolean {
        val key=lane(r.thread,r.older)
        return active && r.generation==generation && (r.thread==null || r.thread==selected) && expected[key]==r.sequence
    }
    fun fail(r:PageRequest) { if(current(r)) expected.remove(lane(r.thread,r.older)) }
    /** A current 401/403 is authoritative, unlike a transient failure. Retain the route for
     * an explicit retry, never old private rows, drafts, receipts or a pending automatic send. */
    fun denyRead(r:PageRequest):Boolean {
        if(!current(r))return false
        retirePrivate();return true
    }
    fun retirePrivate(){
        if(!active)return
        generation++;expected.clear();terms=null;rows=emptyList();inbox=emptyList()
        messageOlder=null;inboxOlder=null;outbox.clear()
    }
    fun inboxResult(r:PageRequest, page:List<CommsThread>):Boolean {
        if(!current(r) || r.thread!=null || page.any{!validId(it.id)}) return false
        expected.remove(lane(null,r.older))
        if(!r.older) expected.remove(lane(null,true))
        inbox=((if(r.older)inbox else emptyList()) + page).distinctBy{it.id.lowercase()}
        inboxOlder=page.lastOrNull()?.takeIf{page.size==30}?.let{ChatPageKey(it.lastStamp,it.id)}
        return true
    }
    /** Replace an already paged inbox with freshly re-read consecutive canonical pages, not
     * just page one. Older rows absent from that window must not survive an archive/match change. */
    fun inboxWindow(r:PageRequest,page:List<CommsThread>,lastPageSize:Int):Boolean {
        if(r.older || r.thread!=null || !current(r) || lastPageSize !in 0..30 ||
            page.size<lastPageSize || (page.size-lastPageSize)%30!=0 || page.any{!validId(it.id)})return false
        expected.remove(lane(null,false));expected.remove(lane(null,true))
        inbox=page.distinctBy{it.id.lowercase()}
        inboxOlder=page.lastOrNull()?.takeIf{lastPageSize==30}?.let{ChatPageKey(it.lastStamp,it.id)}
        return true
    }
    fun messageResult(r:PageRequest,page:List<CommsMessage>):Boolean {
        if(!current(r) || r.thread==null || page.any{ !validId(it.id) || !it.thread.equals(r.thread,true) }) return false
        expected.remove(lane(r.thread,r.older))
        val priorEmpty=rows.isEmpty()
        // >50 unseen messages: don't join disjoint windows and silently make the gap unreachable.
        val gap = !r.older && !priorEmpty && page.size==50 && page.none { fresh -> rows.any { it.id.equals(fresh.id,true) } }
        if(gap) { rows=emptyList(); expected.remove(lane(r.thread,true)) }
        val safePage = if(r.older) page.filter { older -> rows.none { it.id.equals(older.id,true) } } else page
        merge(safePage)
        if(priorEmpty || r.older || gap) messageOlder=page.lastOrNull()?.takeIf{page.size==50}?.let{ChatPageKey(it.stamp,it.id)}
        return true
    }
    /** Reconcile only IDs that were already visible in this thread outside the latest page.
     * Absence after an authorized scoped lookup evicts that row. Keep the history cursor:
     * the separately checked rows are not a pagination result. */
    fun messageRefresh(r:PageRequest,head:List<CommsMessage>,requested:List<String>,history:List<CommsMessage>):Boolean {
        if(r.older || r.thread==null || !current(r) || head.size>50)return false
        val ids=requested.map{it.lowercase()}.toSet();val fresh=head.map{it.id.lowercase()}.toSet()
        val seen=rows.map{it.id.lowercase()}.toSet()
        if(ids.size!=requested.size || fresh.size!=head.size || ids.any{!validId(it)||it !in seen||it in fresh} ||
            history.any{!it.thread.equals(r.thread,true)||it.id.lowercase() !in ids} || history.distinctBy{it.id.lowercase()}.size!=history.size)return false
        if(!messageResult(r,head))return false
        val live=history.map{it.id.lowercase()}.toSet()
        rows=rows.filter{it.id.lowercase() !in ids || it.id.lowercase() in live}
        val retained=rows.map{it.id.lowercase()}.toSet()
        merge(history.filter{it.id.lowercase() in retained})
        return true
    }
    private fun merge(page:List<CommsMessage>) {
        val known=rows.associateByTo(mutableMapOf()){it.id.lowercase()}
        for(item in page){
            val key=item.id.lowercase();val old=known[key]
            // A stale refetch cannot resurrect a deletion or turn a read receipt into unread.
            known[key]=when {
                old?.deleted==true && !item.deleted -> old
                item.deleted -> item.copy(text="",mediaRef=null,readAt=item.readAt?:old?.readAt)
                old?.readAt!=null && item.readAt==null -> item.copy(readAt=old.readAt)
                else -> item
            }
        }
        rows=known.values.sortedWith(compareBy({utcSortKey(it.stamp)},{it.id.lowercase()}))
        val pending=outbox[selected] ?: return
        if(page.any{matches(pending,it)}) outbox.remove(pending.thread)
    }
    fun prepareSend(text:String,requestID:String):PendingSend? {
        val thread=selected ?: return null
        val normalized=sanitize(text)
        if(!active || terms!=true || !validId(requestID) || normalized.isEmpty() || scalarCount(normalized)>4000) return null
        outbox[thread]?.let {return if(it.content==normalized) it else null}
        return PendingSend(account,thread,requestID.lowercase(),normalized).also{outbox[thread]=it}
    }
    private fun matches(p:PendingSend,m:CommsMessage) = validId(m.id) && m.thread.equals(p.thread,true) && m.sender.equals(account,true) &&
        m.request.equals(p.request,true) && m.kind=="text" && (m.deleted || m.text==p.content)
    fun confirm(p:PendingSend,m:CommsMessage):Boolean {
        if(!active || p.account!=account || outbox[p.thread]!=p || !matches(p,m)) return false
        outbox.remove(p.thread); if(selected==p.thread) merge(listOf(m)); return true
    }
    /** Recovery is never a send. Only the same admitted owner/thread, accepted terms,
     * canonical request, and exact normalized body can be restored. */
    fun restorePending(p:PendingSend):Boolean {
        val thread=selected ?: return false
        if(!active || terms!=true || p.account!=account || p.thread!=thread || !validId(p.request) ||
            p.request!=p.request.lowercase() || p.content!=sanitize(p.content) || p.content.isEmpty() ||
            scalarCount(p.content)>4000)return false
        val existing=outbox[thread]
        if(existing!=null)return existing==p
        outbox[thread]=p;return true
    }
    fun discardPending(p:PendingSend):Boolean {
        if(!active || selected!=p.thread || outbox[p.thread]!=p)return false
        outbox.remove(p.thread);return true
    }
    fun retry():PendingSend? = if(active && terms==true) outbox[selected] else null
    fun notification(type:String,id:String?):String? =
        if(active && type in setOf("message","call","missed_call") && id!=null && validId(id)) id.lowercase() else null
}
