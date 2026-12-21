package app.hypou.shared

enum class Tab(val label: String) { EXPLORE("Explorar"), TRADES("Trocas"), CHAT("Chat"), PROFILE("Perfil") }
enum class Destination(val tab: Tab, val private: Boolean, val requiresID: Boolean = false) {
    EXPLORE(Tab.EXPLORE,false), ITEM(Tab.EXPLORE,false,true), ADVERTISER(Tab.EXPLORE,true,true),
    TRADES(Tab.TRADES,true), TRADE(Tab.TRADES,true,true), CHAT(Tab.CHAT,true), CONVERSATION(Tab.CHAT,true,true),
    PROFILE(Tab.PROFILE,true), SETTINGS(Tab.PROFILE,true), CREATE_ITEM(Tab.PROFILE,true), EDIT_ITEM(Tab.PROFILE,true,true)
}
data class Route(val destination: Destination, val id: String? = null) {
    init {
        require(if (destination.requiresID) id != null && Regex("[A-Za-z0-9_-]{1,128}").matches(id) else id == null)
    }
}
/** Keep one navigation state per app session. Clear views as well on identity changes. */
class Navigator {
    var route = Route(Destination.EXPLORE); private set
    var pending: Route? = null; private set
    var userID: String? = null; private set
    fun open(target: Route) {
        if (target.destination.private && userID == null) {
            pending=target; route=Route(Destination.PROFILE)
        } else { pending=null; route=target }
    }
    fun setUser(id: String?) {
        require(id == null || id.isNotBlank())
        if (id == userID) return
        val resume = if (userID == null && id != null) pending else null
        pending=null; userID=id; route=resume ?: Route(Destination.EXPLORE)
    }
}
