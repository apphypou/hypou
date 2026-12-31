package app.hypou.comms

import android.media.MediaDataSource

/** API 23+, feature minSdk 24. Metadata only; no URI/fd/headers/external player.
 * Native parser copies, timing and decoder behavior require separate Android
 * validation; this adapter is not a private playback activation. */
internal class AndroidChatAttachmentMetadataSource(
    private val bytes:ChatAttachmentMetadataBytes
):MediaDataSource() {
    fun requireCurrent()=bytes.requireCurrent()
    override fun getSize():Long=bytes.length()
    override fun readAt(position:Long,buffer:ByteArray,offset:Int,size:Int):Int=
        bytes.read(position,buffer,offset,size)
    override fun close()=bytes.close()
}
