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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme
import app.hypou.shared.Tab

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(primary=Color(0xFF0FE6DF)) else lightColorScheme(primary=Color(0xFF006461))
            MaterialTheme(colorScheme=colors) {
                HypouHost { tab -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement=Arrangement.Center,
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(tab.label, style=MaterialTheme.typography.headlineMedium)
                    Text("Integração pendente. Esta compilação não acessa a sua conta.")
                } }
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
            NavigationBarItem(selected=tab==selected,onClick={tabName=tab.name}, icon={
                Text(when(tab){Tab.EXPLORE -> "◎"; Tab.TRADES -> "⇄"; Tab.CHAT -> "◌"; Tab.PROFILE -> "○"})
            }, label={Text(tab.label)})
        } }
    }) { insets -> Box(Modifier.fillMaxSize().padding(insets)) { holder.SaveableStateProvider(selected.name) { render(selected) } } }
}
