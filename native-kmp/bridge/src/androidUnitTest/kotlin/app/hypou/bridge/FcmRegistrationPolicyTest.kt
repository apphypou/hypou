package app.hypou.bridge

import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** Actual registration controller with deterministic in-memory ports. No real SDK or Firebase state. */
class FcmRegistrationPolicyTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private fun config(debug:Boolean=true,staging:Boolean=true,sdk:Boolean=true,optIn:Boolean=true,
                       packageName:String="app.hypou.nativepreview",project:String="fixture-stage",
                       expectedProject:String="fixture-stage",appId:String="1:123456:android:aabbccdd",
                       expectedApp:String="1:123456:android:aabbccdd",origin:String="https://stage.example.invalid")=
        AndroidFcmStaging.verified(debug,staging,sdk,optIn,packageName,origin,"https://stage.example.invalid",
            project,expectedProject,"123456",appId,expectedApp,"AIza"+"a".repeat(35))
    private inner class Fixture {
        var allowed=true;var permission=true;var validOwner=true;var revokeFails=false;var providerExists=true
        var pendingToken:CompletableDeferred<Unit>?=null;var pendingRegister:CompletableDeferred<Unit>?=null
        val tokenEntered=CompletableDeferred<Unit>();val registerEntered=CompletableDeferred<Unit>()
        val calls=mutableListOf<String>()
        val controller=AndroidFcmRegistration(owner,{allowed},{permission},{check(validOwner)},
            object:FcmTokenPort{
                override suspend fun retrieve(requireCurrent:suspend ()->Unit):String {
                    requireCurrent()
                    calls+="provider.retrieve";tokenEntered.complete(Unit);pendingToken?.await();return "fixture:opaque-token-000"
                }
                override suspend fun delete(requireCurrent:suspend ()->Unit):Boolean {requireCurrent();if(!providerExists)return false;calls+="provider.delete";return true}
            },object:PushRegistrationPort{
                override suspend fun register(owner:String,token:String) {
                    check(owner==this@FcmRegistrationPolicyTest.owner && token=="fixture:opaque-token-000")
                    calls+="backend.register";registerEntered.complete(Unit);pendingRegister?.await()
                }
                override suspend fun revoke(owner:String){check(owner==this@FcmRegistrationPolicyTest.owner);calls+="backend.revoke";check(!revokeFails)}
            })
    }

    @Test fun allFlagsAndExplicitProjectApplicationIdentityAreRequired() {
        assertNotNull(config());assertNull(config(debug=false));assertNull(config(staging=false))
        assertNull(config(sdk=false));assertNull(config(optIn=false))
        assertNull(config(packageName="app.hypou.mobile"));assertNull(config(project="wrong-stage"))
        assertNull(config(expectedProject="other-stage"));assertNull(config(appId="1:654321:android:aabbccdd"))
        assertNull(config(expectedApp="1:123456:android:11111111"))
        assertNull(config(origin="https://wrong.example.invalid"))
        assertEquals("AndroidFcmStaging(redacted)",config().toString())
    }
    @Test fun permissionAndConsentAreRequiredBeforeRetrieval()=runTest {
        val f=Fixture();f.permission=false
        val old=checkNotNull(f.controller.consentAttempt());f.controller.enable(old)
        assertTrue(f.calls.isEmpty())
        f.permission=true;f.controller.enable(old);assertTrue(f.calls.isEmpty())
        val fresh=checkNotNull(f.controller.consentAttempt());f.controller.enable(fresh)
        assertEquals(listOf("provider.retrieve","backend.register"),f.calls)
        assertEquals(FcmRegistrationStage.REGISTERED,f.controller.stage.value)
        f.controller.enable(fresh);assertEquals(2,f.calls.size)
    }
    @Test fun permissionResultAfterBackgroundCannotRegister()=runTest {
        val f=Fixture();val stale=checkNotNull(f.controller.consentAttempt())
        f.controller.background();f.controller.enable(stale)
        assertTrue(f.calls.isEmpty());assertEquals(FcmRegistrationStage.IDLE,f.controller.stage.value)
        f.allowed=false;assertNull(f.controller.consentAttempt())
    }
    @Test fun pendingTokenCannotBindAfterOwnerChange()=runTest {
        val f=Fixture();f.pendingToken=CompletableDeferred()
        val attempt=checkNotNull(f.controller.consentAttempt())
        val work=async{f.controller.enable(attempt)}
        f.tokenEntered.await();f.validOwner=false;f.pendingToken!!.complete(Unit);work.await()
        assertEquals(listOf("provider.retrieve"),f.calls)
        assertEquals(FcmRegistrationStage.UNCONFIRMED,f.controller.stage.value)
    }
    @Test fun disableSerializesAfterInflightRegistrationAndRevokesBeforeProviderDeletion()=runTest {
        val f=Fixture();f.pendingRegister=CompletableDeferred()
        val attempt=checkNotNull(f.controller.consentAttempt())
        val work=async{runCatching{f.controller.enable(attempt)}}
        f.registerEntered.await()
        val disable=async{f.controller.disable()};yield()
        assertEquals(listOf("provider.retrieve","backend.register"),f.calls)
        f.pendingRegister!!.complete(Unit);assertTrue(work.await().isFailure);disable.await()
        assertEquals(listOf("provider.retrieve","backend.register","backend.revoke","provider.delete"),f.calls)
        assertEquals(FcmRegistrationStage.REVOKED,f.controller.stage.value)
    }
    @Test fun untouchedProviderIsNotInitializedForDisable()=runTest {
        val f=Fixture();f.providerExists=false;f.controller.disable()
        assertEquals(listOf("backend.revoke"),f.calls)
        assertEquals(FcmRegistrationStage.BACKEND_REVOKED,f.controller.stage.value)
    }
    @Test fun failedRevocationDoesNotClaimSuccessOrDeleteProviderToken()=runTest {
        val f=Fixture();f.revokeFails=true;f.permission=false;f.controller.disable()
        assertEquals(listOf("backend.revoke"),f.calls);assertEquals(FcmRegistrationStage.UNCONFIRMED,f.controller.stage.value)
        f.controller.close();assertNull(f.controller.consentAttempt());f.controller.disable();assertEquals(1,f.calls.size)
    }
    private val replacementOwner="00000000-0000-4000-8000-000000000002"
    private inner class CrossOwnerFixture {
        var current=owner
        val log=mutableListOf<String>()
        val deletionEntered=CompletableDeferred<Unit>()
        var deletionCompletion:((Result<Boolean>)->Unit)?=null
        fun controller(id:String)=AndroidFcmRegistration(id,{current==id},{true},{check(current==id)},
            object:FcmTokenPort{
                override suspend fun retrieve(requireCurrent:suspend ()->Unit):String {
                    requireCurrent();log+="retrieve:$id";return "fixture:replacement-token"
                }
                override suspend fun delete(requireCurrent:suspend ()->Unit):Boolean {
                    requireCurrent();log+="delete:$id"
                    val result=awaitFcmTaskSettlement<Boolean>{settle->
                        deletionCompletion=settle;deletionEntered.complete(Unit)
                    }
                    log+="delete-settled:$id"
                    requireCurrent();return result
                }
            },object:PushRegistrationPort{
                override suspend fun register(owner:String,token:String){check(owner==id && current==id);log+="register:$id"}
                override suspend fun revoke(owner:String){check(owner==id && current==id);log+="revoke:$id"}
            })
    }
    @Test fun replacementOwnerCannotRetrieveUntilOldSdkDeleteActuallySettles()=runTest {
        val t=CrossOwnerFixture();val first=t.controller(owner)
        val disabling=async{runCatching{first.disable()}}
        t.deletionEntered.await()
        first.close();t.current=replacementOwner
        val next=t.controller(replacementOwner);val attempt=checkNotNull(next.consentAttempt())
        val registration=async{next.enable(attempt)};yield()
        assertEquals(listOf("revoke:$owner","delete:$owner"),t.log)
        t.deletionCompletion!!(Result.success(true))
        assertTrue(disabling.await().isFailure);registration.await()
        assertEquals(listOf("revoke:$owner","delete:$owner","delete-settled:$owner","retrieve:$replacementOwner","register:$replacementOwner"),t.log)
        assertEquals(FcmRegistrationStage.REGISTERED,next.stage.value)
    }
    @Test fun canceledOwnerJobKeepsProcessGateUntilSdkCompletionCallback()=runTest {
        val t=CrossOwnerFixture();val first=t.controller(owner)
        val disabling=launch{first.disable()}
        t.deletionEntered.await()
        first.close();t.current=replacementOwner
        disabling.cancel()
        val next=t.controller(replacementOwner);val attempt=checkNotNull(next.consentAttempt())
        val registration=async{next.enable(attempt)};yield()
        assertFalse(disabling.isCompleted)
        assertEquals(listOf("revoke:$owner","delete:$owner"),t.log)
        t.deletionCompletion!!(Result.success(true))
        // Duplicate provider callback cannot resume the already-settled continuation.
        t.deletionCompletion!!(Result.success(true))
        disabling.join();registration.await()
        assertTrue(disabling.isCancelled)
        assertEquals(listOf("revoke:$owner","delete:$owner","retrieve:$replacementOwner","register:$replacementOwner"),t.log)
        assertEquals(FcmRegistrationStage.REGISTERED,next.stage.value)
    }

}
