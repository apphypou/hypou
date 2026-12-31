package app.hypou.comms

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

/** Manifest-instantiated, nonexported provider, one private cache subdirectory. */
class HypouChatCameraFileProvider:FileProvider()

internal object ChatCameraPaths {
    const val DIRECTORY="hypou-comms-photo-capture-v1"
    const val PATH_NAME="camera-output"
    const val CAP=15L*1024*1024
    private val name=Regex("capture-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg")
    fun validName(value:String)=name.matches(value)
    fun authority(context:Context)=context.packageName+".hypou.comms.camera"
    fun validUri(context:Context,uri:Uri)=uri.scheme=="content" && uri.authority==authority(context) &&
        uri.encodedAuthority==authority(context) && uri.query==null && uri.fragment==null &&
        uri.pathSegments.let{it.size==2 && it[0]==PATH_NAME && validName(it[1]) && uri.encodedPath=="/$PATH_NAME/${it[1]}"}
}

/** Pinned ActivityResultContracts.TakePicture already emits ACTION_IMAGE_CAPTURE
 * and EXTRA_OUTPUT. Add exactly one URI's temporary grant (no prefix/persistable,
 * no arbitrary file URI, no direct camera permission). */
internal class ChatPhotoTakePicture:ActivityResultContracts.TakePicture() {
    override fun createIntent(context:Context,input:Uri):Intent {
        require(ChatCameraPaths.validUri(context,input))
        return super.createIntent(context,input).apply {
            clipData=ClipData.newRawUri("Foto",input)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }
}

private enum class CameraPathKind { MISSING, REGULAR, DIRECTORY, OTHER }
private fun kind(file:File):CameraPathKind {
    val stat=try{Os.lstat(file.path)}catch(e:ErrnoException){
        if(e.errno==OsConstants.ENOENT)return CameraPathKind.MISSING
        throw e
    }
    return when {
        OsConstants.S_ISREG(stat.st_mode)->CameraPathKind.REGULAR
        OsConstants.S_ISDIR(stat.st_mode)->CameraPathKind.DIRECTORY
        else -> CameraPathKind.OTHER
    }
}

/** No reading/writing after a stale resource token. These exact operations
 * are private; live callers are serialized by ChatCameraResourceFence under
 * the same process monitor as allocation, startup orphan cleanup is separate. */
private fun exactOutput(app:Context,root:File,file:File,uri:Uri)=
    ChatCameraPaths.validName(file.name) && file.parentFile==root &&
        root.name==ChatCameraPaths.DIRECTORY && root.parentFile==app.cacheDir.canonicalFile &&
        root.canonicalFile==root.absoluteFile && kind(root)==CameraPathKind.DIRECTORY &&
        file.canonicalFile==file.absoluteFile && ChatCameraPaths.validUri(app,uri) &&
        uri.pathSegments.last()==file.name

private fun revokeOutput(app:Context,uri:Uri):Boolean=try {
    if(!ChatCameraPaths.validUri(app,uri))false else{
        app.revokeUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        true
    }
}catch(_:Exception){false}

private fun unlinkOutput(app:Context,root:File,file:File,uri:Uri):Boolean=try {
    if(!exactOutput(app,root,file,uri))false else when(kind(file)){
        CameraPathKind.MISSING -> true
        CameraPathKind.REGULAR -> file.delete() && kind(file)==CameraPathKind.MISSING
        else -> false
    }
}catch(_:Exception){false}

/** Own exactly the new output URI/file. Never expose paths or raw data in
 * messages, never copy to MediaStore/external files, never adopt old files. */
internal class ChatCameraOutput internal constructor(private val app:Context,
    private val root:File,private val file:File,val uri:Uri,
    private val fence:ChatCameraResourceFence):ChatCameraResource {
    override fun revokeGrant()=fence.revoke{revokeOutput(app,uri)}
    override fun discard()=fence.discard({revokeOutput(app,uri)},{unlinkOutput(app,root,file,uri)})
    override fun hasBoundedOutput()=fence.bounded{
        try{exactOutput(app,root,file,uri) && kind(file)==CameraPathKind.REGULAR &&
            file.length() in 1L..ChatCameraPaths.CAP}catch(_:Exception){false}
    }
}

/** Dormant, process-local store. On the first explicit capture in a new
 * process, revoke and remove exact orphan names from this one private
 * namespace before allocating. No old photo is ever returned/adopted.
 * Unknown files/symlinks or failed cleanup hold allocation. */
internal class ChatCameraOutputStore(context:Context) {
    private val app=context.applicationContext
    private val root=File(app.cacheDir.canonicalFile,ChatCameraPaths.DIRECTORY)
    private companion object {
        val guard=Any()
        val swept=mutableSetOf<String>()
        val active=ChatCameraRootFence()
    }
    private fun verifyRoot() {
        check(root.canonicalFile==root.absoluteFile && root.parentFile==app.cacheDir.canonicalFile)
        if(kind(root)==CameraPathKind.MISSING)check(root.mkdir())
        check(kind(root)==CameraPathKind.DIRECTORY && root.canonicalFile==root.absoluteFile)
    }
    private fun outputUri(file:File):Uri {
        check(file.parentFile==root && file.canonicalFile==file.absoluteFile && ChatCameraPaths.validName(file.name))
        val uri=FileProvider.getUriForFile(app,ChatCameraPaths.authority(app),file)
        check(ChatCameraPaths.validUri(app,uri) && uri.pathSegments.last()==file.name)
        return uri
    }
    // Only startup sweep under guard, no live token and no output object
    // exposed. Never call a tracked resource with a fake admission.
    private fun cleanupOrphan(file:File):Boolean {
        val uri=outputUri(file)
        val revoked=revokeOutput(app,uri)
        val deleted=unlinkOutput(app,root,file,uri)
        return revoked && deleted
    }
    fun allocate():ChatCameraOutput=synchronized(guard) {
        verifyRoot()
        if(root.path !in swept){
            val existing=checkNotNull(root.listFiles())
            check(existing.size<=32 && existing.all{f->ChatCameraPaths.validName(f.name) && f.canonicalFile==f.absoluteFile && kind(f)==CameraPathKind.REGULAR})
            check(existing.all(::cleanupOrphan))
            swept.add(root.path)
        }
        // Across every form/gate in this process, no new allocation until the
        // prior exact output's grant revocation and unlink are BOTH confirmed.
        val ticket=checkNotNull(active.reserve(root.path)){"Captura anterior ainda indisponível."}
        var file:File?=null
        var created=false
        try{
            val candidate=File(root,"capture-"+UUID.randomUUID().toString()+".jpg")
            file=candidate
            // Never delete a collision. Only a successful create owns this file.
            check(candidate.createNewFile())
            created=true
            check(kind(candidate)==CameraPathKind.REGULAR && candidate.canonicalFile==candidate.absoluteFile)
            ChatCameraOutput(app,root,candidate,outputUri(candidate),
                ChatCameraResourceFence(guard,{active.owns(ticket)},{active.complete(ticket)}))
        }catch(e:Exception){
            // No external grant was issued. Release only if no file was created
            // or exact new-file cleanup is confirmed; otherwise retain the
            // process fence even if the originating form is already disposed.
            val candidate=file
            val cleared=try{
                if(candidate==null)true
                else if(candidate.canonicalFile!=candidate.absoluteFile)false
                else if(!created)kind(candidate)==CameraPathKind.MISSING
                else kind(candidate)==CameraPathKind.REGULAR && candidate.delete() && kind(candidate)==CameraPathKind.MISSING
            }catch(_:Exception){false}
            if(cleared)check(active.complete(ticket))
            throw e
        }
    }
}
internal fun newChatCameraGate(context:Context,current:()->Boolean):ChatCameraCaptureGate<ChatCameraOutput> {
    val store=ChatCameraOutputStore(context)
    return ChatCameraCaptureGate(current,{SystemClock.elapsedRealtime()},store::allocate)
}
