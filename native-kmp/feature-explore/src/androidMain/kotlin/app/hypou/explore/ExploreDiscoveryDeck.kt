package app.hypou.explore

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** One card, two deliberate decisions. Swipe/offer selects a draft; only Market can submit it. */
@Composable internal fun ExploreDiscoveryDeck(
    ad:ExploreAd,saved:ExploreSavedState,controller:ExploreController,
    canOffer:Boolean,offer:()->Unit,saveGuest:()->Unit,
    renderPhoto:(@Composable (String,ExplorePhotoFrame)->Unit)?=null,
    photoLoader:suspend (String)->Bitmap? = ::loadExploreBitmap,
) {
    val context=LocalContext.current
    val slides=remember(ad.id,ad.imageUrls,ad.photoFrames,ad.video){ExploreCardGallery.slides(ad)}
    var selected by remember(ad.id) {mutableStateOf<ExploreMediaKey?>(null)}
    val index=ExploreCardGallery.indexOf(slides,selected)
    val slide=slides.getOrNull(index)
    val position=ExploreCardGallery.position(slides,index)
    LaunchedEffect(slides,selected) {
        if(selected!=null && slides.none{it.key==selected})selected=null
    }
    var shareError by remember(ad.id) {mutableStateOf(false)}
    val currentOffer by rememberUpdatedState(offer)
    val currentCanOffer by rememberUpdatedState(canOffer)
    val share=ExploreItemSharing.current(controller,ad.id)
    ElevatedCard(modifier=Modifier.fillMaxWidth().testTag("explore.deck."+ad.id)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(224.dp).testTag("explore.deck.media."+ad.id)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .pointerInput(controller,ad.id) {
                    var drag=0f
                    detectHorizontalDragGestures(onDragStart={drag=0f},onDragCancel={drag=0f},onDragEnd={
                        if(abs(drag)>=72.dp.toPx() && controller.state.rows.firstOrNull()?.id==ad.id){
                            if(drag<0f) controller.dismiss(ad.id) else if(currentCanOffer) currentOffer()
                        }
                        drag=0f
                    }) {change,delta->change.consume();drag+=delta}
                }.clickable(onClickLabel="Ver detalhes do item") { controller.openListing(ad.id) },
                contentAlignment=Alignment.Center) {
                key(slide?.key) { when{
                    slide==null -> Text("Sem foto disponível")
                    slide.key.video -> {
                        slide.preview?.let {
                            if(renderPhoto!=null)renderPhoto(it,ExplorePhotoFrame())
                            else ExploreThumbnail(it,ExplorePhotoFrame(),"Prévia do vídeo de ${ad.name}, ${index+1} de ${slides.size}",photoLoader,showLifecycle=true)
                        }
                        Button(onClick={controller.openListing(ad.id)},modifier=Modifier.testTag("explore.gallery.video")) {
                            Text("Ver vídeo nos detalhes")
                        }
                    }
                    else -> {
                        if(renderPhoto!=null)renderPhoto(slide.key.source,slide.frame)
                        else ExploreThumbnail(slide.key.source,slide.frame,"${ad.name}: $position",photoLoader,showLifecycle=true)
                    }
                } }
            }
            if(slides.size>1) Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),
                horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                TextButton(modifier=Modifier.testTag("explore.gallery.previous"),
                    onClick={selected=ExploreCardGallery.step(slides,index,-1)}){Text("Anterior")}
                Text(position,Modifier.testTag("explore.gallery.position").semantics {liveRegion=LiveRegionMode.Polite},
                    style=MaterialTheme.typography.labelMedium)
                TextButton(modifier=Modifier.testTag("explore.gallery.next"),
                    onClick={selected=ExploreCardGallery.step(slides,index,1)}){Text("Próxima")}
            }
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(ad.category + (if(ad.location.isBlank()) "" else " · "+ad.location), style=MaterialTheme.typography.labelLarge)
                Text(ad.name,style=MaterialTheme.typography.headlineSmall)
                Text(ExploreRules.formatCents(ad.cents),style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.primary)
                ad.compatibility?.let{Text(it.label,style=MaterialTheme.typography.labelMedium)}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    OutlinedButton(onClick={controller.dismiss(ad.id)},modifier=Modifier.weight(1f).testTag("explore.deck.dismiss")){Text("Passar")}
                    Button(onClick=currentOffer,enabled=canOffer,modifier=Modifier.weight(1f).testTag("explore.deck.offer")){Text("Fazer proposta")}
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    if(saved.enabled) SaveItemButton(ad.id,saved,controller)
                    else TextButton(onClick=saveGuest){Text("Salvar")}
                    if(share!=null)TextButton(onClick={
                        val current=ExploreItemSharing.current(controller,ad.id) ?: return@TextButton
                        val text=Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT,current.title)
                            .putExtra(Intent.EXTRA_TEXT,current.text+"\n"+current.url)
                        try { context.startActivity(Intent.createChooser(text,"Compartilhar item"));shareError=false }
                        catch(_:ActivityNotFoundException){shareError=true}
                    }){Text("Compartilhar")}
                    TextButton(onClick={controller.openListing(ad.id)}) {Text("Detalhes")}
                }
                if(shareError)Text("Não foi possível abrir o compartilhamento.")
            }
        }
    }
}
