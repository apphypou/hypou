package app.hypou.market

data class MarketWishRow(val id:String,val name:String,val details:String,val active:Boolean,val version:String)
data class MarketWishPage(val rows:List<MarketWishRow>,val next:MarketCursor?)
interface MarketWishManagement {
    @Throws(Exception::class) suspend fun wishPage(before:MarketCursor?):MarketWishPage
    @Throws(Exception::class) suspend fun saveManagedWish(wish:MarketWish)
    @Throws(Exception::class) suspend fun setWishActive(id:String,version:String,active:Boolean)
    @Throws(Exception::class) suspend fun deleteWish(id:String,version:String)
}
private const val endpoint="rest/v1/wishlist_items"
private const val columns="id,user_id,name,details,is_active,created_at,updated_at"
internal class OwnedWishes(owner:String,private val wire:MarketTransport){
    private val me=MarketRules.uuid(owner)
    private val own=mapOf("user_id" to "eq."+me)
    private fun filter(id:String)=own+("id" to "eq."+MarketRules.uuid(id))
    private fun readRow(r:Map<String,Any?>):MarketWishRow{
        check(r["user_id"]==me){"O desejo pertence a outra conta."}
        val id=MarketRules.uuid(r["id"] as? String ?:error("Desejo inválido."))
        val version=r["updated_at"] as? String ?:error("Versão ausente.");MarketCursor(version,id)
        return MarketWishRow(id,r["name"] as? String ?:error("Nome ausente."),r["details"] as? String ?: "",r["is_active"] as? Boolean ?:error("Estado ausente."),version)
    }
    suspend fun page(before:MarketCursor?):MarketWishPage{
        val base=own+mapOf("select" to columns,"order" to "created_at.desc,id.desc","limit" to "500")
        val q=if(before==null)base else base+("or" to "(created_at.lt.\""+before.timestamp+"\",and(created_at.eq.\""+before.timestamp+"\",id.lt."+before.id+"))")
        val response=wire.send(MarketRequest("GET",endpoint,q));response.requireSuccess()
        require(response.rows.size<=500)
        val rows=response.rows.map(::readRow);require(rows.distinctBy{it.id}.size==rows.size)
        val next=if(rows.size==500)MarketCursor(response.rows.last()["created_at"] as String,rows.last().id)else null
        require(next==null || next!=before){"Página de desejos repetida."}
        return MarketWishPage(rows,next)
    }
    private suspend fun latest(id:String):MarketWishRow?{
        val r=wire.send(MarketRequest("GET",endpoint,filter(id)+("select" to columns)));r.requireSuccess()
        require(r.rows.size<=1);return r.rows.singleOrNull()?.let(::readRow)?.also{check(it.id==id)}
    }
    suspend fun change(id:String,version:String,active:Boolean?){
        val key=MarketRules.uuid(id);MarketCursor(version,key)
        val delete=active==null
        val q=filter(key)+mapOf("updated_at" to "eq."+version,"select" to if(delete)"id" else columns)
        val changed=wire.send(MarketRequest(if(delete)"DELETE" else "PATCH",endpoint,q,if(active==null)emptyMap()else mapOf("is_active" to active),mapOf("Prefer" to "return=representation")))
        if(changed.ok() && changed.rows.size==1){
            val r=changed.rows.single();check(r["id"]==key)
            if(!delete)check(readRow(r).active==active);return
        }
        if(!changed.ok() && changed.status!=0 && changed.status<500)changed.requireSuccess()
        check(changed.rows.size<=1);val after=latest(key)
        if(delete && after==null || active!=null && after?.active==active)return
        error(if(after==null)"Desejo não encontrado." else "Este desejo mudou. Atualize a lista antes de tentar novamente.")
    }
}
/** One account-private CAS index. Do not use wish name as filename or discard an uncertain write. */
internal class WishAttempts(private val owner:String,private val store:MarketJournalStorage){
    companion object {const val KEY="w-pending"}
    private data class Pick(val id:String,val name:String,val detail:String)
    private fun decode(s:String?)=s?.let{unpacked(it).chunked(3).map{r->require(r.size==3);Pick(MarketRules.uuid(r[0]),r[1],r[2])}}?:emptyList()
    private fun encode(rows:List<Pick>)=if(rows.isEmpty())null else packed(rows.flatMap{listOf(it.id,it.name,it.detail)})
    fun begin(w:MarketWish):String{
        w.validate();require(w.version==null);val proposed=Pick(MarketRules.uuid(w.id),w.name.trim(),w.details.trim())
        repeat(8){val old=store.read(owner,KEY);val rows=decode(old)
            rows.firstOrNull{it.name==proposed.name && it.detail==proposed.detail}?.let{return it.id}
            require(rows.size<32 && rows.none{it.id==proposed.id}){"Confira os desejos pendentes deste aparelho."}
            if(store.replace(owner,KEY,old,encode(rows+proposed)))return proposed.id
        };error("Não foi possível guardar a tentativa. Nenhum desejo foi enviado.")
    }
    fun acknowledge(id:String){repeat(8){val old=store.read(owner,KEY) ?:return;val rows=decode(old)
        if(rows.none{it.id==id} || store.replace(owner,KEY,old,encode(rows.filter{it.id!=id})))return
    };error("Desejo salvo. Confira sua lista antes de repetir.")}
}
