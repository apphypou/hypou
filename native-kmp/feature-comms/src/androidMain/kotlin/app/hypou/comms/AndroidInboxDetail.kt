package app.hypou.comms

/** Android projection of conversation_page; media references and signed URLs never enter the preview. */
internal data class AndroidInboxDetail(val thread: CommsThread, val preview: String?,val newHypeTitle:String?=null) {
    companion object {
        // Only explicit JSON nulls and the accepted lifecycle prove a personal new Hype.
        // Unknown/malformed metadata belongs in the normal inbox, never an invented new Hype.
        fun newHypeTitle(matchStatus:String?,messageNull:Boolean,openedNull:Boolean,itemName:String?):String? =
            if(matchStatus=="accepted" && messageNull && openedNull) itemName?.takeIf{it.isNotBlank()} ?: "Item" else null
        fun caption(
            thread: CommsThread, account: String, sourceThread: String?, sender: String?,
            kind: String?, text: String?, deleted: Boolean, myItem: String?, otherItem: String?, cashOnly: Boolean
        ): String? {
            if (sourceThread == null) {
                if (otherItem.isNullOrBlank()) return null
                if (cashOnly) return "Proposta de compra: $otherItem"
                return if (myItem.isNullOrBlank()) null else "Troca: $myItem ↔ $otherItem"
            }
            if (deleted || !sourceThread.equals(thread.id, true) || sender.isNullOrBlank()) return null
            val body = when (kind) {
                "text" -> text?.trim()?.takeIf { it.isNotEmpty() }
                "image" -> "Foto"
                "audio" -> "Mensagem de áudio"
                "video" -> "Vídeo"
                else -> null
            } ?: return null
            return if (sender.equals(account, true)) "Você: $body" else body
        }
    }
}
internal class ChatReadDenied : Exception()

/** Parse the PostgREST timestamptz without requiring java.time on Android 24–25. */
internal object ChatConsentTime {
    private val timestamp = Regex("""([0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2})(?:\.[0-9]{1,6})?(Z|[+-](?:[01][0-9]|2[0-3]):[0-5][0-9])""")
    fun valid(raw:String):Boolean {
        val match=timestamp.matchEntire(raw) ?: return false
        val utc = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
        utc.isLenient=false
        utc.timeZone=java.util.TimeZone.getTimeZone("UTC")
        val pos=java.text.ParsePosition(0)
        return utc.parse(match.groupValues[1], pos)!=null && pos.index==19
    }
}

/** UI mutation stays on Main. Monotonic atomic route/head counters also let the opening
 * gateway reject a retired route at its IO dispatch boundary without reading Compose state off Main. */
internal class AndroidChatContinuations {
    private val routeCounter=java.util.concurrent.atomic.AtomicLong(0L)
    private val headCounter=java.util.concurrent.atomic.AtomicLong(0L)
    val route:Long get()=routeCounter.get()
    fun invalidate(){routeCounter.incrementAndGet()}
    fun beginHead():Long=headCounter.incrementAndGet()
    fun currentRoute(stamp:Long)=routeCounter.get()==stamp
    fun currentHead(stamp:Long,request:Long)=currentRoute(stamp) && headCounter.get()==request && currentRoute(stamp)
}
