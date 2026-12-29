package app.hypou.nativepreview

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.hypou.shared.Tab

internal sealed interface NavCount {
    data class Known(val count: Long) : NavCount
    data object Unavailable : NavCount
}

// A badge never substitutes zero for a failed query; absent means not requested.
@Composable private fun NavGlyph(tab: Tab, badge: NavCount?) {
    val icon = when (tab) {
        Tab.EXPLORE -> R.drawable.nav_compass
        Tab.TRADES -> R.drawable.nav_handshake
        Tab.CHAT -> R.drawable.nav_message_square
        Tab.PROFILE -> R.drawable.nav_circle_user
    }
    BadgedBox(badge = {
        val number = (badge as? NavCount.Known)?.count
        if ((number != null && number > 0) || badge === NavCount.Unavailable) {
            val label = when {
                number == null -> "!"
                number > 99 -> "99+"
                else -> number.toString()
            }
            val accessible = when {
                number == null -> "Contagem indisponível"
                tab == Tab.CHAT -> "$number mensagens não lidas"
                else -> "$number trocas pendentes"
            }
            Badge(modifier = Modifier.clearAndSetSemantics { contentDescription = accessible },
                containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary) {
                Text(label)
            }
        }
    }) { Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp)) }
}

@Composable internal fun HypouScaffold(
    selected: Tab, onTab: (Tab) -> Unit, chatCount: NavCount? = null,
    tradeCount: NavCount? = null, content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Scaffold(containerColor = scheme.background, bottomBar = {
        Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center) {
            Surface(modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(),
                shape = RoundedCornerShape(32.dp), color = scheme.surface, tonalElevation = 2.dp) {
                NavigationBar(containerColor = Color.Transparent, windowInsets = WindowInsets(0, 0, 0, 0)) {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            modifier = Modifier.testTag("host-tab-" + tab.name),
                            selected = tab == selected, onClick = { onTab(tab) },
                            icon = { NavGlyph(tab, when (tab) { Tab.CHAT -> chatCount; Tab.TRADES -> tradeCount; else -> null }) },
                            label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = scheme.primary, selectedTextColor = scheme.primary,
                                indicatorColor = scheme.primaryContainer, unselectedIconColor = scheme.onSurfaceVariant,
                                unselectedTextColor = scheme.onSurfaceVariant)
                        )
                    }
                }
            }
        }
    }) { insets ->
        Box(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)) { content() }
    }
}
