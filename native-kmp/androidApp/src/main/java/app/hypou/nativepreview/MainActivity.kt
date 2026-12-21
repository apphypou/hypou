package app.hypou.nativepreview

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme
import app.hypou.shared.Tab
import app.hypou.bridge.AndroidHosts
import app.hypou.bridge.InstalledHost
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    private var installation:InstalledHost?=null
    private var setupFailed=false
    override fun onDestroy() {
        val old=installation
        installation=null
        if(old!=null) CoroutineScope(Dispatchers.Main.immediate).launch { old.close() }
        super.onDestroy()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if(BuildConfig.HYPOU_STAGING_ENABLED) {
            try { installation=AndroidHosts.open(this,BuildConfig.HYPOU_STAGING_HOST,BuildConfig.HYPOU_STAGING_KEY) }
            catch(_:Exception) { setupFailed=true }
        }
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(primary=Color(0xFF0FE6DF)) else lightColorScheme(primary=Color(0xFF006461))
            MaterialTheme(colorScheme=colors) {
                val live=installation
                if(live!=null) AuthenticatedHost(live)
                else if(setupFailed) Text("Configuração de homologação inválida. Nenhuma conta foi conectada.",modifier=Modifier.padding(24.dp))
                else if (BuildConfig.DEBUG) DemoHost()
                else Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                    Text("Esta versão interna não está disponível para uso em produção.",modifier=Modifier.padding(24.dp))
                }
            }
        }
    }
}

/** Replace the renderer at the composition root with real, authorized feature services. */
@Composable fun HypouHost(render: @Composable (Tab) -> Unit) {
    var tabName by rememberSaveable { mutableStateOf(Tab.EXPLORE.name) }
    val selected = Tab.entries.firstOrNull { it.name==tabName } ?: Tab.EXPLORE
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    Scaffold(bottomBar={
        NavigationBar { for(tab in Tab.entries) {
            NavigationBarItem(modifier=Modifier.testTag("host-tab-"+tab.name),selected=tab==selected,onClick={tabName=tab.name}, icon={
                Text(when(tab){Tab.EXPLORE -> "◎"; Tab.TRADES -> "⇄"; Tab.CHAT -> "◌"; Tab.PROFILE -> "○"})
            }, label={Text(tab.label)})
        } }
    }) { insets -> Box(Modifier.fillMaxSize().padding(insets)) { holder.SaveableStateProvider(selected.name) { render(selected) } } }
}

@Composable private fun DemoHost() {
    var enabled by rememberSaveable { mutableStateOf(false) }
    if (!enabled) {
        Column(modifier=Modifier.fillMaxSize().padding(24.dp), verticalArrangement=Arrangement.Center) {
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
        Tab.TRADES -> Column(Modifier.fillMaxSize()) {
            Text("Prévia de anúncios e propostas. A lista de matches ainda não está integrada.",
                modifier=Modifier.padding(12.dp),style=MaterialTheme.typography.bodySmall)
            Box(Modifier.weight(1f)) { app.hypou.market.MarketScreen() }
        }
    } }
}
