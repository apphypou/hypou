package app.hypou.bridge
import app.hypou.account.AndroidSessionVault
import android.content.Context
import io.ktor.client.engine.okhttp.OkHttp

object AndroidHosts {
    fun open(context: Context,host:String,key:String):InstalledHost {
        val c=StagingConfig("https://"+host,key)
        require(host==c.origin.removePrefix("https://") && host.length<=63)
        val app=context.applicationContext
        // Separate environment-scoped Keystore alias/file. Even when registration
        // is disabled a previous registration must remain revocable during logout.
        val partition=java.security.MessageDigest.getInstance("SHA-256")
            .digest(c.origin.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
        return InstalledHost.createConfigured(c,OkHttp.create(),AndroidSessionVault(app,host.replace('.','_')),
            AndroidSessionVault(app,partition,"fcm"),false)
    }
}
