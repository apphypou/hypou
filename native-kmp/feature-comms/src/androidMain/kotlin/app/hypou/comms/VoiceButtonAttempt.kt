package app.hypou.comms

/** Dormant main-thread control for a single local voice button, exercised only by synthetic ports.
 * Platform adapters are responsible for per-attempt registration keys and exact recorder identity.
 * Never route a shared Boolean launcher result to whichever attempt currently owns this object.
 * This controller does not collect audio, deliver bytes, authorize a chat write, or perform I/O.
 */
internal class VoiceButtonAttempt(
    private val arbiter: ChatCaptureArbiter,
    private val scope: ChatCaptureArbiter.Scope,
    private val routeCurrent: () -> Boolean
) {
    enum class Phase { IDLE, PERMISSION, STARTING, RECORDING, CLEANUP_HELD, RETIRED }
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
    var phase = Phase.IDLE
        private set

    private fun live(a: Attempt) = attempt === a && !retired && routeCurrent() && arbiter.isCurrent(a.permit)
    private fun complete(a: Attempt): Boolean {
        if (attempt !== a) return false
        // Prevent cached callbacks from being mistaken for a valid request during teardown.
        phase = Phase.CLEANUP_HELD
        val done = arbiter.finish(a.permit) || !arbiter.retains(a.permit)
        if (done && attempt === a) {
            attempt = null
            phase = if (retired) Phase.RETIRED else Phase.IDLE
        }
        return done
    }
    private fun protect(a: Attempt, block: () -> Unit) {
        try { block() }
        catch (e: java.util.concurrent.CancellationException) {
            try { if (attempt === a) complete(a) } finally { throw e }
        }
        catch (_: Exception) {
            if (attempt === a) complete(a)
        }
    }
    fun begin(port: Port): Boolean {
        if (retired || phase != Phase.IDLE || !routeCurrent()) return false
        val p = arbiter.claim(scope,ChatCaptureArbiter.Kind.VOICE,port::cleanup) ?: return false
        val a = Attempt(p,port); attempt = a
        phase = Phase.PERMISSION
        protect(a) {
            val granted = port.granted()
            if (!live(a)) { complete(a);return@protect }
            if (granted) start(a) else port.request { allowed ->
                if (attempt === a && phase == Phase.PERMISSION) {
                    protect(a) {
                        if (!live(a) || !allowed) complete(a) else start(a)
                    }
                }
            }
        }
        return true // user gesture was handled; inspect phase for outcome, never as proof of recording
    }
    private fun start(a: Attempt) {
        if (phase != Phase.PERMISSION || !live(a)) return
        phase = Phase.STARTING
        a.port.start {
            if (attempt === a && (phase == Phase.STARTING || phase == Phase.RECORDING)) complete(a)
        }
        // Synchronous interruption may already have closed or replaced this attempt.
        if (attempt === a && phase == Phase.STARTING) {
            if (live(a)) phase = Phase.RECORDING else complete(a)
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
