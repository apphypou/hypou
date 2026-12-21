package app.hypou.account

class AndroidSocialReceipt(val idToken:String,val nonce:String?,val accessToken:String?,val authorizationCode:String?)
interface AndroidSocialFlow {
    fun supports(provider:SocialProvider):Boolean
    suspend fun authorize(provider:SocialProvider):AndroidSocialReceipt
}
