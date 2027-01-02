package app.hypou.market

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Owner-bound, device-private storage. CAS must commit durably before returning.
 * Implementations must use atomic replacement or a database transaction. Never put a token, key or JPEG in this journal.
 */
interface MarketJournalStorage {
    @Throws(Exception::class) fun read(owner:String,key:String):String?
    @Throws(Exception::class) fun keys(owner:String):List<String>
    @Throws(Exception::class) fun replace(owner:String,key:String,expected:String?,next:String?):Boolean
}
/** JPEG-only, account-private durable staging area. Caller stages selected bytes before submit.
 * Refuse replacing the same id with different bytes. Never upload on prepare, launch or reconnect.
 */
interface MarketPhotoVault {
    @Throws(Exception::class) fun stage(owner:String,id:String,jpeg:ByteArray)
    @Throws(Exception::class) fun load(owner:String,id:String):ByteArray?
    @Throws(Exception::class) fun size(owner:String,id:String):Int = load(owner,id)?.size ?: -1
    @Throws(Exception::class) fun remove(owner:String,id:String)
}
interface MarketProgress { fun phase():String; fun record(phase:String) }
interface MarketReplay {
    @Throws(Exception::class) suspend fun priorOffer(requestId:String):String?
    @Throws(Exception::class) suspend fun writeListing(listing:MarketListing,journal:MarketProgress?,retry:Boolean):MarketModeration
}
data class MarketPendingAttempt(val key:String,val kind:String,val label:String,val completed:Boolean,val containsPhotos:Boolean)
data class MarketRetryOutcome(val state:String,val detail:String,val receipt:String?=null)

internal fun packed(values:List<String>) = buildString { for(v in values) { append(v.length); append(':'); append(v) } }
internal fun unpacked(value:String):List<String> {
    require(value.length<=48_000); var i=0;val result=mutableListOf<String>()
    while(i<value.length) {
        val end=value.indexOf(':',i);require(end in (i+1)..(i+5))
        val size=value.substring(i,end).toIntOrNull() ?: error("Registro local inválido.")
        require(size>=0 && end+1+size<=value.length && result.size<256)
        result+=value.substring(end+1,end+1+size);i=end+1+size
    }
    return result
}
private data class Record(val kind:String,val body:String,val phase:String="pending",val result:String="",val reason:String="") {
    fun encode()=packed(listOf("1",kind,body,phase,result,reason))
    companion object {
        fun decode(value:String):Record {val f=unpacked(value);require(f.size==6 && f[0]=="1" && f[1] in setOf("listing","offer"));return Record(f[1],f[2],f[3],f[4],f[5])}
    }
}
private fun encode(listing:MarketListing)=packed((if(listing.editContext!=null)listOf("edit2",listing.editContext)else emptyList())+listOf(listing.id,listing.name,listing.detailsText,listing.category,listing.condition,listing.location,
    listing.priceCents.toString(),listing.stock.toString(),listing.marginDown.toString(),listing.marginUp.toString(),listing.editing.toString())+
    listing.photos.flatMap { listOf(it.id,it.existing.toString(),it.jpegBytes.toString()) })
private fun decodeListing(body:String):MarketListing {val all=unpacked(body);val context=if(all.firstOrNull()=="edit2")all[1] else null;val f=if(context!=null)all.drop(2) else all;require(f.size>=14 && (f.size-11)%3==0)
    return MarketListing(f[0],f[1],f[2],f[3],f[4],f[5],f[6].toInt(),f[7].toInt(),f.drop(11).chunked(3).map{MarketPhoto(it[0],it[1].toBooleanStrict(),it[2].toInt())},
        true,f[8].toInt(),f[9].toInt(),f[10].toBooleanStrict(),context)
}
private fun encode(o:MarketOffer)=packed((o.reviewedTerms?.let{listOf("offer2",it)}?:emptyList())+listOf(o.requestId,o.target,o.cash.toString())+o.lines.flatMap{listOf(it.id,it.quantity.toString())})
private fun decodeOffer(body:String):MarketOffer {val all=unpacked(body);val terms=if(all.firstOrNull()=="offer2")all[1] else null;val f=if(terms!=null)all.drop(2) else all;require(f.size>=3 && (f.size-3)%2==0);return MarketOffer(f[0],f[1],f.drop(3).chunked(2).map{MarketOfferLine(it[0],it[1].toInt())},f[2].toInt(),terms)}
private fun offerKey(o:MarketOffer)="o-"+MarketRules.uuid(o.target)+"-"+o.cash+o.lines.sortedBy{MarketRules.uuid(it.id)}.joinToString(""){"-"+MarketRules.uuid(it.id)+"-"+it.quantity}

/** Only save/submit/resume send requests. Constructing this object, listing attempts, stage or acknowledge never does. */
class DurableMarketplace(owner:String,private val api:MarketRepository,private val replay:MarketReplay,
    private val store:MarketJournalStorage,private val media:MarketPhotoVault):MarketRepository by api, MarketPreviewSource, MarketProposals, MarketTradeDetailsSource, MarketRatingSource, MarketWishManagement, MarketOwnedListingActions, MarketVideoPreviewSource, MarketWishCreation {
    /** No fallback to challenge data when a host did not supply an authenticated account. */
    private val lifetime=kotlinx.coroutines.flow.MutableStateFlow(true)
    private fun checkLease(){check(lifetime.value){"Sua sessão mudou. Reabra o Mercado."}}
    /** Also prevents an app-supplied staging closure from being bound to another owner's folder. */
    @Throws(Exception::class) fun requireActiveOwner(expectedOwner:String){checkLease();check(owner==MarketRules.uuid(expectedOwner)){"A conta selecionada mudou."}}
    private suspend fun <T> whileOpen(action:suspend ()->T):T {checkLease();val value=action();checkLease();return value}
    private fun listingActions()=api as? MarketOwnedListingActions ?:error("Remoção de anúncio indisponível.")
    override suspend fun isOwnedListingRemoved(id:String)=whileOpen{listingActions().isOwnedListingRemoved(id)}
    override suspend fun removeOwnedListing(id:String,userConfirmed:Boolean)=writes.withLock{whileOpen{listingActions().removeOwnedListing(id,userConfirmed)}}
    private fun managed()=api as? MarketWishManagement ?:error("Gestão de desejos indisponível.")
    override suspend fun wishPage(before:MarketCursor?)=whileOpen{managed().wishPage(before)}
    override suspend fun setWishActive(id:String,version:String,active:Boolean)=writes.withLock{whileOpen{managed().setWishActive(id,version,active)}}
    override suspend fun deleteWish(id:String,version:String)=writes.withLock{whileOpen{managed().deleteWish(id,version)}}
    override suspend fun saveManagedWish(wish:MarketWish) {
        if(wish.version==null){createReviewedWish(wish,true);return}
        writes.withLock{whileOpen{managed().saveManagedWish(wish)}}
    }
    override fun pendingWishCreations():List<MarketWish>{
        checkLease();scoped().checkMember()
        val rows=WishAttempts(owner,store).pending()
        checkLease();scoped().checkMember();return rows
    }
    override suspend fun createReviewedWish(wish:MarketWish,userConfirmed:Boolean):MarketWishRow=writes.withLock{whileOpen{
        require(userConfirmed){"Confirme o cadastro do desejo."}
        require(wish.version==null);wish.validate();val member=scoped();member.checkMember()
        val attempts=WishAttempts(owner,store);val id=attempts.begin(wish);checkLease()
        val receipt=member.createVerifiedWish(wish.copy(id=id),::checkLease)
        currentCoroutineContext().ensureActive();checkLease();member.checkMember()
        attempts.acknowledge(id)
        receipt
    }}
    override suspend fun checkWishCreation(wish:MarketWish):MarketWishRow?=writes.withLock{whileOpen{
        require(wish.version==null);wish.validate();val member=scoped();member.checkMember()
        val attempts=WishAttempts(owner,store)
        val id=attempts.existing(wish) ?:return@whileOpen null
        val receipt=member.checkVerifiedWish(wish.copy(id=id),::checkLease)
        currentCoroutineContext().ensureActive();checkLease();member.checkMember()
        if(receipt!=null)attempts.acknowledge(id)
        receipt
    }}
    private fun ratings()=api as? MarketRatingSource ?:error("Avaliações indisponíveis.")
    override suspend fun ratingContext(id:String)=whileOpen{ratings().ratingContext(id)}
    override suspend fun sendRating(review:MarketRatingContext,score:Int,comment:String)=writes.withLock { whileOpen{ratings().sendRating(review,score,comment)} }
    override suspend fun tradeDetail(id:String)=whileOpen{(api as? MarketTradeDetailsSource ?: error("Detalhes indisponíveis.")).tradeDetail(id)}
    internal val supportsTradeItemPreviews:Boolean get()=api is ScopedProposalMarket || api is RemoteMarketplace
    internal suspend fun tradeItemPreviews(id:String,current:()->Boolean)=whileOpen{
        fun admitted()=lifetime.value && current()
        when(val source=api){
            is ScopedProposalMarket->{source.requireTradePreviewOwner(owner);source.tradeItemPreviews(id,::admitted)}
            is RemoteMarketplace->{source.requireTradePreviewOwner(owner);source.tradeItemPreviews(id,::admitted)}
            else->error("Itens da negociação indisponíveis.")
        }
    }
    override suspend fun listings()=whileOpen{api.listings()}
    override suspend fun wishes()=whileOpen{api.wishes()}
    override suspend fun trades()=whileOpen{api.trades()}
    /** Optional existing page contract for native list rendering only. Keeping
     * the wrapper internal preserves the public full-list contract for detail
     * mutation prechecks and legacy fixtures without a page source. */
    internal fun tradePages():MarketPages? {
        val source=api as? MarketPages ?:return null
        return object:MarketPages {
            override suspend fun tradePage(before:MarketCursor?,scope:MarketScope):MarketTradePage=whileOpen{
                (api as? ScopedProposalMarket)?.checkMember()
                val page=source.tradePage(before,scope)
                currentCoroutineContext().ensureActive()
                (api as? ScopedProposalMarket)?.checkMember()
                page
            }
        }
    }
    override suspend fun price(listing:MarketListing)=whileOpen{api.price(listing)}
    override suspend fun saveWish(wish:MarketWish)=saveManagedWish(wish)
    override suspend fun act(action:MarketAction,trade:MarketTrade)=whileOpen{api.act(action,trade)}
    private fun scoped()=api as? ScopedProposalMarket ?: error("É necessário entrar na sua conta para fazer uma proposta.")
    override suspend fun proposalContext(target:String):MarketProposalContext=scoped().open(target)
    override suspend fun confirmProposal(context:MarketProposalContext,offer:MarketOffer):String {
        scoped().checkMember()
        val clean=offer.copy(requestId=MarketRules.uuid(offer.requestId),target=MarketRules.uuid(offer.target),lines=offer.lines.map{it.copy(id=MarketRules.uuid(it.id))})
        check(context.buyer==owner && context.target.id==clean.target){"O anúncio ou a conta mudou."}
        val result=submit(clean.copy(reviewedTerms=context.terms(clean)));scoped().checkMember();return result
    }
    /** Closing only invalidates this account's view. Does not delete its journal or transfer it to another owner. */
    fun closeProposalSession(){lifetime.value=false;(api as? ScopedProposalMarket)?.invalidate()}
    override suspend fun videoPreview(itemId:String):String?=whileOpen{
        val source=api as? MarketVideoPreviewSource ?:error("Prévia de vídeo indisponível.")
        source.videoPreview(itemId)
    }
    override suspend fun previews(itemId:String):Map<String,String> = whileOpen{(api as? MarketPreviewSource)?.previews(itemId) ?: emptyMap()}
    private val owner=MarketRules.uuid(owner);private val writes=Mutex()
    /** Dormant internal construction seam: use this repository's actual
     * write mutex, never allocate a second one. The factory does not acquire
     * or expose a public mutation; coordinator must enter it once later.
     */
    internal fun <T> buildHeldListingOwnerOperation(factory:(Mutex)->T):T {
        checkLease()
        return factory(writes).also{checkLease()}
    }
    private sealed interface LocalRecord {
        data class Legacy(val row:Record):LocalRecord
        data class VideoHeld(val row:ListingVideoJournalV2):LocalRecord
        data class VideoPhotosHeld(val row:ListingVideoPhotoPhaseV3):LocalRecord
        data class VideoCompletionHeld(val row:ListingVideoCompletionV4):LocalRecord
    }
    private val videoReadBinding=kotlinx.coroutines.flow.MutableStateFlow<ListingVideoScope?>(null)

    /** Dormant opt-in for mixed journal inspection only. Future Android host
     * supplies its immutable MarketConnection origin exactly once, before
     * exposing this repository. No v2/v3/v4 writer, transfer, resume or acknowledgement.
     * Existing public constructors and default iOS/v1 behavior stay unchanged.
     */
    internal fun bindHeldVideoRecords(configuredOrigin:String) {
        checkLease()
        check(videoReadBinding.compareAndSet(null,ListingVideoScope(configuredOrigin,owner,owner)))
        checkLease()
    }
    private fun localRecord(key:String,listed:Boolean=false):LocalRecord? {
        if(key==WishAttempts.KEY)return null
        val binding=videoReadBinding.value
        val raw=store.read(owner,key)
        if(raw==null) {
            // A mixed scan must not silently hide a previously listed key
            // whose record vanished (or clean its potentially shared JPEG).
            check(binding==null || !listed){"A tentativa mudou. Atualize antes de continuar."}
            return null
        }
        if(binding!=null && (raw.startsWith("1:2") || raw.startsWith("1:3") || raw.startsWith("1:4"))) {
            require(key.startsWith("l-"))
            val scope=binding.copy(item=key.removePrefix("l-"))
            return when {
                raw.startsWith("1:2")->LocalRecord.VideoHeld(ListingVideoJournalV2.decode(raw,scope,key))
                raw.startsWith("1:3")->LocalRecord.VideoPhotosHeld(ListingVideoPhotoPhaseV3.decode(raw,scope,key))
                else->LocalRecord.VideoCompletionHeld(ListingVideoCompletionV4.decode(raw,scope,key))
            }
        }
        return LocalRecord.Legacy(Record.decode(raw))
    }
    // All mutations still go through the original v1-only accessor. A located
    // v2/v3/v4 is held even if terminal/ready; it cannot be mistaken for absence.
    private fun record(key:String):Record? = when(val local=localRecord(key)){
        null -> null
        is LocalRecord.Legacy -> local.row
        is LocalRecord.VideoHeld,is LocalRecord.VideoPhotosHeld,is LocalRecord.VideoCompletionHeld ->
            error("A tentativa de vídeo está reservada. Nenhum envio ou descarte foi iniciado.")
    }
    // Aggregate references from all recognized versions before touching local JPEGs.
    // Unknown, corrupt and mismatched records throw rather than disappearing.
    private fun referencedPhotos(key:String):List<MarketPhoto> = when(val local=localRecord(key,listed=true)){
        null -> emptyList()
        is LocalRecord.Legacy -> if(local.row.kind=="listing")decodeListing(local.row.body).photos else emptyList()
        is LocalRecord.VideoHeld -> local.row.listing.photos
        // V3 decoder requires the frozen photo manifest to match this ordered
        // original listing exactly; no extra local reference may be omitted.
        is LocalRecord.VideoPhotosHeld -> local.row.original.listing.photos
        // V4 wraps the full V3 ready record. Preserve every original JPEG
        // reference even when the V4 history says DONE or queued.
        is LocalRecord.VideoCompletionHeld -> local.row.photos.original.listing.photos
    }
    // Old v1 identifiers could differ by case while Android storage normalizes
    // UUIDs. Mixed inspection must keep either spelling of a shared JPEG live.
    private fun photoIdentity(id:String)=if(videoReadBinding.value==null)id else MarketRules.uuid(id)
    private fun update(key:String,previous:Record?,next:Record?) {
        check(store.replace(owner,key,previous?.encode(),next?.encode())) { "A tentativa mudou. Atualize antes de continuar." }
    }
    @Throws(Exception::class) fun pending():List<MarketPendingAttempt> = run { checkLease();val result=store.keys(owner).mapNotNull { key ->
        when(val local=localRecord(key,listed=true)){
            null -> null
            is LocalRecord.Legacy -> local.row.let{r->
                if(r.kind=="listing"){val d=decodeListing(r.body);MarketPendingAttempt(key,r.kind,d.name,r.phase=="done",d.photos.any{!it.existing})}
                else MarketPendingAttempt(key,r.kind,"Proposta de troca",r.phase=="done",false)
            }
            is LocalRecord.VideoHeld -> {
                val d=local.row.listing
                // Existing UI is not a v2 verifier. Even DONE stays held and
                // cannot be acknowledged by the v1 delete path.
                MarketPendingAttempt(key,"listing-video","Vídeo reservado: "+d.name,false,d.photos.any{!it.existing})
            }
            is LocalRecord.VideoPhotosHeld -> {
                val d=local.row.original.listing
                // V3 PHOTOS_INTENT/READY are inspection-only. Neither is an
                // authorization for the existing resume or acknowledge UI.
                MarketPendingAttempt(key,"listing-video","Fotos de vídeo reservadas: "+d.name,false,d.photos.any{!it.existing})
            }
            is LocalRecord.VideoCompletionHeld -> {
                val d=local.row.photos.original.listing
                // History alone is never a legacy completion/acknowledgement.
                MarketPendingAttempt(key,"listing-video","Conclusão de vídeo reservada: "+d.name,false,d.photos.any{!it.existing})
            }
        }
    }
        // Do not publish a completed mixed scan from a retired member lease.
        // The default v1 path retains its previous behavior.
        if(videoReadBinding.value!=null)checkLease()
        result
    }
    @Throws(Exception::class) fun stagePhoto(id:String,jpeg:ByteArray) {
        checkLease();require(jpeg.size in 1..(10*1024*1024));media.stage(owner,MarketRules.uuid(id),jpeg)
    }
    @Throws(Exception::class) fun photoForUpload(id:String):ByteArray {checkLease();return media.load(owner,MarketRules.uuid(id)) ?: error("Foto local indisponível. Nenhum envio foi iniciado.")}
    override suspend fun save(listing:MarketListing):MarketModeration = writes.withLock {
        checkLease()
        listing.validate()
        val key="l-"+MarketRules.uuid(listing.id);val prior=record(key);val body=encode(listing)
        // Saving a new independently loaded revision after a terminal receipt is not an uncertain replay.
        if(prior?.phase=="done" && prior.kind=="listing" && prior.body!=body && listing.revision()!=null) {
            checkPhotos(listing);val next=Record("listing",body);update(key,prior,next)
            val used=store.keys(owner).flatMap(::referencedPhotos).map{photoIdentity(it.id)}.toSet()
            if(videoReadBinding.value!=null)checkLease()
            for(old in decodeListing(prior.body).photos.filter{!it.existing && photoIdentity(it.id) !in used})media.remove(owner,MarketRules.uuid(old.id))
            return@withLock runListing(key,next,false)
        }
        require(prior==null || prior.kind=="listing" && prior.body==body) {"Existe outro envio para este anúncio. Revise a tentativa salva."}
        if(prior?.phase=="done")return@withLock MarketModeration(prior.result,prior.reason)
        // Do not start a partial remote write if the local selection cannot survive restart.
        checkPhotos(listing)
        val r=prior ?: Record("listing",body).also{update(key,null,it)}
        runListing(key,r,prior!=null)
    }
    private fun checkPhotos(listing:MarketListing) {
        for(photo in listing.photos.filterNot{it.existing}) {
            val length=media.size(owner,MarketRules.uuid(photo.id));check(length==photo.jpegBytes){"Foto local indisponível ou alterada. Não reenviamos o anúncio."}
        }
    }
    private suspend fun runListing(key:String,row:Record,retrying:Boolean):MarketModeration {
        if(row.phase=="done")return MarketModeration(row.result,row.reason)
        val draft=decodeListing(row.body);draft.validate();if(row.phase!="moderation")checkPhotos(draft)
        var current=row
        val result=replay.writeListing(draft,object:MarketProgress{
            override fun phase()=current.phase
            override fun record(phase:String) {
                require(phase=="media" || phase=="moderation")
                if(current.phase!=phase){val next=current.copy(phase=phase);update(key,current,next);current=next}
            }
        },retrying)
        update(key,current,current.copy(phase="done",result=result.state,reason=result.reason))
        return result
    }
    override suspend fun submit(offer:MarketOffer):String = writes.withLock {
        checkLease()
        offer.validate();val key=offerKey(offer);val prior=record(key)
        if(api is ScopedProposalMarket){api.checkMember();check(offer.reviewedTerms!=null){"Confira o anúncio antes de enviar."}}
        if(prior!=null && prior.phase!="done" && offer.reviewedTerms!=null && decodeOffer(prior.body).reviewedTerms!=offer.reviewedTerms) {
            // A fresh explicit review may update the quote, but never the idempotency key. Read before resubmitting.
            val old=decodeOffer(prior.body)
            val confirmed=replay.priorOffer(old.requestId)
            if(confirmed!=null){val receipt=MarketRules.uuid(confirmed);update(key,prior,prior.copy(phase="done",result=receipt));return@withLock receipt}
            val next=prior.copy(body=encode(offer.copy(requestId=old.requestId)));update(key,prior,next);return@withLock runOffer(key,next,false)
        }
        val row=prior ?: Record("offer",encode(offer)).also{update(key,null,it)}
        runOffer(key,row,prior!=null)
    }
    private suspend fun runOffer(key:String,row:Record,retrying:Boolean):String {
        if(row.phase=="done")return MarketRules.uuid(row.result)
        check(row.kind=="offer")
        val stored=decodeOffer(row.body);stored.validate()
        val prior=if(retrying)replay.priorOffer(stored.requestId) else null
        val id=prior ?: try { api.submit(stored) } catch (e: DefinitiveOfferRejection) {
            // The mutation itself (not its readback) returned a definitive rejection.
            update(key,row,null);throw e
        }
        val receipt=MarketRules.uuid(id)
        update(key,row,row.copy(phase="done",result=receipt));return receipt
    }
    @Throws(Exception::class) suspend fun resume(key:String,userConfirmed:Boolean):MarketRetryOutcome=writes.withLock {
        checkLease()
        require(userConfirmed) { "Confirme a retomada para enviar os dados." }
        val row=record(key) ?: error("Tentativa não encontrada.")
        if(row.kind=="offer")(api as? ScopedProposalMarket)?.checkMember()
        if(row.kind=="offer") MarketRetryOutcome("sent","Proposta enviada.",runOffer(key,row,true))
        else {val outcome=runListing(key,row,true);MarketRetryOutcome(outcome.state,outcome.reason)}
    }
    /** Only terminal records may be acknowledged. An interrupted negotiation is never silently discarded. */
    @Throws(Exception::class) suspend fun acknowledge(key:String)=writes.withLock {
        checkLease()
        val row=record(key) ?: return@withLock
        require(row.phase=="done"){"Esta tentativa ainda não foi confirmada."}
        if(row.kind=="listing") {
            val others=store.keys(owner).filter{it!=key}.flatMap(::referencedPhotos).map{photoIdentity(it.id)}.toSet()
            if(videoReadBinding.value!=null)checkLease()
            for(photo in decodeListing(row.body).photos.filter{!it.existing && photoIdentity(it.id) !in others})media.remove(owner,MarketRules.uuid(photo.id))
        }
        update(key,row,null)
    }
}
