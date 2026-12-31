package app.hypou.comms

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Main-thread control for a single local voice button, exercised only by synthetic ports.
 * Platform adapters are responsible for per-attempt registration keys and exact recorder identity.
 * Never route a shared Boolean launcher result to whichever attempt currently owns this object.
 * This controller does not authorize a chat write; it hands off a private byte buffer only after exact cleanup.
 */
internal class VoiceButtonAttempt(
    private val arbiter: ChatCaptureArbiter,
    private val scope: ChatCaptureArbiter.Scope,
    private val routeCurrent: () -> Boolean
) {
    enum class Phase { IDLE, PERMISSION, STARTING, RECORDING, FINALIZING, CLEANUP_HELD, RETIRED }
    enum class Notice { NONE, DENIED, INTERRUPTED, UNAVAILABLE, CLEANUP_HELD }
    private val mutableNotice = MutableStateFlow(Notice.NONE)
    val notices: StateFlow<Notice> get() = mutableNotice
    internal interface Port {
        /** Local-only, synchronous, main-thread. Install exact cleanup before acquiring resources. */
        fun granted(): Boolean
        fun request(result: (Boolean) -> Unit)
        fun start(interrupted: () -> Unit)
        fun cleanup(): Boolean
    }
    private class Attempt(val permit: ChatCaptureArbiter.Permit, val port: Port)
    private var attempt: Attempt? = null
    private var retired = false
    private val mutablePhase = MutableStateFlow(Phase.IDLE)
    val phases: StateFlow<Phase> get() = mutablePhase
    var phase: Phase
        get() = mutablePhase.value
        private set(value) { mutablePhase.value = value }

    private fun live(a: Attempt) = attempt === a && !retired && routeCurrent() && arbiter.isCurrent(a.permit)
    private fun complete(a: Attempt): Boolean {
        if (attempt !== a) return false
        // Prevent cached callbacks from being mistaken for a valid request during teardown.
        phase = Phase.CLEANUP_HELD
        val done = arbiter.finish(a.permit) || !arbiter.retains(a.permit)
        if (done && attempt === a) {
            attempt = null
            phase = if (retired) Phase.RETIRED else Phase.IDLE
            if (mutableNotice.value == Notice.CLEANUP_HELD) mutableNotice.value = Notice.NONE
        } else if (!done) mutableNotice.value = Notice.CLEANUP_HELD
        return done
    }
    private fun protect(a: Attempt, block: () -> Unit) {
        try { block() }
        catch (e: java.util.concurrent.CancellationException) {
            try { if (attempt === a) complete(a) } finally { throw e }
        }
        catch (_: Exception) {
            if (attempt === a) { mutableNotice.value = Notice.UNAVAILABLE;complete(a) }
        }
    }
    fun begin(port: Port): Boolean {
        if (retired || phase != Phase.IDLE || !routeCurrent()) return false
        val p = arbiter.claim(scope,ChatCaptureArbiter.Kind.VOICE,port::cleanup) ?: return false
        val a = Attempt(p,port); attempt = a
        phase = Phase.PERMISSION
        mutableNotice.value = Notice.NONE
        protect(a) {
            if(port is BoundVoicePort)port.onCleanupReady {
                if(attempt===a && arbiter.retains(a.permit) && !arbiter.isCurrent(a.permit))complete(a)
            }
            val granted = port.granted()
            if (!live(a)) { complete(a);return@protect }
            if (granted) start(a) else port.request { allowed ->
                if (attempt === a && phase == Phase.PERMISSION) {
                    protect(a) {
                        if (!live(a)) complete(a)
                        else if (!allowed) { mutableNotice.value = Notice.DENIED;complete(a) }
                        else start(a)
                    }
                }
            }
        }
        return true // user gesture was handled; inspect phase for outcome, never as proof of recording
    }
    private fun start(a: Attempt) {
        if (attempt !== a || phase != Phase.PERMISSION) return
        if (!live(a)) { complete(a); return }
        phase = Phase.STARTING
        a.port.start {
            if (attempt === a && (phase == Phase.STARTING || phase == Phase.RECORDING)) {
                mutableNotice.value = Notice.INTERRUPTED
                complete(a)
            }
        }
        // Synchronous interruption may already have closed or replaced this attempt.
        if (attempt === a && phase == Phase.STARTING) {
            if (live(a)) phase = Phase.RECORDING else complete(a)
        }
    }
    /** Finishes only the exact active attempt, and returns bytes only after cleanup is confirmed.
     * This is still a LOCAL draft, never an upload or authorization to send. */
    fun finishRecording(): ByteArray? {
        val a = attempt ?: return null
        if (phase != Phase.RECORDING) return null
        val p = a.port as? BoundVoicePort ?: return null
        phase = Phase.FINALIZING
        var owned: ByteArray? = null
        try {
            // Even an exception/cancellation from the route comparator must
            // retire the exact recorder before this gesture returns.
            if (!live(a)) return null
            owned = p.finish()
            val candidate = owned
            val publishable = attempt === a && phase == Phase.FINALIZING &&
                live(a) && candidate.size in 1..(10*1024*1024)
            val cleaned = if (attempt === a) complete(a) else false
            if (!publishable || !cleaned || retired || phase != Phase.IDLE || !routeCurrent()) return null
            owned = null
            return candidate
        } catch (e: java.util.concurrent.CancellationException) {
            try { if (attempt === a && phase == Phase.FINALIZING) complete(a) }
            finally { throw e }
          }
          catch (_: Exception) { return null }
          finally {
              owned?.fill(0)
              if (attempt === a && phase == Phase.FINALIZING) complete(a)
          }
    }
    fun stop(): Boolean = attempt?.let(::complete) ?: true
    fun retire(): Boolean {
        retired = true
        // The owner retires shared route scope separately. Disposing JUST this button
        // must never cancel a gallery/camera claim that happens to use that same scope.
        val done = stop()
        if (done) phase = Phase.RETIRED
        return done
    }
}
