package app.hypou.market

import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/** Synthetic bytes only: no actual video, decoder, socket, provider or upload. */
class AndroidListingVideoByteProofTest {
    private val id="00000000-0000-4000-8000-000000000001"
    private fun digest(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString(""){(it.toInt() and 255).toString(16).padStart(2,'0')}
    private fun draft(bytes:ByteArray)=ListingVideoDraft(id,ListingVideoFormat.MP4,bytes.size.toLong(),digest(bytes),true)
    private class Source(private val bytes:ByteArray,private val pieces:Int=Int.MAX_VALUE):ListingVideoChunkReader {
        var cursor=0
        var eofReads=0
        val requested=mutableListOf<Int>()
        override suspend fun read(buffer:ByteArray,offset:Int,length:Int):Int {
            check(buffer.size==65_536 && offset==0 && length in 1..65_536)
            requested+=length
            if(cursor==bytes.size){eofReads++;return -1}
            val n=minOf(length,bytes.size-cursor,pieces)
            bytes.copyInto(buffer,offset,cursor,cursor+n);cursor+=n;return n
        }
    }
    @Test fun exactMultiChunkDigestAndEofAreMeasuredWithoutWholeFileReads()=runBlocking {
        val bytes=ByteArray(131_081){(it%251).toByte()};val expected=draft(bytes)
        val source=Source(bytes,16_777);var copied=0
        val result=measureListingVideoBytes(expected,source){buffer,n->
            assertTrue(n in 1..65_536)
            assertContentEquals(bytes.copyOfRange(copied,copied+n),buffer.copyOfRange(0,n))
            copied+=n
        }
        assertEquals(ListingVideoByteEvidence(expected.byteCount,expected.sha256),result)
        assertEquals(bytes.size,copied);assertEquals(1,source.eofReads)
        assertTrue(source.requested.all{it in 1..65_536})
        assertEquals(1,source.requested.last()) // explicit extra-byte check, not a header promise.
    }
    @Test fun shortExtraOrChangedBytesNeverSealEvidence()=runBlocking {
        val bytes=byteArrayOf(1,2,3,4);val expected=draft(bytes)
        for(other in listOf(byteArrayOf(1,2,3),byteArrayOf(1,2,3,4,5),byteArrayOf(1,2,3,9))){
            assertFailsWith<IllegalStateException>{measureListingVideoBytes(expected,Source(other))}
        }
    }
    @Test fun repeatedEmptyAndOutOfContractReadsFailClosed()=runBlocking {
        val expected=draft(byteArrayOf(1));var zeroReads=0
        assertFailsWith<IllegalStateException>{measureListingVideoBytes(expected,ListingVideoChunkReader{_,_,_->zeroReads++;0})}
        assertEquals(9,zeroReads)
        assertFailsWith<IllegalStateException>{measureListingVideoBytes(expected,ListingVideoChunkReader{_,_,n->n+1})}
        assertFailsWith<IllegalStateException>{measureListingVideoBytes(expected,ListingVideoChunkReader{_,_,_->-2})}
        Unit
    }
    @Test fun withdrawalAfterActualReadCannotForwardChunkOrProduceReceipt()=runBlocking {
        val expected=draft(byteArrayOf(1,2));var current=true;var emitted=0
        val reader=ListingVideoChunkReader{buffer,_,_->buffer[0]=1;current=false;1}
        assertFailsWith<CancellationException>{measureListingVideoBytes(expected,reader,
            active={if(!current)throw CancellationException("retired synthetic owner")},
            sink={_,n->emitted+=n})}
        assertEquals(0,emitted)
    }
    @Test fun cancellationOfActualChunkSourcePropagates()=runBlocking {
        val expected=draft(byteArrayOf(1,2));var reads=0;var emitted=0
        val reader=ListingVideoChunkReader{buffer,_,_->
            if(++reads==1){buffer[0]=1;1}else throw CancellationException("synthetic chunk cancellation")
        }
        assertFailsWith<CancellationException>{measureListingVideoBytes(expected,reader,sink={_,n->emitted+=n})}
        assertEquals(1,emitted);assertEquals(2,reads)
    }
}
