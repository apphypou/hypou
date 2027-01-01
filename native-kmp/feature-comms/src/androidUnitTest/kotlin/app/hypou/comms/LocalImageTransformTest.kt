package app.hypou.comms

import org.junit.Assert.*
import org.junit.Test

class LocalImageTransformTest {
    @Test fun originalFitCannotPanBeyondImage(){
        val x=localImageTransform(LocalImageTransform(),1f,999f,-999f,0f,0f,100f,200f,100f,100f)
        assertEquals(LocalImageTransform(),x)
    }
    @Test fun limitsPanToActualFittedImageAndNotScreenRectangle(){
        val x=localImageTransform(LocalImageTransform(),2f,999f,999f,0f,0f,100f,200f,100f,100f)
        assertEquals(2f,x.scale,.001f);assertEquals(50f,x.x,.001f);assertEquals(0f,x.y,.001f)
    }
    @Test fun pinchAroundFingerFocusPreservesClampedAnchorAndCapsScale(){
        val x=localImageTransform(LocalImageTransform(),2f,0f,0f,25f,0f,100f,100f,100f,100f)
        assertEquals(2f,x.scale,.001f);assertEquals(-25f,x.x,.001f)
        val capped=localImageTransform(x,100f,0f,0f,0f,0f,100f,100f,100f,100f)
        assertEquals(4f,capped.scale,.001f);assertTrue(kotlin.math.abs(capped.x)<=150f)
        val reset=localImageTransform(capped,.001f,0f,0f,0f,0f,100f,100f,100f,100f)
        assertEquals(LocalImageTransform(),reset)
    }
    @Test fun invalidGeometryNeverInventsTransform(){
        val x=LocalImageTransform(2f,10f,0f)
        assertEquals(x,localImageTransform(x,Float.NaN,0f,0f,0f,0f,100f,100f,100f,100f))
        assertEquals(x,localImageTransform(x,2f,0f,0f,0f,0f,0f,100f,100f,100f))
        assertEquals(LocalImageTransform(),localImageTransform(LocalImageTransform(0f),1f,0f,0f,0f,0f,100f,100f,100f,100f))
    }
}
