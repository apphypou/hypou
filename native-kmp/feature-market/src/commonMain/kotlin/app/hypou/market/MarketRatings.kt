package app.hypou.market

data class MarketRating(val score:Int,val comment:String?)
data class MarketRatingContext(val match:String,val rater:String,val subject:String,val previous:MarketRating?)
interface MarketRatingSource {
    @Throws(Exception::class) suspend fun ratingContext(id:String):MarketRatingContext
    @Throws(Exception::class) suspend fun sendRating(review:MarketRatingContext,score:Int,comment:String):MarketRating
}
/** The counterparty is derived from the completed match, never from a UI-supplied address or name. */
internal class MarketRatings(private val account:String,private val wire:MarketTransport){
    private val owner=MarketRules.uuid(account)
    private suspend fun readStored(id:String,subject:String):MarketRating?{
        val reply=wire.send(MarketRequest("GET","rest/v1/ratings",mapOf("select" to "match_id,rater_id,rated_id,score,comment","match_id" to "eq."+id,"rater_id" to "eq."+owner)))
        reply.requireSuccess();if(reply.rows.isEmpty())return null
        val row=reply.rows.single();require(row["match_id"]==id && row["rater_id"]==owner && row["rated_id"]==subject)
        val raw=row["score"] as? Number ?:error("Avaliação inválida.");val score=raw.toInt();require(score in 1..5 && raw.toDouble()==score.toDouble())
        val comment=row["comment"];require(comment==null || comment is String);return MarketRating(score,comment as String?)
    }
    suspend fun context(raw:String):MarketRatingContext{
        val id=MarketRules.uuid(raw);val response=wire.send(MarketRequest("GET","rest/v1/matches",mapOf("select" to "id,status,user_a_id,user_b_id","id" to "eq."+id,"or" to "(user_a_id.eq."+owner+",user_b_id.eq."+owner+")")))
        response.requireSuccess();val row=response.rows.singleOrNull()?:error("Negociação não encontrada.")
        check(row["id"]==id && row["status"]=="completed"){"Os dois participantes precisam concluir a negociação."}
        val a=MarketRules.uuid(row["user_a_id"] as? String ?:error("Conta ausente."));val b=MarketRules.uuid(row["user_b_id"] as? String ?:error("Conta ausente."))
        require(a!=b && owner in setOf(a,b)){"Negociação de outra conta."};val subject=if(owner==a)b else a
        return MarketRatingContext(id,owner,subject,readStored(id,subject))
    }
    suspend fun send(review:MarketRatingContext,score:Int,comment:String):MarketRating {
        require(score in 1..5 && comment.length<=300){"Escolha de uma a cinco estrelas e use até 300 caracteres."}
        require(review.rater==owner && review.previous==null){"Avaliação já registrada ou de outra conta."}
        val clean=MarketRating(score,comment.trim().ifBlank{null})
        val fresh=context(review.match);check(fresh.rater==review.rater && fresh.subject==review.subject){"A negociação mudou."}
        fresh.previous?.let{check(it==clean){"Você já avaliou esta negociação."};return it}
        val reply=wire.send(MarketRequest("POST","rest/v1/ratings",body=mapOf("match_id" to fresh.match,"rater_id" to owner,"rated_id" to fresh.subject,"score" to score,"comment" to clean.comment)))
        if(reply.ok())return clean
        // A duplicate or uncertain HTTP receipt is not permission to POST again.
        if(reply.status==0 || reply.status==409 || reply.status>=500){
            val stored=readStored(fresh.match,fresh.subject);if(stored==clean)return stored
        }
        reply.requireSuccess();error("A avaliação não foi confirmada.")
    }
}
