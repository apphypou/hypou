package app.hypou.bridge
import app.hypou.account.AndroidSessionVault
import android.content.Context
import io.ktor.client.engine.okhttp.OkHttp

object AndroidHosts {
    fun open(context: Context,host:String,key:String):InstalledHost {
        val c=StagingConfig("https://"+host,key)
        require(host==c.origin.removePrefix("https://") && host.length<=63)
        return InstalledHost.create(c,OkHttp.create(),AndroidSessionVault(context.applicationContext,host.replace('.','_')))
    }
}
