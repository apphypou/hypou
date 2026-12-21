package app.hypou.account

import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class AccountHttpTest {
    @Test fun trustedOriginQueryEncodingAndBearer()=runTest {
        val engine=MockEngine { req ->
            assertEquals("sandbox.example.invalid",req.url.host);assertEquals("/auth/v1/token",req.url.encodedPath)
            assertEquals("p a&b",req.url.parameters["q"]);assertEquals("public-fixture",req.headers["apikey"])
            assertEquals("Bearer fixture-session",req.headers["Authorization"]);assertEquals("POST",req.method.value)
            respond("""{"ok":true}""",HttpStatusCode.OK)
        }
        val http=AccountHttp(engine,"https://sandbox.example.invalid","public-fixture")
        try{assertEquals(200,http.send(AccountRequest("POST","auth/v1/token",mapOf("q" to "p a&b"),"{}","fixture-session")).status)}
        finally{http.close();engine.close()}
    }
    @Test fun redirectNeverForwardsBearer()=runTest {
        var calls=0
        val engine=MockEngine { req -> calls++;assertEquals("sandbox.example.invalid",req.url.host)
            respond("",HttpStatusCode.Found,headersOf(HttpHeaders.Location,"https://elsewhere.example.invalid/")) }
        val http=AccountHttp(engine,"https://sandbox.example.invalid","public-fixture")
        try { assertEquals(302,http.send(AccountRequest("GET","rest/v1/profiles",emptyMap(),null,"fixture-session")).status);assertEquals(1,calls) }
        finally {http.close();engine.close()}
    }
    @Test fun noAuthHeaderForLoginAndBackendErrorRetained()=runTest {
        val engine=MockEngine { req -> assertNull(req.headers["Authorization"]);respond("""{"error_code":"email_not_confirmed"}""",HttpStatusCode.BadRequest) }
        val http=AccountHttp(engine,"https://sandbox.example.invalid","public-fixture")
        try { val r=http.send(AccountRequest("POST","auth/v1/token",mapOf("grant_type" to "password"),"{}",null));assertEquals(400,r.status);assertTrue(r.json.contains("email_not_confirmed")) }
        finally {http.close();engine.close()}
    }
    @Test fun avatarAmbiguousUploadChecksSameObjectBeforeReturningPublicUrl()=runTest {
        val a="00000000-0000-4000-8000-000000000001";val b="00000000-0000-4000-8000-000000000002"
        val methods=mutableListOf<String>();val engine=MockEngine {req->methods+=req.method.value
            assertEquals("/storage/v1/object/avatars/"+a+"/avatar-"+b+".jpg",req.url.encodedPath);assertEquals("Bearer fixture-session",req.headers["Authorization"])
            if(req.method==HttpMethod.Post) {assertEquals("false",req.headers["x-upsert"]);respond("",HttpStatusCode.ServiceUnavailable)} else respond("",HttpStatusCode.OK) }
        val http=AccountHttp(engine,"https://sandbox.example.invalid","public-fixture")
        try{assertEquals("https://sandbox.example.invalid/storage/v1/object/public/avatars/"+a+"/avatar-"+b+".jpg",http.upload(a,b,byteArrayOf(-1,-40,-1,-39),"fixture-session"));assertEquals(listOf("POST","HEAD"),methods)}
        finally{http.close();engine.close()}
    }
    @Test fun rejectsInvalidOriginsAndRelativeTraversal()=runTest {
        val engine=MockEngine { error("No request expected") }
        try {
            assertFailsWith<IllegalArgumentException>{AccountHttp(engine,"http://sandbox.example.invalid","public-fixture")}
            assertFailsWith<IllegalArgumentException>{AccountHttp(engine,"https://sandbox.example.invalid/path","public-fixture")}
            val http=AccountHttp(engine,"https://sandbox.example.invalid","public-fixture")
            try { assertFailsWith<IllegalArgumentException>{http.send(AccountRequest("GET","../private",emptyMap(),null,null))} }
            finally {http.close()}
        }finally{engine.close()}
    }
}
