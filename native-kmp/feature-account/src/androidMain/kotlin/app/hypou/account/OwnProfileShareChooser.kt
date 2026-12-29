package app.hypou.account

import android.content.Intent
import androidx.compose.runtime.staticCompositionLocalOf

/** UI-main-thread-only route epoch; lifecycle pause/remount retires an old tap
 * even if the same activity/account becomes resumed before the read returns. */
internal class OwnProfileShareRoute {
    private var epoch=0L
    fun ticket():Long=epoch
    fun retire(){epoch++}
    fun accepts(ticket:Long)=ticket==epoch
}

/** Tests provide a synthetic receiver; the production caller may only open the
 * OS chooser after current-service public-row evidence and explicit tap. */
internal val LocalOwnProfileShareLauncher=staticCompositionLocalOf<((Intent)->Unit)?>{null}
internal fun ownProfileShareChooser(share:OwnPublicProfileShare):Intent {
    val send=Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT,share.title)
        .putExtra(Intent.EXTRA_TEXT,share.text+"\n"+share.url)
    return Intent.createChooser(send,"Compartilhar meu perfil")
}
