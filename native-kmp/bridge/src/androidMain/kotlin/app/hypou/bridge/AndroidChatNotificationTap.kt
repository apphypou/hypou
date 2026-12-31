package app.hypou.bridge

/**
 * Dormant, process-local default-action tap policy. No receiver, SDK, permission, network or
 * navigation code. An Android host must supply ONE instance per exact authenticated route and
 * serialize calls on its owning (UI) thread. Retire it on route/account/foreground loss.
 * No instance, receipt, permit or callback is restored across processes.
 */
internal class AndroidChatNotificationTap(
    private val owner: String,
    private val scope: Any, // fresh identity for tenant, member, session and route generation
    private val isCurrentForeground: () -> Boolean,
    private val elapsedMs: () -> Long,
    private val replay: ProcessReplay = ProcessReplay.shared,
    private val stagingOptIn: Boolean = false,
) {
    enum class Action { DEFAULT_TAP, FOREGROUND_DELIVERY, DISMISS, OTHER }
    enum class Kind(val wire: String) { MESSAGE("message"), MISSED_CALL("missed_call"), CALL("call") }

    // Values are not authoritative; no URL, action argument, UI text or claimed owner is accepted.
    class Hint(val type: String?, val delivery: String?, val thread: String?)
    // Must come from an INDEPENDENT, trusted recipient+delivery source (not a push or Intent).
    // No such provider is installed. A membership read alone is NOT a delivery binding.
    class TrustedDelivery(
        val scope: Any, val owner: String, val delivery: String, val thread: String, val kind: Kind,
        val validUntilElapsedMs: Long,
    )
    class Permit internal constructor(val thread: String)
    // The reader must authorize this exact membership under the already captured member/route.
    class Membership(val permit: Permit, val scope: Any, val owner: String, val thread: String, val allowed: Boolean)
    private class Pending(val permit: Permit, val deadline: Long)

    private val owningThread = Thread.currentThread()
    private var pending: Pending? = null
    private var retired = false
    private var lastClock = -1L

    private fun clock(): Long? {
        val now = elapsedMs()
        if (now < 0L || now < lastClock) { retire(); return null }
        lastClock = now
        return now
    }

    private fun ready(): Boolean {
        check(Thread.currentThread() === owningThread)
        if (!stagingOptIn || retired) return false
        if (!isCurrentForeground()) { retire(); return false }
        return true
    }

    fun retire() {
        check(Thread.currentThread() === owningThread)
        retired = true
        pending = null
    }

    /** At most one outstanding read; there is NO automatic retry, queuing, login return or send. */
    fun begin(action: Action, hint: Hint, proof: TrustedDelivery?): Permit? {
        if (!ready() || action != Action.DEFAULT_TAP || proof == null) return null
        if (proof.scope !== scope || proof.owner != owner || !uuid(owner) ||
            !uuid(proof.delivery) || !uuid(proof.thread) || hint.type != proof.kind.wire ||
            hint.thread != proof.thread || hint.delivery != proof.delivery) return null
        val now = clock() ?: return null
        if (pending?.let { now >= it.deadline } == true) pending = null
        if (pending != null ||
            proof.validUntilElapsedMs <= now || proof.validUntilElapsedMs - now > MAX_LIFETIME_MS) return null
        val permit = Permit(proof.thread)
        if (!replay.consume(proof.delivery)) return null
        pending = Pending(permit, proof.validUntilElapsedMs)
        return permit
    }

    /** Must be called by the owning UI thread; commit callback must be immediate and synchronous. */
    fun finish(permit: Permit, membership: Membership?, showThreadPreview: (String) -> Unit): Boolean {
        if (!ready()) return false
        val p = pending ?: return false
        if (p.permit !== permit) return false // stale callback must not consume a newer permit
        pending = null // one-shot even on no result, exception in navigation or expiry
        val now = clock() ?: return false
        if (now >= p.deadline || membership == null || !membership.allowed ||
            membership.permit !== permit || membership.scope !== scope || membership.owner != owner || membership.thread != permit.thread) return false
        if (!ready()) return false
        showThreadPreview(permit.thread)
        return true
    }

    /**
     * One instance for the app process, NOT an account/route/activity instance.
     * A delivery UUID is globally one-use even if a trusted source rebinds it to
     * another owner, route, or app session in the same process. The fixed domain
     * and SHA-256 digest prevent retaining raw delivery metadata.
     * No persistence, raw IDs or eviction; capacity exhaustion fails closed.
     */
    class ProcessReplay {
        companion object {
            // First access only from the authenticated host/UI actor; process-wide by default.
            val shared: ProcessReplay by lazy { ProcessReplay() }
        }
        private val owningThread = Thread.currentThread()
        private val digests = mutableSetOf<String>()
        internal fun consume(delivery: String): Boolean {
            check(Thread.currentThread() === owningThread)
            if (!uuid(delivery) || digests.size >= 1024) return false
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(("hypou.android.notification.delivery.v1:" + delivery).toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            return digests.add(digest)
        }
    }

    // The same object must survive all activity/route/session replacements in-process.
    // Merely reproducing the proof's scope identifier is not enough.
    companion object {
        private const val MAX_LIFETIME_MS = 120_000L // staging policy, NOT a protocol guarantee
        private val ID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        private fun uuid(value: String) = value.length == 36 && ID.matches(value) &&
            value != "00000000-0000-0000-0000-000000000000"
    }
}
