package app.hypou.comms

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AndroidLegacyScreenMessageReadTest {
    private val thread="00000000-0000-4000-8000-000000000003"
    private val before=ChatPageKey("2026-12-29T12:00:00Z","00000000-0000-4000-8000-000000000004")
    private val rows=listOf(CommsMessage("00000000-0000-4000-8000-000000000005",thread,"fixture","2026-12-29T12:00:00Z","Mensagem","text",false,null))
    private fun gateway(read:suspend (String,ChatPageKey?)->List<CommsMessage>):CommsGateway =
        object:CommsGateway by CommsFixture(){
            override suspend fun messages(thread:String,before:ChatPageKey?)=read(thread,before)
        }

    @Test fun allowedPagePreservesExactCursorAndListWithoutAnotherCall()=runBlocking {
        var calls=0
        val g=gateway { actual,cursor->calls++;assertEquals(thread,actual);assertSame(before,cursor);rows }
        val out=legacyScreenMessageRead(g,thread,before)
        assertTrue(out is LegacyScreenMessageOutcome.Allowed)
        assertSame(rows,(out as LegacyScreenMessageOutcome.Allowed).messages)
        assertEquals(1,calls)
    }

    @Test fun emptyPageIsAllowedNotDenial()=runBlocking {
        val empty=emptyList<CommsMessage>();var calls=0
        val g=gateway { actual,cursor->calls++;assertEquals(thread,actual);assertNull(cursor);empty }
        val out=legacyScreenMessageRead(g,thread,null)
        assertSame(empty,(out as LegacyScreenMessageOutcome.Allowed).messages);assertEquals(1,calls)
    }

    @Test fun originalPublicGatewayThrowsAndOnlyScreenBoundaryClassifiesDenial()=runBlocking {
        val denial=ChatReadDenied();var calls=0
        val g=gateway { _,_->calls++;throw denial }
        assertSame(denial,runCatching{g.messages(thread,before)}.exceptionOrNull())
        assertSame(LegacyScreenMessageOutcome.Denied,legacyScreenMessageRead(g,thread,before))
        assertEquals(2,calls)
    }

    @Test fun suspendedLegacyDenialIsClassifiedOnceAfterReturn()=runBlocking {
        val release=CompletableDeferred<Unit>();var calls=0
        val g=gateway { actual,cursor->calls++;assertEquals(thread,actual);assertSame(before,cursor);release.await();throw ChatReadDenied() }
        val attempt=async(start=CoroutineStart.UNDISPATCHED){legacyScreenMessageRead(g,thread,before)}
        assertFalse(attempt.isCompleted);assertEquals(1,calls)
        release.complete(Unit)
        assertSame(LegacyScreenMessageOutcome.Denied,attempt.await());assertEquals(1,calls)
    }

    @Test fun cancellationAndOtherFailuresStayExceptionalWithExactIdentity()=runBlocking {
        for(error in listOf(CancellationException("fixture"),java.io.IOException("fixture"),IllegalStateException("fixture"),AssertionError("fixture"))){
            var calls=0;val g=gateway { _,_->calls++;throw error }
            assertSame(error,runCatching{legacyScreenMessageRead(g,thread,before)}.exceptionOrNull())
            assertEquals(1,calls)
        }
    }
}
