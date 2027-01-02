package app.hypou.market

import android.os.Build
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.MutableStateFlow
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Original synthetic media only. This class needs the device decoder: JVM tests are not a substitute. */
@RunWith(AndroidJUnit4::class)
class AndroidListingVideoFrameDecodeTest {
    private fun digest(b:ByteArray)=MessageDigest.getInstance("SHA-256").digest(b).joinToString("") {
        (it.toInt() and 255).toString(16).padStart(2,'0')
    }
    private fun mp4():ByteArray=Base64.decode(MP4_B64,Base64.DEFAULT).also {
        assertEquals(2813,it.size);assertEquals(MP4_SHA,digest(it))
    }
    private suspend fun fixture(block:suspend (File,File,ListingVideoScope,String)->Unit) {
        val base=InstrumentationRegistry.getInstrumentation().targetContext.noBackupFilesDir.canonicalFile
        val scope=ListingVideoScope("https://"+UUID.randomUUID()+".invalid",UUID.randomUUID().toString(),UUID.randomUUID().toString())
        val project=File(File(base,"hypou-listing-video-v1"),digest(scope.origin.encodeToByteArray()))
        check(!project.exists())
        val item=File(File(project,scope.owner),scope.item)
        try { block(base,item,scope,UUID.randomUUID().toString()) }
        finally {
            // Only the unpredictable synthetic project's subtree is ours; never delete the shared root.
            check(project.canonicalFile==project.absoluteFile)
            check(!project.exists() || project.deleteRecursively())
        }
    }

    @Test fun genuineTwoFrameH264DownscalesAndCommitsExactBytes() = runBlocking {
        // Not a silently skipped test: the runtime-coverage workflow must select API 27+ (target API 35).
        assertTrue(Build.VERSION.SDK_INT>=27)
        fixture {base,item,scope,id ->
            val data=mp4();val vault=AndroidListingVideoVault(base);val decoder=AndroidListingVideoFrameVerifier(base)
            var calls=0;var seen:ListingVideoFrameEvidence?=null
            val draft=vault.stage(scope,id,ListingVideoFormat.MP4,{data.inputStream()},ListingVideoFrameVerifier {file,format ->
                calls++;decoder.verify(file,format).also {seen=it}
            })
            assertEquals(1,calls)
            val frame=seen as ListingVideoFrameEvidence.Decoded
            assertTrue(frame.width in 1..512 && frame.height in 1..512 && frame.width<768)
            assertTrue(draft.decodedFrame);assertEquals(2813L,draft.byteCount);assertEquals(MP4_SHA,draft.sha256)
            assertEquals(setOf(id,"lock"),item.list()?.toSet())
            assertTrue(vault.verify(scope,draft))
            assertArrayEquals(data,vault.withVerifiedInput(scope,draft){it.readBytes()})
            assertTrue(vault.discard(scope,draft));assertFalse(vault.verify(scope,draft))
            assertEquals(setOf("lock"),item.list()?.toSet())
        }
    }

    @Test fun genuineLocalPreviewVerifiesOneStreamAndRemovesOnlyItsPrivateSnapshot()=runBlocking {
        assertTrue(Build.VERSION.SDK_INT>=27)
        val base=InstrumentationRegistry.getInstrumentation().targetContext.noBackupFilesDir.canonicalFile
        val isolated=Files.createTempDirectory(base.toPath(),"listing-preview-proof-").toFile()
        val scope=ListingVideoScope("https://"+UUID.randomUUID()+".invalid",UUID.randomUUID().toString(),UUID.randomUUID().toString())
        val identity=Any();val revoked=MutableStateFlow(false)
        val lease=ListingVideoPreviewLease(isolated,scope,identity,revoked,{true},this)
        val data=mp4();var opened=0;var verified=0
        try {
            val info=lease.capture(open={
                opened++;ListingVideoPreviewSource(ListingVideoFormat.MP4,data.inputStream())
            },verifier={root->
                val decoder=AndroidListingVideoFrameVerifier(root)
                ListingVideoFrameVerifier{file,format->verified++;decoder.verify(file,format)}
            })
            assertEquals(1,opened);assertEquals(1,verified)
            assertEquals(2813L,info.byteCount)
            assertTrue(info.width in 1..512 && info.height in 1..512 && info.width<768)
            assertTrue(lease.matches(scope,identity))
            assertFalse(File(isolated,"hypou-listing-video-v1").exists())
            assertEquals(1,File(isolated,"hypou-listing-video-preview-v1").list()?.size)
            lease.close()
            assertFalse(lease.matches(scope,identity));assertFalse(lease.cleanupIsUnconfirmed())
            assertTrue(File(isolated,"hypou-listing-video-preview-v1").list()?.isEmpty()==true)
            assertFalse(File(isolated,"hypou-listing-video-v1").exists())
        }finally{
            lease.close()
            check(isolated.canonicalFile==isolated.absoluteFile)
            check(isolated.deleteRecursively())
        }
    }

    private suspend fun rejects(data:ByteArray,hash:String,format:ListingVideoFormat) {
        assertTrue(Build.VERSION.SDK_INT>=27);assertEquals(hash,digest(data))
        fixture {base,item,scope,id ->
            val decoder=AndroidListingVideoFrameVerifier(base);val vault=AndroidListingVideoVault(base)
            var calls=0;var seen:ListingVideoFrameEvidence?=null
            try {
                vault.stage(scope,id,format,{data.inputStream()},ListingVideoFrameVerifier {file,selected ->
                    calls++;decoder.verify(file,selected).also {seen=it}
                })
                fail("Unexpected vault commit")
            } catch(failed:IllegalStateException) {
                assertEquals("Não foi possível verificar um quadro do vídeo.",failed.message)
            }
            assertEquals(1,calls);assertSame(ListingVideoFrameEvidence.Unknown,seen)
            assertFalse(File(item,id).exists());assertEquals(setOf("lock"),item.list()?.toSet())
        }
    }
    @Test fun malformedTextNeverCommits()=runBlocking {
        rejects("not a video".encodeToByteArray(),"f8a69ede5e62175fdb7dabb3dc7ef0b22d72e608aa5c3b836f2b18e1b86e1297",ListingVideoFormat.MP4)
    }
    @Test fun truncatedMp4HeaderNeverCommits()=runBlocking {
        rejects(mp4().copyOf(24),"8b944488422dd965912c1a138567acbbd923860b0def6e4fbe01723e1ba1cf7b",ListingVideoFormat.MP4)
    }
    @Test fun audioOnlyPcmSilenceNeverCommits()=runBlocking {
        rejects(Base64.decode(WAV_B64,Base64.DEFAULT),"60c0b6c740c791f5d9c1b7d688aa4e6719b93c8f4e7c4b7919ab86ad78b74068",ListingVideoFormat.MP4)
    }
    @Test fun unsupportedY4mContainerNeverCommits()=runBlocking {
        rejects(Base64.decode(Y4M_B64,Base64.DEFAULT),"dea70c83ae0d0c330e1cb1c0973a3f984725120a338146438107047c19fad582",ListingVideoFormat.MP4)
    }
    @Test fun validMp4MisdeclaredWebmNeverCommits()=runBlocking {
        rejects(mp4(),MP4_SHA,ListingVideoFormat.WEBM)
    }

    private companion object {
        const val MP4_SHA="f7ee09a05a5c64d05683590e543e2dec2a698378354116101ab5558f483a01fe"
        const val Y4M_B64="WVVWNE1QRUcyIFcyIEgyIEYxOjEgSXAgQTE6MSBDNDIwanBlZwpGUkFNRQoQEOvrgIA="
        const val WAV_B64="UklGRsQAAABXQVZFZm10IBAAAAABAAEAQB8AAIA+AAACABAAZGF0YaAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
        const val MP4_B64="AAAAIGZ0eXBpc29tAAACAGlzb21pc28yYXZjMW1wNDEAAAAIZnJlZQAAB+ptZGF0AAAD7WWIhAS///8PRQABV58nJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJ11111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111118Q//w9FAAGtD33333111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111333333111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111114AAAA+1liIIBL///w9FAAFXnycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXxD//D0UAAa0PfffffXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXffffffXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXgAAALrbW9vdgAAAGxtdmhkAAAAAAAAAAAAAAAAAAAD6AAAB9AAAQAAAQAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAgAAAjp0cmFrAAAAXHRraGQAAAADAAAAAAAAAAAAAAABAAAAAAAAB9AAAAAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAABAAAAAAwAAAAGwAAAAAAAkZWR0cwAAABxlbHN0AAAAAAAAAAEAAAfQAAAAAAABAAAAAAGybWRpYQAAACBtZGhkAAAAAAAAAAAAAAAAAAAD6AAAB9BVxAAAAAAALWhkbHIAAAAAAAAAAHZpZGUAAAAAAAAAAAAAAABWaWRlb0hhbmRsZXIAAAABXW1pbmYAAAAUdm1oZAAAAAEAAAAAAAAAAAAAACRkaW5mAAAAHGRyZWYAAAAAAAAAAQAAAAx1cmwgAAAAAQAAAR1zdGJsAAAAuXN0c2QAAAAAAAAAAQAAAKlhdmMxAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAAAAwABsABIAAAASAAAAAAAAAABDExhdmMgbGlieDI2NAAAAAAAAAAAAAAAAAAAAAAAAAAAGP//AAAAL2F2Y0MBQsAf/+EAF2dCwB/cDAN7ARAAAAMAEAAAAwAg8YM4AQAFaM4CMsgAAAAQcGFzcAAAAAEAAAABAAAAFGJ0cnQAAAAAAAAfiAAAAAAAAAAYc3R0cwAAAAAAAAABAAAAAgAAA+gAAAAcc3RzYwAAAAAAAAABAAAAAQAAAAIAAAABAAAAFHN0c3oAAAAAAAAD8QAAAAIAAAAUc3RjbwAAAAAAAAABAAAAMAAAAD11ZHRhAAAANW1ldGEAAAAAAAAAIWhkbHIAAAAAAAAAAG1kaXJhcHBsAAAAAAAAAAAAAAAACGlsc3Q="
    }
}
