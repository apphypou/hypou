package app.hypou.market
import android.content.Context
import androidx.compose.runtime.Composable

/** Auth/session owner makes the authenticated transport, using the supplied reader only for uploadPhotoID. */
class AndroidMarketSession {
    val service:DurableMarketplace
    private val connection:MarketConnection?
    constructor(context:Context,owner:String,origin:String,wire:((String)->ByteArray)->MarketTransport) {
        val disk=MarketFileStore(context.applicationContext.noBackupFilesDir);val user=MarketRules.uuid(owner)
        val api=RemoteMarketplace(user,origin,wire{ id->disk.load(user,MarketRules.uuid(id)) ?: error("Foto local indisponível.") })
        service=DurableMarketplace(user,api,api,disk,disk);connection=null
    }
    constructor(context:Context,factory:MarketConnectionFactory) {
        val disk=MarketFileStore(context.applicationContext.noBackupFilesDir)
        val active=factory.build(disk,disk);connection=active;service=active.repository
    }
    fun close(){connection?.close()}
}
@Composable fun MarketScreen(session:AndroidMarketSession,target:String?=null) {
    MarketScreen(service=session.service, stagePhoto=session.service::stagePhoto, fixture=false, offerTarget=target)
}
