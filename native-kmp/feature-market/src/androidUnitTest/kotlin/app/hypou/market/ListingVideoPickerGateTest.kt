package app.hypou.market

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream
import java.io.ByteArrayInputStream

class ListingVideoPickerGateTest {
    private fun <T:Any> start(gate:ListingVideoPickerGate<T>):Long {
        val id=checkNotNull(gate.begin())
        assertTrue(gate.claimLaunch(id));assertFalse(gate.claimLaunch(id))
        return id
    }
    @Test fun noResultWithoutExplicitDispatchedLaunchAndSaveConsumesOnce() {
        val gate=ListingVideoPickerGate<String>{true}
        assertFalse(gate.receive(1,"old"));assertNull(gate.take())
        val id=checkNotNull(gate.begin());assertNull(gate.begin());assertNull(gate.take())
        assertFalse(gate.receive(id,"before launch"));assertTrue(gate.claimLaunch(id))
        assertTrue(gate.receive(id,"chosen"));assertTrue(gate.view.selected)
        assertFalse(gate.receive(id,"duplicate"));assertEquals("chosen",gate.take());assertNull(gate.take())
        assertFalse(gate.view.selected)
    }
    @Test fun cancelKeepsPreviousExplicitSelectionAndInvalidNewResultClearsIt() {
        val gate=ListingVideoPickerGate<String>{true}
        assertTrue(gate.receive(start(gate),"first"))
        assertTrue(gate.receive(start(gate),null));assertTrue(gate.view.selected)
        gate.rejectSelection(start(gate));assertFalse(gate.view.selected);assertNull(gate.take())
    }
    @Test fun ownerRevocationDestroysPendingAndNeverRearmsEvenIfGuardReturnsTrue() {
        var current=true
        val gate=ListingVideoPickerGate<String>{current}
        val old=start(gate);current=false;assertFalse(gate.receive(old,"late"))
        assertFalse(gate.view.available);current=true;assertNull(gate.begin());assertNull(gate.take())
    }
    @Test fun launchFailureAndDisposalTombstoneDelayedResult() {
        for(close in listOf(true,false)) {
            val gate=ListingVideoPickerGate<String>{true};val id=start(gate)
            if(close)gate.retire() else gate.launchFailed(id)
            assertFalse(gate.receive(id,"late"));assertNull(gate.begin());assertNull(gate.take())
        }
    }
    @Test fun removalDuringPendingDoesNotReplaceSelectionAndExplicitRemovalClears() {
        val gate=ListingVideoPickerGate<String>{true}
        assertTrue(gate.receive(start(gate),"first"))
        val id=start(gate);gate.remove();assertTrue(gate.receive(id,null))
        assertTrue(gate.view.selected);gate.remove();assertFalse(gate.view.selected)
    }
    @Test fun delayedValidMalformedCancelAndFailureFromPreviousGenerationCannotRetireOrCompleteNewOne() {
        val gate=ListingVideoPickerGate<String>{true}
        val old=start(gate);assertTrue(gate.receive(old,"first"))
        val fresh=start(gate);assertTrue(fresh>old)
        assertFalse(gate.receive(old,"stale"));assertFalse(gate.receive(old,null))
        gate.rejectSelection(old);gate.launchFailed(old)
        assertEquals(fresh,gate.view.pending);assertTrue(gate.view.selected)
        assertNull(gate.take());assertFalse(gate.claimLaunch(old))
        assertTrue(gate.receive(fresh,"correct"));assertEquals("correct",gate.take())
    }
    @Test fun perReadGuardsRejectRevokedLeaseBeforeReadingAndAfterProviderReturns() {
        var active=true;var calls=0;var closed=false
        val source=object:InputStream(){
            override fun read():Int{calls++;active=false;return 7}
            override fun read(buffer:ByteArray,offset:Int,length:Int):Int{
                calls++;buffer[offset]=7;active=false;return 1
            }
            override fun close(){closed=true}
        }
        fun guard(){check(active)}
        ListingVideoLeaseInputStream(source,::guard).use{stream->
            active=false;try{stream.read();fail("revoked read")}catch(_:IllegalStateException){}
            assertEquals(0,calls)
            active=true;try{stream.read();fail("post-read revocation")}catch(_:IllegalStateException){}
            assertEquals(1,calls)
            active=true;try{stream.read(ByteArray(4),0,4);fail("post-chunk revocation")}catch(_:IllegalStateException){}
            assertEquals(2,calls)
            active=false;try{stream.read(ByteArray(4));fail("revoked chunk")}catch(_:IllegalStateException){}
            assertEquals(2,calls)
        }
        assertTrue(closed)
    }
    @Test fun healthyGuardLeavesChunkAndEofSemanticsUnchanged() {
        var checks=0
        ListingVideoLeaseInputStream(ByteArrayInputStream(byteArrayOf(1,2,3)),{checks++}).use{
            assertEquals(1,it.read())
            val bytes=ByteArray(2);assertEquals(2,it.read(bytes));assertArrayEquals(byteArrayOf(2,3),bytes)
            assertEquals(-1,it.read());assertEquals(6,checks)
        }
    }
}
