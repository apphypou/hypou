package app.hypou.account

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Test callback records a link selection only. No host browser or mail app is launched. */
class AccountInformationUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    @Test fun legalAndAboutLinksRequireExplicitSelectionAndUseExactPublicDestinations(){
        val opened=mutableListOf<AccountInformationLink>()
        ui.setContent{MaterialTheme{Column{AccountInformationSection("0.1-dev (1)"){opened+=it;true}}}}
        ui.onNodeWithText("Hypou · 0.1-dev (1)").assertIsDisplayed()
        ui.runOnIdle{assertTrue(opened.isEmpty())}
        ui.onNodeWithTag("settings.information.terms").performClick()
        ui.onNodeWithTag("settings.information.privacy").performClick()
        ui.onNodeWithTag("settings.information.about").performClick()
        ui.onNodeWithText("Encontre itens, descubra interesses em comum e combine trocas com outras pessoas.").assertIsDisplayed()
        ui.onNodeWithText("Versão 0.1-dev (1)").assertIsDisplayed()
        ui.runOnIdle{assertEquals(listOf("https://app.hypou.app/termos","https://app.hypou.app/privacidade"),opened.map{it.url})}
        ui.onNodeWithTag("settings.information.support").performClick()
        ui.runOnIdle{assertEquals("mailto:hypouapp@gmail.com",opened.last().url);assertEquals(3,opened.size)}
        ui.onNodeWithTag("settings.information.close").performClick()
        ui.onNodeWithTag("settings.information.support").assertDoesNotExist()
    }
    @Test fun ownerChangeAndLogoutRetireAboutAndNeverReplayExternalSelection(){
        var owner by mutableStateOf<String?>("synthetic-A");val links=mutableListOf<Pair<String,AccountInformationLink>>()
        ui.setContent{MaterialTheme{Column{
            owner?.let{current->key(current){AccountInformationSection("0.1-dev (1)"){link->links+=current to link;true}}}
        }}}
        ui.onNodeWithTag("settings.information.about").performClick()
        ui.onNodeWithTag("settings.information.support").assertIsDisplayed()
        ui.runOnIdle{owner="synthetic-B"}
        ui.onNodeWithTag("settings.information.support").assertDoesNotExist()
        ui.runOnIdle{assertTrue(links.isEmpty())}
        ui.onNodeWithTag("settings.information.about").performClick()
        ui.runOnIdle{owner=null}
        ui.onNodeWithTag("settings.information.support").assertDoesNotExist()
        ui.onNodeWithTag("settings.information.terms").assertDoesNotExist()
        ui.runOnIdle{assertTrue(links.isEmpty())}
    }
    @Test fun launchFailureShowsHonestFallbackAndMissingVersionIsNotFabricated(){
        assertNull(formatInstalledVersion(null,1));assertNull(formatInstalledVersion(" ",7))
        assertEquals("0.1-dev (1)",formatInstalledVersion("0.1-dev",1));assertEquals("0.1-dev",formatInstalledVersion("0.1-dev",0))
        ui.setContent{MaterialTheme{Column{AccountInformationSection(null){false}}}}
        ui.onNodeWithTag("settings.information.terms").performClick()
        ui.onNodeWithText("https://app.hypou.app/termos",substring=true).assertIsDisplayed()
        ui.onNodeWithTag("settings.information.about").performClick()
        ui.onNodeWithText("Versão",substring=true).assertDoesNotExist()
        ui.onNodeWithTag("settings.information.support").performClick()
        ui.onNodeWithText("Não foi possível abrir o aplicativo de e-mail. Contato: hypouapp@gmail.com").assertIsDisplayed()
        ui.onNodeWithTag("settings.information.close").performClick()
        ui.onNodeWithText("Não foi possível abrir",substring=true).assertDoesNotExist()
    }
}
