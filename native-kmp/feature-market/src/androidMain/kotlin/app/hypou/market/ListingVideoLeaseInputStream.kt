package app.hypou.market

import java.io.FilterInputStream
import java.io.InputStream

/** Vault copies bounded chunks. Never yield bytes to the writer after a read
 * observes a revoked lease, even if the underlying provider just returned them.
 * This is a guard, not a guarantee that a blocked provider read is interruptible. */
internal class ListingVideoLeaseInputStream(source:InputStream,private val active:()->Unit):FilterInputStream(source) {
    override fun read():Int {
        active()
        return super.read().also{active()}
    }
    override fun read(buffer:ByteArray,offset:Int,length:Int):Int {
        active()
        return super.read(buffer,offset,length).also{active()}
    }
}
