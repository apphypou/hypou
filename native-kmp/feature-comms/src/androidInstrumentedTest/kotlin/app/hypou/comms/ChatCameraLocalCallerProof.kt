package app.hypou.comms

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Test

/** Synthetic self-instrumentation only. No camera Activity, external package,
 * actual grant recipient, user photo, provider network or product route. The
 * payload is generated locally, retained only during this exact test. */
class ChatCameraLocalCallerProof {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext
    private val root get()=File(app.cacheDir.canonicalFile,ChatCameraPaths.DIRECTORY)

    private fun fixture(block:(Caller)->Unit){
        assertEquals(35,Build.VERSION.SDK_INT)
        assertTrue(Build.HARDWARE in setOf("ranchu","goldfish"))
        assertEquals("app.hypou.comms.kmp.test",instrumentation.context.packageName)
        assertEquals("app.hypou.comms.kmp.test",app.packageName)
        val result=AtomicReference<Result<Unit>?>(null)
        instrumentation.runOnMainSync {
            result.set(runCatching {
                // Never sweep unknown preexisting files even in the test APK.
                assertTrue(root.canonicalFile==root.absoluteFile && (!root.exists() || root.isDirectory && root.list()?.isEmpty()==true))
                val caller=Caller(app)
                try { block(caller) } finally {
                    assertTrue(caller.gate.close())
                    assertTrue(root.canonicalFile==root.absoluteFile && (!root.exists() || root.isDirectory && root.list()?.isEmpty()==true))
                }
            })
        }
        result.get()!!.getOrThrow()
    }

    private class Handle(val ticket:ChatCameraCaptureGate.Ticket,val target:ChatCameraOutput,val intent:Intent)
    private class Caller(val app:Context){
        var current=true
        var now=100L
        var intentCount=0
        var published=0
        private val store=ChatCameraOutputStore(app)
        val gate=ChatCameraCaptureGate({current},{now},store::allocate,1000)
        // Test entry represents explicit capture action. Never call startActivity.
        fun press():Handle? {
            val ticket=gate.begin(eligible=true)?:return null
            try {
                val output=checkNotNull(gate.claimLaunch(ticket,eligible=true))
                val intent=ChatPhotoTakePicture().createIntent(app,output.uri)
                intentCount++
                return Handle(ticket,output,intent)
            } catch(e:Exception) { gate.launchFailed(ticket);throw e }
        }
        fun fakeResult(handle:Handle,ok:Boolean)=gate.receive(handle.ticket,ok)
        fun fakeWrite(handle:Handle){
            val bitmap=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(0xff225588.toInt())
                checkNotNull(app.contentResolver.openOutputStream(handle.target.uri,"w")).use {
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG,90,it))
                }
            } finally { bitmap.recycle() }
        }
        fun finish(work:ChatCameraCaptureGate.Work<ChatCameraOutput>):Boolean {
            if(!gate.finish(work) || !current)return false
            published++
            return true
        }
    }

    private fun assertLocalGone(handle:Handle){
        val file=File(root,handle.target.uri.pathSegments.last())
        assertFalse(file.exists())
        try {
            app.contentResolver.openFileDescriptor(handle.target.uri,"r")?.close()
            fail("Removed local URI unexpectedly readable")
        } catch(_:FileNotFoundException){ /* Exact provider path removed. */ }
    }
    private fun reject(block:()->Unit){
        try { block();fail("Invalid synthetic input accepted") }
        catch(_:IllegalArgumentException){ /* Exact origin/path boundary. */ }
    }

    @Test fun explicitCaptureBuildsOneScopedIntentOnly(){
        fixture { c ->
            assertEquals(0,c.intentCount)
            assertFalse(c.gate.pending)
            assertNull(c.gate.begin(eligible=false))
            assertEquals(0,c.intentCount)
            val h=checkNotNull(c.press())
            val u=h.target.uri
            assertTrue(ChatCameraPaths.validUri(app,u))
            assertEquals("app.hypou.comms.kmp.test.hypou.comms.camera",u.authority)
            assertEquals(MediaStore.ACTION_IMAGE_CAPTURE,h.intent.action)
            @Suppress("DEPRECATION")
            val actual=h.intent.getParcelableExtra<Uri>(MediaStore.EXTRA_OUTPUT)
            assertEquals(u,actual)
            assertEquals(setOf(MediaStore.EXTRA_OUTPUT),h.intent.extras!!.keySet())
            assertNull(h.intent.data)
            assertNull(h.intent.component)
            assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,h.intent.flags)
            val clip=checkNotNull(h.intent.clipData)
            assertEquals(1,clip.itemCount)
            assertEquals(u,clip.getItemAt(0).uri)
            assertFalse(h.target.hasBoundedOutput())
            assertNull(c.press())
            assertEquals(1,c.intentCount)
            c.gate.cancel(h.ticket)
            assertLocalGone(h)
            assertEquals(0,c.published)
        }
    }

    @Test fun sameUidSyntheticResultPreparesOnlyAfterExplicitEligibilityAndDeletesBeforePublication(){
        fixture { c ->
            val h=checkNotNull(c.press())
            c.gate.background() // expected delegated stop, no actual activity
            assertTrue(c.gate.pending)
            c.fakeWrite(h)
            assertTrue(h.target.hasBoundedOutput())
            assertTrue(c.fakeResult(h,true))
            assertNull(c.gate.prepare(h.ticket,eligible=false))
            assertEquals(0,c.published)
            val work=checkNotNull(c.gate.prepare(h.ticket,eligible=true))
            assertTrue(work.current())
            val bytes=checkNotNull(app.contentResolver.openInputStream(work.target.uri)).use { it.readNBytes(65537) }
            try {
                assertTrue(bytes.size in 4..65536)
                assertEquals(0xff,bytes[0].toInt() and 255)
                assertEquals(0xd8,bytes[1].toInt() and 255)
            } finally { bytes.fill(0) }
            assertTrue(c.finish(work))
            assertFalse(work.current())
            assertLocalGone(h)
            assertFalse(c.fakeResult(h,true))
            assertFalse(c.finish(work))
            assertEquals(1,c.published)
        }
    }

    @Test fun cancelledResultAndReplayedCallbackCannotTouchReplacement(){
        fixture { c ->
            val old=checkNotNull(c.press())
            c.fakeWrite(old)
            assertFalse(c.fakeResult(old,false))
            assertLocalGone(old)
            val fresh=checkNotNull(c.press())
            c.fakeWrite(fresh)
            assertFalse(c.fakeResult(old,true))
            assertTrue(old.target.discard()) // confirmed old object is no-IO
            assertFalse(old.target.revokeGrant())
            assertFalse(old.target.hasBoundedOutput())
            assertTrue(fresh.target.hasBoundedOutput())
            c.gate.cancel(fresh.ticket)
            assertLocalGone(fresh)
            assertEquals(0,c.published)
        }
    }

    @Test fun retiredOwnerCannotReopenOrPublishLateResult(){
        fixture { c ->
            val h=checkNotNull(c.press())
            c.fakeWrite(h)
            assertTrue(c.fakeResult(h,true))
            val w=checkNotNull(c.gate.prepare(h.ticket,eligible=true))
            c.current=false
            c.gate.tick()
            c.current=true
            assertFalse(w.current())
            assertFalse(c.finish(w))
            assertFalse(c.fakeResult(h,true))
            assertNull(c.press())
            assertLocalGone(h)
            assertEquals(0,c.published)
        }
    }

    @Test fun deadlineAndUnexpectedSecondBackgroundDiscardOutputs(){
        fixture { c ->
            val h=checkNotNull(c.press())
            c.fakeWrite(h)
            c.now=1100
            c.gate.tick()
            assertLocalGone(h)
            assertFalse(c.fakeResult(h,true))
            val fresh=checkNotNull(c.press())
            c.fakeWrite(fresh)
            c.gate.background()
            assertTrue(c.gate.pending)
            c.gate.background()
            assertLocalGone(fresh)
            assertFalse(c.fakeResult(fresh,true))
            assertEquals(0,c.published)
        }
    }

    @Test fun providerRootAndContractRejectUnscopedUris(){
        fixture { c ->
            val h=checkNotNull(c.press())
            val u=h.target.uri
            reject { ChatPhotoTakePicture().createIntent(app,u.buildUpon().appendQueryParameter("x","1").build()) }
            reject { ChatPhotoTakePicture().createIntent(app,u.buildUpon().authority("example.invalid").build()) }
            reject { ChatPhotoTakePicture().createIntent(app,Uri.fromFile(File(root,"invalid.jpg"))) }
            val sibling=File.createTempFile("hypou-camera-probe-",".dat",app.cacheDir)
            try {
                reject { FileProvider.getUriForFile(app,ChatCameraPaths.authority(app),sibling) }
            } finally { assertTrue(sibling.delete()) }
            c.gate.cancel(h.ticket)
            assertLocalGone(h)
        }
    }

    @Test fun exactProcessRootFencePreventsSecondCallerAndReleasesAfterCleanup(){
        fixture { c ->
            val h=checkNotNull(c.press())
            val other=Caller(app)
            try {
                try { other.press();fail("Second camera root owner accepted") }
                catch(_:IllegalStateException){ /* Existing live owner holds root. */ }
                assertEquals(0,other.intentCount)
                c.gate.cancel(h.ticket)
                assertLocalGone(h)
                val next=checkNotNull(other.press())
                other.fakeWrite(next)
                assertTrue(h.target.discard())
                assertFalse(h.target.revokeGrant())
                assertTrue(next.target.hasBoundedOutput())
                other.gate.cancel(next.ticket)
                assertLocalGone(next)
            } finally { assertTrue(other.gate.close()) }
        }
    }
}
