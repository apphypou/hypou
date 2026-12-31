package app.hypou.comms

/**
 * Process-local mutual exclusion shared by local gallery, photo and voice adapters.
 * Dormant. Never starts a recorder, requests permission, accesses a file, or launches an activity.
 * Owner publishes one Scope per exact account/session/route lifetime and retires it synchronously.
 * Adapters must serialize operations/callbacks on main; do not transfer a permit between attempts.
 * Every acquired resource must be represented in the exact permit's cleanup callback;
 * install that callback before acquiring anything. It must be idempotent and retain its own
 * unresolved handles. A true result is evidence all exact resources are gone.
 * This is neither process-death recovery nor proof of external permission revocation.
 */
internal class ChatCaptureArbiter {
    internal enum class Kind { GALLERY, CAMERA, VOICE }
    internal class Scope internal constructor(internal val source: ChatCaptureArbiter) {
        internal var retired = false
            private set
        internal fun invalidate() { retired = true }
    }
    internal class Permit internal constructor(internal val scope: Scope, val kind: Kind)
    private enum class Phase { AVAILABLE, CLEANING, HELD }
    private class Entry(val permit: Permit, val clean: () -> Boolean, var phase: Phase = Phase.AVAILABLE)
    private var active: Entry? = null
    internal fun newScope() = Scope(this)

    @Synchronized internal fun claim(scope: Scope, kind: Kind, clean: () -> Boolean): Permit? {
        if (scope.source !== this || scope.retired || active != null) return null
        val p = Permit(scope, kind)
        active = Entry(p, clean)
        return p
    }
    @Synchronized internal fun isCurrent(p: Permit): Boolean =
        active?.let { it.permit === p && it.phase == Phase.AVAILABLE && !p.scope.retired } == true

    @Synchronized internal fun retains(p: Permit): Boolean = active?.permit === p

    /** Use for successful completion, interruption or stranded-cleanup retry with the ORIGINAL ticket.
     * True confirms disposal only: never use it as authority to publish, record or send.
     * Recheck the live exact route/account/credential separately after any callback or suspension.
     * During cleanup the ticket admits no new activity, including from reentrant platform callbacks. */
    internal fun finish(p: Permit): Boolean {
        val entry = synchronized(this) {
            val e = active ?: return false
            if (e.permit !== p || e.phase == Phase.CLEANING) return false
            e.phase = Phase.CLEANING
            e
        }
        var confirmed = false
        try {
            confirmed = entry.clean()
            return confirmed
        } finally {
            synchronized(this) {
                check(active === entry && entry.phase == Phase.CLEANING)
                if (confirmed) active = null else entry.phase = Phase.HELD
            }
        }
    }
    /** Retirement is sticky. A newly mounted scope cannot acquire while any cleanup is unconfirmed. */
    internal fun retire(scope: Scope): Boolean {
        val permit = synchronized(this) {
            if (scope.source !== this) return false
            scope.invalidate()
            active?.permit?.takeIf { it.scope === scope }
        }
        return permit == null || finish(permit)
    }
}
