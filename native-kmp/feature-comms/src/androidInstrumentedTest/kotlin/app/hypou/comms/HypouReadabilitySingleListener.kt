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
class HypouReadabilitySingleListener:RunListener() {
    private val target="app.hypou.comms.kmp.test"
    private val klass="app.hypou.comms.ChatMessageReadabilityUiTest"
    private val method="renderedBubblesDistinguishOwnPeerSystemDeletedAndExactReadStatus"
    private var nonce:String?=null
    private var emissions=0

    private fun exact(d:Description?)=d?.className==klass && d?.methodName==method
    private fun emit(phase:String,category:String="NONE"){
        val n=nonce ?:return
        if(++emissions>12)return
        try{Log.i("HypouReadabilityDiag","v1:"+n+":"+target+":"+phase+":"+category)}
        catch(_:Throwable){/* observation only */}
    }
    private fun observe(block:()->Unit){try{block()}catch(_:Throwable){/* observation only */}}
    private fun kind(e:Throwable?)=when(e){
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
        is RuntimeException->"RUNTIME"
        is Error->"ERROR"
        else->"OTHER"
    }
    override fun testRunStarted(description:Description?){
        observe{
            nonce=null;emissions=0
            val i=InstrumentationRegistry.getInstrumentation()
            val args=InstrumentationRegistry.getArguments()
            val n=args.getString("hypouOwnedReadabilityDiagnostic")?:return@observe
            if(!Regex("[0-9a-f]{32}").matches(n) || args.getString("hypouOwnedCommsDiagnostic")!=n ||
                args.getString("hypouOwnedCommsExitDiagnostic")!="1" || args.containsKey("hypouOwnedCommsTypedDiagnostic") ||
                args.getString("class")!="$klass#$method" ||
                args.getString("listener")!="app.hypou.comms.HypouReadabilitySingleListener" ||
                Build.VERSION.SDK_INT!=35 || Build.HARDWARE !in setOf("ranchu","goldfish") ||
                i.context.packageName!=target || i.targetContext.packageName!=target)return@observe
            nonce=n
            emit("READY")
        }
    }
    override fun testStarted(description:Description?){observe{emit(if(exact(description))"TEST_STARTED" else "UNEXPECTED_TEST")}}
    override fun testFailure(failure:Failure?){observe{
        if(exact(failure?.description))emit("TEST_FAILURE",kind(failure?.exception))
        else emit("UNBOUND_FAILURE",kind(failure?.exception))
    }}
    override fun testAssumptionFailure(failure:Failure?){observe{emit(if(exact(failure?.description))"ASSUMPTION" else "UNEXPECTED_TEST")}}
    override fun testIgnored(description:Description?){observe{emit(if(exact(description))"IGNORED" else "UNEXPECTED_TEST")}}
    override fun testFinished(description:Description?){observe{emit(if(exact(description))"TEST_FINISHED" else "UNEXPECTED_TEST")}}
    override fun testRunFinished(result:Result?){observe{
        val p=when{
            result==null || result.runCount!=1 || result.ignoreCount!=0 || result.assumptionFailureCount!=0 -> "RUN_OTHER_HELD"
            result.failureCount==0 -> "RUN_EXACT_ONE_PASS"
            result.failureCount==1 -> "RUN_EXACT_ONE_FAIL"
            else -> "RUN_OTHER_HELD"
        }
        emit(p)
    }}
}
