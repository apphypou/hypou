package app.hypou.market

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import app.hypou.shared.*
import kotlinx.serialization.json.*
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class AndroidWishCreationUiTest {
    @get:Rule val ui=createComposeRule()
    private val owner="11111111-1111-4111-8111-111111111111"
    private val other="22222222-2222-4222-8222-222222222222"
    private val stamp="2026-12-29T09:50:00Z"
    private val root=File(InstrumentationRegistry.getInstrumentation().targetContext.noBackupFilesDir,"hypou-wish-ui-"+UUID.randomUUID())
    private val members=mutableListOf<DurableMarketplace>()
    @After fun cleanup(){members.forEach{it.closeProposalSession()};check(root.deleteRecursively());check(!root.exists())}
    private inner class Port(val who:String):ApiTransport {
        val posts=mutableListOf<String>()
        val exactReads=mutableListOf<String>()
        var commit=true
        var lost=true
        var failNextReceipt=false
        var failAfterWrite=false
        private var saved:String?=null
        private val select="id,user_id,name,details,is_active,created_at,updated_at"
        private fun row(id:String)=buildJsonObject{
            put("id",id);put("user_id",who);put("name","Violão");put("details","Capa");put("is_active",true);put("created_at",stamp);put("updated_at",stamp)
        }
        private fun current(id:String?=saved)=buildJsonArray{if(saved!=null&&id==saved)add(row(requireNotNull(saved)))}.toString()
        override suspend fun execute(q:ApiRequest):ApiResponse {
            check(q.authenticated && q.path==listOf("rest","v1","wishlist_items"))
            return when(q.method){
                "GET"->{
                    check(q.query["user_id"]=="eq."+who && q.query["select"]==select && q.body==null)
                    if(q.query.containsKey("id")){
                        check(q.query.keys==setOf("id","user_id","select"))
                        val id=MarketRules.uuid(q.query.getValue("id").also{check(it.startsWith("eq."))}.drop(3))
                        exactReads+=id
                        if(failNextReceipt){failNextReceipt=false;ApiResponse(503,"")}else ApiResponse(200,current(id))
                    }else{
                        check(q.query==mapOf("user_id" to "eq."+who,"select" to select,"order" to "created_at.desc,id.desc","limit" to "500"))
                        ApiResponse(200,current())
                    }
                }
                "POST"->{
                    check(q.query.isEmpty() && q.headers==mapOf("Prefer" to "return=representation"))
                    val body=Json.parseToJsonElement(requireNotNull(q.body)).jsonObject
                    check(body.keys==setOf("id","user_id","name","details"))
                    check(body["user_id"]?.jsonPrimitive?.content==who && body["name"]?.jsonPrimitive?.content=="Violão" && body["details"]?.jsonPrimitive?.content=="Capa")
                    val id=MarketRules.uuid(body.getValue("id").jsonPrimitive.content)
                    posts+=id
                    if(commit)saved=id
                    if(failAfterWrite){failAfterWrite=false;failNextReceipt=true}
                    ApiResponse(if(lost)503 else 201,"")
                }
                else->error("Unexpected mutation in synthetic creation fixture")
            }
        }
    }
    private fun member(p:Port):DurableMarketplace {
        val store=MarketFileStore(root)
        val wire=A1MarketTransport(p.who,p,MarketBinaryGateway{error("No media")})
        val remote=RemoteMarketplace(p.who,"https://fixture.invalid",wire)
        val scoped=ScopedProposalMarket(p.who,remote,wire)
        return DurableMarketplace(p.who,scoped,scoped,store,store).also{members+=it}
    }
    private fun openReview(){
        ui.onNodeWithText("Adicionar desejo").performScrollTo().performClick()
        ui.onNodeWithTag("market.wish.new.name").performTextReplacement("Violão")
        ui.onNodeWithTag("market.wish.new.details").performTextReplacement("Capa")
        ui.onNodeWithText("Revisar cadastro").performClick()
    }
    @Test fun committedLostResponseReopensAndManualCheckNeverReposts(){
        val p=Port(owner);val first=member(p);val current=mutableStateOf(first)
        ui.setContent{MaterialTheme{ManagedWishesScreen(current.value){}}}
        openReview();ui.runOnIdle{check(p.posts.isEmpty())}
        ui.onNodeWithText("Cancelar").performClick();ui.runOnIdle{check(p.posts.isEmpty())}
        openReview();ui.runOnIdle{check(p.posts.isEmpty());p.failNextReceipt=false}
        // Fail precisely the post-write read, not the preflight: port already committed
        // but its first receipt must be unavailable. Set failure below after first POST.
        ui.runOnIdle{p.failAfterWrite=true}
        ui.onNodeWithText("Confirmar cadastro").performClick()
        ui.onNodeWithText("Conferir cadastro").assertExists();ui.onNodeWithText("Desejo adicionado.").assertDoesNotExist()
        ui.runOnIdle{check(p.posts.size==1);check(first.pendingWishCreations().single().id==p.posts.single());first.closeProposalSession();current.value=member(p)}
        ui.onNodeWithText("Cadastro pendente: Violão").assertExists()
        ui.runOnIdle{check(p.posts.size==1)}
        ui.onNodeWithText("Conferir cadastro").performScrollTo().performClick()
        ui.onNodeWithText("Desejo adicionado.").assertExists()
        ui.runOnIdle{check(p.posts.size==1);check(current.value.pendingWishCreations().isEmpty());check(p.exactReads.all{it==p.posts.single()})}
    }
    @Test fun absentAfterLossRequiresExplicitSameIdRetry(){
        val p=Port(owner);p.commit=false;val m=member(p)
        ui.setContent{MaterialTheme{ManagedWishesScreen(m){}}}
        openReview();ui.runOnIdle{check(p.posts.isEmpty())}
        ui.onNodeWithText("Confirmar cadastro").performClick()
        ui.onNodeWithText("Conferir cadastro").performScrollTo().performClick()
        ui.onNodeWithText("Cadastro ainda não confirmado.",substring=true).assertExists()
        ui.runOnIdle{check(p.posts.size==1);p.commit=true;p.lost=false}
        ui.onNodeWithText("Revisar mesmo envio").performScrollTo().performClick()
        ui.runOnIdle{check(p.posts.size==1)}
        ui.onNodeWithText("Confirmar cadastro").performClick()
        ui.onNodeWithText("Desejo adicionado.").assertExists()
        ui.runOnIdle{check(p.posts.size==2 && p.posts.distinct().size==1);check(p.exactReads.all{it==p.posts.first()});check(m.pendingWishCreations().isEmpty())}
    }
    @Test fun replacingOwnerNeverExposesOrSendsPriorPendingWish(){
        val a=Port(owner);a.commit=false;val original=member(a);val current=mutableStateOf(original)
        ui.setContent{MaterialTheme{ManagedWishesScreen(current.value){}}}
        openReview();ui.onNodeWithText("Confirmar cadastro").performClick()
        ui.onNodeWithText("Cadastro pendente: Violão").assertExists()
        val b=Port(other)
        ui.runOnIdle{check(a.posts.size==1);original.closeProposalSession();current.value=member(b)}
        ui.onNodeWithText("Cadastro pendente: Violão").assertDoesNotExist()
        ui.onNodeWithText("Conferir cadastro").assertDoesNotExist()
        ui.onNodeWithText("Nenhum desejo cadastrado.").assertExists()
        ui.runOnIdle{check(a.posts.size==1 && b.posts.isEmpty() && b.exactReads.isEmpty());check(current.value.pendingWishCreations().isEmpty());check(MarketFileStore(root).read(owner,"w-pending")!=null)}
    }
}
