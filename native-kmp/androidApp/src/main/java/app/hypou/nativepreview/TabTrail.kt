package app.hypou.nativepreview

import app.hypou.shared.Tab

// Only tab IDs belong in saved navigation state. Never persist user IDs or payloads.
internal object TabTrail {
    fun initial(tab: Tab) = tab.name
    fun selected(trail: String) = Tab.entries.firstOrNull { it.name == trail.substringAfterLast('/') } ?: Tab.EXPLORE
    fun go(trail: String, tab: Tab): String {
        if (selected(trail) == tab) return trail
        return (trail.split('/') + tab.name).takeLast(32).joinToString("/")
    }
    fun previous(trail: String): String? = trail.substringBeforeLast('/', "").ifEmpty { null }
}
