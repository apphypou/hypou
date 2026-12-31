package app.hypou.comms

/** Legacy screen semantics only. The public gateway still throws ChatReadDenied.
 * This is not a typed HTTP-authority result and must not be used for durable
 * text, which has a distinct exact-current gateway result. */
internal sealed interface LegacyScreenMessageOutcome {
    data class Allowed(val messages:List<CommsMessage>):LegacyScreenMessageOutcome
    data object Denied:LegacyScreenMessageOutcome
}

/** Classify exactly the existing legacy denial at the suspend call boundary.
 * Do not transform cancellation, other exceptions or errors; no retry or
 * authorization decision is made here. */
internal suspend fun legacyScreenMessageRead(
    service:CommsGateway,thread:String,before:ChatPageKey?
):LegacyScreenMessageOutcome =
    try { LegacyScreenMessageOutcome.Allowed(service.messages(thread,before)) }
    catch(_:ChatReadDenied){ LegacyScreenMessageOutcome.Denied }
