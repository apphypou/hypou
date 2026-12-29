package app.hypou.explore

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Issued only by the current Profile catalog read adapter; the host checks
 * owner object identity, route generation, canonical UUID and current route
 * before using the existing independent, fresh Explore detail lookup. */
class ProfileSavedListingReceipt internal constructor(val owner:String,val route:Long,val itemID:String)
class ProfileSavedCatalogEntry internal constructor(val ad:ExploreAd,val receipt:ProfileSavedListingReceipt)

/** No observer attachment to ExploreSavedStore, no favorites mutation. The
 * host supplies the exact HostMember.profileSavedCatalog(owner) suspend read. */
class ProfileSavedCatalogReader(private val owner:String,private val route:Long,
    private val read:suspend ()->List<ExploreAd>){
    init{require(profileSavedUUID.matches(owner) && route>=0)}
    suspend fun rows(stillCurrent:()->Boolean):List<ProfileSavedCatalogEntry>{
        verify(stillCurrent)
        val rows=read().toList()
        verify(stillCurrent)
        require(rows.all{profileSavedUUID.matches(it.id)} && rows.distinctBy{it.id}.size==rows.size)
        return rows.map{ProfileSavedCatalogEntry(it,ProfileSavedListingReceipt(owner,route,it.id))}
    }
    private suspend fun verify(current:()->Boolean){
        currentCoroutineContext().ensureActive()
        if(!current())throw CancellationException("Profile saved route retired.")
    }
}
private val profileSavedUUID=Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

/** Full Profile subpage. No underlying discovery feed, remove action, guest
 * lookup or persistent owner/catalog state. A retry is another read only. */
@Composable fun ProfileSavedCatalogScreen(reader:ProfileSavedCatalogReader,stillCurrent:()->Boolean,
    onOpen:(ProfileSavedListingReceipt)->Unit,onBack:()->Unit){
    key(reader){
        var phase by remember{mutableStateOf(ExplorePhase.IDLE)}
        var rows by remember{mutableStateOf(emptyList<ProfileSavedCatalogEntry>())}
        var revision by remember{mutableStateOf(0)}
        val current by rememberUpdatedState(stillCurrent)
        LaunchedEffect(reader,revision){
            if(!current())return@LaunchedEffect
            phase=ExplorePhase.LOADING;rows=emptyList()
            try{
                val confirmed=reader.rows{current()}
                currentCoroutineContext().ensureActive()
                if(current()){rows=confirmed;phase=ExplorePhase.READY}
            }catch(_:TimeoutCancellationException){
                // The backend's bounded read may time out while the screen is
                // still current; cancellation of the screen itself never publishes.
                currentCoroutineContext().ensureActive()
                if(current())phase=ExplorePhase.FAILED
            }catch(e:CancellationException){throw e}
            catch(_:Exception){
                currentCoroutineContext().ensureActive()
                if(current())phase=ExplorePhase.FAILED
            }
        }
        fun back(){if(current())onBack()}
        BackHandler{back()}
        // Never present an old owner's rows even during the frame in which
        // the host retires this surface but disposal has not run yet.
        val visible=current()
        val displayPhase=if(visible)phase else ExplorePhase.IDLE
        SavedCatalogContent(
            saved=ExploreSavedState(enabled=true,phase=displayPhase,catalogPhase=displayPhase,
                catalog=if(visible)rows.map{it.ad} else emptyList()),
            close=::back,retry={if(current() && phase==ExplorePhase.FAILED){phase=ExplorePhase.LOADING;revision++}},
            open={id->if(current() && phase==ExplorePhase.READY){
                rows.singleOrNull{it.ad.id==id}?.let{onOpen(it.receipt)}
            }},
            toggle=null,closeLabel="Voltar ao perfil",tagPrefix="profile.saved")
    }
}
