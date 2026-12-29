package app.hypou.market

import java.io.File
import java.io.InputStream
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

/** Local test doubles prove lifecycle and byte handoff only, NOT media decoding. */
class ListingVideoPreviewLeaseTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.invalid",id(1),id(2))
    private val listing=MarketListing(id(2),"Câmera","Descrição","Eletrônicos","used","São Paulo",
        10000,2,listOf(MarketPhoto(id(4),false,12)),true)
    private val bytes=ByteArray(129){it.toByte()}
    private fun sha(data:ByteArray)=MessageDigest.getInstance("SHA-256").digest(data).joinToString(""){(it.toInt() and 255).toString(16).padStart(2,'0')}
    private class Fixture {
        val base=Files.createTempDirectory("listing-preview-test-").toFile().canonicalFile
        val owner=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        val revoked=MutableStateFlow(false)
        val identity=Any()
        suspend fun close(lease:ListingVideoPreviewLease){
            try{lease.close()}finally{owner.cancel();check(base.deleteRecursively())}
        }
    }
    private fun lease(f:Fixture)=ListingVideoPreviewLease(f.base,scope,f.identity,f.revoked,{!f.revoked.value},f.owner)
    private fun reserved()=ListingVideoJournalV2.reserve(scope,id(5),listing)
    private fun syntheticFrames()=ListingVideoFrameVerifier{_,_->ListingVideoFrameEvidence.Decoded(20,10)}

    @Test fun oneProviderOpenSameExactBytesToReservedVaultAndNoSecondCapture()=runBlocking {
        val f=Fixture();val preview=lease(f);var opens=0;var reservations=0;var commits=0
        try {
            val info=preview.capture({opens++;ListingVideoPreviewSource(ListingVideoFormat.MP4,bytes.inputStream())}){root->
                assertTrue(root.path.startsWith(File(f.base,"hypou-listing-video-preview-v1").path+File.separator))
                ListingVideoFrameVerifier{file,_->assertArrayEquals(bytes,file.readBytes());ListingVideoFrameEvidence.Decoded(20,10)}
            }
            assertEquals(ListingVideoPreviewInfo(20,10,129),info)
            assertFalse(preview.matches(scope,Any()))
            try{preview.capture({opens++;error("must not reopen")}){syntheticFrames()};fail("capture reused")}
            catch(_:IllegalStateException){}
            val vault=AndroidListingVideoVault(f.base)
            val staged=preview.stageToReserved(reserved(),vault,syntheticFrames(),{reservations++},{before,draft->
                commits++;assertEquals(sha(bytes),draft.sha256);before.recordStage(draft)
            })
            assertEquals(1,opens);assertEquals(1,reservations);assertEquals(1,commits)
            val draft=checkNotNull(staged.staged)
            assertArrayEquals(bytes,vault.withVerifiedInput(scope,draft){it.readBytes()})
            preview.close()
            assertTrue(vault.verify(scope,draft)) // retiring preview must never delete durable vault
        } finally{f.close(preview)}
    }

    @Test fun changedSnapshotCannotCommitDurableBytesOrJournal()=runBlocking {
        val f=Fixture();val preview=lease(f);var captured:File?=null;var commits=0
        try{
            preview.capture({ListingVideoPreviewSource(ListingVideoFormat.MP4,bytes.inputStream())}){
                ListingVideoFrameVerifier{file,_->captured=file;ListingVideoFrameEvidence.Decoded(20,10)}
            }
            checkNotNull(captured).writeBytes(bytes.copyOf().also{it[0]=42})
            val vault=AndroidListingVideoVault(f.base)
            try {
                preview.stageToReserved(reserved(),vault,syntheticFrames(),{}, {before,draft->commits++;before.recordStage(draft)})
                fail("altered bytes committed")
            } catch(_:IllegalStateException){}
            assertEquals(0,commits)
            val expected=ListingVideoDraft(id(5),ListingVideoFormat.MP4,129,sha(bytes),true)
            assertFalse(vault.verify(scope,expected))
        }finally{f.close(preview)}
    }

    @Test fun decoderUnknownAndRepeatedZeroFailLeaveNoOwnedRoot()=runBlocking {
        for(zero in listOf(false,true)){
            val f=Fixture();val preview=lease(f)
            try{
                val input=if(zero)object:InputStream(){
                    override fun read():Int=0
                    override fun read(buffer:ByteArray,offset:Int,length:Int):Int=0
                } else ByteArrayInputStream(bytes)
                try{
                    preview.capture({ListingVideoPreviewSource(ListingVideoFormat.MP4,input)}){
                        ListingVideoFrameVerifier{_,_->ListingVideoFrameEvidence.Unknown}
                    };fail("invalid preview ready")
                }catch(_:IllegalStateException){}
                assertTrue(File(f.base,"hypou-listing-video-preview-v1").listFiles()?.isEmpty()==true)
            }finally{f.close(preview)}
        }
    }

    @Test fun revokeInterruptsBlockingCopyAndRetiresOnlyThisLease()=runBlocking {
        val f=Fixture();val preview=lease(f)
        val otherOwner=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        val other=ListingVideoPreviewLease(f.base,scope,Any(),MutableStateFlow(false),{true},otherOwner)
        val entered=CountDownLatch(1);val closed=CountDownLatch(1)
        try{
            other.capture({ListingVideoPreviewSource(ListingVideoFormat.MP4,bytes.inputStream())}){syntheticFrames()}
            val copying=async{
                preview.capture({ListingVideoPreviewSource(ListingVideoFormat.MP4,object:InputStream(){
                    override fun read():Int=error("use bounded chunk")
                    override fun read(buffer:ByteArray,offset:Int,length:Int):Int {
                        entered.countDown();Thread.sleep(60_000);return -1
                    }
                    override fun close(){closed.countDown()}
                })}){syntheticFrames()}
            }
            assertTrue(withContext(Dispatchers.IO){entered.await(5,TimeUnit.SECONDS)})
            f.revoked.value=true
            try{withTimeout(5_000){copying.await()};fail("revocation failed")}
            catch(_:CancellationException){}
            preview.close()
            assertTrue(withContext(Dispatchers.IO){closed.await(5,TimeUnit.SECONDS)})
            assertEquals(1,File(f.base,"hypou-listing-video-preview-v1").listFiles()?.size)
            assertFalse(preview.matches(scope,f.identity))
        }finally{other.close();otherOwner.cancel();f.close(preview)}
    }
    @Test fun unexpectedNestedEntryRefusesCleanupWithoutRecursingOrRemovingKnownBytes()=runBlocking {
        val f=Fixture();val preview=lease(f);var captured:File?=null
        try{
            preview.capture({ListingVideoPreviewSource(ListingVideoFormat.MP4,bytes.inputStream())}){
                ListingVideoFrameVerifier{file,_->captured=file;ListingVideoFrameEvidence.Decoded(20,10)}
            }
            val known=checkNotNull(captured)
            val extra=File(known.parentFile,"unexpected");check(extra.mkdir())
            val unexpected=File(extra,"keep");unexpected.writeText("synthetic")
            try{preview.close();fail("unexpected entry deleted")}
            catch(_:IllegalStateException){}
            assertTrue(preview.cleanupIsUnconfirmed())
            assertArrayEquals(bytes,known.readBytes())
            assertEquals("synthetic",unexpected.readText())
            // Retired lease cannot be reactivated; test removes only its own added
            // synthetic obstruction, then exact cleanup can complete.
            assertFalse(preview.matches(scope,f.identity))
            check(unexpected.delete());check(extra.delete())
            preview.close()
            assertFalse(preview.cleanupIsUnconfirmed())
            assertTrue(File(f.base,"hypou-listing-video-preview-v1").listFiles()?.isEmpty()==true)
        }finally{f.close(preview)}
    }

    @Test fun danglingExpectedLeafIsNotMissingAndNeverCreatesOrDeletesTarget()=runBlocking {
        val f=Fixture();val preview=lease(f);var captured:File?=null
        try{
            preview.capture({ListingVideoPreviewSource(ListingVideoFormat.MP4,bytes.inputStream())}){
                ListingVideoFrameVerifier{file,_->captured=file;ListingVideoFrameEvidence.Decoded(20,10)}
            }
            val leaf=checkNotNull(captured)
            val target=File(f.base,"never-created-target")
            Files.delete(leaf.toPath())
            Files.createSymbolicLink(leaf.toPath(),target.toPath())
            try{preview.close();fail("dangling link treated as missing")}
            catch(_:IllegalStateException){}
            assertTrue(preview.cleanupIsUnconfirmed())
            assertTrue(Files.isSymbolicLink(leaf.toPath()))
            assertTrue(Files.notExists(target.toPath(),LinkOption.NOFOLLOW_LINKS))
            assertTrue(leaf.parentFile.isDirectory)
            assertFalse(preview.matches(scope,f.identity))
            // Test owns the synthetic link, not the lease. Remove it explicitly;
            // cleanup can now safely remove the remaining exact private chain.
            Files.delete(leaf.toPath())
            preview.close()
            assertFalse(preview.cleanupIsUnconfirmed())
            assertTrue(Files.notExists(target.toPath(),LinkOption.NOFOLLOW_LINKS))
        }finally{f.close(preview)}
    }

}
