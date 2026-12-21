package app.hypou.bridge

import app.hypou.account.AccountVault
import app.hypou.shared.ApiRequest
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import kotlin.test.*

/** Whole account and feature HTTP clients share an explicitly injected mock ENGINE, never a server. */
@OptIn(ExperimentalCoroutinesApi::class)
class StagingRoundTripTest {
    @BeforeTest fun prepareMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @AfterTest fun releaseMain() { Dispatchers.resetMain() }
    @Test fun authenticatedRoundTripAndLogoutNeverContactNetwork()=runTest {
        val uid="00000000-0000-4000-8000-0000000000aa"
        val key="sb_publishable_syntheticfixture"
        val vault=object:AccountVault {
            var raw:String?="""{"access_token":"fixture-A","refresh_token":"unused","expires_at":4102444800,"user":{"id":"$uid","identities":[{"provider":"email"}]}}"""
            override fun load()=raw
            override fun store(session:String?){raw=session}
        }
        val paths=mutableListOf<String>()
        val e=MockEngine { r ->
            paths+=r.url.encodedPath
            assertEquals("staging.example",r.url.host);assertEquals("Bearer fixture-A",r.headers[HttpHeaders.Authorization]);assertEquals(key,r.headers["apikey"])
            when(r.url.encodedPath) {
                "/rest/v1/profiles"->respond("""[{"user_id":"$uid","onboarding_completed":true}]""",headers=headersOf(HttpHeaders.ContentType,"application/json"))
                "/rest/v1/items"->respond("[]")
                "/auth/v1/logout"->respond("{}")
                else -> error("Unexpected request")
            }
        }
        val host=InstalledHost.create(StagingConfig("https://staging.example",key),e,vault)
        try {
            val member=assertNotNull(host.graph.refresh(uid))
            assertEquals("[]",member.api.execute(ApiRequest("GET",listOf("rest","v1","items"))).body)
            host.graph.account.logout()
            assertNull(vault.load())
            assertFailsWith<InactiveSession> {member.api.execute(ApiRequest("GET",listOf("rest","v1","items")))}
            assertEquals(listOf("/rest/v1/profiles","/rest/v1/items","/auth/v1/logout"),paths)
            member.close()
        } finally {host.close()}
    }
}
