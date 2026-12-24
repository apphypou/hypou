package app.hypou.shared

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*

/**
 * Authenticated same-origin Supabase-compatible JSON transport.
 * Caller owns engine lifetime; [close] stops the client. No cookie jar,
 * redirect forwarding, retry, body/error logging, disk cache or production defaults.
 */
class KtorApiTransport(origin: String, private val publicKey: String?,
    private val tokens: AccessTokenProvider?, engine: HttpClientEngine) : ApiTransport {
    private val base = origin.removeSuffix("/").also {
        require(Regex("""https://[A-Za-z0-9.-]+(:[0-9]{1,5})?""").matches(it))
        require(Url(it).port in 1..65535)
    }
    private val client = HttpClient(engine) {
        followRedirects = false
        expectSuccess = false
        install(HttpTimeout) { requestTimeoutMillis = 20_000; connectTimeoutMillis = 12_000 }
    }
    override suspend fun execute(request: ApiRequest): ApiResponse {
        requireValidRequest(request)
        val bearer = if (request.authenticated) tokens?.accessToken()?.takeIf { it.isNotBlank() }
            ?: throw SignInRequired() else null
        val response = client.request {
            method = HttpMethod.parse(request.method)
            url {
                takeFrom(base)
                appendPathSegments(request.path)
                request.query.forEach { (k,v) -> parameters.append(k,v) }
            }
            accept(ContentType.Application.Json)
            publicKey?.let { header("apikey", it) }
            bearer?.let { bearerAuth(it) }
            request.headers.forEach { (k,v) -> header(k,v) }
            request.body?.let { contentType(ContentType.Application.Json); setBody(it) }
        }
        if (response.status.value !in 200..299) throw ApiHttpException(response.status.value)
        val count=if(isOwnMatchExactCount(request) && request.headers.entries.singleOrNull()?.let{it.key.equals("Prefer",true)&&it.value=="count=exact"}==true)
            exactContentRange(response.headers.getAll("Content-Range")) else null
        return ApiResponse(response.status.value,response.bodyAsText(),count)
    }
    fun close() = client.close()
}
