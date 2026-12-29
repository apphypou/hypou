package app.hypou.account

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlin.coroutines.coroutineContext

/** Official Credential Manager's explicit button flow. No request is initiated on screen appearance.
 * ID tokens remain in this transient stack frame and are only exchanged by AccountService. */
class AndroidGoogleSocialFlow private constructor(private val activity:Activity,private val webClientId:String) : AndroidSocialFlow {
    private val lock=Mutex()
    private fun available()=!activity.isFinishing && !activity.isDestroyed
    override fun supports(provider:SocialProvider)=provider==SocialProvider.GOOGLE && available()
    override suspend fun authorize(provider:SocialProvider):AndroidSocialReceipt {
        require(supports(provider));check(lock.tryLock()){"Autorização em andamento."}
        try {
            val raw=AndroidSocialPolicy.makeNonce()
            val digest=AndroidSocialPolicy.challenge(raw)
            val option=GetSignInWithGoogleOption.Builder(webClientId).setNonce(digest).build()
            val request=GetCredentialRequest.Builder().addCredentialOption(option).build()
            val credential=CredentialManager.create(activity).getCredential(context=activity,request=request).credential
            coroutineContext.ensureActive();check(available())
            require(credential is CustomCredential && credential.type==GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
            val token=GoogleIdTokenCredential.createFrom(credential.data).idToken
            require(AndroidSocialPolicy.hasExpectedNonce(token,digest))
            // The raw nonce, NOT the hashed provider nonce or an authorization code, is sent to Supabase.
            return AndroidSocialReceipt(token,raw,null,null)
        } finally { lock.unlock() }
    }
    companion object {
        fun configured(activity:Activity,enabled:Boolean,webClientId:String):AndroidSocialFlow? =
            if(AndroidSocialPolicy.googleEnabled(enabled,webClientId)) AndroidGoogleSocialFlow(activity,webClientId) else null
    }
}

/** Apple on Android uses the browser/OAuth route, never the native Apple entitlement or WebView. */
interface AndroidBrowserSocialFlow {
    fun supports(provider:SocialProvider):Boolean
    suspend fun open(provider:SocialProvider)
}
class AndroidAppleBrowserFlow private constructor(private val activity:Activity,private val trustedOrigin:String,
    private val begin:suspend ()->String):AndroidBrowserSocialFlow {
    private val lock=Mutex()
    private fun available()=!activity.isFinishing && !activity.isDestroyed
    override fun supports(provider:SocialProvider)=provider==SocialProvider.APPLE && available()
    override suspend fun open(provider:SocialProvider) {
        require(supports(provider));check(lock.tryLock()){"Autorização em andamento."}
        try {
            val url=begin() // shared service generates and persists the owner-bound one-shot PKCE verifier.
            coroutineContext.ensureActive();check(available() && AndroidSocialPolicy.acceptsAppleAuth(trustedOrigin,url))
            activity.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
            // Opening a browser does NOT grant membership. Only an accepted callback exchange can do so.
        } finally { lock.unlock() }
    }
    companion object {
        fun configured(activity:Activity,enabled:Boolean,trustedOrigin:String,begin:suspend ()->String):AndroidBrowserSocialFlow? =
            if(AndroidSocialPolicy.browserEnabled(enabled,trustedOrigin)) AndroidAppleBrowserFlow(activity,trustedOrigin,begin) else null
    }
}
