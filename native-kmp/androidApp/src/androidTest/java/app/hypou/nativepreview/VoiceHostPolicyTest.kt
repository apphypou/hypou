package app.hypou.nativepreview

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hypou.shared.ApiResponse
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VoiceHostPolicyTest {
    private val me="00000000-0000-4000-8000-000000000001"
    private val peer="00000000-0000-4000-8000-000000000002"
    private val thread="00000000-0000-4000-8000-000000000003"
    private val call="00000000-0000-4000-8000-000000000004"
    private val api="https://backend.example.invalid"
    private val host="media.example.invalid"
    @Test fun defaultVoiceOffRequiresAllFlagsAndDistinctExplicitMediaHost() {
        assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
        assertFalse(BuildConfig.HYPOU_ANDROID_VOICE_ENABLED)
        assertTrue(BuildConfig.HYPOU_ANDROID_LIVEKIT_HOST.isEmpty())
        assertTrue(VoiceHostPolicy.enabled(true,true,true,true,host,api))
        for(i in 0..3){
            val flags=(0..3).map{it!=i}
            assertFalse(VoiceHostPolicy.enabled(flags[0],flags[1],flags[2],flags[3],host,api))
        }
        for(bad in listOf("","backend.example.invalid","https://media.example.invalid","media.example.invalid:443","1.2.3.4",
            "media.Example.invalid","media.example.invalid/","-media.example.invalid","media..invalid","localhost","user@media.example.invalid"))
            assertFalse(bad,VoiceHostPolicy.enabled(true,true,true,true,bad,api))
    }
    @Test fun incomingRowsOnlyYieldOneExactOwnerThreadAudioRingingHint() {
        val r=VoiceHostPolicy.incomingRequest(me,thread)
        assertEquals("GET",r.method)
        assertEquals(listOf("rest","v1","call_sessions"),r.path)
        assertTrue(r.authenticated);assertNull(r.body);assertTrue(r.headers.isEmpty())
        assertEquals(mapOf("callee_id" to "eq.$me","conversation_id" to "eq.$thread",
            "kind" to "eq.audio","status" to "eq.ringing","select" to "id,conversation_id,caller_id,callee_id,kind,status","limit" to "2"),r.query)
        val json="""{"id":"$call","conversation_id":"$thread","caller_id":"$peer","callee_id":"$me","kind":"audio","status":"ringing"}"""
        fun decode(body:String,status:Int=200)=VoiceHostPolicy.incomingID(me,thread,ApiResponse(status,body))
        assertEquals(call,decode("[$json]"))
        for(rejected in listOf("[]","[$json,$json]","{}", "[{}]", "[$json]ignored",
            "[${json.replace(thread,peer)}]","[${json.replace(me,peer)}]","[${json.replace(peer,me)}]",
            "[${json.replace("audio","video")}]","[${json.replace("ringing","accepted")}]","[${json.replace(call,"not-a-uuid")}]",
            "[${json.dropLast(1)},\"secret\":\"no\"}]")) assertNull(rejected,decode(rejected))
        for(status in listOf(201,204,401,403,500))assertNull(decode("[$json]",status))
        assertTrue(runCatching{VoiceHostPolicy.incomingRequest(me,"other?select=*")}.isFailure)
    }
}
