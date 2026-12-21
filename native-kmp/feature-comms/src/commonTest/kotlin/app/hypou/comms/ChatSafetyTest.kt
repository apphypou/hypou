package app.hypou.comms
import kotlin.test.*
class ChatSafetyTest {
    private val me="00000000-0000-4000-8000-000000000001";private val other="00000000-0000-4000-8000-000000000003"
    private val t="00000000-0000-4000-8000-000000000005"
    @Test fun resolvesParticipantInEitherDirection(){val r=ChatSafetyRules();assertEquals(other,r.target(me,me,other));assertEquals(other,r.target(me,other,me))}
    @Test fun neverTargetsSelfOrForeignMatch(){val r=ChatSafetyRules();assertNull(r.target(me,t,other));assertNull(r.target(me,me,me));assertNull(r.target(me,"../another",me))}
    @Test fun receiptsMustMatchDescriptionAndReason(){val r=ChatSafetyRules();assertTrue(r.sameReport("Golpe",null,"Golpe",""));assertFalse(r.sameReport("Golpe","A","Golpe","B"));assertFalse(r.sameReport("Golpe","A","Assédio","A"));assertFalse(r.validReason("x"))}
    @Test fun archiveTabInvalidatesOutstandingPage(){val s=CommsSession(me);val old=s.inboxPage(false)!!;assertTrue(s.showArchive(true));assertFalse(s.inboxResult(old,listOf(CommsThread(t,"wrong","now",0))));assertTrue(s.inboxResult(s.inboxPage(false)!!,emptyList()));s.open(t);assertFalse(s.showArchive(false))}
}
