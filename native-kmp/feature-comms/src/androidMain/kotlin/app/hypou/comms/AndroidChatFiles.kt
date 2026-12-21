package app.hypou.comms

/** Kept Android-only so cross-platform state never retains media bytes or signed URLs. */
interface AndroidChatFiles {
    suspend fun uploadMedia(f:SelectedChatFile,bytes:ByteArray)
    suspend fun sendMedia(f:SelectedChatFile):CommsMessage
    suspend fun mediaReceipt(f:SelectedChatFile):CommsMessage?
    suspend fun playback(m:CommsMessage):String
    suspend fun deleteMine(m:CommsMessage)
}
