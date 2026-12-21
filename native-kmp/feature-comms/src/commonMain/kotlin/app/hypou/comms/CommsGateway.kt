package app.hypou.comms

/** Authenticated platform I/O; the app must create a new instance for each account. */
interface CommsGateway {
    val account:String
    suspend fun inbox(before:ChatPageKey?):List<CommsThread>
    suspend fun messages(thread:String,before:ChatPageKey?):List<CommsMessage>
    suspend fun acceptedTerms():Boolean
    suspend fun acceptTerms()
    suspend fun send(p:PendingSend):CommsMessage
    suspend fun read(thread:String)
    fun subscribe(thread:String, invalidated:()->Unit):CommsSubscription
}
fun interface CommsSubscription { fun cancel() }
class CommsFixture:CommsGateway {
    override val account="00000000-0000-4000-8000-000000000001"
    val thread="00000000-0000-4000-8000-000000000002"
    private val rows=mutableListOf<CommsMessage>(); private var terms=false
    private val signals=mutableListOf<()->Unit>()
    override suspend fun inbox(before:ChatPageKey?)=if(before==null) listOf(CommsThread(thread,"Conversa de demonstração","2026-01-01T12:00:00Z",0)) else emptyList()
    override suspend fun messages(thread:String,before:ChatPageKey?):List<CommsMessage> { require(thread==this.thread); return if(before==null)rows.toList() else emptyList() }
    override suspend fun acceptedTerms()=terms
    override suspend fun acceptTerms() { terms=true }
    override suspend fun send(p:PendingSend):CommsMessage {
        require(terms && p.account==account && p.thread==thread)
        rows.firstOrNull{it.request==p.request}?.let{require(it.text==p.content);return it}
        return CommsMessage(p.request,thread,account,"2026-01-01T12:00:00Z",p.content,"text",false,p.request).also{rows.add(0,it);signals.toList().forEach{f->f()}}
    }
    override suspend fun read(thread:String) {}
    override fun subscribe(thread:String,invalidated:()->Unit):CommsSubscription { signals+=invalidated; return CommsSubscription{signals.remove(invalidated)} }
}
