package app.hypou.account

import io.ktor.client.engine.mock.MockEngine
import java.net.URLEncoder
import java.util.Base64
import org.junit.Assert.*
import org.junit.Test

/** Actual Android preflight on the JVM. No Android Activity, credential SDK,
 * real credentials, provider, external URL launch, network request or session. */
class AndroidSocialPolicyTest {
    private val origin="https://stage.example.invalid"
    private val challenge="60e05bd1b195af2f94112fa7197a5c88289058840ce7c6df9693756bc6250f55"
    private val pkce="a".repeat(43)
    private fun encode(value:String)=URLEncoder.encode(value,"UTF-8")
    private val redirect=NativePreviewRedirect.url("explorar")
    private fun appleUrl(redirectTo:String=redirect,provider:String="apple",method:String="s256",proof:String=pkce)=
        "$origin/auth/v1/authorize?provider=$provider&redirect_to=${encode(redirectTo)}&code_challenge_method=$method&code_challenge=$proof"
    private fun jwt(payload:String):String {
        // Deliberately not a signed credential. Nonce matching is only a preflight.
        val body=Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray(Charsets.UTF_8))
        return "e30.$body.c2ln"
    }
    @Test fun explicitGoogleFlagAndExactWebClientIdAreRequired(){
        val valid="12345678-fixture_ab.apps.googleusercontent.com"
        assertTrue(AndroidSocialPolicy.googleEnabled(true,valid))
        assertFalse(AndroidSocialPolicy.googleEnabled(false,valid))
        for(invalid in listOf("","$valid.evil.invalid","https://$valid"," $valid",valid.uppercase(),"1-x.apps.googleusercontent.com:443","1-x.apps.googleusercontent.com/","1-"+ "a".repeat(256)+".apps.googleusercontent.com")){
            assertFalse(AndroidSocialPolicy.googleEnabled(true,invalid))
        }
    }
    @Test fun nonceIsLowercaseHexAndChallengeHashesAsciiNonceNotDecodedBytes(){
        val raw="0".repeat(64)
        assertEquals(challenge,AndroidSocialPolicy.challenge(raw))
        val generated=List(3){AndroidSocialPolicy.makeNonce()}
        assertTrue(generated.all{Regex("[a-f0-9]{64}").matches(it)})
        assertEquals(3,generated.toSet().size)
        for(invalid in listOf("","0".repeat(63),"0".repeat(65),"G".repeat(64),"A".repeat(64),"0".repeat(63)+"\n")){
            assertTrue(runCatching{AndroidSocialPolicy.challenge(invalid)}.isFailure)
        }
    }
    @Test fun fixtureNonceMatchesOnlyTheExpectedChallengeNotTheRawNonceOrPreviousChallenge(){
        val raw="0".repeat(64)
        val old=jwt("""{"nonce":"$challenge"}""")
        val fresh=AndroidSocialPolicy.challenge("1".repeat(64))
        assertTrue(AndroidSocialPolicy.hasExpectedNonce(old,challenge))
        assertFalse(AndroidSocialPolicy.hasExpectedNonce(old,raw))
        assertFalse(AndroidSocialPolicy.hasExpectedNonce(old,fresh))
        assertTrue(AndroidSocialPolicy.hasExpectedNonce(jwt("""{"nonce":"$fresh"}"""),fresh))
        // No local signature/session validation is claimed by this acceptance.
    }
    @Test fun malformedJwtAndWrongNonceFailClosedBeforeExchange(){
        val wrong=jwt("""{"nonce":"${"a".repeat(64)}"}""")
        val cases=listOf("", "x.y", "x.y.z.extra", "x..z", "e30.@@.c2ln",
            "e30._w.c2ln", "e30.e30=.c2ln", "e30.e30.c2ln\n", "e30."+ "a".repeat(16384)+".c2ln",
            jwt("not JSON"),jwt("[]"),jwt("""{"nonce":null}"""),jwt("""{"nonce":{}}"""),
            jwt("""{"other":"$challenge"}"""),wrong)
        for(token in cases)assertFalse(AndroidSocialPolicy.hasExpectedNonce(token,challenge))
        val valid=jwt("""{"nonce":"$challenge"}""")
        for(invalid in listOf("",challenge.uppercase(),challenge.dropLast(1),"z".repeat(64))){
            assertFalse(AndroidSocialPolicy.hasExpectedNonce(valid,invalid))
        }
    }
    @Test fun actualSharedAuthorizationUrlPassesAndroidPolicyWithoutCallingTransport(){
        var dispatched=0
        val transport=MockEngine{dispatched++;error("This fixture must not dispatch")}
        val http=AccountHttp(transport,origin,"fixture-public")
        try {
            val apple=http.authorizationURL(SocialProvider.APPLE,pkce)
            assertTrue(AndroidSocialPolicy.acceptsAppleAuth(origin,apple))
            assertFalse(AndroidSocialPolicy.acceptsAppleAuth(origin,http.authorizationURL(SocialProvider.GOOGLE,pkce)))
            assertFalse(AndroidSocialPolicy.acceptsAppleAuth(origin,http.authorizationURL(SocialProvider.APPLE,"bad")))
            assertEquals(0,dispatched)
        }finally{http.close();transport.close()}
    }
    @Test fun browserRequiresExplicitFlagAndExactCanonicalHttpsOrigin(){
        assertTrue(AndroidSocialPolicy.browserEnabled(true,origin))
        assertFalse(AndroidSocialPolicy.browserEnabled(false,origin))
        for(invalid in listOf("http://stage.example.invalid","$origin/","$origin:443","https://STAGE.example.invalid","$origin?x=1","https://user@stage.example.invalid","https://stage.example.invalid#other","https://"+"a".repeat(254))){
            assertFalse(AndroidSocialPolicy.browserEnabled(true,invalid))
        }
        val good=appleUrl()
        assertTrue(AndroidSocialPolicy.acceptsAppleAuth(origin,good))
        for(invalid in listOf(good.replace(origin,"https://evil.example.invalid"),good.replace(origin,"$origin.evil.invalid"),good.replace(origin,"$origin:443"),
            good.replace(origin,"https://user@stage.example.invalid"),good.replace(origin,"http://stage.example.invalid"),good.replace(origin,"https://STAGE.example.invalid"),
            good.replace("/auth/v1/authorize","/auth/v1/authorize/"),good.replace("/auth/v1/authorize","/auth/v1/token"),good.replace("/auth/","/%61uth/"),good+"#fragment")){
            assertFalse(AndroidSocialPolicy.acceptsAppleAuth(origin,invalid))
        }
        assertFalse(AndroidSocialPolicy.acceptsAppleAuth("https://other.example.invalid",good))
    }
    @Test fun appleAcceptsOnlyFourExactParameterNamesAndSingleCanonicalValues(){
        val good=appleUrl()
        for(invalid in listOf(good+"&provider=apple",good+"&redirect_to="+encode(redirect),good+"&code_challenge=$pkce",
            good+"&code_challenge_method=s256",good+"&state=extra",good+"&access_token=fixture",
            good.replace("provider=apple","provider=google"),good.replace("provider=apple","provider="),
            appleUrl(redirectTo=NativePreviewRedirect.url("onboarding")),appleUrl(redirectTo="app.hypou.mobile://auth-callback/explorar"),
            appleUrl(redirectTo="$redirect?code=unexpected"),appleUrl(redirectTo="$redirect/"),
            appleUrl(method="plain"),appleUrl(method="S256"),appleUrl(proof="a".repeat(42)),appleUrl(proof="a".repeat(44)),
            appleUrl(proof="a".repeat(42)+"="),appleUrl(proof="a".repeat(42)+"%2B"),good.replace("code_challenge_method=s256&",""),
            good+"\\",good+"\n")){
            assertFalse(AndroidSocialPolicy.acceptsAppleAuth(origin,invalid))
        }
        assertTrue(AndroidSocialPolicy.acceptsAppleAuth(origin,appleUrl(proof="A_-"+"b".repeat(40))))
    }
}
