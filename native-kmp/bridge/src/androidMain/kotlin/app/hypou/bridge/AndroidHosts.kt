package app.hypou.bridge
import app.hypou.account.AndroidSessionVault
import app.hypou.comms.AndroidChatTextJournal
import android.content.Context
import io.ktor.client.engine.okhttp.OkHttp

/** Only explicit opt-in staging bootstrap can mint this account/SDK configuration pair. */
class AndroidFcmHost internal constructor(val installation:InstalledHost,internal val identity:AndroidFcmStaging)

object AndroidHosts {
    private val listingVideoCredentials=AndroidListingVideoCredentialVaults()
    private val textJournals=mutableMapOf<String,AndroidChatTextJournal>()
    private fun journal(app:Context,partition:String):AndroidChatTextJournal = synchronized(textJournals){
        textJournals.getOrPut(partition){val vault=AndroidSessionVault(app,partition,"chat-text");AndroidChatTextJournal(vault::load,vault::store)}
    }
    fun open(context: Context,host:String,key:String,observeListingVideoCredential:Boolean=false):InstalledHost =
        openConfigured(context,host,key,null,observeListingVideoCredential)
    /** Explicitly validated staging-only registration gate; never initializes Firebase here. */
    fun openFcmRegistration(context:Context,host:String,key:String,config:AndroidFcmStaging):AndroidFcmHost {
        require(AndroidFcmSession.sdkIncluded)
        return AndroidFcmHost(openConfigured(context,host,key,config,false),config)
    }
    private fun openConfigured(context:Context,host:String,key:String,fcm:AndroidFcmStaging?,observeListingVideoCredential:Boolean):InstalledHost {
        val c=StagingConfig("https://"+host,key)
        require(fcm==null || (fcm.origin==c.origin && context.packageName=="app.hypou.nativepreview"))
        require(host==c.origin.removePrefix("https://") && host.length<=63)
        val app=context.applicationContext
        // Separate environment-scoped Keystore alias/file. Even when registration
        // is disabled a previous registration must remain revocable during logout.
        val partition=java.security.MessageDigest.getInstance("SHA-256")
            .digest(c.origin.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
        val namespace=host.replace('.','_')
        val session=listingVideoCredentials.open(app.noBackupFilesDir.absolutePath+"/hypou-session-"+namespace+".vault",
            AndroidSessionVault(app,namespace),observeListingVideoCredential)
        return InstalledHost.createConfigured(c,OkHttp.create(),session.vault,
            AndroidSessionVault(app,partition,"fcm"),fcm!=null,journal(app,partition),session.revision)
    }
}
