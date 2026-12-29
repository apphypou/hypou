package app.hypou.market

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test

class AndroidManagedWishesTest {
    @get:Rule val ui=createComposeRule()
    private val id="11111111-1111-4111-8111-111111111111"
    private val old="2026-12-29T09:00:00Z"
    private val new="2026-12-29T09:01:00Z"
    private inner class Port:MarketWishManagement {
        var row:MarketWishRow?=MarketWishRow(id,"Livro","Azul",true,old)
        var writes=0;var reads=0;var commit=true;var blockReceipt=false
        override suspend fun wishPage(before:MarketCursor?):MarketWishPage {
            check(before==null);reads++
            if(writes>0&&blockReceipt)error("Leitura indisponível")
            return MarketWishPage(listOfNotNull(row),null)
        }
        override suspend fun saveManagedWish(wish:MarketWish){
            check(wish.id==id && wish.version==row?.version)
            writes++
            if(commit)row=row!!.copy(name=wish.name,details=wish.details,version=new)
        }
        override suspend fun setWishActive(id:String,version:String,active:Boolean){
            check(id==this@AndroidManagedWishesTest.id && version==row?.version);writes++
            if(commit)row=row!!.copy(active=active,version=new)
        }
        override suspend fun deleteWish(id:String,version:String) {
            check(id==this@AndroidManagedWishesTest.id && version==row?.version);writes++
            if(commit)row=null
        }
    }
    private fun mount(p:Port){ui.setContent{MaterialTheme{ManagedWishesScreen(p){}}}}
    private fun click(text:String){ui.onNodeWithText(text).performScrollTo().performClick()}
    @Test fun pauseRequiresConfirmationAndOwnerVersionedReadback(){
        val p=Port();mount(p)
        click("Pausar desejo")
        ui.runOnIdle{check(p.writes==0)}
        ui.onNodeWithText("Cancelar").performClick()
        ui.runOnIdle{check(p.writes==0 && p.row!!.active)}
        click("Pausar desejo")
        ui.onNodeWithText("Confirmar alteração").performClick()
        ui.onNodeWithText("Desejo pausado.").assertIsDisplayed()
        ui.onNodeWithText("Pausado").assertExists()
        ui.onNodeWithText("Ativar desejo").assertExists()
        ui.runOnIdle{check(p.writes==1 && p.row!!.version==new && !p.row!!.active)}
    }
    @Test fun editRequiresReviewAndPersistsExactOwnerRow(){
        val p=Port();mount(p);click("Editar desejo")
        ui.onNodeWithTag("market.wish.name").performTextReplacement("Livro novo")
        ui.onNodeWithTag("market.wish.details").performTextReplacement("Capa dura")
        ui.onNodeWithText("Revisar alterações").performClick()
        ui.runOnIdle{check(p.writes==0)}
        ui.onNodeWithText("Confirmar alteração").performClick()
        ui.onNodeWithText("Desejo atualizado.").assertExists()
        ui.onNodeWithText("Livro novo").assertExists()
        ui.onNodeWithText("Capa dura").assertExists()
        ui.runOnIdle{check(p.row!!.name=="Livro novo"&&p.row!!.details=="Capa dura"&&p.writes==1)}
    }
    @Test fun uncertainDeleteRequiresReadOnlyManualCheckBeforeSuccess(){
        val p=Port();p.blockReceipt=true;mount(p);click("Excluir desejo")
        ui.onNodeWithText("Confirmar alteração").performClick()
        ui.onNodeWithText("Conferir alteração").assertExists()
        ui.onNodeWithText("Desejo excluído.").assertDoesNotExist()
        ui.runOnIdle{check(p.writes==1 && p.row==null);p.blockReceipt=false}
        click("Conferir alteração")
        ui.onNodeWithText("Desejo excluído.").assertExists()
        ui.onNodeWithText("Nenhum desejo cadastrado.").assertExists()
        ui.runOnIdle{check(p.writes==1)}
    }
}
