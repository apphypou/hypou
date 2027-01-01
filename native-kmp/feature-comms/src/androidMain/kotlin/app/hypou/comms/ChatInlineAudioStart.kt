package app.hypou.comms

import java.util.concurrent.atomic.AtomicBoolean

/** One-shot authorization created only by the selected message's explicit
 * inline Play tap. It cannot be transferred to a different byte owner or
 * restored after disposal, even when native preparation returns late. */
internal class ChatInlineAudioStart(private val exact:ChatPrivatePlayback){
    private val pending=AtomicBoolean(true)
    fun consume(media:ChatPrivatePlayback)=media===exact && pending.compareAndSet(true,false)
    fun retire(){pending.set(false)}
}

