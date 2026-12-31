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
class HypouCommsChunkListener:RunListener() {
    private val target="app.hypou.comms.kmp.test"
    private val chunks=mapOf(
        "app.hypou.comms.ChatMessageReadabilityUiTest" to mapOf("onlyCanonicalOwnRowsShowSentOrValidReadAndInvalidClockIsNotInvented" to "C101","realConversationUsesExistingOneItemPerMessageAndNoExtraRequestsFromPresentation" to "C102","renderedBubblesDistinguishOwnPeerSystemDeletedAndExactReadStatus" to "C103"),
        "app.hypou.comms.ChatTimelineUiTest" to mapOf("olderPagePreservesPriorBoundaryAndNewConversationStartsAtOwnTail" to "C201","opensLatestAndFollowsNewMessageOnlyAtTail" to "C202"),
        "app.hypou.comms.CommsUIProof" to mapOf("archiveAndModerationRequireUserActions" to "C301","permissionCancelAndExplicitSendAreSeparate" to "C302","signingOutDiscardsStagedAudioWithoutSendingItToEitherAccount" to "C303","stalePermissionAfterBackgroundCannotStartCapture" to "C304","uncertainAudioVerificationIsReadOnlyAndExplicitRetryReusesOriginalRequest" to "C305","uncertainPhotoAndVideoVerificationNeverPostsAgain" to "C306")
    )
    private var klass=""
    private var methods:Map<String,String> = emptyMap()
    private var nonce:String?=null
    private var emissions=0

    private fun caseId(d:Description?)=if(d!=null && d.className==klass) methods[d.methodName] else null
    private fun emit(phase:String,category:String="NONE",id:String="NONE"){
        val n=nonce ?:return
        if(++emissions>32)return
        try{Log.i("HypouCommsChunkDiag","v1:"+n+":"+target+":"+phase+":"+category+":"+id)}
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
            nonce=null;emissions=0;klass="";methods=emptyMap()
            val i=InstrumentationRegistry.getInstrumentation()
            val args=InstrumentationRegistry.getArguments()
            val n=args.getString("hypouOwnedCommsChunkDiagnostic")?:return@observe
            val selected=args.getString("class")?:return@observe
            val selectedMethods=chunks[selected]?:return@observe
            if(!Regex("[0-9a-f]{32}").matches(n) || args.getString("hypouOwnedCommsDiagnostic")!=n ||
                args.getString("hypouOwnedCommsExitDiagnostic")!="1" || args.containsKey("hypouOwnedCommsTypedDiagnostic") ||
                args.getString("listener")!="app.hypou.comms.HypouCommsChunkListener" ||
                Build.VERSION.SDK_INT!=35 || Build.HARDWARE !in setOf("ranchu","goldfish") ||
                i.context.packageName!=target || i.targetContext.packageName!=target)return@observe
            klass=selected;methods=selectedMethods;nonce=n
            emit("READY")
        }
    }
    private fun methodEvent(phase:String,d:Description?,category:String="NONE"){
        val id=caseId(d)
        if(id!=null)emit(phase,category,id) else emit("UNEXPECTED_TEST")
    }
    override fun testStarted(description:Description?){observe{methodEvent("TEST_STARTED",description)}}
    override fun testFailure(failure:Failure?){observe{methodEvent("TEST_FAILURE",failure?.description,kind(failure?.exception))}}
    override fun testAssumptionFailure(failure:Failure?){observe{methodEvent("ASSUMPTION",failure?.description)}}
    override fun testIgnored(description:Description?){observe{methodEvent("IGNORED",description)}}
    override fun testFinished(description:Description?){observe{methodEvent("TEST_FINISHED",description)}}
    override fun testRunFinished(result:Result?){observe{
        val p=when{
            result==null || result.runCount!=methods.size || result.ignoreCount!=0 || result.assumptionFailureCount!=0 -> "RUN_OTHER_HELD"
            result.failureCount==0 -> "RUN_EXACT_CLASS_PASS"
            result.failureCount in 1..methods.size -> "RUN_EXACT_CLASS_FAIL"
            else -> "RUN_OTHER_HELD"
        }
        emit(p)
    }}
}
