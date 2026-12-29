package app.hypou.nativepreview

import android.os.Bundle
import android.content.Intent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.hypou.shared.Tab
import app.hypou.account.NativePreviewRedirect
import app.hypou.account.AndroidSessionVault
import app.hypou.account.AndroidAccountPKCE
import app.hypou.account.AndroidGoogleSocialFlow
import app.hypou.account.AndroidAppleBrowserFlow
import app.hypou.account.SocialProvider
import app.hypou.bridge.AndroidHosts
import app.hypou.bridge.InstalledHost
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    private var installation:InstalledHost?=null
    private var setupFailed=false
    // Inbound URLs are public metadata. Keep the pulse in memory, never store or replay
    // across recreation, identity replacement, or app restart.
    private var itemDelivery by mutableStateOf<PublicItemDelivery?>(null)
    private var nextDelivery=0L
    private var callbackDelivery by mutableStateOf<AccountCallbackDelivery?>(null)
    private val callbackGate=AccountCallbackGate()
    private val acceptsCallbacks get()=BuildConfig.DEBUG && BuildConfig.HYPOU_STAGING_ENABLED && BuildConfig.HYPOU_ANDROID_PREVIEW_LINKS
    private fun consume(delivery:AccountCallbackDelivery) {
        if(callbackDelivery===delivery)callbackDelivery=null
    }
    private fun receive(intent:Intent?,allowDelivery:Boolean=true) {
        if(intent?.action != Intent.ACTION_VIEW) return
        if(intent.data?.scheme==NativePreviewRedirect.scheme) {
            // One in-flight code at a time. Never retain it in the Activity's launch Intent,
            // saved state, logs, messages, or even the offline demo.
            val raw=intent.dataString
            if(intent===getIntent())setIntent(Intent(this,MainActivity::class.java).setAction(Intent.ACTION_MAIN))
            if(allowDelivery && acceptsCallbacks && installation!=null)
                callbackGate.admit(raw,busy=callbackDelivery!=null)?.let { callbackDelivery=it }
            return
        }
        if(!allowDelivery)return
        val id=PublicItemLink.id(intent.dataString) ?: return
        itemDelivery=PublicItemDelivery(++nextDelivery,id)
    }
    private fun consume(delivery:PublicItemDelivery) {
        if(itemDelivery==delivery)itemDelivery=null
    }
    override fun onNewIntent(intent:Intent) {
        super.onNewIntent(intent)
        // Do not setIntent: Activity recreation must not replay this external event.
        receive(intent)
    }
    override fun onDestroy() {
        val old=installation
        installation=null;callbackDelivery=null;itemDelivery=null
        if(old!=null) CoroutineScope(Dispatchers.Main.immediate).launch { old.close() }
        super.onDestroy()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        if(BuildConfig.HYPOU_STAGING_ENABLED) {
            try { installation=AndroidHosts.open(this,BuildConfig.HYPOU_STAGING_HOST,BuildConfig.HYPOU_STAGING_KEY) }
            catch(_:Exception) { setupFailed=true }
        }
        receive(intent,allowDelivery=savedInstanceState==null)
        setContent {
            HypouTheme {
                val live=installation
                if(live!=null) StagedHost(live,incoming=itemDelivery,onConsumed=::consume,
                    callback=callbackDelivery,callbackConsumed=::consume)
                else if(setupFailed) Text("Configuração de homologação inválida. Nenhuma conta foi conectada.",modifier=Modifier.safeDrawingPadding().padding(24.dp))
                else if (BuildConfig.DEBUG) OfflineDemo(itemDelivery,::consume)
                else Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                    Text("Esta versão interna não está disponível para uso em produção.",modifier=Modifier.safeDrawingPadding().padding(24.dp))
                }
            }
        }
    }
    @Composable private fun StagedHost(live:InstalledHost,incoming:PublicItemDelivery?,
        onConsumed:(PublicItemDelivery)->Unit,callback:AccountCallbackDelivery?,
        callbackConsumed:(AccountCallbackDelivery)->Unit) {
        val graph=live.graph
        val wantLinks=acceptsCallbacks
        var ready by remember(live){mutableStateOf(!wantLinks)}
        var linksEnabled by remember(live){mutableStateOf(false)}
        LaunchedEffect(live) {
            if(wantLinks) {
                try {
                    graph.enablePreviewLinks(AndroidSessionVault(applicationContext,
                        AccountCallbackPolicy.pendingNamespace(graph.config.origin)),AndroidAccountPKCE())
                    linksEnabled=true
                } catch(e:CancellationException){throw e}
                  catch(_:Exception){linksEnabled=false}
            }
            ready=true
        }
        if(!ready) {
            Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment=Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }
        LaunchedEffect(callback,linksEnabled) {
            if(!linksEnabled && callback!=null)callbackConsumed(callback)
        }
        val social=remember(live){
            AndroidGoogleSocialFlow.configured(this@MainActivity,BuildConfig.DEBUG &&
                BuildConfig.HYPOU_STAGING_ENABLED && BuildConfig.HYPOU_ANDROID_GOOGLE_ENABLED,
                BuildConfig.HYPOU_ANDROID_GOOGLE_WEB_CLIENT_ID)
        }
        val browser=remember(live,linksEnabled){
            AndroidAppleBrowserFlow.configured(this@MainActivity,linksEnabled,graph.config.origin) {
                graph.account.beginOAuth(SocialProvider.APPLE)
            }
        }
        AuthenticatedHost(live,incoming=incoming,onConsumed=onConsumed,social=social,browser=browser,
            callback=callback.takeIf { linksEnabled },callbackConsumed=callbackConsumed)
    }

}

/** Replace the renderer at the composition root with real, authorized feature services. */
@Composable fun HypouHost(render: @Composable (Tab) -> Unit) {
    var trail by rememberSaveable { mutableStateOf(TabTrail.initial(Tab.EXPLORE)) }
    val selected = TabTrail.selected(trail)
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    BackHandler(enabled = TabTrail.previous(trail) != null) { TabTrail.previous(trail)?.let { trail = it } }
    HypouScaffold(selected, onTab = { trail = TabTrail.go(trail, it) }) {
        holder.SaveableStateProvider(selected.name) { render(selected) }
    }
}

@Composable private fun OfflineDemo(incoming:PublicItemDelivery?,consumed:(PublicItemDelivery)->Unit) {
    var blockedLink by remember { mutableStateOf(false) }
    LaunchedEffect(incoming) {
        incoming?.let {
            blockedLink=true
            consumed(it)
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        if(blockedLink) {
            Surface(color=MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp)) {
                    Text("Esta demonstração não consulta anúncios por link.")
                    TextButton(onClick={blockedLink=false}) { Text("Entendi") }
                }
            }
        }
        Box(Modifier.weight(1f)) { DemoHost() }
    }
}

@Composable private fun DemoHost() {
    var enabled by rememberSaveable { mutableStateOf(false) }
    if (!enabled) {
        Column(modifier=Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement=Arrangement.Center) {
            Text("Hypou • prévia nativa",style=MaterialTheme.typography.headlineMedium)
            Text("Dados de exemplo. Nada é enviado à sua conta.",modifier=Modifier.padding(vertical=16.dp))
            Button(onClick={enabled=true}) { Text("Abrir demonstração") }
        }
        return
    }
    HypouHost { tab -> when(tab) {
        Tab.EXPLORE -> app.hypou.explore.ExploreScreen()
        Tab.CHAT -> app.hypou.comms.CommsScreen()
        Tab.PROFILE -> app.hypou.account.AccountScreen()
        Tab.TRADES -> app.hypou.market.MarketScreen()
    } }
}
