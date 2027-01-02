package app.hypou.market
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes

/** Pass Context.noBackupFilesDir as appPrivateRoot; never pass shared/external storage.
 * One record per operation, private per owner. A process lock guards compare-and-swap;
 * sync + same-directory rename leaves the previous value intact on an interrupted write.
 * No server address, auth token or upload is stored or executed by this class.
 */
class MarketFileStore(appPrivateRoot:File):MarketJournalStorage, MarketPhotoVault {
    private val root=File(appPrivateRoot,"hypou-market-v1")
    companion object {private val localLock=Any()}
    /** Dormant internal factory; the fence must use this exact store root. */
    internal fun listingOwnerOperationGate()=AndroidListingOwnerOperationGate(checkNotNull(root.parentFile))
    /** Internal trusted path binding for dormant video staging only. */
    internal fun listingVideoPrivateRoot():File=checkNotNull(root.parentFile)

    private fun validKey(s:String) {require(s.length in 3..210 && (s.startsWith("l-") || s.startsWith("o-") || s=="w-pending") && s.all{it in '0'..'9' || it in 'a'..'z' || it=='-'})}
    private fun account(id:String)=File(root,MarketRules.uuid(id))
    private fun <T> locked(owner:String,f:(File)->T):T = synchronized(localLock) {
        val dir=account(owner);check(dir.isDirectory || dir.mkdirs()){"Armazenamento privado indisponível."}
        RandomAccessFile(File(dir,"lock"),"rw").use { fd->fd.channel.lock().use { f(dir) } }
    }
    private fun atomic(file:File,data:ByteArray) {
        val next=File.createTempFile("market-",".tmp",file.parentFile)
        try { FileOutputStream(next).use {it.write(data);it.fd.sync()}
            check(next.renameTo(file)){"Não foi possível confirmar a gravação local."}
        } finally { if(next.exists())next.delete() }
    }
    override fun read(owner:String,key:String):String? {validKey(key);return locked(owner){dir->val f=File(dir,key+".r");if(f.exists())f.readText(Charsets.UTF_8) else null}}
    /** Dormant strict occupancy check for whole-item removal under the actual
     * owner-operation gate. No record content read. A dangling link, directory,
     * unreadable/unknown path or any existing regular file is not absence.
     * Preserve legacy read/replace behavior for current ordinary callers. */
    internal fun listingJournalDefinitelyAbsent(owner:String,item:String):Boolean {
        require(owner==MarketRules.uuid(owner) && item==MarketRules.uuid(item))
        val key="l-"+item;validKey(key)
        return locked(owner){dir->
            val canonicalRoot=File(checkNotNull(root.parentFile).canonicalFile,"hypou-market-v1")
            val canonicalDir=File(canonicalRoot,owner)
            fun exactDirectory(path:File)=path.canonicalFile==path.absoluteFile &&
                Files.readAttributes(path.toPath(),BasicFileAttributes::class.java,LinkOption.NOFOLLOW_LINKS).isDirectory
            check(dir.canonicalFile==canonicalDir && exactDirectory(canonicalRoot) && exactDirectory(canonicalDir))
            val record=File(canonicalDir,key+".r")
            try {
                Files.readAttributes(record.toPath(),BasicFileAttributes::class.java,LinkOption.NOFOLLOW_LINKS)
                false
            }catch(_:NoSuchFileException){true}
        }
    }
    override fun keys(owner:String)=locked(owner){dir-> dir.list()?.filter{it.endsWith(".r")}?.map{it.dropLast(2).also(::validKey)} ?: emptyList()}
    override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean {
        validKey(key);require(next==null || next.length<=48_000)
        return locked(owner){dir->val f=File(dir,key+".r");val current=if(f.exists())f.readText(Charsets.UTF_8) else null
            if(current!=expected)false else {if(next==null){check(!f.exists()||f.delete())}else atomic(f,next.encodeToByteArray());true}}
    }
    override fun stage(owner:String,id:String,jpeg:ByteArray) {
        require(jpeg.size in 1..(10*1024*1024))
        locked(owner){dir->val f=File(dir,MarketRules.uuid(id)+".jpg");if(f.exists())check(f.readBytes().contentEquals(jpeg)){"Foto de outra tentativa. Selecione novamente."} else atomic(f,jpeg)}
    }
    override fun load(owner:String,id:String):ByteArray? = locked(owner){dir->val f=File(dir,MarketRules.uuid(id)+".jpg");if(f.exists()){check(f.length() in 1..(10L*1024*1024));f.readBytes()}else null}
    override fun size(owner:String,id:String):Int=locked(owner){dir->val f=File(dir,MarketRules.uuid(id)+".jpg");if(!f.exists())-1 else f.length().also{check(it in 1..(10L*1024*1024))}.toInt()}
    override fun remove(owner:String,id:String) {locked(owner){dir->val f=File(dir,MarketRules.uuid(id)+".jpg");check(!f.exists() || f.delete())}}
}
