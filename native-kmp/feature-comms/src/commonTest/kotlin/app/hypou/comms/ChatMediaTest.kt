package app.hypou.comms
import kotlin.test.*
class ChatMediaTest {
    val f=CommsFixture();val id="00000000-0000-4000-8000-000000000042";val rules=ChatMediaRules()
    fun file(type:String)=rules.select(f.thread,f.account,id,type,500)!!
    fun ack(b:SelectedChatFile)=CommsMessage(id,b.thread,b.owner,"2026-01-01T00:00:00Z","",b.kind,false,if(b.usesRpcRequestId)b.id else null,b.reference)
    @Test fun capsAndMimes(){assertNull(rules.select(f.thread,f.account,id,"image/heic",200));assertNull(rules.select(f.thread,f.account,id,"video/mp4",52428801));assertNull(rules.select(f.thread,f.account,id,"image/jpeg",0));assertNotNull(rules.select(f.thread,f.account,id,"video/mp4",52428800))}
    @Test fun signedObjectsMustBelongToMessageSenderAndThread(){val b=file("image/jpeg");assertEquals(b.path,rules.ownedObject(b.reference,b.thread,b.owner));assertNull(rules.ownedObject(b.reference,id,b.owner));assertNull(rules.ownedObject(b.reference+"?x",b.thread,b.owner));assertNull(rules.ownedObject("https://bad.invalid/"+b.path,b.thread,b.owner))}
    @Test fun unknownPhotoReceiptNeverCreatesDuplicate(){val b=file("image/jpeg");val a=ChatMediaAttempt(b);assertFalse(a.beginWrite());assertTrue(a.startUpload());a.uploadConfirmed();assertTrue(a.beginWrite());assertFalse(a.beginWrite());assertFalse(a.confirm(ack(b).copy(sender=id)));assertTrue(a.confirm(ack(b)));assertFalse(a.beginWrite())}
    @Test fun audioRetryIsIdenticalAndRequiresServerRequestID(){val b=file("audio/mp4");val a=ChatMediaAttempt(b);a.startUpload();a.uploadConfirmed();a.beginWrite();assertTrue(a.beginWrite());assertFalse(a.confirm(ack(b).copy(request=null)));assertTrue(a.confirm(ack(b)))}
    @Test fun deleteOnlyOwnVisibleNonSystemMessages(){val b=file("image/jpeg");assertTrue(rules.canDelete(ack(b),b.owner));assertFalse(rules.canDelete(ack(b),id));assertFalse(rules.canDelete(ack(b).copy(deleted=true),b.owner));assertFalse(rules.canDelete(ack(b).copy(kind="system"),b.owner))}

    @Test fun pendingDiscardNeverAllowsAnotherWriteEvenIfItsReplyIsLost(){
        val b=file("audio/mp4");val a=ChatMediaAttempt(b)
        assertFalse(a.beginDiscard());a.startUpload();a.uploadConfirmed();assertTrue(a.beginWrite())
        assertTrue(a.beginDiscard());assertTrue(a.beginDiscard());assertFalse(a.beginExplicitAudioRetry());assertFalse(a.beginWrite())
        assertTrue(a.confirm(ack(b)));assertFalse(a.beginDiscard())
    }
    @Test fun photoCannotRetryOrDiscardAndUnsupportedAudioCannotRequestCleanup(){
        for(t in listOf("image/jpeg","video/mp4","audio/mpeg")){
          val a=ChatMediaAttempt(file(t));a.startUpload();a.uploadConfirmed();a.beginWrite()
          assertFalse(a.beginDiscard());assertEquals(t=="audio/mpeg",a.beginExplicitAudioRetry())
        }
    }
    @Test fun staleReceiptLeavesAttemptVerifiableUponReturningWithoutAnotherSend(){
        for (mime in listOf("audio/mp4","image/jpeg")) {
            val b=file(mime); val a=ChatMediaAttempt(b);a.startUpload();a.uploadConfirmed();assertTrue(a.beginWrite())
            val receipt=ack(b)
            // A reply started on a previous appearance (even the same thread) or attempt is not
            // the current UI's acknowledgement. Leave the pending object available for a fresh GET.
            assertFalse(a.confirmVisibleReceipt(receipt,false));assertEquals(MediaStage.AWAITING_RECEIPT,a.stage)
            assertFalse(a.confirmVisibleReceipt(receipt.copy(sender=id),true));assertEquals(MediaStage.AWAITING_RECEIPT,a.stage)
            assertTrue(a.confirmVisibleReceipt(receipt,true));assertEquals(MediaStage.DELIVERED,a.stage)
            assertFalse(a.beginWrite())
        }
    }
}
