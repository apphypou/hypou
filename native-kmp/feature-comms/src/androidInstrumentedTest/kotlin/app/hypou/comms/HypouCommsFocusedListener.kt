package app.hypou.comms

import android.os.Build
import android.util.Log
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CancellationException
import org.junit.runner.Description
import org.junit.runner.Result
import org.junit.runner.notification.Failure
import org.junit.runner.notification.RunListener

/** Test APK only. Stock JUnit result is untouched. Fixed diagnostic categories
 * never include throwable messages, causes, stack traces or foreign test IDs. */
class HypouCommsFocusedListener:RunListener() {
    private val target="app.hypou.comms.kmp.test"
    private val expectedSelector="app.hypou.comms.AndroidNewHypeProof#failedReadReceiptDoesNotMarkOrImplicitlyRetryOpening,app.hypou.comms.ChatMessageReadabilityUiTest#realConversationUsesExistingOneItemPerMessageAndNoExtraRequestsFromPresentation"
    private val methods=mapOf(
        "app.hypou.comms.AndroidNewHypeProof#failedReadReceiptDoesNotMarkOrImplicitlyRetryOpening" to "Q019",
        "app.hypou.comms.ChatMessageReadabilityUiTest#realConversationUsesExistingOneItemPerMessageAndNoExtraRequestsFromPresentation" to "Q025"
    )
    private var nonce:String?=null
    private var emissions=0

    private fun caseId(d:Description?)=if(d!=null && d.className!=null && d.methodName!=null)methods[d.className+"#"+d.methodName] else null
    private fun emit(phase:String,category:String="NONE",id:String="NONE"){
        val n=nonce ?:return
        if(++emissions>36)return
        try{Log.i("HypouCommsFocusedDiag","v1:"+n+":"+target+":"+phase+":"+category+":"+id)}
        catch(_:Throwable){/* observation only */}
    }
    private fun observe(block:()->Unit){try{block()}catch(_:Throwable){/* observation only */}}
    // Direct top-level class identity only. Never emit class names, Throwable
    // messages, causes or stack text. Fixed labels retain unknowns as held.
    private fun kind(e:Throwable?) : String {
        val named=when(e?.javaClass?.name){
            "java.lang.RuntimeException"->"RUNTIME_EXACT"
            "androidx.compose.ui.test.BeginningOfCascadingComposeErrors"->"COMPOSE_CASCADE_HEADER"
            "androidx.compose.ui.test.AndroidComposeUiTestTimeoutException"->"ANDROID_COMPOSE_TIMEOUT"
            "androidx.compose.ui.test.junit4.android.ComposeNotIdleException"->"COMPOSE_NOT_IDLE"
            "androidx.compose.ui.test.android.PixelCopyException"->"PIXEL_COPY"
            "androidx.test.espresso.PerformException"->"ESPRESSO_PERFORM"
            "androidx.test.espresso.NoMatchingViewException"->"ESPRESSO_NO_VIEW"
            "androidx.test.espresso.AmbiguousViewMatcherException"->"ESPRESSO_AMBIGUOUS_VIEW"
            "androidx.test.espresso.AppNotIdleException"->"ESPRESSO_NOT_IDLE"
            "androidx.test.espresso.NoMatchingRootException"->"ESPRESSO_NO_ROOT"
            "androidx.test.espresso.IdlingResourceTimeoutException"->"ESPRESSO_IDLING_TIMEOUT"
            else->null
        }
        if(named!=null)return named
        return when(e){
        null->"NO_THROWABLE"
        is ComposeTimeoutException->"COMPOSE_TIMEOUT"
        is AssertionError->"ASSERTION"
        is CancellationException->"CANCELLATION"
        is VerifyError->"VERIFY_ERROR"
        is NoSuchMethodError->"NO_SUCH_METHOD_ERROR"
        is NoClassDefFoundError->"NO_CLASS_DEF_ERROR"
        is IncompatibleClassChangeError->"INCOMPATIBLE_CLASS_CHANGE_ERROR"
        is LinkageError->"OTHER_LINKAGE"
        is IllegalStateException->"ILLEGAL_STATE"
        is IllegalArgumentException->"ILLEGAL_ARGUMENT"
        is NullPointerException->"NULL_POINTER"
        is SecurityException->"SECURITY"
        is OutOfMemoryError->"OUT_OF_MEMORY"
        is RuntimeException->"RUNTIME_OTHER_SUBTYPE"
        is Error->"ERROR"
        else->"OTHER"
        }
    }
    override fun testRunStarted(description:Description?){
        observe{
            HypouCommsFocusedProbe.stop();nonce=null;emissions=0
            val i=InstrumentationRegistry.getInstrumentation()
            val args=InstrumentationRegistry.getArguments()
            val n=args.getString("hypouOwnedCommsFocusedDiagnostic")?:return@observe
            val selected=args.getString("class")?:return@observe
            if(selected!=expectedSelector)return@observe
            if(!Regex("[0-9a-f]{32}").matches(n) || args.getString("hypouOwnedCommsDiagnostic")!=n ||
                args.getString("hypouOwnedCommsExitDiagnostic")!="1" || args.containsKey("hypouOwnedCommsTypedDiagnostic") ||
                args.getString("listener")!="app.hypou.comms.HypouCommsFocusedListener" ||
                Build.VERSION.SDK_INT!=35 || Build.HARDWARE !in setOf("ranchu","goldfish") ||
                i.context.packageName!=target || i.targetContext.packageName!=target)return@observe
            nonce=n
            emit("READY")
        }
    }
    private fun methodEvent(phase:String,d:Description?,category:String="NONE"){
        val id=caseId(d)
        if(id!=null)emit(phase,category,id) else emit("UNEXPECTED_TEST")
    }
    override fun testStarted(description:Description?){observe{
        methodEvent("TEST_STARTED",description)
        val id=caseId(description)
        if(nonce!=null && id!=null)HypouCommsFocusedProbe.start(id){stage->emit("STAGE",stage,id)}
    }}
    override fun testFailure(failure:Failure?){observe{methodEvent("TEST_FAILURE",failure?.description,kind(failure?.exception))}}
    override fun testAssumptionFailure(failure:Failure?){observe{methodEvent("ASSUMPTION",failure?.description)}}
    override fun testIgnored(description:Description?){observe{methodEvent("IGNORED",description)}}
    override fun testFinished(description:Description?){observe{HypouCommsFocusedProbe.stop();methodEvent("TEST_FINISHED",description)}}
    override fun testRunFinished(result:Result?){observe{
        HypouCommsFocusedProbe.stop()
        val p=when{
            result==null || result.runCount!=methods.size || result.ignoreCount!=0 || result.assumptionFailureCount!=0 -> "RUN_OTHER_HELD"
            result.failureCount==0 -> "RUN_EXACT_CLASS_PASS"
            result.failureCount in 1..methods.size -> "RUN_EXACT_CLASS_FAIL"
            else -> "RUN_OTHER_HELD"
        }
        emit(p)
    }}
}

/** Test-only fixed stage sequence; dormant in all other runner invocations.
 * Every marker is after/before an original action, never a replacement for it. */
internal object HypouCommsFocusedProbe {
    private val plans=mapOf(
        "Q016" to listOf("HM_RIG_READY","HM_MOUNT_RETURNED","HM_HYPE_VISIBLE","HM_TAP_RETURNED","HM_MEMBERSHIP_ENTERED","HM_BACK_RETURNED","HM_RELEASED","HM_RETURN_AND_INBOX","HM_IDLE","HM_FINAL_ASSERTED"),
        "Q019" to listOf("NH_RIG_READY","NH_MOUNT_RETURNED","NH_HYPE_VISIBLE","NH_OPEN_TAP_RETURNED","NH_FAILED_NOTICE_VISIBLE","NH_RETRY_TAP_RETURNED","NH_SECOND_PATCH_OBSERVED","NH_IDLE","NH_FINAL_ASSERTED"),
        "Q025" to listOf("RD_RIG_READY","RD_MOUNT_RETURNED","RD_READY_VISIBLE","RD_INITIAL_IDLE","RD_COUNTS_CAPTURED","RD_SCROLL_0","RD_BUBBLE_0","RD_SCROLL_1","RD_BUBBLE_1","RD_SCROLL_2","RD_BUBBLE_2","RD_SCROLL_3","RD_BUBBLE_3","RD_TARGET_SCROLL","RD_RECEIPT_ASSERTED","RD_DELETED_HIDDEN","RD_FINAL_IDLE","RD_COUNTS_ASSERTED","RD_NO_SEND_ASSERTED")
    )
    private var active:List<String>?=null
    private var at=0
    private var sink:((String)->Unit)?=null
    @Synchronized fun start(id:String,emit:(String)->Unit){
        active=plans[id];at=0;sink=if(active!=null)emit else null
    }
    @Synchronized fun stop(){active=null;sink=null;at=0}
    @Synchronized fun mark(stage:String){
        val plan=active ?:return
        val out=sink ?:return
        try{
            if(at>=plan.size || plan[at]!=stage){out("STAGE_INVALID");stop();return}
            at++;out(stage)
        }catch(_:Throwable){stop()}
    }
    fun scroll(index:Int,afterAssert:Boolean){
        // The index is only a choice between four known labels. No row ID.
        if(index !in 0..3){mark("STAGE_INVALID");return}
        mark((if(afterAssert)"RD_BUBBLE_" else "RD_SCROLL_")+index)
    }
}
