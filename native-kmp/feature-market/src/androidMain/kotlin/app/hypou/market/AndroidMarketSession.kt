package app.hypou.market
import android.content.Context
import androidx.compose.runtime.Composable

/** Auth/session owner makes the authenticated transport, using the supplied reader only for uploadPhotoID. */
class AndroidMarketSession(context: Context,owner:String,origin:String,wire:((String)->ByteArray)->MarketTransport) {
    private val disk=MarketFileStore(context.applicationContext.noBackupFilesDir)
    private val user=MarketRules.uuid(owner)
    private val api=RemoteMarketplace(user,origin,wire{ id->disk.load(user,MarketRules.uuid(id)) ?: error("Foto local indisponível.") })
    val service=DurableMarketplace(user,api,api,disk,disk)
}
@Composable fun MarketScreen(session:AndroidMarketSession,target:String?=null) {
    MarketScreen(service=session.service, stagePhoto=session.service::stagePhoto, fixture=false, offerTarget=target)
}
