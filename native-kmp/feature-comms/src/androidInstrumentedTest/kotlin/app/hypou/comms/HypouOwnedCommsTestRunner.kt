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
import org.junit.runner.Description
import org.junit.runner.Result
import org.junit.runner.notification.Failure
import org.junit.runner.notification.RunListener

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
        INBOX_LATE_SECOND_READ_DENIAL, INBOX_LATE_DENIAL_CONSTRUCTED, INBOX_LATE_DENIAL_CAUGHT, INBOX_LATE_TYPED_DENIAL_RETURNED, INBOX_LATE_DENY_CALLER_ENTRY, INBOX_LATE_DENY_REDUCER_ENTRY, INBOX_LATE_DENY_REDUCER_RETIRED, INBOX_LATE_DENY_UI_ENTRY, INBOX_LATE_DENY_UI_CLEARED, INBOX_LATE_DENY_ATTACHMENT_RETIRED, INBOX_LATE_DENY_GUARD_INVALIDATED, INBOX_LATE_DENY_EPOCH_ADVANCED, INBOX_LATE_DENY_SYNC_ENTRY, INBOX_LATE_DENY_SYNC_RETURN, INBOX_LATE_DENY_NOTICE_SET, INBOX_LATE_DENY_RETURN, INBOX_LATE_FIRST_SUB_CANCEL_ENTER, INBOX_LATE_FIRST_SUB_CANCEL_EXIT
    }
    private enum class Kind {
        CHAT_READ_DENIED, COMPOSE_TIMEOUT, CANCELLATION, ASSERTION, OUT_OF_MEMORY,
        ILLEGAL_STATE, ILLEGAL_ARGUMENT, NULL_POINTER, SECURITY, LINKAGE, RUNTIME, ERROR, OTHER
    }
    private data class Gate(val nonce:String,val target:String,val typedDifferential:Boolean,val preMountListener:Boolean)
    @Volatile private var gate:Gate?=null
    private val exceptionCount=AtomicInteger()
    private val listenerStage=AtomicInteger()
    private val mountBoundary=AtomicInteger()
    private val assertionSite=AtomicInteger()
    enum class AssertionSite {
        DENIAL_WAIT, DENIAL_MAIN_THREAD, RETIRE_WAIT, RECEIPT_RELEASE, RECEIPT_WAIT, RECEIPT_IDLE, RECEIPT_DENIAL_VISIBLE, RECEIPT_OLD_ABSENT, RETRY_CLICK, RETRY_VISIBLE, RETRY_SUBSCRIPTION, OBSOLETE_IGNORED, CURRENT_SIGNAL, FINAL_IDLE, FINAL_VISIBLE, FINAL_DENIAL_ABSENT, FINAL_COUNTS
    }
    enum class PreMountBoundary { START_ONLY, ALLOCATED, BASELINE_READY, SERVICE_READY, TYPED_READY, LEGACY_MOUNT_ENTER, TYPED_MOUNT_ENTER, LEGACY_BODY_ENTER, TYPED_BODY_ENTER }
    enum class PreMountKind {
        ASSERTION, COMPARISON, COMPOSE_TIMEOUT, COMPOSE_NOT_IDLE, APP_NOT_IDLE, ILLEGAL_STATE,
        ILLEGAL_ARGUMENT, NULL_POINTER, SECURITY, LINKAGE_OTHER, NO_CLASS_DEF, NO_SUCH_METHOD, NO_SUCH_FIELD,
        VERIFY_ERROR, ILLEGAL_ACCESS_ERROR, ABSTRACT_METHOD_ERROR, INCOMPATIBLE_CLASS_CHANGE, INITIALIZER_ERROR,
        BOOTSTRAP_METHOD_ERROR, CLASS_CIRCULARITY, CLASS_FORMAT_ERROR, UNSUPPORTED_CLASS_VERSION, UNSATISFIED_LINK,
        CANCELLATION_FAMILY, OUT_OF_MEMORY,
        RUNTIME_FAMILY, ERROR_FAMILY, CHAT_READ_DENIED, OTHER, MULTIPLE
    }
    private const val TAG="HypouCommsCrashDiag"
    private const val TEST_PACKAGE="app.hypou.comms.kmp.test"
    private const val MAIN_PACKAGE="app.hypou.comms.kmp"

    fun configure(instrumentation:Instrumentation,args:Bundle?){
        gate=null;exceptionCount.set(0);listenerStage.set(0);mountBoundary.set(0);assertionSite.set(0)
        try {
            val nonce=args?.getString("hypouOwnedCommsDiagnostic") ?:return
            if(!Regex("[0-9a-f]{32}").matches(nonce) || Build.VERSION.SDK_INT!=35 ||
                Build.HARDWARE !in setOf("ranchu","goldfish") || instrumentation.context.packageName!=TEST_PACKAGE)return
            val target=instrumentation.targetContext.packageName
            if(target!=TEST_PACKAGE && target!=MAIN_PACKAGE)return
            val typed=target==TEST_PACKAGE && args?.getString("hypouOwnedCommsTypedDiagnostic")==nonce &&
                args?.getString("hypouOwnedCommsExitDiagnostic")=="1" &&
                args?.getString("class")=="app.hypou.comms.AndroidInboxProof#lateReadCannotClearDenialAndRealtimeRecoversAfterManualRetry"
            val listener=target==TEST_PACKAGE && args?.getString("hypouOwnedCommsPreMountDiagnostic")==nonce &&
                args?.getString("hypouOwnedCommsExitDiagnostic")=="1" &&
                args?.getString("class")=="app.hypou.comms.AndroidInboxProof#lateReadCannotClearDenialAndRealtimeRecoversAfterManualRetry" &&
                args?.getString("listener")=="app.hypou.comms.HypouOwnedCommsPreMountListener"
            gate=Gate(nonce,target,typed,listener)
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
    fun phase(phase:Phase){
        if(gate?.preMountListener==true){
            when(phase){
                Phase.INBOX_LATE_START->{if(!listenerStage.compareAndSet(0,1))listenerStage.set(3)}
                Phase.INBOX_LATE_MOUNTED->{if(!listenerStage.compareAndSet(1,2))listenerStage.set(3)}
                else->{if(listenerStage.get()==1)listenerStage.set(3)}
            }
        }
        emit(phase.name,"NONE")
    }
    fun preMountListenerEnabled():Boolean=gate?.preMountListener==true
    fun preMountEligible():Boolean=preMountListenerEnabled() && listenerStage.get()==1
    /** Monotonic exact source boundaries in the standalone test only. Repeated
     * body invocation may legitimately recompose; no other transition repeats.
     * Never emits an extra phase, and records nothing after MOUNTED. */
    fun preMountBoundary(boundary:PreMountBoundary){
        if(!preMountEligible())return
        try{
            val typed=gate?.typedDifferential==true
            val previous=when(boundary){
                PreMountBoundary.ALLOCATED->PreMountBoundary.START_ONLY
                PreMountBoundary.BASELINE_READY->PreMountBoundary.ALLOCATED
                PreMountBoundary.SERVICE_READY->PreMountBoundary.BASELINE_READY
                PreMountBoundary.TYPED_READY->if(typed)PreMountBoundary.SERVICE_READY else null
                PreMountBoundary.LEGACY_MOUNT_ENTER->if(!typed)PreMountBoundary.SERVICE_READY else null
                PreMountBoundary.TYPED_MOUNT_ENTER->if(typed)PreMountBoundary.TYPED_READY else null
                PreMountBoundary.LEGACY_BODY_ENTER->if(!typed)PreMountBoundary.LEGACY_MOUNT_ENTER else null
                PreMountBoundary.TYPED_BODY_ENTER->if(typed)PreMountBoundary.TYPED_MOUNT_ENTER else null
                PreMountBoundary.START_ONLY->null
            }
            if(previous==null){mountBoundary.set(-1);return}
            if(!mountBoundary.compareAndSet(previous.ordinal,boundary.ordinal) &&
                !(boundary in setOf(PreMountBoundary.LEGACY_BODY_ENTER,PreMountBoundary.TYPED_BODY_ENTER) &&
                  mountBoundary.get()==boundary.ordinal))mountBoundary.set(-1)
        }catch(_:Throwable){mountBoundary.set(-1)}
    }
    fun preMountBoundarySnapshot():PreMountBoundary?=
        if(preMountEligible())PreMountBoundary.entries.getOrNull(mountBoundary.get()) else null
    /** The exact test call/statement group currently executing after mount.
     * No phase emission or exception interception; only the opt-in JUnit
     * listener can publish a terminal fixed failure observation. */
    private fun postMountEligible():Boolean=preMountListenerEnabled() && listenerStage.get()==2
    fun beginAssertionSite(site:AssertionSite){
        if(!postMountEligible())return
        if(!assertionSite.compareAndSet(0,site.ordinal+1))assertionSite.set(-1)
    }
    fun endAssertionSite(site:AssertionSite){
        if(!postMountEligible())return
        if(!assertionSite.compareAndSet(site.ordinal+1,0))assertionSite.set(-1)
    }
    fun assertionSiteSnapshot():AssertionSite?=
        if(postMountEligible())AssertionSite.entries.getOrNull(assertionSite.get()-1) else null
    fun recordAssertionSiteFailure(kind:PreMountKind,site:AssertionSite){
        if(assertionSiteSnapshot()==site)emit("POST_MOUNT_FAILURE",kind.name+"__"+site.name)
    }
    /** A fixed class/family only, never exception text, causes or stack data. */
    fun preMountKind(error:Throwable?):PreMountKind {
        return when(error?.javaClass?.name){
            "java.lang.AssertionError"->PreMountKind.ASSERTION
            "org.junit.ComparisonFailure"->PreMountKind.COMPARISON
            "androidx.compose.ui.test.ComposeTimeoutException"->PreMountKind.COMPOSE_TIMEOUT
            "androidx.compose.ui.test.junit4.android.ComposeNotIdleException"->PreMountKind.COMPOSE_NOT_IDLE
            "androidx.test.espresso.AppNotIdleException"->PreMountKind.APP_NOT_IDLE
            "java.lang.IllegalStateException"->PreMountKind.ILLEGAL_STATE
            "java.lang.IllegalArgumentException"->PreMountKind.ILLEGAL_ARGUMENT
            "java.lang.NullPointerException"->PreMountKind.NULL_POINTER
            "java.lang.SecurityException"->PreMountKind.SECURITY
            "java.lang.OutOfMemoryError"->PreMountKind.OUT_OF_MEMORY
            "java.lang.NoClassDefFoundError"->PreMountKind.NO_CLASS_DEF
            "java.lang.NoSuchMethodError"->PreMountKind.NO_SUCH_METHOD
            "java.lang.NoSuchFieldError"->PreMountKind.NO_SUCH_FIELD
            "java.lang.VerifyError"->PreMountKind.VERIFY_ERROR
            "java.lang.IllegalAccessError"->PreMountKind.ILLEGAL_ACCESS_ERROR
            "java.lang.AbstractMethodError"->PreMountKind.ABSTRACT_METHOD_ERROR
            "java.lang.IncompatibleClassChangeError"->PreMountKind.INCOMPATIBLE_CLASS_CHANGE
            "java.lang.ExceptionInInitializerError"->PreMountKind.INITIALIZER_ERROR
            "java.lang.BootstrapMethodError"->PreMountKind.BOOTSTRAP_METHOD_ERROR
            "java.lang.ClassCircularityError"->PreMountKind.CLASS_CIRCULARITY
            "java.lang.ClassFormatError"->PreMountKind.CLASS_FORMAT_ERROR
            "java.lang.UnsupportedClassVersionError"->PreMountKind.UNSUPPORTED_CLASS_VERSION
            "java.lang.UnsatisfiedLinkError"->PreMountKind.UNSATISFIED_LINK
            else->when(error){
                is ChatReadDenied->PreMountKind.CHAT_READ_DENIED
                is CancellationException->PreMountKind.CANCELLATION_FAMILY
                is LinkageError->PreMountKind.LINKAGE_OTHER
                is RuntimeException->PreMountKind.RUNTIME_FAMILY
                is Error->PreMountKind.ERROR_FAMILY
                else->PreMountKind.OTHER
            }
        }
    }
    fun recordPreMountFailure(kind:PreMountKind,boundary:PreMountBoundary){
        if(preMountBoundarySnapshot()==boundary)emit("PRE_MOUNT_FAILURE",kind.name+"__"+boundary.name)
    }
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

/** Standalone-only, public zero-argument JUnit observer. Never mutates the
 * failure or test result, never retains a Throwable or inspects its text. */
class HypouOwnedCommsPreMountListener:RunListener() {
    private var starts=0
    private var finishes=0
    private var failures=0
    private var invalid=false
    private var reported=false
    private var kind:HypouCommsCrashDiagnostic.PreMountKind?=null
    private var boundary:HypouCommsCrashDiagnostic.PreMountBoundary?=null
    private var site:HypouCommsCrashDiagnostic.AssertionSite?=null

    private fun exact(description:Description)=
        description.className=="app.hypou.comms.AndroidInboxProof" &&
        description.methodName=="lateReadCannotClearDenialAndRealtimeRecoversAfterManualRetry"
    private fun enabled()=HypouCommsCrashDiagnostic.preMountListenerEnabled()

    override fun testStarted(description:Description){
        try{
            if(!enabled())return
            if(!exact(description) || starts!=0 || finishes!=0 || reported){invalid=true;return}
            starts=1
        }catch(_:Throwable){invalid=true}
    }
    override fun testFailure(failure:Failure){
        try{
            if(!enabled())return

            if(invalid || !exact(failure.description) || starts!=1 || finishes!=0 || reported){invalid=true;return}
            val stage=HypouCommsCrashDiagnostic.preMountBoundarySnapshot()
            val currentSite=HypouCommsCrashDiagnostic.assertionSiteSnapshot()
            if((stage==null)==(currentSite==null)){invalid=true;return}
            if(failures>0 && (boundary!=stage || site!=currentSite)){invalid=true;return}
            boundary=stage;site=currentSite
            if(failures<2)failures++
            kind=if(failures==1)HypouCommsCrashDiagnostic.preMountKind(failure.exception)
                else HypouCommsCrashDiagnostic.PreMountKind.MULTIPLE
        }catch(_:Throwable){invalid=true}
    }
    override fun testFinished(description:Description){
        try{
            if(!enabled())return
            if(!exact(description) || starts!=1 || finishes!=0 || reported){invalid=true;return}
            finishes=1
        }catch(_:Throwable){invalid=true}
    }
    override fun testAssumptionFailure(failure:Failure){
        try{if(enabled())invalid=true}catch(_:Throwable){invalid=true}
    }
    override fun testIgnored(description:Description){
        try{if(enabled())invalid=true}catch(_:Throwable){invalid=true}
    }
    override fun testRunFinished(result:Result){
        try{
            if(!enabled() || reported)return
            reported=true

            if(invalid || starts!=1 || finishes!=1 ||
                result.runCount!=1 || result.ignoreCount!=0 || result.assumptionFailureCount!=0)return
            val fixed=kind ?:return
            val fixedBoundary=boundary
            val fixedSite=site
            if((fixedBoundary==null)==(fixedSite==null))return
            if(HypouCommsCrashDiagnostic.preMountBoundarySnapshot()!=fixedBoundary ||
                HypouCommsCrashDiagnostic.assertionSiteSnapshot()!=fixedSite)return
            if((failures==1 && result.failureCount==1 && fixed!=HypouCommsCrashDiagnostic.PreMountKind.MULTIPLE) ||
                (failures==2 && result.failureCount>=2 && fixed==HypouCommsCrashDiagnostic.PreMountKind.MULTIPLE)){
                if(fixedBoundary!=null)HypouCommsCrashDiagnostic.recordPreMountFailure(fixed,fixedBoundary)
                else if(fixedSite!=null)HypouCommsCrashDiagnostic.recordAssertionSiteFailure(fixed,fixedSite)
            }
        }catch(_:Throwable){/* observer cannot alter stock result */}
    }
}
