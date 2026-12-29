package app.hypou.nativepreview

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountCallbackHostTest {
    @get:Rule val ui=createEmptyComposeRule()
    private val base="app.hypou.nativepreview://auth-callback"
    @Test fun canonicalAccountRoutesAndSeparatePendingNamespace() {
        for(route in listOf("onboarding","reset-password","explorar"))
            assertTrue(AccountCallbackPolicy.accepts("$base/$route?code=fixture-code"))
        for(raw in listOf(null,"","$base/explorar","$base/explorar?code=","$base/explorar?code=%20","$base/explorar?code=%00",
            "$base/explorar?code=one&code=two","$base/explorar?code=x&redirect_to=evil","$base/explorar?code=x#token",
            "$base/explorar/extra?code=x","$base/unknown?code=x","$base:443/explorar?code=x",
            "https://app.hypou.app/item/00000000-0000-4000-8000-000000000001?code=x",
            "app.hypou.mobile://auth-callback/explorar?code=x","${base}/explorar?code="+"x".repeat(2049))){
            assertFalse(raw,AccountCallbackPolicy.accepts(raw))
        }
        val a=AccountCallbackPolicy.pendingNamespace("https://stage-one.example.invalid")
        val b=AccountCallbackPolicy.pendingNamespace("https://stage-two.example.invalid")
        assertTrue(a.matches(Regex("[0-9a-f]{64}")))
        assertTrue(b.matches(Regex("[0-9a-f]{64}")))
        assertNotEquals(a,b);assertEquals(a,AccountCallbackPolicy.pendingNamespace("https://stage-one.example.invalid"))
        // AndroidHosts permits only session host namespaces of length <=63.
        assertTrue(a.length>63)
        assertFalse(AccountCallbackDelivery("fixture-secret").toString().contains("fixture-secret"))
        val gate=AccountCallbackGate()
        val first="$base/explorar?code=once"
        val second="$base/explorar?code=next"
        assertNotNull(gate.admit(first,busy=false))
        assertNull(gate.admit(first,busy=true))
        assertNull(gate.admit(second,busy=true))
        // Duplicate arrives after consumption but before recomposition observes null.
        assertNull(gate.admit(first,busy=false))
        val equivalent="$base/explorar?code=%6Fnce"
        assertTrue(AccountCallbackPolicy.accepts(equivalent))
        assertEquals(AccountCallbackPolicy.fingerprint(first),AccountCallbackPolicy.fingerprint(equivalent))
        assertNull(gate.admit(equivalent,busy=false))
        assertNotNull(gate.admit(second,busy=false))
        assertNull(gate.admit(first,busy=false))
        assertNull(gate.admit(second,busy=false))
        assertNull(gate.admit("$base/explorar?code=ne%78t",busy=false))
        assertNotEquals(AccountCallbackPolicy.fingerprint(first),AccountCallbackPolicy.fingerprint("$base/onboarding?code=once"))
        assertNotEquals(AccountCallbackPolicy.fingerprint(first),AccountCallbackPolicy.fingerprint(second))
        val escaped="$base/explorar?code=abc%2Bdef"
        assertEquals(AccountCallbackPolicy.fingerprint(escaped),AccountCallbackPolicy.fingerprint("$base/explorar?code=abc%2bdef"))
        assertNotEquals(AccountCallbackPolicy.fingerprint(escaped),AccountCallbackPolicy.fingerprint("$base/explorar?code=abc+def"))
        assertNull(gate.admit("$base/explorar?co%64e=once",busy=false))
    }
    @Test fun offlineDebugCallbackIsIgnoredAndRemovedFromLaunchIntent() {
        assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
        assertFalse(BuildConfig.HYPOU_ANDROID_PREVIEW_LINKS)
        assertFalse(BuildConfig.HYPOU_ANDROID_GOOGLE_ENABLED)
        assertTrue(BuildConfig.HYPOU_ANDROID_GOOGLE_WEB_CLIENT_ID.isEmpty())
        val context=ApplicationProvider.getApplicationContext<Context>()
        val uri=Uri.parse("$base/explorar?code=synthetic-never-exchanged")
        val explicit=Intent(context,MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(uri)
        // ActivityScenario 1.6.1 compares each lifecycle callback's current action/data to
        // its original launch Intent. MainActivity intentionally scrubs ACTION_VIEW + URI
        // before CREATED, so track the exact real Activity instance instead.
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val monitor=ActivityLifecycleMonitorRegistry.getInstance()
        val cold=AtomicReference<MainActivity?>()
        val resumed=AtomicReference<MainActivity?>()
        val resumes=AtomicInteger()
        val owned=mutableListOf<MainActivity>() // main-thread lifecycle events only
        var launched=false
        val observer=ActivityLifecycleCallback { activity,stage ->
            if(activity is MainActivity && launched) {
                if(stage==Stage.PRE_ON_CREATE && activity.intent.component==explicit.component) {
                    if(owned.none{it===activity})owned+=activity
                    if(activity.intent.action==Intent.ACTION_VIEW && activity.intent.data==uri)
                        cold.compareAndSet(null,activity)
                }
                if(owned.any{it===activity}) {
                    when(stage) {
                        Stage.RESUMED->{resumed.set(activity);resumes.incrementAndGet()}
                        Stage.PAUSED,Stage.STOPPED,Stage.DESTROYED->resumed.compareAndSet(activity,null)
                        else->Unit
                    }
                }
            }
        }
        // Rethrow main-thread assertion failures on the instrumentation test thread.
        fun onMain(block:()->Unit) {
            var failure:Throwable?=null
            instrumentation.runOnMainSync { try {block()} catch(t:Throwable){failure=t} }
            failure?.let{throw it}
        }
        fun assertScrubbed(activity:MainActivity) = onMain {
            assertEquals(Stage.RESUMED,monitor.getLifecycleStageOf(activity))
            assertEquals(Intent.ACTION_MAIN,activity.intent.action)
            assertNull(activity.intent.data)
        }
        onMain{monitor.addLifecycleCallback(observer)}
        try {
            onMain {
                launched=true
                // Same fresh-task flags as ActivityScenario; still a real explicit VIEW launch.
                context.startActivity(Intent(explicit).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            }
            ui.waitUntil(6_000){cold.get()?.let{resumed.get()===it}==true}
            val first=requireNotNull(cold.get())
            assertScrubbed(first)
            ui.onNodeWithText("Abrir demonstração").assertExists()
            ui.onNodeWithText("Abrir demonstração").performClick()
            ui.onNodeWithTag("host-tab-PROFILE").performClick()
            ui.onNodeWithText("Continuar com Google").assertDoesNotExist()
            ui.onNodeWithText("Continuar com Apple").assertDoesNotExist()

            val beforeWarm=resumes.get()
            onMain { first.startActivity(Intent(explicit).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
            // Android pauses a resumed activity for onNewIntent and then resumes it.
            // Require that actual new lifecycle transition on this same instance.
            ui.waitUntil(6_000){resumed.get()===first && resumes.get()>beforeWarm}
            onMain{assertEquals(1,owned.size)}
            ui.onNodeWithTag("host-tab-PROFILE").assertIsSelected()
            assertScrubbed(first)

            var task=-1
            onMain { task=first.taskId;first.recreate() }
            ui.waitUntil(6_000){resumed.get()?.let{it!==first}==true}
            val replacement=requireNotNull(resumed.get())
            onMain {
                assertNotSame(first,replacement)
                assertTrue(first.isDestroyed)
                assertEquals(task,replacement.taskId)
                assertEquals(2,owned.size)
            }
            ui.onNodeWithTag("host-tab-PROFILE").assertIsSelected()
            assertScrubbed(replacement)
            ui.onNodeWithText("Continuar com Google").assertDoesNotExist()
            ui.onNodeWithText("Continuar com Apple").assertDoesNotExist()
        } finally {
            try {
                onMain { owned.toList().forEach{if(!it.isDestroyed && !it.isFinishing)it.finish()} }
                ui.waitUntil(6_000){
                    var closed=false
                    onMain{closed=owned.all{it.isDestroyed}}
                    closed
                }
            } finally {
                onMain{monitor.removeLifecycleCallback(observer)}
            }
        }
    }
    @Test fun pendingCallbackDisablesSessionShortcuts() {
        assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
        val pending=mutableStateOf(true)
        val calls=java.util.concurrent.atomic.AtomicInteger()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.setContent { MaterialTheme { Column {
                    HostSignInShortcuts(pending.value,onRestore={calls.incrementAndGet()},onGuest={calls.incrementAndGet()})
                } } }
            }
            ui.onNodeWithText("Continuar com a sessão atual").assertIsNotEnabled()
            ui.onNodeWithText("Explorar sem entrar").assertIsNotEnabled()
            assertEquals(0,calls.get())
            ui.runOnIdle{pending.value=false}
            ui.onNodeWithText("Continuar com a sessão atual").assertIsEnabled().performClick()
            ui.onNodeWithText("Explorar sem entrar").assertIsEnabled().performClick()
            ui.runOnIdle{assertEquals(2,calls.get())}
        }
    }

}
