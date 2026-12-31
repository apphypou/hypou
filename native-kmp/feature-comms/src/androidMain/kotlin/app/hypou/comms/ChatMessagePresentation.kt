package app.hypou.comms

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Presentation only for already-confirmed timeline messages. Never creates a message, looks up
 * another participant, or interprets an unconfirmed outgoing attempt as sent/delivered. */
internal enum class ChatBubbleSide { OWN, PEER, SYSTEM }
internal data class ChatBubblePresentation(val side:ChatBubbleSide,val caption:String,
                                         val clock:String?,val receipt:String?)
private val chatPresentationUUID=Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
private val chatPresentationStamp=Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}[Tt ][0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,9})?([Zz]|[+-][0-9]{2}:[0-9]{2})")

@OptIn(ExperimentalTime::class)
private fun chatPresentationInstant(raw:String?):Instant? {
    if(raw==null || !chatPresentationStamp.matches(raw))return null
    return runCatching{Instant.parse(raw.replaceRange(10,11,"T").let{if(it.endsWith('z'))it.dropLast(1)+"Z" else it})}.getOrNull()
}

@OptIn(ExperimentalTime::class)
internal fun chatBubblePresentation(message:CommsMessage,owner:String,zone:TimeZone):ChatBubblePresentation {
    val caption=message.caption()
    // System rows use the existing caption, never a spokesperson or delivery state.
    if(message.kind=="system")return ChatBubblePresentation(ChatBubbleSide.SYSTEM,caption,null,null)
    val mine=chatPresentationUUID.matches(owner) && message.sender.equals(owner,true)
    val created=chatPresentationInstant(message.stamp)
    val clock=created?.let{instant->
        runCatching{
            SimpleDateFormat("HH:mm",Locale("pt","BR")).apply{timeZone=zone}
                .format(Date(instant.toEpochMilliseconds()))
        }.getOrNull()
    }
    // Only the canonical timeline row can attest sent; no 'Entregue' field exists.
    // Require a real, non-contradictory read timestamp rather than treating any non-null string as read.
    val read=chatPresentationInstant(message.readAt)
    val ownReceipt=if(mine && chatPresentationUUID.matches(message.id) && chatPresentationUUID.matches(message.thread)){
        if(created!=null && read!=null && read>=created) "Lida"
        else if(!message.deleted && message.kind in setOf("text","image","audio","video"))"Enviada"
        else null
    }else null
    return ChatBubblePresentation(if(mine)ChatBubbleSide.OWN else ChatBubbleSide.PEER,caption,clock,ownReceipt)
}

/** One bubble, one existing LazyColumn item. No headers/extra list indices or new read effects.
 * Existing caller-owned media/delete controls remain the only actions. */
@Composable internal fun ChatMessageBubble(message:CommsMessage,owner:String,
    zone:TimeZone=TimeZone.getDefault(),actions:@Composable ()->Unit={}) {
    val presentation=remember(message,owner,zone.id){chatBubblePresentation(message,owner,zone)}
    val side=presentation.side
    val arrangement=when(side){
        ChatBubbleSide.OWN->Arrangement.End
        ChatBubbleSide.PEER->Arrangement.Start
        ChatBubbleSide.SYSTEM->Arrangement.Center
    }
    val alignment=when(side){
        ChatBubbleSide.OWN->Alignment.CenterEnd
        ChatBubbleSide.PEER->Alignment.CenterStart
        ChatBubbleSide.SYSTEM->Alignment.Center
    }
    val description=when(side){
        ChatBubbleSide.OWN->"Sua mensagem"
        ChatBubbleSide.PEER->"Mensagem recebida"
        ChatBubbleSide.SYSTEM->"Mensagem do sistema"
    }
    val shape=when(side){
        ChatBubbleSide.OWN->RoundedCornerShape(topStart=16.dp,topEnd=16.dp,bottomStart=16.dp,bottomEnd=4.dp)
        ChatBubbleSide.PEER->RoundedCornerShape(topStart=16.dp,topEnd=16.dp,bottomStart=4.dp,bottomEnd=16.dp)
        ChatBubbleSide.SYSTEM->RoundedCornerShape(20.dp)
    }
    val colors=MaterialTheme.colorScheme
    val background=when(side){
        ChatBubbleSide.OWN->colors.primaryContainer
        ChatBubbleSide.PEER->colors.surfaceVariant
        ChatBubbleSide.SYSTEM->colors.surfaceVariant
    }
    val contentColor=if(side==ChatBubbleSide.OWN)colors.onPrimaryContainer else colors.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(vertical=3.dp),horizontalArrangement=arrangement) {
        Box(Modifier.fillMaxWidth(if(side==ChatBubbleSide.SYSTEM)0.88f else 0.82f),contentAlignment=alignment) {
            Surface(modifier=Modifier.testTag("chat.bubble."+message.id)
                .semantics{contentDescription=description},shape=shape,color=background,contentColor=contentColor) {
                Column(Modifier.padding(horizontal=12.dp,vertical=8.dp)) {
                    Text(presentation.caption,style=if(side==ChatBubbleSide.SYSTEM)MaterialTheme.typography.bodySmall
                        else MaterialTheme.typography.bodyMedium,
                        textAlign=if(side==ChatBubbleSide.SYSTEM)TextAlign.Center else TextAlign.Start)
                    if(side!=ChatBubbleSide.SYSTEM) {
                        if(presentation.clock!=null || presentation.receipt!=null)
                            Row(Modifier.align(if(side==ChatBubbleSide.OWN)Alignment.End else Alignment.Start),
                                horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                                presentation.clock?.let{Text(it,style=MaterialTheme.typography.labelSmall,
                                    modifier=Modifier.testTag("chat.clock."+message.id))}
                                presentation.receipt?.let{Text(it,style=MaterialTheme.typography.labelSmall,
                                    modifier=Modifier.testTag("chat.receipt."+message.id))}
                            }
                        // The caller's exact guards own media/delete; do not synthesize gestures.
                        actions()
                    }
                }
            }
        }
    }
}
