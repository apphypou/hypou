package app.hypou.nativepreview

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.system.ErrnoException
import android.os.Process
import android.system.Os
import android.system.OsConstants
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.hypou.account.*
import app.hypou.market.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * OPTIONAL separate API35 offline fixture. Never include these two methods in the
 * ordinary connectedAndroidTest inventory: phase1 intentionally dies while running.
 * No network, live account, provider or staging; real KeyStore, AtomicFile, filesystem
 * journal, JPEG bytes and MainActivity. Remote effects are explicitly synthetic.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class OfflineProcessDeathProof {
    @get:Rule val compose=createEmptyComposeRule()
    private val target get()=InstrumentationRegistry.getInstrumentation().targetContext
    private val args get()=InstrumentationRegistry.getArguments()
    private val owner="00000000-0000-4000-8000-000000000001"
    private val other="00000000-0000-4000-8000-000000000002"
    private val item="00000000-0000-4000-8000-000000000003"
    private val photo="00000000-0000-4000-8000-000000000004"
    private val key="l-"+item
    private val nonce:String get()=checkNotNull(args.getString("hypouProcessNonce")).also{check(it.matches(Regex("[0-9a-f]{32}")))}
    private val ns get()="offline_"+nonce
    private val root get()=File(target.noBackupFilesDir,"hypou-offline-process-"+nonce)
    private val ready get()=File(root,"phase1-ready")
    private val entered get()=File(root,"phase2-entered")
    private val second get()=File(root,"phase2-done")
    private val raw get()="""{"user":{"id":"$owner","email":"synthetic@example.invalid","identities":[]},"access_token":"fixture-access-not-live","refresh_token":"fixture-refresh-not-live","expires_at":9000}"""
    private val alias get()="hypou.native.session."+ns
    private val vaultFile get()=File(target.noBackupFilesDir,"hypou-session-"+ns+".vault")
    private fun requireAbsent(f:File){
        try{Os.lstat(f.absolutePath);error("Required private path exists")}
        catch(e:ErrnoException){check(e.errno==OsConstants.ENOENT)}
    }
    private fun requireVaultAbsent(){
        for(f in listOf(vaultFile,File(vaultFile.path+".new"),File(vaultFile.path+".bak")))requireAbsent(f)
    }
    private fun emit(phase:String,identity:String){
        InstrumentationRegistry.getInstrumentation().sendStatus(2,Bundle().apply{
            putString("hypouOfflineProcessProof",phase+":"+identity)
        })
    }
    private fun keyStore()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    private fun assertGate(phase:String) {
        check(args.getString("hypouProcessGate")=="offline-process-death-v1" &&
            args.getString("hypouProcessPhase")==phase)
        check(target.packageName=="app.hypou.nativepreview" && Build.VERSION.SDK_INT==35 &&
            BuildConfig.DEBUG && !BuildConfig.HYPOU_STAGING_ENABLED &&
            BuildConfig.HYPOU_STAGING_HOST=="" && BuildConfig.HYPOU_STAGING_KEY=="" &&
            !BuildConfig.HYPOU_ANDROID_GOOGLE_ENABLED && !BuildConfig.HYPOU_ANDROID_PREVIEW_LINKS)
        for(field in listOf("HYPOU_ANDROID_VOICE_SDK","HYPOU_ANDROID_VOICE_ENABLED",
            "HYPOU_ANDROID_FCM_SDK","HYPOU_ANDROID_FCM_ENABLED")){
            val f=try{BuildConfig::class.java.getField(field)}catch(_:NoSuchFieldException){continue}
            check(!f.getBoolean(null))
        }
        check(root.absoluteFile.parentFile==target.noBackupFilesDir.absoluteFile &&
            root.canonicalFile==File(target.noBackupFilesDir.canonicalFile,root.name))
    }
    private fun fileIdentity():String {
        val stat=File("/proc/self/stat").readText()
        val match=checkNotNull(Regex("([0-9]+) \\(.*\\) ([^\\n]+)\\n?").matchEntire(stat))
        check(match.groupValues[1].toInt()==Process.myPid())
        val tail=match.groupValues[3].split(Regex("\\s+"))
        val start=tail[19].toLong();check(start>0)
        return nonce+":"+Process.myPid()+":"+start+":"+Process.myUid()
    }
    private fun writeMarker(file:File,value:String) {
        val data=value.toByteArray(Charsets.US_ASCII)
        check(data.size in 1..128 && file.parentFile==root)
        val fd=Os.open(file.absolutePath,OsConstants.O_WRONLY or OsConstants.O_CREAT or
            OsConstants.O_EXCL or OsConstants.O_NOFOLLOW or OsConstants.O_CLOEXEC,0x180)
        try {
            var pos=0
            while(pos<data.size){val n=Os.write(fd,data,pos,data.size-pos);check(n>0);pos+=n}
            Os.fsync(fd)
            val s=Os.fstat(fd);check(OsConstants.S_ISREG(s.st_mode) && s.st_uid==Process.myUid() &&
                s.st_size==data.size.toLong() && s.st_nlink==1L && (s.st_mode and 0xfff)==0x180)
        }finally{Os.close(fd)}
    }
    private fun readCappedPrivate(file:File,maximum:Int,exactMode:Int?):ByteArray {
        val s=Os.lstat(file.absolutePath)
        check(OsConstants.S_ISREG(s.st_mode) && s.st_uid==Process.myUid() && s.st_nlink==1L &&
            s.st_size in 1L..maximum.toLong() && (if(exactMode!=null)(s.st_mode and 0xfff)==exactMode
                else (s.st_mode and 0x12)==0))
        val fd=Os.open(file.absolutePath,OsConstants.O_RDONLY or OsConstants.O_NOFOLLOW or OsConstants.O_CLOEXEC,0)
        try {
            fun same(a:android.system.StructStat,b:android.system.StructStat)=
                a.st_dev==b.st_dev && a.st_ino==b.st_ino && a.st_size==b.st_size &&
                a.st_uid==b.st_uid && a.st_mode==b.st_mode && a.st_nlink==b.st_nlink &&
                a.st_mtime==b.st_mtime && a.st_ctime==b.st_ctime
            val a=Os.fstat(fd);check(same(a,s))
            val bytes=ByteArray(a.st_size.toInt())
            try {
                var off=0
                while(off<bytes.size){val n=Os.read(fd,bytes,off,bytes.size-off);check(n>0);off+=n}
                check(Os.read(fd,ByteArray(1),0,1)==0)
                val b=Os.fstat(fd);check(same(a,b) && same(b,Os.lstat(file.absolutePath)))
                return bytes
            }catch(e:Throwable){bytes.fill(0);throw e}
        }finally{Os.close(fd)}
    }
    private fun readMarker(file:File):String {
        check(file.parentFile==root && file.name=="phase1-ready")
        val raw=readCappedPrivate(file,128,0x180)
        try{check(raw.all{it.toInt() in 0x20..0x7e});return raw.toString(Charsets.US_ASCII)}
        finally{raw.fill(0)}
    }
    private fun ownPrivateRoot() {
        val s=Os.lstat(root.absolutePath)
        check(OsConstants.S_ISDIR(s.st_mode) && s.st_uid==Process.myUid() && (s.st_mode and 0x1ff)==0x1c0)
    }
    private fun jpeg():ByteArray {
        val b=Bitmap.createBitmap(24,24,Bitmap.Config.ARGB_8888)
        try {
            b.eraseColor(Color.rgb(14,121,95))
            return ByteArrayOutputStream().use{out->check(b.compress(Bitmap.CompressFormat.JPEG,90,out));out.toByteArray()}
        }finally{b.recycle()}
    }
    private fun listing(bytes:ByteArray)=MarketListing(item,"Offline fixture","Synthetic listing only","Eletrônicos","used","MG",10000,2,
        listOf(MarketPhoto(photo,false,bytes.size)),true)
    private class FirstReceiptLost:Exception()
    private inner class Replay(private val store:MarketFileStore,private val data:ByteArray,private val phase:Int):MarketReplay {
        var calls=0;private set
        override suspend fun priorOffer(requestId:String):String?=error("No offer")
        override suspend fun writeListing(listing:MarketListing,journal:MarketProgress?,retry:Boolean):MarketModeration {
            calls++
            check(calls==1 && listing==this@OfflineProcessDeathProof.listing(data))
            check(checkNotNull(store.load(owner,photo)).contentEquals(data))
            val p=checkNotNull(journal)
            if(phase==1){
                check(!retry && p.phase()=="pending")
                p.record("media");p.record("moderation")
                throw FirstReceiptLost()
            }
            check(phase==2 && retry && p.phase()=="moderation")
            return MarketModeration("queued","Synthetic receipt only")
        }
    }
    private class NoWire:AccountWire {
        override suspend fun send(request:AccountRequest):AccountReply=error("Offline fixture attempted wire")
    }
    private class Clock:AccountLifecycle {
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?)=error("No identity mutation")
        override suspend fun devicePushToken():String?=error("No push")
        override suspend fun forgetDevicePushToken()=error("No push")
    }
    private fun openDemo(activity:ActivityScenario<MainActivity>) {
        activity.onActivity{check(Process.myUid()==target.applicationInfo.uid)}
        compose.onNodeWithText("Abrir demonstração").assertExists().performClick()
        compose.onNodeWithTag("host-tab-EXPLORE").assertIsSelected()
        for(tab in listOf("CHAT","PROFILE","TRADES","EXPLORE")){
            compose.onNodeWithTag("host-tab-"+tab).performClick().assertIsSelected()
        }
        compose.onNodeWithTag("host-tab-CHAT").performClick().assertIsSelected()
    }
    /** Successful readiness is the fsynced marker after all assertions.
     * The host must see this PID live then force-stop it; a normal PASS is a failure of the fixture. */
    @Test fun phase1PersistThenAwaitProcessKill(){
        assertGate("1");check(args.getString("hypouProcessExpectedOld")==null)
        requireAbsent(root);requireVaultAbsent();check(!keyStore().containsAlias(alias))
        Os.mkdir(root.absolutePath,0x1c0);ownPrivateRoot()
        val vault=AndroidSessionVault(target,ns)
        check(vault.load()==null);vault.store(raw);check(vault.load()==raw)
        val secret=checkNotNull(keyStore().getKey(alias,null));check(secret.encoded==null)
        val encrypted=readCappedPrivate(vaultFile,4096,null)
        try {check(encrypted.size>raw.length && encrypted[0]==1.toByte() &&
            !encrypted.toString(Charsets.ISO_8859_1).contains("fixture-access-not-live"))}
        finally{encrypted.fill(0)}
        val bytes=jpeg();val store=MarketFileStore(root);val replay=Replay(store,bytes,1)
        val repo=DurableMarketplace(owner,MarketFixture(),replay,store,store)
        runBlocking {
            val session=checkNotNull(AccountService(NoWire(),vault,Clock()).restore())
            check(session.userId==owner && session.email=="synthetic@example.invalid")
            repo.stagePhoto(photo,bytes)
            try{repo.save(listing(bytes));error("Expected simulated lost receipt")}
            catch(_:FirstReceiptLost){}
            check(repo.pending().single().let{it.key==key && !it.completed} && replay.calls==1)
            check(checkNotNull(store.read(owner,key)).contains("moderation"))
            check(store.load(other,photo)==null && store.read(other,key)==null)
        }
        ActivityScenario.launch(MainActivity::class.java).use{ activity->
            openDemo(activity)
            val identity=fileIdentity()
            writeMarker(ready,identity)
            emit("1-ready",identity)
            // Real live Activity and instrumentation process remain until externally killed.
            // No busy spin and no self-kill. It is an explicit fixture failure if host does not kill.
            Thread.sleep(120_000L)
            error("Required externally observed process death did not occur")
        }
    }
    @Test fun phase2FreshProcessRestoresAndRequiresExplicitRetry(){
        assertGate("2");ownPrivateRoot()
        val expectedOld=checkNotNull(args.getString("hypouProcessExpectedOld"))
        check(expectedOld.matches(Regex("[0-9a-f]{32}:[1-9][0-9]{0,9}:[1-9][0-9]{0,19}:[0-9]{5}")))
        val old=readMarker(ready);check(old==expectedOld)
        val previous=old.split(":")
        val now=fileIdentity()
        val current=now.split(":")
        check(previous.size==4 && current.size==4 && previous[0]==nonce &&
            previous[1].toInt()!=Process.myPid() && previous[2].toLong()<current[2].toLong() &&
            previous[3].toInt()==Process.myUid())
        requireAbsent(entered);requireAbsent(second)
        writeMarker(entered,now)
        emit("2-live",now)
        // Keep this fresh PID observable independently before exercising restore.
        Thread.sleep(15_000L)
        val vault=AndroidSessionVault(target,ns)
        check(vault.load()==raw && keyStore().containsAlias(alias))
        val bytes=jpeg();val store=MarketFileStore(root);val replay=Replay(store,bytes,2)
        val repo=DurableMarketplace(owner,MarketFixture(),replay,store,store)
        runBlocking {
            val account=AccountService(NoWire(),vault,Clock())
            val session=account.restore();check(session?.userId==owner)
            check(store.read(other,key)==null && store.load(other,photo)==null)
            check(checkNotNull(store.load(owner,photo)).contentEquals(bytes))
            val before=checkNotNull(store.read(owner,key))
            check(repo.pending().single().let{it.key==key && !it.completed} && replay.calls==0)
            try{repo.resume(key,false);error("Explicit confirmation required")}catch(_:IllegalArgumentException){}
            check(replay.calls==0 && store.read(owner,key)==before)
            check(repo.resume(key,true).state=="queued" && replay.calls==1)
            check(repo.pending().single().completed)
            check(repo.resume(key,true).state=="queued" && replay.calls==1)
            repo.acknowledge(key)
            check(repo.pending().isEmpty() && store.read(owner,key)==null && store.load(owner,photo)==null)
            vault.store(null)
            check(vault.load()==null && account.restore()==null);requireVaultAbsent()
            // Only this fixture-exclusive alias, not any app/provider alias.
            keyStore().deleteEntry(alias);check(!keyStore().containsAlias(alias))
        }
        ActivityScenario.launch(MainActivity::class.java).use{activity->openDemo(activity)}
        writeMarker(second,now)
        emit("2-done",now)
        // Marker + root retired by verified outer disposable environment cleanup.
    }
}
