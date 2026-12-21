package app.hypou.comms

/** DB-backed participant resolution is required before audience-sensitive writes. */
class ChatSafetyRules {
    val reasons=listOf("Golpe","Conteúdo impróprio","Assédio","Perfil falso","Outro")
    fun target(account:String,userA:String,userB:String):String? {
        val rules=ChatMediaRules()
        if(!listOf(account,userA,userB).all(rules::validMessageId)||userA.equals(userB,true))return null
        return when {account.equals(userA,true)->userB.lowercase();account.equals(userB,true)->userA.lowercase();else->null}
    }
    fun validReason(reason:String)=reason in reasons
    fun sameReport(reason:String,description:String?,existingReason:String,existingDescription:String?):Boolean =
        validReason(reason) && reason==existingReason && description.orEmpty()==existingDescription.orEmpty()
}
interface ChatAdministration {
    suspend fun inboxMode(before:ChatPageKey?,archived:Boolean):List<CommsThread>
    suspend fun archive(thread:String,archived:Boolean)
    suspend fun report(thread:String,reason:String,description:String)
    suspend fun block(thread:String):String
}
