package app.hypou.market

/** Main-thread state only. Each registration/result belongs to a monotonic request.
 * No file, network, permission persistence or serialization. */
internal class ListingVideoPickerGate<T:Any>(private val current:()->Boolean) {
    private var selected:T?=null
    private var pending:Long?=null
    private var generation=0L
    private var dispatched=false
    private var retired=false
    data class View(val available:Boolean,val pending:Long?,val selected:Boolean)
    val view:View get()=View(!retired,pending,selected!=null)

    private fun live():Boolean {
        if(retired)return false
        if(!current()){retire();return false}
        return true
    }
    fun begin():Long? {
        if(!live() || pending!=null)return null
        check(generation<Long.MAX_VALUE)
        generation++
        pending=generation
        dispatched=false
        return generation
    }
    /** Exactly once after this generation's ActivityResult registration is mounted. */
    fun claimLaunch(id:Long):Boolean {
        if(!live() || pending!=id || dispatched)return false
        dispatched=true
        return true
    }
    fun receive(id:Long,result:T?):Boolean {
        if(!live() || pending!=id || !dispatched)return false
        pending=null;dispatched=false
        if(result!=null)selected=result
        return true
    }
    fun rejectSelection(id:Long) {
        if(!live() || pending!=id || !dispatched)return
        pending=null;dispatched=false;selected=null
    }
    fun remove() {
        if(live() && pending==null)selected=null
    }
    /** Consume only in the confirmed Save handler, not in the picker callback. */
    fun take():T? {
        if(!live() || pending!=null)return null
        return selected.also{selected=null}
    }
    /** Launch may have failed after registration. Never rearm this form. */
    fun launchFailed(id:Long){if(pending==id)retire()}
    fun retire(){retired=true;pending=null;dispatched=false;selected=null}
}
