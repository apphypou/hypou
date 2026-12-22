package app.hypou.comms

enum class MediaStage { SELECTED, UPLOADING, READY_TO_SEND, AWAITING_RECEIPT, DELIVERED }
data class SelectedChatFile(val thread:String,val owner:String,val id:String,val kind:String,val mime:String,val bytes:Long,val extension:String) {
    val path:String get() = "${thread.lowercase()}/${owner.lowercase()}/${id.lowercase()}.$extension"
    val reference:String get() = "chat-media-private:$path"
    val usesRpcRequestId:Boolean get() = kind=="audio"
}
class ChatMediaRules {
    private val uuid=Regex("^[a-f0-9A-F]{8}-[a-f0-9A-F]{4}-[a-f0-9A-F]{4}-[a-f0-9A-F]{4}-[a-f0-9A-F]{12}$")
    private val mime=mapOf("image/jpeg" to "jpg","image/png" to "png","image/webp" to "webp","video/mp4" to "mp4","video/quicktime" to "mov","video/webm" to "webm","video/x-m4v" to "m4v","audio/mpeg" to "mp3","audio/mp3" to "mp3","audio/mp4" to "m4a","audio/m4a" to "m4a","audio/x-m4a" to "m4a","audio/ogg" to "ogg","audio/webm" to "webm","audio/aac" to "aac")
    fun select(thread:String,user:String,id:String,mimeType:String,size:Long):SelectedChatFile? {
        val ext=mime[mimeType]?:return null;val kind=mimeType.substringBefore('/')
        if(!listOf(thread,user,id).all(uuid::matches) || size !in 1..(if(kind=="video")50L else 10L)*1024L*1024L)return null
        return SelectedChatFile(thread.lowercase(),user.lowercase(),id.lowercase(),kind,mimeType,size,ext)
    }
    /** No arbitrary URLs, dot segments, path/query escaping or another pair's asset. */
    fun validMessageId(id:String):Boolean = uuid.matches(id)
    fun ownedObject(ref:String?,thread:String,sender:String):String?{
        if(ref==null || !uuid.matches(thread) || !uuid.matches(sender))return null
        val parts=ref.removePrefix("chat-media-private:").split('/')
        if(!ref.startsWith("chat-media-private:")||parts.size!=3||!parts[0].equals(thread,true)||!parts[1].equals(sender,true))return null
        val name=parts[2].split('.');if(name.size!=2||!uuid.matches(name[0]) || name[1].lowercase() !in mime.values + listOf("jpeg","mpeg"))return null
        return parts.joinToString("/")
    }
    fun canDelete(message:CommsMessage,account:String):Boolean = uuid.matches(message.id) && message.sender.equals(account,true) && !message.deleted && message.kind!="system"
}
/** Immutable transaction intent. After uncertain image/video send, only a read receipt can finish;
 * their legacy RPC rejects request IDs, so a blind second POST would create duplicate messages. */
class ChatMediaAttempt(val file:SelectedChatFile) {
    var stage=MediaStage.SELECTED
        private set
    fun startUpload():Boolean{if(stage!=MediaStage.SELECTED)return false;stage=MediaStage.UPLOADING;return true}
    fun uploadConfirmed(){if(stage==MediaStage.UPLOADING)stage=MediaStage.READY_TO_SEND}
    fun uploadFailed(){if(stage==MediaStage.UPLOADING)stage=MediaStage.SELECTED}
    // Once cleanup has been requested, an uncertain result must never re-publish that object.
    var discardRequested:Boolean=false
        private set
    fun offersAudioDiscard():Boolean = stage==MediaStage.AWAITING_RECEIPT && file.usesRpcRequestId && file.extension in setOf("m4a","ogg","webm")
    fun beginDiscard():Boolean { if(!offersAudioDiscard())return false;discardRequested=true;return true }
    fun mayWrite():Boolean = !discardRequested && (stage==MediaStage.READY_TO_SEND || (stage==MediaStage.AWAITING_RECEIPT && file.usesRpcRequestId))
    fun beginExplicitAudioRetry():Boolean = stage==MediaStage.AWAITING_RECEIPT && file.usesRpcRequestId && beginWrite()
    fun beginWrite():Boolean{if(!mayWrite())return false;stage=MediaStage.AWAITING_RECEIPT;return true}
    /** A receipt from a superseded native presentation cannot consume the pending media attempt. */
    fun confirmVisibleReceipt(message:CommsMessage,currentPresentation:Boolean):Boolean =
        currentPresentation && confirm(message)
    fun confirm(message:CommsMessage):Boolean {
        if(stage!=MediaStage.AWAITING_RECEIPT || !ChatMediaRules().validMessageId(message.id) || message.deleted || !message.thread.equals(file.thread,true) || !message.sender.equals(file.owner,true) || message.kind!=file.kind || message.mediaRef!=file.reference || (file.usesRpcRequestId && !message.request.equals(file.id,true)))return false
        stage=MediaStage.DELIVERED;return true
    }
}
