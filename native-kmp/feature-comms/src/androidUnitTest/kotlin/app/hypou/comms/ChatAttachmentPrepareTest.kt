package app.hypou.comms

import java.io.IOException
import java.io.InputStream
import java.util.ArrayDeque
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

/** Actual local Kotlin orchestration with deterministic fake source/transform
 * boundaries. No Android ContentResolver, decoder, network, file or service. */
class ChatAttachmentPrepareTest {
    private class Rig(var mime:String="image/png"):ChatAttachmentPrepareInput,ChatAttachmentPrepareTransform{
        val payload=byteArrayOf(1,2,3,4,5)
        var owner=true;var route=true;var generation=true;var credential=true
        var mimeCalls=0;var opens=0;var reads=0;var closes=0;var transforms=0;var localChecks=0
        var mimeHook:()->Unit={};var openHook:()->Unit={};var readHook:()->Unit={};var transformHook:()->Unit={}
        var scratch:ByteArray?=null;var borrowed:ByteArray?=null;var encoded:ByteArray?=null
        var imageResult:(ByteArray)->ByteArray={byteArrayOf(9,8,7)}
        fun permit()=owner && route && generation
        suspend fun local():Boolean{localChecks++;return credential}
        override fun declaredMime():String{mimeCalls++;mimeHook();return mime}
        override fun open():InputStream{
            opens++;openHook()
            return object:InputStream(){
                var at=0
                override fun read():Int=error("unexpected scalar read")
                override fun read(out:ByteArray,offset:Int,size:Int):Int {
                    reads++;scratch=out;check(closes==0)
                    if(at==payload.size)return -1
                    val n=minOf(size,payload.size-at)
                    payload.copyInto(out,offset,at,at+n);at+=n;readHook();return n
                }
                override fun close(){closes++}
            }
        }
        override suspend fun image(bytes:ByteArray,current:suspend ()->Unit):ByteArray {
            transforms++;borrowed=bytes;current()
            val result=imageResult(bytes);encoded=result;transformHook()
            return result
        }
        override suspend fun av(bytes:ByteArray,declared:String,current:suspend ()->Unit){
            transforms++;borrowed=bytes;current()
            // Exercise the real bounded metadata byte reader, not a codec.
            ChatAttachmentMetadataBytes(bytes,declared,::permit).use{reader->
                val out=ByteArray(bytes.size)
                check(reader.read(0,out,0,out.size)==out.size && out.contentEquals(payload))
                out.fill(0)
            }
            transformHook()
        }
    }
    private suspend fun run(r:Rig,scheme:Boolean=true,io:CoroutineDispatcher=Dispatchers.IO)=
        prepareChatAttachmentLocal(scheme,r::permit,r::local,r,r,io)
    private suspend inline fun <reified T:Throwable> reject(crossinline action:suspend ()->Unit){
        var failure:Throwable?=null
        try{action()}catch(e:Throwable){failure=e}
        assertTrue("Expected fixed failure type",failure is T)
    }
    private fun wiped(bytes:ByteArray?)=assertTrue(bytes?.all{it==0.toByte()}==true)
    private fun exactOne(r:Rig){
        assertEquals(1,r.mimeCalls);assertEquals(1,r.opens);assertEquals(1,r.closes);assertEquals(1,r.transforms)
        wiped(r.scratch)
    }
    @Test fun audioVideoMetadataUsesTheExactSingleBoundedReadAndTransfersOnlyOwnedBytes()=runBlocking{
        for(mime in listOf("audio/mp4","video/mp4")){
            val r=Rig(mime);val (type,output)=run(r)
            try{
                assertEquals(mime,type);assertSame(r.borrowed,output)
                assertArrayEquals(r.payload,output);exactOne(r);assertTrue(r.localChecks>r.reads)
            }finally{output.fill(0)}
        }
    }
    @Test fun imageReturnsOnlyNewBoundedCandidateAndRetiresRawBytes()=runBlocking{
        val r=Rig();val (type,output)=run(r)
        try{
            assertEquals("image/jpeg",type);assertSame(r.encoded,output)
            assertArrayEquals(byteArrayOf(9,8,7),output);wiped(r.borrowed);exactOne(r)
        }finally{output.fill(0)}
    }
    @Test fun badSchemeMimeAndPreRetirementNeverOpenInput()=runBlocking{
        val wrong=Rig();reject<IllegalArgumentException>{run(wrong,false)}
        assertEquals(0,wrong.mimeCalls);assertEquals(0,wrong.opens)
        val bad=Rig("application/pdf");reject<IOException>{run(bad)}
        assertEquals(1,bad.mimeCalls);assertEquals(0,bad.opens)
        val stale=Rig();stale.owner=false
        reject<CancellationException>{run(stale)}
        assertEquals(0,stale.mimeCalls);assertEquals(0,stale.opens)
    }
    @Test fun ownerRouteGenerationAndCredentialLossAtProviderBoundariesCloseAndHold()=runBlocking{
        val mime=Rig();mime.mimeHook={mime.owner=false}
        reject<CancellationException>{run(mime)};assertEquals(0,mime.opens)
        val open=Rig();open.openHook={open.generation=false}
        reject<CancellationException>{run(open)}
        assertEquals(1,open.opens);assertEquals(1,open.closes);assertEquals(0,open.reads)
        for(retire in listOf<(Rig)->Unit>({it.route=false},{it.credential=false})){
            val r=Rig();r.readHook={retire(r)}
            reject<CancellationException>{run(r)}
            assertEquals(1,r.opens);assertEquals(1,r.closes);assertEquals(0,r.transforms);wiped(r.scratch)
        }
    }
    @Test fun retiredOrFailedTransformCannotPublishRawOrEncodedCandidate()=runBlocking{
        val image=Rig();image.transformHook={image.route=false}
        reject<CancellationException>{run(image)}
        wiped(image.borrowed);wiped(image.encoded);exactOne(image)
        val av=Rig("audio/mp4");av.transformHook={av.credential=false}
        reject<CancellationException>{run(av)};wiped(av.borrowed);exactOne(av)
        val failed=Rig("video/mp4");failed.transformHook={throw IOException("fixture transform")}
        reject<IOException>{run(failed)};wiped(failed.borrowed);exactOne(failed)
    }
    @Test fun emptyOversizeOrAliasedImageOutputFailsClosedAndWipes()=runBlocking{
        for(result in listOf<(ByteArray)->ByteArray>({ByteArray(0)},{ByteArray(ChatAttachmentLocalRead.JPEG_CAP+1){42}},{it})){
            val r=Rig();r.imageResult=result
            reject<IOException>{run(r)}
            wiped(r.borrowed);wiped(r.encoded);exactOne(r)
        }
    }

    /** Deterministic real withContext handoff: two dispatchers, no sleep/race. */
    private class Manual:CoroutineDispatcher(){
        private val queue=ArrayDeque<Runnable>()
        override fun dispatch(context:CoroutineContext,block:Runnable){queue.addLast(block)}
        fun runAll(){var count=0;while(queue.isNotEmpty()){check(++count<=32);queue.removeFirst().run()}}
        fun pending()=queue.size
    }
    @Test fun promptCancellationBetweenIOCompletionAndCallerReturnWipesEncodedAndRaw()=runBlocking{
        val r=Rig();val caller=Manual();val io=Manual();val scope=CoroutineScope(SupervisorJob()+caller)
        val pending=scope.async{run(r,io=io)}
        try{
            caller.runAll();assertTrue(io.pending()>0)
            io.runAll();assertTrue(caller.pending()>0)
            assertArrayEquals(byteArrayOf(9,8,7),r.encoded);wiped(r.borrowed)
            pending.cancel();caller.runAll();io.runAll()
            reject<CancellationException>{pending.await()}
            wiped(r.encoded);exactOne(r)
        }finally{scope.cancel();caller.runAll();io.runAll()}
    }
    @Test fun exactLocalCredentialReplacementOnCallerReturnWipesCompletedAV()=runBlocking{
        val r=Rig("video/mp4");val caller=Manual();val io=Manual();val scope=CoroutineScope(SupervisorJob()+caller)
        val pending=scope.async{run(r,io=io)}
        try{
            caller.runAll();io.runAll();assertTrue(caller.pending()>0)
            assertArrayEquals(r.payload,r.borrowed)
            r.credential=false;caller.runAll();io.runAll()
            reject<CancellationException>{pending.await()}
            wiped(r.borrowed);exactOne(r)
        }finally{scope.cancel();caller.runAll();io.runAll()}
    }
}
