package app.hypou.market

/** The database preserves history and can close linked trades; never hard-delete an item or its assets here. */
data class MarketRemovalState(val removed:Boolean)
interface MarketOwnedListingActions {
    @Throws(Exception::class) suspend fun removeOwnedListing(id:String,userConfirmed:Boolean)
    @Throws(Exception::class) suspend fun isOwnedListingRemoved(id:String):MarketRemovalState
}
internal class OwnedListingRemoval(owner:String,private val wire:MarketTransport){
    private val me=MarketRules.uuid(owner)
    suspend fun removed(raw:String):Boolean {
        val id=MarketRules.uuid(raw)
        val r=wire.send(MarketRequest("GET","rest/v1/items",mapOf("select" to "id,user_id,status,deleted_at","id" to "eq."+id,"user_id" to "eq."+me)))
        r.requireSuccess();val row=r.rows.singleOrNull() ?:error("Não foi possível confirmar o anúncio desta conta.")
        check(row["id"]==id && row["user_id"]==me){"Não foi possível confirmar o anúncio desta conta."}
        val status=row["status"] as? String ?:error("Estado do anúncio indisponível.")
        check(row.containsKey("deleted_at")){"Estado do anúncio indisponível."}
        if(status=="deleted"){check(!(row["deleted_at"] as? String).isNullOrBlank()){"Remoção não confirmada."};return true}
        check(row["deleted_at"]==null){"Remoção não confirmada."};return false
    }
    suspend fun remove(raw:String,confirmed:Boolean){
        require(confirmed){"Confirme a remoção deste anúncio."};val id=MarketRules.uuid(raw)
        if(removed(id))return // after navigation/restart, don't issue a second RPC for a confirmed tombstone
        val r=wire.send(MarketRequest("POST","rest/v1/rpc/soft_delete_item",body=mapOf("p_item_id" to id)))
        if(r.ok())return
        if(r.status==0 || r.status>=500){if(removed(id))return;error("Remoção não confirmada. Verifique o anúncio antes de tentar novamente.")}
        r.requireSuccess()
    }
}
