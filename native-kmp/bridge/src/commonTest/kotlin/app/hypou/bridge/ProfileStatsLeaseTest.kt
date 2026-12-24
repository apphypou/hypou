package app.hypou.bridge
import app.hypou.account.ProfileStatsReader
import app.hypou.shared.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*
class ProfileStatsLeaseTest {
    @Test fun accountChangeRejectsInFlightStats()=runTest{
        val a="aaaaaaaa-0000-0000-0000-000000000001";val b="bbbbbbbb-0000-0000-0000-000000000002"
        val gate=SessionGate();val lease=assertNotNull(gate.bindVerified(a))
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>();var calls=0
        val reader=ProfileStatsReader(a,gate.guardTransport(lease,ApiTransport{calls++;entered.complete(Unit);release.await();ApiResponse(200,"",2)}))
        val pending=async{runCatching{reader.load(a)}};entered.await();gate.bindVerified(b);release.complete(Unit)
        assertIs<InactiveSession>(pending.await().exceptionOrNull());assertEquals(1,calls)
    }
}
