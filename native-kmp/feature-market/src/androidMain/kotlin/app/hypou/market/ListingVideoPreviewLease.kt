package app.hypou.market

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.FileAlreadyExistsException
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val PREVIEW_MAX=52_428_800L
private const val PREVIEW_CHUNK=65_536
private fun ByteArray.previewHex()=joinToString(""){(it.toInt() and 255).toString(16).padStart(2,'0')}
private data class PreviewFingerprint(val size:Long,val sha:String)
internal data class ListingVideoPreviewInfo(val width:Int,val height:Int,val byteCount:Long)
internal class ListingVideoPreviewSource(val format:ListingVideoFormat,val input:InputStream)

/** Intentionally not a ListingVideoDraft or a network receipt. Only this form-owned
 * private lease can read its exact immutable snapshot for a later reserved Save.
 * Caller supplies a sticky revocation signal and ownerScope canceled at form exit.
 * No auto capture; constructor only observes retirement, and never opens content.
 * Android adapter enforces API27+ and always supplies the actual frame verifier. */
internal class ListingVideoPreviewLease(
    private val appPrivateRoot:File,private val scope:ListingVideoScope,
    private val ownerIdentity:Any,private val revoked:StateFlow<Boolean>,
    private val current:()->Boolean,ownerScope:CoroutineScope
) {
    private val retired=AtomicBoolean(false)
    private val gate=Mutex()
    private val worker=AtomicReference<Job?>(null)
    // All mutable file state is accessed only under gate.
    private var root:File?=null
    private var namespace:File?=null
    private var namespaceKey:Any?=null
    private data class CleanupEntry(val file:File,val directory:Boolean)
    private val cleanupChain=mutableListOf<CleanupEntry>()
    private val createdKeys=mutableMapOf<File,Any>()
    private val cleanupUnconfirmed=AtomicBoolean(false)
    private var attempted=false
    private var snapshot:Snapshot?=null
    private var reservedRaw:String?=null
    private data class Snapshot(val file:File,val format:ListingVideoFormat,
        val proof:PreviewFingerprint,val info:ListingVideoPreviewInfo)

    private val watcher=ownerScope.launch(start=CoroutineStart.UNDISPATCHED){
        try {revoked.first{it}} finally {
            // Retire before attempting cleanup. If exact deletion cannot be proven,
            // leave the private root isolated; explicit close will report failure.
            try{retireAndClean()}catch(_:Exception){/* exact cleanup marks unconfirmed under gate */}
        }
    }
    fun cleanupIsUnconfirmed():Boolean=cleanupUnconfirmed.get()
    fun matches(expected:ListingVideoScope,identity:Any):Boolean=
        expected==scope && identity===ownerIdentity && !retired.get() && !revoked.value && current()
    private fun active(){
        check(!retired.get() && !revoked.value && current()){"Prévia encerrada."}
        if(Thread.currentThread().isInterrupted)throw CancellationException("Preview interrupted.")
    }
    private suspend fun <T> operation(action:suspend ()->T):T=coroutineScope{
        val work=async(start=CoroutineStart.LAZY){gate.withLock{active();action().also{active()}}}
        if(!worker.compareAndSet(null,work)){work.cancel();error("Prévia ocupada.")}
        try {active();work.await().also{active()}}
        finally{work.cancel();worker.compareAndSet(work,null)}
    }
    private fun child(parent:File,name:String)=File(parent,name).also{
        check(it.canonicalFile==it.absoluteFile)
    }
    /** Missing is only NoSuchFileException. A dangling link has its own NOFOLLOW
     * attributes and is never treated as missing. Unknown filesystem errors propagate. */
    private fun attrs(file:File):BasicFileAttributes?=try {
        Files.readAttributes(file.toPath(),BasicFileAttributes::class.java,LinkOption.NOFOLLOW_LINKS)
    } catch(_:NoSuchFileException){null}

    private fun identity(file:File,directory:Boolean,known:BasicFileAttributes=checkNotNull(attrs(file))):Any {
        check(!known.isSymbolicLink && file.canonicalFile==file.absoluteFile)
        check(if(directory)known.isDirectory else known.isRegularFile)
        // If the filesystem cannot provide an inode identity, fail closed rather
        // than delete an unknown replacement. Actual Android filesystem is unproven.
        return checkNotNull(known.fileKey()){"Identidade da prévia indisponível."}
    }
    private fun recordCreated(file:File,directory:Boolean):File {
        createdKeys[file]=identity(file,directory)
        return file
    }
    private fun createOwned(parent:File,name:String,directory:Boolean):File {
        val file=child(parent,name)
        cleanupChain+=CleanupEntry(file,directory)
        // Exclusive creation; no adopt/reuse, even within the unique root.
        if(directory)Files.createDirectory(file.toPath()) else Files.createFile(file.toPath())
        return recordCreated(file,directory)
    }
    private fun stagePath():File {
        val privateRoot=appPrivateRoot.canonicalFile
        check(privateRoot.isDirectory)
        val parent=child(privateRoot,"hypou-listing-video-preview-v1")
        try {Files.createDirectory(parent.toPath())}catch(_:FileAlreadyExistsException){}
        namespace=parent;namespaceKey=identity(parent,true)
        // Exclusive root owned by this instance only. Never reuse/probe
        // another preview namespace or any committed listing video.
        val isolated=Files.createTempDirectory(parent.toPath(),"preview-").toFile()
        root=isolated;cleanupChain+=CleanupEntry(isolated,true);recordCreated(isolated,true)
        val project=MessageDigest.getInstance("SHA-256").digest(scope.origin.encodeToByteArray()).previewHex()
        // The unchanged decoder recognizes only this vault-shaped path relative
        // to the isolated root, NOT the real durable vault's namespace.
        val vault=createOwned(isolated,"hypou-listing-video-v1",true)
        val owned=createOwned(createOwned(vault,project,true),scope.owner,true)
        val item=createOwned(owned,scope.item,true)
        val temp=createOwned(item,"video-"+UUID.randomUUID()+".tmp",true)
        return createOwned(temp,"bytes",false)
    }

    /** Fixed known root→vault→project→owner→item→temp→bytes chain. No recursive
     * scan/deletion; at each directory read only enough to reject a second or
     * unexpected child. Check all surviving paths before any deletion, and
     * repeat the bounded check before each reverse delete. Never touch parent.
     * Process owner fence is still a future activation requirement; checks do
     * not promise immunity to a malicious concurrent local filesystem mutator. */
    private fun remainingOwnChain():List<CleanupEntry> {
        val own=checkNotNull(root);val parent=checkNotNull(namespace)
        check(identity(parent,true)==namespaceKey)
        check(cleanupChain.isNotEmpty() && cleanupChain.size<=7 && cleanupChain.first().file==own &&
            own.parentFile==parent)
        val alive=mutableListOf<CleanupEntry>()
        for((i,entry) in cleanupChain.withIndex()){
            val file=entry.file
            if(i>0)check(file.parentFile==cleanupChain[i-1].file)
            val found=attrs(file) ?:break
            check(identity(file,entry.directory,found)==createdKeys[file]){"Prévia local alterada."}
            if(entry.directory){
                val next=cleanupChain.getOrNull(i+1)?.file
                Files.newDirectoryStream(file.toPath()).use{entries->
                    val it=entries.iterator()
                    if(it.hasNext()){
                        check(next!=null && it.next().fileName==next.toPath().fileName && !it.hasNext()){"Prévia local alterada."}
                    }
                }
            }
            alive+=entry
        }
        return alive
    }
    private fun removeOwnRoot() {
        if(root==null)return
        try {
            var alive=remainingOwnChain()
            while(alive.isNotEmpty()){
                val last=alive.last()
                check(identity(last.file,last.directory)==createdKeys[last.file]){"Prévia local alterada."}
                Files.delete(last.file.toPath())
                alive=remainingOwnChain()
            }
            root=null;namespace=null;namespaceKey=null;cleanupChain.clear();createdKeys.clear();snapshot=null
            cleanupUnconfirmed.set(false)
        }catch(e:Exception){cleanupUnconfirmed.set(true);throw e}
    }

    /** Explicit Preview only. Exactly one provider open, one bounded copy, actual
     * private-path MediaMetadataRetriever validation, then immutable local hash.
     * No journal, transfer, playback, provider re-open or automatic retry. */
    suspend fun capture(open:()->ListingVideoPreviewSource,
        verifier:(File)->ListingVideoFrameVerifier):ListingVideoPreviewInfo=operation{
        check(!attempted);attempted=true
        try {
            runInterruptible(Dispatchers.IO){
                active();val file=stagePath()
                val source=open()
                val format=source.format
                val fingerprint=source.input.use{input->FileOutputStream(file).use{output->
                    measurePreview(input,output,::active).also{output.fd.sync()}
                }}
                active()
                val frame=verifier(checkNotNull(root)).verify(file,format)
                check(frame is ListingVideoFrameEvidence.Decoded &&
                    frame.width in 1..512 && frame.height in 1..512){"Prévia indisponível."}
                active()
                val verified=FileInputStream(file).use{measurePreview(it,null,::active)}
                check(verified==fingerprint){"Prévia alterada."}
                val info=ListingVideoPreviewInfo(frame.width,frame.height,verified.size)
                snapshot=Snapshot(file,format,verified,info);info
            }
        } catch(e:Throwable){
            withContext(NonCancellable+Dispatchers.IO){removeOwnRoot()}
            throw e
        }
    }

    /** Explicit consented price-reviewed Save only. The caller must hold the
     * existing DurableMarketplace owner/write lease, assert actual raw RESERVED
     * v2 CAS, and commit exact next STAGED via that real same-key CAS.
     * The preview uses a separate raw file, not nested vault locks; no provider URI.
     * Source checks exact bytes at EOF BEFORE durable stage can rename. */
    suspend fun stageToReserved(reserved:ListingVideoJournalV2,vault:AndroidListingVideoVault,
        verifier:ListingVideoFrameVerifier,
        assertPersistedReserved:suspend (ListingVideoJournalV2)->Unit,
        casRecordStage:suspend (ListingVideoJournalV2,ListingVideoDraft)->ListingVideoJournalV2
    ):ListingVideoJournalV2=operation{
        stagePersistedReserved(reserved,vault,verifier,assertPersistedReserved,casRecordStage)
    }

    /** New local preparation entry: the same EXCLUSIVE captured-preview
     * operation checks readiness and exact immutable bytes before calling
     * reserve. No callback for an uncaptured, failed, busy, altered or retired
     * preview. The owner/write lease is held by the caller throughout.
     * Stable item/upload UUID is durably reserved before any vault bytes.
     */
    suspend fun reserveAndStage(expected:ListingVideoScope,previewIdentity:Any,uploadId:String,
        vault:AndroidListingVideoVault,verifier:ListingVideoFrameVerifier,
        reserve:suspend ()->ListingVideoJournalV2,
        assertPersistedReserved:suspend (ListingVideoJournalV2)->Unit,
        casRecordStage:suspend (ListingVideoJournalV2,ListingVideoDraft)->ListingVideoJournalV2
    ):ListingVideoJournalV2=operation{
        require(matches(expected,previewIdentity) && uploadId==MarketRules.uuid(uploadId))
        check(reservedRaw==null){"Prévia já reservada."}
        val ready=checkNotNull(snapshot){"Prévia indisponível."}
        runInterruptible(Dispatchers.IO){
            active()
            check(identity(ready.file,false)==createdKeys[ready.file]){"Prévia local alterada."}
            val actual=FileInputStream(ready.file).use{measurePreview(it,null,::active)}
            check(actual==ready.proof){"Prévia alterada."}
        }
        active()
        val reserved=reserve()
        require(reserved.scope==expected && reserved.uploadId==uploadId &&
            reserved.phase==ListingVideoJournalPhase.RESERVED)
        active()
        stagePersistedReserved(reserved,vault,verifier,assertPersistedReserved,casRecordStage)
    }

    /** Must already be inside operation(); never acquire its Mutex recursively. */
    private suspend fun stagePersistedReserved(reserved:ListingVideoJournalV2,vault:AndroidListingVideoVault,
        verifier:ListingVideoFrameVerifier,
        assertPersistedReserved:suspend (ListingVideoJournalV2)->Unit,
        casRecordStage:suspend (ListingVideoJournalV2,ListingVideoDraft)->ListingVideoJournalV2
    ):ListingVideoJournalV2 {
        require(reserved.scope==scope && reserved.phase==ListingVideoJournalPhase.RESERVED)
        val raw=reserved.encode();check(reservedRaw==null || reservedRaw==raw)
        reservedRaw=raw
        val ready=checkNotNull(snapshot){"Prévia indisponível."}
        assertPersistedReserved(reserved);active()
        val draft=vault.stage(scope,reserved.uploadId,ready.format,{
            active()
            check(identity(ready.file,false)==createdKeys[ready.file]){"Prévia local alterada."}
            ExactPreviewInput(FileInputStream(ready.file),ready.proof,::active)
        },ListingVideoFrameVerifier{file,format->
            active();verifier.verify(file,format).also{active()}
        })
        active()
        check(draft.byteCount==ready.proof.size && draft.sha256==ready.proof.sha)
        check(vault.verify(scope,draft));active()
        val next=reserved.recordStage(draft)
        val committed=casRecordStage(reserved,draft)
        active();check(committed.encode()==next.encode()){"Preparação local não confirmada."}
        return committed
    }

    /** Revoke before waiting for the IO lease; native codec/provider calls may not
     * respond immediately. Never delete while the actual copy/decoder uses files. */
    private suspend fun retireAndClean() {
        retired.set(true);worker.get()?.cancel(CancellationException("Preview owner retired."))
        withContext(NonCancellable){gate.withLock{withContext(Dispatchers.IO){removeOwnRoot()}}}
    }
    suspend fun close() {watcher.cancel();retireAndClean()}
}

private fun measurePreview(input:InputStream,output:FileOutputStream?,active:()->Unit):PreviewFingerprint {
    val digest=MessageDigest.getInstance("SHA-256");val buffer=ByteArray(PREVIEW_CHUNK)
    var count=0L;var empty=0
    while(true){
        active();val allowed=minOf(buffer.size.toLong(),PREVIEW_MAX-count+1).toInt()
        val n=input.read(buffer,0,allowed);active()
        check(n in -1..allowed)
        if(n<0)break
        if(n==0){check(++empty<=8);continue}
        empty=0;check(count+n<=PREVIEW_MAX){"Vídeo maior que 50 MB."}
        digest.update(buffer,0,n);output?.write(buffer,0,n);count+=n
    }
    active();check(count>0){"Vídeo vazio."}
    return PreviewFingerprint(count,digest.digest().previewHex())
}

/** No seek/skip/reset. The durable vault's bounded copy always reads actual EOF.
 * Detect change to exact pre-reviewed bytes before EOF is returned, never after
 * final rename. If revoked or fingerprint mismatches, this throws and stage fails. */
private class ExactPreviewInput(source:InputStream,private val expected:PreviewFingerprint,
    private val active:()->Unit):FilterInputStream(source) {
    private val digest=MessageDigest.getInstance("SHA-256")
    private var count=0L;private var eof=false
    private fun end():Int {check(count==expected.size && digest.digest().previewHex()==expected.sha){"Prévia alterada."};eof=true;return -1}
    override fun read():Int {
        active();if(eof)return -1
        val n=super.read();active();if(n<0)return end()
        count++;check(count<=expected.size){"Prévia alterada."};digest.update(n.toByte());return n
    }
    override fun read(buffer:ByteArray,offset:Int,length:Int):Int {
        active();if(length==0)return 0;if(eof)return -1
        val n=super.read(buffer,offset,length);active()
        if(n<0)return end()
        check(n>0 && count+n<=expected.size){"Prévia alterada."}
        digest.update(buffer,offset,n);count+=n;return n
    }
    override fun skip(n:Long):Long=throw UnsupportedOperationException()
    override fun markSupported()=false
    override fun mark(readlimit:Int)=Unit
    override fun reset():Unit=throw UnsupportedOperationException()
}
