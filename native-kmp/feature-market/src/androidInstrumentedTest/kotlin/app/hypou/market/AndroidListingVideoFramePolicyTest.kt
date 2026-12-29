package app.hypou.market

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Pure boundary checks plus absent/private-path rejection. No file is created or decoded here. */
@RunWith(AndroidJUnit4::class)
class AndroidListingVideoFramePolicyTest {
    @Test fun sourceDimensionsRejectUnknownOverflowAndOversize(){
        assertTrue(decoderSourceDimensionsAllowed(4096,2160))
        assertTrue(decoderSourceDimensionsAllowed(2160,4096))
        assertFalse(decoderSourceDimensionsAllowed(4096,2161))
        assertFalse(decoderSourceDimensionsAllowed(4097,1))
        assertFalse(decoderSourceDimensionsAllowed(Int.MAX_VALUE,Int.MAX_VALUE))
        assertFalse(decoderSourceDimensionsAllowed(null,100))
        assertFalse(decoderSourceDimensionsAllowed(100,null))
        assertFalse(decoderSourceDimensionsAllowed(0,100))
        assertFalse(decoderSourceDimensionsAllowed(-1,100))
    }
    @Test fun scaledOutputRequiresBoundedPositiveDimensionsAllocationAndRows(){
        assertTrue(decoderOutputAllowed(512,512,1_048_576,2048))
        assertTrue(decoderOutputAllowed(512,512,2_097_152,4096))
        assertFalse(decoderOutputAllowed(513,1,4096,4096))
        assertFalse(decoderOutputAllowed(1,513,4096,4))
        assertFalse(decoderOutputAllowed(512,512,2_097_153,4096))
        assertFalse(decoderOutputAllowed(512,512,1024,2048))
        assertFalse(decoderOutputAllowed(1,1,0,4))
        assertFalse(decoderOutputAllowed(1,1,4,0))
        assertFalse(decoderOutputAllowed(0,1,4,4))
    }
    @Test fun recognizedContainerAliasesNeverConvertImageAudioOrUnknownMimeToVideo(){
        for(format in listOf(ListingVideoFormat.MP4,ListingVideoFormat.MOV,ListingVideoFormat.M4V)){
            for(mime in listOf("video/mp4","video/quicktime","video/x-m4v"))
                assertTrue(decoderMimeMatches(format,mime))
            assertFalse(decoderMimeMatches(format,"video/webm"))
        }
        assertTrue(decoderMimeMatches(ListingVideoFormat.WEBM,"video/webm"))
        assertFalse(decoderMimeMatches(ListingVideoFormat.WEBM,"video/mp4"))
        for(format in ListingVideoFormat.entries)for(mime in listOf(null,"image/jpeg","audio/mp4","video/avi","application/octet-stream"))
            assertFalse(decoderMimeMatches(format,mime))
    }
    @Test fun missingNonVaultPathIsUnknownAndInterruptedCallPropagates(){
        val privateRoot=InstrumentationRegistry.getInstrumentation().targetContext.noBackupFilesDir
        val verifier=AndroidListingVideoFrameVerifier(privateRoot)
        val absent=File(privateRoot,"not-a-staged-video")
        assertSame(ListingVideoFrameEvidence.Unknown,verifier.verify(absent,ListingVideoFormat.MP4))
        // Also valid on API24–26: the guarded API27 symbol must not be invoked.
        if(Build.VERSION.SDK_INT<27)assertSame(ListingVideoFrameEvidence.Unknown,verifier.verify(absent,ListingVideoFormat.WEBM))
        Thread.currentThread().interrupt()
        try {
            try{verifier.verify(absent,ListingVideoFormat.MP4);fail("Cancellation not propagated")}
            catch(_:CancellationException){}
        } finally {Thread.interrupted()}
    }
}
