package app.hypou.comms

import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Actual local InputStream reads, no Android resolver, URI, codec,
 * external file, provider or network. Generated deterministic bytes only. */
class ChatAttachmentLocalReadTest {
    private class Stream(
        private val size:Int,
        private val short:Int=65536,
        private val action:(Stream)->Unit={},
        private val onClose:()->Unit={},
        private val forced:Int?=null
    ):InputStream(){
        var consumed=0
            private set
        var reads=0
            private set
        var closes=0
            private set
        var eof=false
            private set
        var largestRequested=0
            private set
        var lastRequested=0
            private set
        var exposedScratch:ByteArray?=null
            private set
        override fun read():Int=error("Unexpected scalar read")
        override fun read(target:ByteArray,offset:Int,length:Int):Int{
            check(closes==0 && offset==0 && length in 1..target.size)
            reads++;largestRequested=maxOf(largestRequested,length);lastRequested=length
            exposedScratch=target
            if(forced!=null){target[0]=71;action(this);return forced}
            if(consumed==size){eof=true;action(this);return -1}
            val n=minOf(length,short,size-consumed)
            repeat(n){i->target[i]=value(consumed+i)}
            consumed+=n
            action(this)
            return n
        }
        override fun close(){closes++;onClose()}
    }
    private companion object { fun value(i:Int)=((i%251)+1).toByte() }
    private class Lease {
        var owner=true;var route=true;var generation=true;var credential=true
        var checks=0
        suspend fun current(){
            currentCoroutineContext().ensureActive()
            checks++
            if(!owner || !route || !generation || !credential)throw CancellationException("fixture retired")
        }
    }
    private suspend fun read(cap:Int,lease:Lease,stream:Stream)=ChatAttachmentLocalRead.read(cap,lease::current){stream}
    private suspend inline fun <reified T:Throwable> rejects(crossinline body:suspend ()->Unit){
        var error:Throwable?=null
        try{body()}catch(e:Throwable){error=e}
        assertTrue("Expected fixed failure type",error is T)
    }
    private fun assertScratchZero(stream:Stream){
        assertTrue(stream.exposedScratch?.all{it==0.toByte()}==true)
        assertEquals(1,stream.closes)
    }
    @Test fun rawMimeCapsMatchExistingImageVideoAudioLimits(){
        assertEquals(15*1024*1024,ChatAttachmentLocalRead.rawCap("image/png"))
        assertEquals(50*1024*1024,ChatAttachmentLocalRead.rawCap("video/mp4"))
        assertEquals(10*1024*1024,ChatAttachmentLocalRead.rawCap("audio/mp4"))
        assertEquals(10*1024*1024,ChatAttachmentLocalRead.JPEG_CAP)
        assertThrows(IOException::class.java){ChatAttachmentLocalRead.rawCap("application/pdf")}
    }
    @Test fun exactCapsReturnOnlyCurrentOwnedBytesAndCloseStream()=runBlocking{
        for(cap in listOf(ChatAttachmentLocalRead.AUDIO_CAP,ChatAttachmentLocalRead.IMAGE_CAP,ChatAttachmentLocalRead.VIDEO_CAP)){
            val lease=Lease();val stream=Stream(cap)
            val result=read(cap,lease,stream)
            try{
                assertEquals(cap,result.size);assertEquals(cap,stream.consumed);assertTrue(stream.eof)
                assertEquals(1,stream.lastRequested);assertEquals(65536,stream.largestRequested)
                for(i in listOf(0,1,65535,65536,cap-1))assertEquals(value(i),result[i])
                assertTrue(lease.checks>stream.reads*2)
                assertScratchZero(stream)
            }finally{result.fill(0)}
        }
    }
    @Test fun overCapProbesExactlyOneAdditionalByteAndNeverReturnsPayload()=runBlocking{
        for(cap in listOf(ChatAttachmentLocalRead.AUDIO_CAP,ChatAttachmentLocalRead.IMAGE_CAP,ChatAttachmentLocalRead.VIDEO_CAP)){
            val stream=Stream(cap+100000)
            rejects<IOException>{read(cap,Lease(),stream)}
            assertEquals(cap+1,stream.consumed);assertFalse(stream.eof);assertEquals(1,stream.lastRequested)
            assertScratchZero(stream)
        }
    }
    @Test fun highlyFragmentedShortReadsKeepExactOrderAcrossChunks()=runBlocking{
        val size=65536+79;val stream=Stream(size,short=7)
        val result=read(ChatAttachmentLocalRead.AUDIO_CAP,Lease(),stream)
        try{assertEquals(size,result.size);assertTrue(result.indices.all{result[it]==value(it)});assertScratchZero(stream)}
        finally{result.fill(0)}
    }
    @Test fun invalidZeroNegativeOverreportedEmptyAndNullStreamsFailClosed()=runBlocking{
        val cap=ChatAttachmentLocalRead.AUDIO_CAP
        for(n in listOf(0,-2,65537)){
            val stream=Stream(1,forced=n)
            rejects<IOException>{read(cap,Lease(),stream)}
            assertScratchZero(stream);assertEquals(1,stream.reads)
        }
        val empty=Stream(0);rejects<IOException>{read(cap,Lease(),empty)};assertScratchZero(empty)
        rejects<IOException>{ChatAttachmentLocalRead.read(cap,Lease()::current){null}}
        rejects<IllegalArgumentException>{ChatAttachmentLocalRead.read(1,Lease()::current){error("Unexpected open")}}
    }
    @Test fun retiredBeforeOpenDoesNotTouchProviderAndRetiredDuringOpenCloses()=runBlocking{
        val cap=ChatAttachmentLocalRead.AUDIO_CAP
        val rejected=Lease();rejected.route=false;var opened=0
        rejects<CancellationException>{ChatAttachmentLocalRead.read(cap,rejected::current){opened++;Stream(9)}}
        assertEquals(0,opened)
        val lease=Lease();val stream=Stream(9)
        rejects<CancellationException>{ChatAttachmentLocalRead.read(cap,lease::current){opened++;lease.owner=false;stream}}
        assertEquals(1,opened);assertEquals(0,stream.reads);assertEquals(1,stream.closes)
    }
    @Test fun ownerRouteGenerationAndCredentialRetirementDuringReadNeverReturnsBytes()=runBlocking{
        for(retire in listOf<(Lease)->Unit>({it.owner=false},{it.route=false},{it.generation=false},{it.credential=false})){
            val lease=Lease()
            val stream=Stream(2*65536,action={if(it.reads==2)retire(lease)})
            rejects<CancellationException>{read(ChatAttachmentLocalRead.AUDIO_CAP,lease,stream)}
            assertEquals(2,stream.reads);assertScratchZero(stream)
        }
    }
    @Test fun retireDuringCloseOrFinalHandoffRejectsCompletedBytes()=runBlocking{
        val lease=Lease();val stream=Stream(11,onClose={lease.generation=false})
        rejects<CancellationException>{read(ChatAttachmentLocalRead.AUDIO_CAP,lease,stream)}
        assertTrue(stream.eof);assertScratchZero(stream)
        val after=Lease();val all=Stream(65536+12);var closedChecks=0
        rejects<CancellationException>{
            ChatAttachmentLocalRead.read(ChatAttachmentLocalRead.AUDIO_CAP,{
                if(all.closes==1 && ++closedChecks==2)after.route=false
                after.current()
            }){all}
        }
        assertEquals(2,closedChecks);assertScratchZero(all)
    }
    @Test fun streamReadExceptionAndCloseExceptionBothRetireOwnedScratch()=runBlocking{
        val readError=Stream(100000,action={if(it.reads==2)throw IOException("fixture read")})
        rejects<IOException>{read(ChatAttachmentLocalRead.AUDIO_CAP,Lease(),readError)}
        assertScratchZero(readError)
        val closeError=Stream(15,onClose={throw IOException("fixture close")})
        rejects<IOException>{read(ChatAttachmentLocalRead.AUDIO_CAP,Lease(),closeError)}
        assertScratchZero(closeError)
    }
    @Test fun canceledCoroutineAfterReadClosesAndDropsBytes()=runBlocking{
        lateinit var cancel:()->Unit
        val stream=Stream(65537,action={if(it.reads==1)cancel()})
        val pending=async(start=CoroutineStart.LAZY){
            ChatAttachmentLocalRead.read(ChatAttachmentLocalRead.AUDIO_CAP,{currentCoroutineContext().ensureActive()}){stream}
        }
        cancel={pending.cancel()}
        pending.start()
        rejects<CancellationException>{pending.await()}
        assertEquals(1,stream.reads);assertScratchZero(stream)
    }
    @Test fun jpegOutputOwnsOneCappedResultAndRejectsFurtherAccess(){
        ChatAttachmentJpegOutput().use{out->
            val chunk=ByteArray(65536){17}
            repeat(ChatAttachmentLocalRead.JPEG_CAP/chunk.size){out.write(chunk,0,chunk.size)}
            val bytes=out.take()
            try{assertEquals(ChatAttachmentLocalRead.JPEG_CAP,bytes.size);assertEquals(17.toByte(),bytes.last())
                assertThrows(IOException::class.java){out.take()};assertThrows(IOException::class.java){out.write(1)}
            }finally{bytes.fill(0)}
        }
    }
    @Test fun jpegOverLimitOrInvalidRangeIsStickyAndEmptyCannotEscape(){
        ChatAttachmentJpegOutput().use{out->
            val chunk=ByteArray(65536)
            repeat(ChatAttachmentLocalRead.JPEG_CAP/chunk.size){out.write(chunk)}
            assertThrows(IOException::class.java){out.write(1)}
            assertThrows(IOException::class.java){out.take()}
        }
        ChatAttachmentJpegOutput().use{out->
            assertThrows(IndexOutOfBoundsException::class.java){out.write(ByteArray(4),3,2)}
            assertThrows(IOException::class.java){out.take()}
        }
        ChatAttachmentJpegOutput().use{out->assertThrows(IOException::class.java){out.take()}}
    }
}
