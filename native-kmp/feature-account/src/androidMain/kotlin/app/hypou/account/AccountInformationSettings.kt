package app.hypou.account

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Exact public destinations already present in the web Settings/registration UI. No tokens or user data. */
internal enum class AccountInformationLink(val label:String,val url:String) {
    TERMS("Termos de uso","https://app.hypou.app/termos"),
    PRIVACY("Política de privacidade","https://app.hypou.app/privacidade"),
    SUPPORT("hypouapp@gmail.com","mailto:hypouapp@gmail.com")
}
internal fun formatInstalledVersion(name:String?,code:Long):String? =
    name?.trim()?.takeIf{it.isNotEmpty()}?.let{if(code>0)"$it ($code)" else it}

@Suppress("DEPRECATION")
private fun installedVersion(context:Context):String? = try {
    val p=context.packageManager.getPackageInfo(context.packageName,0)
    formatInstalledVersion(p.versionName,if(Build.VERSION.SDK_INT>=28)p.longVersionCode else p.versionCode.toLong())
} catch(_:PackageManager.NameNotFoundException){null}
  catch(_:SecurityException){null}

@Composable
internal fun AccountInformationSettings(){
    val context=LocalContext.current;val uri=LocalUriHandler.current
    val version=remember(context){installedVersion(context)}
    AccountInformationSection(version){link->
        try {
            if(link==AccountInformationLink.SUPPORT){
                // Opens only the email composer. Never send an email, append account data, or launch automatically.
                context.startActivity(Intent(Intent.ACTION_SENDTO,Uri.parse(link.url)))
            }else uri.openUri(link.url)
            true
        }catch(_:ActivityNotFoundException){false}
         catch(_:IllegalArgumentException){false}
         catch(_:SecurityException){false}
    }
}
@Composable
internal fun AccountInformationSection(version:String?,open:(AccountInformationLink)->Boolean){
    var about by remember{mutableStateOf(false)}
    var notice by remember{mutableStateOf<AccountInformationLink?>(null)}
    fun launch(link:AccountInformationLink){notice=if(open(link))null else link}
    Text("Informações",style=MaterialTheme.typography.titleMedium)
    AccountInformationLink.entries.filter{it!=AccountInformationLink.SUPPORT}.forEach{link->
        OutlinedButton(onClick={launch(link)},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)
            .testTag("settings.information."+link.name.lowercase())){Text(link.label)}
    }
    OutlinedButton(onClick={notice=null;about=true},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)
        .testTag("settings.information.about")){Text("Sobre o Hypou")}
    Text(if(version!=null)"Hypou · $version" else "Hypou",style=MaterialTheme.typography.bodySmall)
    if(!about)notice?.let{link->
        Text("Não foi possível abrir "+link.label.lowercase()+". "+link.url,
            Modifier.semantics{liveRegion=LiveRegionMode.Polite},style=MaterialTheme.typography.bodySmall)
    }
    if(about)AlertDialog(onDismissRequest={about=false;notice=null},title={Text("Sobre o Hypou")},
        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Encontre itens, descubra interesses em comum e combine trocas com outras pessoas.")
            TextButton(onClick={launch(AccountInformationLink.SUPPORT)},modifier=Modifier.heightIn(min=48.dp)
                .testTag("settings.information.support")){Text(AccountInformationLink.SUPPORT.label)}
            version?.let{Text("Versão $it",style=MaterialTheme.typography.bodySmall)}
            if(notice==AccountInformationLink.SUPPORT)Text("Não foi possível abrir o aplicativo de e-mail. Contato: "+AccountInformationLink.SUPPORT.label,
                Modifier.semantics{liveRegion=LiveRegionMode.Polite})
        }},
        confirmButton={TextButton(onClick={about=false;notice=null},modifier=Modifier.testTag("settings.information.close")){Text("Fechar")}})
}
