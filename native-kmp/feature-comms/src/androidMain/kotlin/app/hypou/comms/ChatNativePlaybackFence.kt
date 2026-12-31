package app.hypou.comms

/** Exact process-native playback ownership. A failed MediaPlayer release is
 * not success and may still leave already-buffered private audio/video. Keep
 * the old exact cleanup closure; deny a replacement until it confirms stop/
 * release. Actual player operations are Main-thread owned by their caller.
 * The fence never starts playback, reads bytes or performs network I/O. */
internal class ChatNativePlaybackFence {
    internal class Token
    private enum class Phase { ACTIVE, CLEANING, HELD }
    private class Entry(val token:Token,val cleanup:()->Boolean,var phase:Phase=Phase.ACTIVE)
    private var entry:Entry?=null
    @Synchronized fun available()=entry==null
    @Synchronized fun claim(cleanup:()->Boolean):Token? {
        if(entry!=null)return null
        val token=Token();entry=Entry(token,cleanup);return token
    }
    fun finish(token:Token):Boolean {
        val held=synchronized(this){
            val e=entry ?:return false
            if(e.token!==token || e.phase==Phase.CLEANING)return false
            e.phase=Phase.CLEANING;e
        }
        var confirmed=false
        try{
            confirmed=held.cleanup();return confirmed
        }finally{
            synchronized(this){
                check(entry===held && held.phase==Phase.CLEANING)
                if(confirmed)entry=null else held.phase=Phase.HELD
            }
        }
    }
    /** Explicit next user action may retry only the held exact old resource;
     * never stop a different currently active player. */
    fun retryHeld():Boolean {
        val old=synchronized(this){entry?.takeIf{it.phase==Phase.HELD}?.token}
        return if(old==null)available() else finish(old)
    }
}
internal object ChatNativePlaybackProcess {
    val fence=ChatNativePlaybackFence()
}
