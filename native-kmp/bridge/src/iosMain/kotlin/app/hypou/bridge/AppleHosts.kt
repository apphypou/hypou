package app.hypou.bridge
import app.hypou.account.AccountVault
import io.ktor.client.engine.darwin.Darwin

object AppleHosts {
    @Throws(Exception::class)
    fun open(host:String,key:String,vault:AccountVault):InstalledHost {
        val c=StagingConfig("https://"+host,key)
        require(host==c.origin.removePrefix("https://") && host.length<=63)
        return InstalledHost.create(c,Darwin.create(),vault)
    }
}
