package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class ManagedWishOperation { EDIT, ACTIVATE, PAUSE, DELETE }
internal data class ManagedWishChange(val previous:MarketWishRow,val operation:ManagedWishOperation,
    val name:String=previous.name,val details:String=previous.details) {
    fun validate(){
        MarketRules.uuid(previous.id);MarketCursor(previous.version,previous.id)
        when(operation){
            ManagedWishOperation.EDIT->{
                MarketWish(previous.id,name,details,previous.version).validate()
                require(name.trim()!=previous.name || details.trim()!=previous.details){"Altere algum campo antes de salvar."}
            }
            ManagedWishOperation.ACTIVATE->require(!previous.active)
            ManagedWishOperation.PAUSE->require(previous.active)
            ManagedWishOperation.DELETE->Unit
        }
    }
    fun matches(receipt:MarketWishRow?):Boolean = if(operation==ManagedWishOperation.DELETE) receipt==null else
        receipt!=null && receipt.id==previous.id && receipt.version!=previous.version && when(operation){
            ManagedWishOperation.EDIT -> receipt.name==name.trim() && receipt.details==details.trim() && receipt.active==previous.active
            ManagedWishOperation.ACTIVATE -> receipt.active && receipt.name==previous.name && receipt.details==previous.details
            ManagedWishOperation.PAUSE -> !receipt.active && receipt.name==previous.name && receipt.details==previous.details
            ManagedWishOperation.DELETE -> false
        }
}

internal enum class ManagedWishReceipt { CONFIRMED, CHANGED, UNKNOWN }

/** The typed service owns authentication and owner filtering. A delete is confirmed only after
 * a completed owner scan proves absence (not a truncated page, transport failure or bare 2xx).
 * The bounded keyset traversal never infers that a new desired row has the old request ID. */
internal suspend fun MarketWishManagement.readManagedWish(rawId:String):MarketWishRow? {
    val id=MarketRules.uuid(rawId)
    val seen=mutableSetOf<MarketCursor>()
    val rowIds=mutableSetOf<String>()
    var cursor:MarketCursor?=null
    repeat(100){
        currentCoroutineContext().ensureActive()
        val page=wishPage(cursor)
        currentCoroutineContext().ensureActive()
        require(page.rows.size<=500)
        page.rows.forEach{ row->
            require(MarketRules.uuid(row.id)==row.id && rowIds.add(row.id))
            MarketCursor(row.version,row.id)
        }
        page.rows.singleOrNull{it.id==id}?.let{return it}
        val next=page.next ?:return null
        require(page.rows.isNotEmpty() && seen.add(next)){"Página de desejos repetida."}
        cursor=next
    }
    error("Não foi possível conferir todos os desejos. Nenhuma ausência confirmada.")
}

/** One user-confirmed mutation. Before any write compare exact observed row/version; one
 * subsequent read reconciles a status-only or uncertain result. There is never an automatic retry. */
internal suspend fun MarketWishManagement.applyReviewedWish(change:ManagedWishChange,userConfirmed:Boolean):ManagedWishReceipt {
    require(userConfirmed){"Confirme a alteração do desejo."};change.validate()
    val current=try {readManagedWish(change.previous.id)}
        catch(e:CancellationException){throw e}catch(_:Exception){return ManagedWishReceipt.UNKNOWN}
    if(current!=change.previous)return ManagedWishReceipt.CHANGED
    currentCoroutineContext().ensureActive()
    try {
        when(change.operation){
            ManagedWishOperation.EDIT->saveManagedWish(MarketWish(change.previous.id,change.name.trim(),change.details.trim(),change.previous.version))
            ManagedWishOperation.ACTIVATE->setWishActive(change.previous.id,change.previous.version,true)
            ManagedWishOperation.PAUSE->setWishActive(change.previous.id,change.previous.version,false)
            ManagedWishOperation.DELETE->deleteWish(change.previous.id,change.previous.version)
        }
    }catch(e:CancellationException){throw e}catch(_:Exception){/* Outcome may have committed. Read, never replay. */}
    currentCoroutineContext().ensureActive()
    return confirmReviewedWish(change)
}

/** Explicit manual check is also safe after an ambiguous write; no mutations are issued. */
internal suspend fun MarketWishManagement.confirmReviewedWish(change:ManagedWishChange):ManagedWishReceipt = try {
    val latest=readManagedWish(change.previous.id)
    if(change.matches(latest))ManagedWishReceipt.CONFIRMED else ManagedWishReceipt.CHANGED
}catch(e:CancellationException){throw e}catch(_:Exception){ManagedWishReceipt.UNKNOWN}
