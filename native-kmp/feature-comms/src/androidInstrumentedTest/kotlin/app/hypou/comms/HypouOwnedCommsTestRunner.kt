package app.hypou.comms

import android.app.Instrumentation
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.test.runner.AndroidJUnitRunner
import kotlinx.coroutines.CancellationException
import java.util.concurrent.atomic.AtomicInteger

/** Test APK only. Explicit owned API35 run nonce; no exception messages, causes,
 * stacks, thread names, credentials, user content, raw arguments or foreign IDs.
 * Diagnostics cannot alter the stock AndroidJUnitRunner outcome.
 */
internal object HypouCommsCrashDiagnostic {
    enum class Phase {
        RESTORED_START, RESTORED_JOURNAL, RESTORED_MOUNTED,
        RESTORED_CLOSED_VERIFIED, RESTORED_CLOSED_RECHECKED, RESTORED_OPEN_CONFIRMED,
        RESTORED_RETRY_DISPATCH, RESTORED_EXACT_RECEIPT, RESTORED_FINAL_VISIBLE,
        TERMS_DENIAL_START, TERMS_DENIAL_END, STATUS_DENIAL_START, STATUS_DENIAL_END,
        INBOX_LATE_START, INBOX_LATE_MOUNTED, INBOX_LATE_INITIAL_VISIBLE,
        INBOX_LATE_READ_PENDING, INBOX_LATE_OBSOLETE_SIGNAL, INBOX_LATE_DENIAL_VISIBLE,
        INBOX_LATE_SUB_RETIRED, INBOX_LATE_RECEIPT_RELEASED, INBOX_LATE_RECEIPT_IGNORED,
        INBOX_LATE_MANUAL_RETRY, INBOX_LATE_REOPENED, INBOX_LATE_OBSOLETE_IGNORED,
        INBOX_LATE_CURRENT_SIGNAL, INBOX_LATE_FINAL_VISIBLE
    }
    private enum class Kind {
        CHAT_READ_DENIED, COMPOSE_TIMEOUT, CANCELLATION, ASSERTION, OUT_OF_MEMORY,
        ILLEGAL_STATE, ILLEGAL_ARGUMENT, NULL_POINTER, SECURITY, LINKAGE, RUNTIME, ERROR, OTHER
    }
    private data class Gate(val nonce:String,val target:String)
    @Volatile private var gate:Gate?=null
    private val exceptionCount=AtomicInteger()
    private const val TAG="HypouCommsCrashDiag"
    private const val TEST_PACKAGE="app.hypou.comms.kmp.test"
    private const val MAIN_PACKAGE="app.hypou.comms.kmp"

    fun configure(instrumentation:Instrumentation,args:Bundle?){
        gate=null;exceptionCount.set(0)
        try {
            val nonce=args?.getString("hypouOwnedCommsDiagnostic") ?:return
            if(!Regex("[0-9a-f]{32}").matches(nonce) || Build.VERSION.SDK_INT!=35 ||
                Build.HARDWARE !in setOf("ranchu","goldfish") || instrumentation.context.packageName!=TEST_PACKAGE)return
            val target=instrumentation.targetContext.packageName
            if(target!=TEST_PACKAGE && target!=MAIN_PACKAGE)return
            gate=Gate(nonce,target)
            emit("READY","NONE")
        }catch(_:Throwable){gate=null}
    }
    private fun emit(phase:String,kind:String){
        val current=gate ?:return
        try {Log.i(TAG,"v1:"+current.nonce+":"+current.target+":"+phase+":"+kind)}
        catch(_:Throwable){/* observation unavailable; stock test outcome unchanged */}
    }
    fun phase(phase:Phase){emit(phase.name,"NONE")}
    fun exception(error:Throwable?){
        if(gate==null || exceptionCount.incrementAndGet()>8)return
        val kind=when(error){
            is ChatReadDenied->Kind.CHAT_READ_DENIED
            is ComposeTimeoutException->Kind.COMPOSE_TIMEOUT
            is CancellationException->Kind.CANCELLATION
            is AssertionError->Kind.ASSERTION
            is OutOfMemoryError->Kind.OUT_OF_MEMORY
            is IllegalStateException->Kind.ILLEGAL_STATE
            is IllegalArgumentException->Kind.ILLEGAL_ARGUMENT
            is NullPointerException->Kind.NULL_POINTER
            is SecurityException->Kind.SECURITY
            is LinkageError->Kind.LINKAGE
            is RuntimeException->Kind.RUNTIME
            is Error->Kind.ERROR
            else->Kind.OTHER
        }
        emit("EXCEPTION",kind.name)
    }
}

/** Existing pinned androidx.test:runner:1.6.2; no changed result, filters or retries. */
class HypouOwnedCommsTestRunner:AndroidJUnitRunner() {
    override fun onCreate(arguments:Bundle?){
        try{HypouCommsCrashDiagnostic.configure(this,arguments)}catch(_:Throwable){}
        super.onCreate(arguments)
    }
    override fun onException(obj:Any?,e:Throwable?):Boolean {
        try{HypouCommsCrashDiagnostic.exception(e)}catch(_:Throwable){}
        return super.onException(obj,e)
    }
}
