package app.hypou.market

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import org.junit.Test

class AndroidDraftPhotoTest {
    @Test fun matrixTransformsActualPixelsForEveryExifOrientation(){
        val a=Color.RED;val b=Color.GREEN;val c=Color.BLUE;val d=Color.YELLOW;val e=Color.MAGENTA;val f=Color.CYAN
        val bitmap=Bitmap.createBitmap(intArrayOf(a,b,c,d,e,f),2,3,Bitmap.Config.ARGB_8888)
        val expected=listOf(
            intArrayOf(a,b,c,d,e,f),intArrayOf(b,a,d,c,f,e),
            intArrayOf(f,e,d,c,b,a),intArrayOf(e,f,c,d,a,b),
            intArrayOf(a,c,e,b,d,f),intArrayOf(e,c,a,f,d,b),
            intArrayOf(f,d,b,e,c,a),intArrayOf(b,d,f,a,c,e)
        )
        try {
            (1..8).forEach { orientation ->
                val matrix=Matrix().apply{setValues(exifTransform(orientation))}
                val normalized=Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,matrix,false)
                try {
                    check(normalized.width==if(orientation>=5)3 else 2)
                    check(normalized.height==if(orientation>=5)2 else 3)
                    val pixels=IntArray(6)
                    normalized.getPixels(pixels,0,normalized.width,0,0,normalized.width,normalized.height)
                    check(pixels.contentEquals(expected[orientation-1])){"Orientation "+orientation}
                }finally{if(normalized!==bitmap)normalized.recycle()}
            }
        }finally{bitmap.recycle()}
    }
}
