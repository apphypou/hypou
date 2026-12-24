package app.hypou.shared
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*
class ExactProfileCountTest {
    private val owner="aaaaaaaa-0000-0000-0000-000000000001"
    private val count=ApiRequest("HEAD",listOf("rest","v1","matches"),mapOf("select" to "id","or" to "(user_a_id.eq.$owner,user_b_id.eq.$owner)"),headers=mapOf("Prefer" to "count=exact"))
    @Test fun strictContentRange(){
        assertEquals(0L,exactContentRange(listOf("*/0")));assertEquals(42L,exactContentRange(listOf("0-0/42")))
        assertEquals(42L,exactContentRange(listOf("*/42")))
        for(invalid in listOf("0-0/*","1-0/2","0-2/2","0-0/0","*/-1","*/9223372036854775808","*/1, */2"," */2"))assertNull(exactContentRange(listOf(invalid)))
        assertNull(exactContentRange(listOf("*/1","*/1")));assertNull(exactContentRange(null))
    }
    @Test fun narrowHeaderAndResponseMetadata()=runTest{
        var sent=0
        val eng=MockEngine{ r->sent++;assertEquals(HttpMethod.Head,r.method);assertEquals("count=exact",r.headers["Prefer"]);assertEquals("Bearer test",r.headers["Authorization"]);respond("",HttpStatusCode.OK,headersOf("Content-Range","*/7")) }
        val c=KtorApiTransport("https://stats.example.invalid",null,AccessTokenProvider{"test"},eng)
        try {
            assertEquals(7L,c.execute(count).exactCount)
            val wrong=listOf(count.copy(method="GET"),count.copy(authenticated=false),count.copy(path=listOf("rest","v1","ratings")),
                count.copy(query=count.query+("status" to "eq.pending")),count.copy(query=count.query+("or" to "(user_a_id.eq.$owner,user_b_id.eq.bbbbbbbb-0000-0000-0000-000000000002)")))
            for(r in wrong)assertFailsWith<IllegalArgumentException>{c.execute(r)}
            assertEquals(1,sent)
        } finally {c.close();eng.close()}
    }
}
