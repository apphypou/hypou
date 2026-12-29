package app.hypou.market

import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.*

class ListingVideoPhotoByteProofTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.example.invalid",id(1),id(2))
    private fun jpeg(size:Int=131_078)=ByteArray(size){index->(index%251).toByte()}.also{
        it[0]=0xff.toByte();it[1]=0xd8.toByte()
        it[it.size-2]=0xff.toByte();it[it.size-1]=0xd9.toByte()
    }
    private fun fingerprint(bytes:ByteArray)=ListingVideoPhotoFingerprint(id(3),0,bytes.size,
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){(it.toInt() and 255).toString(16).padStart(2,'0')})
    private class Reader(private val bytes:ByteArray,private val chunk:Int=65_536):ListingVideoChunkReader{
        var offset=0;var calls=0;var largest=0
        override suspend fun read(buffer:ByteArray,offset:Int,length:Int):Int {
            calls++;largest=maxOf(largest,length)
            if(this.offset==bytes.size)return -1
            val n=minOf(length,chunk,bytes.size-this.offset)
            bytes.copyInto(buffer,offset,this.offset,this.offset+n)
            this.offset+=n
            return n
        }
    }
    private fun intent(photo:ListingVideoPhotoFingerprint,upload:String=id(5)):ListingVideoPhotoPhaseV3 {
        val listing=MarketListing(scope.item,"Câmera","Descrição","Eletrônicos","used","São Paulo",10000,2,
            listOf(MarketPhoto(photo.photoId,false,photo.byteCount)),true)
        val row=mapOf("id" to scope.item,"user_id" to scope.owner,"status" to "pending_moderation","deleted_at" to null,
            "name" to "Câmera","description" to "Descrição","location" to "São Paulo","category" to "Eletrônicos",
            "condition" to "used","stock_quantity" to 2L,"reserved_quantity" to 0L,"market_value" to 10000L,
            "margin_up" to 15L,"margin_down" to 10L,"item_videos" to emptyList<Any?>(),"item_images" to emptyList<Any?>())
        val reply=MarketReply(200,listOf(row),listOf(row))
        val draft=ListingVideoDraft(upload,ListingVideoFormat.MP4,1024,"c".repeat(64),true)
        val base=ListingVideoJournalV2.reserve(scope,upload,listing).recordStage(draft).claimItemWrite()
            .observePending(assertNotNull(pendingListingVideoAdmission(scope,listing,reply)))
        return ListingVideoPhotoPhaseV3.begin(base,ListingVideoPhotoManifest.freeze(scope,listing,listOf(photo)),
            assertNotNull(emptyPendingVideoPhotos(base,reply)))
    }
    private suspend fun verify(photo:ListingVideoPhotoFingerprint,reader:ListingVideoChunkReader,
        status:Int=200,path:String=photo.path(scope),mime:String="image/jpeg",current:()->Boolean={true}) =
        verifyListingVideoPhotoBytes(intent(photo),photo,status,path,mime,reader,current)

    @Test fun actualBytesAcrossBoundedChunksMatchExpectedDigestAndScope()=runBlocking {
        for(chunk in listOf(1,127,65_536)){
            val bytes=jpeg(if(chunk==1)16 else 131_078)
            val photo=fingerprint(bytes);val reader=Reader(bytes,chunk)
            val receipt=assertNotNull(verify(photo,reader))
            assertTrue(receipt.matches(intent(photo),photo))
            assertFalse(receipt.matches(intent(photo,id(9)),photo))
            assertFalse(receipt.matches(intent(photo),photo.copy(position=1)))
            assertEquals(bytes.size,reader.offset)
            assertTrue(reader.largest<=65_536)
        }
    }

    @Test fun metadataAloneAndWrongRouteDoNotReadOrProduceReceipt()=runBlocking {
        val bytes=jpeg(16);val photo=fingerprint(bytes)
        val reader=Reader(bytes)
        for(status in listOf(0,204,206,301,403))assertNull(verify(photo,reader,status=status))
        assertNull(verify(photo,reader,path=photo.path(scope.copy(owner=id(9)))))
        assertNull(verify(photo,reader,mime="video/mp4"))
        assertEquals(0,reader.calls)
        assertNull(verify(photo,ListingVideoChunkReader{_,_,_->-1})) // even HTTP 200 with no bytes
    }

    @Test fun tamperTruncateExtraBytesOrInvalidJpegMarkersAreRejected()=runBlocking {
        val bytes=jpeg(16);val photo=fingerprint(bytes)
        assertNull(verify(photo,Reader(bytes.copyOf().also{it[5]=0})))
        assertNull(verify(photo,Reader(bytes.copyOf(bytes.size-1))))
        assertNull(verify(photo,Reader(bytes+1.toByte())))
        val invalidStart=bytes.copyOf().also{it[0]=0}
        val invalidEnd=bytes.copyOf().also{it[it.lastIndex]=0}
        assertNull(verify(fingerprint(invalidStart),Reader(invalidStart)))
        assertNull(verify(fingerprint(invalidEnd),Reader(invalidEnd)))
    }

    @Test fun stalledInvalidReadOrRetiredCurrentLeaseNeverProducesReceipt():Unit=runBlocking {
        val bytes=jpeg(16);val photo=fingerprint(bytes)
        var calls=0
        assertNull(verify(photo,ListingVideoChunkReader{_,_,_->calls++;0}))
        assertEquals(9,calls)
        assertNull(verify(photo,ListingVideoChunkReader{_,_,length->length+1}))
        var current=true
        val backing=Reader(bytes,4)
        val retirement=ListingVideoChunkReader{b,o,n->backing.read(b,o,n).also{current=false}}
        assertNull(verify(photo,retirement,current={current}))
        assertFailsWith<CancellationException>{verify(photo,ListingVideoChunkReader{_,_,_->throw CancellationException("cancelled")})}
    }
}
