package app.hypou.market

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import kotlin.test.*

/** Synthetic private-root contract test, no MarketConnection network client.
 * The actual connection's narrow factory is reviewed separately; the fixture
 * supplies a synthetic member lifetime and the intended instance mutex.
 */
class AndroidListingOwnerOperationCoordinatorTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val origin="https://fixture.example.invalid"
    private val owner=id(1)
    private val item=id(2)
    private fun binding(store:MarketFileStore,member:String=owner,
        base:String=origin,current:()->Boolean={true})=
        ListingOwnerConnectionBinding(base,member,store,store,current)
    private fun <T> fixture(block:suspend (File)->T):T=runBlocking {
        val root=Files.createTempDirectory("listing-owner-coordinator-test").toFile()
        try{withTimeout(10_000){block(root)}}finally{check(root.deleteRecursively())}
    }
    private fun exists(root:File)=File(root,"hypou-market-v1").exists()
    private fun <T> value(result:ListingOwnerOperationResult<T>):T=when(result){
        is ListingOwnerOperationResult.Completed -> result.value
        else -> error("Expected synthetic completion: "+result)
    }

    @Test fun exactConnectionStoreIdentityRequiredWithoutCreatingAnyFile()=fixture { root ->
        val store=MarketFileStore(root)
        val samePathDifferentInstance=MarketFileStore(root)
        val b=binding(store)
        assertTrue(b.ownsStorage(store,store))
        assertFalse(b.ownsStorage(samePathDifferentInstance,samePathDifferentInstance))
        assertFalse(b.ownsStorage(store,samePathDifferentInstance))
        assertFailsWith<IllegalArgumentException>{
            AndroidListingOwnerOperationCoordinator(b,samePathDifferentInstance,Mutex())
        }
        val splitBinding=ListingOwnerConnectionBinding(origin,owner,store,samePathDifferentInstance){true}
        assertFailsWith<IllegalArgumentException>{
            AndroidListingOwnerOperationCoordinator(splitBinding,store,Mutex())
        }
        val scope=b.scope(item)
        assertEquals(ListingVideoScope(origin,owner,item),scope)
        assertFalse(b.isCurrent(scope.copy(owner=id(9))))
        assertFalse(b.isCurrent(scope.copy(origin="https://other.invalid")))
        AndroidListingOwnerOperationCoordinator(b,store,Mutex())
        assertFalse(exists(root))
    }

    @Test fun occupiedInstanceMutexHeldByLegacyOperationNeverOpensOwnerGate()=fixture { root ->
        val store=MarketFileStore(root);val writes=Mutex()
        val c=AndroidListingOwnerOperationCoordinator(binding(store),store,writes)
        val legacyToken=Any()
        assertTrue(writes.tryLock(legacyToken))
        try {
            assertEquals(ListingOwnerOperationResult.Busy,c.run(item,1000,{true}){error("Legacy holds mutex")})
            assertFalse(exists(root))
        } finally {writes.unlock(legacyToken)}
        assertEquals("ordered",value(c.run(item,1000,{true}){lease->
            assertTrue(writes.isLocked)
            assertTrue(lease.isCurrent(ListingVideoScope(origin,owner,item)))
            "ordered"
        }))
        assertFalse(writes.isLocked)
        assertTrue(store.keys(owner).isEmpty())
    }

    @Test fun nestedCoordinatorUsingSameInstanceMutexRefusesWithoutBlocking()=fixture { root ->
        val store=MarketFileStore(root);val writes=Mutex();val b=binding(store)
        val first=AndroidListingOwnerOperationCoordinator(b,store,writes)
        val second=AndroidListingOwnerOperationCoordinator(b,store,writes)
        assertEquals("outer",value(first.run(item,2000,{true}){lease->
            assertTrue(writes.isLocked)
            assertEquals(ListingOwnerOperationResult.Busy,
                second.run(item,1000,{true}){error("Nested")})
            assertTrue(lease.isCurrent(b.scope(item)))
            "outer"
        }))
        assertFalse(writes.isLocked)
    }

    @Test fun twoInstanceMutexesShareOwnerFenceAndLoserReleasesItsMutex()=fixture { root ->
        val store=MarketFileStore(root);val aWrites=Mutex();val bWrites=Mutex();val b=binding(store)
        val a=AndroidListingOwnerOperationCoordinator(b,store,aWrites)
        val second=AndroidListingOwnerOperationCoordinator(b,store,bWrites)
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        coroutineScope {
            val first=async { a.run(item,5000,{true}) { entered.complete(Unit);release.await();"first" } }
            entered.await()
            try {
                assertTrue(aWrites.isLocked)
                assertEquals(ListingOwnerOperationResult.Busy,second.run(id(3),1000,{true}){error("Owner holds")})
                assertFalse(bWrites.isLocked)
            } finally {release.complete(Unit)}
            assertEquals("first",value(first.await()))
            assertFalse(aWrites.isLocked)
            assertEquals("second",value(second.run(id(3),1000,{true}){"second"}))
            assertFalse(bWrites.isLocked)
        }
    }

    @Test fun routeOrMemberLeaseExpiryNeverReturnsSuccessAndReleasesBothFences()=fixture { root ->
        val store=MarketFileStore(root);val writes=Mutex();var loggedIn=true;var route=true
        val b=binding(store,current={loggedIn})
        val c=AndroidListingOwnerOperationCoordinator(b,store,writes)
        route=false
        assertEquals(ListingOwnerOperationResult.LeaseClosed,c.run(item,1000,{route}){error("Route closed")})
        route=true;loggedIn=false
        assertEquals(ListingOwnerOperationResult.LeaseClosed,c.run(item,1000,{route}){error("Member closed")})
        assertFalse(exists(root));assertFalse(writes.isLocked)
        loggedIn=true
        var captured:ListingOwnerOperationLease?=null
        assertEquals(ListingOwnerOperationResult.LeaseClosed,c.run(item,1000,{route}){lease->
            captured=lease
            route=false
            assertFalse(lease.isCurrent(b.scope(item)))
            "unconfirmed"
        })
        assertFalse(writes.isLocked)
        route=true
        assertFalse(assertNotNull(captured).isCurrent(b.scope(item)))
        assertEquals("new route",value(c.run(item,1000,{route}){"new route"}))
    }

    @Test fun cancellationOrCallbackErrorReleasesOwnerAndInstanceLocks()=fixture { root ->
        val store=MarketFileStore(root);val writes=Mutex()
        val c=AndroidListingOwnerOperationCoordinator(binding(store),store,writes)
        val entered=CompletableDeferred<Unit>()
        coroutineScope {
            val first=async {c.run(item,5000,{true}){entered.complete(Unit);awaitCancellation()}}
            entered.await();assertTrue(writes.isLocked)
            first.cancelAndJoin();assertFalse(writes.isLocked)
        }
        assertFailsWith<IllegalStateException>{c.run(item,1000,{true}){error("synthetic")}}
        assertFalse(writes.isLocked)
        assertEquals("explicit",value(c.run(item,1000,{true}){"explicit"}))
        assertFalse(writes.isLocked)
        assertTrue(store.keys(owner).isEmpty())
    }
}
