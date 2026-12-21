package app.hypou.shared

import kotlinx.serialization.Serializable

/** No key/token is ever stored in this client contract. */
fun interface AccessTokenProvider { suspend fun accessToken(): String? }
fun interface ApiTransport { suspend fun execute(request: ApiRequest): ApiResponse }

@Serializable
data class ApiRequest(val method: String, val path: List<String>,
    val query: Map<String, String> = emptyMap(), val body: String? = null,
    val authenticated: Boolean = true, val headers: Map<String, String> = emptyMap())
@Serializable
data class ApiResponse(val status: Int, val body: String)
class ApiHttpException(val status: Int) : Exception("HTTP " + status)
class SignInRequired : Exception("Sessão necessária")

internal fun requireValidRequest(r: ApiRequest) {
    require(r.method in setOf("GET","POST","PUT","PATCH","DELETE","HEAD"))
    require(r.path.isNotEmpty() && r.path.all { p -> p.isNotEmpty() && p.length <= 512 &&
        p != "." && p != ".." && p.none { it.isISOControl() || it in "/\\%?#" } })
    require(r.headers.size <= 1 && r.headers.all { (k,v) ->
        k.equals("Prefer", ignoreCase=true) && v in setOf("return=representation", "return=minimal")
    })
    require(r.body == null || r.method !in setOf("GET","HEAD"))
}
