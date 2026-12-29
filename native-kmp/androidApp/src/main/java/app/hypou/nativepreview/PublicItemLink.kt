package app.hypou.nativepreview

/** Match the exact persisted-item URL emitted by the shared ExploreItemSharing contract.
 *  Reject encoded paths, ports, alternate hosts/schemes, whitespace, query/fragment,
 *  auth callbacks, and extra path segments. A valid UUID is only a request to read. */
internal object PublicItemLink {
    private const val prefix = "https://app.hypou.app/item/"
    private val uuid=Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    fun id(raw:String?):String? {
        if(raw==null || !raw.startsWith(prefix))return null
        val id=raw.substring(prefix.length)
        return id.takeIf(uuid::matches)?.lowercase()
    }
}
/** Unique only within one activity; contains no account, token, or server information. */
internal data class PublicItemDelivery(val sequence:Long,val id:String)
