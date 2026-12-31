package app.hypou.nativepreview

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.hypou.shared.Tab
import app.hypou.comms.LocalAndroidCommsChildChrome
import app.hypou.market.LocalAndroidMarketChildChrome

@Composable private fun NavGlyph(tab: Tab, badge: NavBadge) {
    val icon = when (tab) {
        Tab.EXPLORE -> R.drawable.nav_compass
        Tab.TRADES -> R.drawable.nav_handshake
        Tab.CHAT -> R.drawable.nav_message_square
        Tab.PROFILE -> R.drawable.nav_circle_user
    }
    BadgedBox(badge = {
        badge.visible?.let { label ->
            Badge(modifier=Modifier.clearAndSetSemantics {},
                containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary) {
                Text(label)
            }
        }
    }) { Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp)) }
}

// Keep the native selected/Role.Tab/action semantics. Provide one full, untruncated accessible
// label and an exact count (or explicit unavailable status) on that same actionable node.
private fun navItem(tab:Tab,badge:NavBadge)=Modifier.testTag("host-tab-"+tab.name).semantics {
    contentDescription=tab.label
    badge.spoken?.let { stateDescription=it }
}

@Composable private fun NavLabel(tab:Tab) {
    Text(tab.label,modifier=Modifier.clearAndSetSemantics {},maxLines=2,
        overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center)
}

/** A Main-thread chrome state cell belongs to exactly one admitted owner and
 * host route. Neither a stale child report nor a queued old native tab callback
 * can alter the current destination after this rendered child becomes focused. */
internal class FocusedChildChromeRoute(initiallyFocused:Boolean,
    private val stillCurrent:()->Boolean,private val onTab:(Tab)->Unit
) {
    private val state=mutableStateOf(initiallyFocused)
    val focused:Boolean get()=state.value
    fun report(child:Boolean){
        if(stillCurrent())state.value=child
    }
    fun select(destination:Tab){
        if(!state.value && stillCurrent())onTab(destination)
    }
}

/** Keep the same feature callsite through compact/expanded and root/child
 * changes. Do not rebind a retired callback to a newer owner/route. */
@Composable internal fun HostFocusedChildScaffold(
    owner:Any, route:Long, selected:Tab, initiallyFocused:Boolean,
    stillCurrent:()->Boolean, onTab:(Tab)->Unit,
    chatCount:NavCount?=null,tradeCount:NavCount?=null,
    content:@Composable ()->Unit
) {
    val exact=remember(owner,route,selected){FocusedChildChromeRoute(initiallyFocused,stillCurrent,onTab)}
    val report:(Boolean)->Unit=remember(exact){exact::report}
    val select:(Tab)->Unit=remember(exact){exact::select}
    CompositionLocalProvider(
        LocalAndroidCommsChildChrome provides report,
        LocalAndroidMarketChildChrome provides report
    ) {
        HypouScaffold(selected,select,chatCount,tradeCount,focusedChild=exact.focused,content=content)
    }
}

@Composable internal fun HypouScaffold(
    selected: Tab, onTab: (Tab) -> Unit, chatCount: NavCount? = null,
    tradeCount: NavCount? = null, focusedChild:Boolean=false, content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val density=LocalDensity.current
    val imeVisible=WindowInsets.ime.getBottom(density)>0
    val largeType=density.fontScale>=1.3f
    fun badge(tab:Tab)=navBadge(tab,when(tab){Tab.CHAT->chatCount; Tab.TRADES->tradeCount; else->null})
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val presentation=navPresentation(maxWidth.value,maxHeight.value,imeVisible,focusedChild)
        Scaffold(containerColor=scheme.background,bottomBar={
            if(presentation==NavPresentation.BAR) {
                Box(Modifier.fillMaxWidth().testTag("hypou-nav-bar")
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal+WindowInsetsSides.Bottom))
                    .padding(horizontal=12.dp,vertical=8.dp),contentAlignment=Alignment.Center) {
                    Surface(modifier=Modifier.widthIn(max=400.dp).fillMaxWidth(),
                        shape=RoundedCornerShape(32.dp),color=scheme.surface,tonalElevation=2.dp) {
                        NavigationBar(containerColor=Color.Transparent,windowInsets=WindowInsets(0,0,0,0)) {
                            Tab.entries.forEach { tab ->
                                val notice=badge(tab)
                                NavigationBarItem(
                                    modifier=navItem(tab,notice).heightIn(min=if(largeType)104.dp else 80.dp),
                                    selected=tab==selected,onClick={onTab(tab)},
                                    icon={NavGlyph(tab,notice)},label={NavLabel(tab)},
                                    colors=NavigationBarItemDefaults.colors(
                                        selectedIconColor=scheme.primary,selectedTextColor=scheme.primary,
                                        indicatorColor=scheme.primaryContainer,unselectedIconColor=scheme.onSurfaceVariant,
                                        unselectedTextColor=scheme.onSurfaceVariant))
                            }
                        }
                    }
                }
            }
        }) { insets ->
            // One content callsite regardless of bar/rail/keyboard. A resize cannot reset the
            // current feature's composition, owner, drafts, route or selected destination.
            Row(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)) {
                if(presentation==NavPresentation.RAIL) {
                    NavigationRail(
                        modifier=Modifier.testTag("hypou-nav-rail").width(if(largeType)120.dp else 96.dp).fillMaxHeight(),
                        containerColor=scheme.surface,windowInsets=WindowInsets(0,0,0,0)) {
                        Tab.entries.forEach { tab ->
                            val notice=badge(tab)
                            NavigationRailItem(
                                modifier=navItem(tab,notice).heightIn(min=if(largeType)88.dp else 64.dp),
                                selected=tab==selected,onClick={onTab(tab)},
                                icon={NavGlyph(tab,notice)},label={NavLabel(tab)},
                                colors=NavigationRailItemDefaults.colors(
                                    selectedIconColor=scheme.primary,selectedTextColor=scheme.primary,
                                    indicatorColor=scheme.primaryContainer,unselectedIconColor=scheme.onSurfaceVariant,
                                    unselectedTextColor=scheme.onSurfaceVariant))
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight().imePadding()) { content() }
            }
        }
    }
}
