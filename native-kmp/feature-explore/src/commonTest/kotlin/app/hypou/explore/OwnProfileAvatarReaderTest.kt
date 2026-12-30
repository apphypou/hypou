package app.hypou.explore

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiResponse
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** Exact synthetic public object references; no backend/provider or user data. */
class OwnProfileAvatarReaderTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val other="00000000-0000-4000-8000-000000000002"
    private val objectID="00000000-0000-4000-8000-000000000003"
    private val origin="https://sandbox.example.invalid"
    private val url="$origin/storage/v1/object/public/avatars/$owner/avatar-$objectID.jpg"
    private fun row(value:String?=url,id:String=owner)="""[{"user_id":"$id","avatar_url":${value?.let{"\"$it\""} ?: "null"}}]"""
    private class Port(var response:ApiResponse):ApiTransport {
        val calls=mutableListOf<ApiRequest>()
        var beforeReturn:(()->Unit)?=null
        var failure:Exception?=null
        override suspend fun execute(request:ApiRequest):ApiResponse {
            calls+=request;beforeReturn?.invoke();failure?.let{throw it};return response
        }
    }
    @Test fun canonicalNativeAndProductionObjectPathsUseSingleExactAuthenticatedRead():Unit=runTest{
        for((i,extension) in listOf("jpg","png","webp").withIndex()){
            val path=url.removeSuffix("jpg")+extension
            val body=if(i%2==0)row(path) else """ [ { "avatar_url":"$path","user_id":"$owner" } ] """
            val p=Port(ApiResponse(200,body));val used=mutableListOf<String>()
            val result=OwnProfileAvatarReader(owner,origin,p).read(owner,{true}){used+=it;"fixture-bitmap"}
            assertEquals("fixture-bitmap",result);assertEquals(listOf(path),used)
            assertEquals(listOf(ApiRequest("GET",listOf("rest","v1","profiles"),
                mapOf("select" to "user_id,avatar_url","user_id" to "eq.$owner","onboarding_completed" to "eq.true","limit" to "2"))),p.calls)
        }
    }
    @Test fun foreignNullAbsentMalformedAndDuplicateRowsNeverReachMediaLoader():Unit=runTest{
        val valid=row()
        val invalid=listOf(row(id=other),row(null),"[]","{}","",valid.replace("[{","[[{"),
            valid.replace("}]","},{\"user_id\":\"$owner\",\"avatar_url\":\"$url\"}]"),
            valid.replace("\"avatar_url\":","\"avatar_url\":null,\"avatar_url\":"),
            valid.replace("\"user_id\":","\"user_id\":\"$owner\",\"user_id\":"),
            valid.replace("\"avatar_url\"","\"avatar_ur\\u006c\""),
            valid.replace("\"$url\"","123"),valid.replace("}]",
                ",\"additional\":null}]"),"x".repeat(8193))
        for(raw in invalid){
            val p=Port(ApiResponse(200,raw));var reads=0
            assertNull(OwnProfileAvatarReader(owner,origin,p).read(owner,{true}){reads++;"unsafe"})
            assertEquals(0,reads);assertEquals(1,p.calls.size)
        }
    }
    @Test fun noncanonicalOriginBucketOwnerPathAndParametersNeverReachMediaLoader():Unit=runTest{
        val bad=listOf(url.replace(origin,"https://evil.example.invalid"),
            url.replace(origin,origin+".evil.invalid"),url.replace(origin,"https://sandbox.example.invalid@evil.invalid"),
            url.replace(origin,"http://sandbox.example.invalid"),url.replace(origin,origin+":443"),
            url+"?token=opaque",url+"#fragment",url.replace("/avatars/","/item-images/"),
            url.replace("/avatars/$owner/","/avatars/$other/"),url.replace("/avatars/$owner/","/avatars/$owner/../$owner/"),
            url.replace("/avatars/$owner/","/avatars/%2F$owner/"),
            url.replace("/object/public/","/object/sign/"),url.replace("/object/","/render/image/"),
            url.removeSuffix("jpg")+"svg",url.replace("avatar-","Avatar-"),
            url.replace(objectID,"legacy-name"))
        for(path in bad){
            val p=Port(ApiResponse(200,row(path)));var reads=0
            assertNull(OwnProfileAvatarReader(owner,origin,p).read(owner,{true}){reads++;"unsafe"},path)
            assertEquals(0,reads)
        }
        for(badOrigin in listOf("$origin/path","https://sandbox.example.invalid:443","http://sandbox.example.invalid",
            "https://sandbox..invalid","https://user@sandbox.example.invalid")){
            assertFailsWith<IllegalArgumentException>{OwnProfileAvatarReader(owner,badOrigin,Port(ApiResponse(200,row())))}
        }
    }
    @Test fun retiredOwnerOrRouteBeforeProfileOrAfterProfileNeverReachesImage():Unit=runTest{
        val p=Port(ApiResponse(200,row()));val reader=OwnProfileAvatarReader(owner,origin,p)
        assertNull(reader.read(other,{true}){"unsafe"});assertNull(reader.read(owner,{false}){"unsafe"})
        assertTrue(p.calls.isEmpty())
        var visible=true;p.beforeReturn={visible=false};var media=0
        assertNull(reader.read(owner,{visible}){media++;"unsafe"});assertEquals(0,media)
        assertEquals(1,p.calls.size)
    }
    @Test fun staleSameOwnerRouteAfterMediaCannotExposeBitmapAndCancellationPropagates():Unit=runTest{
        val p=Port(ApiResponse(200,row()));val reader=OwnProfileAvatarReader(owner,origin,p)
        var originalVisible=true
        var current:()->Boolean={originalVisible}
        val captured=current
        assertNull(reader.read(owner,captured){originalVisible=false;current={true};"unsafe"})
        assertTrue(current());assertFalse(captured())
        assertFailsWith<CancellationException>{reader.read<String>(owner,{true}){throw CancellationException("synthetic cancel")}}
    }
    @Test fun deniedUnavailableOrFailedMediaFallsBackWithoutRetryOrAlternateUrl():Unit=runTest{
        for(status in listOf(302,401,403,404,429,503)){
            val p=Port(ApiResponse(status,row()));var reads=0
            assertNull(OwnProfileAvatarReader(owner,origin,p).read(owner,{true}){reads++;"unsafe"})
            assertEquals(0,reads);assertEquals(1,p.calls.size)
        }
        val p=Port(ApiResponse(200,row()));var reads=0
        assertNull(OwnProfileAvatarReader(owner,origin,p).read<String>(owner,{true}){reads++;null})
        assertEquals(1,reads);assertEquals(1,p.calls.size)
        p.failure=IllegalStateException("synthetic transport loss")
        assertNull(OwnProfileAvatarReader(owner,origin,p).read<String>(owner,{true}){error("forbidden")})
        assertEquals(2,p.calls.size)
    }
}
