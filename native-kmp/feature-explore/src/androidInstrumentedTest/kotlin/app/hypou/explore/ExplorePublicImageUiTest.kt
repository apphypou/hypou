package app.hypou.explore

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExplorePublicImageUiTest {
    @Test fun publicItemPhotoAndVariantsDecodeTheExactAuthorizedSyntheticPixels() {
        val received=ExplorePublicImageFlowProof.success()
        val image=BitmapFactory.decodeByteArray(received,0,received.size)
        assertNotNull(image);assertEquals(2,image.width);assertEquals(1,image.height)
        assertEquals(0xff0078fa.toInt(),image.getPixel(0,0));assertEquals(0xfff55a00.toInt(),image.getPixel(1,0))
    }
    @Test fun redirectBoundariesAndResponseSizeNeverBroadenTheFetch() {ExplorePublicImageFlowProof.boundaries()}
}
