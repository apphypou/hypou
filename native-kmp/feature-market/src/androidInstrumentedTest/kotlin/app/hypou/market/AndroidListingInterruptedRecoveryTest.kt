package app.hypou.market

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test

/** Real DurableMarketplace journal semantics with only an in-memory synthetic owner/replay. */
class AndroidListingInterruptedRecoveryTest {
    @get:Rule val ui=createComposeRule()
    private val owner="11111111-1111-4111-8111-111111111111"
    private val itemId="22222222-2222-4222-8222-222222222222"
    private val photoId="33333333-3333-4333-8333-333333333333"
    private inner class Disk:MarketJournalStorage,MarketPhotoVault {
        private val records=mutableMapOf<String,String>()
        private fun same(who:String){check(who==owner)}
        override fun read(owner:String,key:String):String?{same(owner);return records[key]}
        override fun keys(owner:String):List<String>{same(owner);return records.keys.sorted()}
        override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean{
            same(owner)
            if(records[key]!=expected)return false
            if(next==null)records.remove(key) else records[key]=next
            return true
        }
        override fun stage(owner:String,id:String,jpeg:ByteArray){error("Existing photo requires no new staging.")}
        override fun load(owner:String,id:String):ByteArray?=error("Existing photo requires no local bytes.")
        override fun remove(owner:String,id:String){error("No photo cleanup in this journey.")}
    }
    private inner class Port:MarketRepository by MarketFixture(),MarketReplay {
        private val existing=MarketListing(itemId,"Livro A","Descrição de teste","Livros","used","BH",2000,1,
            listOf(MarketPhoto(photoId,true)),false,editing=true)
        @Volatile var listReads=0
        @Volatile var writes=0
        val seen=mutableListOf<Pair<String,Boolean>>()
        override suspend fun listings():List<MarketListing>{listReads++;return listOf(existing)}
        override suspend fun trades()=emptyList<MarketTrade>()
        override suspend fun priorOffer(requestId:String):String?=error("Not an offer.")
        override suspend fun writeListing(listing:MarketListing,journal:MarketProgress?,retry:Boolean):MarketModeration{
            check(listing.id==itemId && listing.name=="Livro B" && listing.photos==existing.photos)
            val progress=checkNotNull(journal)
            seen+=listing.id to retry;writes++
            if(!retry){
                check(writes==1 && progress.phase()=="pending")
                progress.record("moderation")
                error("Envio não confirmado.")
            }
            check(writes==2 && progress.phase()=="moderation")
            return MarketModeration("queued","Anúncio enviado para análise.")
        }
    }
    private fun scroll(matcher:SemanticsMatcher){
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
    }
    private fun action(text:String){
        scroll(hasText(text));ui.onNodeWithText(text).performClick()
    }
    @Test fun leavingInterruptedListingSurfacesActualJournalAndRetriesOnlyAfterExplicitReview(){
        val p=Port();val disk=Disk();val service=DurableMarketplace(owner,p,p,disk,disk)
        ui.setContent{MaterialTheme{MarketScreen(service,service::stagePhoto,fixture=true)}}
        action("Livro A · Editar")
        val name=hasSetTextAction() and hasText("Nome")
        scroll(name);ui.onNode(name).performTextReplacement("Livro B")
        scroll(isToggleable());ui.onNode(isToggleable()).performClick()
        action("Enviar para análise")
        ui.waitUntil(timeoutMillis=5_000L){ui.onAllNodesWithText("Envio não confirmado.").fetchSemanticsNodes().isNotEmpty()}
        ui.runOnIdle{
            val a=service.pending().single()
            check(a.key=="l-"+itemId && a.label=="Livro B" && !a.completed && p.writes==1 && p.seen==listOf(itemId to false))
        }
        action("Voltar")
        ui.onNodeWithText("Propostas").assertExists()
        ui.onNodeWithText("Descartar alterações?").assertDoesNotExist()
        // No manual parent refresh and no replay: parent reads the saved attempt on close.
        ui.waitUntil(timeoutMillis=5_000L){p.listReads>=2}
        action("Livro B · Retomar")
        ui.onNodeWithText("Retomar envio?").assertIsDisplayed()
        ui.runOnIdle{check(p.writes==1 && !service.pending().single().completed)}
        ui.onNodeWithText("Voltar").performClick()
        action("Livro B · Retomar")
        ui.runOnIdle{check(p.writes==1 && p.seen==listOf(itemId to false))}
        ui.onNodeWithText("Confirmar envio").performClick()
        ui.waitUntil(timeoutMillis=5_000L){p.writes==2 && p.listReads>=3}
        scroll(hasText("Livro B · Concluído · limpar"))
        ui.onNodeWithText("Livro B · Concluído · limpar").assertExists()
        ui.runOnIdle{check(p.seen==listOf(itemId to false,itemId to true) &&
            service.pending().single().let{it.completed && it.key=="l-"+itemId})}
    }
}
