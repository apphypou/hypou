package app.hypou.shared

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Request-start lease uses identity, so even sign-out/sign-in of the same account
 * invalidates outstanding writes. No keys/values are persisted or logged. */
class PrivateCache<V:Any>(private val limit: Int = 128) {
    class Lease internal constructor()
    private val mutex=Mutex()
    private val values=linkedMapOf<String,V>()
    private var owner: String?=null
    private var current: Lease?=null
    init { require(limit > 0) }
    suspend fun setUser(id:String?):Lease? = mutex.withLock {
        require(id == null || id.isNotBlank())
        if (owner!=id) { values.clear(); owner=id; current=if (id==null) null else Lease() }
        current
    }
    suspend fun read(key:String, lease:Lease):V? = mutex.withLock { if(current===lease) values[key] else null }
    suspend fun put(key:String, value:V, lease:Lease):Boolean = mutex.withLock {
        if (lease!==current) return@withLock false
        if (!values.containsKey(key) && values.size>=limit) values.remove(values.keys.first())
        values[key]=value
        true
    }
}
