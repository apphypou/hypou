package app.hypou.bridge

import app.hypou.shared.ApiResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Android-only dormant read boundary. No actual host caller is configured.
 * The caller supplies an immutable foreground/route/form lifetime witness, not
 * a token, origin, account, credential source or arbitrary HTTP request. A
 * revived/new route must have a new witness, even for the same owner/item.
 *
 * The observed revision belongs to this InstalledHost. The host must capture
 * it while binding the exact member and must never rearm an old epoch. The
 * callback is local and nonsuspending, on the host actor, and must not acquire
 * an AccountService or SessionGate lock. An already-admitted GET cannot be
 * recalled; a late receipt can be discarded.
 */
suspend fun InstalledHost.readBoundListingVideoMetadata(
    member:HostMember,item:String,expectedEpoch:Any,stillCurrent:()->Boolean,
):ApiResponse? {
    currentCoroutineContext().ensureActive()
    val revisions=androidListingVideoCredentialRevision ?:return null
    val owner=member.userID
    val currentGraph=graph
    if(member.config!==currentGraph.config || !validOwner(item) || item!=item.lowercase())return null
    fun active():Boolean=try {
        revisions.value===expectedEpoch &&
            member.config===currentGraph.config &&
            currentGraph.isCurrentAvatarReadMember(member,owner) &&
            stillCurrent() &&
            revisions.value===expectedEpoch &&
            currentGraph.isCurrentAvatarReadMember(member,owner)
    }catch(e:CancellationException){throw e}
     catch(_:Exception){false}
    if(!active())return null
    val reply=currentGraph.account.readOwnedListingVideoMetadataWithoutRefresh(
        owner,item,expectedEpoch,{revisions.value},::active)
    currentCoroutineContext().ensureActive()
    return reply?.takeIf{active()}
}
