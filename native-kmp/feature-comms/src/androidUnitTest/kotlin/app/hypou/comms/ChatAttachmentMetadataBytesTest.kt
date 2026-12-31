package app.hypou.comms

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

/** Exact synthetic borrowed byte slices; no Android codec or provider. */
class ChatAttachmentMetadataBytesTest {
    @Test fun onlyExistingAudioVideoCapAndNonemptyBorrowAccepted(){
        for(mime in listOf("audio/mp4","video/mp4")){
            val cap=ChatAttachmentLocalRead.rawCap(mime)
            val exact=ByteArray(cap)
            ChatAttachmentMetadataBytes(exact,mime){true}.use{assertEquals(cap.toLong(),it.length())}
            assertThrows(IllegalArgumentException::class.java){
                ChatAttachmentMetadataBytes(ByteArray(cap+1),mime){true}
            }
            assertThrows(IllegalArgumentException::class.java){ChatAttachmentMetadataBytes(ByteArray(0),mime){true}}
        }
        assertThrows(IllegalArgumentException::class.java){ChatAttachmentMetadataBytes(byteArrayOf(1),"image/jpeg"){true}}
    }
    @Test fun randomReadsReturnExactRangeShortTailZeroAndEofWithoutMutatingBorrow(){
        val a=ByteArray(19){(it+1).toByte()}
        ChatAttachmentMetadataBytes(a,"video/mp4"){true}.use{s->
            val out=ByteArray(9){99}
            assertEquals(19L,s.length())
            assertEquals(4,s.read(5,out,2,4))
            assertArrayEquals(byteArrayOf(99,99,6,7,8,9,99,99,99),out)
            assertEquals(2,s.read(17,out,1,4))
            assertEquals(18.toByte(),out[1]);assertEquals(19.toByte(),out[2])
            assertEquals(0,s.read(Long.MAX_VALUE,out,9,0))
            assertEquals(-1,s.read(Long.MAX_VALUE,out,0,1))
            assertArrayEquals(ByteArray(19){(it+1).toByte()},a)
        }
    }
    @Test fun malformedPositionRangeAndSizeRetireWithoutOutputAccess(){
        for(f in listOf(Triple(-1L,0,1),Triple(0L,-1,1),Triple(0L,0,-1),
            Triple(0L,5,1),Triple(0L,1,Int.MAX_VALUE))){
            val source=ChatAttachmentMetadataBytes(byteArrayOf(1,2,3),"audio/mp4"){true}
            val out=ByteArray(5){77}
            assertThrows(IOException::class.java){source.read(f.first,out,f.second,f.third)}
            assertArrayEquals(ByteArray(5){77},out)
            assertThrows(IOException::class.java){source.length()}
        }
    }
    @Test fun borrowedPayloadCannotAliasDestinationAndBeOverwritten(){
        val a=byteArrayOf(1,2,3)
        val s=ChatAttachmentMetadataBytes(a,"audio/mp4"){true}
        assertThrows(IOException::class.java){s.read(0,a,1,2)}
        assertArrayEquals(byteArrayOf(1,2,3),a)
        assertThrows(IOException::class.java){s.length()}
    }
    @Test fun alreadyRetiredWitnessCannotExposeLengthOrBytesOrRearm(){
        var admitted=true
        val a=byteArrayOf(1,2,3)
        val s=ChatAttachmentMetadataBytes(a,"audio/aac"){admitted}
        admitted=false
        val out=ByteArray(3){66}
        assertThrows(IOException::class.java){s.read(0,out,0,3)}
        admitted=true
        assertArrayEquals(ByteArray(3){66},out)
        assertThrows(IOException::class.java){s.requireCurrent()}
        assertThrows(IOException::class.java){s.length()}
        assertArrayEquals(byteArrayOf(1,2,3),a)
    }
    @Test fun retirementOrExceptionDuringCopyRejectsAndWipesOnlyCopiedRange(){
        for(throws in listOf(false,true)){
            var checks=0
            val s=ChatAttachmentMetadataBytes(byteArrayOf(1,2,3,4),"video/mp4"){
                checks++
                if(checks==2 && throws)throw IllegalStateException("fixture")
                checks!=2
            }
            val out=ByteArray(6){55}
            if(throws)assertThrows(IllegalStateException::class.java){s.read(1,out,2,2)}
            else assertThrows(IOException::class.java){s.read(1,out,2,2)}
            assertArrayEquals(byteArrayOf(55,55,0,0,55,55),out)
            assertThrows(IOException::class.java){s.length()}
        }
    }
    @Test fun closeIsIdempotentDetachesBorrowButPreservesCallerOwnership(){
        val a=byteArrayOf(1,2,3)
        val s=ChatAttachmentMetadataBytes(a,"audio/mp4"){true}
        s.requireCurrent()
        s.close();s.close()
        val out=ByteArray(3){33}
        assertThrows(IOException::class.java){s.read(0,out,0,3)}
        assertThrows(IOException::class.java){s.requireCurrent()}
        assertArrayEquals(ByteArray(3){33},out)
        assertArrayEquals(byteArrayOf(1,2,3),a)
        // Caller may transfer for an explicit send or wipe on rejection;
        // closing a metadata borrow must not mutate the admitted upload bytes.
        a.fill(0)
    }
}
