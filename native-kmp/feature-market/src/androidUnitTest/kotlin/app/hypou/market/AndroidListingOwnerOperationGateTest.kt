package app.hypou.market

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.*

class AndroidListingOwnerOperationGateTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.example.invalid",id(1),id(2))
    private fun lock(root:File,owner:String=scope.owner)=
        File(File(File(root,"hypou-market-v1"),owner),AndroidListingOwnerOperationGate.LOCK_NAME)
    private fun <T> fixture(block:suspend (File)->T):T = runBlocking {
        val root=Files.createTempDirectory("listing-operation-gate-test").toFile()
        try{withTimeout(10_000){block(root)}}finally{check(root.deleteRecursively())}
    }
    private fun <T> value(result:ListingOwnerOperationResult<T>):T = when(result) {
        is ListingOwnerOperationResult.Completed -> result.value
        else -> error("Expected completion: "+result)
    }

    @Test fun twoInstancesSameOwnerBusyAcrossItemsAndOriginsOtherOwnerRuns()=fixture { root ->
        val a=AndroidListingOwnerOperationGate(root)
        val b=AndroidListingOwnerOperationGate(File(root,"."))
        val entered=CompletableDeferred<ListingOwnerOperationLease>()
        val release=CompletableDeferred<Unit>()
        kotlinx.coroutines.coroutineScope {
            val first=async { a.run(scope,5000,{true}) { lease ->
                entered.complete(lease);release.await();"first"
            } }
            val held=entered.await()
            try {
                assertTrue(held.isCurrent(scope))
                for(other in listOf(scope,scope.copy(item=id(3)),scope.copy(origin="https://other.invalid"))) {
                    assertEquals(ListingOwnerOperationResult.Busy,b.run(other,5000,{true}){error("Busy must not execute")})
                }
                val otherOwner=scope.copy(owner=id(9))
                assertEquals("other",value(b.run(otherOwner,5000,{true}){lease->
                    assertTrue(lease.isCurrent(otherOwner));assertFalse(lease.isCurrent(scope));"other"
                }))
            } finally {
                release.complete(Unit)
            }
            assertEquals("first",value(first.await()))
            assertFalse(held.isCurrent(scope))
            assertEquals("later",value(b.run(scope,5000,{true}){"later"}))
        }
    }

    @Test fun sameInstanceNestedAcquisitionRefusesRatherThanBlocks()=fixture { root ->
        val gate=AndroidListingOwnerOperationGate(root)
        assertEquals("outer",value(gate.run(scope,5000,{true}){lease->
            assertEquals(ListingOwnerOperationResult.Busy,gate.run(scope,5000,{true}){error("Nested")})
            assertTrue(lease.isCurrent(scope))
            "outer"
        }))
    }

    @Test fun sameLockInodePersistsAndIsNotARecord()=fixture { root ->
        val gate=AndroidListingOwnerOperationGate(root)
        assertEquals(1,value(gate.run(scope,5000,{true}){1}))
        val path=lock(root)
        assertTrue(path.isFile)
        val inode=Files.readAttributes(path.toPath(),BasicFileAttributes::class.java).fileKey()
        // Synthetic marker verifies it was neither truncated nor recreated;
        // the real lock file has no attempt data and the gate never writes it.
        path.writeText("fixture")
        assertEquals(2,value(gate.run(scope,5000,{true}){2}))
        assertEquals("fixture",path.readText())
        assertEquals(inode,Files.readAttributes(path.toPath(),BasicFileAttributes::class.java).fileKey())
        assertTrue(MarketFileStore(root).keys(scope.owner).isEmpty())
    }

    @Test fun cancellationReleasesLockAndRetiresCapturedWitness()=fixture { root ->
        val a=AndroidListingOwnerOperationGate(root)
        val b=AndroidListingOwnerOperationGate(root)
        val entered=CompletableDeferred<ListingOwnerOperationLease>()
        val unwound=CompletableDeferred<Unit>()
        kotlinx.coroutines.coroutineScope {
            val job=async {
                a.run(scope,5000,{true}){lease->
                    entered.complete(lease)
                    try{awaitCancellation()}finally{unwound.complete(Unit)}
                }
            }
            val witness=entered.await()
            try { assertEquals(ListingOwnerOperationResult.Busy,b.run(scope,5000,{true}){error("Busy")}) }
            finally {job.cancelAndJoin()}
            assertTrue(unwound.isCompleted)
            assertFalse(witness.isCurrent(scope))
            assertEquals(7,value(b.run(scope,5000,{true}){7}))
        }
    }

    @Test fun timeoutDoesNotReturnSuccessAndCooperativeUnwindReleases()=fixture { root ->
        val gate=AndroidListingOwnerOperationGate(root)
        val captured=CompletableDeferred<ListingOwnerOperationLease>()
        val unwound=CompletableDeferred<Unit>()
        val timed=gate.run(scope,250,{true}){lease->
            captured.complete(lease)
            try{awaitCancellation()}finally{unwound.complete(Unit)}
        }
        assertEquals(ListingOwnerOperationResult.TimedOut,timed)
        assertTrue(captured.isCompleted);assertTrue(unwound.isCompleted)
        assertFalse(captured.await().isCurrent(scope))
        assertEquals("reopened",value(gate.run(scope,5000,{true}){"reopened"}))
    }

    @Test fun callbackFailureAndNestedTimeoutPropagateThenRelease()=fixture { root ->
        val gate=AndroidListingOwnerOperationGate(root)
        assertFailsWith<IllegalStateException>{gate.run(scope,5000,{true}){error("fixture failure")}}
        assertFailsWith<TimeoutCancellationException>{gate.run(scope,5000,{true}){withTimeout(25){awaitCancellation()}}}
        assertEquals("reopened",value(gate.run(scope,5000,{true}){"reopened"}))
    }

    @Test fun expiredScopeBeforeEntryOrBeforeCompletionNeverClaimsSuccess()=fixture { root ->
        val gate=AndroidListingOwnerOperationGate(root)
        assertEquals(ListingOwnerOperationResult.LeaseClosed,gate.run(scope,5000,{false}){error("Closed")})
        assertFalse(lock(root).exists())
        var current=true
        var captured:ListingOwnerOperationLease?=null
        val result=gate.run(scope,5000,{current}){lease->
            captured=lease
            assertTrue(lease.isCurrent(scope))
            assertFalse(lease.isCurrent(scope.copy(item=id(3))))
            assertFalse(lease.isCurrent(scope.copy(owner=id(9))))
            assertFalse(lease.isCurrent(scope.copy(origin="https://other.invalid")))
            current=false
            assertFalse(lease.isCurrent(scope))
            "unconfirmed"
        }
        assertEquals(ListingOwnerOperationResult.LeaseClosed,result)
        current=true
        assertFalse(assertNotNull(captured).isCurrent(scope))
        assertEquals("new lease",value(gate.run(scope,5000,{true}){"new lease"}))
    }

    @Test fun directoryOrLockAliasOutsideCanonicalOwnerPathIsRefused()=fixture { root ->
        val storeRoot=File(root,"hypou-market-v1")
        assertTrue(storeRoot.mkdir())
        val aliasOwner=File(storeRoot,scope.owner)
        val other=File(root,"outside")
        assertTrue(other.mkdir())
        val marker=File(other,"marker")
        marker.writeText("fixture")
        Files.createSymbolicLink(aliasOwner.toPath(),other.toPath())
        val gate=AndroidListingOwnerOperationGate(root)
        assertEquals(ListingOwnerOperationResult.Unavailable,gate.run(scope,5000,{true}){error("Alias")})
        assertEquals(listOf("marker"),other.list()?.toList())
        assertTrue(aliasOwner.delete());assertTrue(aliasOwner.mkdir())
        Files.createSymbolicLink(lock(root).toPath(),marker.toPath())
        assertEquals(ListingOwnerOperationResult.Unavailable,gate.run(scope,5000,{true}){error("Alias")})
        assertEquals("fixture",marker.readText())
        assertTrue(lock(root).delete())
        assertEquals(1,value(gate.run(scope,5000,{true}){1}))
    }

    @Test fun danglingDirectoryAndLockSymlinksNeverCreateTargets()=fixture { root ->
        val storeRoot=File(root,"hypou-market-v1")
        assertTrue(storeRoot.mkdir())
        val aliasOwner=File(storeRoot,scope.owner)
        val missingDirectory=File(root,"missing-directory")
        Files.createSymbolicLink(aliasOwner.toPath(),missingDirectory.toPath())
        val gate=AndroidListingOwnerOperationGate(root)
        assertEquals(ListingOwnerOperationResult.Unavailable,gate.run(scope,5000,{true}){error("Dangling owner")})
        assertFalse(missingDirectory.exists())
        assertTrue(Files.isSymbolicLink(aliasOwner.toPath()))
        assertTrue(aliasOwner.delete());assertTrue(aliasOwner.mkdir())
        val missingFile=File(root,"missing-file")
        Files.createSymbolicLink(lock(root).toPath(),missingFile.toPath())
        assertEquals(ListingOwnerOperationResult.Unavailable,gate.run(scope,5000,{true}){error("Dangling lock")})
        assertFalse(missingFile.exists())
        assertTrue(Files.isSymbolicLink(lock(root).toPath()))
        assertTrue(lock(root).delete())
        assertEquals(1,value(gate.run(scope,5000,{true}){1}))
    }

    @Test fun invalidBudgetOrUnavailableRootNeverInvokesCallback()=fixture { root ->
        val gate=AndroidListingOwnerOperationGate(root)
        assertFailsWith<IllegalArgumentException>{gate.run(scope,0,{true}){error("Invalid")}}
        assertFailsWith<IllegalArgumentException>{gate.run(scope,900_001,{true}){error("Invalid")}}
        val missing=AndroidListingOwnerOperationGate(File(root,"absent"))
        assertEquals(ListingOwnerOperationResult.Unavailable,missing.run(scope,5000,{true}){error("Absent")})
        assertFalse(lock(root).exists())
    }
}
