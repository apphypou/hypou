package app.hypou.comms

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ChatDraftPayloadTest {
    @Test fun retireWithoutLoanWipesAndDeniesEveryLaterBorrow() = runBlocking {
        val payload = byteArrayOf(1, 2, 3)
        val owned = ChatDraftPayload(payload)
        assertTrue(owned.retire())
        assertArrayEquals(ByteArray(3), payload)
        assertTrue(owned.retire())
        assertNull(owned.borrow { error("retired") })
    }

    @Test fun heldWriteKeepsExactBytesUntilLoanEndsThenWipes() = runBlocking {
        val payload = byteArrayOf(4, 5, 6)
        val owned = ChatDraftPayload(payload)
        val entered = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val job = async {
            owned.borrow { exact ->
                assertSame(payload, exact)
                entered.complete(Unit)
                resume.await()
                assertArrayEquals(byteArrayOf(4, 5, 6), exact)
                "complete"
            }
        }
        entered.await()
        assertFalse(owned.retire())
        assertFalse(owned.retire())
        assertNull(owned.borrow { error("retired and in flight") })
        assertArrayEquals(byteArrayOf(4, 5, 6), payload)
        resume.complete(Unit)
        assertEquals("complete", job.await())
        assertTrue(owned.retire())
        assertArrayEquals(ByteArray(3), payload)
    }

    @Test fun normalBorrowKeepsOwnedPayloadForExplicitReceiptFlow() = runBlocking {
        val p = byteArrayOf(1, 2)
        val owned = ChatDraftPayload(p)
        assertEquals(2, owned.borrow { it.size })
        assertEquals(2, owned.borrow { it.size })
        assertArrayEquals(byteArrayOf(1, 2), p)
        assertTrue(owned.retire())
    }

    @Test fun failedBorrowRetainsOnlyUntilExactFormRetires() = runBlocking {
        val p = byteArrayOf(1, 2)
        val owner = ChatDraftPayload(p)
        val failure = IllegalStateException("synthetic")
        try { owner.borrow<Unit> { throw failure }; fail() }
        catch (e: IllegalStateException) { assertSame(failure, e) }
        assertArrayEquals(byteArrayOf(1, 2), p)
        assertTrue(owner.retire())
        assertArrayEquals(ByteArray(2), p)
    }

    @Test fun cancellationAfterRetireWipesBeforeCoroutineCompletes() = runBlocking {
        val p = byteArrayOf(7, 8)
        val owner = ChatDraftPayload(p)
        val entered = CompletableDeferred<Unit>()
        val wait = CompletableDeferred<Unit>()
        val job = launch {
            owner.borrow { entered.complete(Unit); wait.await() }
        }
        entered.await()
        assertFalse(owner.retire())
        job.cancelAndJoin()
        assertArrayEquals(ByteArray(2), p)
        assertTrue(owner.retire())
        assertNull(owner.borrow { error("retired") })
    }

    @Test fun noSecondLoanCanBorrowCurrentOrReplacementPayload() = runBlocking {
        val first = byteArrayOf(1, 2)
        val second = byteArrayOf(3, 4)
        val old = ChatDraftPayload(first)
        val next = ChatDraftPayload(second)
        assertEquals("done", old.borrow {
            assertNull(old.borrow { error("parallel borrower") })
            assertFalse(old.retire())
            assertEquals(2, next.borrow { it.size })
            "done"
        })
        assertArrayEquals(ByteArray(2), first)
        assertTrue(old.retire())
        assertArrayEquals(byteArrayOf(3, 4), second)
        assertTrue(next.retire())
    }
}
