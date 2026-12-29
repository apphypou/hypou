package app.hypou.explore

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag

/** Instrumentation supplies a fake receiver for the constructed chooser. The
 * ordinary composition does not provide one; only an explicit tap can launch. */
internal val LocalExploreShareLauncher=staticCompositionLocalOf<((Intent)->Unit)?>{null}
private data class PublicSharePayload(val title:String,val text:String,val url:String)
private fun ExploreItemShare.payload()=PublicSharePayload(title,text,url)
private fun ExplorePublicProfileShare.payload()=PublicSharePayload(title,text,url)

@Composable internal fun ExploreItemShareAction(controller:ExploreController,state:ExploreState,
    id:String,surface:ExploreSurface) {
    if(ExploreItemSharing.visible(state,id,surface)==null)return
    key(controller,id,surface){
        ExplorePublicShareButton("explore.share.item."+surface.name.lowercase()+"."+id,"Compartilhar item"){
            ExploreItemSharing.at(controller,id,surface)?.payload()
        }
    }
}

@Composable internal fun ExploreDeckShareAction(controller:ExploreController,state:ExploreState,id:String,allowShare:Boolean,reportFailure:(Boolean)->Unit) {
    if(!allowShare || ExploreItemSharing.deckVisible(state,id)==null)return
    key(controller,id){
        ExplorePublicShareButton("explore.share.deck."+id,"Compartilhar","Compartilhar item",reportFailure){
            if(allowShare)ExploreItemSharing.deck(controller,id)?.payload() else null
        }
    }
}

@Composable internal fun ExploreSellerShareAction(controller:ExploreController,state:ExploreState,id:String) {
    if(ExploreProfileSharing.visible(state,id)==null)return
    key(controller,id){
        ExplorePublicShareButton("explore.share.seller."+id,"Compartilhar perfil"){
            ExploreProfileSharing.current(controller,id)?.payload()
        }
    }
}

@Composable private fun ExplorePublicShareButton(tag:String,label:String,chooserLabel:String=label,reportFailure:((Boolean)->Unit)?=null,current:()->PublicSharePayload?) {
    val context=LocalContext.current
    val launch=LocalExploreShareLauncher.current
    var failed by remember{mutableStateOf(false)}
    Column {
        TextButton(modifier=Modifier.testTag(tag),onClick={
            val share=current() ?:return@TextButton
            // Plain text, no account fields/media URIs, grant flags, destination
            // package, clipboard fallback, or automatic external delivery.
            val send=Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT,share.title)
                .putExtra(Intent.EXTRA_TEXT,share.text+"\n"+share.url)
            val chooser=Intent.createChooser(send,chooserLabel)
            try {
                if(launch!=null)launch(chooser) else context.startActivity(chooser)
                failed=false;reportFailure?.invoke(false)
            } catch(_:ActivityNotFoundException){failed=true;reportFailure?.invoke(true)}
              catch(_:SecurityException){failed=true;reportFailure?.invoke(true)}
        }){Text(label)}
        if(failed && reportFailure==null)Text("Não foi possível abrir o compartilhamento.")
    }
}
