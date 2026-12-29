package app.hypou.market
import android.content.Context
import androidx.compose.runtime.Composable

/** Auth/session owner makes the authenticated transport, using the supplied reader only for uploadPhotoID. */
class AndroidMarketSession {
    val service:DurableMarketplace
    private val connection:MarketConnection?
    constructor(context:Context,owner:String,origin:String,wire:((String)->ByteArray)->MarketTransport) {
        val disk=MarketFileStore(context.applicationContext.noBackupFilesDir);val user=MarketRules.uuid(owner)
        val boundWire=wire{ id->disk.load(user,MarketRules.uuid(id)) ?: error("Foto local indisponível.") };val api=RemoteMarketplace(user,origin,boundWire)
        val guarded=ScopedProposalMarket(user,api,boundWire);service=DurableMarketplace(user,guarded,guarded,disk,disk);connection=null
    }
    constructor(context:Context,factory:MarketConnectionFactory) {
        val disk=MarketFileStore(context.applicationContext.noBackupFilesDir)
        val active=factory.build(disk,disk);connection=active;service=active.repository
    }
    fun close(){service.closeProposalSession();connection?.close()}
}
@Composable fun MarketScreen(session:AndroidMarketSession,target:String?=null,expectedSeller:String?=null,
    chatResolver:MarketTradeChatResolver?=null,onOpenChat:(MarketConversationRoute)->Unit={},
    onOfferLifecycle:(String,MarketOfferLifecycle)->Boolean={_,_->true}) {
    MarketScreen(service=session.service, stagePhoto=session.service::stagePhoto, fixture=false, offerTarget=target,expectedSeller=expectedSeller, chatResolver=chatResolver,onOpenChat=onOpenChat,onOfferLifecycle=onOfferLifecycle)
}
