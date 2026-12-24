package app.hypou.market

/** Nonthrowing ObjC-visible result objects: missing/CAS miss is a successful value, never an I/O error. */
class MarketAppleText(val ok:Boolean,val value:String?)
class MarketAppleKeys(val ok:Boolean,val value:List<String>)
class MarketAppleCAS(val ok:Boolean,val value:Boolean)
class MarketAppleSize(val ok:Boolean,val value:Int)
class MarketAppleBytes(val ok:Boolean,val value:ByteArray?)
interface MarketAppleStoragePort {
    fun readResult(owner:String,key:String):MarketAppleText
    fun keysResult(owner:String):MarketAppleKeys
    fun replaceResult(owner:String,key:String,expected:String?,next:String?):MarketAppleCAS
    fun stageResult(owner:String,id:String,jpeg:ByteArray):Boolean
    fun loadResult(owner:String,id:String):MarketAppleBytes
    fun sizeResult(owner:String,id:String):MarketAppleSize
    fun removeResult(owner:String,id:String):Boolean
}
class MarketAppleStorageAdapter(private val port:MarketAppleStoragePort):MarketJournalStorage,MarketPhotoVault {
    private fun checked(ok:Boolean){check(ok){"Armazenamento privado indisponível."}}
    override fun read(owner:String,key:String):String? = port.readResult(owner,key).let{checked(it.ok);it.value}
    override fun keys(owner:String):List<String> = port.keysResult(owner).let{checked(it.ok);it.value}
    override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean = port.replaceResult(owner,key,expected,next).let{checked(it.ok);it.value}
    override fun stage(owner:String,id:String,jpeg:ByteArray){checked(port.stageResult(owner,id,jpeg))}
    override fun load(owner:String,id:String):ByteArray? = port.loadResult(owner,id).let{checked(it.ok);it.value}
    override fun size(owner:String,id:String):Int = port.sizeResult(owner,id).let{checked(it.ok);it.value}
    override fun remove(owner:String,id:String){checked(port.removeResult(owner,id))}
}
