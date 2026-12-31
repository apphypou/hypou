package app.hypou.comms

import android.content.Context
import android.os.Process
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructStat
import java.io.File
import java.io.FileDescriptor
import java.util.UUID

/** Dedicated same-UID cache namespace. No public URI, MediaStore or external path. */
internal object PrivateVoicePaths {
    const val DIRECTORY="hypou-comms-voice-capture-v2"
    const val CAP=10*1024*1024
    private val name=Regex("capture-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.m4a")
    fun validName(value:String)=name.matches(value)
}
private fun statOrMissing(path:File):StructStat? = try{Os.lstat(path.path)}catch(e:ErrnoException){
    if(e.errno==OsConstants.ENOENT)null else throw e
}
private data class VoiceInode(val dev:Long,val ino:Long,val uid:Int) {
    fun same(s:StructStat)=s.st_dev==dev && s.st_ino==ino && s.st_uid==uid
}
private fun identity(s:StructStat)=VoiceInode(s.st_dev,s.st_ino,s.st_uid)
private fun regular(s:StructStat)=OsConstants.S_ISREG(s.st_mode) && s.st_uid==Process.myUid() && s.st_nlink==1L
private fun exactRoot(root:File,cache:File,rootId:VoiceInode):Boolean {
    if(root.name!=PrivateVoicePaths.DIRECTORY || root.parentFile!=cache ||
        root.canonicalFile!=root.absoluteFile)return false
    val s=statOrMissing(root) ?:return false
    return rootId.same(s) && OsConstants.S_ISDIR(s.st_mode) && s.st_uid==Process.myUid()
}

/**
 * Exact inode and FD, retained until recorder+metadata are released. The
 * recorder receives this already-open descriptor, never reopens a mutable path.
 * Cleanup refuses path replacement and distinguishes ENOENT from unknown.
 * Callers use one shared capture arbiter and never invoke this while recorder
 * or retriever still owns a native reference to the descriptor.
 */
internal class AndroidPrivateVoiceOutput internal constructor(
    private val lock:Any,private val root:File,private val cache:File,
    private val rootStat:StructStat,private val output:File,private val createdStat:StructStat,
    descriptor:FileDescriptor,private val admitted:()->Boolean,private val complete:()->Boolean
) {
    private val rootId=identity(rootStat)
    private val fileId=identity(createdStat)
    private var fd:FileDescriptor?=descriptor
    private var disposed=false
    private fun exactRootNow()=exactRoot(root,cache,rootId)
    private fun exactPathNow():StructStat? {
        check(exactRootNow() && output.parentFile==root && PrivateVoicePaths.validName(output.name) &&
            output.canonicalFile==output.absoluteFile)
        val s=statOrMissing(output) ?:return null
        check(regular(s) && fileId.same(s))
        return s
    }
    private fun exactFd():FileDescriptor {
        check(!disposed && admitted())
        val descriptor=checkNotNull(fd)
        val s=Os.fstat(descriptor)
        check(regular(s) && fileId.same(s))
        checkNotNull(exactPathNow())
        return descriptor
    }
    /** Borrow exact FD for recorder/retriever; do not close or retain beyond this operation. */
    fun borrowDescriptor():FileDescriptor=synchronized(lock){exactFd()}

    /** Bounded exact local bytes after stop; zero partial/invalid buffer before failure. */
    fun readCompleted():ByteArray=synchronized(lock){
        val descriptor=exactFd()
        val length=Os.fstat(descriptor).st_size
        require(length in 1L..PrivateVoicePaths.CAP.toLong())
        check(Os.lseek(descriptor,0L,OsConstants.SEEK_SET)==0L)
        val bytes=ByteArray(length.toInt())
        var transferred=false
        try {
            var used=0
            while(used<bytes.size){
                val count=Os.read(descriptor,bytes,used,bytes.size-used)
                check(count in 1..(bytes.size-used));used+=count
            }
            val extra=ByteArray(1)
            try{check(Os.read(descriptor,extra,0,1)==0)}finally{extra.fill(0)}
            check(exactFd()===descriptor && Os.fstat(descriptor).st_size==length)
            transferred=true;bytes
        }finally{if(!transferred)bytes.fill(0)}
    }
    fun discard():Boolean=synchronized(lock) {
        if(disposed)return@synchronized true
        if(!admitted())return@synchronized false
        try {
            // Even a replaced path must not prevent closing our exact old FD.
            fd?.let{descriptor->
                val s=Os.fstat(descriptor)
                check(fileId.same(s))
                Os.close(descriptor);fd=null
            }
            val live=exactPathNow()
            if(live!=null){Os.unlink(output.path);check(exactRootNow() && statOrMissing(output)==null)}
            if(!complete())return@synchronized false
            disposed=true;true
        }catch(e:java.util.concurrent.CancellationException){throw e}
         catch(_:Exception){false}
    }
}

/** One process root reservation. Allocation only after explicit admitted voice
 * action. On startup, bounded exact synthetic orphans in this exclusive root
 * are unlinked, never adopted. Unknown occupants hold allocation. */
internal class VoiceOutputAllocationProblem(val cleanupConfirmed:Boolean):IllegalStateException("Local voice output unavailable.")
internal class AndroidPrivateVoiceStore(context:Context) {
    private val cache=context.applicationContext.cacheDir.canonicalFile
    private val root=File(cache,PrivateVoicePaths.DIRECTORY)
    private companion object {
        val lock=Any()
        val swept=mutableMapOf<String,VoiceInode>()
        val active=ChatCameraRootFence()
    }
    private fun rootStat():StructStat {
        check(root.canonicalFile==root.absoluteFile && root.parentFile==cache)
        if(statOrMissing(root)==null)check(root.mkdir())
        val s=checkNotNull(statOrMissing(root))
        check(root.canonicalFile==root.absoluteFile && OsConstants.S_ISDIR(s.st_mode) && s.st_uid==Process.myUid())
        return s
    }
    fun allocate():AndroidPrivateVoiceOutput=synchronized(lock){
        val r=try{rootStat()}catch(e:java.util.concurrent.CancellationException){throw e}catch(_:Exception){throw VoiceOutputAllocationProblem(true)}
        val rId=identity(r)
        val token=active.reserve(root.path) ?:throw VoiceOutputAllocationProblem(true)
        var descriptor:FileDescriptor?=null
        var created:File?=null
        var known:StructStat?=null
        var definiteCollision=false
        try {
            if(swept[root.path]!=rId){
                val entries=checkNotNull(root.listFiles())
                check(entries.size<=32)
                val inspected=entries.map{entry->
                    check(entry.parentFile==root && PrivateVoicePaths.validName(entry.name) && entry.canonicalFile==entry.absoluteFile)
                    val prior=checkNotNull(statOrMissing(entry));check(regular(prior));entry to identity(prior)
                }
                for((entry,prior) in inspected){
                    check(exactRoot(root,cache,rId) && statOrMissing(entry)?.let{regular(it) && prior.same(it)}==true)
                    Os.unlink(entry.path)
                    check(exactRoot(root,cache,rId) && statOrMissing(entry)==null)
                }
                swept[root.path]=rId
            }
            val file=File(root,"capture-"+UUID.randomUUID()+".m4a")
            check(file.canonicalFile==file.absoluteFile && exactRoot(root,cache,rId))
            // Mode 0600, never open an existing file, never follow a symlink.
            created=file
            val fd=try { Os.open(file.path,OsConstants.O_CREAT or OsConstants.O_EXCL or
                OsConstants.O_NOFOLLOW or OsConstants.O_CLOEXEC or OsConstants.O_RDWR,384) }
            catch(e:ErrnoException){if(e.errno==OsConstants.EEXIST)definiteCollision=true;throw e}
            descriptor=fd
            val s=Os.fstat(fd);known=s
            check(regular(s) && exactRoot(root,cache,rId) && statOrMissing(file)?.let{regular(it) && identity(s).same(it)}==true)
            AndroidPrivateVoiceOutput(lock,root,cache,r,file,s,fd,{active.owns(token)},{active.complete(token)})
        }catch(e:Exception){
            // If an allocation is known to be ours, clean only its exact inode.
            // Unknown creation/close must not free reservation or delete foreign bytes.
            val safe=try {
                val fd=descriptor;val file=created;val s=known
                if(fd!=null){Os.close(fd);descriptor=null}
                when {
                    file==null -> true
                    definiteCollision -> true
                    !exactRoot(root,cache,rId) -> false
                    statOrMissing(file)==null -> true
                    s==null || !regular(s) -> false
                    else -> {
                        val now=checkNotNull(statOrMissing(file))
                        if(!regular(now) || !identity(s).same(now))false
                        else {Os.unlink(file.path);exactRoot(root,cache,rId) && statOrMissing(file)==null}
                    }
                }
            }catch(_:Exception){false}
            if(safe)check(active.complete(token))
            if(e is java.util.concurrent.CancellationException)throw e
            throw VoiceOutputAllocationProblem(safe)
        }
    }
}
