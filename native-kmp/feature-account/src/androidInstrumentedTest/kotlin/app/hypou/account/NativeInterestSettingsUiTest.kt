package app.hypou.account

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Real SettingsBridge + AccountService over an exact synthetic wire; no network or real data. */
@OptIn(ExperimentalTestApi::class)
class NativeInterestSettingsUiTest {
    @get:Rule val ui=createComposeRule()
    private val a="10000000-0000-4000-8000-000000000001"
    private val b="10000000-0000-4000-8000-000000000002"
    private fun session(owner:String)="""{"access_token":"fixture-$owner","refresh_token":"fixture-r","expires_at":300000,"user":{"id":"$owner","email":"fixture@example.invalid","identities":[]}}"""
    private inner class Fixture:AccountWire,AccountLifecycle,AccountPreferences {
        @Volatile var raw:String?=session(a)
        val vault=object:AccountVault {override fun load()=raw;override fun store(session:String?){raw=session}}
        val api=SettingsBridge(AccountSettings(AccountService(this,vault,this),this,this,null))
        val replies=ConcurrentLinkedQueue<AccountReply>()
        val requests=CopyOnWriteArrayList<AccountRequest>()
        fun reply(body:String="{}",status:Int=200){replies.add(AccountReply(status,body))}
        override suspend fun send(request:AccountRequest):AccountReply {
            requests.add(request);return replies.poll() ?: error("Unexpected synthetic request")
        }
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        private var disabled=false
        override fun reminderDisabled()=disabled
        override fun setReminderDisabled(disabled:Boolean){this.disabled=disabled}
        override fun clearPendingProposal(){}
        fun writes()=requests.count{it.method=="POST" && it.path=="rest/v1/rpc/replace_user_categories"}
    }
    private val old="""[{"category":"Moda"}]"""
    private val both="""[{"category":"Moda"},{"category":"Livros"}]"""
    private fun see(text:String){ui.waitUntil(10_000){ui.onAllNodesWithText(text,substring=false).fetchSemanticsNodes().size==1}}
    private fun clickTag(tag:String){ui.onNodeWithTag(tag).performClick();ui.waitForIdle()}
    private fun choice(item:String)=ui.onNodeWithTag("settings.interests.choice."+item)
    @Test fun uncertainInterestWritePreservesDraftAndReadOnlyCheckBeforeExplicitRetry(){
        val f=Fixture();f.reply(old)
        ui.setContent{MaterialTheme{AccountInterestSettings(f.api,a)}}
        assertTrue(f.requests.isEmpty());clickTag("settings.interests.open")
        ui.waitUntil(10_000){ui.onAllNodesWithTag("settings.interests.choice.Moda").fetchSemanticsNodes().size==1}
        choice("Moda").assertIsOn();choice("Livros").performScrollTo().assertIsOff().performClick();see("Salvar interesses")
        f.reply(old);f.reply(status=503);f.reply(status=503);clickTag("settings.interests.submit")
        see("Verificar seleção");choice("Livros").assertIsOn().assertIsNotEnabled();assertEquals(1,f.writes())
        f.reply(old);clickTag("settings.interests.submit");see("Salvar interesses")
        choice("Livros").assertIsOn().assertIsEnabled();assertEquals(1,f.writes())
        f.reply(old);f.reply();f.reply(both);clickTag("settings.interests.submit")
        see("Interesses confirmados.");assertEquals(2,f.writes())
        ui.onNodeWithTag("settings.interests.submit").assertDoesNotExist()
        assertTrue(f.requests.all{it.path in setOf("rest/v1/user_categories","rest/v1/rpc/replace_user_categories")})
    }
    @Test fun failedBlockedReadDoesNotPreventIndependentInterestsOrAvatarEntry(){
        val f=Fixture()
        ui.setContent{MaterialTheme{AccountSettingsPanel(f.api,a){}}}
        ui.waitForIdle();assertTrue(f.requests.isEmpty())
        f.reply(status=503);ui.onNodeWithText("Ver pessoas bloqueadas").performScrollTo().performClick()
        see("Atualizar pessoas bloqueadas");ui.onNodeWithText("Escolher foto de perfil").assertIsEnabled()
        f.reply(old);clickTag("settings.interests.open")
        ui.waitUntil(10_000){ui.onAllNodesWithTag("settings.interests.choice.Moda").fetchSemanticsNodes().size==1}
        choice("Moda").assertIsOn()
        assertEquals(listOf("rest/v1/rpc/get_my_blocked_users","rest/v1/user_categories"),f.requests.map{it.path})
        assertEquals(0,f.writes())
    }
    @Test fun replacingOwnerClosesUnsavedDraftAndReopensOnlyOwnSelection(){
        val f=Fixture();val owner=mutableStateOf(a);f.reply(old)
        ui.setContent{MaterialTheme{AccountInterestSettings(f.api,owner.value)}}
        clickTag("settings.interests.open")
        ui.waitUntil(10_000){ui.onAllNodesWithTag("settings.interests.choice.Moda").fetchSemanticsNodes().size==1}
        choice("Livros").performScrollTo().performClick();see("Salvar interesses")
        ui.runOnIdle{f.raw=session(b);owner.value=b}
        ui.onNodeWithTag("settings.interests.submit").assertDoesNotExist()
        f.reply("""[{"category":"Esportes"}]""");clickTag("settings.interests.open")
        ui.waitUntil(10_000){ui.onAllNodesWithTag("settings.interests.choice.Moda").fetchSemanticsNodes().size==1}
        choice("Moda").assertIsOff();choice("Livros").assertIsOff();choice("Esportes").assertIsOn()
        assertEquals(listOf("eq.$a","eq.$b"),f.requests.map{it.query["user_id"]});assertEquals(0,f.writes())
    }
    @Test fun unblockRequiresExplicitConfirmationAndFreshOwnerReadback(){
        val f=Fixture();val row="""[{"user_id":"$b","display_name":"Pessoa sintética"}]"""
        ui.setContent{MaterialTheme{AccountSettingsPanel(f.api,a){}}}
        f.reply(row);ui.onNodeWithText("Ver pessoas bloqueadas").performScrollTo().performClick()
        see("Desbloquear Pessoa sintética");ui.onNodeWithText("Desbloquear Pessoa sintética").performScrollTo().performClick()
        see("Desbloquear Pessoa sintética?");assertEquals(1,f.requests.size)
        ui.onNodeWithText("Cancelar").performClick();assertEquals(1,f.requests.size)
        ui.onNodeWithText("Desbloquear Pessoa sintética").performScrollTo().performClick()
        f.reply(status=204);f.reply("[]");ui.onNodeWithText("Desbloquear",substring=false).performClick()
        see("Nenhuma pessoa bloqueada.")
        assertEquals(listOf("POST","DELETE","POST"),f.requests.map{it.method})
        assertEquals(mapOf("blocker_id" to "eq.$a","blocked_id" to "eq.$b"),f.requests[1].query)
        assertTrue(f.requests.all{it.bearer=="fixture-$a"})
    }
}
