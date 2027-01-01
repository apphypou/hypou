package app.hypou.comms

import android.net.Uri
import android.os.Looper
import androidx.activity.result.ActivityResultCallback
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContract
import java.util.UUID
import kotlinx.coroutines.CancellationException

/** One explicit Gallery result, never a reusable result Boolean/key. No
 * persistable URI permission, provider read or Activity is launched merely
 * by constructing either adapter. Current tests inject a fake registry. */
internal interface ChatGalleryLaunchRegistration {
    fun launch(mimeTypes:Array<String>)
    fun unregister()
}
internal fun interface ChatGalleryLaunchPort {
    fun register(key:String,callback:(Uri?)->Unit):ChatGalleryLaunchRegistration
}
internal class AndroidChatGalleryRegistryPort(private val registry:ActivityResultRegistry,
    private val contract:ActivityResultContract<Array<String>,Uri?> = ActivityResultContracts.OpenDocument()):ChatGalleryLaunchPort {
    override fun register(key:String,callback:(Uri?)->Unit):ChatGalleryLaunchRegistration {
        val launcher=registry.register(key,contract,ActivityResultCallback<Uri?>{callback(it)})
        return object:ChatGalleryLaunchRegistration {
            override fun launch(mimeTypes:Array<String>)=launcher.launch(mimeTypes)
            override fun unregister()=launcher.unregister()
        }
    }
}

/** Main-thread exact external Gallery exchange. Logical retirement or
 * unregistering a listener is NOT proof that a dispatched Activity returned.
 * When launch may have occurred, retain the original registration and claim
 * until its exact result callback (including null/cancel). A retired callback
 * may complete only that old cleanup; it cannot hand off its URI. */
internal class ChatGallerySelectionExchange(
    private val port:ChatGalleryLaunchPort,
    private val current:()->Boolean,
    private val result:(Uri?)->Unit,
    private val retiredResult:()->Unit
) {
    private var registration:ChatGalleryLaunchRegistration?=null
    private var registrationAttempted=false
    private var registrationKnown=false
    private var launchMayHaveOccurred=false
    private var resultObserved=false
    private var premature=false
    private var retired=false
    private fun main(){check(Looper.myLooper()===Looper.getMainLooper())}
    private fun live():Boolean {
        if(retired)return false
        val valid=try{current()}catch(e:CancellationException){retired=true;throw e}
            catch(_:Exception){false}
        if(!valid)retired=true
        return valid
    }

    suspend fun begin(choice:ChatAttachmentChoice?=null):Boolean {
        main()
        if(registrationAttempted || !live())return false
        registrationAttempted=true
        try{
            val exact=port.register("hypou-gallery-v2-"+UUID.randomUUID()){value->receive(value)}
            registration=exact;registrationKnown=true
            if(premature || !live())return false
            // A throwing launch does not prove no Activity was dispatched.
            launchMayHaveOccurred=true
            exact.launch(if(choice==null)arrayOf("image/*","video/*","audio/*") else arrayOf(choice.mimePrefix+"*"))
            return true
        }catch(e:CancellationException){throw e}
        catch(_:Exception){return false}
    }
    private fun receive(value:Uri?){
        main()
        if(!registrationKnown || !launchMayHaveOccurred){premature=true;return}
        if(resultObserved)return
        resultObserved=true
        val accept:Boolean=try{live()}catch(e:CancellationException){retireAndRethrow(e)}
        // Exact old registration/arbiter callback. URI is deliberately ignored
        // when the form predicate is false/unknown; no persistable grant/read.
        if(!accept){retiredResult();return}
        try{result(value?.takeIf{it.scheme=="content"})}
        catch(e:CancellationException){retireAndRethrow(e)}
        catch(_:Exception){retired=true;retiredResult()}
    }
    private fun retireAndRethrow(error:CancellationException):Nothing {
        retired=true
        // Preserve the original cancellation regardless of exact cleanup result.
        // A failed cleanup retains its claim; no permission is inferred.
        try{retiredResult()}catch(_:Exception){}
        throw error
    }
    /** True is exact cleanup evidence; false must hold the process claim.
     * The caller must retain this exchange until a late result retries cleanup.
     * On registration throw before a handle returns, uncertainty is sticky. */
    fun cleanup():Boolean {
        main();retired=true
        if(!registrationAttempted)return true
        if(!registrationKnown || launchMayHaveOccurred && !resultObserved)return false
        val exact=registration ?:return true
        return try{exact.unregister();registration=null;true}
        catch(e:CancellationException){throw e}
        catch(_:Exception){false}
    }
}
