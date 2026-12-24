package app.hypou.bridge
import app.hypou.shared.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class NavigationBadgeLeaseTest {
    private val owner="aaaaaaaa-0000-0000-0000-000000000001"
    private val other="bbbbbbbb-0000-0000-0000-000000000002"
    @Test fun guestAndWrongOwnerCannotReachCountTransport()=runTest{
        val chat=navigationUnreadCountRequest()
        val foreign=ApiRequest("HEAD",listOf("rest","v1","matches"),mapOf("select" to "id","or" to "(user_a_id.eq.$other,user_b_id.eq.$other)"),headers=mapOf("Prefer" to "count=exact"))
        assertFalse(PublicExplorePolicy.permits(chat));assertFalse(PublicExplorePolicy.permits(chat.copy(authenticated=false)))
        assertFalse(PublicExplorePolicy.permits(foreign));assertFalse(PublicExplorePolicy.permits(foreign.copy(authenticated=false)))
        val gate=SessionGate();val lease=assertNotNull(gate.bindVerified(owner))
        val transport=gate.guardTransport(lease,ApiTransport{error("Must not reach transport")})
        assertFailsWith<IllegalArgumentException>{transport.execute(foreign)}
        assertFailsWith<IllegalArgumentException>{transport.execute(chat.copy(authenticated=false))}
        assertFailsWith<IllegalArgumentException>{NavigationBadgeReader(owner,transport).unreadMessages(other)}
    }
    @Test fun staleChatAndHeadAfterAtoBtoACannotReturnPrivateCounts()=runTest{
        for(chat in listOf(true,false)) {
            val gate=SessionGate();val lease=assertNotNull(gate.bindVerified(owner))
            val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>();var calls=0
            val api=gate.guardTransport(lease,ApiTransport{calls++;entered.complete(Unit);release.await();if(chat)ApiResponse(200,"44") else ApiResponse(200,"",44)})
            val reader=NavigationBadgeReader(owner,api)
            val pending=async{runCatching{if(chat)reader.unreadMessages(owner) else reader.pendingTrades(owner)}}
            entered.await();gate.bindVerified(other);gate.bindVerified(owner);release.complete(Unit)
            assertIs<InactiveSession>(pending.await().exceptionOrNull());assertEquals(1,calls)
            assertFailsWith<InactiveSession>{reader.unreadMessages(owner)};assertEquals(1,calls)
        }
    }
}
