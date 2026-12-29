package app.hypou.account

/** Public browsing entry choice, not a requested proposal or other mutation. */
enum class AccountEntry { LOGIN, REGISTER }

private val publicId=Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
private fun canonical(value:String?):String? = value?.takeIf(publicId::matches)?.lowercase()

/** In-memory identity token. No seller, private listing, effect, arbitrary redirect, or owner stored. */
class PendingPublicItemAuth private constructor(val itemId:String,val entry:AccountEntry) {
    companion object {
        fun create(id:String,entry:AccountEntry):PendingPublicItemAuth? =
            canonical(id)?.let { PendingPublicItemAuth(it,entry) }
    }
}

/** Separate, transient owner fence. Bind to the first actual AccountController userId, including
 * an incomplete verified profile. No identity hint is admission: the host still must pass the
 * freshly verified HostMember ID and current captured request object, then remove this slot
 * synchronously BEFORE opening the read-only listing. Never save this object to process state. */
class GuestAuthContinuation private constructor(val request:PendingPublicItemAuth,private val boundOwner:String?) {
    constructor(request:PendingPublicItemAuth):this(request,null)
    fun observedOwner(owner:String?):GuestAuthContinuation? {
        if(owner==null)return if(boundOwner==null)this else null
        val actual=canonical(owner) ?: return null
        if(boundOwner!=null)return if(boundOwner==actual)this else null
        return GuestAuthContinuation(request,actual)
    }
    fun resolve(expected:PendingPublicItemAuth,verifiedOwner:String):String? =
        request.itemId.takeIf { request===expected && boundOwner!=null && boundOwner==canonical(verifiedOwner) }
}

/** First composition entry only. A verified incomplete or existing session, recovery, callback
 * or user-selected page cannot be overridden by a public registration shortcut. */
internal suspend fun initialAccountEntry(controller:AccountController,result:AccountSnapshot,entry:AccountEntry):AccountSnapshot =
    if(entry==AccountEntry.REGISTER && result.userId==null && result.page==AccountPage.LOGIN)
        controller.perform(AccountAction.REGISTER,AccountFields()) else result
