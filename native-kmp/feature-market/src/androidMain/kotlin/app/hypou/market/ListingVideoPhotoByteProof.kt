package app.hypou.market

import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Bounded actual-byte measurement for the future authenticated owner photo
 * GET lane. This helper performs no HTTP. The adapter must establish exact
 * same-origin authenticated path and headers (no redirects, range, compressed
 * bodies, public/signed URL) before supplying the response stream. A status,
 * HEAD or Content-Length alone cannot create a receipt. JPEG boundary markers
 * are not a decoder; digest proves identity of the expected bytes only.
 */
internal suspend fun verifyListingVideoPhotoBytes(
    intent:ListingVideoPhotoPhaseV3,photo:ListingVideoPhotoFingerprint,status:Int,
    path:String,mime:String,reader:ListingVideoChunkReader,isCurrent:()->Boolean
):ListingVideoPhotoObjectReceipt? {
    if(intent.phase!=ListingVideoPhotoPhase.PHOTOS_INTENT || photo !in intent.manifest.photos ||
        status!=200 || path!=photo.path(intent.scope) || mime!="image/jpeg")return null
    return try{
        currentCoroutineContext().ensureActive()
        if(!isCurrent())return null
        val digest=MessageDigest.getInstance("SHA-256")
        val buffer=ByteArray(65_536)
        var total=0L
        var empty=0
        var first=-1;var second=-1;var previous=-1;var last=-1
        while(true){
            currentCoroutineContext().ensureActive()
            if(!isCurrent())return null
            // One extra byte permits rejecting a stream longer than the
            // immutable descriptor, including servers that ignored its size.
            val allowed=minOf(buffer.size.toLong(),photo.byteCount-total+1L).toInt()
            val n=reader.read(buffer,0,allowed)
            currentCoroutineContext().ensureActive()
            if(!isCurrent()||n !in -1..allowed)return null
            if(n<0)break
            if(n==0){if(++empty>8)return null;continue}
            empty=0
            if(total+n>photo.byteCount)return null
            for(index in 0 until n){
                val b=buffer[index].toInt() and 255
                if(total+index==0L)first=b
                if(total+index==1L)second=b
                previous=last;last=b
            }
            digest.update(buffer,0,n)
            total+=n
        }
        currentCoroutineContext().ensureActive()
        if(!isCurrent() || total!=photo.byteCount.toLong() ||
            first!=0xff || second!=0xd8 || previous!=0xff || last!=0xd9)return null
        val sha=digest.digest().joinToString(""){(it.toInt() and 255).toString(16).padStart(2,'0')}
        if(!isCurrent())return null
        verifyListingVideoPhotoObjectMeasured(intent,photo,status,path,mime,total,sha)
    }catch(e:CancellationException){throw e}
     catch(_:Exception){null}
}
