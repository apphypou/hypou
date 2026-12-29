package app.hypou.account

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test

/** Render actual Profile entry actions without an account or credentials. */
class AndroidProfileCommerceActionsTest {
    @get:Rule val ui=createComposeRule()
    @Test fun enabledButtonsDeliverExactDestinationAndDisabledDoNotDeliver(){
        val enabled=mutableStateOf(true)
        val opened=mutableListOf<ProfileCommerceDestination>()
        ui.setContent{MaterialTheme{Column{ProfileCommerceActions(enabled.value){opened+=it}}}}
        ui.onNodeWithTag("account.commerce.create").assertTextContains("Cadastrar novo item").performClick()
        ui.onNodeWithTag("account.commerce.items").assertTextContains("Meus Itens").performClick()
        ui.onNodeWithTag("account.commerce.saved").assertTextContains("Itens Salvos").performClick()
        ui.onNodeWithTag("account.commerce.wishes").assertTextContains("Meus desejos").performClick()
        ui.runOnIdle{
            check(opened==listOf(ProfileCommerceDestination.CREATE,ProfileCommerceDestination.ITEMS,ProfileCommerceDestination.SAVED,ProfileCommerceDestination.WISHES))
            enabled.value=false
        }
        ui.onNodeWithTag("account.commerce.create").assertIsNotEnabled().performTouchInput{click(center)}
        ui.onNodeWithTag("account.commerce.items").assertIsNotEnabled().performTouchInput{click(center)}
        ui.onNodeWithTag("account.commerce.saved").assertIsNotEnabled().performTouchInput{click(center)}
        ui.onNodeWithTag("account.commerce.wishes").assertIsNotEnabled().performTouchInput{click(center)}
        ui.runOnIdle{check(opened.size==4)}
    }
}
