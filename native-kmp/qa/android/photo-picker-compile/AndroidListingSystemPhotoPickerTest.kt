package app.hypou.market

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.random.Random

/**
 * Dedicated API 35 OFF/disposable emulator test only. No injected result URI, real account,
 * real upload, image permission, camera, or broad MediaStore query. Runner must explicitly
 * provision a fresh, no-account/no-cloud-media, host-egress-blocked emulator and pass hypouDisposablePhotoPicker=true.
 * An unavailable picker or ambiguous tile is a failed gate, never a skip or fallback.
 */
@OptIn(ExperimentalTestApi::class)
class AndroidListingSystemPhotoPickerTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val ownerItem="11111111-1111-4111-8111-111111111111"
    private val oldPhoto="22222222-2222-4222-8222-222222222222"
    private val existing=MarketListing(ownerItem,"Livro A","Descrição sintética","Livros","used","BH",2000,1,
        listOf(MarketPhoto(oldPhoto,true)),false,editing=true).let{d->
        d.copy(editContext=Revision(ownerItem,"active",0,d.fields().mapValues{it.value.toString()},listOf(oldPhoto)).token())
    }
    private class OfflinePort(private val row:MarketListing):MarketRepository by MarketFixture(){
        val prices=AtomicInteger()
        val writes=CopyOnWriteArrayList<MarketListing>()
        val staged=ConcurrentHashMap<String,ByteArray>()
        override suspend fun listings()=listOf(row)
        override suspend fun wishes()=emptyList<MarketWish>()
        override suspend fun trades()=emptyList<MarketTrade>()
        override suspend fun price(listing:MarketListing):MarketPriceReview{
            prices.incrementAndGet();return MarketPriceReview()
        }
        override suspend fun save(listing:MarketListing):MarketModeration{
            writes+=listing;return MarketModeration("saved","Alterações salvas.")
        }
        fun stage(id:String,bytes:ByteArray){
            check(staged.putIfAbsent(id,bytes.copyOf())==null){"Duplicate synthetic stage"}
        }
    }
    private fun scroll(matcher:SemanticsMatcher)=ui.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
    private fun action(text:String){scroll(hasText(text));ui.onNodeWithText(text).performClick()}
    private fun counts(port:OfflinePort,expectedPhotos:Int){
        scroll(hasText("Fotos: $expectedPhotos/10"));ui.onNodeWithText("Fotos: $expectedPhotos/10").assertIsDisplayed()
        ui.runOnIdle{assertEquals(0,port.prices.get());assertTrue(port.writes.isEmpty());assertTrue(port.staged.isEmpty())}
    }
    private val exactTestPackage="app.hypou.market.kmp.test"
    private fun requireDisposable(){
        check(InstrumentationRegistry.getArguments().getString("hypouDisposablePhotoPicker")=="true"){"Dedicated disposable picker runner required"}
        check(Build.VERSION.SDK_INT==35 && Build.HARDWARE in setOf("ranchu","goldfish") &&
            (Build.PRODUCT.startsWith("sdk") || Build.FINGERPRINT.contains("generic"))){"API 35 emulator required"}
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val target=instrumentation.targetContext
        val test=instrumentation.context
        val uid=Process.myUid()
        // This is the self-instrumenting Android library test APK only, never the main application.
        check(target.packageName==exactTestPackage && test.packageName==exactTestPackage &&
            target.applicationInfo.uid==uid && test.applicationInfo.uid==uid &&
            target.packageManager.getPackagesForUid(uid)?.toSet()==setOf(exactTestPackage)){"Unexpected test package or UID"}
        val runner=target.packageManager.getInstrumentationInfo(
            ComponentName(exactTestPackage,"androidx.test.runner.AndroidJUnitRunner"),0)
        check(runner.packageName==exactTestPackage && runner.targetPackage==exactTestPackage){"Unexpected instrumentation target"}
        assertNoBroadPermissions(target)
        val contract=ActivityResultContracts.PickVisualMedia()
        val request=PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        val intent=contract.createIntent(target,request)
        check(intent.action==MediaStore.ACTION_PICK_IMAGES && intent.type=="image/*" &&
            contract.getSynchronousResult(target,request)==null){"HOLD: AndroidX did not choose the framework image picker"}
    }
    private fun assertNoBroadPermissions(context:Context){
        val denied=listOf(Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,Manifest.permission.ACCESS_MEDIA_LOCATION,
            Manifest.permission.CAMERA,Manifest.permission.RECORD_AUDIO,Manifest.permission.INTERNET)
        check(denied.all{context.checkSelfPermission(it)==PackageManager.PERMISSION_DENIED &&
            context.packageManager.checkPermission(it,exactTestPackage)==PackageManager.PERMISSION_DENIED} &&
            !Environment.isExternalStorageManager()){"HOLD: broad media, camera, audio or internet permission granted"}
    }
    /** Read-only checks, no credential/account inspection and never grant/revoke device permissions.
     * Radio flags are not a substitute for the runner's mandatory host egress containment. */
    private fun assertOfflineNoCloud(automation:UiAutomation,context:Context){
        val resolver=context.contentResolver
        check(Settings.Global.getInt(resolver,"airplane_mode_on",-1)==1 &&
            Settings.Global.getInt(resolver,"wifi_on",-1)==0 &&
            Settings.Global.getInt(resolver,"mobile_data",-1)==0){"HOLD: disposable radio-off settings not proven"}
        // AOSP API35 MediaProvider CLI cloud-provider info: EMPTY.toShortString() is "-".
        // Read only, bounded output, never print or persist any returned authority.
        val fd=automation.executeShellCommand("timeout 5 /apex/com.android.mediaprovider/bin/media_provider cloud-provider info")
        val output=ParcelFileDescriptor.AutoCloseInputStream(fd).use{input->
            val bytes=ByteArray(257);var used=0
            while(used<bytes.size){val n=input.read(bytes,used,bytes.size-used);if(n<0)break;check(n>0);used+=n}
            check(used<bytes.size){"HOLD: cloud status receipt exceeded bound"}
            bytes.copyOf(used).toString(Charsets.UTF_8).replace("\r\n","\n")
        }
        check(output=="Current CloudMediaProvider:\n-\n"){"HOLD: no selected cloud media provider not proven"}
    }
    private fun verifyCancelledStable(port:OfflinePort){
        // Observe no accepted photo or stage/write over stable UI; no access to raw callback value.
        repeat(5){
            ui.waitForIdle()
            counts(port,1)
            ui.onNodeWithText("Escolher foto").assertIsEnabled()
            ui.onNodeWithContentDescription("Prévia da foto 2").assertDoesNotExist()
            SystemClock.sleep(200)
        }
    }
    private class Fixture(val uri:Uri,val name:String,val palette:IntArray,val ownerPackage:String)
    /** Unique geometry; all bytes generated locally. No EXIF except the explicitly authored rotation. */
    private fun createFixture(resolver:ContentResolver,ownerPackage:String):Fixture{
        val nonce=UUID.randomUUID()
        val name="hypou-off-picker-$nonce.jpg"
        val r=Random(nonce.mostSignificantBits)
        val palette=intArrayOf(Color.rgb(r.nextInt(180,225),r.nextInt(15,55),r.nextInt(55,100)),
            Color.rgb(r.nextInt(10,50),r.nextInt(140,195),r.nextInt(45,90)),
            Color.rgb(r.nextInt(20,60),r.nextInt(40,85),r.nextInt(185,235)),
            Color.rgb(r.nextInt(215,250),r.nextInt(140,190),r.nextInt(10,50)))
        val uri=checkNotNull(resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            ContentValues().apply{
                put(MediaStore.Images.Media.DISPLAY_NAME,name)
                put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/HypouOfflinePicker")
                put(MediaStore.Images.Media.IS_PENDING,1)
                put(MediaStore.Images.Media.DATE_TAKEN,System.currentTimeMillis())
            }))
        val fixture=Fixture(uri,name,palette,ownerPackage)
        try{
            // Verify exact insert ownership even while pending, before writing any bytes.
            assertOwned(resolver,fixture,allowPending=true)
            val image=Bitmap.createBitmap(128,80,Bitmap.Config.ARGB_8888)
            try{
                for(y in 0 until image.height)for(x in 0 until image.width)
                    image.setPixel(x,y,palette[(if(y<40)0 else 2)+(if(x<64)0 else 1)])
                checkNotNull(resolver.openOutputStream(uri,"w")).use{out->check(image.compress(Bitmap.CompressFormat.JPEG,96,out))}
            }finally{image.recycle()}
            checkNotNull(resolver.openFileDescriptor(uri,"rw")).use{fd->
                val exif=ExifInterface(fd.fileDescriptor)
                exif.setAttribute(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_ROTATE_90.toString())
                exif.saveAttributes()
            }
            check(resolver.update(uri,ContentValues().apply{put(MediaStore.Images.Media.IS_PENDING,0)},null,null)==1)
            assertOwned(resolver,fixture)
            checkNotNull(resolver.openInputStream(uri)).use{input->
                assertEquals(ExifInterface.ORIENTATION_ROTATE_90,ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_UNDEFINED))
            }
            return fixture
        }catch(t:Throwable){
            // An unverified insertion receipt is not permission to delete anything.
            // If exact URI + generated name + MIME + owner cannot be established,
            // fail and let the external disposable emulator teardown remove its userdata.
            try{deleteOwned(resolver,fixture,allowPending=true)}
            catch(cleanup:Throwable){t.addSuppressed(cleanup)}
            throw t
        }
    }
    private fun assertCanonicalFixtureUri(uri:Uri){
        check(uri.scheme=="content" && uri.authority=="media" && uri.query==null && uri.fragment==null)
        val id=uri.lastPathSegment
        check(id!=null && id.matches(Regex("[1-9][0-9]{0,18}")) && id.toLongOrNull()!=null &&
            uri.toString()=="content://media/external_primary/images/media/$id"){"Unexpected synthetic media URI"}
    }
    private fun assertOwned(resolver:ContentResolver,fixture:Fixture,allowPending:Boolean=false){
        assertCanonicalFixtureUri(fixture.uri)
        checkNotNull(resolver.query(fixture.uri,arrayOf(MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,MediaStore.Images.Media.IS_PENDING,MediaStore.MediaColumns.OWNER_PACKAGE_NAME),null,null,null)).use{c->
            check(c.count==1 && c.moveToFirst() && c.getString(0)==fixture.name &&
                c.getString(1)=="image/jpeg" && !c.isNull(2) && (c.getInt(2)==0 || allowPending && c.getInt(2)==1) &&
                c.getString(3)==fixture.ownerPackage){"Unexpected synthetic media row"}
        }
    }
    private fun deleteOwned(resolver:ContentResolver,fixture:Fixture,allowPending:Boolean=false){
        assertOwned(resolver,fixture,allowPending)
        check(resolver.delete(fixture.uri,null,null)==1){"Synthetic photo cleanup failed"}
        checkNotNull(resolver.query(fixture.uri,arrayOf(MediaStore.Images.Media._ID),null,null,null)).use{check(it.count==0)}
    }
    /** CTS-backed Photo Picker package/thumbnail selectors. No app-host window can pass. */
    private val pickerPackage=Regex("com(\\.google)?\\.android\\.providers\\.media(\\.module)?")
    private fun visiblePicker(automation:UiAutomation):Boolean{
        val root=automation.rootInActiveWindow ?:return false
        return try{pickerPackage.matches(root.packageName?.toString().orEmpty())}finally{root.recycle()}
    }
    private fun awaitPicker(automation:UiAutomation){
        val deadline=SystemClock.elapsedRealtime()+15_000
        while(SystemClock.elapsedRealtime()<deadline){
            if(visiblePicker(automation))return
            SystemClock.sleep(100)
        }
        error("HOLD: native system photo picker not visible")
    }
    private fun tiles(automation:UiAutomation):Set<Rect>{
        val root=automation.rootInActiveWindow ?:return emptySet()
        if(!pickerPackage.matches(root.packageName?.toString().orEmpty())){root.recycle();return emptySet()}
        val bounds=linkedSetOf<Rect>();var nodes=0
        fun visit(node:AccessibilityNodeInfo,depth:Int){
            try{
                check(++nodes<=600 && depth<=32){"Unexpected picker hierarchy"}
                val pkg=node.packageName?.toString().orEmpty()
                val id=node.viewIdResourceName.orEmpty()
                val description=node.contentDescription?.toString().orEmpty()
                // Legacy picker has resource icon_thumbnail; modern picker exposes photo/media
                // grid semantics. No known match means HOLD; never select the first arbitrary view.
                if(node.isVisibleToUser && pickerPackage.matches(pkg) &&
                    (id=="$pkg:id/icon_thumbnail" || description=="Media" || description.startsWith("Photo taken on "))){
                    val box=Rect().also(node::getBoundsInScreen)
                    if(box.width()>=40 && box.height()>=40)bounds+=box
                }
                for(i in 0 until node.childCount)node.getChild(i)?.let{visit(it,depth+1)}
            }finally{node.recycle()}
        }
        visit(root,0);return bounds
    }
    private fun similar(actual:Int,expected:Int,tolerance:Int)=
        abs(Color.red(actual)-Color.red(expected))<=tolerance &&
        abs(Color.green(actual)-Color.green(expected))<=tolerance &&
        abs(Color.blue(actual)-Color.blue(expected))<=tolerance
    private fun matchesPalette(image:Bitmap,box:Rect,palette:IntArray,tolerance:Int):Boolean{
        if(box.left<0 || box.top<0 || box.right>image.width || box.bottom>image.height)return false
        return (0..3).all{i->
            val x=box.left+box.width()*(if(i%2==0)1 else 3)/4
            val y=box.top+box.height()*(if(i<2)1 else 3)/4
            similar(image.getPixel(x,y),palette[i],tolerance)
        }
    }
    private fun upright(palette:IntArray)=intArrayOf(palette[2],palette[0],palette[3],palette[1])
    private fun clickFixture(automation:UiAutomation,fixture:Fixture){
        val deadline=SystemClock.elapsedRealtime()+20_000
        while(SystemClock.elapsedRealtime()<deadline){
            if(visiblePicker(automation)){
                val candidates=tiles(automation)
                // Do not even acquire an ephemeral screenshot if multiple media tiles are visible.
                if(candidates.size>1)error("HOLD: picker does not contain one unambiguous synthetic tile")
                val box=candidates.singleOrNull()
                if(box!=null){
                    val image=automation.takeScreenshot()
                    if(image!=null){
                        val match=try{
                            matchesPalette(image,box,fixture.palette,43) ||
                                matchesPalette(image,box,upright(fixture.palette),43)
                        }finally{image.recycle()}
                        if(match && visiblePicker(automation) && tiles(automation)==setOf(box)){
                            val t=SystemClock.uptimeMillis()
                            for(action in listOf(MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP)){
                                val event=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,box.exactCenterX(),box.exactCenterY(),0)
                                try{event.source=InputDevice.SOURCE_TOUCHSCREEN;check(automation.injectInputEvent(event,true))}
                                finally{event.recycle()}
                            }
                            return
                        }
                    }
                }
            }
            SystemClock.sleep(200)
        }
        error("HOLD: expected synthetic photo tile unavailable or not visually verified")
    }
    private fun awaitReturn(automation:UiAutomation){
        val deadline=SystemClock.elapsedRealtime()+15_000
        val target=InstrumentationRegistry.getInstrumentation().targetContext.packageName
        while(SystemClock.elapsedRealtime()<deadline){
            val root=automation.rootInActiveWindow
            if(root!=null){
                val same=try{root.packageName?.toString()==target}finally{root.recycle()}
                if(same)return
            }
            SystemClock.sleep(100)
        }
        error("HOLD: picker did not return to listing host")
    }
    private fun assertUpright(bytes:ByteArray,fixture:Fixture){
        val decoded=checkNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size))
        try{
            assertEquals(80,decoded.width);assertEquals(128,decoded.height)
            assertTrue(matchesPalette(decoded,Rect(0,0,80,128),upright(fixture.palette),35))
        }finally{decoded.recycle()}
        val exif=ExifInterface(ByteArrayInputStream(bytes))
        assertEquals(ExifInterface.ORIENTATION_NORMAL,exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL))
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
    }
    @Test fun realSystemPickerCancelThenOwnedExifPreviewAndExplicitOfflineEdit(){
        requireDisposable() // before any MediaStore access, picker or screenshot
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val resolver=instrumentation.targetContext.contentResolver
        val automation=checkNotNull(instrumentation.uiAutomation)
        assertOfflineNoCloud(automation,instrumentation.targetContext)
        val originalFlags=automation.serviceInfo.flags
        val fixture=createFixture(resolver,instrumentation.targetContext.packageName)
        try{
            val info=automation.serviceInfo
            info.flags=originalFlags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
            automation.serviceInfo=info
            val port=OfflinePort(existing)
            ui.setContent{MaterialTheme{MarketScreen(port,port::stage,fixture=true)}}
            action("Livro A · Editar")
            counts(port,1)
            // Real ACTION_PICK_IMAGES activity, observed cancellation without an accepted photo.
            // No raw ActivityResult callback seam is present; assert only visible effect and zero writes.
            action("Escolher foto");awaitPicker(automation)
            check(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
            awaitReturn(automation);verifyCancelledStable(port)
            assertNoBroadPermissions(instrumentation.targetContext)
            assertOfflineNoCloud(automation,instrumentation.targetContext)
            // The result URI must originate solely from a user-like tap on the real picker.
            action("Escolher foto");awaitPicker(automation);clickFixture(automation,fixture);awaitReturn(automation)
            ui.waitUntil(10_000){ui.onAllNodesWithText("Fotos: 2/10").fetchSemanticsNodes().isNotEmpty()}
            counts(port,2)
            scroll(hasContentDescription("Prévia da foto 2"))
            val preview=ui.onNodeWithContentDescription("Prévia da foto 2").assertIsDisplayed().captureToImage().asAndroidBitmap()
            try{
                assertTrue(matchesPalette(preview,Rect(0,0,preview.width,preview.height),upright(fixture.palette),43))
            }finally{preview.recycle()}
            assertOwned(resolver,fixture)
            // Stage bytes only after explicit edit save, through the real app's URI reload path.
            scroll(isToggleable());ui.onNode(isToggleable()).performClick()
            action("Enviar para análise")
            ui.waitUntil(10_000){port.writes.size==1}
            ui.waitUntil(10_000){ui.onAllNodesWithText("Alterações salvas.").fetchSemanticsNodes().isNotEmpty()}
            ui.runOnIdle{
                val write=port.writes.single()
                assertEquals(1,port.prices.get());assertEquals(1,port.staged.size)
                assertEquals(ownerItem,write.id);assertEquals(existing.editContext,write.editContext)
                assertEquals(existing.photos.single(),write.photos.first())
                assertEquals(2,write.photos.size)
                val newPhoto=write.photos.last()
                assertFalse(newPhoto.existing);assertNotEquals(oldPhoto,newPhoto.id)
                val bytes=checkNotNull(port.staged[newPhoto.id])
                assertEquals(newPhoto.jpegBytes,bytes.size);assertUpright(bytes,fixture)
                assertTrue(write.consent)
                assertEquals(listOf(oldPhoto),existing.photos.map{it.id})
            }
            assertOwned(resolver,fixture)
            assertNoBroadPermissions(instrumentation.targetContext)
            assertOfflineNoCloud(automation,instrumentation.targetContext)
        }finally{
            try{
                if(visiblePicker(automation))check(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
            }finally{
                try{
                    val info=automation.serviceInfo;info.flags=originalFlags;automation.serviceInfo=info
                }finally{
                    deleteOwned(resolver,fixture)
                }
            }
        }
    }
}
