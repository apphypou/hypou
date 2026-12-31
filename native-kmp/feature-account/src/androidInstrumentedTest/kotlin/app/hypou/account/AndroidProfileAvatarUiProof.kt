package app.hypou.account

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Actual native Compose and per-attempt AndroidX registry path. The fake
 * registry never opens an Activity; selected images are generated color
 * squares and fake metadata, never user files or a real media provider. */
class AndroidProfileAvatarUiProof {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private companion object{
        const val a="00000000-0000-4000-8000-000000000001"
        const val b="00000000-0000-4000-8000-000000000002"
        val first=Uri.parse("content://fixture.invalid/first")
        val second=Uri.parse("content://fixture.invalid/second")
    }
    private class Registry:ActivityResultRegistry(),ActivityResultRegistryOwner{
        override val activityResultRegistry:ActivityResultRegistry get()=this
        val requests=ConcurrentLinkedQueue<Int>()
        @Volatile var throwAfterLaunch=false
        override fun <I,O> onLaunch(requestCode:Int,contract:ActivityResultContract<I,O>,input:I,options:ActivityOptionsCompat?){
            check(input=="image/*");requests+=requestCode
            if(throwAfterLaunch)throw IllegalStateException("synthetic uncertain launcher")
        }
        fun result(code:Int,uri:Uri?){dispatchResult(code,uri)}
    }
    private class ImageInput:AndroidAvatarImageFixture{
        val opened=ConcurrentLinkedQueue<Uri>()
        override fun mime(uri:Uri):String?=if(uri==first || uri==second)"image/jpeg" else null
        override fun open(uri:Uri):ByteArrayInputStream{
            check(mime(uri)=="image/jpeg");opened+=uri
            val bitmap=Bitmap.createBitmap(16,16,Bitmap.Config.ARGB_8888)
            val raw=try{
                bitmap.eraseColor(if(uri==first)Color.BLUE else Color.GREEN)
                val out=ByteArrayOutputStream();check(bitmap.compress(Bitmap.CompressFormat.JPEG,80,out));out.toByteArray()
            }finally{bitmap.recycle()}
            val meta="Exif-fixture-not-personal".encodeToByteArray()
            return ByteArrayInputStream(raw.copyOfRange(0,2)+byteArrayOf(0xff.toByte(),0xe1.toByte(),0,(meta.size+2).toByte())+
                meta+raw.copyOfRange(2,raw.size))
        }
    }
    private class F(val owner:String=a,val established:Boolean=true):AccountVault,AccountLifecycle,AccountWire,AndroidAvatarUploadWire{
        @Volatile var raw:String?="""{"access_token":"fixture-access","refresh_token":"fixture-refresh","expires_at":9000,"user":{"id":"$owner","identities":[{"provider":"email"}]}}"""
        val uploads=ConcurrentLinkedQueue<String>();val writes=ConcurrentLinkedQueue<AccountRequest>()
        val uploadStarted=CompletableDeferred<Unit>();var held:CompletableDeferred<Unit>?=null
        @Volatile var avatar:String?=null
        val service=AccountService(this,this,this);val controller=AccountController(service)
        val preferences=object:AccountPreferences{
            override fun reminderDisabled()=false
            override fun setReminderDisabled(disabled:Boolean){}
            override fun clearPendingProposal(){}
        }
        val settings=SettingsBridge(AccountSettings(service,this,preferences,null))
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override fun expectedAndroidAvatarUrl(owner:String,id:String)="https://fixture.example.invalid/storage/v1/object/public/avatars/$owner/avatar-$id.jpg"
        override suspend fun uploadAndroidAvatar(owner:String,id:String,jpeg:ByteArray,bearer:String):String{
            check(owner==this.owner && bearer=="fixture-access")
            check(jpeg.contentEquals(stripAndroidAvatarMetadata(jpeg)) && !jpeg.decodeToString(throwOnInvalidSequence=false).contains("Exif-fixture"))
            uploads+=id;uploadStarted.complete(Unit);held?.await()
            return expectedAndroidAvatarUrl(owner,id)
        }
        private fun profile()="""[{"user_id":"$owner","display_name":"Nome","location":"Cidade","bio":"Bio","onboarding_completed":$established}]"""
        private fun avatarReceipt()=buildJsonArray{add(buildJsonObject{
            put("user_id",owner);put("avatar_url",avatar?.let(::JsonPrimitive) ?:JsonNull);put("onboarding_completed",established)
        })}.toString()
        override suspend fun send(request:AccountRequest):AccountReply{
            check(request.bearer=="fixture-access")
            if(request.path=="rest/v1/user_categories")return AccountReply(200,"[]")
            check(request.path=="rest/v1/profiles" && request.query["user_id"]=="eq.$owner")
            if(request.method=="GET")return AccountReply(200,if(request.query["select"]=="user_id,avatar_url,onboarding_completed")avatarReceipt() else profile())
            check(request.method=="PATCH" && request.query["onboarding_completed"]=="eq.$established" && request.prefer=="return=representation")
            val body=Json.parseToJsonElement(checkNotNull(request.payload)).jsonObject
            writes+=request
            if("avatar_url" in body){
                check(body.keys==setOf("avatar_url"));avatar=body.getValue("avatar_url").jsonPrimitive.content
                return AccountReply(200,avatarReceipt())
            }
            check(!established && body.keys==setOf("display_name","bio"))
            return AccountReply(200,profile())
        }
        fun avatarWrites()=writes.filter{it.query["select"]=="user_id,avatar_url,onboarding_completed"}
    }
    private fun mount(f:State<F>,registry:State<Registry>,input:ImageInput,settings:Boolean=false,member:Boolean=true){
        ui.setContent{
            val current=f.value
            MaterialTheme{
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry.value,
                    LocalAndroidAvatarImageFixture provides input,
                    LocalAndroidAvatarMemberAdmission provides {owner->member && owner==current.owner}){
                    AccountScreen(controller=current.controller,
                        settings=if(settings)current.settings else null,
                        onAndroidOnboardingCurrent={true},onAndroidOnboardingCompleted={},
                        onAndroidProfileEditCurrent={true})
                }
            }
        }
        ui.waitForIdle()
        ui.onNodeWithText(if(f.value.established)"Minha conta" else "Seu perfil").assertExists()
    }
    private fun mount(f:F,registry:Registry,input:ImageInput,settings:Boolean=false,member:Boolean=true)=
        mount(mutableStateOf(f),mutableStateOf(registry),input,settings,member)
    private fun pick(registry:Registry):Int{
        val before=registry.requests.size
        ui.onNodeWithTag("account.avatar.pick").performScrollTo().assertIsEnabled().performClick()
        ui.waitUntil(5000){registry.requests.size==before+1}
        return registry.requests.last()
    }
    private fun deliver(registry:Registry,key:Int,uri:Uri){
        ui.runOnIdle{registry.result(key,uri)}
    }
    private fun preview(){
        ui.waitUntil(5000){ui.onAllNodesWithTag("account.avatar.preview").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithTag("account.avatar.preview").performScrollTo().assertExists()
    }
    private fun save(){
        ui.onNodeWithTag("account.avatar.save").performScrollTo().assertIsEnabled().performClick()
    }
    @Test fun exactHomeMemberExplicitPhotoSelectionPreviewAndSaveOnlyOnce(){
        val f=F();val registry=Registry();val input=ImageInput();mount(f,registry,input)
        deliver(registry,pick(registry),first);preview()
        assertTrue(f.uploads.isEmpty());assertTrue(f.writes.isEmpty())
        save();ui.waitUntil(5000){f.avatar!=null}
        ui.onNodeWithTag("account.avatar.status").performScrollTo().assertTextEquals("Foto de perfil atualizada.")
        assertEquals(1,f.uploads.size);assertEquals(1,f.avatarWrites().size)
        assertEquals(listOf(first),input.opened.toList())
    }
    @Test fun homeWithoutExactHostMemberWitnessOffersNoAvatarPicker(){
        val f=F();val registry=Registry();mount(f,registry,ImageInput(),member=false)
        ui.onNodeWithTag("account.avatar.pick").assertDoesNotExist()
        assertTrue(registry.requests.isEmpty());assertTrue(f.uploads.isEmpty())
    }
    @Test fun onboardingNewPickerRetiresPreviousDraftAndContinueWaitsForExactNewResult(){
        val f=F(established=false);val registry=Registry();val input=ImageInput();mount(f,registry,input)
        val old=pick(registry);deliver(registry,old,first);preview()
        assertTrue(f.uploads.isEmpty())
        val fresh=pick(registry);assertNotEquals(old,fresh)
        ui.onNodeWithTag("account.avatar.preview").assertDoesNotExist()
        ui.onNodeWithTag("account.submit").performScrollTo().assertIsNotEnabled()
        deliver(registry,old,first);ui.waitForIdle()
        assertEquals(listOf(first),input.opened.toList());assertTrue(f.uploads.isEmpty())
        deliver(registry,fresh,second);preview()
        ui.onNodeWithTag("account.submit").performScrollTo().assertIsEnabled().performClick()
        ui.waitUntil(5000){ui.onAllNodesWithText("Seus interesses").fetchSemanticsNodes().isNotEmpty()}
        assertEquals(listOf(first,second),input.opened.toList());assertEquals(1,f.uploads.size)
        assertEquals(2,f.writes.size);assertEquals(1,f.avatarWrites().size)
        assertEquals("eq.false",f.avatarWrites().single().query["onboarding_completed"])
    }
    @Test fun replacingRegistryNeverRelaunchesOldAttemptAndStaleCallbackCannotOpenImage(){
        val f=F();val old=Registry();val replacement=Registry();val input=ImageInput()
        val state=mutableStateOf(old);mount(mutableStateOf(f),state,input)
        val key=pick(old);ui.runOnIdle{state.value=replacement};ui.waitForIdle()
        assertTrue(replacement.requests.isEmpty())
        deliver(old,key,first);ui.waitForIdle()
        ui.onNodeWithTag("account.avatar.preview").assertDoesNotExist();assertTrue(input.opened.isEmpty())
        deliver(replacement,pick(replacement),second);preview()
        assertEquals(listOf(second),input.opened.toList());assertTrue(f.uploads.isEmpty())
    }
    @Test fun uncertainLaunchCannotRepeatAndOldOwnerCallbackCannotAttachToNewOwner(){
        val old=F(a);val replacement=F(b);val registry=Registry().apply{throwAfterLaunch=true};val input=ImageInput()
        val state=mutableStateOf(old);val registryState=mutableStateOf(registry)
        mount(state,registryState,input)
        val firstKey=pick(registry)
        ui.onNodeWithTag("account.avatar.pick").performScrollTo().assertIsNotEnabled()
        assertEquals(1,registry.requests.size);assertTrue(input.opened.isEmpty())
        ui.runOnIdle{registry.throwAfterLaunch=false;state.value=replacement};ui.waitForIdle()
        // Replacing only the form/owner does NOT prove the old registry's
        // unknown launch was canceled. No new request on that exact registry.
        ui.onNodeWithTag("account.avatar.pick").performScrollTo().performClick();ui.waitForIdle()
        assertEquals(1,registry.requests.size)
        ui.onNodeWithText("Há uma seleção não confirmada. Feche e reabra para tentar novamente.").assertExists()
        val freshRegistry=Registry();ui.runOnIdle{registryState.value=freshRegistry};ui.waitForIdle()
        val nextKey=pick(freshRegistry)
        deliver(registry,firstKey,first);ui.waitForIdle()
        ui.onNodeWithTag("account.avatar.preview").assertDoesNotExist();assertTrue(input.opened.isEmpty())
        deliver(freshRegistry,nextKey,second);preview();save()
        ui.waitUntil(5000){replacement.avatar!=null}
        assertTrue(old.uploads.isEmpty());assertEquals(1,replacement.uploads.size)
        assertEquals(listOf(second),input.opened.toList())
    }
    @Test fun pausedUploadCannotPublishOrPatchUntilFreshExplicitSave(){
        val f=F();val registry=Registry();val input=ImageInput();val release=CompletableDeferred<Unit>();f.held=release
        mount(f,registry,input);deliver(registry,pick(registry),first);preview()
        try{
            save();ui.waitUntil(5000){f.uploadStarted.isCompleted}
            ui.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            release.complete(Unit)
            ui.waitUntil(5000){ui.onAllNodes(hasTestTag("account.avatar.save") and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();ui.waitForIdle()
            ui.onNodeWithTag("account.avatar.status").assertDoesNotExist()
            assertEquals(1,f.uploads.size);assertTrue(f.avatarWrites().isEmpty())
            save();ui.waitUntil(5000){f.avatar!=null}
            assertEquals(1,f.uploads.size);assertEquals(1,f.avatarWrites().size)
        }finally{release.complete(Unit);ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)}
    }
    @Test fun settingsUsesSameExplicitPhotoSaveWithoutOldAutomaticUpload(){
        val f=F();val registry=Registry();val input=ImageInput();mount(f,registry,input,settings=true)
        ui.onNodeWithText("Preferências e bloqueios").performScrollTo().performClick()
        ui.onNodeWithText("Configurações").assertExists()
        deliver(registry,pick(registry),first);preview()
        assertTrue(f.uploads.isEmpty());assertTrue(f.writes.isEmpty())
        save();ui.waitUntil(5000){f.avatar!=null}
        assertEquals(1,f.uploads.size);assertEquals(1,f.avatarWrites().size)
        ui.onNodeWithTag("account.avatar.status").performScrollTo().assertTextEquals("Foto de perfil atualizada.")
    }
}
