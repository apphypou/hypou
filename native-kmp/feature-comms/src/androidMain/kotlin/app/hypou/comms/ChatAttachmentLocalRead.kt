package app.hypou.comms

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Dormant local provider read only. Caller supplies the existing captured
 * owner/route/generation/exact credential fence; it must check coroutine
 * cancellation and fail closed. This does not authorize a URI or a send. */
internal object ChatAttachmentLocalRead {
    const val AUDIO_CAP=10*1024*1024
    const val IMAGE_CAP=15*1024*1024
    const val VIDEO_CAP=50*1024*1024
    const val JPEG_CAP=10*1024*1024
    private const val CHUNK=65536
    fun rawCap(declared:String):Int=when{
        declared.startsWith("video/")->VIDEO_CAP
        declared.startsWith("image/")->IMAGE_CAP
        declared.startsWith("audio/")->AUDIO_CAP
        else->throw IOException("Unsupported local media type.")
    }
    /** Owns and wipes scratch/chunks on all exits. A current check after each
     * synchronous provider boundary rejects late data before copying or return.
     * The already started blocking read/close itself cannot be revoked. */
    suspend fun read(cap:Int,current:suspend ()->Unit,open:()->InputStream?):ByteArray {
        require(cap==AUDIO_CAP || cap==IMAGE_CAP || cap==VIDEO_CAP)
        val chunks=ArrayList<ByteArray>(cap/CHUNK+1)
        val scratch=ByteArray(CHUNK)
        // Keep provider-visible scratch separate from owned fixed-size chunks;
        // arbitrarily fragmented short reads cannot allocate one object each.
        var pending=ByteArray(CHUNK)
        var staged=0
        var total=0
        var result:ByteArray?=null
        var transferred=false
        try{
            current()
            val opened=open() ?:throw IOException("Local stream unavailable.")
            opened.use{src->
                current()
                while(true){
                    current()
                    // At the cap, one byte is enough to distinguish exact EOF
                    // from overflow; no unbounded extra provider read.
                    val maxRead=minOf(scratch.size,cap-total+1)
                    val n=src.read(scratch,0,maxRead)
                    current()
                    if(n==-1)break
                    if(n<=0 || n>maxRead || n>cap-total)throw IOException("Local media read limit or framing.")
                    var at=0
                    while(at<n){
                        val count=minOf(n-at,CHUNK-staged)
                        scratch.copyInto(pending,staged,at,at+count)
                        at+=count;staged+=count
                        if(staged==CHUNK){chunks.add(pending);pending=ByteArray(CHUNK);staged=0}
                    }
                    total+=n
                    scratch.fill(0,0,n)
                }
            }
            current()
            if(total==0)throw IOException("Local media empty.")
            val out=ByteArray(total)
            result=out
            var offset=0
            for(chunk in chunks){
                chunk.copyInto(out,offset)
                offset+=chunk.size
                chunk.fill(0)
            }
            pending.copyInto(out,offset,0,staged)
            current()
            transferred=true
            return out
        }finally{
            scratch.fill(0)
            pending.fill(0)
            chunks.forEach{it.fill(0)}
            if(!transferred)result?.fill(0)
        }
    }
}

/** Owns only a local compressed JPEG staging buffer, never a URI or decoder.
 * Cap matches existing final ChatMediaRules image limit. Failure is sticky. */
internal class ChatAttachmentJpegOutput:OutputStream() {
    private val buffer=ByteArray(ChatAttachmentLocalRead.JPEG_CAP)
    private var used=0
    private var closed=false
    private var failed=false
    private fun admit(count:Int){
        if(closed || failed || count<0 || count>buffer.size-used){
            failed=true;throw IOException("Local JPEG limit.")
        }
    }
    override fun write(value:Int){admit(1);buffer[used++]=value.toByte()}
    override fun write(bytes:ByteArray,offset:Int,length:Int){
        if(offset<0 || length<0 || offset>bytes.size || length>bytes.size-offset){
            failed=true;throw IndexOutOfBoundsException("Local JPEG range.")
        }
        admit(length)
        bytes.copyInto(buffer,used,offset,offset+length);used+=length
    }
    fun take():ByteArray{
        if(closed || failed || used==0)throw IOException("Local JPEG unavailable.")
        val result=buffer.copyOf(used)
        close()
        return result
    }
    override fun close(){
        if(!closed){closed=true;buffer.fill(0);used=0}
    }
}
