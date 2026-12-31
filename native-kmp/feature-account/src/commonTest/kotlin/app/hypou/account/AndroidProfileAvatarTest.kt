package app.hypou.account

import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.http.content.OutgoingContent
import io.ktor.utils.io.ByteReadChannel
import kotlin.io.encoding.Base64
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.*

/** Synthetic 16x16 solid-color JPEG generated locally; no personal image. */
internal fun syntheticAvatarJpeg():ByteArray=Base64.decode(
    "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAYEBAUEBAYFBQUGBgYHCQ4JCQgICRINDQoOFRIWFhUSFBQXGiEcFxgfGRQUHScdHyIjJSUlFhwpLCgkKyEkJST/2wBDAQYGBgkICREJCREkGBQYJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCQkJCT/wAARCAAQABADASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwDkqKKK/QD4I//Z")
internal fun syntheticAvatarWithMetadata():ByteArray{
    val raw=syntheticAvatarJpeg()
    val metadata="Exif-fixture-not-personal".encodeToByteArray()
    val marker=byteArrayOf(0xff.toByte(),0xe1.toByte(),0,(metadata.size+2).toByte())
    return raw.copyOfRange(0,2)+marker+metadata+raw.copyOfRange(2,raw.size)
}

class AndroidProfileAvatarTest {
    private companion object{
        const val owner="00000000-0000-4000-8000-000000000001"
        const val foreign="00000000-0000-4000-8000-000000000002"
        const val one="10000000-0000-4000-8000-000000000001"
        const val two="10000000-0000-4000-8000-000000000002"
        const val origin="https://fixture.example.invalid"
        fun raw(id:String=owner,bearer:String="fixture-access")=
            """{"access_token":"$bearer","refresh_token":"fixture-refresh","expires_at":9000,"user":{"id":"$id","identities":[{"provider":"email"}]}}"""
        fun draft(id:String=one)=checkNotNull(AndroidAvatarDraft.fromReencodedJpeg(id,syntheticAvatarWithMetadata()))
        fun url(id:String=one,who:String=owner)="$origin/storage/v1/object/public/avatars/$who/avatar-$id.jpg"
    }
    private class Port(var established:Boolean=true):AccountVault,AccountLifecycle,AccountWire,AndroidAvatarUploadWire{
        var record:String?=raw()
        var avatar:String?=null;var wrongUrl:String?=null;var returnedUrl:String?=null
        var uploadFailure:Exception?=null;var afterUpload:suspend ()->Unit={}
        var afterPatch:suspend ()->Unit={};var patchStatus=200;var commit=true;var patchOverride:String?=null;var readOverride:String?=null
        val uploads=mutableListOf<String>();var copied:ByteArray?=null;val calls=mutableListOf<AccountRequest>()
        val svc=AccountService(this,this,this);val controller=AccountController(svc)
        override fun load()=record
        override fun store(session:String?){record=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override fun expectedAndroidAvatarUrl(owner:String,id:String)=wrongUrl ?:url(id,owner)
        override suspend fun uploadAndroidAvatar(owner:String,id:String,jpeg:ByteArray,bearer:String):String{
            assertEquals(AndroidProfileAvatarTest.owner,owner);assertEquals("fixture-access",bearer)
            assertContentEquals(stripAndroidAvatarMetadata(syntheticAvatarJpeg()),jpeg)
            uploads+=id;copied=jpeg;afterUpload();uploadFailure?.let{throw it}
            return returnedUrl ?:url(id,owner)
        }
        fun row(who:String=owner,ready:Boolean=established,link:String?=avatar):String=buildJsonArray{
            add(buildJsonObject{put("user_id",who);put("avatar_url",link?.let(::JsonPrimitive) ?:JsonNull);put("onboarding_completed",ready)})
        }.toString()
        private fun profile()="""[{"user_id":"$owner","display_name":"Nome","location":"Cidade","bio":"Bio","onboarding_completed":$established}]"""
        override suspend fun send(request:AccountRequest):AccountReply{
            calls+=request;check(request.path=="rest/v1/profiles" && request.bearer=="fixture-access")
            val selection=request.query["select"]
            if(selection!="user_id,avatar_url,onboarding_completed"){
                if(request.method=="PATCH"){
                    check(!established && request.query["onboarding_completed"]=="eq.false")
                    check(Json.parseToJsonElement(checkNotNull(request.payload)).jsonObject.keys==setOf("display_name","bio"))
                }else check(request.method=="GET")
                return AccountReply(200,profile())
            }
            check(request.query["user_id"]=="eq.$owner" && request.query["onboarding_completed"]=="eq.$established")
            if(request.method=="GET"){
                check(request.query["limit"]=="2")
                return AccountReply(200,readOverride ?:row())
            }
            check(request.method=="PATCH" && request.prefer=="return=representation" && request.query.keys==setOf("user_id","onboarding_completed","select"))
            val p=Json.parseToJsonElement(checkNotNull(request.payload)).jsonObject
            check(p.keys==setOf("avatar_url"))
            if(commit)avatar=p.getValue("avatar_url").jsonPrimitive.content
            afterPatch()
            return AccountReply(patchStatus,patchOverride ?:row())
        }
        fun writes()=calls.filter{it.method=="PATCH" && it.query["select"]=="user_id,avatar_url,onboarding_completed"}
        fun reads()=calls.filter{it.method=="GET" && it.query["select"]=="user_id,avatar_url,onboarding_completed"}
        suspend fun open(){
            assertEquals(if(established)AccountPage.HOME else AccountPage.EDIT_PROFILE,
                controller.perform(AccountAction.RESTORE,AccountFields()).page)
            if(!established)assertEquals(AccountPage.INTERESTS,controller.saveAndroidInitialProfile(owner,
                AccountFields(name="Nome",bio="Bio",location="Cidade"),null){true}.page)
        }
    }

    @Test fun metadataSegmentsRemovedAndBaselineDimensionsAndTrailingBytesStrict(){
        val encoded=syntheticAvatarWithMetadata();val stripped=checkNotNull(stripAndroidAvatarMetadata(encoded))
        assertContentEquals(stripAndroidAvatarMetadata(syntheticAvatarJpeg()),stripped)
        assertFalse(stripped.decodeToString(throwOnInvalidSequence=false).contains("Exif-fixture"))
        val bad=syntheticAvatarJpeg();assertNull(stripAndroidAvatarMetadata(bad+byteArrayOf(0)))
        assertNull(stripAndroidAvatarMetadata(bad.copyOf(bad.size-1)))
        val frame=bad.indices.first{it+1<bad.size && bad[it]==0xff.toByte() && bad[it+1]==0xc0.toByte()}
        val oversized=bad.copyOf();oversized[frame+5]=0x20;oversized[frame+6]=0x00
        assertNull(stripAndroidAvatarMetadata(oversized))
        val progressive=bad.copyOf();progressive[frame+1]=0xc2.toByte()
        assertNull(stripAndroidAvatarMetadata(progressive))
        val unknown=bad.copyOfRange(0,2)+byteArrayOf(0xff.toByte(),0xf0.toByte(),0,4,1,2)+bad.copyOfRange(2,bad.size)
        assertNull(stripAndroidAvatarMetadata(unknown))
        val draft=draft();assertNotNull(draft.copyPayload());draft.destroy();assertNull(draft.copyPayload())
    }
    @Test fun homeExactSelectedObjectAndOwnerPatchWipesTemporaryCopy()=runTest{
        val p=Port();p.open();val image=draft()
        try{
            val result=p.controller.saveAndroidAvatar(owner,image,true){true}
            assertTrue(result.confirmed);assertEquals(url(),p.avatar)
            assertEquals(listOf(one),p.uploads);assertEquals(1,p.writes().size)
            assertTrue(checkNotNull(p.copied).all{it==0.toByte()})
            assertNotNull(image.copyPayload())
            assertFalse(p.controller.saveAndroidAvatar(owner,image,true){true}.confirmed)
            assertEquals(1,p.uploads.size);assertEquals(1,p.writes().size)
        }finally{image.destroy()}
    }
    @Test fun noPortForeignRouteAndWrongUrlCannotUpload()=runTest{
        val p=Port();p.open();val image=draft()
        try{
            assertFalse(p.controller.saveAndroidAvatar(owner,image,true){false}.confirmed)
            assertFalse(p.controller.saveAndroidAvatar(foreign,image,true){true}.confirmed)
            p.wrongUrl="$origin/storage/v1/object/public/avatars/$foreign/avatar-$one.jpg"
            assertFalse(p.controller.saveAndroidAvatar(owner,image,true){true}.confirmed)
            assertTrue(p.uploads.isEmpty());assertTrue(p.writes().isEmpty())
            val noPort=object:AccountWire{override suspend fun send(request:AccountRequest):AccountReply=error("no transport")}
            assertFalse(AccountService(noPort,p,p).supportsAndroidProfileAvatar())
        }finally{image.destroy()}
    }
    @Test fun unknownUploadNeverRetriesSameObjectOrPatchesAndNewSelectionIsDistinct()=runTest{
        val p=Port();p.open();val a=draft();val b=draft(two)
        try{
            p.uploadFailure=IllegalStateException("synthetic unknown upload")
            assertFalse(p.controller.saveAndroidAvatar(owner,a,true){true}.confirmed)
            assertTrue(checkNotNull(p.copied).all{it==0.toByte()})
            assertFalse(p.controller.saveAndroidAvatar(owner,a,true){true}.confirmed)
            assertEquals(listOf(one),p.uploads);assertTrue(p.writes().isEmpty())
            p.uploadFailure=null
            assertTrue(p.controller.saveAndroidAvatar(owner,b,true){true}.confirmed)
            assertEquals(listOf(one,two),p.uploads);assertEquals(url(two),p.avatar)
            assertFalse(p.controller.saveAndroidAvatar(owner,a,true){true}.confirmed)
            assertEquals(2,p.uploads.size)
        }finally{a.destroy();b.destroy()}
    }
    @Test fun wrongReturnedObjectNeverPatches()=runTest{
        val p=Port();p.open();val image=draft();p.returnedUrl=url(two)
        try{
            assertFalse(p.controller.saveAndroidAvatar(owner,image,true){true}.confirmed)
            assertEquals(listOf(one),p.uploads);assertTrue(p.writes().isEmpty())
        }finally{image.destroy()}
    }
    @Test fun ambiguousProfilePatchOnlyExactReadbackNeverSecondPatchOrChangedSelection()=runTest{
        val p=Port();p.open();val a=draft();val b=draft(two)
        try{
            p.commit=false;p.patchStatus=503;p.readOverride="[]"
            assertFalse(p.controller.saveAndroidAvatar(owner,a,true){true}.confirmed)
            assertEquals(1,p.writes().size);assertEquals(1,p.reads().size)
            assertFalse(p.controller.saveAndroidAvatar(owner,b,true){true}.confirmed)
            assertEquals(listOf(one),p.uploads);assertEquals(1,p.reads().size)
            p.readOverride=p.row(who=foreign,link=url())
            assertFalse(p.controller.saveAndroidAvatar(owner,a,true){true}.confirmed)
            p.readOverride=p.row(link=url()).replace("\"avatar_url\":","\"avatar_url\":\"wrong\",\"avatar_url\":")
            assertFalse(p.controller.saveAndroidAvatar(owner,a,true){true}.confirmed)
            p.readOverride=p.row(link=url())
            assertTrue(p.controller.saveAndroidAvatar(owner,a,true){true}.confirmed)
            assertEquals(1,p.writes().size);assertEquals(listOf(one),p.uploads);assertEquals(4,p.reads().size)
        }finally{a.destroy();b.destroy()}
    }
    @Test fun retiredUploadCannotDispatchProfileAndFreshExplicitSameSelectionCanContinueOnce()=runTest{
        val p=Port();p.open();val image=draft();var live=true;p.afterUpload={live=false}
        try{
            assertFalse(p.controller.saveAndroidAvatar(owner,image,true){live}.confirmed)
            assertEquals(listOf(one),p.uploads);assertTrue(p.writes().isEmpty())
            live=true
            assertTrue(p.controller.saveAndroidAvatar(owner,image,true){live}.confirmed)
            assertEquals(1,p.uploads.size);assertEquals(1,p.writes().size)
        }finally{image.destroy()}
    }
    @Test fun retiredPatchCannotPublishAndRetryOnlyReads()=runTest{
        val p=Port();p.open();val image=draft();var live=true;p.afterPatch={live=false}
        try{
            assertFalse(p.controller.saveAndroidAvatar(owner,image,true){live}.confirmed)
            assertEquals(1,p.writes().size);assertTrue(p.reads().isEmpty())
            live=true;assertTrue(p.controller.saveAndroidAvatar(owner,image,true){live}.confirmed)
            assertEquals(1,p.writes().size);assertEquals(1,p.reads().size)
        }finally{image.destroy()}
    }
    @Test fun replacementSessionDuringUploadCannotPatchForeignOrSameOwner()=runTest{
        for(replacement in listOf(raw(foreign,"replacement"),raw(owner,"same-owner-replacement"))){
            val p=Port();p.open();val image=draft();p.afterUpload={p.record=replacement}
            try{
                assertFalse(p.controller.saveAndroidAvatar(owner,image,true){true}.confirmed)
                assertEquals(replacement,p.record);assertTrue(p.writes().isEmpty())
                assertTrue(checkNotNull(p.copied).all{it==0.toByte()})
            }finally{image.destroy()}
        }
    }
    @Test fun onboardingAvatarRequiresExactConfirmedIncompleteProfileAndSession()=runTest{
        val p=Port(false);val image=draft()
        try{
            assertEquals(AccountPage.EDIT_PROFILE,p.controller.perform(AccountAction.RESTORE,AccountFields()).page)
            assertFalse(p.controller.saveAndroidAvatar(owner,image,false){true}.confirmed)
            assertTrue(p.uploads.isEmpty())
            assertEquals(AccountPage.INTERESTS,p.controller.saveAndroidInitialProfile(owner,
                AccountFields(name="Nome",bio="Bio",location="Cidade"),null){true}.page)
            assertTrue(p.controller.saveAndroidAvatar(owner,image,false){true}.confirmed)
            assertEquals("eq.false",p.writes().single().query["onboarding_completed"])
            assertNotNull(p.controller.reconcileAndroidInitialProfile(owner))
        }finally{image.destroy()}
        val stale=Port(false);stale.open();val selected=draft();stale.record=raw(owner,"rotated")
        try{
            assertFalse(stale.controller.saveAndroidAvatar(owner,selected,false){true}.confirmed)
            assertNull(stale.controller.reconcileAndroidInitialProfile(owner))
            assertTrue(stale.uploads.isEmpty());assertTrue(stale.writes().isEmpty())
        }finally{selected.destroy()}
    }
    @Test fun actualStorageAdapterRequiresExactKeyNoUpsertAndNoDuplicateOnMalformedReceipt()=runTest{
        val jpeg=checkNotNull(stripAndroidAvatarMetadata(syntheticAvatarJpeg()))
        val key="avatars/$owner/avatar-$one.jpg"
        val cases=listOf(
            Triple(200,"""{"Key":"$key","Id":"fixture-id","version":"fixture-version"}""",true),
            Triple(201,"""{"Key":"$key"}""",true),
            Triple(200,"""{"Key":"avatars/$foreign/avatar-$one.jpg"}""",false),
            Triple(200,"""{"Key":"$key","Key":"$key"}""",false),
            Triple(200,"""{"Key":"$key","unexpected":true}""",false),
            Triple(409,"""{"Key":"$key"}""",false),
            Triple(503,"""{"Key":"$key"}""",false),
            Triple(301,"""{"Key":"$key"}""",false))
        for((status,body,accepted) in cases){
            var calls=0
            val engine=MockEngine(MockEngineConfig().apply{
                dispatcher=StandardTestDispatcher(testScheduler)
                addHandler{request->
                    calls++;assertEquals(HttpMethod.Post,request.method)
                    assertEquals("/storage/v1/object/avatars/$owner/avatar-$one.jpg",request.url.encodedPath)
                    assertEquals("fixture.example.invalid",request.url.host);assertTrue(request.url.parameters.isEmpty())
                    assertEquals(listOf("false"),request.headers.getAll("x-upsert"))
                    assertEquals(listOf("Bearer fixture-access"),request.headers.getAll(HttpHeaders.Authorization))
                    assertContentEquals(jpeg,(request.body as OutgoingContent.ByteArrayContent).bytes())
                    respond(ByteReadChannel(body.encodeToByteArray()),HttpStatusCode.fromValue(status),headersOf(HttpHeaders.ContentType,"application/json"))
                }
            })
            val http=AccountHttp(engine,origin,"sb_publishable_fixture_only")
            try{
                if(accepted)assertEquals(url(),http.uploadAndroidAvatar(owner,one,jpeg,"fixture-access"))
                else assertFailsWith<AccountProblem>{http.uploadAndroidAvatar(owner,one,jpeg,"fixture-access")}
                assertEquals(1,calls)
            }finally{http.close();engine.close()}
        }
        jpeg.fill(0)
    }
}
