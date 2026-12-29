package app.hypou.explore

import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

/** Deliberately separate from account/API transports: neither request carries application auth,
 * ambient cookies, referer or logs. Redirection is decided by ExplorePublicImageFetch only. */
internal object ExploreImageHttp {
    internal val anonymous=OkHttpClient.Builder().cookieJar(CookieJar.NO_COOKIES)
        .authenticator(Authenticator.NONE).proxyAuthenticator(Authenticator.NONE)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .connectTimeout(3500,TimeUnit.MILLISECONDS).readTimeout(4500,TimeUnit.MILLISECONDS)
        .callTimeout(5500,TimeUnit.MILLISECONDS).build()

    fun get(url:URI,factory:Call.Factory=anonymous):ExploreImageResponse {
        val r=factory.newCall(Request.Builder().url(url.toASCIIString()).get().build()).execute()
        return object:ExploreImageResponse {
            override val status=r.code
            override val locations=r.headers.values("Location")
            override val length=r.body?.contentLength() ?: -1L
            override fun stream()=r.body?.byteStream()
            override fun close()=r.close()
        }
    }
}
