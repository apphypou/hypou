package app.hypou.market

/** Role and lifecycle filters mirror the current production Propostas screen. */
internal enum class TradeFilter(val label: String) {
    RECEIVED("Recebidas"), SENT("Enviadas"), ALL("Todas"), CANCELLED("Canceladas"), COMPLETED("Concluídas");
    fun includes(t: MarketTrade): Boolean = when(this) {
        RECEIVED -> !t.sideA && t.status in setOf("proposal","accepted")
        SENT -> t.sideA && t.status in setOf("proposal","accepted")
        ALL -> true
        CANCELLED -> t.status in setOf("cancelled","rejected")
        COMPLETED -> t.status == "completed"
    }
}
internal fun MarketModeration.receiptText(): String = when(state) {
    "approved" -> "Anúncio aprovado."
    "queued" -> "Anúncio recebido. Aguardando análise."
    "saved" -> "Alterações salvas."
    "rejected" -> "Anúncio recusado." + reason.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
    else -> error("Resultado não confirmado. Confira os envios antes de tentar novamente.")
}

/** Owner-read snapshot only: do not imply discoverability or invent a reservation. */
internal data class OwnerListingLabels(val status:String,val stock:String,val reserved:String,val available:String)
internal fun MarketListing.ownerLabels():OwnerListingLabels {
    val snapshot=runCatching{revision()}.getOrNull()
    val status=when(snapshot?.status) {
        "active" -> "Ativo"
        "pending_moderation" -> "Em análise"
        "rejected" -> "Não aprovado"
        "inactive" -> "Inativo"
        "completed" -> "Concluído"
        else -> "Status indisponível"
    }
    val total=stock.takeIf{it>=0}
    val reserved=snapshot?.let{rev->rev.reserved.takeIf{total!=null && it in 0..total &&
        rev.original["stock_quantity"]?.toIntOrNull()==total}}
    return OwnerListingLabels(status,
        "Estoque total: "+(total?.toString() ?: "indisponível"),
        "Reservadas: "+(reserved?.toString() ?: "indisponível"),
        "Disponíveis no estoque: "+(if(total!=null && reserved!=null)(total-reserved).toString() else "indisponível"))
}
