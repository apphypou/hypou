package app.hypou.comms

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URL
import java.security.cert.Certificate
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.HttpsURLConnection

/** Actual Compose list and actual HTTPS gateway on an entirely in-memory fixture. */
@RunWith(AndroidJUnit4::class)
class AndroidBulkArchiveProof {
    @get:Rule val ui=createComposeRule()
    private val me="00000000-0000-4000-8000-000000000001"
    private val a="00000000-0000-4000-8000-000000000002"
    private val b="00000000-0000-4000-8000-000000000003"
    private val h="00000000-0000-4000-8000-000000000004"

    private fun row(id:String,name:String,hype:Boolean=false)=
        """{"id":"$id","last_message_at":"2026-12-29T12:00:00Z","unread_count":0,"other_user":{"display_name":"$name"},"match_status":"accepted","last_message":null,"hype_opened_at":${if(hype)"null" else "\"2026-12-29T11:00:00Z\""},"other_item":{"name":"Item"}}"""

    private class Local(url:URL,val answer:(Local)->Pair<Int,String>):HttpsURLConnection(url){
        val sent=ByteArrayOutputStream()
        private val response by lazy{answer(this)}
        override fun getResponseCode()=response.first
        override fun getInputStream()=ByteArrayInputStream(response.second.toByteArray())
        override fun getOutputStream()=sent
        override fun disconnect(){}
        override fun connect(){}
        override fun usingProxy()=false
        override fun getCipherSuite()="fixture"
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }
    @Test fun selectionExcludesNewHypesAndOnlyExplicitConfirmationDispatches(){
        val archived=CopyOnWriteArrayList<String>()
        val writes=CopyOnWriteArrayList<String>()
        val all=CopyOnWriteArrayList<String>()
        val g=AndroidCommsGateway("https://fixture.example.invalid","fixture-public",me,
            {ChatIdentity(me,"synthetic-fixture-only")},{_,_->CommsSubscription{}},{url->
                Local(url){conn->
                    all.add(conn.requestMethod+" "+url.path)
                    when(url.path){
                        "/rest/v1/rpc/conversation_page"->{
                            val rows=listOf(a to row(a,"Ana"),b to row(b,"Bia"),h to row(h,"Hype",true))
                            200 to rows.filter{it.first !in archived}.joinToString(",",prefix="[",postfix="]"){it.second}
                        }
                        "/rest/v1/conversation_archives"->{
                            if(conn.requestMethod=="POST"){
                                val p=org.json.JSONObject(conn.sent.toString("UTF-8"))
                                check(p.getString("user_id")==me)
                                val id=p.getString("conversation_id")
                                check(id in listOf(a,b));writes.add(id);archived.add(id)
                                201 to ""
                            }else{
                                val id=java.net.URLDecoder.decode(url.query,"UTF-8").split("&").single{it.startsWith("conversation_id=eq.")}.substringAfter("eq.")
                                200 to if(id in archived)"""[{"user_id":"$me","conversation_id":"$id"}]""" else "[]"
                            }
                        }
                        else->500 to "unexpected"
                    }
                }
            })
        ui.setContent{CommsScreen(g)}
        ui.waitUntil(5_000){ui.onAllNodesWithTag("comms.archive-select").fetchSemanticsNodes().size==1}
        ui.onNodeWithTag("comms.archive-select").performClick()
        ui.onNodeWithTag("comms.archive-select-all").performClick()
        ui.onNodeWithTag("comms.archive-choice."+h).assertDoesNotExist()
        ui.onNodeWithTag("comms.archive-choice."+a).assertIsOn()
        ui.onNodeWithTag("comms.archive-choice."+b).assertIsOn()
        assertTrue(writes.isEmpty())
        ui.onNodeWithTag("comms.archive-selected").performClick()
        assertTrue(writes.isEmpty())
        ui.onNodeWithTag("comms.archive-confirm").performClick()
        ui.waitUntil(5_000){writes.size==2 && ui.onAllNodesWithText("2 conversa(s) arquivada(s).").fetchSemanticsNodes().size==1}
        assertEquals(setOf(a,b),writes.toSet());assertEquals(2,writes.size)
        ui.onNodeWithText("Hype").assertExists()
        assertTrue(all.all{it in setOf("POST /rest/v1/rpc/conversation_page","GET /rest/v1/conversation_archives","POST /rest/v1/conversation_archives")})
    }
}
