package app.hypou.account

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.concurrent.atomic.AtomicBoolean

/** Only Android's actual admitted HOME composition can issue this binding.
 * Main visibility can inspect UI state; the IO permit sees an atomic ticket only. */
class AndroidProfileAvatarHome internal constructor(val owner:String,val displayName:String,
    val stillVisible:()->Boolean,val ioCurrent:()->Boolean)

/** No change to the existing AccountScreen signature or its default/demo behavior. */
val LocalAndroidProfileAvatar=staticCompositionLocalOf<(@Composable (AndroidProfileAvatarHome)->Unit)?>{null}

internal class ProfileAvatarHomeFence {
    internal class Ticket {
        private val live=AtomicBoolean(true)
        fun current()=live.get()
        fun retire(){live.set(false)}
    }
    // All mint/retire operations are confined to the same Account Main UI.
    // Only Ticket.current crosses into image IO.
    private var active:Ticket?=null
    fun capture():Ticket{
        retire()
        return Ticket().also{active=it}
    }
    fun retire(){active?.retire();active=null}
}
