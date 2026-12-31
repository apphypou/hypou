package app.hypou.comms

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.system.Os

/**
 * A completed local recording is an audio-only AAC-in-MP4 container, not
 * merely a readable file. Verify the exact private descriptor with bounded
 * real native metadata before returning any bytes. The caller owns the
 * ledger: failed/uncertain parser release retains the file and capture claim.
 * This validates container/track metadata only, never live codec/recording.
 */
internal fun readVerifiedVoiceRecording(
    output: AndroidPrivateVoiceOutput,
    ledger: VoiceCaptureCleanupLedger
): ByteArray {
    val fd = output.borrowDescriptor()
    require(Os.fstat(fd).st_size in 1L..PrivateVoicePaths.CAP.toLong())
    val maxMs = 120000L

    var metadata: MediaMetadataRetriever? = null
    var metadataUnknown = true
    ledger.beforeAcquire(VoiceCaptureCleanupLedger.Resource.METADATA_RETRIEVER) {
        val exact = metadata
        if (exact == null) !metadataUnknown
        else { exact.release(); metadata = null; metadataUnknown = false; true }
    }
    val retriever = MediaMetadataRetriever()
    metadata = retriever; metadataUnknown = false
    check(output.borrowDescriptor() === fd)
    retriever.setDataSource(fd)
    require(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) == "audio/mp4")
    require(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
    val video = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
    require(video == null || video == "no")
    val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
    require(duration != null && Regex("[1-9][0-9]{0,5}").matches(duration) &&
        duration.toLong() in 1L..maxMs)

    var extractor: MediaExtractor? = null
    var extractorUnknown = true
    ledger.beforeAcquire(VoiceCaptureCleanupLedger.Resource.MEDIA_EXTRACTOR) {
        val exact = extractor
        if (exact == null) !extractorUnknown
        else { exact.release(); extractor = null; extractorUnknown = false; true }
    }
    val tracks = MediaExtractor()
    extractor = tracks; extractorUnknown = false
    check(output.borrowDescriptor() === fd)
    tracks.setDataSource(fd)
    require(tracks.trackCount == 1)
    val track = tracks.getTrackFormat(0)
    require(track.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_AAC)
    require(track.containsKey(MediaFormat.KEY_DURATION) &&
        track.getLong(MediaFormat.KEY_DURATION) in 1L..(maxMs*1000L))
    check(output.borrowDescriptor() === fd)
    return output.readCompleted()
}
