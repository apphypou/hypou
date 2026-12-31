package app.hypou.comms

/**
 * Platform-independent cleanup ledger. Before a voice operation registers its launch callback,
 * allocates a private file, or starts a recorder, it must reserve the corresponding obligation
 * with its exact operation-local cleanup closure. A closure must distinguish not-acquired,
 * successfully cleaned, and unknown; never report unknown as true. Bind the permit and
 * exact recorder instance in every recorder callback, and a UNIQUE registry key per permission
 * request. Old callbacks may not touch any mutable global/current handle (even to cancel it).
 */
internal class VoiceCaptureCleanupLedger {
    internal enum class Resource { PERMISSION_REGISTRATION, RECORDER, METADATA_RETRIEVER, MEDIA_EXTRACTOR, TEMPORARY_FILE }
    private val pending = linkedMapOf<Resource, () -> Boolean>()
    private var sealed = false
    private var cleaning = false

    /** Expected to be serialized on the platform's owning thread. */
    internal fun beforeAcquire(resource: Resource, cleanup: () -> Boolean) {
        check(!sealed && !pending.containsKey(resource))
        pending[resource] = cleanup
    }
    /** Order matters: don't remove a file while the old recorder or parser still has it open. */
    internal fun clean(): Boolean {
        if (cleaning) return false
        sealed = true
        cleaning = true
        try {
            var cancellation: java.util.concurrent.CancellationException? = null
            for (resource in Resource.entries) {
                if (resource == Resource.TEMPORARY_FILE && (Resource.RECORDER in pending || Resource.METADATA_RETRIEVER in pending || Resource.MEDIA_EXTRACTOR in pending)) continue
                val release = pending[resource] ?: continue
                // An unregister failure must not leave the microphone running merely
                // because this is the first resource in the list.
                val confirmed = try { release() }
                catch (e: java.util.concurrent.CancellationException) { cancellation = e; false }
                catch (_: Exception) { false }
                if (confirmed) pending.remove(resource)
            }
            cancellation?.let { throw it }
            return pending.isEmpty()
        } finally {
            cleaning = false
        }
    }
}
