package app.hypou.account

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.serialization.json.*
import org.junit.Rule
import org.junit.Test

/** Actual Android AccountScreen final step against an in-memory owner-scoped
 * fixture. No login network, provider, real account or host mutation. */
class AndroidOnboardingFinalChoiceTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val owner="00000000-0000-4000-8000-000000000001"
    private inner class Memory:AccountWire,AccountVault,AccountLifecycle {
        var raw:String?="""{"access_token":"fixture-access","refresh_token":"fixture-refresh","expires_at":9000,"user":{"id":"$owner","email":"fixture@example.com","identities":[{"provider":"email"}]}}"""
        var done=false;var categories=emptySet<String>()
        var finalUnknown=false
        var patches=0;var profileWrites=0;var categoryWrites=0
        val controller=AccountController(AccountService(this,this,this))
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        private fun profile()="""[{"user_id":"$owner","display_name":"Lia","location":"MG","bio":"Teste","onboarding_completed":$done}]"""
        override suspend fun send(request:AccountRequest):AccountReply{
            check(request.bearer=="fixture-access")
            return when(request.path){
                "rest/v1/profiles"->{
                    if(request.method=="PATCH"){
                        val payload=Json.parseToJsonElement(checkNotNull(request.payload)).jsonObject
                        if("display_name" in payload){
                            check(++profileWrites==1 && payload.keys==setOf("display_name","bio") &&
                                request.query==mapOf("user_id" to "eq.$owner","onboarding_completed" to "eq.false",
                                    "select" to "user_id,display_name,location,bio,onboarding_completed") &&
                                request.prefer=="return=representation" && !done)
                        }else{
                            patches++
                            if(finalUnknown)return AccountReply(503,"")
                            done=true
                        }
                    }
                    AccountReply(if(request.method=="POST")201 else 200,profile())
                }
                "rest/v1/rpc/replace_user_categories"->{
                    check(request.method=="POST")
                    val body=Json.parseToJsonElement(checkNotNull(request.payload)).jsonObject
                    check(body["p_user_id"]==JsonPrimitive(owner))
                    categories=body.getValue("p_categories").jsonArray.map{it.jsonPrimitive.content}.toSet()
                    categoryWrites++
                    AccountReply(200,"null")
                }
                "rest/v1/user_categories"->{
                    check(request.method=="GET" && request.query["user_id"]=="eq.$owner")
                    val rows=buildJsonArray{categories.sorted().forEach{category->add(buildJsonObject{put("user_id",owner);put("category",category)})}}
                    AccountReply(200,rows.toString())
                }
                else->error("Unexpected local onboarding route")
            }
        }
    }
    private fun mount(p:Memory,active:()->Boolean,completed:MutableList<AndroidOnboardingCompletion>,owners:MutableList<String?>){
        ui.setContent{MaterialTheme{
            AccountScreen(p.controller,onIdentityChanged={owners+=it},
                onAndroidOnboardingCurrent=active,onAndroidOnboardingCompleted={completed+=it})
        }}
    }
    private fun clickTag(tag:String){ui.onNodeWithTag(tag).performScrollTo().performClick()}
    private fun reachFinal(){
        ui.onNodeWithText("Etapa 1 de 3: Perfil").assertExists()
        clickTag("account.submit")
        ui.onNodeWithText("Etapa 2 de 3: Interesses").assertExists()
        clickTag("account.interest.Celulares")
        clickTag("account.interest.Livros")
        clickTag("account.submit")
        ui.onNodeWithText("Tudo pronto!").performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("account.onboarding.explore").assertExists()
        ui.onNodeWithTag("account.onboarding.firstListing").assertExists()
    }
    @Test fun finalPageDoesNotCompleteAndBackPreservesInterestsThenFirstListingIsExplicit(){
        val p=Memory();val completed=mutableListOf<AndroidOnboardingCompletion>();val owners=mutableListOf<String?>()
        mount(p,{true},completed,owners)
        reachFinal()
        ui.runOnIdle{check(p.categoryWrites==1 && p.patches==0 && !p.done && completed.isEmpty() && owner !in owners)}
        ui.onNodeWithText("Voltar",substring=false).performScrollTo().performClick()
        ui.onNodeWithTag("account.interest.Celulares").assertIsOn()
        ui.onNodeWithTag("account.interest.Livros").assertIsOn()
        clickTag("account.submit")
        ui.onNodeWithText("Tudo pronto!").performScrollTo().assertIsDisplayed()
        ui.runOnIdle{check(p.categoryWrites==2 && p.patches==0)}
        clickTag("account.onboarding.firstListing")
        ui.onNodeWithText("Minha conta").assertIsDisplayed()
        ui.runOnIdle{
            val receipt=completed.single()
            check(receipt.owner==owner && receipt.choice==AndroidOnboardingChoice.FIRST_LISTING)
            check(p.done && p.patches==1 && owner !in owners)
        }
    }
    @Test fun exploreChoiceIsExplicitAndRetiredHostTapCannotComplete(){
        val p=Memory();val completed=mutableListOf<AndroidOnboardingCompletion>();val owners=mutableListOf<String?>()
        val active=mutableStateOf(true)
        mount(p,{active.value},completed,owners)
        reachFinal()
        ui.runOnIdle{active.value=false}
        ui.onNodeWithTag("account.onboarding.explore").performScrollTo().performTouchInput{click(center)}
        ui.runOnIdle{check(p.patches==0 && completed.isEmpty());active.value=true}
        clickTag("account.onboarding.explore")
        ui.onNodeWithText("Minha conta").assertIsDisplayed()
        ui.runOnIdle{
            check(completed.single().choice==AndroidOnboardingChoice.EXPLORE)
            check(p.patches==1 && owner !in owners)
        }
    }

    @Test fun unknownFinalChoiceCannotBeDiscardedByBackAndSameChoiceOnlyVerifies(){
        val p=Memory().apply{finalUnknown=true}
        val completed=mutableListOf<AndroidOnboardingCompletion>();val owners=mutableListOf<String?>()
        mount(p,{true},completed,owners)
        reachFinal()
        clickTag("account.onboarding.firstListing")
        ui.onNodeWithText("Não foi possível confirmar a alteração.").assertExists()
        ui.runOnIdle{check(p.patches==1 && completed.isEmpty() && !p.done)}
        ui.onNodeWithText("Voltar",substring=false).performScrollTo().performClick()
        ui.onNodeWithText("A conclusão ainda não foi confirmada. Confira a mesma escolha antes de voltar.").assertExists()
        ui.onNodeWithText("Tudo pronto!").assertExists()
        ui.onNodeWithTag("account.interest.Celulares").assertDoesNotExist()
        ui.onNodeWithTag("account.onboarding.explore").assertIsNotEnabled()
        ui.runOnIdle{check(p.patches==1 && p.categoryWrites==1);p.done=true}
        clickTag("account.onboarding.firstListing")
        ui.onNodeWithText("Minha conta").assertIsDisplayed()
        ui.runOnIdle{check(completed.single().choice==AndroidOnboardingChoice.FIRST_LISTING && p.patches==1 && p.categoryWrites==1)}
    }

}
