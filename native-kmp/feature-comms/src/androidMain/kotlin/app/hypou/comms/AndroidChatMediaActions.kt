package app.hypou.comms

/** One UI action is one explicit intent. A read of an uncertain receipt never writes. */
internal enum class ChatAttachmentAction { SEND, VERIFY, RETRY_AUDIO }

internal suspend fun performChatAttachmentAction(
    attempt:ChatMediaAttempt,action:ChatAttachmentAction,bytes:ByteArray?,service:AndroidChatFiles,
    permit:(()->Boolean)?=null,identityCurrent:((ChatIdentity)->Boolean)?=null
):CommsMessage? {
    val gateway=service as? AndroidCommsGateway
    fun current(){if(permit?.invoke()==false)throw kotlinx.coroutines.CancellationException("Chat route retired.")}
    suspend fun receipt():CommsMessage? {current();return if(gateway!=null)gateway.mediaReceiptScoped(attempt.file,permit,identityCurrent) else service.mediaReceipt(attempt.file)}
    suspend fun send():CommsMessage {current();return if(gateway!=null)gateway.sendMediaScoped(attempt.file,permit,identityCurrent) else service.sendMedia(attempt.file)}
    suspend fun upload(content:ByteArray){current();if(gateway!=null)gateway.uploadMediaScoped(attempt.file,content,permit,identityCurrent) else service.uploadMedia(attempt.file,content)}
    return when(action) {
    ChatAttachmentAction.VERIFY ->
        if(attempt.stage==MediaStage.AWAITING_RECEIPT)receipt() else null
    ChatAttachmentAction.RETRY_AUDIO -> {
        if(attempt.stage!=MediaStage.AWAITING_RECEIPT || !attempt.file.usesRpcRequestId || attempt.discardRequested)null
        else receipt() ?: if(attempt.beginExplicitAudioRetry())send() else null
    }
    ChatAttachmentAction.SEND -> {
        if(attempt.stage !in setOf(MediaStage.SELECTED,MediaStage.READY_TO_SEND))null
        else {
            if(attempt.startUpload()){
                try{upload(requireNotNull(bytes));attempt.uploadConfirmed()}
                catch(e:Exception){attempt.uploadFailed();throw e}
            }
            if(attempt.beginWrite())send() else null
        }
    }
}
}
