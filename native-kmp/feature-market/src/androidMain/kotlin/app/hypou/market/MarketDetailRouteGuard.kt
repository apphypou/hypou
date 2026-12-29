package app.hypou.market

/** UI-thread local fence, one instance per detail identity/generation. Back closes it before
 * notifying the host, rather than waiting for Compose to remove the suspended effect. */
internal class MarketDetailRouteGuard {
    private var generation=0L
    private var active=true
    fun issue():Long? {
        if(!active)return null
        return ++generation
    }
    fun accepts(token:Long)=active && token==generation
    fun leave(){active=false;generation++}
}
