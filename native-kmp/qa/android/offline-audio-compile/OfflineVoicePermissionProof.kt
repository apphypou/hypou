package app.hypou.comms

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * OPTIONAL isolated permission proof. Exact host-owned synthetic emulator and
 * source/build/OFF receipts must be verified outside. Never uses a MIC source.
 * The host changes only RECORD_AUDIO on the exact disposable test package.
 * No live permissions, actual recorder start with granted permission, or user data.
 */
@RunWith(AndroidJUnit4::class)
class OfflineVoicePermissionProof {
    @get:Rule val compose=createComposeRule()
    private val target get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun gate(phase:String,granted:Boolean){
        val args=InstrumentationRegistry.getArguments()
        check(args.getString("hypouOfflineVoicePermissionGate")=="os-permission-only-v1" &&
            args.getString("hypouOfflineVoicePermissionPhase")==phase)
        check(Build.VERSION.SDK_INT==35 && target.packageName=="app.hypou.comms.kmp.test")
        check((target.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)==granted)
    }
    private fun ownRecorderFiles()=checkNotNull(target.cacheDir.list()).filter{it.startsWith("hypou-voice-")}.toSet()
    /** Actual existing production guard must refuse before any MediaRecorder creation. */
    private fun deniedBeforeRecorder(){
        check(target.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED)
        check(ownRecorderFiles().isEmpty())
        val recorder=AndroidVoiceRecorder(target)
        try{
            val failure=runCatching{recorder.start{error("Unexpected recorder callback")}}.exceptionOrNull()
            check(failure is IllegalStateException)
            check(target.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED)
            check(ownRecorderFiles().isEmpty())
        }finally{recorder.cancel()}
        check(ownRecorderFiles().isEmpty())
    }
    private class InertSource:VoiceSource {
        var starts=0;var cancels=0
        override fun start(onInterrupted:()->Unit){starts++} // never uses AndroidVoiceRecorder, microphone or file
        override fun finish():ByteArray=error("Fixture must never send or finish media")
        override fun cancel(){cancels++}
    }
    @Composable private fun Button(source:VoiceSource){
        val context=LocalContext.current
        check(context.packageName==target.packageName)
        VoiceCaptureButton(context,true,true,source,null){error("Fixture must never send media")}
    }
    @Test fun actualInitialOsDenialRefusesBeforeMic(){
        gate("initial-denied",false)
        deniedBeforeRecorder()
    }
    @Test fun actualOsGrantAllowsOnlyExplicitUiGestureWithInertSource(){
        gate("granted",true)
        check(ownRecorderFiles().isEmpty())
        val source=InertSource()
        compose.setContent{Button(source)}
        compose.onNodeWithText("Gravar áudio").assertIsEnabled()
        compose.runOnIdle{check(source.starts==0)}
        compose.onNodeWithText("Gravar áudio").performClick()
        compose.onNodeWithText("Gravando.").assertExists()
        compose.runOnIdle{check(source.starts==1)}
        compose.onNodeWithText("Cancelar gravação").performClick()
        compose.onNodeWithText("Gravar áudio").assertIsEnabled()
        compose.runOnIdle{check(source.starts==1 && source.cancels>0)}
        check(ownRecorderFiles().isEmpty() &&
            target.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)
    }
    /** Run only in new process after separately observed grant and exact host revoke. */
    @Test fun actualOsRevocationRefusesBeforeMicInFreshProcess(){
        gate("revoked",false)
        deniedBeforeRecorder()
    }
}
