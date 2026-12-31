package app.hypou.bridge
import app.hypou.account.AccountVault
import org.junit.Assert.*
import org.junit.Test

class AndroidListingVideoCredentialVaultTest {
    private class Vault:AccountVault {
        var value:String?=null
        var during:()->Unit={}
        var fail=false
        override fun load()=value
        override fun store(session:String?){during();if(fail)error("fixture");value=session}
    }
    @Test fun beforeStoreAndClearInvalidatesExactOldEpochEvenIfObserverMissesNull(){
        val port=Vault();val registry=AndroidListingVideoCredentialVaults()
        val opened=registry.open("private-root/session-one",port,true)
        val revision=checkNotNull(opened.revision)
        val old=checkNotNull(revision.value)
        port.during={assertNull(revision.value)}
        opened.vault.store("fixture-session")
        val fresh=checkNotNull(revision.value);assertNotSame(old,fresh)
        assertEquals("fixture-session",opened.vault.load())
        opened.vault.store(null);assertNotSame(fresh,revision.value);assertNull(opened.vault.load())
    }
    @Test fun failedStoreHoldsAcrossNewObservedHostUntilSuccessfulWrite(){
        val registry=AndroidListingVideoCredentialVaults();val port=Vault()
        val opened=registry.open("exact",port,true);val revision=checkNotNull(opened.revision)
        val old=checkNotNull(revision.value);port.fail=true
        assertTrue(runCatching{opened.vault.store("fixture")}.isFailure)
        assertNull(revision.value)
        val retry=registry.open("exact",port,true);assertSame(revision,retry.revision);assertNull(revision.value)
        port.fail=false;retry.vault.store("fixture")
        assertNotSame(old,revision.value);assertNotNull(revision.value)
    }
    @Test fun sameScopeObservedHostSharesWitnessButOpeningRetiresPriorGeneration(){
        val registry=AndroidListingVideoCredentialVaults()
        val first=registry.open("exact",Vault(),true);val revision=checkNotNull(first.revision)
        val old=checkNotNull(revision.value)
        val second=registry.open("exact",Vault(),true);assertSame(revision,second.revision)
        val next=checkNotNull(revision.value);assertNotSame(old,next)
        first.vault.store("fixture");assertNotSame(next,revision.value)
    }
    @Test fun unobservedOrdinaryHostUsesOriginalVaultAndBlocksSameScopeWitness(){
        val registry=AndroidListingVideoCredentialVaults()
        val observing=registry.open("exact",Vault(),true);val revision=checkNotNull(observing.revision)
        val port=Vault();val ordinary=registry.open("exact",port,false)
        assertSame(port,ordinary.vault);assertNull(ordinary.revision);assertNull(revision.value)
        observing.vault.store("fixture");assertNull(revision.value)
        assertNull(registry.open("exact",Vault(),true).revision!!.value)
    }
    @Test fun priorOrdinaryScopeCannotLaterInventObservedGeneration(){
        val registry=AndroidListingVideoCredentialVaults();val port=Vault()
        assertSame(port,registry.open("exact",port,false).vault)
        val observed=registry.open("exact",port,true);val rev=checkNotNull(observed.revision)
        assertNull(rev.value);observed.vault.store("fixture");assertNull(rev.value)
    }
    @Test fun differentVaultScopesDoNotInvalidateEachOtherAndRegistryExhaustionHolds(){
        val registry=AndroidListingVideoCredentialVaults()
        val first=registry.open("root-one/session",Vault(),true);val rev=checkNotNull(first.revision)
        val old=checkNotNull(rev.value)
        registry.open("root-two/session",Vault(),false)
        assertSame(old,rev.value)
        for(i in 1..62)registry.open("other-"+i,Vault(),true)
        assertNull(registry.open("overflow",Vault(),true).revision)
        assertSame(old,rev.value)
    }
}
