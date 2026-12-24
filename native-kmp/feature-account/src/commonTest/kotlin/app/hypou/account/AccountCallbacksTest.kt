package app.hypou.account
import kotlin.test.*
class AccountCallbacksTest {
    @Test fun vaultMissingIsDistinctFromUnavailableAndWritesFailClosed(){
        var stored:String?=null; var readable=true; var writable=true
        val adapter=AccountVaultFromCallbacks(object:AccountVaultCallbacks {
            override fun readSession()=AccountVaultReadResult(readable,stored)
            override fun writeSession(session:String?):Boolean {
                if(!writable)return false
                stored=session;return true
            }
        })
        assertNull(adapter.load());adapter.store("synthetic-fixture");assertEquals("synthetic-fixture",adapter.load())
        adapter.store(null);assertNull(adapter.load());adapter.store("fixture")
        readable=false
        assertEquals(AccountIssue.UNAVAILABLE,assertFailsWith<AccountProblem>{adapter.load()}.issue)
        writable=false
        assertEquals(AccountIssue.UNAVAILABLE,assertFailsWith<AccountProblem>{adapter.store(null)}.issue)
        assertEquals(AccountIssue.UNAVAILABLE,assertFailsWith<AccountProblem>{adapter.store("new-fixture")}.issue)
        assertEquals("fixture",stored)
    }
    @Test fun preferencesRejectReadWriteAndCleanupFailures(){
        var available=true;var writable=true;var cleanupAllowed=true;var state=false
        val adapter=AccountPreferencesFromCallbacks(object:AccountPreferencesCallbacks {
            override fun readReminderDisabled()=AccountPreferencesReadResult(available,state)
            override fun writeReminderDisabled(disabled:Boolean):Boolean {
                if(!writable)return false
                state=disabled;return true
            }
            override fun removePendingProposal()=cleanupAllowed
        })
        assertFalse(adapter.reminderDisabled());adapter.setReminderDisabled(true);assertTrue(adapter.reminderDisabled())
        adapter.clearPendingProposal()
        available=false
        assertEquals(AccountIssue.UNAVAILABLE,assertFailsWith<AccountProblem>{adapter.reminderDisabled()}.issue)
        writable=false
        assertEquals(AccountIssue.UNAVAILABLE,assertFailsWith<AccountProblem>{adapter.setReminderDisabled(false)}.issue)
        cleanupAllowed=false
        assertEquals(AccountIssue.UNAVAILABLE,assertFailsWith<AccountProblem>{adapter.clearPendingProposal()}.issue)
        assertTrue(state)
    }
}
