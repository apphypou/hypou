package app.hypou.comms

import java.io.Closeable
import java.io.IOException

/** Metadata-only borrow of the already bounded, caller-owned attachment.
 * Never opens a URI, descriptor, stream or second payload copy.
 * The witness is atomic/nonblocking (captured route/head/generation + Job),
 * not a callback into Compose or a suspending credential check. The caller
 * still checks the exact credential before/after native metadata boundaries.
 * Close detaches the borrow; caller still owns and retires/publishes bytes. */
internal class ChatAttachmentMetadataBytes(
    payload:ByteArray, declared:String,
    private val current:()->Boolean
):Closeable {
    private var borrowed:ByteArray?=payload
    init {
        require(declared.startsWith("audio/") || declared.startsWith("video/"))
        require(payload.size in 1..ChatAttachmentLocalRead.rawCap(declared))
    }
    private fun denied():Nothing=throw IOException("Local metadata unavailable.")
    private fun admitted():ByteArray {
        val data=borrowed ?:denied()
        if(!current())denied()
        return data
    }
    @Synchronized fun requireCurrent(){
        try{admitted()}catch(e:Throwable){close();throw e}
    }
    @Synchronized fun length():Long{
        try{
            val n=admitted().size.toLong()
            admitted()
            return n
        }catch(e:Throwable){close();throw e}
    }
    @Synchronized fun read(position:Long,output:ByteArray,offset:Int,size:Int):Int{
        try{
            val data=admitted()
            if(output===data || position<0L || offset<0 || size<0 || size>output.size || offset>output.size-size)denied()
            if(size==0){admitted();return 0}
            if(position>=data.size.toLong()){admitted();return -1}
            val start=position.toInt()
            val n=minOf(size,data.size-start)
            data.copyInto(output,offset,start,start+n)
            try{admitted()}catch(e:Throwable){
                // A read invalidated during its bounded copy never returns the
                // just-written range. Native-owned previous copies are outside
                // this contract.
                output.fill(0,offset,offset+n)
                throw e
            }
            return n
        }catch(e:Throwable){close();throw e}
    }
    @Synchronized override fun close(){borrowed=null}
}
