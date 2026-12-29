package app.hypou.nativepreview

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import app.hypou.account.DeviceReminderResult
import app.hypou.bridge.ProposalTarget
import app.hypou.market.MarketProposalContext
import app.hypou.market.MarketTarget
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** Isolated synthetic private slot and UI; no provider, backend or actual proposal. */
class PendingProposalReminderTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val owner="00000000-0000-4000-8000-000000000001"
    private val seller="00000000-0000-4000-8000-000000000002"
    private val item="00000000-0000-4000-8000-000000000003"
    private val other="00000000-0000-4000-8000-000000000004"
    private fun draft(attempted:Boolean=false)=PendingProposalReminder(checkNotNull(ProposalTarget.checked(item,seller,owner)),attempted)
    private val key="hypou:pending-like-item"
    private val session="00000000-0000-4000-8000-000000000005"
    private val nextSession="00000000-0000-4000-8000-000000000006"
    @Test fun exactPrivateSlotSurvivesRecreationAndRetiresOnOwnerChangeDisableOrExplicitClear(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("test-reminder-"+UUID.randomUUID(),Context.MODE_PRIVATE)
        try{
            var store=PendingProposalStore(prefs)
            assertTrue(store.save(owner,session,draft()))
            assertEquals("v2|$owner|$session|$item|$seller|0",prefs.getString(key,null))
            store=PendingProposalStore(prefs)
            val restored=checkNotNull(store.load(owner,session))
            assertEquals(item,restored.target.listingID);assertEquals(seller,restored.target.sellerID);assertFalse(restored.attempted)
            assertTrue(store.save(owner,session,draft(true)))
            assertTrue(checkNotNull(PendingProposalStore(prefs).load(owner,session)).attempted)
            assertNull(PendingProposalStore(prefs).load(other,session));assertFalse(prefs.contains(key))
            assertTrue(store.save(owner,session,draft()))
            assertTrue(prefs.edit().putBoolean("hypou:disable-pending-resume",true).commit())
            assertNull(PendingProposalStore(prefs).load(owner,session));assertFalse(prefs.contains(key))
            assertFalse(store.save(owner,session,draft()))
            assertTrue(prefs.edit().remove("hypou:disable-pending-resume").commit())
            assertTrue(store.save(owner,session,draft()));store.retire(owner,session)
            assertNull(store.load(owner,session));assertNull(PendingProposalStore(prefs).load(owner,session))
            assertTrue(store.save(owner,session,draft()))
            assertTrue(store.clear(other,session));assertTrue(prefs.contains(key)) // stale other owner cannot clear current target
            assertTrue(store.clear(owner,session));assertFalse(prefs.contains(key))
            assertTrue(prefs.edit().putString(key,"v0|bad|synthetic-name").commit())
            assertNull(PendingProposalStore(prefs).load(owner,session));assertFalse(prefs.contains(key))
        }finally{prefs.edit().clear().commit()}
    }
    @Test fun failedRetirementCannotReviveTheSameOwnerInANewAuthenticatedSession(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("test-reminder-failed-"+UUID.randomUUID(),Context.MODE_PRIVATE)
        try{
            assertTrue(PendingProposalStore(prefs).save(owner,session,draft()))
            val failed=object:SharedPreferences by prefs {
                override fun edit():SharedPreferences.Editor {
                    val editor=prefs.edit()
                    return object:SharedPreferences.Editor by editor {
                        override fun remove(key:String?):SharedPreferences.Editor {editor.remove(key);return this}
                        override fun commit()=false // intentionally no disk or memory write
                    }
                }
            }
            val retiring=PendingProposalStore(failed)
            retiring.retire(owner,session)
            assertTrue(prefs.contains(key))
            assertNull(retiring.load(owner,session)) // same-process retirement fence
            assertNull(PendingProposalStore(failed).load(owner,nextSession)) // process recreation + login
            assertTrue(prefs.contains(key)) // failed durable clear was never called success
            val newStore=PendingProposalStore(prefs)
            assertTrue(newStore.save(owner,nextSession,draft(true)))
            assertTrue(newStore.clear(owner,session)) // old login cannot delete newer slot
            assertTrue(checkNotNull(PendingProposalStore(prefs).load(owner,nextSession)).attempted)
            assertNull(PendingProposalStore(prefs).load(owner,null))
            assertFalse(PendingProposalStore(prefs).save(owner,null,draft()))
        }finally{prefs.edit().clear().commit()}
    }
    @Test fun unknownPreferenceAndLegacyOwnerOnlyRecordFailClosed(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("test-reminder-unknown-"+UUID.randomUUID(),Context.MODE_PRIVATE)
        try{
            val store=PendingProposalStore(prefs)
            assertTrue(store.save(owner,session,draft()))
            assertTrue(prefs.edit().putString("hypou:disable-pending-resume","not-a-boolean").commit())
            assertNull(store.enabled());assertNull(store.load(owner,session))
            assertTrue(store.setReminderDisabled(false));assertFalse(prefs.contains(key))
            assertTrue(prefs.edit().putString(key,"v1|$owner|$item|$seller|0").commit())
            assertNull(store.load(owner,session));assertFalse(prefs.contains(key))
            assertTrue(store.save(owner,session,draft()))
            assertTrue(store.setReminderDisabled(true));assertFalse(prefs.contains(key))
            assertTrue(store.setReminderDisabled(false));assertNull(store.load(owner,session))
        }finally{prefs.edit().clear().commit()}
    }
    @Test fun onlyExactCurrentOwnerAndCanonicalSessionClaimCorrelateLocalDraft(){
        fun enc(s:String)=Base64.encodeToString(s.toByteArray(Charsets.UTF_8),Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        fun token(payload:String)=enc("{\"alg\":\"HS256\"}")+"."+enc(payload)+".c2ln"
        val claims="{\"sub\":\"$owner\",\"role\":\"authenticated\",\"session_id\":\"$session\"}"
        assertEquals(session,proposalReminderSession(token(claims),owner))
        assertEquals(session,proposalReminderSession(token(claims.dropLast(1)+",\"iat\":42}"),owner)) // refresh keeps session
        assertEquals(nextSession,proposalReminderSession(token(claims.replace(session,nextSession)),owner))
        assertNull(proposalReminderSession(token(claims),other))
        assertNull(proposalReminderSession(token(claims.replace(session,"unknown")),owner))
        assertNull(proposalReminderSession(token("{\"sub\":\"$owner\"}"),owner))
        assertNull(proposalReminderSession(token(claims.replace("authenticated","anon")),owner))
        assertNull(proposalReminderSession("opaque",owner))
    }
    private fun fresh(name:String)=MarketProposalContext(owner,MarketTarget(item,seller,name,2000,10,15),emptyList(),true)
    @Test fun reminderShowsOnlyFreshNameAndRequiresSecondExplicitReadToResume(){
        val reads=AtomicInteger();val first=CompletableDeferred<MarketProposalContext>();val resumes=mutableListOf<MarketProposalContext>()
        val pending=draft()
        ui.setContent{MaterialTheme{PendingProposalReminderCard(pending,owner,readSetting={DeviceReminderResult(true,true)},
            stillCurrent={true},review={if(reads.incrementAndGet()==1)first.await() else fresh("Livro atualizado")},
            onResume={resumes+=it},onDiscard={true},onPending={error("No submitted attempt")})}}
        ui.waitUntil(6000){reads.get()==1}
        ui.onNodeWithTag("proposal.reminder.resume").assertDoesNotExist()
        ui.runOnIdle{assertTrue(resumes.isEmpty());first.complete(fresh("Livro antigo"))}
        ui.onNodeWithText("Retomar oferta por Livro antigo").assertIsDisplayed()
        ui.runOnIdle{assertTrue(resumes.isEmpty());assertEquals(1,reads.get())}
        ui.onNodeWithTag("proposal.reminder.resume").performClick()
        ui.waitUntil(6000){resumes.isNotEmpty()}
        ui.runOnIdle{assertEquals(2,reads.get());assertEquals("Livro atualizado",resumes.single().target.name)}
    }
    @Test fun attemptedMarkerCannotReopenComposerAndDisabledPreferenceNeverReadsTarget(){
        var reads=0;var resume=0;var pending=0;var discard=0
        val attempted=draft(true)
        ui.setContent{MaterialTheme{PendingProposalReminderCard(attempted,owner,readSetting={DeviceReminderResult(true,true)},
            stillCurrent={true},review={reads++;fresh("Should not appear")},onResume={resume++},onDiscard={discard++;true},onPending={pending++})}}
        ui.onNodeWithTag("proposal.reminder.resume").assertDoesNotExist()
        ui.onNodeWithTag("proposal.reminder.pending").performClick()
        ui.runOnIdle{assertEquals(0,reads);assertEquals(0,resume);assertEquals(1,pending);assertEquals(0,discard)}
    }
    @Test fun disabledPreferenceClearsWithoutReadingOrOpeningTarget(){
        var discard=0;var reads=0
        val pending=draft()
        ui.setContent{MaterialTheme{PendingProposalReminderCard(pending,owner,readSetting={DeviceReminderResult(true,false)},
            stillCurrent={true},review={reads++;fresh("Should not appear")},onResume={error("No resume")},
            onDiscard={discard++;true},onPending={error("No pending")})}}
        ui.waitUntil(6000){discard==1}
        ui.onNodeWithTag("proposal.reminder.resume").assertDoesNotExist()
        ui.runOnIdle{assertEquals(0,reads)}
    }
    @Test fun explicitResumeRechecksPreferenceAndDoesNotReadTargetWhenDisabled(){
        var reads=0;var resumes=0;var discards=0
        val settingReads=AtomicInteger();val pending=draft()
        ui.setContent{MaterialTheme{PendingProposalReminderCard(pending,owner,
            readSetting={DeviceReminderResult(true,settingReads.incrementAndGet()==1)},
            stillCurrent={true},review={reads++;fresh("Livro")},onResume={resumes++},onDiscard={discards++;true},onPending={error("No pending")})}}
        ui.onNodeWithTag("proposal.reminder.resume").performClick()
        ui.waitUntil(6000){discards==1}
        ui.onNodeWithTag("proposal.reminder.resume").assertDoesNotExist()
        ui.runOnIdle{assertEquals(1,reads);assertEquals(0,resumes);assertEquals(2,settingReads.get())}
    }
}
