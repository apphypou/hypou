package app.hypou.comms

/** Android projection of conversation_page; media references and signed URLs never enter the preview. */
internal data class AndroidInboxDetail(val thread: CommsThread, val preview: String?) {
    companion object {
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

/** Main-thread UI continuations. A completed message page can still be awaiting a read receipt. */
internal class AndroidChatContinuations {
    var route = 0L
        private set
    private var head = 0L
    fun invalidate() { route++ }
    fun beginHead() = ++head
    fun currentRoute(stamp:Long) = stamp == route
    fun currentHead(stamp:Long, request:Long) = currentRoute(stamp) && head == request
}
