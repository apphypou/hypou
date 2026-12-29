package app.hypou.market

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.RandomAccessFile
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.*

class AndroidListingVideoVaultTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val item="00000000-0000-4000-8000-000000000002"
    private val upload="00000000-0000-4000-8000-000000000003"
    private val other="00000000-0000-4000-8000-000000000004"
    private val scope=ListingVideoScope("https://fixture.example.invalid",owner,item)
    private val format=ListingVideoFormat.MP4
    // Synthetic test signal only: no actual media/decoder claim.
    private val frame=ListingVideoFrameVerifier{_,_->ListingVideoFrameEvidence.Decoded(1,1)}
    private fun digest(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){(it.toInt() and 255).toString(16).padStart(2,'0')}
    private fun temporary(root:File)=root.walkTopDown().filter{it.name.startsWith("video-") && it.name.endsWith(".tmp")}.toList()
    private fun committed(root:File)=root.walkTopDown().filter{it.isDirectory && it.name==upload}.toList()
    private fun <T> fixture(block:suspend (File,AndroidListingVideoVault)->T):T = runBlocking {
        val root=Files.createTempDirectory("listing-video-vault-test").toFile()
        try{block(root,AndroidListingVideoVault(root))}finally{check(root.deleteRecursively())}
    }
    private suspend fun stage(vault:AndroidListingVideoVault,bytes:ByteArray,proof:ListingVideoFrameVerifier=frame,
        mime:ListingVideoFormat=format,location:ListingVideoScope=scope)=vault.stage(location,upload,mime,{ByteArrayInputStream(bytes)},proof)

    @Test fun stagesExactBytesDigestAndReopensWithoutOverwritingSameUuid()=fixture {root,vault ->
        val bytes="synthetic".encodeToByteArray()
        val saved=stage(vault,bytes)
        assertEquals(ListingVideoDraft(upload,format,bytes.size.toLong(),digest(bytes),true),saved)
        assertTrue(vault.verify(scope,saved))
        val reopened=AndroidListingVideoVault(root)
        assertTrue(reopened.verify(scope,saved))
        assertContentEquals(bytes,reopened.withVerifiedInput(scope,saved){it.readBytes()})
        assertEquals(saved,stage(reopened,bytes))
        assertFails{stage(reopened,bytes.copyOf().also{it[0]=0})}
        assertFails{stage(reopened,bytes,mime=ListingVideoFormat.MOV)}
        assertEquals(1,committed(root).size);assertTrue(temporary(root).isEmpty())
        assertTrue(reopened.verify(scope,saved));assertTrue(reopened.discard(scope,saved));assertFalse(reopened.verify(scope,saved))
    }
    @Test fun scopeIsolatedAcrossOriginOwnerAndItemAndExactDiscardOnly()=fixture {root,vault ->
        val bytes=byteArrayOf(1,2,3);val saved=stage(vault,bytes)
        for(foreign in listOf(scope.copy(owner=other),scope.copy(item=other),scope.copy(origin="https://another.example.invalid"))) {
            assertFalse(vault.verify(foreign,saved));assertFalse(vault.discard(foreign,saved))
            assertFails{vault.withVerifiedInput(foreign,saved){it.readBytes()}}
        }
        assertFails{vault.discard(scope,saved.copy(sha256="b".repeat(64)))}
        assertEquals(1,committed(root).size);assertTrue(vault.verify(scope,saved))
    }
    private class Generated(private val size:Long):InputStream(){
        var position=0L;var largest=0;var closed=false
        override fun read():Int=error("Use bounded chunks")
        override fun read(b:ByteArray,off:Int,len:Int):Int {
            largest=maxOf(largest,len);if(position==size)return -1
            val n=minOf(len.toLong(),size-position).toInt();b.fill(7,off,off+n);position+=n;return n
        }
        override fun close(){closed=true}
    }
    @Test fun boundedStreamAcceptsLimitAndRejectsOversizeWithoutTruncation()=fixture {root,vault ->
        val limit=52_428_800L;val exact=Generated(limit)
        val staged=vault.stage(scope,upload,format,{exact},frame)
        assertEquals(limit,staged.byteCount);assertTrue(exact.closed);assertTrue(exact.largest<=65_536)
        assertTrue(vault.discard(scope,staged))
        val tooLarge=Generated(limit+1)
        assertFails{vault.stage(scope,upload,format,{tooLarge},frame)}
        assertTrue(tooLarge.closed);assertEquals(limit+1,tooLarge.position);assertTrue(tooLarge.largest<=65_536)
        assertTrue(committed(root).isEmpty());assertTrue(temporary(root).isEmpty())
    }
    @Test fun emptyStalledAndUnverifiedFrameOrModifiedTempNeverCommit()=fixture {root,vault ->
        val bytes=byteArrayOf(1,2,3)
        assertFails{stage(vault,byteArrayOf())}
        assertFails{vault.stage(scope,upload,format,{object:InputStream(){override fun read()=0;override fun read(b:ByteArray,off:Int,len:Int)=0}},frame)}
        assertFails{stage(vault,bytes,ListingVideoFrameVerifier{_,_->ListingVideoFrameEvidence.Unknown})}
        assertFails{stage(vault,bytes,ListingVideoFrameVerifier{_,_->ListingVideoFrameEvidence.Decoded(0,1)})}
        assertFails{stage(vault,bytes,ListingVideoFrameVerifier{file,_->file.writeBytes(byteArrayOf(9,2,3));ListingVideoFrameEvidence.Decoded(1,1)})}
        assertTrue(committed(root).isEmpty());assertTrue(temporary(root).isEmpty())
    }
    @Test fun reopenedVaultRehashesAndNeverReturnsTamperedStage()=fixture {root,vault ->
        val bytes=byteArrayOf(1,2,3);val saved=stage(vault,bytes)
        File(committed(root).single(),"bytes").writeBytes(byteArrayOf(3,2,1))
        val reopened=AndroidListingVideoVault(root)
        assertFails{reopened.verify(scope,saved)}
        var called=false
        assertFails{reopened.withVerifiedInput(scope,saved){called=true}}
        assertFalse(called)
        assertFails{reopened.discard(scope,saved)}
        Unit
    }
    @Test fun cancellationInterruptsSyntheticBlockingSourceClosesAndRetiresTemp()=fixture {root,vault ->
        kotlinx.coroutines.coroutineScope {
            val started=CompletableDeferred<Unit>();val release=CountDownLatch(1);val closed=AtomicBoolean(false)
            val input=object:InputStream(){
                override fun read():Int=error("Use chunks")
                override fun read(b:ByteArray,off:Int,len:Int):Int{started.complete(Unit);release.await();return -1}
                override fun close(){closed.set(true)}
            }
            val pending=async{vault.stage(scope,upload,format,{input},frame)}
            try{withTimeout(5_000){started.await()};withTimeout(5_000){pending.cancelAndJoin()}}
            finally{release.countDown()}
            assertTrue(closed.get());assertTrue(committed(root).isEmpty());assertTrue(temporary(root).isEmpty())
        }
    }
    private suspend fun collectLease(reader:ListingVideoChunkReader):ByteArray {
        val output=ByteArrayOutputStream()
        val buffer=ByteArray(65_542)
        while(true){
            val n=reader.read(buffer,3,65_536)
            if(n<0)break
            assertTrue(n in 1..65_536)
            output.write(buffer,3,n)
        }
        assertEquals(-1,reader.read(buffer,3,1))
        return output.toByteArray()
    }
    @Test fun suspendLeaseStreamsExactChunksAndRevokesReaderAfterEof()=fixture {_,vault ->
        val bytes=ByteArray(131_077){(it%251).toByte()}
        val saved=stage(vault,bytes)
        var captured:ListingVideoChunkReader?=null
        var result:ByteArray?=null
        vault.readVerified(scope,saved){reader->captured=reader;result=collectLease(reader)}
        assertContentEquals(bytes,assertNotNull(result))
        assertFails{assertNotNull(captured).read(ByteArray(1),0,1)}
        assertTrue(vault.verify(scope,saved))
    }
    @Test fun partialOrInvalidConsumerNeverSealsAndStageCanBeReopened()=fixture {_,vault ->
        val bytes=byteArrayOf(1,2,3);val saved=stage(vault,bytes)
        assertFails{vault.readVerified(scope,saved){it.read(ByteArray(1),0,1)}}
        assertFails{vault.readVerified(scope,saved){
            assertFails{it.read(ByteArray(65_537),0,65_537)}
            assertFails{it.read(ByteArray(1),0,1)}
        }}
        assertFails{vault.readVerified(scope,saved){reader->
            assertFails{reader.read(ByteArray(4),Int.MAX_VALUE,1)}
        }}
        vault.readVerified(scope,saved){assertContentEquals(bytes,collectLease(it))}
        assertTrue(vault.verify(scope,saved))
    }
    @Test fun foreignOrChangedStageNeverCallsSuspendConsumer()=fixture {root,vault ->
        val saved=stage(vault,byteArrayOf(1,2,3))
        var called=false
        assertFails{vault.readVerified(scope.copy(owner=other),saved){called=true}}
        assertFails{vault.readVerified(scope,saved.copy(sha256="b".repeat(64))){called=true}}
        assertFalse(called)
        File(committed(root).single(),"bytes").writeBytes(byteArrayOf(3,2,1))
        assertFails{vault.readVerified(scope,saved){called=true}}
        assertFalse(called)
    }
    @Test fun lockRemainsHeldAcrossSuspensionUntilConsumerAndFdFinish()=fixture {_,vault ->
        kotlinx.coroutines.coroutineScope {
            val saved=stage(vault,byteArrayOf(1,2,3))
            val started=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
            val read=async{vault.readVerified(scope,saved){reader->
                val first=ByteArray(1);assertEquals(1,reader.read(first,0,1));assertEquals(1.toByte(),first[0])
                started.complete(Unit);release.await()
                assertContentEquals(byteArrayOf(2,3),collectLease(reader))
            }}
            try {
                withTimeout(5_000){started.await()}
                val discard=async(start=CoroutineStart.UNDISPATCHED){vault.discard(scope,saved)}
                assertFalse(discard.isCompleted)
                release.complete(Unit)
                withTimeout(5_000){read.await();assertTrue(discard.await())}
            } finally {release.complete(Unit)}
        }
    }
    @Test fun cancellationRevokesReaderAndReleasesLockWithoutDeletingStage()=fixture {_,vault ->
        kotlinx.coroutines.coroutineScope {
            val saved=stage(vault,byteArrayOf(1,2,3));val started=CompletableDeferred<Unit>()
            var captured:ListingVideoChunkReader?=null
            val job=async{vault.readVerified(scope,saved){reader->
                captured=reader;assertEquals(1,reader.read(ByteArray(1),0,1));started.complete(Unit);awaitCancellation()
            }}
            try{withTimeout(5_000){started.await()};withTimeout(5_000){job.cancelAndJoin()}}
            finally{job.cancel()}
            assertFails{assertNotNull(captured).read(ByteArray(1),0,1)}
            assertTrue(withTimeout(5_000){vault.verify(scope,saved)})
            vault.readVerified(scope,saved){assertContentEquals(byteArrayOf(1,2,3),collectLease(it))}
        }
    }
    @Test fun streamDigestRejectsSameLengthCorruptionAfterInitialRehash()=fixture {root,vault ->
        val saved=stage(vault,byteArrayOf(1,2,3))
        assertFails{vault.readVerified(scope,saved){reader->
            assertEquals(1,reader.read(ByteArray(1),0,1))
            // Synthetic direct tamper simulates corruption outside the trusted vault lock.
            RandomAccessFile(File(committed(root).single(),"bytes"),"rw").use{it.seek(1);it.write(9)}
            collectLease(reader)
        }}
        assertFails{vault.verify(scope,saved)}
        Unit
    }
}
