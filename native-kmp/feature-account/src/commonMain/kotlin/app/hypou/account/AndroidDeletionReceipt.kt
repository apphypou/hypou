package app.hypou.account

/** Exact contract of production delete-account/requestDeletion.ts: enqueue
 * completed request; actual deletion has not completed yet.
 */
internal enum class AndroidDeletionReceipt { SCHEDULED, SCHEDULED_APPLE_MANUAL }
private val jsonSpace=setOf(' ','\t','\r','\n')
private val field=Regex("""[ \t\r\n]*"(success|scheduled|apple_revocation)"[ \t\r\n]*:[ \t\r\n]*(true|"manual_required"|"not_applicable")[ \t\r\n]*""")

/** Only the three fixed unescaped fields emitted by the endpoint are admitted.
 * Reject duplicate/extra keys, ambiguous values, non-boolean success and
 * unexpected provider state; the fixed shape contains no arbitrary strings.
 */
internal fun parseAndroidDeletionReceipt(raw:String,appleLinked:Boolean):AndroidDeletionReceipt? {
    if(raw.length !in 1..1024)return null
    val objectText=raw.trim{it in jsonSpace}
    if(!objectText.startsWith("{") || !objectText.endsWith("}"))return null
    val fields=objectText.substring(1,objectText.length-1).split(',')
    if(fields.size!=3)return null
    val values=mutableMapOf<String,String>()
    for(entry in fields){
        val parsed=field.matchEntire(entry) ?:return null
        if(values.put(parsed.groupValues[1],parsed.groupValues[2])!=null)return null
    }
    if(values["success"]!="true" || values["scheduled"]!="true")return null
    return if(appleLinked && values["apple_revocation"]=="\"manual_required\"")AndroidDeletionReceipt.SCHEDULED_APPLE_MANUAL
        else if(!appleLinked && values["apple_revocation"]=="\"not_applicable\"")AndroidDeletionReceipt.SCHEDULED
        else null
}
internal const val ANDROID_DELETION_UNCONFIRMED="Não foi possível confirmar o pedido. Verifique o status antes de enviar novamente."
internal const val ANDROID_DELETION_SCHEDULED="Pedido de exclusão enviado. Seus dados serão apagados após o processamento."
internal const val ANDROID_APPLE_DELETION_SCHEDULED="Pedido de exclusão enviado. Remova também o acesso do Hypou em Iniciar sessão com a Apple na sua Conta Apple."
internal const val ANDROID_APPLE_DELETION_GUIDANCE="Se sua conta usa Apple, o pedido de exclusão continua. Remova também o acesso do Hypou na sua Conta Apple."
internal fun androidDeletionConfirmation(receipt:AndroidDeletionReceipt)=when(receipt){
    AndroidDeletionReceipt.SCHEDULED->ANDROID_DELETION_SCHEDULED
    AndroidDeletionReceipt.SCHEDULED_APPLE_MANUAL->ANDROID_APPLE_DELETION_SCHEDULED
}
