package app.hypou.account

import io.ktor.client.*
import io.ktor.client.engine.*
import io.ktor.client.request.*
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.statement.*
import io.ktor.http.*

/** Supply A1's Darwin/Android engine. Owns its client; never follows 30x with credentials. */
class AccountHttp(engine: HttpClientEngine, origin: String, private val publishableKey: String): AccountWire {
    private val base=Url(origin)
    init {
        require(base.protocol==URLProtocol.HTTPS && base.host.isNotBlank() && base.user==null && base.password==null &&
            base.encodedPath in listOf("","/") && base.parameters.isEmpty() && base.fragment.isEmpty())
        require(publishableKey.isNotBlank() && !publishableKey.startsWith("sb_secret_"))
    }
    private val http=HttpClient(engine) { followRedirects=false; expectSuccess=false; install(HttpTimeout){ requestTimeoutMillis=45_000; connectTimeoutMillis=12_000 } }
    override suspend fun send(request:AccountRequest): AccountReply {
        val segments=request.path.split('/')
        require(segments.isNotEmpty() && segments.all { Regex("[A-Za-z0-9_-]+").matches(it) })
        val response=http.request {
            method=HttpMethod.parse(request.method)
            url { takeFrom(base);appendPathSegments(segments);request.query.forEach { (key,value)->parameters.append(key,value) } }
            header("apikey",publishableKey);header(HttpHeaders.CacheControl,"no-store")
            request.bearer?.let { bearerAuth(it) };request.prefer?.let { header("Prefer",it) }
            request.payload?.let { contentType(ContentType.Application.Json);setBody(it) }
        }
        return AccountReply(response.status.value,response.bodyAsText())
    }
    fun close()=http.close()
}
