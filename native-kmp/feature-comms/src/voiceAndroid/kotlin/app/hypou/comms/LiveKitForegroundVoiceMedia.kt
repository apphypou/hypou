package app.hypou.comms

import android.content.Context
import android.content.pm.PackageManager
import android.Manifest
import io.livekit.android.ConnectOptions
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.room.Room
import io.livekit.android.room.participant.ParticipantTrackPermission
import io.livekit.android.room.participant.RemoteParticipant
import io.livekit.android.room.track.RemoteTrackPublication
import io.livekit.android.room.track.Track
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect

/** Compiled only with the explicit, default-off voice SDK build flag. The factory is not wired into
 * the offline or staging UI. No room or SDK object is created until the authorized connect call. */
internal fun liveKitForegroundMedia(context:Context,owner:String,scope:CoroutineScope):ForegroundVoiceMediaFactory =
    ForegroundVoiceMediaFactory { guard,event -> LiveKitForegroundMedia(context.applicationContext,owner,scope,guard,event) }

private class LiveKitForegroundMedia(
    private val context:Context,private val owner:String,private val scope:CoroutineScope,
    private val guard:suspend ()->Unit,private val event:(VoiceRoomEvent)->Unit
):NativeCallMedia {
    private var closed=false
    private var room:Room?=null
    private var connecting:Job?=null
    private var events:Job?=null
    private suspend fun valid() {
        check(!closed && context.checkPermission(Manifest.permission.RECORD_AUDIO,android.os.Process.myPid(),android.os.Process.myUid())==PackageManager.PERMISSION_GRANTED)
        guard()
        check(!closed && context.checkPermission(Manifest.permission.RECORD_AUDIO,android.os.Process.myPid(),android.os.Process.myUid())==PackageManager.PERMISSION_GRANTED)
    }
    override suspend fun connect(ticket:NativeRoomTicket) {
        valid()
        check(room==null && ticket.call.kind==CallKind.AUDIO && ticket.call.participant(owner))
        val peer=if(ticket.call.caller.equals(owner,true))ticket.call.callee else ticket.call.caller
        val r=LiveKit.create(context);room=r;connecting=currentCoroutineContext()[Job]
        fun correct(p:RemoteParticipant)=p.identity?.value?.equals(peer,true)==true
        fun remoteTracks(p:RemoteParticipant){
            check(correct(p))
            p.trackPublications.values.filterIsInstance<RemoteTrackPublication>().forEach{
                if(it.kind==Track.Kind.AUDIO && it.source==Track.Source.MICROPHONE)it.setSubscribed(true)
            }
        }
        fun peerPresent(p:RemoteParticipant){
            remoteTracks(p)
            event(VoiceRoomEvent.Peer(peer))
        }
        try {
            valid()
            // No automatic capture, camera publication or subscription to arbitrary participants.
            r.connect(ticket.endpoint,ticket.token,ConnectOptions(autoSubscribe=false,audio=false,video=false))
            valid()
            check(r.name==ticket.roomName && r.localParticipant.identity?.value?.equals(owner,true)==true)
            check(r.remoteParticipants.values.all(::correct))
            r.localParticipant.setTrackSubscriptionPermissions(false,listOf(ParticipantTrackPermission(
                participantIdentity=peer,allTracksAllowed=true)))
            events=scope.launch(start=CoroutineStart.UNDISPATCHED) {
                try {
                    r.events.events.collect { signal ->
                        valid()
                        when(signal){
                            is RoomEvent.ParticipantConnected -> peerPresent(signal.participant)
                            is RoomEvent.ParticipantDisconnected -> if(correct(signal.participant))event(VoiceRoomEvent.Disconnected)
                            is RoomEvent.TrackPublished -> {
                                val member=signal.participant as? RemoteParticipant
                                if(member!=null)remoteTracks(member)
                            }
                            is RoomEvent.Reconnecting -> event(VoiceRoomEvent.Reconnecting)
                            is RoomEvent.Reconnected -> {
                                check(r.remoteParticipants.values.all(::correct))
                                r.remoteParticipants.values.forEach(::peerPresent)
                            }
                            is RoomEvent.Disconnected,is RoomEvent.FailedToConnect -> event(VoiceRoomEvent.Disconnected)
                            else -> Unit
                        }
                    }
                }catch(e:CancellationException){if(!closed){event(VoiceRoomEvent.Disconnected);disconnect()};throw e}
                catch(_:Exception){event(VoiceRoomEvent.Disconnected);disconnect()}
            }
            r.remoteParticipants.values.forEach(::peerPresent)
            valid()
            check(r.localParticipant.setMicrophoneEnabled(true))
            valid()
        }catch(e:Throwable){
            disconnect()
            throw e
        }finally{
            connecting=null
            if(closed){room=null;r.release()}
        }
    }
    override fun disconnect(){
        if(closed)return
        closed=true
        events?.cancel();events=null
        val active=connecting
        active?.cancel()
        val r=room
        r?.disconnect()
        if(active==null){room=null;r?.release()}
        // If SDK connect is suspended, its finally releases the same room after cancellation.
    }
}
