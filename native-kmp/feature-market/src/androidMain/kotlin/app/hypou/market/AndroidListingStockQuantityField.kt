package app.hypou.market

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** Field policy only; the remote write still rechecks current reservations. */
internal data class ListingStockPolicy(val initial:Int,val reserved:Int?,val editing:Boolean,val soldOut:Boolean) {
    val min:Int get()=maxOf(1,reserved ?: 1)
    fun quantity(raw:String):Int? = raw.takeIf { it.isNotEmpty() && it.all { c->c in '0'..'9' } }
        ?.toIntOrNull()?.takeIf { it in min..9999 }
}
internal fun listingStockPolicy(initial:MarketListing?):ListingStockPolicy {
    val snapshot=initial?.let { runCatching{it.revision()}.getOrNull() }
    val reserved=snapshot?.reserved?.takeIf {
        initial!=null && initial.stock in 0..9999 && it in 0..initial.stock &&
        snapshot?.original?.get("stock_quantity")?.toIntOrNull()==initial.stock
    }
    // A sold-out listing stays at zero until the owner explicitly elects to restock.
    return ListingStockPolicy(initial?.stock ?: 1,reserved,initial!=null,
        initial!=null && initial.stock==0 && snapshot?.status=="inactive" && reserved==0)
}
@Composable
internal fun ListingStockQuantityField(value:String,policy:ListingStockPolicy,enabled:Boolean,onChange:(String)->Unit) {
    val quantity=policy.quantity(value)
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick={quantity?.let{onChange((it-1).toString())}},
                enabled=enabled && quantity!=null && quantity>policy.min,contentPadding=PaddingValues(0.dp),
                modifier=Modifier.size(48.dp).semantics{contentDescription="Diminuir quantidade em estoque"}) { Text("−") }
            OutlinedTextField(value,onChange,label={Text("Quantidade em estoque")},singleLine=true,isError=quantity==null,
                enabled=enabled,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),
                modifier=Modifier.weight(1f).testTag("listing-stock-quantity"))
            OutlinedButton(onClick={quantity?.let{onChange((it+1).toString())}},
                enabled=enabled && quantity!=null && quantity<9999,contentPadding=PaddingValues(0.dp),
                modifier=Modifier.size(48.dp).semantics{contentDescription="Aumentar quantidade em estoque"}) { Text("+") }
        }
        Text("Inclua as unidades reservadas no total. O valor informado é por unidade. O saldo diminui quando a troca é concluída.",
            style=MaterialTheme.typography.bodySmall)
        if(policy.editing) {
            Text(policy.reserved?.let{"Reservadas: "+it} ?: "Reservas indisponíveis. Atualize o anúncio para conferir.",
                style=MaterialTheme.typography.bodySmall)
        }
        if(policy.soldOut){
            Text("Anúncio sem estoque. Ao salvar uma nova quantidade, ele volta para análise.",style=MaterialTheme.typography.bodySmall)
            if(value=="0")TextButton(enabled=enabled,onClick={onChange(policy.min.toString())}){Text("Repor estoque")}
        }
        if(quantity==null) Text("Informe uma quantidade inteira entre ${policy.min} e 9999.",
            color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
    }
}
