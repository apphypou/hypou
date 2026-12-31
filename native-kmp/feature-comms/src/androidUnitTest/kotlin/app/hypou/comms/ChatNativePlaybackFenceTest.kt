package app.hypou.comms

import org.junit.Assert.*
import org.junit.Test

class ChatNativePlaybackFenceTest {
    @Test fun uncertainReleaseBlocksReplacementUntilExactOldCleanupConfirms(){
        val f=ChatNativePlaybackFence();var released=false;var calls=0
        val old=checkNotNull(f.claim{calls++;released})
        assertFalse(f.available());assertFalse(f.finish(old));assertNull(f.claim{true})
        assertFalse(f.retryHeld());assertEquals(2,calls)
        released=true;assertTrue(f.retryHeld());assertTrue(f.available())
        val next=checkNotNull(f.claim{true})
        assertFalse(f.finish(old));assertFalse(f.retryHeld());assertTrue(f.finish(next))
    }
    @Test fun thrownReleaseRetainsExactOldTokenAndCannotCleanNewPlayer(){
        val f=ChatNativePlaybackFence();val error=IllegalStateException("synthetic native release")
        var throwing=true;val old=checkNotNull(f.claim{if(throwing)throw error else true})
        try{f.finish(old);fail()}catch(e:IllegalStateException){assertSame(error,e)}
        assertNull(f.claim{error("replacement")})
        throwing=false;assertTrue(f.retryHeld())
        val next=checkNotNull(f.claim{true});assertFalse(f.finish(old));assertTrue(f.finish(next))
    }
    @Test fun reentrantCleanupCannotClaimOrRetryOtherPlayer(){
        val f=ChatNativePlaybackFence();lateinit var old:ChatNativePlaybackFence.Token
        old=checkNotNull(f.claim{
            assertFalse(f.available());assertFalse(f.finish(old));assertFalse(f.retryHeld())
            assertNull(f.claim{error("replacement")});true
        })
        assertTrue(f.finish(old));assertTrue(f.available())
    }
}
