package app.hypou.comms

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

/** Synthetic real AndroidX registration + fake result producer. The actual
 * camera external Activity is NEVER started; same-UID FileProvider only.
 * Uses the exact reviewed Android attachment preparation entry point. */
class ChatCameraSelectionCoordinatorProof {
    private val i=InstrumentationRegistry.getInstrumentation()
    private val app get()=i.targetContext.applicationContext
    private val root get()=File(app.cacheDir.canonicalFile,ChatCameraPaths.DIRECTORY)

    private class Registry(private val app:Context):ActivityResultRegistry(){
        data class Launch(val code:Int,val uri:Uri)
        val launches=mutableListOf<Launch>()
        var immediate=false
        override fun <I,O> onLaunch(requestCode:Int,contract:ActivityResultContract<I,O>,input:I,options:ActivityOptionsCompat?) {
            val intent=contract.createIntent(app,input)
            check(intent.action==MediaStore.ACTION_IMAGE_CAPTURE)
            @Suppress("DEPRECATION")
            val uri=checkNotNull(intent.getParcelableExtra<Uri>(MediaStore.EXTRA_OUTPUT))
            check(input==uri)
            check(intent.clipData?.itemCount==1 && intent.clipData?.getItemAt(0)?.uri==uri)
            check(intent.flags==(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
            launches+=Launch(requestCode,uri)
            if(immediate){ChatCameraSelectionCoordinatorProof.write(app,uri);result(requestCode,true)}
        }
        fun result(code:Int,ok:Boolean) { dispatchResult(code,if(ok)Activity.RESULT_OK else Activity.RESULT_CANCELED,Intent()) }
    }
    private companion object {
        fun write(app:Context,uri:Uri){
            val bitmap=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888)
            try{
                bitmap.eraseColor(0xff438833.toInt())
                checkNotNull(app.contentResolver.openOutputStream(uri,"w")).use {
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG,90,it))
                }
            }finally{bitmap.recycle()}
        }
    }
    private class Harness(val app:Context,val registry:Registry,
        port:ChatCameraLaunchPort=ChatCameraRegistryPort(registry)) {
        val route=AtomicBoolean(true);val visible=AtomicBoolean(true)
        val credential=AtomicLong(1);val head=AtomicLong(1);val clock=AtomicLong(100L)
        val witness=ChatCameraCaptureWitness({route.get()}){credential.get()==1L}
        val store=ChatCameraOutputStore(app)
        val gate=ChatCameraCaptureGate({route.get()},{clock.get()},store::allocate,1000)
        val coordinator=ChatCameraSelectionCoordinator(gate,port,{route.get()},{visible.get()},{clock.get()})
        var prepareCalls=0;var publishCalls=0
        fun admission(id:Long=head.get(),reuse:ChatLocalAttachmentPermit?=null)=
            ChatCameraHeadAdmission(id,{head.get()==id},reuse?:ChatLocalAttachmentPermit{head.get()==id && route.get()})
        suspend fun begin(a:ChatCameraHeadAdmission=admission())=coordinator.begin(true,witness,a)
        suspend fun prepare(uri:Uri,permit:()->Boolean,local:ChatLocalAttachmentPermit):Pair<String,ByteArray> {
            prepareCalls++
            return prepareChatAttachmentFromUri(app,uri,permit,local)
        }
        fun publish(bytes:ByteArray):Boolean {
            publishCalls++;assertTrue(bytes.size in 4..65536)
            assertEquals(0xff,bytes[0].toInt() and 255);assertEquals(0xd8,bytes[1].toInt() and 255)
            assertTrue(File(app.cacheDir.canonicalFile,ChatCameraPaths.DIRECTORY).list()?.isEmpty()==true)
            bytes.fill(0);return true
        }
        fun last()=registry.launches.last()
    }
    private fun scope(block:suspend (Harness)->Unit)=runBlocking {
        withContext(Dispatchers.Main.immediate){
            assertEquals(35,Build.VERSION.SDK_INT);assertTrue(Build.HARDWARE in setOf("ranchu","goldfish"))
            assertEquals("app.hypou.comms.kmp.test",i.context.packageName);assertEquals("app.hypou.comms.kmp.test",app.packageName)
            assertEmpty()
            val h=Harness(app,Registry(app))
            try{block(h)}finally{assertTrue(h.coordinator.close());assertEmpty()}
        }
    }
    private fun assertEmpty(){
        assertTrue(root.canonicalFile==root.absoluteFile && (!root.exists() || root.isDirectory && root.list()?.isEmpty()==true))
    }
    private fun gone(uri:Uri){
        assertFalse(File(root,uri.pathSegments.last()).exists())
        try{app.contentResolver.openFileDescriptor(uri,"r")?.close();fail("Retired synthetic URI remains readable")}
        catch(_:FileNotFoundException){}
    }
    private suspend fun accepted(h:Harness,a:ChatCameraHeadAdmission=h.admission()):Boolean =
        h.coordinator.prepareAndPublish(a,h::prepare,h::publish)

    @Test fun returnedCaptureRequiresNewHeadAndDistinctLocalPermitAfterDelegatedStop(){
        scope { h ->
            assertEquals(0,h.registry.launches.size)
            val original=h.admission()
            assertTrue(h.begin(original));val launch=h.last()
            h.visible.set(false);h.coordinator.background();write(app,launch.uri)
            h.registry.result(launch.code,true)
            assertEquals(ChatCameraSelectionPhase.RETURNED,h.coordinator.view.value.phase)
            assertFalse(accepted(h,original));h.visible.set(true)
            assertFalse(accepted(h,original))
            h.head.set(2)
            assertFalse(accepted(h,h.admission(reuse=original.local)))
            assertEquals(0,h.prepareCalls)
            assertTrue(accepted(h));gone(launch.uri)
            assertEquals(1,h.prepareCalls);assertEquals(1,h.publishCalls)
        }
    }

    @Test fun refreshedHeadCannotAdoptCaptureFromRotatedCredential(){
        scope { h ->
            assertTrue(h.begin());val launch=h.last()
            h.visible.set(false);h.coordinator.background();write(app,launch.uri)
            h.registry.result(launch.code,true);h.credential.set(2);h.head.set(2);h.visible.set(true)
            assertFalse(accepted(h));assertEquals(0,h.prepareCalls);assertEquals(0,h.publishCalls)
            gone(launch.uri)
        }
    }

    @Test fun staleAndroidXResultCannotAdoptReplacementAndImmediateResultIsNotOverwritten(){
        scope { h ->
            assertTrue(h.begin());val old=h.last()
            h.coordinator.cancel();gone(old.uri)
            h.registry.immediate=true
            assertTrue(h.begin());val replacement=h.last()
            assertFalse(old.code==replacement.code)
            h.registry.result(old.code,true)
            assertEquals(ChatCameraSelectionPhase.RETURNED,h.coordinator.view.value.phase)
            assertTrue(accepted(h));gone(replacement.uri)
            assertEquals(1,h.publishCalls)
        }
    }

    @Test fun suspendedStartAndBackgroundCannotCloseAReplacement(){
        scope { h ->coroutineScope{
            val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
            val old=async {h.coordinator.begin(true,ChatCameraCaptureWitness({true}){
                entered.complete(Unit);release.await();true},h.admission())}
            entered.await()
            assertEquals(ChatCameraSelectionPhase.STARTING,h.coordinator.view.value.phase)
            assertFalse(h.begin());assertEquals(0,h.registry.launches.size)
            h.coordinator.background() // starting ticket has not allocated or registered
            assertTrue(h.begin());val replacement=h.last()
            release.complete(Unit)
            assertFalse(old.await());assertEquals(ChatCameraSelectionPhase.LAUNCHED,h.coordinator.view.value.phase)
            write(app,replacement.uri);h.registry.result(replacement.code,true)
            assertTrue(accepted(h));gone(replacement.uri)
            assertEquals(1,h.registry.launches.size)
        }}
    }

    @Test fun secondStopAndDeadlineRetireExactOutputBeforeLateResult(){
        scope { h ->
            assertTrue(h.begin());val first=h.last();write(app,first.uri)
            h.coordinator.background();h.coordinator.background();gone(first.uri)
            h.registry.result(first.code,true)
            assertFalse(accepted(h))
            assertTrue(h.begin());val next=h.last();write(app,next.uri)
            h.clock.set(1100L);h.coordinator.tick();gone(next.uri)
            h.registry.result(next.code,true)
            assertFalse(accepted(h));assertEquals(0,h.prepareCalls);assertEquals(0,h.publishCalls)
        }
    }

    @Test fun routeRetirementAfterActualPreparationWipesUnpublishedBytes(){
        scope { h ->coroutineScope{
            assertTrue(h.begin());val launch=h.last();write(app,launch.uri);h.registry.result(launch.code,true)
            val ready=CompletableDeferred<ByteArray>();val release=CompletableDeferred<Unit>()
            val task=async { h.coordinator.prepareAndPublish(h.admission(),{ uri,permit,local ->
                val result=h.prepare(uri,permit,local);ready.complete(result.second);release.await();result
            },h::publish) }
            val unpublished=ready.await()
            assertTrue(unpublished.any{it!=0.toByte()})
            h.route.set(false);h.coordinator.tick();gone(launch.uri)
            release.complete(Unit);assertFalse(task.await())
            assertTrue(unpublished.all{it==0.toByte()});assertEquals(0,h.publishCalls)
        }}
    }

    @Test fun publicationRefusalWipesPreparedBytesAfterRawDeletion(){
        scope {h ->
            assertTrue(h.begin());val launch=h.last();write(app,launch.uri);h.registry.result(launch.code,true)
            var supplied:ByteArray?=null
            assertFalse(h.coordinator.prepareAndPublish(h.admission(),h::prepare){bytes->
                supplied=bytes;gone(launch.uri);false
            })
            assertTrue(checkNotNull(supplied).all{it==0.toByte()})
            assertEquals(0,h.publishCalls)
        }
    }

    @Test fun registrationCleanupHoldCannotPrepareOrAcceptAnotherLaunch(){
        scope { h ->
            val r=Registry(app);val raw=ChatCameraRegistryPort(r)
            var fail=true
            val wrapped=ChatCameraLaunchPort { key,callback ->
                val reg=raw.register(key,callback)
                object:ChatCameraLaunchRegistration{
                    override fun launch(uri:Uri)=reg.launch(uri)
                    override fun unregister(){if(fail)throw IllegalStateException("synthetic hold") else reg.unregister()}
                }
            }
            val second=Harness(app,r,wrapped)
            try{
                assertTrue(second.begin());val launch=second.last();write(app,launch.uri);r.result(launch.code,true)
                assertTrue(second.coordinator.view.value.cleanupHeld);gone(launch.uri)
                assertFalse(accepted(second));assertFalse(second.begin());assertEquals(1,r.launches.size)
                fail=false;assertTrue(second.coordinator.retryCleanup());assertTrue(second.begin())
                second.coordinator.cancel();assertEmpty();assertEquals(2,r.launches.size)
            }finally{fail=false;assertTrue(second.coordinator.retryCleanup());assertTrue(second.coordinator.close())}
        }
    }

    @Test fun registrationTimeUnexpectedResultNeverLaunchesOrPublishes(){
        scope { h ->
            var attempts=0;var unregistered=0
            val wrong=ChatCameraLaunchPort { _,callback ->
                callback(true)
                object:ChatCameraLaunchRegistration{
                    override fun launch(uri:Uri){attempts++}
                    override fun unregister(){unregistered++}
                }
            }
            val second=Harness(app,Registry(app),wrong)
            try{
                assertFalse(second.begin());assertEquals(0,attempts);assertEquals(1,unregistered)
                assertFalse(accepted(second));assertEquals(0,second.publishCalls);assertEmpty()
            }finally{assertTrue(second.coordinator.close())}
        }
    }
}
