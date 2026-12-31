package app.hypou.nativepreview

import app.hypou.shared.Tab

internal sealed interface NavCount {
    data class Known(val count: Long) : NavCount
    data object Unavailable : NavCount
}

internal enum class NavPresentation { BAR, RAIL, HIDDEN_FOR_IME, HIDDEN_FOR_CHILD }

/** Actual available layout bounds, not device model/orientation. Compact-height windows stay
 * on the bar; while editing there, leave the bottom edge to the keyboard. */
internal fun navPresentation(widthDp:Float,heightDp:Float,imeVisible:Boolean,focusedChild:Boolean=false):NavPresentation = when {
    // A focused full-screen child also hides an expanded rail: tab switching
    // cannot bypass its existing local Back / unsaved-form review.
    focusedChild -> NavPresentation.HIDDEN_FOR_CHILD
    widthDp >= 600f && heightDp >= 480f -> NavPresentation.RAIL
    imeVisible -> NavPresentation.HIDDEN_FOR_IME
    else -> NavPresentation.BAR
}

internal data class NavBadge(val visible:String?,val spoken:String?)

/** The icon slot of native Material navigation items deliberately suppresses semantics when
 * labels are present. Put the actual badge status on the selectable destination itself. */
internal fun navBadge(tab:Tab,count:NavCount?):NavBadge {
    if(tab!=Tab.CHAT && tab!=Tab.TRADES || count==null) return NavBadge(null,null)
    val value=(count as? NavCount.Known)?.count
    val chat=tab==Tab.CHAT
    if(value==null || value<0) return NavBadge("!",if(chat) "Contagem de mensagens indisponível" else "Contagem de trocas indisponível")
    val message=if(chat) {
        when(value) { 0L->"Nenhuma mensagem não lida"; 1L->"1 mensagem não lida"; else->"$value mensagens não lidas" }
    } else {
        when(value) { 0L->"Nenhuma troca pendente"; 1L->"1 troca pendente"; else->"$value trocas pendentes" }
    }
    return NavBadge(when { value==0L->null; value>99->"99+"; else->value.toString() },message)
}
