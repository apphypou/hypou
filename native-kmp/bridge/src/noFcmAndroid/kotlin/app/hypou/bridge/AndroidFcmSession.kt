package app.hypou.bridge

import android.content.Context

/** Default preview has no Firebase SDK, no registration controller and no provider init. */
@Suppress("UNUSED_PARAMETER")
object AndroidFcmSession {
    const val sdkIncluded=false
    fun open(context:Context,host:AndroidFcmHost,member:HostMember,
             foreground:()->Boolean):AndroidFcmRegistration?=null
}
