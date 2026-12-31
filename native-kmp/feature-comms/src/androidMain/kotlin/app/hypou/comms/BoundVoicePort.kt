package app.hypou.comms

/**
 * One new instance per explicit press, shared by fake and platform-bound voice UI.
 * Constructing a port must not acquire a resource. Before start/request it owns
 * exact cleanup closures for every resource. finish() transfers exclusive ownership
 * of one local bounded buffer if successful, and does not send or publish anything.
 */
internal interface BoundVoicePort : VoiceButtonAttempt.Port {
    /** Only signals that the exact old operation may retry its cleanup. */
    fun onCleanupReady(retry:()->Unit) {}
    fun finish(): ByteArray
}
