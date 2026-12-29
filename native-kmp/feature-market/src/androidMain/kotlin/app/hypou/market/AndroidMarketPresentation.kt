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
