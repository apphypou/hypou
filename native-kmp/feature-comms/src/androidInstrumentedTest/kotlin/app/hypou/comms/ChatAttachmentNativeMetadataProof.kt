package app.hypou.comms

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.ContextWrapper
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Test-only, local generated silent mono AAC and a silent solid-color video, independently inspected
 * with ffprobe. NO provider registration, user file, external app, permissions, network, recording,
 * or playback. The test validates real Android container/track metadata, not frame decoding.
 * Keep each payload below 1 KiB so the single write fits an otherwise empty Linux pipe. */
class ChatAttachmentNativeMetadataProof {
    private val instrument = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrument.targetContext.applicationContext
    private val uri = Uri.parse("content://app.hypou.comms.synthetic.metadata/one")
    private val audio = "AAAAHGZ0eXBpc29tAAACAGlzb21pc28ybXA0MQAAAAhmcmVlAAAAGG1kYXQBGCAHARggBwEYIAcBGCAHAAADDm1vb3YAAABsbXZoZAAAAAAAAAAAAAAAAAAAA+gAAAAyAAEAAAEAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAIAAAI5dHJhawAAAFx0a2hkAAAAAwAAAAAAAAAAAAAAAQAAAAAAAAAyAAAAAAAAAAAAAAABAQAAAAABAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAJGVkdHMAAAAcZWxzdAAAAAAAAAABAAAAMgAABAAAAQAAAAABsW1kaWEAAAAgbWRoZAAAAAAAAAAAAAAAAAAArEQAAAydVcQAAAAAAC1oZGxyAAAAAAAAAABzb3VuAAAAAAAAAAAAAAAAU291bmRIYW5kbGVyAAAAAVxtaW5mAAAAEHNtaGQAAAAAAAAAAAAAACRkaW5mAAAAHGRyZWYAAAAAAAAAAQAAAAx1cmwgAAAAAQAAASBzdGJsAAAAfnN0c2QAAAAAAAAAAQAAAG5tcDRhAAAAAAAAAAEAAAAAAAAAAAABABAAAAAArEQAAAAAADZlc2RzAAAAAAOAgIAlAAEABICAgBdAFQAAAAAAfQAAAAbUBYCAgAUSCFblAAaAgIABAgAAABRidHJ0AAAAAAAAfQAAAAbUAAAAIHN0dHMAAAAAAAAAAgAAAAMAAAQAAAAAAQAAAJ0AAAAcc3RzYwAAAAAAAAABAAAAAQAAAAQAAAABAAAAFHN0c3oAAAAAAAAABAAAAAQAAAAUc3RjbwAAAAAAAAABAAAALAAAABpzZ3BkAQAAAHJvbGwAAAACAAAAAf//AAAAHHNiZ3AAAAAAcm9sbAAAAAEAAAAEAAAAAQAAAGF1ZHRhAAAAWW1ldGEAAAAAAAAAIWhkbHIAAAAAAAAAAG1kaXJhcHBsAAAAAAAAAAAAAAAALGlsc3QAAAAkqXRvbwAAABxkYXRhAAAAAQAAAABMYXZmNjEuNy4xMDM="
    private val video = "AAAAHGZ0eXBpc29tAAACAGlzb21pc28ybXA0MQAAAAhmcmVlAAAASW1kYXQAAAGzABAHAAABthYRGFRtgbQjG237AADIRhUbYG0Ixtt+AAABtl8IIYwqNsDaEQxtt+8AAMgGMKjbA2hEMbbfvwAAA0ttb292AAAAbG12aGQAAAAAAAAAAAAAAAAAAAPoAAAD6AABAAABAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAACAAACdnRyYWsAAABcdGtoZAAAAAMAAAAAAAAAAAAAAAEAAAAAAAAD6AAAAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAEAAAAAAIAAAACAAAAAAACRlZHRzAAAAHGVsc3QAAAAAAAAAAQAAA+gAAAAAAAEAAAAAAe5tZGlhAAAAIG1kaGQAAAAAAAAAAAAAAAAAAEAAAABAAFXEAAAAAAAtaGRscgAAAAAAAAAAdmlkZQAAAAAAAAAAAAAAAFZpZGVvSGFuZGxlcgAAAAGZbWluZgAAABR2bWhkAAAAAQAAAAAAAAAAAAAAJGRpbmYAAAAcZHJlZgAAAAAAAAABAAAADHVybCAAAAABAAABWXN0YmwAAADZc3RzZAAAAAAAAAABAAAAyW1wNHYAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAIAAgAEgAAABIAAAAAAAAAAEKTGF2YyBtcGVnNAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAY//8AAABPZXNkcwAAAAADgICAPgABAASAgIAwIBEAAAAAAw1AAAACCAWAgIAeAAABsAEAAAG1iRMAAAEAAAABIADEjYgAFQEEBBRDBoCAgAECAAAAEHBhc3AAAAABAAAAAQAAABRidHJ0AAAAAAADDUAAAAIIAAAAGHN0dHMAAAAAAAAAAQAAAAIAACAAAAAAFHN0c3MAAAAAAAAAAQAAAAEAAAAcc3RzYwAAAAAAAAABAAAAAQAAAAIAAAABAAAAHHN0c3oAAAAAAAAAAAAAAAIAAAAiAAAAHwAAABRzdGNvAAAAAAAAAAEAAAAsAAAAYXVkdGEAAABZbWV0YQAAAAAAAAAhaGRscgAAAAAAAAAAbWRpcmFwcGwAAAAAAAAAAAAAAAAsaWxzdAAAACSpdG9vAAAAHGRhdGEAAAABAAAAAExhdmY2MS43LjEwMw=="
    private val audioHash = "f557cfa657bf236fc1abf064602efbd0936509ee4d7411dc7507886d84ace6ba"
    private val videoHash = "e40270204e6fe0d9bd1b14203c4ca601c693e68565e69136fc8038057b40f4ed"

    private class SingleInput(private val uri: Uri, private val mime: String, private val data: ByteArray): ContentProvider() {
        var types = 0
        var reads = 0
        override fun onCreate() = true
        override fun getType(uri: Uri): String {
            check(this.uri == uri && ++types == 1)
            return mime
        }
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            check(this.uri == uri && mode == "r" && ++reads == 1 && data.size in 1..1024)
            val pipe = ParcelFileDescriptor.createPipe()
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]).use { it.write(data) }
                return pipe[0]
            } catch (t: Throwable) {
                pipe[0].close()
                throw t
            }
        }
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = error("No query expected")
        override fun insert(uri: Uri, values: ContentValues?): Uri? = error("No mutation expected")
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = error("No mutation expected")
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = error("No mutation expected")
    }

    private fun checkInput(encoded: String, hash: String, mime: String, expectTrack: Boolean) {
        assertEquals(35, Build.VERSION.SDK_INT)
        assertTrue(Build.HARDWARE in setOf("ranchu", "goldfish"))
        assertEquals("app.hypou.comms.kmp.test", instrument.context.packageName)
        assertEquals(instrument.context.packageName, app.packageName)
        val data = Base64.decode(encoded, Base64.NO_WRAP)
        try {
            assertTrue(data.size in 1..1024)
            assertEquals(hash, MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) })
            val input = SingleInput(uri, mime, data)
            val wrapped = ContentResolver.wrap(input)
            val context = object: ContextWrapper(app) {
                override fun getContentResolver(): ContentResolver = wrapped
            }
            val out = runCatching {
                runBlocking { prepareChatAttachmentFromUri(context, uri, { true }, ChatLocalAttachmentPermit { true }) }
            }
            try {
                assertEquals(1, input.types)
                assertEquals(1, input.reads)
                if (expectTrack) {
                    val prepared = out.getOrThrow()
                    assertEquals(mime, prepared.first)
                    assertNotSame(data, prepared.second)
                    assertArrayEquals(data, prepared.second)
                } else {
                    assertTrue("Missing track declaration must be rejected", out.exceptionOrNull() is IllegalArgumentException)
                }
            } finally {
                out.getOrNull()?.second?.fill(0)
            }
        } finally { data.fill(0) }
    }

    @Test fun silentAudioReadsOnceAndPreservesExactPayload() = checkInput(audio, audioHash, "audio/mp4", true)
    @Test fun silentColorVideoReadsOnceAndPreservesExactPayload() = checkInput(video, videoHash, "video/mp4", true)
    @Test fun audioDeclaredAsVideoIsNotPublished() = checkInput(audio, audioHash, "video/mp4", false)
    @Test fun videoDeclaredAsAudioIsNotPublished() = checkInput(video, videoHash, "audio/mp4", false)
}
