package app.hypou.comms

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong
import kotlin.io.encoding.Base64

private val textId=Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
private val textDigest=Regex("[0-9a-f]{64}")
private const val TEXT_MAX=16
private const val BODY_MAX=16_000

/** Domain-separated correlation only; host supplies canonical owner and admitted session UUID.
 * Never store the original session UUID or an access/refresh token. */
fun androidChatTextScope(origin:String,owner:String,session:String):ChatTextScope {
    require(origin.startsWith("https://") && origin.length<=200 && textId.matches(owner) && textId.matches(session))
    val hash=MessageDigest.getInstance("SHA-256").digest(
        ("hypou:android:chat-text:v1\u0000"+origin+"\u0000"+owner+"\u0000"+session).encodeToByteArray())
        .joinToString(""){"%02x".format(it.toInt() and 255)}
    return ChatTextScope(owner,hash)
}

@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
internal object AndroidChatTextCodec {
    data class Image(val scope:ChatTextScope,val attempts:List<PendingSend>)
    private fun valid(scope:ChatTextScope){require(textId.matches(scope.owner) && textDigest.matches(scope.digest))}
    private fun checked(scope:ChatTextScope,p:PendingSend):ByteArray {
        valid(scope)
        require(p.account==scope.owner && textId.matches(p.thread) && textId.matches(p.request))
        val body=p.content.encodeToByteArray(throwOnInvalidSequence=true)
        require(body.size in 1..BODY_MAX && p.content.isNotBlank() &&
            p.content==p.content.trim{it.isWhitespace() || it=='\uFEFF' || it=='\u200B'})
        require(p.content.indices.count{i->!(i>0 && p.content[i].isLowSurrogate() && p.content[i-1].isHighSurrogate())}<=4000)
        return body
    }
    fun encode(image:Image):String {
        valid(image.scope)
        require(image.attempts.size in 1..TEXT_MAX && image.attempts.distinctBy{it.thread}.size==image.attempts.size &&
            image.attempts.distinctBy{it.request}.size==image.attempts.size)
        val bytes=ByteArrayOutputStream()
        DataOutputStream(bytes).use{out->
            out.writeByte(1);out.writeUTF(image.scope.owner);out.writeUTF(image.scope.digest);out.writeByte(image.attempts.size)
            image.attempts.forEach{p->
                val body=checked(image.scope,p)
                try{out.writeUTF(p.thread);out.writeUTF(p.request);out.writeInt(body.size);out.write(body)}
                finally{body.fill(0)}
            }
        }
        val raw=bytes.toByteArray()
        return try{Base64.encode(raw)}finally{raw.fill(0)}
    }
    fun decode(raw:String):Image {
        require(raw.length in 1..350_000)
        val bytes=Base64.decode(raw)
        try{
            check(Base64.encode(bytes)==raw)
            val input=DataInputStream(ByteArrayInputStream(bytes))
            check(input.readUnsignedByte()==1)
            val scope=ChatTextScope(input.readUTF(),input.readUTF());valid(scope)
            val count=input.readUnsignedByte();check(count in 1..TEXT_MAX)
            val attempts=List(count){
                val thread=input.readUTF();val request=input.readUTF();val size=input.readInt()
                check(size in 1..BODY_MAX)
                val body=ByteArray(size);input.readFully(body)
                val text=try{body.decodeToString(throwOnInvalidSequence=true)}finally{body.fill(0)}
                PendingSend(scope.owner,thread,request,text).also{checked(scope,it).fill(0)}
            }
            check(input.read()==-1)
            val image=Image(scope,attempts);check(encode(image)==raw)
            return image
        }finally{bytes.fill(0)}
    }
}

/** Shared per-project instance, backed by a distinct AES-GCM AndroidKeyStore vault
 * in noBackupFilesDir. Serialization is bounded and synchronous inside the ownership
 * lock; logout advances generation before deleting. No network, retry or logging. */
class AndroidChatTextJournal(private val read:()->String?,private val write:(String?)->Unit):ChatTextRecoveryJournal {
    private val lock=Any()
    private val epoch=AtomicLong()
    private var active:ChatTextScope?=null
    private var deletionPending=false
    override fun generation()=epoch.get()
    private fun erase(){
        deletionPending=true
        write(null);check(read()==null)
        deletionPending=false
    }
    private fun persisted()=read()?.let(AndroidChatTextCodec::decode)
    private fun lease(scope:ChatTextScope,generation:Long)=active==scope && epoch.get()==generation && !deletionPending
    private suspend fun <T> locked(block:()->T):T=withContext(Dispatchers.IO){synchronized(lock){block()}}
    override suspend fun admit(scope:ChatTextScope,expectedGeneration:Long):Long?=locked{
        require(textId.matches(scope.owner) && textDigest.matches(scope.digest))
        if(epoch.get()!=expectedGeneration)return@locked null
        if(deletionPending)erase()
        val prior=persisted()
        if(active!=null && active!=scope){
            active=null;epoch.incrementAndGet();erase()
        }else if(prior!=null && prior.scope!=scope){
            active=null;epoch.incrementAndGet();erase()
        }
        active=scope;epoch.get()
    }
    override suspend fun load(scope:ChatTextScope,generation:Long,thread:String):PendingSend?=locked{
        check(lease(scope,generation) && textId.matches(thread))
        persisted()?.also{check(it.scope==scope)}?.attempts?.singleOrNull{it.thread==thread}
    }
    override suspend fun retain(scope:ChatTextScope,generation:Long,pending:PendingSend):Boolean=locked{
        check(lease(scope,generation))
        val attempts=persisted()?.also{check(it.scope==scope)}?.attempts.orEmpty()
        val existing=attempts.singleOrNull{it.thread==pending.thread}
        if(existing!=null)return@locked existing==pending
        if(attempts.size>=TEXT_MAX || attempts.any{it.request==pending.request})return@locked false
        val image=AndroidChatTextCodec.Image(scope,attempts+pending)
        write(AndroidChatTextCodec.encode(image));check(persisted()==image);true
    }
    override suspend fun discard(scope:ChatTextScope,generation:Long,pending:PendingSend):Boolean=locked{
        check(lease(scope,generation))
        val attempts=persisted()?.also{check(it.scope==scope)}?.attempts.orEmpty()
        val existing=attempts.singleOrNull{it.thread==pending.thread}
        if(existing==null)return@locked true
        if(existing!=pending)return@locked false
        val left=attempts.filterNot{it==pending}
        if(left.isEmpty())erase()
        else{
            val image=AndroidChatTextCodec.Image(scope,left)
            write(AndroidChatTextCodec.encode(image));check(persisted()==image)
        }
        true
    }
    override suspend fun retireScope(scope:ChatTextScope,generation:Long):Boolean=withContext(NonCancellable){locked{
        // A pre-admission authoritative denial may still own a persisted exact scope.
        // Never open/admit a different scope to retire it, and never clear a newer owner.
        if(epoch.get()!=generation || active!=null && active!=scope)return@locked false
        val prior=persisted()
        if(prior!=null && prior.scope!=scope)return@locked false
        active=null;epoch.incrementAndGet()
        if(prior!=null || deletionPending)erase()
        else check(read()==null)
        true
    }}
    override suspend fun retireAll()=withContext(NonCancellable){locked{
        active=null;epoch.incrementAndGet();erase()
    }}
}
