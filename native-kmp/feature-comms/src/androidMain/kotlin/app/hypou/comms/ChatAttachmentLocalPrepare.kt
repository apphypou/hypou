package app.hypou.comms

import java.io.IOException
import java.io.InputStream
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Internal, local-only preparation boundaries. The exact production caller
 * supplies the selected content URI through these closures, never a URL,
 * upload client, service or credentials. Synthetic tests use in-memory input. */
internal interface ChatAttachmentPrepareInput {
    fun declaredMime():String?
    fun open():InputStream?
}
internal interface ChatAttachmentPrepareTransform {
    /** Same IO coroutine only: borrow input, never retain it; return one newly
     * owned bounded JPEG. The transform owns/wipes any candidate it cannot
     * return, including cancellation or a codec failure before return. */
    suspend fun image(bytes:ByteArray,current:suspend ()->Unit):ByteArray
    /** Validate metadata of these same borrowed bytes, not another URI/input.
     * No retained borrow, no upload, no playback or additional source copy. */
    suspend fun av(bytes:ByteArray,declared:String,current:suspend ()->Unit)
}

/** Local selected-file preparation only. The current route/head/form witness
 * is nonblocking; the already captured exact local credential check suspends
 * but never acquires new credentials or performs a request. Every input /
 * transform boundary is checked before and after. A running blocking native
 * operation cannot be revoked, but a retired result cannot be published. */
internal suspend fun prepareChatAttachmentLocal(
    contentScheme:Boolean,permit:()->Boolean,localValid:suspend ()->Boolean,
    input:ChatAttachmentPrepareInput,transform:ChatAttachmentPrepareTransform,
    io:CoroutineDispatcher=Dispatchers.IO,expectedMimePrefix:String?=null
):Pair<String,ByteArray> {
    val handoff=AtomicReference<ByteArray?>(null)
    suspend fun current(){
        currentCoroutineContext().ensureActive()
        if(!permit() || !localValid() || !permit())throw CancellationException("Chat selection retired.")
        currentCoroutineContext().ensureActive()
    }
    try{
        val prepared=withContext(io){
            require(contentScheme)
            current();val declared=requireNotNull(input.declaredMime()).lowercase().substringBefore(';');current()
            if(expectedMimePrefix!=null){require(expectedMimePrefix in setOf("image/","video/","audio/") && declared.startsWith(expectedMimePrefix))}
            val cap=ChatAttachmentLocalRead.rawCap(declared)
            val bytes=ChatAttachmentLocalRead.read(cap,::current,input::open)
            try{
                current()
                val result=if(declared.startsWith("image/")){
                    val encoded=transform.image(bytes,::current)
                    // The transform returned ownership. Store before another
                    // suspension; invalid or aliased results never escape.
                    try{
                        if(encoded===bytes || encoded.size !in 1..ChatAttachmentLocalRead.JPEG_CAP ||
                            !handoff.compareAndSet(null,encoded))throw IOException("Local JPEG unavailable.")
                    }catch(e:Throwable){
                        if(encoded!==bytes && handoff.get()!==encoded)encoded.fill(0)
                        throw e
                    }
                    current()
                    "image/jpeg" to encoded
                }else{
                    require(declared.startsWith("video/") || declared.startsWith("audio/"))
                    transform.av(bytes,declared,::current)
                    current()
                    check(handoff.compareAndSet(null,bytes))
                    declared to bytes
                }
                current()
                result
            }finally{
                if(handoff.get()!==bytes)bytes.fill(0)
            }
        }
        // withContext may discard a completed IO result on prompt cancellation.
        // The outer handoff owns it until the actual caller has re-admitted
        // both route and exact captured local credential on return.
        current()
        check(handoff.compareAndSet(prepared.second,null))
        return prepared
    }finally{handoff.getAndSet(null)?.fill(0)}
}
