package app.hypou.comms

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Session binding is resolved by the admitted Android host using its existing parser.
 * This adapter sees only the canonical session UUID and never a bearer. */
class AndroidChatTextCheckpoint(private val journal:ChatTextRecoveryJournal,
    private val origin:String,private val owner:String,private val sessionOfToken:(String)->String?,private val session:suspend ()->String?) {
    private data class Lease(val scope:ChatTextScope,val generation:Long)
    private val lock=Mutex()
    @Volatile private var admitted:Lease?=null
    @Volatile private var captured:Lease?=null
    private fun current(permit:()->Boolean){if(!permit())throw CancellationException("Chat route retired.")}

    /** Capture the actual admitted session before an authorized inbox/thread read can
     * produce a denial. No journal content is opened or exposed by this step. */
    private suspend fun captureLease(permit:()->Boolean):Lease {
        current(permit)
        val expected=journal.generation()
        val sid=checkNotNull(session()){ "Sessão local indisponível." }
        current(permit)
        val scope=androidChatTextScope(origin,owner,sid)
        check(journal.generation()==expected){"Sessão local alterada."}
        captured?.let{
            check(it.scope==scope && it.generation==expected){ "Sessão local alterada." }
            return it
        }
        return Lease(scope,expected).also{captured=it}
    }
    suspend fun capture(permit:()->Boolean)=lock.withLock {captureLease(permit);Unit}

    private suspend fun lease(permit:()->Boolean):Lease {
        val capturedLease=captureLease(permit)
        admitted?.let{
            check(it==capturedLease){"Sessão local alterada."}
            return it
        }
        val generation=checkNotNull(journal.admit(capturedLease.scope,capturedLease.generation))
        val next=Lease(capturedLease.scope,generation)
        // Record the new generation even if the UI retires immediately after admission.
        captured=next;admitted=next
        current(permit)
        return next
    }
    fun stillAdmitted():Boolean=admitted?.let{journal.generation()==it.generation}==true
    internal fun matchesCapturedIdentity(identity:ChatIdentity):Boolean {
        val l=captured ?: return false
        if(identity.accountId!=owner || journal.generation()!=l.generation)return false
        val sid=sessionOfToken(identity.accessToken) ?: return false
        return runCatching{androidChatTextScope(origin,owner,sid)==l.scope}.getOrDefault(false)
    }
    internal fun matchesIdentity(identity:ChatIdentity):Boolean {
        val l=admitted ?: return false
        if(identity.accountId!=owner || !stillAdmitted())return false
        val sid=sessionOfToken(identity.accessToken) ?: return false
        return runCatching{androidChatTextScope(origin,owner,sid)==l.scope}.getOrDefault(false)
    }
    suspend fun load(thread:String,permit:()->Boolean):PendingSend?=lock.withLock{
        val l=lease(permit);journal.load(l.scope,l.generation,thread).also{current(permit)}
    }
    suspend fun retain(pending:PendingSend,permit:()->Boolean):Boolean=lock.withLock{
        val l=lease(permit);current(permit)
        journal.retain(l.scope,l.generation,pending).also{current(permit)}
    }
    suspend fun discard(pending:PendingSend,permit:()->Boolean):Boolean=lock.withLock{
        val l=lease(permit);current(permit)
        journal.discard(l.scope,l.generation,pending).also{current(permit)}
    }
    /** Authoritative feature denial retires only the currently admitted journal scope. */
    suspend fun retire():Boolean=lock.withLock{
        val exact=admitted ?: captured ?: return@withLock false
        try{journal.retireScope(exact.scope,exact.generation)}
        finally{admitted=null;captured=null}
    }
}
