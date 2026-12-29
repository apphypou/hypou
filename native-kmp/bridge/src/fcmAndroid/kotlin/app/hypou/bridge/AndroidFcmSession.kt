package app.hypou.bridge

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import android.os.Build
import android.os.Process
import android.content.pm.PackageManager
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import java.util.concurrent.Executor

/** Optional SDK compiled only in registration-only staging builds. No initialization is done
 * when this factory is created or when an unapproved lifecycle event arrives. */
object AndroidFcmSession {
    const val sdkIncluded=true
    fun open(context:Context,host:AndroidFcmHost,member:HostMember,
             foreground:()->Boolean):AndroidFcmRegistration? {
        val app=context.applicationContext
        val config=host.identity
        if(app.packageName!="app.hypou.nativepreview" || member.config.origin!=config.origin ||
            host.installation.graph.config !== member.config)return null
        val account=host.installation.graph.account
        val owner=member.userID
        return AndroidFcmRegistration(owner,foreground,{
            (Build.VERSION.SDK_INT<33 || app.checkPermission("android.permission.POST_NOTIFICATIONS",
                Process.myPid(),Process.myUid())==PackageManager.PERMISSION_GRANTED) &&
                NotificationManagerCompat.from(app).areNotificationsEnabled()
        },{member.requireCallMember(owner)},RegistrationOnlyFirebase(app,config),
            object:PushRegistrationPort{
                override suspend fun register(owner:String,token:String)=account.registerAndroidPush(owner,token)
                override suspend fun revoke(owner:String)=account.disableAndroidPush(owner)
            })
    }
}
/** The actual legacy FCM token API is still implemented in the pinned SDK. The app intentionally
 * lacks the delivery receiver/service and delegation is disabled before requesting any token.
 * No FID substitution, topic subscription, send, recipient inference or notification tap support. */
private class RegistrationOnlyFirebase(private val app:Context,private val config:AndroidFcmStaging):FcmTokenPort {
    private suspend fun messaging(requireCurrent:suspend ()->Unit):FirebaseMessaging {
        requireCurrent()
        check(app.packageName=="app.hypou.nativepreview")
        val options=FirebaseOptions.Builder()
            .setProjectId(config.projectId).setGcmSenderId(config.senderId)
            .setApplicationId(config.applicationId).setApiKey(config.clientApiKey).build()
        val apps=FirebaseApp.getApps(app)
        check(apps.size<=1)
        val instance=apps.singleOrNull() ?: FirebaseApp.initializeApp(app,options)
        check(instance.name==FirebaseApp.DEFAULT_APP_NAME && instance.options.projectId==config.projectId &&
            instance.options.gcmSenderId==config.senderId && instance.options.applicationId==config.applicationId &&
            instance.options.apiKey==config.clientApiKey)
        instance.setDataCollectionDefaultEnabled(false)
        val messaging=FirebaseMessaging.getInstance()
        messaging.isAutoInitEnabled=false
        messaging.setDeliveryMetricsExportToBigQuery(false)
        requireCurrent()
        messaging.setNotificationDelegationEnabled(false).awaitConfirmed()
        requireCurrent()
        check(!messaging.isNotificationDelegationEnabled && !messaging.isAutoInitEnabled)
        return messaging
    }
    @Suppress("DEPRECATION")
    override suspend fun retrieve(requireCurrent:suspend ()->Unit):String {
        val client=messaging(requireCurrent)
        requireCurrent()
        val token=client.token.awaitConfirmed()
        requireCurrent()
        return token
    }
    @Suppress("DEPRECATION")
    override suspend fun delete(requireCurrent:suspend ()->Unit):Boolean {
        // Do not initialize Firebase solely because Disable was tapped on an untouched device.
        // Backend journal cleanup is independently authoritative; provider cleanup can be pending.
        requireCurrent()
        if(FirebaseApp.getApps(app).isEmpty())return false
        val client=messaging(requireCurrent)
        requireCurrent()
        client.deleteToken().awaitConfirmed()
        requireCurrent()
        return true
    }
}
/** Never log provider exceptions. Direct executor observes actual Task settlement independently
 * of Activity/owner lifetime. If listener attachment fails while task is pending, never release the
 * process gate on an unproven result: HOLD until process restart or a real completion callback. */
private suspend fun <T> Task<T>.awaitConfirmed():T=awaitFcmTaskSettlement { settle ->
    fun completed(task:Task<T>) {
        if(task.isSuccessful)settle(Result.success(task.result))
        else settle(Result.failure(IllegalStateException("Registro indisponível.")))
    }
    try { addOnCompleteListener(Executor { it.run() }) { task -> completed(task) } }
    catch(_:Exception) { if(isComplete)completed(this) }
}
