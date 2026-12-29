package app.hypou.market

import app.hypou.shared.*
import io.ktor.client.*
import io.ktor.client.engine.*
import io.ktor.client.plugins.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.coroutines.CancellationException

/** App-owned, close on sign-out. Uses the same current-token provider and checked origin as A1.
 * Construction and staging are offline. Only an explicit save/resume reaches the authenticated upload lane.
 */
class MarketConnection(owner:String,origin:String,private val publicKey:String?,private val tokens:AccessTokenProvider,
                       engine:HttpClientEngine,journal:MarketJournalStorage,vault:MarketPhotoVault) {
    private val user=MarketRules.uuid(owner)
    private val base=origin.removeSuffix("/").also{
        require(Regex("https://[A-Za-z0-9.-]+(:[0-9]{1,5})?").matches(it) && Url(it).port in 1..65535)
    }
    private val api=KtorApiTransport(base,publicKey,tokens,engine)
    private val client=HttpClient(engine) {
        followRedirects=false;expectSuccess=false
        install(HttpTimeout){requestTimeoutMillis=30000;connectTimeoutMillis=12000}
    }
    private val json=A1MarketTransport(user,api,MarketBinaryGateway { upload->
        require(upload.owner==user);val item=MarketRules.uuid(upload.item);val photo=MarketRules.uuid(upload.photo)
        val bytes=vault.load(user,photo) ?: error("Foto não está no armazenamento privado.")
        require(bytes.size in 4..10*1024*1024 && bytes[0]==0xff.toByte() && bytes[1]==0xd8.toByte() && bytes[bytes.size-2]==0xff.toByte() && bytes.last()==0xd9.toByte()){"JPEG inválido."}
        val token=tokens.accessToken()?.takeIf{it.isNotBlank()} ?: throw SignInRequired()
        try {
            client.post {
                url {takeFrom(base);appendPathSegments("storage","v1","object","item-images",this@MarketConnection.user,item,photo+".jpg")}
                bearerAuth(token);publicKey?.let{header("apikey",it)};header("x-upsert","false")
                contentType(ContentType.Image.JPEG);setBody(bytes)
            }.status.value
        } catch(e:CancellationException){throw e}
          catch(e:IllegalArgumentException){throw e} catch(e:IllegalStateException){throw e}
          catch(e:Exception){0}
    })
    // Identity only; keep public constructor parameters and behavior unchanged.
    private val journalIdentity=journal
    private val photoVaultIdentity=vault
    private val remote=RemoteMarketplace(user,base,json)
    private val guarded=ScopedProposalMarket(user,remote,json)
    val repository=DurableMarketplace(user,guarded,guarded,journal,vault)
    internal fun listingVideoLane(isCurrent:()->Boolean):ListingVideoHttpLane =
        ListingVideoHttpLane(base,user,publicKey,tokens,client){
            isCurrent() && runCatching{repository.requireActiveOwner(user)}.isSuccess
        }
    internal fun listingVideoPendingItemLane(isCurrent:()->Boolean):OwnedListingVideoPendingItemLane =
        remote.listingVideoPendingItemLane {
            isCurrent() && runCatching{repository.requireActiveOwner(user)}.isSuccess
        }
    /** Dormant internal seam for the Android owner-operation adapter. */
    internal fun listingOwnerConnectionBinding():ListingOwnerConnectionBinding =
        ListingOwnerConnectionBinding(base,user,journalIdentity,photoVaultIdentity){
            runCatching{repository.requireActiveOwner(user)}.isSuccess
        }
    fun close(){repository.closeProposalSession();client.close();api.close()}
}

/** Root composes this with its authenticated Ktor engine, and passes only this typed factory to the SwiftUI presenter. */
fun interface MarketConnectionFactory {
    @Throws(Exception::class) fun build(journal:MarketJournalStorage,vault:MarketPhotoVault):MarketConnection
}
