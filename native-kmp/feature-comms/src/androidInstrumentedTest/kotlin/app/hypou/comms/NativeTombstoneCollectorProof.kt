package app.hypou.comms

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.Instrumentation
import android.os.Build
import android.os.Bundle
import android.os.Process
import androidx.test.platform.app.InstrumentationRegistry
import java.nio.ByteBuffer
import org.junit.Test

/** Test APK only. Existing legacy9 and its assertions are never altered.
 * No external UID or permission. Raw OS metadata stays inside this process. */
internal object NativeTombstoneBinding {
    const val PACKAGE="app.hypou.comms.kmp.test"
    const val COLLECTOR="app.hypou.comms.NativeTombstoneCollectorProof#collectExactPriorNativeCrash"
    private const val LEGACY9="app.hypou.comms.AndroidNewHypeProof#atomicOpeningPermitStopsConnectionAndBodyDispatchWhenRouteRetiresOnIo,app.hypou.comms.AndroidNewHypeProof#backDuringHeldMembershipCannotDispatchMarker,app.hypou.comms.AndroidNewHypeProof#classifierRequiresExplicitNullsAndAcceptedStatus,app.hypou.comms.AndroidNewHypeProof#directHostRouteDoesNotMarkOpeningWithoutKnownHypeTap,app.hypou.comms.AndroidNewHypeProof#failedReadReceiptDoesNotMarkOrImplicitlyRetryOpening,app.hypou.comms.AndroidNewHypeProof#membershipFreshAcceptedAndExactPersonalReceiptGateOneWrite,app.hypou.comms.AndroidNewHypeProof#newHypeMovesToOrdinaryInboxOnlyAfterExplicitTapAndConfirmedOpening,app.hypou.comms.AndroidNewHypeProof#replacementOwnerCannotWriteAfterPriorMembershipRead,app.hypou.comms.AndroidNewHypeProof#retiredRouteCallbackAfterEitherFreshReadCannotDispatchWrite"
    private const val MAGIC=0x48593231
    private const val SIZE=36
    private const val WINDOW=180_000L
    private fun nonce(s:String?):ByteArray? {
        if(s==null || !Regex("[0-9a-f]{32}").matches(s))return null
        return ByteArray(16){i->s.substring(i*2,i*2+2).toInt(16).toByte()}
    }
    private fun admitted(i:Instrumentation):Boolean =
        Build.VERSION.SDK_INT==35 && Build.HARDWARE in setOf("ranchu","goldfish") &&
            i.context.packageName==PACKAGE && i.targetContext.packageName==PACKAGE
    private fun summary(n:ByteArray,pid:Int,uid:Int,ready:Long):ByteArray? {
        if(n.size!=16 || pid<=0 || uid !in 10000..19999 || ready<=0)return null
        return ByteBuffer.allocate(SIZE).putInt(MAGIC).put(n).putLong(ready).putInt(pid).putInt(uid).array()
    }
    private fun ready(raw:ByteArray?,expected:ByteArray,pid:Int,uid:Int):Long? {
        if(raw==null || raw.size!=SIZE || expected.size!=16)return null
        val b=ByteBuffer.wrap(raw);if(b.int!=MAGIC)return null
        val n=ByteArray(16)
        try{
            b.get(n);if(!n.contentEquals(expected))return null
            val ready=b.long
            return ready.takeIf{it>0 && b.int==pid && b.int==uid && !b.hasRemaining()}
        }finally{n.fill(0)}
    }
    private fun matches(reportedPid:Int,realUid:Int,packageUid:Int,definingUid:Int,name:String?,reason:Int,
        exit:Long,summary:ByteArray?,pid:Int,uid:Int,expected:ByteArray,now:Long):Boolean {
        if(pid<=0 || uid !in 10000..19999 || reportedPid!=pid || realUid!=uid || packageUid!=uid ||
            definingUid!=uid || name!=PACKAGE || reason!=ApplicationExitInfo.REASON_CRASH_NATIVE)return false
        val start=ready(summary,expected,pid,uid) ?:return false
        return now>start && now-start<=WINDOW && exit>start && exit<=now
    }

    /** Called only inside the already exact runner onCreate; optional failure
     * cannot alter stock phase observations or runner behavior. */
    fun markIfExact(i:Instrumentation,args:Bundle?) {
        try {
            val a=args ?:return
            if(!admitted(i) || a.getString("class")!=LEGACY9 ||
                a.getString("hypouOwnedCommsExitDiagnostic")!="1" ||
                a.getString("hypouNativeTombstoneNonce")!=a.getString("hypouOwnedCommsDiagnostic"))return
            val n=nonce(a.getString("hypouNativeTombstoneNonce")) ?:return
            try {
                val state=summary(n,Process.myPid(),Process.myUid(),System.currentTimeMillis()) ?:return
                // Binder parcels copy the bounded fixed summary in this synchronous call.
                try {i.targetContext.getSystemService(ActivityManager::class.java)?.setProcessStateSummary(state)}
                finally {state.fill(0)}
            } finally {n.fill(0)}
        }catch(_:Throwable){/* optional evidence held; never log raw details */}
    }
    private fun decimal(s:String?):Int?=s?.takeIf{Regex("[1-9][0-9]{0,8}").matches(it)}?.toIntOrNull()

    fun collect(i:Instrumentation,args:Bundle):String {
        if(!admitted(i) || args.getString("class")!=COLLECTOR || args.getString("hypouNativeCollector")!="1" ||
            args.getString("hypouOwnedCommsDiagnostic")!=null || args.getString("hypouNativeTombstoneNonce")!=null)return "HELD"
        val pid=decimal(args.getString("hypouNativeOldPid")) ?:return "HELD"
        val uid=decimal(args.getString("hypouNativeOldUid")) ?:return "HELD"
        val expected=nonce(args.getString("hypouNativeCollectorNonce")) ?:return "HELD"
        try {
            if(pid==Process.myPid() || uid!=Process.myUid() || uid !in 10000..19999 ||
                !NativeTombstoneProjectionModel.exact() || !model())return "HELD"
            val am=i.targetContext.getSystemService(ActivityManager::class.java) ?:return "HELD"
            repeat(2){attempt->
                val records=am.getHistoricalProcessExitReasons(PACKAGE,pid,4)
                if(records.size!=1)return "HELD"
                val r=records.single()
                val state=r.processStateSummary
                try{
                    fun bound()=matches(r.pid,r.realUid,r.packageUid,r.definingUid,r.processName,r.reason,
                        r.timestamp,state,pid,uid,expected,System.currentTimeMillis())
                    if(!bound())return "HELD"
                    val stream=r.traceInputStream
                    if(stream!=null) {
                        val start=ready(state,expected,pid,uid) ?:return stream.use{"HELD"}
                        val category=stream.use{NativeTombstoneProjection.project(it,pid,uid,start,r.timestamp)} ?:return "HELD"
                        // Recheck the same immutable selected record/window after close;
                        // the OS may recycle its circular buffer, so null remains HOLD.
                        return if(bound())category.fixed()+":"+category.abortFamily.name else "HELD"
                    }
                }finally{state?.fill(0)}
                if(attempt==0)Thread.sleep(250)
            }
            return "HELD"
        }finally{expected.fill(0)}
    }
    /** Synthetic identity denial checks, no Android history calls. */
    private fun model():Boolean {
        val n=ByteArray(16){it.toByte()};val p=462;val u=10462;val t=1_000_000L
        val s=checkNotNull(summary(n,p,u,t));val reason=ApplicationExitInfo.REASON_CRASH_NATIVE
        fun checkRow(rp:Int=p,ru:Int=u,pu:Int=u,du:Int=u,name:String?=PACKAGE,why:Int=reason,
            exit:Long=t+1,raw:ByteArray?=s,w:ByteArray=n,now:Long=t+2)=
            matches(rp,ru,pu,du,name,why,exit,raw,p,u,w,now)
        check(checkRow())
        check(!checkRow(rp=p+1) && !checkRow(ru=u+1) && !checkRow(pu=u+1) && !checkRow(du=u+1))
        check(!checkRow(name="other") && !checkRow(why=ApplicationExitInfo.REASON_CRASH) && !checkRow(raw=null))
        check(!checkRow(w=ByteArray(16)) && !checkRow(exit=t) && !checkRow(exit=t+3) && !checkRow(now=t+180001))
        check(!checkRow(raw=s.copyOf(s.size-1)) && !checkRow(raw=s.copyOf().also{it[0]=0}))
        return true
    }
}

class NativeTombstoneCollectorProof {
    @Test fun collectExactPriorNativeCrash(){
        val i=InstrumentationRegistry.getInstrumentation()
        val fixed=try {NativeTombstoneBinding.collect(i,InstrumentationRegistry.getArguments())}
            catch(_:Throwable){"HELD"}
        // Sole output is a fixed enumerated category, or HELD. Never print
        // Throwable, path, PID, UID, nonce, trace bytes, stack or OS message.
        val receipt=if(fixed=="HELD" || Regex("(SEGV|ABRT|BUS|ILL|FPE):(MAPERR|ACCERR|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE):(JNI_DETECTED|CHECK_FAILED|UNKNOWN_HELD)").matches(fixed))fixed else "HELD"
        i.sendStatus(71,Bundle().apply{putString("hypouNativeProjection",receipt)})
    }
}
