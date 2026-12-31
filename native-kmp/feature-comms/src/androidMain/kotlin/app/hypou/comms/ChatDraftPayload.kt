package app.hypou.comms

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * One privately owned draft payload per exact chat form/attempt, not a cache.
 * A successful constructor transfers exclusive ownership of [payload].
 * Callers must not retain/alias it afterwards. Retirement denies new access
 * and wipes immediately unless an admitted IO action still borrows it.
 * The borrower must not retain/copy bytes beyond its structured callback.
 * This cannot erase data already copied by a platform transport/remote peer.
 */
internal class ChatDraftPayload(payload: ByteArray) {
    init { require(payload.isNotEmpty()) }
    private var data: ByteArray? = payload
    private var retired = false
    private var borrowed = false

    /** Called on removal, confirmed send, replacement, or exact form disposal.
     * True means the owned bytes have been wiped; false means a loan must finish.
     * Never interrupt an active transport write by modifying its source buffer. */
    @Synchronized fun retire(): Boolean {
        retired = true
        if (!borrowed) wipe()
        return !borrowed
    }

    @Synchronized private fun acquire(): ByteArray? {
        if (retired || borrowed) return null
        val exact = data ?: return null
        borrowed = true
        return exact
    }

    @Synchronized private fun release(exact: ByteArray) {
        check(borrowed && data === exact)
        borrowed = false
        if (retired) wipe()
    }

    private fun wipe() {
        data?.fill(0)
        data = null
    }

    /** Admission is local only; existing route/head/credential authorization is
     * still mandatory before/after every network operation. A retired form
     * must never publish a result even when an admitted action returns normally.
     * Only one action borrows at a time; null indicates denied admission. */
    suspend fun <T : Any> borrow(block: suspend (ByteArray) -> T): T? {
        currentCoroutineContext().ensureActive()
        val exact = acquire() ?: return null
        try {
            currentCoroutineContext().ensureActive()
            return block(exact)
        } finally {
            release(exact)
        }
    }
}
