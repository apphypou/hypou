package app.hypou.bridge

import app.hypou.account.AccountVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Local Android-only credential-generation witness, no credential data.
 * The exact underlying vault remains authoritative. A fresh identity is published
 * only after a successful store; null is published BEFORE every attempted write.
 * All observing instance writers to the same vault slot share this lock.
 */
internal class AndroidListingVideoCredentialVaults {
    internal class Slot {
        private val epochs=MutableStateFlow<Any?>(Any())
        val revision:StateFlow<Any?> = epochs
        private var blocked=false
        @Synchronized fun renewOnObservedOpen(){
            if(!blocked && epochs.value!=null)epochs.value=Any()
        }
        @Synchronized fun blockUnobservedOpen(){
            blocked=true;epochs.value=null
        }
        @Synchronized fun store(vault:AccountVault,session:String?){
            epochs.value=null
            vault.store(session) // exception propagates, epoch remains null
            if(!blocked)epochs.value=Any()
        }
    }
    data class Opened(val vault:AccountVault,val revision:StateFlow<Any?>?)
    private val slots=mutableMapOf<String,Slot>()
    /** Identity is exact Android vault file namespace plus app private root.
     * A non-observing host in same scope means observed writes cannot be proven.
     * Block that slot for process life, without wrapping the ordinary vault.
     */
    @Synchronized fun open(scope:String,vault:AccountVault,observe:Boolean):Opened {
        val slot=slots[scope] ?: if(slots.size<64)Slot().also{slots[scope]=it}
            else return Opened(vault,null)
        if(!observe){slot.blockUnobservedOpen();return Opened(vault,null)}
        slot.renewOnObservedOpen()
        val wrapped=object:AccountVault{
            override fun load():String?=vault.load()
            override fun store(session:String?)=slot.store(vault,session)
        }
        return Opened(wrapped,slot.revision)
    }
}
