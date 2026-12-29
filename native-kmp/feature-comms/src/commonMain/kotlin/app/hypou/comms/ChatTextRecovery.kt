package app.hypou.comms

/** Only a submitted/ambiguous text attempt, never a raw typing draft or credential. */
data class ChatTextScope(val owner:String,val digest:String)

/** Android implementation owns the encrypted storage and invalidation epoch. The host
 * supplies an admitted session correlation value, not a token or URI. */
interface ChatTextRecoveryJournal {
    fun generation():Long
    suspend fun admit(scope:ChatTextScope,expectedGeneration:Long):Long?
    suspend fun load(scope:ChatTextScope,generation:Long,thread:String):PendingSend?
    suspend fun retain(scope:ChatTextScope,generation:Long,pending:PendingSend):Boolean
    suspend fun discard(scope:ChatTextScope,generation:Long,pending:PendingSend):Boolean
    suspend fun retireScope(scope:ChatTextScope,generation:Long):Boolean
    suspend fun retireAll()
}
