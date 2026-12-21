package app.hypou.account

import android.app.Activity
import android.util.Base64
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Optional sandbox host adapter for an explicit Google sign-in button. No silent account choice,
 * offline access, OAuth secret or WebView. Use a foreground Activity (never the application Context).
 * The Android OAuth client + signing certificate are registered separately; this argument is the web client ID.
 */
class GoogleCredentialManagerFlow(private val activity: Activity, private val webClientId: String) : AndroidSocialFlow {
    private val random=SecureRandom()

    override fun supports(provider:SocialProvider):Boolean =
        provider==SocialProvider.GOOGLE && webClientId.isNotBlank()

    override suspend fun authorize(provider: SocialProvider): AndroidSocialReceipt {
        require(supports(provider)) { "Provider unavailable" }
        val raw=Base64.encodeToString(ByteArray(32).also(random::nextBytes),Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val hash=MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        val option=GetSignInWithGoogleOption.Builder(webClientId).setNonce(hash).build()
        val request=GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result=CredentialManager.create(activity).getCredential(activity,request).credential
        require(result is CustomCredential && result.type==GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Unexpected credential type" }
        val token=GoogleIdTokenCredential.createFrom(result.data).idToken
        require(token.isNotBlank()) { "Missing identity token" }
        return AndroidSocialReceipt(token,raw,null,null)
    }
}
