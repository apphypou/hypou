package app.hypou.market

import java.nio.file.Files
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/** Actual local synthetic store and owner operation gate only. Never calls
 * listingRemoval/soft_delete_item or any repository network action. */
class AndroidListingRemovalAdmissionTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.example.invalid",id(1),id(2))
    private val key="l-"+scope.item
    private class NoReplay:MarketReplay {
        override suspend fun priorOffer(requestId:String):String?=error("No network")
        override suspend fun writeListing(listing:MarketListing,journal:MarketProgress?,retry:Boolean):MarketModeration=error("No network")
    }
    private class Local(val store:MarketFileStore,val binding:ListingOwnerConnectionBinding,val coordinator:AndroidListingOwnerOperationCoordinator,
        var hook:()->Unit)
    private fun local(store:MarketFileStore):Local {
        val repo=DurableMarketplace(scope.owner,RemoteMarketplace(scope.owner,scope.origin,MarketTransport{error("No network")}),
            NoReplay(),store,store)
        lateinit var f:Local
        val binding=ListingOwnerConnectionBinding(scope.origin,scope.owner,store,store){
            f.hook();runCatching{repo.requireActiveOwner(scope.owner)}.isSuccess
        }
        f=Local(store,binding,repo.buildHeldListingOwnerOperation{AndroidListingOwnerOperationCoordinator(binding,store,it)},{})
        return f
    }
    private fun <T> fixture(block:suspend (Local)->T):T=runBlocking {
        val root=Files.createTempDirectory("listing-removal-local-").toFile()
        try{block(local(MarketFileStore(root)))}finally{check(root.deleteRecursively())}
    }
    @Test fun everyOccupiedCanonicalJournalIsHeldWithoutAnyMutation()=fixture {f->
        // The admission intentionally never interprets raw data or terminal
        // phase; these opaque version markers exercise occupancy, not codecs.
        var prior:String?=null
        for(raw in listOf("1:1opaque-done","1:2opaque-done","1:3opaque-ready","1:4opaque-done","bad","")){
            assertTrue(f.store.replace(scope.owner,key,prior,raw));prior=raw
            val result=f.coordinator.run(scope.item,30_000,{true}){lease->
                val guard=AndroidListingRemovalAdmission(f.binding,f.store,lease)
                assertFails{guard.claim(false)}
                assertNull(guard.claim(true));assertNull(guard.claim(true))
            }
            assertIs<ListingOwnerOperationResult.Completed<Unit>>(result)
            assertEquals(raw,f.store.read(scope.owner,key))
        }
    }
    @Test fun absentTargetPermitIsOneShotAndAnyLaterOccupancyRetiresGuard()=fixture {f->
        val other="l-"+id(3)
        assertTrue(f.store.replace(scope.owner,other,null,"1:4other"))
        val result=f.coordinator.run(scope.item,30_000,{true}){lease->
            val admission=AndroidListingRemovalAdmission(f.binding,f.store,lease)
            val permit=assertNotNull(admission.claim(true));assertNull(admission.claim(true))
            val guard=assertNotNull(permit.take());assertNull(permit.take())
            assertEquals(scope,guard.scope);assertTrue(guard.currentAndAbsent())
            assertTrue(f.store.replace(scope.owner,key,null,"1:4new"))
            assertFalse(guard.currentAndAbsent())
            assertTrue(f.store.replace(scope.owner,key,"1:4new",null))
            assertFalse(guard.currentAndAbsent())
        }
        assertIs<ListingOwnerOperationResult.Completed<Unit>>(result)
        assertNull(f.store.read(scope.owner,key));assertEquals("1:4other",f.store.read(scope.owner,other))
    }
    @Test fun danglingLinkDirectoryAndBlankRegularAreOccupiedNotAbsence()=fixture {f->
        val result=f.coordinator.run(scope.item,30_000,{true}){lease->
            val root=f.store.listingVideoPrivateRoot()
            val record=File(File(File(root,"hypou-market-v1"),scope.owner),key+".r").toPath()
            Files.createSymbolicLink(record,record.resolveSibling("never-created"))
            assertFalse(f.store.listingJournalDefinitelyAbsent(scope.owner,scope.item))
            assertNull(AndroidListingRemovalAdmission(f.binding,f.store,lease).claim(true))
            assertTrue(Files.isSymbolicLink(record));Files.delete(record)
            Files.createDirectory(record)
            assertFalse(f.store.listingJournalDefinitelyAbsent(scope.owner,scope.item))
            assertNull(AndroidListingRemovalAdmission(f.binding,f.store,lease).claim(true))
            Files.delete(record)
            Files.createFile(record)
            assertFalse(f.store.listingJournalDefinitelyAbsent(scope.owner,scope.item))
            assertNull(AndroidListingRemovalAdmission(f.binding,f.store,lease).claim(true))
            Files.delete(record)
            assertTrue(f.store.listingJournalDefinitelyAbsent(scope.owner,scope.item))
        }
        assertIs<ListingOwnerOperationResult.Completed<Unit>>(result)
        Unit
    }
    @Test fun callbackOccupancyAfterFirstAbsenceCannotGrantPermit()=fixture {f->
        val result=f.coordinator.run(scope.item,30_000,{true}){lease->
            val admission=AndroidListingRemovalAdmission(f.binding,f.store,lease)
            var calls=0
            f.hook={if(++calls==3)assertTrue(f.store.replace(scope.owner,key,null,"injected"))}
            assertNull(admission.claim(true))
            f.hook={}
            assertEquals("injected",f.store.read(scope.owner,key))
            assertNull(admission.claim(true))
        }
        assertIs<ListingOwnerOperationResult.Completed<Unit>>(result)
        Unit
    }
    @Test fun ordinaryCurrentPredicateFailureRetiresTakenGuardPermanently()=fixture {f->
        val result=f.coordinator.run(scope.item,30_000,{true}){lease->
            val permit=assertNotNull(AndroidListingRemovalAdmission(f.binding,f.store,lease).claim(true))
            val guard=assertNotNull(permit.take())
            f.hook={error("synthetic current predicate failure")}
            assertFalse(guard.currentAndAbsent())
            f.hook={}
            assertFalse(guard.currentAndAbsent())
            assertNull(f.store.read(scope.owner,key))
        }
        assertIs<ListingOwnerOperationResult.Completed<Unit>>(result)
        Unit
    }
    @Test fun exactOwnerProcessLeaseExcludesCompetingInstanceAndExpiresAtExit()=fixture {f->
        val another=local(f.store)
        val result=f.coordinator.run(scope.item,30_000,{true}){lease->
            assertEquals(ListingOwnerOperationResult.Busy,another.coordinator.run(scope.item,30_000,{true}){
                error("Concurrent owner operation")
            })
            val admission=AndroidListingRemovalAdmission(f.binding,f.store,lease)
            val permit=assertNotNull(admission.claim(true))
            assertNull(f.store.read(scope.owner,key))
            permit
        }
        val permit=assertIs<ListingOwnerOperationResult.Completed<ListingRemovalPermit>>(result).value
        assertNull(permit.take())
    }
}
