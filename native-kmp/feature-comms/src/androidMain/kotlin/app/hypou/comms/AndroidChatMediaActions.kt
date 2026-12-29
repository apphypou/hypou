package app.hypou.comms

/** One UI action is one explicit intent. A read of an uncertain receipt never writes. */
internal enum class ChatAttachmentAction { SEND, VERIFY, RETRY_AUDIO }

internal suspend fun performChatAttachmentAction(
    attempt:ChatMediaAttempt,action:ChatAttachmentAction,bytes:ByteArray?,service:AndroidChatFiles
):CommsMessage? = when(action) {
    ChatAttachmentAction.VERIFY ->
        if(attempt.stage==MediaStage.AWAITING_RECEIPT)service.mediaReceipt(attempt.file) else null
    ChatAttachmentAction.RETRY_AUDIO -> {
        if(attempt.stage!=MediaStage.AWAITING_RECEIPT || !attempt.file.usesRpcRequestId || attempt.discardRequested)null
        else service.mediaReceipt(attempt.file) ?: if(attempt.beginExplicitAudioRetry())service.sendMedia(attempt.file) else null
    }
    ChatAttachmentAction.SEND -> {
        if(attempt.stage !in setOf(MediaStage.SELECTED,MediaStage.READY_TO_SEND))null
        else {
            if(attempt.startUpload()){
                try{service.uploadMedia(attempt.file,requireNotNull(bytes));attempt.uploadConfirmed()}
                catch(e:Exception){attempt.uploadFailed();throw e}
            }
            if(attempt.beginWrite())service.sendMedia(attempt.file) else null
        }
    }
}
