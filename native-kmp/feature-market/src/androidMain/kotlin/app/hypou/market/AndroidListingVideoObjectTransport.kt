package app.hypou.market

import io.ktor.utils.io.*
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val VIDEO_CHUNK_BYTES=65_536
internal data class ListingVideoByteEvidence(val byteCount:Long,val sha256:String)

/** Measure the actual bytes while streaming, including an EOF/extra-byte check. Never
 * hold an entire video or derive a receipt from a claimed length/digest or metadata. */
internal suspend fun measureListingVideoBytes(draft:ListingVideoDraft,reader:ListingVideoChunkReader,
    active:suspend ()->Unit={},sink:suspend (ByteArray,Int)->Unit={_,_->}):ListingVideoByteEvidence {
    val digest=MessageDigest.getInstance("SHA-256")
    val buffer=ByteArray(VIDEO_CHUNK_BYTES)
    var size=0L;var empty=0
    while(true){
        currentCoroutineContext().ensureActive();active()
        val limit=minOf(buffer.size.toLong(),draft.byteCount-size+1).toInt()
        val n=reader.read(buffer,0,limit)
        currentCoroutineContext().ensureActive();active()
        check(n in -1..limit){"Leitura de vídeo inválida."}
        if(n<0)break
        if(n==0){check(++empty<=8){"Leitura de vídeo interrompida."};continue}
        empty=0;check(size+n<=draft.byteCount){"Tamanho do vídeo alterado."}
        digest.update(buffer,0,n)
        sink(buffer,n)
        size+=n
    }
    val hex="0123456789abcdef"
    val actual=ListingVideoByteEvidence(size,buildString(64){for(byte in digest.digest()){
        val b=byte.toInt() and 255;append(hex[b ushr 4]);append(hex[b and 15])
    }})
    currentCoroutineContext().ensureActive();active()
    check(actual.byteCount==draft.byteCount && actual.sha256==draft.sha256){"Vídeo não confirmado por bytes."}
    return actual
}

/** No decoder shortcut: source must hold the exact verified private file/lock
 * across the entire suspend callback, and release on cancellation/failure. */
internal class AndroidListingVideoObjectTransport(private val lane:ListingVideoHttpLane,
    private val source:ListingVideoChunkSource) {
    suspend fun uploadAndConfirm(plan:ListingVideoPlan.Replace):ListingVideoObjectReceipt? {
        lane.checkCurrent(plan)
        var invoked=false
        var receipt:ListingVideoObjectReceipt?=null
        source.readVerified(plan.scope,plan.draft){reader->
            check(!invoked);invoked=true
            lane.checkCurrent(plan)
            receipt=lane.uploadThenRead(plan,write={channel->
                measureListingVideoBytes(plan.draft,reader,{lane.checkCurrent(plan)}){bytes,n->
                    channel.writeFully(bytes,0,n)
                }
            },verify={mime,channel->verifyRead(plan,mime,channel)})
        }
        check(invoked)
        lane.checkCurrent(plan)
        return receipt
    }

    suspend fun confirmExisting(plan:ListingVideoPlan.Replace):ListingVideoObjectReceipt? =
        lane.readExisting(plan){mime,channel->verifyRead(plan,mime,channel)}

    private suspend fun verifyRead(plan:ListingVideoPlan.Replace,mime:String,channel:ByteReadChannel):ListingVideoObjectReceipt? {
        val actual=measureListingVideoBytes(plan.draft,ListingVideoChunkReader{buffer,offset,length->
            channel.readAvailable(buffer,offset,length)
        },{lane.checkCurrent(plan)})
        lane.checkCurrent(plan)
        return verifyListingVideoObjectRead(plan,plan.scope,200,plan.scope.proposedPath(plan.draft),
            mime,actual.byteCount,actual.sha256)
    }
}
