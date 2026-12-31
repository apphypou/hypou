package app.hypou.comms

import java.net.URI
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Opaque local payload. Compose never receives the signed URL or bearer.
 * Bytes are owned until exact playback release; in-flight borrows defer wipe.
 * A local credential comparator never refreshes or performs network I/O. */
internal class ChatPrivatePlayback(
    val kind:String,val mime:String,bytes:ByteArray,
    private val route:()->Boolean,private val localCredential:suspend ()->Boolean
){
    private val alive=AtomicBoolean(true)
    private val owned=ChatDraftPayload(bytes)
    fun current():Boolean {
        if(!alive.get())return false
        val ok=try{route()}catch(e:CancellationException){retire();throw e}catch(_:Exception){false}
        if(!ok)retire()
        return ok && alive.get()
    }
    suspend fun valid():Boolean {
        if(!current())return false
        val ok=try {localCredential() && current()}
        catch(e:CancellationException){retire();throw e}
        catch(_:Exception){false}
        if(!ok)retire()
        return ok
    }
    suspend fun <T:Any> borrow(block:suspend (ByteArray)->T):T? {
        if(!valid())return null
        return owned.borrow {bytes->if(!valid())throw CancellationException("Mídia local indisponível.") else block(bytes)}
    }
    fun retire(){alive.set(false);owned.retire()}
}
internal class ChatSignedPlaybackUri private constructor(val uri:URI,val objectPath:String) {
    companion object {
    fun validate(base:URI,objectPath:String,relative:String):ChatSignedPlaybackUri {
        require(base.scheme=="https" && base.host!=null && base.userInfo==null && base.port in listOf(-1,443) &&
            base.path in listOf("","/") && base.query==null && base.fragment==null)
        val parts=objectPath.split('/')
        require(parts.size==3 && ChatMediaRules().ownedObject("chat-media-private:"+objectPath,parts[0],parts[1])==objectPath)
        val u=URI(relative)
        require(relative.length<=8192 && u.scheme==null && u.rawAuthority==null &&
            u.rawPath=="/object/sign/chat-media-private/"+objectPath && u.rawFragment==null)
        val query=checkNotNull(u.rawQuery)
        // Storage signed object URL carries exactly one opaque URL-safe token.
        // Never forward a second parameter, another origin or redirect.
        require(Regex("token=[A-Za-z0-9._~-]{1,8000}").matches(query))
        val exact=base.resolve("/storage/v1"+u.toASCIIString())
        require(exact.scheme=="https" && exact.rawAuthority==base.rawAuthority &&
            exact.rawPath=="/storage/v1/object/sign/chat-media-private/"+objectPath &&
            exact.rawQuery==query && exact.rawFragment==null)
        return ChatSignedPlaybackUri(exact,objectPath)
    }
    }
}
internal object ChatPrivatePlaybackRules {
    fun signed(base:URI,objectPath:String,relative:String)=ChatSignedPlaybackUri.validate(base,objectPath,relative)
    fun cap(kind:String):Int=when(kind){
        "image"->ChatAttachmentLocalRead.JPEG_CAP
        "audio"->ChatAttachmentLocalRead.AUDIO_CAP
        "video"->ChatAttachmentLocalRead.VIDEO_CAP
        else->error("Mídia local indisponível.")
    }
    fun mime(kind:String,value:String?,objectPath:String):String {
        val mime=checkNotNull(value).substringBefore(';').trim().lowercase()
        require(Regex("[a-z]{1,8}/[a-z0-9.+-]{1,80}").matches(mime) && mime.startsWith("$kind/"))
        val p=objectPath.split('/')
        val name=p[2].split('.')
        val selected=requireNotNull(ChatMediaRules().select(p[0],p[1],name[0],mime,1L))
        val ext=name[1].lowercase()
        require(ext==selected.extension || ext=="jpeg" && selected.extension=="jpg" || ext=="mpeg" && selected.extension=="mp3")
        return mime
    }
}
/** One bounded HTTPS GET of the already validated same-origin signed object.
 * No bearer, publishable key, redirect, alternate URL, implicit decompression,
 * playback, native codec, persistent file or retry. The transport is injected
 * for isolated fake HTTP tests. */
internal suspend fun fetchChatPrivatePlayback(
    exact:ChatSignedPlaybackUri,kind:String,route:()->Boolean,localCredential:suspend ()->Boolean,
    open:(URL)->HttpsURLConnection
):ChatPrivatePlayback {
    val handoff=AtomicReference<ByteArray?>(null)
    suspend fun current(){
        currentCoroutineContext().ensureActive()
        if(!route() || !localCredential() || !route())throw CancellationException("Mídia local indisponível.")
        currentCoroutineContext().ensureActive()
    }
    try {
        val pair=withContext(Dispatchers.IO){
            current()
            val c=open(exact.uri.toURL())
            try{
                current()
                c.requestMethod="GET";c.connectTimeout=8000;c.readTimeout=15000;c.instanceFollowRedirects=false
                c.setRequestProperty("Accept-Encoding","identity")
                current();check(c.responseCode==200);current()
                val encoding=c.getHeaderField("Content-Encoding")
                require(encoding==null || encoding.equals("identity",ignoreCase=true))
                val mime=ChatPrivatePlaybackRules.mime(kind,c.contentType,exact.objectPath)
                val cap=ChatPrivatePlaybackRules.cap(kind)
                val declared=c.contentLengthLong
                require(declared==-1L || declared in 1L..cap.toLong())
                val bytes=ChatAttachmentLocalRead.read(cap,::current){c.inputStream}
                // Own the result before any cancellation point or disconnect.
                check(handoff.compareAndSet(null,bytes))
                require(declared==-1L || declared==bytes.size.toLong())
                current()
                mime to bytes
            }finally{c.disconnect()}
        }
        current()
        val result=ChatPrivatePlayback(kind,pair.first,pair.second,route,localCredential)
        check(handoff.compareAndSet(pair.second,null))
        return result
    }finally{handoff.getAndSet(null)?.fill(0)}
}
