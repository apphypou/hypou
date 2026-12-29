package app.hypou.comms

import androidx.compose.runtime.mutableStateOf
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.HttpsURLConnection

/** Real Compose and existing Android gateway, in-memory HTTPS fixture only. */
@RunWith(AndroidJUnit4::class)
class AndroidMissedCallHistoryProof {
    @get:Rule val ui=createComposeRule()
    private val me="00000000-0000-4000-8000-000000000001"
    private val peer="00000000-0000-4000-8000-000000000002"
    private val row="00000000-0000-4000-8000-000000000003"
    private val calls="""[{"id":"$row","caller_id":"$peer","callee_id":"$me","kind":"audio","status":"missed","started_at":"2026-12-29T12:00:00Z"}]"""
    private val profiles="""[{"user_id":"$peer","display_name":"Ana de teste"}]"""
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
    @Test fun inboxRouteShowsReadOnlyMissedCallAndReturnsToInbox(){
        val observed=CopyOnWriteArrayList<String>()
        val g=AndroidCommsGateway("https://fixture.example.invalid","fixture-public",me,
            {ChatIdentity(me,"synthetic-fixture-only")},{_,_->CommsSubscription{}},
            {url->Local(url){c->
                observed.add(c.requestMethod+" "+c.url.path)
                when(c.url.path){
                    "/rest/v1/rpc/conversation_page"->200 to "[]"
                    "/rest/v1/call_sessions"->200 to calls
                    "/rest/v1/public_profiles"->200 to profiles
                    else->500 to "unexpected"
                }
            }})
        ui.setContent{CommsScreen(g)}
        ui.onNodeWithTag("comms.calls").assertExists().performClick()
        ui.waitUntil(5_000){ui.onAllNodesWithTag("calls.row").fetchSemanticsNodes().size==1}
        ui.onNodeWithText("Ana de teste").assertExists()
        ui.onNodeWithText("Ligar de volta").assertDoesNotExist()
        ui.onNodeWithTag("calls.back").performClick()
        ui.onNodeWithTag("calls.history").assertDoesNotExist()
        ui.onNodeWithTag("comms.calls").assertExists()
        assertTrue(observed.contains("GET /rest/v1/call_sessions"))
        assertTrue(observed.contains("GET /rest/v1/public_profiles"))
        assertTrue(observed.all{it in setOf("POST /rest/v1/rpc/conversation_page",
            "GET /rest/v1/call_sessions","GET /rest/v1/public_profiles")})
    }

    @Test fun unavailableRetryAndInactiveRouteAreDistinctFromEmpty(){
        val active=mutableStateOf(true);val epoch=mutableStateOf(0L)
        val lease=AtomicBoolean(true);val attempts=AtomicInteger()
        val source=object:AndroidMissedCallHistorySource{
            override suspend fun missedCallHistory(stillCurrent:()->Boolean):List<AndroidMissedCall>{
                check(stillCurrent())
                if(attempts.incrementAndGet()==1)error("fixture unavailable")
                return emptyList()
            }
        }
        ui.setContent{AndroidMissedCallHistoryScreen(source,active.value,epoch.value,{lease.get()},{})}
        ui.waitUntil(5_000){ui.onAllNodesWithTag("calls.unavailable").fetchSemanticsNodes().size==1}
        ui.onNodeWithTag("calls.empty").assertDoesNotExist()
        ui.onNodeWithTag("calls.retry").performClick()
        ui.waitUntil(5_000){ui.onAllNodesWithTag("calls.empty").fetchSemanticsNodes().size==1}
        ui.runOnIdle{lease.set(false);epoch.value++;active.value=false}
        ui.onNodeWithTag("calls.history").assertDoesNotExist()
        assertEquals(2,attempts.get())
    }
}
