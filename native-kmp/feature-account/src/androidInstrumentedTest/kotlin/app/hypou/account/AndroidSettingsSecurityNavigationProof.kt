package app.hypou.account

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.*
import org.junit.Test
import org.junit.Rule

/** Exact real Compose settings-to-existing-account dispatch with synthetic owner/wire only.
 * No password change, account deletion, provider, real network, or actual user mutation. */
@OptIn(ExperimentalTestApi::class)
class AndroidSettingsSecurityNavigationProof {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val a="10000000-0000-4000-8000-000000000001"
    private val b="10000000-0000-4000-8000-000000000002"
    private fun token(owner:String)="""{"access_token":"fixture-$owner","refresh_token":"fixture-r","expires_at":300000,"user":{"id":"$owner","email":"fixture@example.invalid","identities":[]}}"""
    private fun profile(owner:String)="""[{"user_id":"$owner","display_name":"Pessoa QA","location":"","bio":"","onboarding_completed":true}]"""
    private inner class Fixture:AccountWire,AccountVault,AccountLifecycle,AccountPreferences {
        @Volatile var raw:String?=token(a)
        val requests=CopyOnWriteArrayList<AccountRequest>()
        val replies=ConcurrentLinkedQueue<AccountReply>()
        val svc=AccountService(this,this,this)
        val controller=AccountController(svc)
        val bridge=SettingsBridge(AccountSettings(svc,this,this,null))
        @Volatile var heldPath:String?=null
        val entered=CompletableDeferred<Unit>()
        val released=CompletableDeferred<Unit>()
        override suspend fun send(request:AccountRequest):AccountReply {
            requests.add(request)
            if(request.path==heldPath){entered.complete(Unit);released.await()}
            return replies.poll() ?: error("Unexpected synthetic request")
        }
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override fun reminderDisabled()=false
        override fun setReminderDisabled(disabled:Boolean){}
        override fun clearPendingProposal(){}
    }
    private fun see(label:String){ui.waitUntil(10_000){
        ui.onAllNodesWithText(label,substring=false).fetchSemanticsNodes().size==1
    };ui.onNodeWithText(label,substring=false).assertExists()}
    private fun click(label:String){ui.onNodeWithText(label,substring=false).performScrollTo().assertIsEnabled().performClick()}
    private fun tag(id:String){ui.onNodeWithTag(id).performScrollTo().assertIsEnabled().performClick()}
    private fun mount(f:Fixture,route:()->Boolean={true}){
        f.replies+=AccountReply(200,profile(a))
        ui.setContent{MaterialTheme{AccountScreen(f.controller,settings=f.bridge,onAndroidProfileEditCurrent=route)}}
        see("Minha conta")
        check(f.requests.size==1 && f.requests.single().method=="GET")
    }
    private fun settings(){click("Preferências e bloqueios");see("Configurações")}
    private fun noMutation(f:Fixture){check(f.requests.size==1 && f.requests.single().path=="rest/v1/profiles" && f.raw==token(a))}
    private fun capturedClick(id:String):()->Boolean =
        checkNotNull(ui.onNodeWithTag(id).fetchSemanticsNode().config[SemanticsActions.OnClick].action)

    @Test fun settingsPasswordAndDeletionOpenExistingFormsWithoutSendingMutation(){
        val f=Fixture();mount(f);settings()
        see("Conta");tag("settings.security.password");see("Nova senha")
        ui.onNodeWithTag("account.password").assertExists()
        ui.onNodeWithTag("account.confirm").assertExists()
        noMutation(f)
        click("Voltar");see("Minha conta");settings();tag("settings.security.delete");see("Excluir conta")
        ui.onNodeWithTag("account.submit").assertIsNotEnabled()
        ui.onNode(isToggleable()).performScrollTo().performClick()
        ui.onNodeWithTag("account.submit").assertIsEnabled()
        // Consent is not a server action. Back out without submitting.
        click("Voltar");see("Minha conta");noMutation(f)
    }
    @Test fun settingsLogoutReusesExactAndroidGlobalReceiptOnce(){
        val f=Fixture();mount(f);settings()
        f.replies+=AccountReply(204,"")
        tag("settings.security.logout");see("Entre no Hypou");see("Sessão encerrada.")
        check(f.raw==null && f.requests.size==2 && f.replies.isEmpty())
        val r=f.requests.last()
        check(r.method=="POST" && r.path=="auth/v1/logout" && r.query==mapOf("scope" to "global") &&
            r.bearer=="fixture-$a" && r.payload==null)
    }
    @Test fun retiredSettingsVisitAndPauseCannotRearmAnOldAction(){
        val f=Fixture();val route=mutableStateOf(true);mount(f){route.value};settings()
        val old=capturedClick("settings.security.password")
        click("Voltar");see("Minha conta");settings()
        ui.runOnIdle{old()}
        see("Configurações");noMutation(f)
        val beforePause=capturedClick("settings.security.password")
        ui.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.runOnIdle{beforePause()}
        see("Configurações");noMutation(f)
        ui.runOnIdle{route.value=false}
        ui.onNodeWithTag("settings.security.password").assertIsNotEnabled()
        ui.onNodeWithTag("settings.security.logout").assertIsNotEnabled()
        ui.onNodeWithTag("settings.security.delete").assertIsNotEnabled()
        ui.runOnIdle{route.value=true}
        tag("settings.security.password");see("Nova senha");noMutation(f)
    }
    @Test fun pausedSecurityButtonCallbacksStayRetiredWhileFreshControlsRemainAdmitted(){
        val f=Fixture();mount(f);settings()
        val tags=listOf("settings.security.password","settings.security.logout","settings.security.delete")
        val beforePause=tags.map { id->
            ui.onNodeWithTag(id).assertIsEnabled()
            capturedClick(id)
        }
        ui.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        // All previously captured semantics actions must be inert, even if the
        // new foreground has already recomposed and enabled its exact controls.
        tags.forEach { ui.onNodeWithTag(it).assertIsEnabled() }
        ui.runOnIdle{beforePause.forEach { it() }}
        see("Configurações");noMutation(f)
        ui.onNodeWithText("Nova senha",substring=false).assertDoesNotExist()
        ui.onNodeWithTag("account.submit").assertDoesNotExist()
        tag("settings.security.delete");see("Excluir conta")
        ui.onNodeWithTag("account.submit").assertIsNotEnabled()
        click("Voltar");see("Minha conta");noMutation(f)
        settings();tag("settings.security.password");see("Nova senha");noMutation(f)
        click("Voltar");see("Minha conta");settings()
        f.replies+=AccountReply(204,"")
        tag("settings.security.logout");see("Entre no Hypou");see("Sessão encerrada.")
        check(f.raw==null && f.requests.size==2 && f.replies.isEmpty())
        val r=f.requests.last()
        check(r.method=="POST" && r.path=="auth/v1/logout" && r.query==mapOf("scope" to "global") &&
            r.bearer=="fixture-$a" && r.payload==null)
    }
    @Test fun retiredTransferredLogoutCannotClearVaultOrPublishLateGlobalReceipt(){
        val f=Fixture();val route=mutableStateOf(true);mount(f){route.value};settings()
        f.heldPath="auth/v1/logout";f.replies+=AccountReply(204,"")
        try {
            tag("settings.security.logout")
            ui.waitUntil(5_000){f.entered.isCompleted}
            see("Minha conta");ui.onNodeWithText("Sair",substring=false).assertIsNotEnabled()
            ui.runOnIdle{route.value=false};ui.waitForIdle()
            // Even an immediate same-owner route return cannot resurrect this observed retired transfer.
            ui.runOnIdle{route.value=true};ui.waitForIdle()
            f.released.complete(Unit)
            ui.waitUntil(5_000){ui.onAllNodes(hasText("Sair",substring=false) and isEnabled()).fetchSemanticsNodes().size==1}
            see("Minha conta")
            ui.onNodeWithText("Sessão encerrada.").assertDoesNotExist()
            check(f.raw==token(a) && f.requests.size==2 && f.requests.last().path=="auth/v1/logout")
        }finally{f.released.complete(Unit)}
    }
    @Test fun heldLocalOwnerReadCannotOpenPasswordAfterSettingsRouteRetires(){
        val f=Fixture();val route=mutableStateOf(true);mount(f){route.value};settings()
        f.heldPath="rest/v1/profiles";f.replies+=AccountReply(200,profile(a))
        val holder=CoroutineScope(Dispatchers.Default).async{f.svc.profile()}
        try{
            ui.waitUntil(5_000){f.entered.isCompleted}
            // The service mutex is occupied by the read; real Settings tap must wait for currentOwner.
            tag("settings.security.password");see("Minha conta")
            ui.onNodeWithText("Alterar senha",substring=false).assertIsNotEnabled()
            ui.runOnIdle{route.value=false};ui.waitForIdle()
            ui.runOnIdle{route.value=true};ui.waitForIdle()
            f.released.complete(Unit);runBlocking{withTimeout(5_000){holder.await()}}
            ui.waitUntil(5_000){ui.onAllNodes(hasText("Alterar senha",substring=false) and isEnabled()).fetchSemanticsNodes().size==1}
            see("Minha conta");ui.onNodeWithText("Nova senha").assertDoesNotExist()
            check(f.raw==token(a) && f.requests.size==2 && f.requests.all{it.method=="GET"})
            // A newly admitted tap can still navigate; no hidden controller-page change.
            settings();tag("settings.security.password");see("Nova senha")
        }finally{f.released.complete(Unit);holder.cancel()}
    }
    @Test fun changedVaultOwnerCannotDispatchOldSettingsIntentToNewOwner(){
        val f=Fixture();mount(f);settings()
        ui.runOnIdle{f.raw=token(b)}
        tag("settings.security.password");see("Entre no Hypou")
        check(f.raw==token(b) && f.requests.size==1 && f.replies.isEmpty())
    }
}
