package app.hypou.comms

import android.app.Instrumentation
import android.os.Build
import android.os.Bundle
import android.os.Process
import java.io.File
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
        INBOX_LATE_CURRENT_SIGNAL, INBOX_LATE_FINAL_VISIBLE,
        INBOX_LATE_OBSOLETE_CALL_ENTER, INBOX_LATE_OBSOLETE_CALL_RETURNED,
        INBOX_LATE_SECOND_READ_DENIAL, INBOX_LATE_DENIAL_CONSTRUCTED, INBOX_LATE_DENIAL_CAUGHT, INBOX_LATE_TYPED_DENIAL_RETURNED, INBOX_LATE_FIRST_SUB_CANCEL_ENTER, INBOX_LATE_FIRST_SUB_CANCEL_EXIT,
        TYPED_HEAD_START,
        TYPED_HEAD_MOUNT_RETURNED,
        TYPED_HEAD_OLD_IO_ENTERED,
        TYPED_HEAD_OLD_IO_RELEASED,
        TYPED_HEAD_NEW_IO_ALLOWED,
        TYPED_HEAD_OLD_WAIT_RETURNED,
        TYPED_HEAD_CALLBACK_READY,
        TYPED_HEAD_CALLBACK_RETURNED,
        TYPED_HEAD_RETRY_VISIBLE,
        TYPED_HEAD_TWO_READS_ASSERTED,
        TYPED_HEAD_RELEASE_ENTER,
        TYPED_HEAD_RELEASE_RETURNED,
        TYPED_HEAD_BOTH_CLOSED,
        TYPED_HEAD_IDLE,
        TYPED_HEAD_FINAL_ASSERTED,
        TYPED_EXCEPTIONAL_FIXTURE,
        TYPED_EXCEPTIONAL_MOUNT_RETURNED,
        TYPED_EXCEPTIONAL_CLOSED_TRANSIENT,
        TYPED_EXCEPTIONAL_IDLE,
        TYPED_EXCEPTIONAL_FINAL_ASSERTED,
        TYPED_EXCEPTIONAL_THROWN,
        TIMELINE_FIXTURE,
        TIMELINE_MOUNT,
        TIMELINE_INITIAL_VISIBLE,
        TIMELINE_OLD_HIDDEN,
        TIMELINE_APPEND71,
        TIMELINE_NEW71_VISIBLE,
        TIMELINE_SCROLL40,
        TIMELINE_HISTORY_VISIBLE,
        TIMELINE_TAIL71_HIDDEN,
        TIMELINE_APPEND72,
        TIMELINE_WAIT_IDLE,
        TIMELINE_HISTORY_PRESERVED,
        TIMELINE_NEW72_HIDDEN,
        TIMELINE_SCROLL72,
        TIMELINE_NEW72_VISIBLE,
        TIMELINE_SCROLL_TAIL,
        TIMELINE_APPEND73,
        TIMELINE_NEW73_VISIBLE,
        TIMELINE_DONE,
        TIMELINE_THROWN,
        NEW_HYPE_BACK_FIXTURE,
        NEW_HYPE_BACK_MOUNT,
        NEW_HYPE_BACK_INBOX,
        NEW_HYPE_BACK_OPEN,
        NEW_HYPE_BACK_ENTERED,
        NEW_HYPE_BACK_NAVIGATE,
        NEW_HYPE_BACK_RELEASE,
        NEW_HYPE_BACK_RETURN_AND_DISCONNECT,
        NEW_HYPE_BACK_DISCONNECT_ACK,
        NEW_HYPE_BACK_IDLE,
        NEW_HYPE_BACK_NO_DISPATCH,
        NEW_HYPE_BACK_INBOX_RESTORED,
        NEW_HYPE_BACK_DONE,
        NEW_HYPE_BACK_THROWN
    }
    private enum class Kind {
        CHAT_READ_DENIED, COMPOSE_TIMEOUT, CANCELLATION, ASSERTION, OUT_OF_MEMORY,
        ILLEGAL_STATE, ILLEGAL_ARGUMENT, NULL_POINTER, SECURITY, LINKAGE, RUNTIME, ERROR, OTHER
    }
    private data class Gate(val nonce:String,val target:String,val typedDifferential:Boolean)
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
            val typed=target==TEST_PACKAGE && args?.getString("hypouOwnedCommsTypedDiagnostic")==nonce &&
                args?.getString("hypouOwnedCommsExitDiagnostic")=="1" &&
                args?.getString("class")=="app.hypou.comms.AndroidInboxProof#lateReadCannotClearDenialAndRealtimeRecoversAfterManualRetry"
            gate=Gate(nonce,target,typed)
            emit("READY","NONE")
            if(args?.getString("hypouOwnedCommsExitDiagnostic")=="1")emitExitIdentity()
        }catch(_:Throwable){gate=null}
    }
    /** Separate tag consumed only inside the disposable guest. Never feed these
     * fields to the host marker observer or a receipt. Kernel self-stat is
     * bounded; failure leaves the optional exit observer held. */
    private fun emitExitIdentity(){
        val current=gate ?:return
        try{
            val pid=Process.myPid()
            if(pid<=0)return
            val bytes=ByteArray(4097)
            var n=0
            File("/proc/self/stat").inputStream().use { input ->
                while(n<bytes.size){
                    val count=input.read(bytes,n,bytes.size-n)
                    if(count<0)break
                    if(count==0)return
                    n+=count
                }
            }
            if(n==0 || n>=bytes.size)return
            val raw=String(bytes,0,n,Charsets.US_ASCII)
            if(!raw.endsWith("\n") || raw.dropLast(1).any{it=='\n'||it=='\r'||it=='\t'})return
            val line=raw.dropLast(1)
            if(!line.startsWith("$pid ("))return
            val close=line.lastIndexOf(") ")
            if(close<=line.indexOf('('))return
            val fields=line.substring(close+2).split(' ')
            if(fields.size<20 || fields.take(20).any{it.isEmpty()})return
            val ticks=fields[19]
            if(!Regex("[1-9][0-9]{0,18}").matches(ticks))return
            Log.i("HypouCommsExitDiag","v1:"+current.nonce+":"+current.target+":"+pid+":"+ticks)
        }catch(_:Throwable){/* optional guest-only observation unavailable */}
    }
    private fun emit(phase:String,kind:String){
        val current=gate ?:return
        try {Log.i(TAG,"v1:"+current.nonce+":"+current.target+":"+phase+":"+kind)}
        catch(_:Throwable){/* observation unavailable; stock test outcome unchanged */}
    }
    fun typedDifferentialEnabled():Boolean=gate?.typedDifferential==true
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
