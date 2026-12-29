package app.hypou.market

import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Dormant Android owner-wide operation fence. This uses the SAME private
 * hypou-market-v1/<owner> directory as MarketFileStore but a separate stable
 * lock inode. Neither listing records nor photos are read or written here.
 *
 * Supply only the app's noBackupFilesDir, never a user-selected/public root.
 * Future activation is for Android API27+ (java.nio no-follow metadata).
 * Missing NIO capability fails closed if invoked on an older platform.
 * The root is canonicalized and descendant aliases/symlinks are refused;
 * app-private cooperating clients must never replace or delete the lock inode.
 * This is not an OS-level sandbox against an adversarial same-UID process.
 *
 * All future participating clients acquire it BEFORE any existing short store
 * or vault lock. No recursive acquisition, background retry, or queue. A
 * complete active path still needs shared participation and server CAS.
 */
internal class AndroidListingOwnerOperationGate(private val appPrivateRoot:File) {
    internal companion object {
        const val LOCK_NAME=".listing-operation-v2.lock"
        private const val MAX_MILLIS=900_000L // finite and reviewed per future operation
        // POSIX locks may be process-scoped: opening and closing another FD
        // for the same inode can release an existing lock on some systems.
        // Reserve the canonical path before opening ANY competing local FD.
        // The OS lock still provides inter-process exclusion.
        private val localGuard=Any()
        private val localHeld=mutableSetOf<String>()
        private fun claimLocal(path:String)=synchronized(localGuard){localHeld.add(path)}
        private fun releaseLocal(path:String){synchronized(localGuard){check(localHeld.remove(path))}}
    }

    private enum class PathKind { MISSING, DIRECTORY, REGULAR, OTHER }

    // File.exists and canonicalFile are insufficient for dangling links. Read
    // the path's own attributes, never the link target, and distinguish genuinely
    // missing from an inaccessible or unsupported path. No network or content.
    private fun pathKind(path:File):PathKind {
        val a=try { Files.readAttributes(path.toPath(),BasicFileAttributes::class.java,LinkOption.NOFOLLOW_LINKS) }
            catch(_:NoSuchFileException){return PathKind.MISSING}
        return when {
            a.isSymbolicLink -> PathKind.OTHER
            a.isDirectory -> PathKind.DIRECTORY
            a.isRegularFile -> PathKind.REGULAR
            else -> PathKind.OTHER
        }
    }

    private fun exactDirectory(path:File) {
        check(path.canonicalFile==path.absoluteFile)
        when(pathKind(path)){
            PathKind.DIRECTORY -> Unit
            PathKind.MISSING -> check(path.mkdir() || pathKind(path)==PathKind.DIRECTORY)
            else -> error("Diretório privado indisponível.")
        }
        check(path.canonicalFile==path.absoluteFile && pathKind(path)==PathKind.DIRECTORY)
    }

    private fun lockPath(owner:String):File {
        require(owner==MarketRules.uuid(owner))
        val privateRoot=appPrivateRoot.canonicalFile
        check(privateRoot.isDirectory)
        val root=File(privateRoot,"hypou-market-v1")
        exactDirectory(root)
        val member=File(root,owner)
        exactDirectory(member)
        return File(member,LOCK_NAME).also {
            check(it.canonicalFile==it.absoluteFile && pathKind(it) in setOf(PathKind.MISSING,PathKind.REGULAR))
        }
    }

    /**
     * Immediate tryLock on IO; no blocking lock wait. Keep acquisition, suspend
     * block and release in the same lexical IO scope so cancellation during a
     * dispatcher handoff cannot strand a lock. The bounded callback must use
     * structured cooperative cancellation; we never force-release if it hangs.
     * A result other than Completed never authorizes a write or retry.
     */
    suspend fun <T> run(scope:ListingVideoScope,timeoutMillis:Long,
        isCurrent:()->Boolean,block:suspend (ListingOwnerOperationLease)->T):ListingOwnerOperationResult<T> {
        require(timeoutMillis in 1L..MAX_MILLIS)
        return withContext(Dispatchers.IO) {
            currentCoroutineContext().ensureActive()
            if(!isCurrent())return@withContext ListingOwnerOperationResult.LeaseClosed
            val path=try { lockPath(scope.owner) }
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(_:LinkageError){return@withContext ListingOwnerOperationResult.Unavailable}
                catch(_:Exception){return@withContext ListingOwnerOperationResult.Unavailable}
            val localPath=path.absolutePath
            if(!claimLocal(localPath))return@withContext ListingOwnerOperationResult.Busy
            try {
                currentCoroutineContext().ensureActive()
                if(!isCurrent())return@withContext ListingOwnerOperationResult.LeaseClosed
                val handle=try { RandomAccessFile(path,"rw") }
                    catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(_:Exception){return@withContext ListingOwnerOperationResult.Unavailable}
                handle.use { opened ->
                    val lock=try { opened.channel.tryLock() }
                        catch(_:OverlappingFileLockException){return@use ListingOwnerOperationResult.Busy}
                        catch(e:kotlinx.coroutines.CancellationException){throw e}
                        catch(_:Exception){return@use ListingOwnerOperationResult.Unavailable}
                    if(lock==null)return@use ListingOwnerOperationResult.Busy
                    try {
                        currentCoroutineContext().ensureActive()
                        val exact=try { path.canonicalFile==path.absoluteFile && pathKind(path)==PathKind.REGULAR }
                            catch(e:kotlinx.coroutines.CancellationException){throw e}
                            catch(_:LinkageError){false}
                            catch(_:Exception){false}
                        if(!exact)return@use ListingOwnerOperationResult.Unavailable
                        if(!isCurrent())return@use ListingOwnerOperationResult.LeaseClosed
                        val lease=HeldListingOwnerOperationLease(scope){lock.isValid && isCurrent()}
                        try {
                            withTimeoutOrNull(timeoutMillis) {
                                currentCoroutineContext().ensureActive()
                                if(!lease.isCurrent(scope))return@withTimeoutOrNull ListingOwnerOperationResult.LeaseClosed
                                val value=block(lease)
                                currentCoroutineContext().ensureActive()
                                if(lease.isCurrent(scope)) ListingOwnerOperationResult.Completed(value)
                                else ListingOwnerOperationResult.LeaseClosed
                            } ?: ListingOwnerOperationResult.TimedOut
                        } finally {
                            lease.retire()
                        }
                    } finally {
                        // Do NOT delete path. Java releases the OS lock on channel
                        // close as well; a release/close failure propagates uncertain.
                        lock.release()
                    }
                }
            } finally {
                releaseLocal(localPath)
            }
        }
    }
}

internal sealed interface ListingOwnerOperationResult<out T> {
    data object Busy:ListingOwnerOperationResult<Nothing>
    data object Unavailable:ListingOwnerOperationResult<Nothing>
    data object LeaseClosed:ListingOwnerOperationResult<Nothing>
    data object TimedOut:ListingOwnerOperationResult<Nothing>
    data class Completed<T>(val value:T):ListingOwnerOperationResult<T>
}

/**
 * Volatile, exact route/scope witness. It must not escape into a detached job;
 * becomes unusable after operation completion, owner change or lock loss.
 * This is only a local ownership fence, never proof of a remote receipt.
 */
internal sealed interface ListingOwnerOperationLease {
    val scope:ListingVideoScope
    fun isCurrent(expected:ListingVideoScope):Boolean
}
private class HeldListingOwnerOperationLease(
    override val scope:ListingVideoScope,private val valid:()->Boolean
):ListingOwnerOperationLease {
    private val open=MutableStateFlow(true)
    override fun isCurrent(expected:ListingVideoScope):Boolean =
        expected==scope && open.value && valid() && open.value
    fun retire(){open.value=false}
}
