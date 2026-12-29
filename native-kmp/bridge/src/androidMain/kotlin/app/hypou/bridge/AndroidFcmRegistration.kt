package app.hypou.bridge

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Operator-supplied staging identifiers only. API key is Firebase's public client config,
 * never the service account or an access token. Do not print this object. */
class AndroidFcmStaging private constructor(
    val origin:String,val projectId:String,val senderId:String,val applicationId:String,
    internal val clientApiKey:String
) {
    override fun toString()="AndroidFcmStaging(redacted)"
    companion object {
        fun verified(debug:Boolean,staging:Boolean,sdk:Boolean,optIn:Boolean,
                     packageName:String,origin:String,expectedOrigin:String,
                     projectId:String,expectedProjectId:String,senderId:String,
                     applicationId:String,expectedApplicationId:String,publicClientKey:String):AndroidFcmStaging? {
            if(!debug || !staging || !sdk || !optIn || packageName!="app.hypou.nativepreview")return null
            if(origin!=expectedOrigin || !Regex("https://[a-z0-9]+(?:[.-][a-z0-9]+)+").matches(origin))return null
            if(projectId!=expectedProjectId || !Regex("[a-z][a-z0-9-]{4,28}[a-z0-9]").matches(projectId))return null
            if(!Regex("[0-9]{5,20}").matches(senderId) || applicationId!=expectedApplicationId ||
                !Regex("1:${senderId}:android:[a-f0-9]{8,64}").matches(applicationId))return null
            if(!Regex("AIza[A-Za-z0-9_-]{30,60}").matches(publicClientKey))return null
            return AndroidFcmStaging(origin,projectId,senderId,applicationId,publicClientKey)
        }
    }
}
/** FirebaseMessaging uses the process-wide default FirebaseApp, not an account-local instance.
 * All controller instances must serialize token operations plus their account backend receipt.
 * AccountService never acquires this lock: it retains its own one-way owner/session mutex. */
internal object ProcessFcmOperations {
    val mutex=Mutex()
}
/** Google Task cancellation does not cancel an already submitted SDK request. Keep the process
 * gate held until the real completion listener settles, even when the UI job is canceled.
 * A task that never settles deliberately blocks new token operations; do not time out and
 * let a late old delete mutate a replacement owner's token. */
internal suspend fun <T> awaitFcmTaskSettlement(observe:((Result<T>)->Unit)->Unit):T {
    val result=withContext(NonCancellable) {
        suspendCoroutine<Result<T>> { continuation ->
            val delivered=AtomicBoolean(false)
            observe { completion ->
                if(delivered.compareAndSet(false,true))continuation.resume(completion)
            }
        }
    }
    currentCoroutineContext().ensureActive()
    return result.getOrThrow()
}
internal interface FcmTokenPort {
    suspend fun retrieve(requireCurrent:suspend ()->Unit):String
    suspend fun delete(requireCurrent:suspend ()->Unit):Boolean
}
internal interface PushRegistrationPort {
    suspend fun register(owner:String,token:String)
    suspend fun revoke(owner:String)
}
enum class FcmRegistrationStage { IDLE, WORKING, REGISTERED, BACKEND_REVOKED, REVOKED, UNCONFIRMED }
/** A provider token is never exposed to UI, persisted by this controller, or emitted in errors.
 * REGISTERED means exact backend RPC confirmed, not notification delivery or tap routing. */
class AndroidFcmRegistration internal constructor(
    private val owner:String,private val permitted:()->Boolean,
    private val notificationsAllowed:()->Boolean,private val requireOwner:suspend ()->Unit,
    private val provider:FcmTokenPort,private val backend:PushRegistrationPort
) {
    private var epoch=0L
    private var closed=false
    private var working=false
    private val operations=ProcessFcmOperations.mutex
    private val display=MutableStateFlow(FcmRegistrationStage.IDLE)
    val stage=display.asStateFlow()
    class ConsentAttempt internal constructor(internal val controller:AndroidFcmRegistration,internal val generation:Long){
        internal var consumed=false
    }
    /** Must be called only for a user tap in the authenticated owner-scoped staging UI,
     * before launching the real notification permission prompt. */
    fun consentAttempt():ConsentAttempt? =
        if(closed || !permitted() || working) null else ConsentAttempt(this,epoch)
    private fun current(stamp:Long)=!closed && permitted() && epoch==stamp
    private suspend fun verify(stamp:Long,notifications:Boolean) {
        if(!current(stamp) || notifications && !notificationsAllowed())throw CancellationException()
        requireOwner()
        if(!current(stamp) || notifications && !notificationsAllowed())throw CancellationException()
    }
    /** Called for the specific explicit consent attempt when OS permission is now granted.
     * Token acquisition must never start on a stale permission result or in the background. */
    suspend fun enable(attempt:ConsentAttempt) {
        if(attempt.controller!==this || attempt.consumed)return
        attempt.consumed=true
        if(!current(attempt.generation) || working || !notificationsAllowed())return
        val stamp=++epoch;working=true;display.value=FcmRegistrationStage.WORKING
        try {
            operations.withLock {
                verify(stamp,true)
                val token=provider.retrieve { verify(stamp,true) }
                verify(stamp,true)
                backend.register(owner,token)
                verify(stamp,true)
                display.value=FcmRegistrationStage.REGISTERED
            }
        }catch(e:CancellationException){if(current(stamp))display.value=FcmRegistrationStage.UNCONFIRMED;throw e}
        catch(_:Exception){if(current(stamp))display.value=FcmRegistrationStage.UNCONFIRMED}
        finally{if(epoch==stamp)working=false}
    }
    /** Explicit disable: invalidate pending opt-in before suspension, serialize after any in-flight
     * registration, keep AccountService's owner journal cleanup authoritative. Once backend revoke
     * is acknowledged, request SDK token deletion. No automatic re-enable or retries. */
    suspend fun disable() {
        if(closed || !permitted())return
        val stamp=++epoch;working=true;display.value=FcmRegistrationStage.WORKING
        try {
            operations.withLock {
                verify(stamp,false)
                backend.revoke(owner)
                verify(stamp,false)
                val sdkRevoked=provider.delete { verify(stamp,false) }
                verify(stamp,false)
                display.value=if(sdkRevoked)FcmRegistrationStage.REVOKED else FcmRegistrationStage.BACKEND_REVOKED
            }
        }catch(e:CancellationException){if(current(stamp))display.value=FcmRegistrationStage.UNCONFIRMED;throw e}
        catch(_:Exception){if(current(stamp))display.value=FcmRegistrationStage.UNCONFIRMED}
        finally{if(epoch==stamp)working=false}
    }
    /** Local lifecycle fence; AccountService owns atomic journal revocation on logout/switch.
     * If token acquisition is already in progress, its late result must not bind a new owner. */
    fun background(){epoch++;working=false;display.value=FcmRegistrationStage.IDLE}
    fun close(){closed=true;background()}
}
