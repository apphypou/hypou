package app.hypou.market

import android.annotation.TargetApi
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import kotlinx.coroutines.CancellationException

/** Android-only decoder for a file staged by AndroidListingVideoVault, never a URI or URL.
 * API 24–26 cannot request a bounded scaled frame; they deliberately fail closed.
 * API 27+ bounds requested/returned output and rejects excessive declared source dimensions.
 * The platform may allocate internal codec buffers; this is not a process memory sandbox.
 * Call only from the vault's interruptible IO lane; no synchronous UI-thread decoding. */
internal class AndroidListingVideoFrameVerifier(appPrivateRoot:File):ListingVideoFrameVerifier {
    private val root=File(appPrivateRoot.canonicalFile,"hypou-listing-video-v1")

    override fun verify(file:File,format:ListingVideoFormat):ListingVideoFrameEvidence {
        decoderActive()
        if(Build.VERSION.SDK_INT<27)return ListingVideoFrameEvidence.Unknown
        return try {
            val staged=privateStage(file) ?:return ListingVideoFrameEvidence.Unknown
            Api27.verify(staged,format)
        } catch(e:CancellationException){throw e}
          catch(_:IOException){decoderActive();ListingVideoFrameEvidence.Unknown}
          catch(_:RuntimeException){decoderActive();ListingVideoFrameEvidence.Unknown}
        finally {decoderActive()}
    }

    private fun privateStage(file:File):File? {
        val base=root.canonicalFile
        if(base!=root.absoluteFile || !base.isDirectory)return null
        val canonical=file.canonicalFile
        if(canonical!=file.absoluteFile || !canonical.isFile || canonical.length() !in 1L..52_428_800L)return null
        val prefix=base.path+File.separator
        if(!canonical.path.startsWith(prefix))return null
        val parts=canonical.path.removePrefix(prefix).split(File.separatorChar)
        // Exact vault staging layout: project hash / owner / item / temporary directory / bytes.
        if(parts.size!=5 || !PROJECT.matches(parts[0]) || !UUID.matches(parts[1]) ||
            !UUID.matches(parts[2]) || !TEMP.matches(parts[3]) || parts[4]!="bytes")return null
        return canonical
    }

    private companion object {
        val PROJECT=Regex("[0-9a-f]{64}")
        val UUID=Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        val TEMP=Regex("video-[A-Za-z0-9_-]+\\.tmp")
    }

    // Isolate the API-27 symbol from execution on minSDK 24–26.
    @TargetApi(27)
    private object Api27 {
        fun verify(file:File,format:ListingVideoFormat):ListingVideoFrameEvidence {
            val retriever=MediaMetadataRetriever()
            try {
                return FileInputStream(file).use{input->
                    decoderActive()
                    val length=file.length()
                    if(length !in 1L..52_428_800L)return@use ListingVideoFrameEvidence.Unknown
                    retriever.setDataSource(input.fd,0L,length)
                    decoderActive()
                    val hasVideo=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
                    val mime=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                    val width=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                    val height=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                    if(hasVideo!="yes" || !decoderMimeMatches(format,mime) ||
                        !decoderSourceDimensionsAllowed(width,height))
                        return@use ListingVideoFrameEvidence.Unknown
                    decoderActive()
                    // One representative sync frame; never use the unbounded getFrameAtTime API.
                    val bitmap=retriever.getScaledFrameAtTime(-1L,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        DECODER_PREVIEW_SIDE,DECODER_PREVIEW_SIDE) ?:return@use ListingVideoFrameEvidence.Unknown
                    try {
                        decoderActive()
                        if(bitmap.isRecycled || bitmap.config==Bitmap.Config.HARDWARE ||
                            !decoderOutputAllowed(bitmap.width,bitmap.height,bitmap.allocationByteCount,bitmap.rowBytes))
                            return@use ListingVideoFrameEvidence.Unknown
                        // Touch the actual software pixel. A black frame is still a valid frame;
                        // no metadata-only or non-null handle is considered evidence.
                        bitmap.getPixel(bitmap.width/2,bitmap.height/2)
                        decoderActive()
                        ListingVideoFrameEvidence.Decoded(bitmap.width,bitmap.height)
                    } finally {if(!bitmap.isRecycled)bitmap.recycle()}
                }
            } finally {retriever.release()}
        }
    }
}

internal const val DECODER_PREVIEW_SIDE=512
private const val MAX_DECLARED_SIDE=4096
private const val MAX_DECLARED_PIXELS=8_847_360L // at most DCI 4K
private const val MAX_BITMAP_BYTES=2_097_152L // 512 x 512 x 8, including padded allocation

private fun decoderActive() {
    if(Thread.currentThread().isInterrupted)throw CancellationException("Video frame verification interrupted.")
}

/** Local conservative preflight limits, not a claim that arbitrary codec internals are bounded. */
internal fun decoderSourceDimensionsAllowed(width:Int?,height:Int?):Boolean =
    width!=null && height!=null && width in 1..MAX_DECLARED_SIDE && height in 1..MAX_DECLARED_SIDE &&
        width.toLong()*height.toLong()<=MAX_DECLARED_PIXELS
internal fun decoderOutputAllowed(width:Int,height:Int,allocation:Int,rowBytes:Int):Boolean =
    width in 1..DECODER_PREVIEW_SIDE && height in 1..DECODER_PREVIEW_SIDE &&
        allocation>0 && rowBytes>0 && allocation.toLong()<=MAX_BITMAP_BYTES &&
        rowBytes.toLong()*height.toLong() in 1L..allocation.toLong()

/** Decoder-reported container MIME is a preflight, not the actual frame proof.
 * Android may label MOV/M4V as MP4; preserve the normalized selected format in the vault. */
internal fun decoderMimeMatches(format:ListingVideoFormat,actual:String?):Boolean =
    when(format) {
        ListingVideoFormat.MP4,ListingVideoFormat.MOV,ListingVideoFormat.M4V ->
            actual in setOf("video/mp4","video/quicktime","video/x-m4v")
        ListingVideoFormat.WEBM -> actual=="video/webm"
    }
