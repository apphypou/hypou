package app.hypou.account

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.hypou.account.kmp.R

/** Same project-owned artwork and tagline as Hypou's production authentication flow. */
@Composable internal fun AccountCanvas(page: AccountPage, content: @Composable ColumnScope.() -> Unit) {
    val auth = page == AccountPage.LOGIN || page == AccountPage.REGISTER
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        if (auth) {
            Image(painterResource(R.drawable.hypou_account_marketplace), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .70f)))
        }
        key(page) {
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (auth) {
                    Image(painterResource(R.drawable.hypou_account_mark), "Hypou", Modifier.align(Alignment.CenterHorizontally).width(195.dp).height(82.dp))
                    Text("Troque o que não usa.\nEncontre o que precisa.", Modifier.fillMaxWidth().semantics { heading() },
                        textAlign = TextAlign.Center, color = Color.White, style = MaterialTheme.typography.headlineSmall)
                }
                Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface.copy(alpha = if(auth) .95f else 1f),
                    shape = MaterialTheme.shapes.extraLarge) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
                }
            }
        }
    }
}
