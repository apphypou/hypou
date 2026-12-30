package app.hypou.explore

import androidx.test.ext.junit.runners.AndroidJUnit4
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.URI
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicBoolean

/** Synthetic direct response through the exact existing Explore bounded reader.
 * No socket, backend, provider or bytes of a real user's profile. */
@RunWith(AndroidJUnit4::class)
class OwnProfileAvatarMediaProof {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val objectID="00000000-0000-4000-8000-000000000003"
    private val url="https://sandbox.example.invalid/storage/v1/object/public/avatars/$owner/avatar-$objectID.jpg"
    private class Reply(override val status:Int,override val locations:List<String> = emptyList(),
        override val length:Long=3,private val body:ByteArray=byteArrayOf(1,2,3)):ExploreImageResponse{
        var opened=0;var closed=false
        override fun stream():InputStream {opened++;return ByteArrayInputStream(body)}
        override fun close(){closed=true}
    }

    @Test fun publicAvatarDoesNotQualifyForItemMediaRedirectEvenAtSameOrigin(){
        for(target in listOf(
            "https://evil.example.invalid/other",
            "https://sandbox.example.invalid/storage/v1/object/sign/avatars/$owner/avatar-$objectID.jpg?token=opaque")){
            val calls=mutableListOf<URI>();val reply=Reply(302,listOf(target))
            assertNull(ExplorePublicImageFetch.read(url,{calls+=it;reply}))
            assertEquals(listOf(URI(url)),calls);assertEquals(0,reply.opened);assertTrue(reply.closed)
        }
    }

    @Test fun publicAvatarDirectResponseUsesExistingBoundedReadWithoutSecondRequest(){
        val calls=mutableListOf<URI>();val small=Reply(200)
        assertArrayEquals(byteArrayOf(1,2,3),ExplorePublicImageFetch.read(url,{calls+=it;small}))
        assertEquals(listOf(URI(url)),calls);assertEquals(1,small.opened);assertTrue(small.closed)
        val large=Reply(200,length=1_500_001)
        assertNull(ExplorePublicImageFetch.read(url,{calls+=it;large}))
        assertEquals(2,calls.size);assertEquals(0,large.opened);assertTrue(large.closed)
    }

    @Test fun revokedRouteOrMemberBeforePublicGetNeverOpensMedia():Unit=runBlocking{
        var getCalls=0
        val get:(URI)->ExploreImageResponse={getCalls++;Reply(200)}
        try{loadExploreBitmapScoped(url,{true},{false},get);fail("Retired member must cancel.")}
        catch(_:CancellationException){}
        try{loadExploreBitmapScoped(url,{false},{true},get);fail("Retired route must cancel.")}
        catch(_:CancellationException){}
        val route=AtomicBoolean(true)
        try{loadExploreBitmapScoped(url,route::get,{route.set(false);true},get);fail("Retired route must cancel before GET.")}
        catch(_:CancellationException){}
        val member=AtomicBoolean(true)
        try{loadExploreBitmapScoped(url,{member.set(false);true},member::get,get);fail("Retired member must cancel before GET.")}
        catch(_:CancellationException){}
        assertEquals(0,getCalls)
    }

    @Test fun routeRetirementDuringExistingGetPrecludesAnyBitmapOrSecondGet():Unit=runBlocking{
        val route=AtomicBoolean(true);var getCalls=0;val reply=Reply(200)
        try{
            loadExploreBitmapScoped(url,route::get,{true},{getCalls++;route.set(false);reply})
            fail("Retired route must cancel the old result.")
        }catch(_:CancellationException){}
        assertEquals(1,getCalls);assertEquals(0,reply.opened);assertTrue(reply.closed)
        val member=AtomicBoolean(true);val denied=Reply(200)
        try{loadExploreBitmapScoped(url,{true},member::get,{getCalls++;member.set(false);denied});fail("Retired member must cancel before body.")}
        catch(_:CancellationException){}
        assertEquals(2,getCalls);assertEquals(0,denied.opened);assertTrue(denied.closed)
    }


    @Test fun unadmittedDecodedBitmapIsRecycledButTransferredBitmapIsNot():Unit=runBlocking{
        val initial=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888)
        val png=try{ByteArrayOutputStream().use{out->check(initial.compress(Bitmap.CompressFormat.PNG,100,out));out.toByteArray()}}
            finally{initial.recycle()}
        val get:(URI)->ExploreImageResponse={Reply(200,length=png.size.toLong(),body=png)}
        val retiredBitmap=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888)
        val member=AtomicBoolean(true)
        try{
            loadExploreBitmapScoped(url,{true},member::get,get,{_,_->member.set(false);retiredBitmap})
            fail("Retired member must not receive a bitmap.")
        }catch(_:CancellationException){}
        assertTrue(retiredBitmap.isRecycled)
        val accepted=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888)
        try{
            val got=loadExploreBitmapScoped(url,{true},{true},get,{_,_->accepted})
            assertSame(accepted,got);assertFalse(accepted.isRecycled)
        }finally{if(!accepted.isRecycled)accepted.recycle()}
        png.fill(0)
    }


    @Test fun memberRetirementDuringBodyPreventsNextChunkAndDecode():Unit=runBlocking{
        val member=AtomicBoolean(true);var reads=0;var streamClosed=false;var responseClosed=false;var decodes=0
        val response=object:ExploreImageResponse{
            override val status=200
            override val locations=emptyList<String>()
            override val length=3L
            override fun stream():InputStream=object:InputStream(){
                override fun read():Int=error("Chunk read required")
                override fun read(target:ByteArray,offset:Int,length:Int):Int{
                    reads++;target[offset]=1;member.set(false);return 1
                }
                override fun close(){streamClosed=true}
            }
            override fun close(){responseClosed=true}
        }
        try{loadExploreBitmapScoped(url,{true},member::get,{response},{_,_->decodes++;null});fail("Retired member read.")}
        catch(_:CancellationException){}
        assertEquals(1,reads);assertEquals(0,decodes);assertTrue(streamClosed);assertTrue(responseClosed)
    }

    @Test fun actualUnadmittedBitmapIsRecycledWhenDecoderCancelsItsJob():Unit=runBlocking{
        val source=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888)
        val png=try{ByteArrayOutputStream().use{out->check(source.compress(Bitmap.CompressFormat.PNG,100,out));out.toByteArray()}}
            finally{source.recycle()}
        val decoded=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888)
        lateinit var task:Deferred<Bitmap?>
        try {
            task=async(start=CoroutineStart.LAZY){
                loadExploreBitmapScoped(url,{true},{true},
                    {Reply(200,length=png.size.toLong(),body=png)},
                    {_,_->task.cancel(CancellationException("Synthetic decode canceled."));decoded})
            }
            try{task.await();fail("Canceled decoder returned bitmap.")}catch(_:CancellationException){}
            assertTrue(decoded.isRecycled)
        }finally{
            // Fixture cleanup only; an admitted/displayed product bitmap is
            // never recycled by the reader/renderer's retirement path.
            if(!decoded.isRecycled)decoded.recycle()
            png.fill(0)
        }
    }

}
