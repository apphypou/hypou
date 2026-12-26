package app.hypou.bridge

import app.hypou.shared.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class VoiceStagingTest {
    private val own="aaaaaaaa-0000-0000-0000-000000000001"
    private val other="bbbbbbbb-0000-0000-0000-000000000002"
    @Test fun independentDnsRejectsUrlsPortsAndMalformedLabels() {
        assertEquals("wss://media.fixture.invalid",voiceOrigin("media.fixture.invalid"))
        for(host in listOf("","media","https://media.fixture.invalid","media.fixture.invalid/path","user@media.invalid","media.invalid:443","Media.invalid","media..invalid","-media.invalid","media-.invalid","127.0.0.1","media.invalid ","media.invalid.","media.invalid?token=x","média.invalid"))assertFailsWith<IllegalArgumentException>{voiceOrigin(host)}
    }
    @Test fun onlyCorrectOwnerAndValidTimestampCanAdmitTerms()=runTest{
        for((id,date,allowed) in listOf(Triple(own,"2026-12-21T00:00:00.123456+00:00",true),Triple(other,"2026-12-21T00:00:00Z",false),Triple(own,"bad",false))) {
            assertEquals(allowed,verifiedCallTerms(own,ApiTransport{r->
                assertEquals("GET",r.method);assertTrue(r.authenticated);assertEquals(listOf("rest","v1","profiles"),r.path)
                assertEquals(mapOf("user_id" to "eq.$own","select" to "user_id,chat_terms_accepted_at"),r.query)
                ApiResponse(200,"""[{"user_id":"$id","chat_terms_accepted_at":"$date"}]""")
            }))
        }
        assertFalse(verifiedCallTerms(own,ApiTransport{ApiResponse(200,"""[{"user_id":"$own","chat_terms_accepted_at":null}]""")}))
    }
    @Test fun termResponseFromRetiredLeaseCannotAdmitEvenAfterSameAccountReturns()=runTest {
        val gate=SessionGate();val lease=assertNotNull(gate.bindVerified(own))
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        val wire=gate.guardTransport(lease,ApiTransport{entered.complete(Unit);release.await();ApiResponse(200,"""[{"user_id":"$own","chat_terms_accepted_at":"2026-12-21T00:00:00Z"}]""")})
        val pending=async{runCatching{verifiedCallTerms(own,wire)}}
        entered.await();gate.bindVerified(other);gate.bindVerified(own);release.complete(Unit)
        assertIs<InactiveSession>(pending.await().exceptionOrNull())
    }
}
