package app.hypou.comms

/** Exact one-shot registration, with no platform invocation during construction. */
internal interface BoundVoicePermissionRegistration {
    fun launch()
    fun unregister()
}
internal fun interface BoundVoicePermissionRegistry {
    fun register(callback:(Boolean)->Unit):BoundVoicePermissionRegistration
}

/**
 * Main-thread operation-local permission lifecycle. Unregister is not proof
 * that a launched permission request ended. Keep its registration and the
 * enclosing arbiter reservation until its own exact result is observed.
 * Unknown launch failure also stays pending; no guessed completion.
 */
internal class BoundVoicePermissionExchange(
    private val registry:BoundVoicePermissionRegistry,
    private val cleanupMayRetry:()->Unit
){
    private var registration:BoundVoicePermissionRegistration?=null
    private var registrationUnknown=false
    private var requested=false
    private var active=true
    private var ready=false
    private var premature=false
    private var launched=false
    private var returned=false

    fun request(result:(Boolean)->Unit) {
        check(active && !requested)
        requested=true;registrationUnknown=true
        val exact=registry.register{answer->
            if(!ready){premature=true}
            else if(launched && !returned){
                returned=true
                if(active)result(answer) else cleanupMayRetry()
            }
        }
        registration=exact;registrationUnknown=false;ready=true
        // A result delivered during register preceded this exact launch and
        // cannot grant permission. Decline without launching.
        if(premature){if(active)result(false);return}
        check(active)
        launched=true
        exact.launch()
    }

    fun cleanup():Boolean {
        active=false
        if(registrationUnknown || launched && !returned)return false
        val exact=registration ?:return true
        exact.unregister()
        registration=null;return true
    }
}
