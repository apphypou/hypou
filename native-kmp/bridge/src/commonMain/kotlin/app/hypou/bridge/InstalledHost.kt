package app.hypou.bridge

import app.hypou.account.*
import app.hypou.market.*
import app.hypou.comms.ChatTextRecoveryJournal
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Narrow entry point for SwiftUI and Compose. No host code accepts an access token from UI fields.
 * Explicitly created with the native secure vault and the validated operator-provided public key.
 * Notifications are not registered by this preview; do not claim a device push token exists.
 */
class InstalledHost internal constructor(val graph:HostGraph,private val engine:HttpClientEngine,val chatTextRecovery:ChatTextRecoveryJournal?=null,
    val androidListingVideoCredentialRevision:StateFlow<Any?>?=null) {
    fun market(member:HostMember):MarketConnectionFactory {
        require(graph.config === member.config) { "Ambiente incompatível" }
        return MarketConnectionFactory { journal,vault ->
            MarketConnection(member.userID,member.config.origin,member.config.publishableKey,
                member.scopedTokens(),engine,journal,vault)
        }
    }
    @Throws(Exception::class)
    suspend fun close() { try { graph.close() } finally { engine.close() } }
    companion object {
        @OptIn(ExperimentalTime::class)
        internal fun create(config: StagingConfig,engine: HttpClientEngine,vault: AccountVault):InstalledHost =
            createConfigured(config,engine,vault,null,false)
        @OptIn(ExperimentalTime::class)
        internal fun createConfigured(config:StagingConfig,engine:HttpClientEngine,vault:AccountVault,
                                      androidPushJournal:AccountVault?,allowAndroidRegistration:Boolean,chatTextRecovery:ChatTextRecoveryJournal?=null,
                                      androidListingVideoCredentialRevision:StateFlow<Any?>?=null):InstalledHost {
            val lifecycle=object:AccountLifecycle {
                override fun nowEpochSeconds()=Clock.System.now().epochSeconds
                override suspend fun clearPrivateData(previousUserId:String?) { chatTextRecovery?.retireAll() } // graph retires the member before clearing local data
                override suspend fun devicePushToken():String?=null
                override suspend fun forgetDevicePushToken()=Unit
            }
            return try { InstalledHost(HostGraph.createConfigured(config,engine,vault,lifecycle,androidPushJournal,allowAndroidRegistration) { svc ->
                CredentialSource { owner -> svc.tokenFor(owner) }
            },engine,chatTextRecovery,androidListingVideoCredentialRevision) } catch(e:Exception) { engine.close(); throw e }
        }
    }
}
