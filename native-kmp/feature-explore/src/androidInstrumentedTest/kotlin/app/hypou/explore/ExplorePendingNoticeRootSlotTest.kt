package app.hypou.explore

import android.app.KeyguardManager
import android.os.PowerManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

/** Synthetic renderer test for the optional actual feed root slot.
 * No authenticated production account, network or notice reader. */
class ExplorePendingNoticeRootSlotTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val tag="explore.notice.root.fixture"
    private fun actualWindowFocused():Boolean {
        var focused=false
        ui.activityRule.scenario.onActivity{focused=it.window.decorView.hasWindowFocus()}
        return focused
    }
    // Diagnostics measure actual platform state only; neither a READY feed
    // nor a resumed Activity stands in for a focused Android window.
    private fun focusSnapshot():String {
        var state="unavailable"
        ui.activityRule.scenario.onActivity { activity->
            val decor=activity.window.decorView
            val power=activity.getSystemService(PowerManager::class.java)
            val keyguard=activity.getSystemService(KeyguardManager::class.java)
            state="interactive="+power?.isInteractive+
                ", keyguardLocked="+keyguard?.isKeyguardLocked+
                ", deviceLocked="+keyguard?.isDeviceLocked+
                ", lifecycle="+activity.lifecycle.currentState+
                ", decorAttached="+decor.isAttachedToWindow+
                ", decorShown="+decor.isShown+
                ", displayState="+decor.display?.state+
                ", windowFlags="+activity.window.attributes.flags+
                ", windowFocused="+decor.hasWindowFocus()
        }
        return state
    }
    private fun diagnosticSnapshot():String=try{focusSnapshot()}catch(_:AssertionError){"unavailable"}catch(_:Exception){"unavailable"}
    // The isolated CI runner watches only this fixed tag, on its own AVD.
    // This emits the test host's own component identity, never another app's title.
    private var focusSequence=0
    private fun focusMarker(stage:String,sequence:Int){
        if(InstrumentationRegistry.getArguments().getString("hypouOwnedFocusDiagnostic")!="1" ||
            Build.VERSION.SDK_INT!=35 || Build.HARDWARE !in setOf("ranchu","goldfish"))return
        try{ui.activityRule.scenario.onActivity { activity->
            val target=InstrumentationRegistry.getInstrumentation().targetContext.packageName
            val component=activity.componentName
            if(component.packageName!=target || target !in setOf("app.hypou.explore.kmp","app.hypou.explore.kmp.test") ||
                component.className!="androidx.activity.ComponentActivity" || activity.window.decorView.display?.displayId!=0)return@onActivity
            Log.i("HypouExploreFocusDiag","v1:$stage:$sequence:$target")
        }}catch(_:Exception){/* Probe unavailable; original assertion remains authoritative. */}
          catch(_:AssertionError){/* Probe unavailable; original assertion remains authoritative. */}
    }
    private fun awaitFocusedWindow(){
        val sequence=++focusSequence
        focusMarker("before",sequence)
        fun failure(e:Throwable):Nothing{
            val snapshot=diagnosticSnapshot()
            focusMarker("failed",sequence)
            // Failure is already decided. Keep the failing own window mounted
            // briefly for the bounded host snapshot; never retry the assertion.
            if(InstrumentationRegistry.getArguments().getString("hypouOwnedFocusDiagnostic")=="1" &&
                Build.VERSION.SDK_INT==35 && Build.HARDWARE in setOf("ranchu","goldfish"))SystemClock.sleep(3000)
            throw AssertionError("Actual synthetic Activity window never focused: "+snapshot,e)
        }
        try{ui.waitUntil(5000){actualWindowFocused()}}
        catch(e:ComposeTimeoutException){failure(e)}
        catch(e:AssertionError){failure(e)}
        catch(e:Exception){failure(e)}
        if(!actualWindowFocused())failure(AssertionError("Synthetic Activity window is not focused"))
        focusMarker("focused",sequence)
    }
    private fun confirmedFeed(controller:ExploreController):Boolean {
        var ready=false
        ui.activityRule.scenario.onActivity { ready=controller.state.feedPhase==ExplorePhase.READY && controller.state.rows.isNotEmpty() }
        return ready
    }
    private fun awaitRoot(controller:ExploreController){
        // The production predicate deliberately rejects an unfocused host.
        // Wait for actual Activity focus, not a fake focus callback or relaxed gate.
        awaitFocusedWindow()
        ui.runOnIdle {
            check(controller.state.surface==ExploreSurface.FEED &&
                controller.state.feedPhase==ExplorePhase.READY &&
                !controller.state.accessDenied &&
                controller.state.offerPhase!=ExplorePhase.LOADING){"Root fixture is not a confirmed eligible feed"}
        }
        fun rootFailure(e:Throwable):Nothing{
            val state=ui.runOnIdle{controller.state}
            throw AssertionError("Root slot absent after preconditions: windowFocused="+actualWindowFocused()+
                ", surface="+state.surface+", feed="+state.feedPhase+", offer="+state.offerPhase+
                ", accessDenied="+state.accessDenied,e)
        }
        try{
            ui.waitUntil(5000){ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
            ui.onNodeWithTag(tag).assertIsDisplayed()
        }catch(e:ComposeTimeoutException){rootFailure(e)}
        catch(e:AssertionError){rootFailure(e)}
        catch(e:Exception){rootFailure(e)}
    }

    @Test fun noticeRootSlotIsHiddenForSearchFiltersAndNestedDetail() {
        val controller=ExploreController(ExploreFixturePort())
        // The real root slot is tested against a deterministic already confirmed
        // synthetic feed, not preference state left by another instrumented test.
        // A blank decor is not a mounted Compose window. The actual focus gate
        // is asserted after setContent, by awaitRoot, including every return.
        ui.activityRule.scenario.onActivity {controller.start()}
        ui.waitUntil(5000){confirmedFeed(controller)}
        check(confirmedFeed(controller)){"Synthetic feed was not confirmed"}
        val prefsName="hypou.explore.categories-price.v1"
        var categories:Set<String>?=null
        var minimum:String?=null
        var maximum:String?=null
        ui.activityRule.scenario.onActivity { activity->
            val prefs=activity.getSharedPreferences(prefsName,0)
            categories=prefs.getStringSet("categories",null)?.toSet()
            minimum=prefs.getString("minimum",null);maximum=prefs.getString("maximum",null)
        }
        val mounted=mutableStateOf(true)
        try {
            ui.setContent{MaterialTheme{
                if(mounted.value)ExploreScreenWithRootNotice(controller,rootNotice={live->
                    if(live())Text("Root notice fixture",Modifier.testTag(tag))
                })
            }}
            println("Mounted Explore focus state: "+diagnosticSnapshot())
            awaitRoot(controller)
            ui.onNodeWithText("Busca",substring=false).performClick()
            ui.onNodeWithTag(tag).assertDoesNotExist()
            ui.onNodeWithText("Fechar busca",substring=false).performClick()
            awaitRoot(controller)
            ui.onNodeWithText("Filtros",substring=false).performClick()
            ui.onNodeWithTag(tag).assertDoesNotExist()
            ui.onNodeWithText("Cancelar",substring=false).performClick()
            awaitRoot(controller)
            val selected=ui.runOnIdle{checkNotNull(controller.state.rows.firstOrNull()?.id)}
            ui.runOnIdle{controller.openListing(selected)}
            ui.waitUntil(5000){ui.onAllNodesWithTag("explore.detail."+selected).fetchSemanticsNodes().isNotEmpty()}
            ui.onNodeWithTag(tag).assertDoesNotExist()
            ui.runOnIdle{controller.back()}
            awaitRoot(controller)
        } finally {
            // Remove the renderer before restoring only its three known preference
            // keys. Do not leak this synthetic fixture's defaults into later cases.
            try{ui.runOnIdle{mounted.value=false};ui.waitForIdle()}finally{
                ui.activityRule.scenario.onActivity { activity->
                val edit=activity.getSharedPreferences(prefsName,0).edit()
                if(categories==null)edit.remove("categories") else edit.putStringSet("categories",categories)
                if(minimum==null)edit.remove("minimum") else edit.putString("minimum",minimum)
                if(maximum==null)edit.remove("maximum") else edit.putString("maximum",maximum)
                check(edit.commit()){"Synthetic filter preferences could not be restored"}
                }
            }
        }
    }
}
