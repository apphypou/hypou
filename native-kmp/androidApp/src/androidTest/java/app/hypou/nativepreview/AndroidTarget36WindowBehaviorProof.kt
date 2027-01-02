package app.hypou.nativepreview

import android.app.UiAutomation
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.view.Display
import android.view.InputDevice
import android.view.MotionEvent
import android.view.Surface
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.InputMethodManager
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.hypou.shared.Tab
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * HELD Stage B2 target36 runtime instrumentation. Only install after actual
 * target36 compile raw and separate peer-verified ordinary owned emulator.
 * Uses real MainActivity OFF demo, never DeviceConfigurationOverride.
 * No provider/physical hardware/real account/backend or release.
 * Gesture selector is API36 gestural-only; do not mask unsupported mode,
 * use Android key Back as a substitute, or relabel source/compile as runtime.
 */
@RunWith(AndroidJUnit4::class)
class AndroidTarget36WindowBehaviorProof {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private val instrumentation get()=InstrumentationRegistry.getInstrumentation()
    private val args get()=InstrumentationRegistry.getArguments()
    private val sdk get()=Build.VERSION.SDK_INT

    private data class ActualWindow(val width:Int,val height:Int,val left:Int,val top:Int,
        val right:Int,val bottom:Int,val imeBottom:Int,val imeVisible:Boolean,val density:Float,
        val orientation:Int,val widthDp:Int,val heightDp:Int,val fontScale:Float,val rotation:Int,val navMode:Int,
        val lightBars:Boolean)
    private fun actual():ActualWindow=ui.runOnIdle {
        val a=ui.activity;val decor=a.window.decorView
        val insets=checkNotNull(decor.rootWindowInsets)
        val safe=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val ime=insets.getInsets(WindowInsets.Type.ime())
        val cfg=a.resources.configuration
        val rid=a.resources.getIdentifier("config_navBarInteractionMode","integer","android")
        check(rid!=0)
        val lights=checkNotNull(a.window.insetsController).systemBarsAppearance and
            (WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
        check(decor.width>0 && decor.height>0)
        ActualWindow(decor.width,decor.height,safe.left,safe.top,safe.right,safe.bottom,
            ime.bottom,insets.isVisible(WindowInsets.Type.ime()),a.resources.displayMetrics.density,
            cfg.orientation,cfg.screenWidthDp,cfg.screenHeightDp,cfg.fontScale,checkNotNull(a.display).rotation,
            a.resources.getInteger(rid),lights!=0)
    }
    private fun admit():ActualWindow{
        check(args.getString("hypouTarget36Gate")=="isolated-target36-owned-window-v1")
        check(args.getString("hypouExpectedSdk")==sdk.toString() && sdk in setOf(35,36) &&
            Build.HARDWARE in setOf("ranchu","goldfish"))
        ui.waitUntil(10_000){ui.runOnIdle{ui.activity.hasWindowFocus()}}
        ui.runOnIdle {
            val a=ui.activity
            check(a.hasWindowFocus() && !a.isFinishing && !a.isDestroyed && a.packageName=="app.hypou.nativepreview" &&
                instrumentation.context.packageName=="app.hypou.nativepreview.test" &&
                a.applicationInfo.targetSdkVersion==36 && BuildConfig.DEBUG &&
                !BuildConfig.HYPOU_STAGING_ENABLED && BuildConfig.HYPOU_STAGING_HOST.isEmpty() &&
                BuildConfig.HYPOU_STAGING_KEY.isEmpty() && !BuildConfig.HYPOU_ANDROID_GOOGLE_ENABLED &&
                BuildConfig.HYPOU_ANDROID_GOOGLE_WEB_CLIENT_ID.isEmpty() && !BuildConfig.HYPOU_ANDROID_PREVIEW_LINKS &&
                !BuildConfig.HYPOU_ANDROID_LISTING_VIDEO_STATUS && !BuildConfig.HYPOU_ANDROID_VOICE_SDK &&
                !BuildConfig.HYPOU_ANDROID_VOICE_ENABLED && BuildConfig.HYPOU_ANDROID_LIVEKIT_HOST.isEmpty())
        }
        val w=actual()
        check(w.density>0f && !w.imeVisible && !w.lightBars)
        val font=when(args.getString("hypouExpectedFontScale")){"1.0"->1f;"1.5"->1.5f;else->error("Unowned font scale")}
        check(kotlin.math.abs(w.fontScale-font)<=0.01f)
        check(when(args.getString("hypouExpectedNavMode")){
            "gestural"->w.navMode==2
            "three-button"->w.navMode==0
            else->false
        })
        check(when(args.getString("hypouExpectedWindow")){
            "compact"->w.widthDp<=500 && w.heightDp>=520
            "wide"->w.widthDp>=680 && w.heightDp>=520 &&
                (w.width-w.left-w.right)/w.density>=600f && (w.height-w.top-w.bottom)/w.density>=480f
            else->false
        })
        return w
    }
    private fun tab(t:Tab)=ui.onNodeWithTag("host-tab-"+t.name)
    private fun openDemo(){
        ui.onNodeWithText("Hypou • prévia nativa").assertExists()
        ui.onNodeWithText("Dados de exemplo. Nada é enviado à sua conta.").assertExists()
        ui.onNodeWithText("Abrir demonstração").performClick()
        tab(Tab.EXPLORE).assertIsSelected()
    }
    private fun visibleChrome(wide:Boolean){
        if(wide){
            ui.onNodeWithTag("hypou-nav-rail").assertExists()
            ui.onNodeWithTag("hypou-nav-bar").assertDoesNotExist()
        }else{
            ui.onNodeWithTag("hypou-nav-bar").assertExists()
            ui.onNodeWithTag("hypou-nav-rail").assertDoesNotExist()
        }
    }
    private fun inside(node:SemanticsNodeInteraction,w:ActualWindow,bottom:Int=w.bottom) {
        node.assertIsDisplayed()
        val n=node.fetchSemanticsNode()
        val p=n.positionInWindow
        // Unclipped node position/size, not just a clipped visible rectangle.
        check(p.x.isFinite() && p.y.isFinite() && n.size.width>0 && n.size.height>0)
        check(p.x>=w.left-1f && p.y>=w.top-1f &&
            p.x+n.size.width<=w.width-w.right+1f && p.y+n.size.height<=w.height-bottom+1f)
    }
    private fun safeTabs() {
        val w=actual();check(!w.imeVisible && !w.lightBars)
        for(t in Tab.entries){
            val n=tab(t).assertHasClickAction().assertContentDescriptionEquals(t.label)
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            inside(n,w)
        }
    }
    @Test fun actualWindowSafeChromeAndActivityRecreationRetainsSelection(){
        admit();openDemo()
        val wide=args.getString("hypouExpectedWindow")=="wide"
        visibleChrome(wide);safeTabs()
        tab(Tab.CHAT).performClick().assertIsSelected()
        tab(Tab.PROFILE).performClick().assertIsSelected()
        val old=ui.activity
        ui.activityRule.scenario.recreate()
        ui.waitUntil(10_000){ui.activity!==old}
        tab(Tab.PROFILE).assertIsSelected()
        visibleChrome(wide);safeTabs()
    }
    @Test fun actualCompactImePreservesDraftAndSafeVisibleControls(){
        admit();check(args.getString("hypouExpectedWindow")=="compact")
        openDemo();tab(Tab.CHAT).performClick()
        // This is the actual offline fixture, never an online message send.
        ui.waitUntil(10_000){ui.onAllNodesWithText("Ler os termos para conversar",substring=false).fetchSemanticsNodes().size==1}
        ui.onNodeWithText("Ler os termos para conversar").performClick()
        ui.onNodeWithText("Li e aceito").performClick()
        ui.waitUntil(10_000){ui.onAllNodesWithText("Conversa de demonstração",substring=false).fetchSemanticsNodes().size==1}
        ui.onNodeWithText("Conversa de demonstração").performClick()
        val field=ui.onNode(hasSetTextAction() and isEnabled())
        field.performClick()
        ui.waitUntil(10_000){val x=actual();x.imeVisible && x.imeBottom>x.bottom}
        field.performTextInput("Rascunho QA local")
        field.assertTextContains("Rascunho QA local")
        val withIme=actual();check(withIme.imeVisible && withIme.imeBottom>withIme.bottom)
        inside(field,withIme,withIme.imeBottom)
        ui.onNodeWithTag("hypou-nav-bar").assertDoesNotExist()
        ui.onNodeWithTag("hypou-nav-rail").assertDoesNotExist()
        ui.runOnIdle{
            val a=ui.activity
            a.getSystemService(InputMethodManager::class.java)
                .hideSoftInputFromWindow(a.window.decorView.windowToken,0)
        }
        ui.waitUntil(10_000){val x=actual();!x.imeVisible && x.imeBottom==0}
        field.assertTextContains("Rascunho QA local")
        visibleChrome(false);safeTabs()
    }
    @Test fun actualOwnedCompactRotationRetainsTabTrail(){
        val initial=admit()
        check(args.getString("hypouExpectedWindow")=="compact" &&
            args.getString("hypouRotationOwned")=="true" &&
            initial.orientation==Configuration.ORIENTATION_PORTRAIT && initial.rotation==Surface.ROTATION_0)
        openDemo();tab(Tab.TRADES).performClick();tab(Tab.PROFILE).performClick()
        // Outer runner must own the fresh emulator, bind initial orientation
        // lock/readback, and verify original rotation state on cleanup.
        val automation=instrumentation.uiAutomation
        try {
            check(automation.setRotation(UiAutomation.ROTATION_FREEZE_90))
            ui.waitUntil(15_000){val w=actual();w.rotation==Surface.ROTATION_90 &&
                w.orientation==Configuration.ORIENTATION_LANDSCAPE && w.width>w.height}
            tab(Tab.PROFILE).assertIsSelected()
            check(actual().heightDp<480);visibleChrome(false);safeTabs()
        }finally{
            check(automation.setRotation(UiAutomation.ROTATION_FREEZE_0))
            ui.waitUntil(15_000){val w=actual();w.rotation==Surface.ROTATION_0 &&
                w.orientation==Configuration.ORIENTATION_PORTRAIT && w.height>w.width}
        }
        tab(Tab.PROFILE).assertIsSelected();visibleChrome(false);safeTabs()
    }
    private fun edgeGesture(w:ActualWindow,commit:Boolean) {
        check(w.navMode==2 && !w.imeVisible && w.rotation==Surface.ROTATION_0)
        ui.runOnIdle{val a=ui.activity;check(a.hasWindowFocus() && !a.isFinishing && !a.isDestroyed && a.display?.displayId==Display.DEFAULT_DISPLAY)}
        val x=2f*w.density
        val y=(w.top+(w.height-w.top-w.bottom)*0.5f)
        val end=w.width*(if(commit)0.60f else 0.22f)
        val automation=instrumentation.uiAutomation
        val down=SystemClock.uptimeMillis()
        fun send(action:Int,px:Float){
            val event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,px,y,0)
            event.source=InputDevice.SOURCE_TOUCHSCREEN
            try{check(automation.injectInputEvent(event,true))}finally{event.recycle()}
        }
        send(MotionEvent.ACTION_DOWN,x)
        try{
            for(i in 1..12){SystemClock.sleep(24);send(MotionEvent.ACTION_MOVE,x+(end-x)*i/12f)}
            SystemClock.sleep(60)
            send(if(commit)MotionEvent.ACTION_UP else MotionEvent.ACTION_CANCEL,end)
        }catch(e:Exception){
            // Stop the exact injected pointer stream on uncertainty; no Back
            // key or direct callback fallback.
            runCatching{send(MotionEvent.ACTION_CANCEL,end)}
            throw e
        }
    }
    @Test fun actualApi36GestureCancellationWitnessAndProductionBackCommit(){
        val w=admit()
        check(sdk==36 && args.getString("hypouExpectedNavMode")=="gestural" &&
            args.getString("hypouExpectedWindow")=="compact" && w.rotation==Surface.ROTATION_0)
        openDemo();tab(Tab.TRADES).performClick();tab(Tab.PROFILE).performClick()
        val started=AtomicInteger();val progress=AtomicInteger();val cancelled=AtomicInteger();val committed=AtomicInteger()
        val observer=object:OnBackPressedCallback(true){
            override fun handleOnBackStarted(backEvent:BackEventCompat){started.incrementAndGet()}
            override fun handleOnBackProgressed(backEvent:BackEventCompat){
                if(backEvent.progress>0f)progress.incrementAndGet()
            }
            override fun handleOnBackCancelled(){cancelled.incrementAndGet()}
            override fun handleOnBackPressed(){committed.incrementAndGet()}
        }
        // Observer ONLY for cancellation witness, then remove before actual
        // unmodified production HypouHost BackHandler receives commit.
        ui.runOnIdle{ui.activity.onBackPressedDispatcher.addCallback(ui.activity,observer)}
        try{
            edgeGesture(actual(),false)
            ui.waitUntil(10_000){cancelled.get()==1 || committed.get()!=0}
            check(started.get()==1 && progress.get()>0 && cancelled.get()==1 && committed.get()==0)
            tab(Tab.PROFILE).assertIsSelected()
        }finally{ui.runOnIdle{observer.remove()}}
        edgeGesture(actual(),true)
        tab(Tab.TRADES).assertIsSelected()
        tab(Tab.PROFILE).assertIsNotSelected()
        safeTabs()
    }
}
