package app.hypou.market

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal sealed interface ListingVideoFrameEvidence {
    data class Decoded(val width:Int,val height:Int):ListingVideoFrameEvidence
    data object Unknown:ListingVideoFrameEvidence
}
/** The future Android implementation must decode an actual drawable frame from these exact bytes.
 * Metadata-only proof, a missing decoder or unsupported input must return Unknown. */
internal fun interface ListingVideoFrameVerifier {
    fun verify(file:File,format:ListingVideoFormat):ListingVideoFrameEvidence
}

/** Android host supplies its own application noBackupFilesDir. No media provider, token or URI
 * belongs in this store. All blocking source/decoder work is on IO and must honor interruption. */
internal class AndroidListingVideoVault(appPrivateRoot:File):ListingVideoChunkSource {
    private val root=File(appPrivateRoot.canonicalFile,"hypou-listing-video-v1")
    private companion object {
        const val MAX=52_428_800L
        const val CHUNK=65_536
        val gate=Mutex()
        val hex="0123456789abcdef"
        val uuid=Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    }
    private data class Measured(val size:Long,val digest:String)
    private fun ByteArray.hexString()=buildString(size*2){for(b in this@hexString){val x=b.toInt() and 255;append(hex[x ushr 4]);append(hex[x and 15])}}
    private fun safe(parent:File,name:String):File = File(parent,name).also{check(it.canonicalFile==it.absoluteFile)}
    private fun directory(file:File):File {check(file.isDirectory || file.mkdir());check(file.canonicalFile==file.absoluteFile);return file}
    private fun itemDirectory(scope:ListingVideoScope):File {
        val project=MessageDigest.getInstance("SHA-256").digest(scope.origin.encodeToByteArray()).hexString()
        return directory(safe(directory(safe(directory(safe(directory(root),project)),scope.owner)),scope.item))
    }
    private suspend fun <T> locked(scope:ListingVideoScope,block:(File,()->Unit)->T):T = gate.withLock {
        val context=currentCoroutineContext();context.ensureActive()
        runInterruptible(Dispatchers.IO) {
            context.ensureActive()
            val dir=itemDirectory(scope)
            RandomAccessFile(safe(dir,"lock"),"rw").use{fd->fd.channel.lock().use{
                context.ensureActive();block(dir){context.ensureActive()}
            }}
        }
    }
    private fun measure(input:InputStream,output:OutputStream?,active:()->Unit):Measured {
        val digest=MessageDigest.getInstance("SHA-256");val buffer=ByteArray(CHUNK)
        var size=0L;var empty=0
        while(true){active();val allowed=minOf(buffer.size.toLong(),MAX-size+1L).toInt()
            val n=input.read(buffer,0,allowed);check(n in -1..allowed)
            if(n<0)break
            if(n==0){check(++empty<=8){"Leitura de vídeo interrompida."};continue}
            empty=0;check(size+n<=MAX){"Vídeo maior que 50 MB."}
            digest.update(buffer,0,n);output?.write(buffer,0,n);size+=n
        }
        active();check(size>0){"Vídeo vazio."};return Measured(size,digest.digest().hexString())
    }
    private fun metadata(draft:ListingVideoDraft)="v1\n${draft.format.mime}\n${draft.byteCount}\n${draft.sha256}\n"
    private fun readDraft(dir:File,id:String,active:()->Unit):ListingVideoDraft {
        check(dir.isDirectory)
        val meta=safe(dir,"draft");check(meta.isFile && meta.length() in 1L..256L)
        val text=FileInputStream(meta).use{stream->val bytes=ByteArray(257);var count=0
            while(count<bytes.size){active();val n=stream.read(bytes,count,bytes.size-count);if(n<0)break;check(n>0);count+=n}
            check(count in 1..256);bytes.copyOf(count).decodeToString(throwOnInvalidSequence=true)
        }
        val fields=text.split('\n');check(fields.size==5 && fields[0]=="v1" && fields[4].isEmpty())
        val format=ListingVideoFormat.fromMime(fields[1]) ?:error("Formato local inválido.")
        val draft=ListingVideoDraft(id,format,fields[2].toLong(),fields[3],true)
        check(text==metadata(draft))
        val blob=safe(dir,"bytes");check(blob.isFile && blob.length()==draft.byteCount)
        val measured=FileInputStream(blob).use{measure(it,null,active)}
        check(measured.size==draft.byteCount && measured.digest==draft.sha256){"Vídeo local alterado."}
        return draft
    }
    private fun cleanup(dir:File) {
        if(!dir.exists())return
        for(name in listOf("bytes","draft")){val file=safe(dir,name);check(!file.exists() || file.delete())}
        check(dir.delete())
    }
    suspend fun stage(scope:ListingVideoScope,id:String,format:ListingVideoFormat,
        open:()->InputStream,verifier:ListingVideoFrameVerifier):ListingVideoDraft {
        require(uuid.matches(id))
        return locked(scope){dir,active ->
            val target=safe(dir,id)
            val temp=File.createTempFile("video-",".tmp",dir)
            try {
                check(temp.delete() && temp.mkdir())
                val blob=safe(temp,"bytes")
                val measured=open().use{input->FileOutputStream(blob).use{out->
                    measure(input,out,active).also{out.fd.sync()}
                }}
                active()
                val frame=verifier.verify(blob,format)
                check(frame is ListingVideoFrameEvidence.Decoded && frame.width>0 && frame.height>0){"Não foi possível verificar um quadro do vídeo."}
                active()
                val after=FileInputStream(blob).use{measure(it,null,active)}
                check(measured==after){"Vídeo local alterado durante a verificação."}
                val draft=ListingVideoDraft(id,format,measured.size,measured.digest,true)
                if(target.exists()) {
                    val previous=readDraft(target,id,active)
                    check(previous==draft){"Vídeo de outra tentativa. Selecione novamente."}
                    previous
                } else {
                    FileOutputStream(safe(temp,"draft")).use{it.write(metadata(draft).encodeToByteArray());it.fd.sync()}
                    active();check(temp.renameTo(target)){"Não foi possível confirmar a gravação local."}
                    draft
                }
            } finally {if(temp.isFile)check(temp.delete()) else cleanup(temp)}
        }
    }
    suspend fun verify(scope:ListingVideoScope,expected:ListingVideoDraft):Boolean=locked(scope){dir,active ->
        val target=safe(dir,expected.uploadId)
        target.exists() && readDraft(target,expected.uploadId,active)==expected
    }
    /** In future, the normal upload lane streams this verified private file; no file/URI escapes. */
    suspend fun <T> withVerifiedInput(scope:ListingVideoScope,expected:ListingVideoDraft,
        consume:(InputStream)->T):T=locked(scope){dir,active ->
        val target=safe(dir,expected.uploadId)
        check(readDraft(target,expected.uploadId,active)==expected)
        active();FileInputStream(safe(target,"bytes")).use{consume(it)}.also{active()}
    }
    /** Retain the normal vault locks and one exact open file descriptor for the whole
     * suspending consumer. The caller must consume through verified EOF or this fails.
     * Consumer must not invoke other vault operations while holding this lease. */
    override suspend fun readVerified(scope:ListingVideoScope,expected:ListingVideoDraft,
        consumer:suspend (ListingVideoChunkReader)->Unit):Unit=gate.withLock {
        val context=currentCoroutineContext();context.ensureActive()
        var lockFile:RandomAccessFile?=null
        var fileLock:FileLock?=null
        var input:FileInputStream?=null
        var reader:VerifiedReader?=null
        try {
            // Resource references are assigned in the IO block before a cancellable
            // dispatcher return; the outer finally owns them even on cancellation.
            runInterruptible(Dispatchers.IO) {
                context.ensureActive()
                val dir=itemDirectory(scope)
                val local=RandomAccessFile(safe(dir,"lock"),"rw");lockFile=local
                fileLock=local.channel.lock()
                context.ensureActive()
                val target=safe(dir,expected.uploadId)
                check(readDraft(target,expected.uploadId){context.ensureActive()}==expected)
                val opened=FileInputStream(safe(target,"bytes"));input=opened
                // Rehash the same FD subsequently consumed, not a separately opened path.
                val measured=measure(opened,null){context.ensureActive()}
                check(measured.size==expected.byteCount && measured.digest==expected.sha256)
                opened.channel.position(0L);context.ensureActive()
            }
            context.ensureActive()
            val lease=VerifiedReader(checkNotNull(input),expected,context);reader=lease
            consumer(lease)
            context.ensureActive();lease.finish()
        } finally {
            withContext(NonCancellable) {
                try {
                    val lease=reader
                    if(lease!=null)lease.retire()
                    else withContext(Dispatchers.IO){input?.close()}
                } finally {
                    withContext(Dispatchers.IO) {
                        try{fileLock?.release()}finally{lockFile?.close()}
                    }
                }
            }
        }
    }

    private inner class VerifiedReader(private val input:FileInputStream,
        private val expected:ListingVideoDraft,private val leaseContext:CoroutineContext):ListingVideoChunkReader {
        private val active=AtomicBoolean(true)
        private val busy=AtomicBoolean(false)
        private val broken=AtomicBoolean(false)
        private val reading=Mutex()
        private val digest=MessageDigest.getInstance("SHA-256")
        private var count=0L
        private var eof=false

        override suspend fun read(buffer:ByteArray,offset:Int,length:Int):Int {
            try {
                require(offset>=0 && offset<=buffer.size && length in 1..CHUNK && length<=buffer.size-offset)
                currentCoroutineContext().ensureActive();leaseContext.ensureActive()
                check(active.get() && !broken.get() && busy.compareAndSet(false,true))
                try {
                    return reading.withLock {
                        val caller=currentCoroutineContext()
                        caller.ensureActive();leaseContext.ensureActive();check(active.get() && !broken.get())
                        runInterruptible(Dispatchers.IO) {
                            caller.ensureActive();leaseContext.ensureActive();check(active.get() && !broken.get())
                            if(eof)return@runInterruptible -1
                            // One-byte overrun probe only; never emit bytes above the planned length.
                            val allowed=minOf(length.toLong(),expected.byteCount-count+1L).toInt()
                            val n=input.read(buffer,offset,allowed)
                            check(n in -1..allowed && n!=0)
                            caller.ensureActive();leaseContext.ensureActive();check(active.get() && !broken.get())
                            if(n<0) {
                                check(count==expected.byteCount && digest.digest().hexString()==expected.sha256){"Vídeo local alterado."}
                                eof=true
                            } else {
                                check(count+n<=expected.byteCount){"Vídeo local alterado."}
                                digest.update(buffer,offset,n);count+=n
                            }
                            n
                        }
                    }
                } finally {busy.set(false)}
            } catch(e:Throwable){broken.set(true);throw e}
        }

        suspend fun finish() {
            active.set(false)
            check(!busy.get()){"Leitura ainda em andamento."}
            reading.withLock {
                leaseContext.ensureActive()
                check(!broken.get() && eof && count==expected.byteCount){"Leitura de vídeo não confirmada."}
            }
        }
        suspend fun retire() {
            active.set(false)
            // Close to interrupt a late read, then wait for the read critical section
            // before releasing the vault/file lock. The outer finally is NonCancellable.
            try{withContext(Dispatchers.IO){input.close()}}
            finally{reading.withLock {}}
        }
    }

    /** Call only after the owner journal has retired the exact local attempt. No remote deletion. */
    suspend fun discard(scope:ListingVideoScope,expected:ListingVideoDraft):Boolean=locked(scope){dir,active ->
        val target=safe(dir,expected.uploadId)
        if(!target.exists())false else {
            check(readDraft(target,expected.uploadId,active)==expected)
            active();cleanup(target);true
        }
    }
}
