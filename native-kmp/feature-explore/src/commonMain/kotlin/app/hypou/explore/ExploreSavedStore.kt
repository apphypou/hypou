package app.hypou.explore

/** Bound to one authenticated host lease. No user identifier can be supplied by the UI. */
interface ExploreSavedPort {
    val supportsSaved:Boolean
    fun savedIds(ok:(Set<String>)->Unit,fail:()->Unit)
    fun savedCatalog(ok:(List<ExploreAd>)->Unit,fail:()->Unit)
    fun setSaved(id:String,wanted:Boolean,ok:()->Unit,fail:()->Unit)
}
data class ExploreSavedState(val enabled:Boolean=false,val phase:ExplorePhase=ExplorePhase.IDLE,
    val ids:Set<String> = emptySet(),val busyId:String?=null,val catalogPhase:ExplorePhase=ExplorePhase.IDLE,
    val catalog:List<ExploreAd> = emptyList(),val message:String="")
class ExploreSavedStore internal constructor(private val port:ExploreSavedPort?) {
    private val enabled=port?.supportsSaved==true
    var state=ExploreSavedState(enabled);private set
    private var observe:((ExploreSavedState)->Unit)?=null
    private var readVersion=0L;private var catalogVersion=0L;private var writeVersion=0L
    private var ended=false;private var revoked=false;private var wantsCatalog=false
    fun attach(observer:(ExploreSavedState)->Unit){if(!ended)observe=observer;observer(state)}
    fun detach(){observe=null}
    private fun put(next:ExploreSavedState){state=next;observe?.invoke(next)}
    internal fun reset(terminal:Boolean=false){
        ++readVersion;++catalogVersion;++writeVersion;revoked=true;ended=ended||terminal;wantsCatalog=false
        put(ExploreSavedState());if(ended)observe=null
    }
    internal fun allowAfterRead(){if(revoked&&!ended&&enabled){revoked=false;put(ExploreSavedState(true));refresh()}}
    fun refresh(){
        if(ended||revoked||!enabled||state.busyId!=null)return
        val token=++readVersion;++catalogVersion;put(state.copy(phase=ExplorePhase.LOADING))
        port!!.savedIds({ids->if(token==readVersion){++readVersion
            put(state.copy(phase=ExplorePhase.READY,ids=ids,message="",catalog=state.catalog.filter{it.id in ids}))
            if(wantsCatalog)loadCatalog()
        }},{if(token==readVersion){++readVersion;put(state.copy(phase=ExplorePhase.FAILED,message="Não foi possível atualizar os itens salvos."))}})
    }
    fun openCatalog(){
        if(!enabled||ended||revoked)return
        wantsCatalog=true;++catalogVersion
        put(state.copy(catalog=emptyList(),catalogPhase=ExplorePhase.LOADING))
        // Another phone/session may change membership while this feed is open. Re-read every visit.
        // If a local write is still in flight, its completion schedules this refresh once.
        refresh()
    }
    fun closeCatalog(){wantsCatalog=false;++catalogVersion;put(state.copy(catalogPhase=ExplorePhase.IDLE,catalog=emptyList()))}
    private fun loadCatalog(){
        if(!wantsCatalog||ended||revoked||state.busyId!=null)return
        val token=++catalogVersion;put(state.copy(catalogPhase=ExplorePhase.LOADING))
        port!!.savedCatalog({rows->if(token==catalogVersion){++catalogVersion
            // The catalog query is itself an owner-scoped membership read. If another session saved
            // between the ID read and this later query, the newer visible row must not be discarded.
            val visible=rows.distinctBy{it.id}
            put(state.copy(catalogPhase=ExplorePhase.READY,catalog=visible,ids=state.ids+visible.map{it.id}))
        }},{if(token==catalogVersion){++catalogVersion;put(state.copy(catalogPhase=ExplorePhase.FAILED,catalog=emptyList()))}})
    }
    /** Single in-flight mutation for an identity. Unknown state retries a READ only; never toggle blindly. */
    internal fun toggle(id:String){
        if(ended||revoked||!enabled||state.busyId!=null)return
        if(state.phase!=ExplorePhase.READY){if(state.phase!=ExplorePhase.LOADING)refresh();return}
        val token=++writeVersion;val wanted=id !in state.ids
        ++readVersion;++catalogVersion;put(state.copy(busyId=id,message=""))
        port!!.setSaved(id,wanted,{
            if(token==writeVersion){++writeVersion
                put(state.copy(busyId=null,ids=if(wanted)state.ids+id else state.ids-id,catalog=if(wanted)state.catalog else state.catalog.filterNot{it.id==id}))
                refresh()
            }
        },{
            if(token==writeVersion){++writeVersion
                put(state.copy(busyId=null,phase=ExplorePhase.FAILED,message="Não foi possível confirmar a alteração. Atualize os salvos."))
            }
        })
    }
}
