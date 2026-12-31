package app.hypou.account

import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.network.sockets.ConnectTimeoutException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException

/** Exact retryable Android transport types before any observed HTTP response only. A generic I/O
 * error, HTTP response, TLS/protocol/security failure or cancellation is
 * unconfirmed and must retain the session. No exception messages are used.
 */
internal fun isRetryableAndroidLogoutNetworkFailure(error:Exception):Boolean {
    var cause:Throwable?=error
    val visited=mutableListOf<Throwable>()
    while(cause!=null){
        if(visited.size>=8 || visited.any{it===cause})return false
        if(cause is SSLException || cause is ProtocolException || cause is CancellationException ||
            cause is SecurityException || cause is IllegalArgumentException)return false
        visited+=cause;cause=cause.cause
    }
    return error is UnknownHostException || error is ConnectException ||
        error is NoRouteToHostException || error is SocketTimeoutException ||
        error is SocketException || error is HttpRequestTimeoutException ||
        error is ConnectTimeoutException
}
