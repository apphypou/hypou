package app.hypou.comms

import org.junit.Assert.*
import org.junit.Test

/** One-shot identity only. Current route/credential and exact native player
 * are checked separately in the actual inline host and player. */
class ChatInlineAudioStartTest {
    @Test fun anotherPayloadCannotConsumeOriginalExplicitTapAndTapCannotReplay(){
        val aBytes=byteArrayOf(1,2);val bBytes=byteArrayOf(3,4)
        val a=ChatPrivatePlayback("audio","audio/mp4",aBytes,{true},{true})
        val b=ChatPrivatePlayback("audio","audio/mp4",bBytes,{true},{true})
        val tap=ChatInlineAudioStart(a)
        try{
            assertFalse(tap.consume(b))
            assertTrue(tap.consume(a))
            assertFalse(tap.consume(a))
        }finally{tap.retire();a.retire();b.retire()}
        assertTrue(aBytes.all{it==0.toByte()} && bBytes.all{it==0.toByte()})
    }
    @Test fun retiredPendingTapCannotStartWhenOldPreparedCallbackArrives(){
        val bytes=byteArrayOf(7,9)
        val exact=ChatPrivatePlayback("audio","audio/mp4",bytes,{true},{true})
        val tap=ChatInlineAudioStart(exact)
        try{
            tap.retire();tap.retire()
            assertFalse(tap.consume(exact))
        }finally{exact.retire()}
        assertTrue(bytes.all{it==0.toByte()})
    }
}
