package app.hypou.comms
import kotlin.test.*
class CommsTest {
    val fixture=CommsFixture(); val engine=CommsSession(fixture.account)
    val id=fixture.thread
    fun uuid(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    fun row(n:Int, time:String="2026-01-01T00:00:00.01Z")=CommsMessage(uuid(n),id,fixture.account,time,"oi","text",false,null)
    fun ready(){engine.open(id);engine.setTerms(true)}
    @Test fun stableRetryAndAcknowledgement(){ready();val p=engine.prepareSend("  oi  ",uuid(70))!!
        assertEquals(p,engine.prepareSend("oi",uuid(71)));assertNull(engine.prepareSend("outra",uuid(72)))
        val sent=row(40).copy(request=p.request);assertFalse(engine.confirm(p,sent.copy(sender=uuid(7))))
        assertFalse(engine.confirm(p,sent.copy(text="outro")));assertTrue(engine.confirm(p,sent));assertNull(engine.retry());assertEquals(1,engine.snapshot().messages.size)}
    @Test fun navigationFenceAndReceiptInWrongThread(){ready();val page=engine.messagePage(false)!!;val p=engine.prepareSend("oi",uuid(30))!!
        engine.open(uuid(3));assertFalse(engine.messageResult(page,listOf(row(4))))
        assertTrue(engine.confirm(p,row(5).copy(request=p.request)));assertTrue(engine.snapshot().messages.isEmpty())}
    @Test fun scopeAndLogoutFence(){ready();val p=engine.prepareSend("oi",uuid(40))!!;val page=engine.messagePage(false)!!
        assertFalse(engine.messageResult(page,listOf(row(4).copy(thread=uuid(99)))))
        engine.logout();assertFalse(engine.confirm(p,row(5).copy(request=p.request)));assertNull(engine.retry());assertNull(engine.inboxPage(false));assertFalse(engine.open(id))}
    @Test fun exactArchiveReceiptEvictsOnlyCurrentInboxRowWithoutRetiringAttempt(){
        val other=uuid(90);val whenAt="2026-01-01T00:00:00Z"
        assertTrue(engine.inboxResult(engine.inboxPage(false)!!,listOf(CommsThread(id,"Pessoa",whenAt,0),CommsThread(other,"Outra",whenAt,0))))
        ready();val pending=assertNotNull(engine.prepareSend("oi",uuid(91)))
        assertFalse(engine.confirmArchiveReceipt(other))
        assertEquals(listOf(id,other),engine.snapshot().threads.map{it.id})
        assertTrue(engine.confirmArchiveReceipt(id))
        assertEquals(listOf(other),engine.snapshot().threads.map{it.id})
        assertEquals(pending,engine.retry())
        engine.back();assertTrue(engine.showArchive(true));assertTrue(engine.open(id))
        assertFalse(engine.confirmArchiveReceipt(id))
        assertEquals(pending,engine.retry())
    }
    @Test fun ambiguousSendSurvivesBackAndRefresh(){ready();val p=engine.prepareSend("oi",uuid(70))!!
        engine.back();engine.open(id);assertEquals(p,engine.retry());engine.foreground();assertNull(engine.retry());engine.setTerms(true);assertEquals(p,engine.retry())
        engine.messageResult(engine.messagePage(false)!!,listOf(row(3).copy(request=p.request)));assertNull(engine.retry())}
    @Test fun rejectsInvalidAndOversizedText(){engine.open(id);assertNull(engine.prepareSend("oi",uuid(2)));engine.setTerms(true)
        assertNull(engine.prepareSend(" \u200B\uFEFF\n",uuid(3)));assertNull(engine.prepareSend("oi","bad"));assertNull(engine.prepareSend("😸".repeat(4001),uuid(3)))
        assertNotNull(engine.prepareSend("😸".repeat(4000),uuid(3)))}
    @Test fun pageUsesTimeAndIdAndHandlesDuplicateRows(){
        ready();val rows=(100 downTo 51).map{row(it)};assertTrue(engine.messageResult(engine.messagePage(false)!!,rows))
        val page=engine.messagePage(true)!!;assertEquals(ChatPageKey(rows.last().stamp,uuid(51)),page.cursor);assertNull(engine.messagePage(true))
        assertTrue(engine.messageResult(page,listOf(row(51),row(50))))
        assertEquals(51,engine.snapshot().messages.size);assertNull(engine.messagePage(true))}
    @Test fun updatesRedactDeletedContentAndOrderMicroseconds(){
        ready();val a=row(3,"2026-01-01T00:00:00.000001+00:00");val b=row(2,"2026-01-01T00:00:00.000002+00:00")
        engine.messageResult(engine.messagePage(false)!!,listOf(b,a));engine.messageResult(engine.messagePage(false)!!,listOf(a.copy(deleted=true)))
        assertEquals(listOf(a.id,b.id),engine.snapshot().messages.map{it.id});assertEquals("Mensagem excluída",engine.snapshot().messages.first().caption())}
    @Test fun lateInboxResponseCannotOverwriteNewRefresh(){val stale=engine.inboxPage(false)!!;val live=engine.inboxPage(false)!!
        val page=(100 downTo 71).map{CommsThread(uuid(it),"Pessoa","2026-01-01T15:37:00Z",1)}
        assertTrue(engine.inboxResult(live,page));assertFalse(engine.inboxResult(stale,emptyList()))
        val older=engine.inboxPage(true)!!;engine.fail(older);assertNotNull(engine.inboxPage(true));assertEquals(30,engine.snapshot().threads.size)}
    @Test fun disconnectedHeadCannotStrandIntermediateHistory(){ready();engine.messageResult(engine.messagePage(false)!!,listOf(row(3)))
        val new=(200 downTo 151).map{row(it)};assertTrue(engine.messageResult(engine.messagePage(false)!!,new))
        assertEquals(50,engine.snapshot().messages.size);assertEquals(uuid(151),engine.messagePage(true)!!.cursor!!.id)}
    @Test fun oldPageCannotResurrectRedactedText(){ready();val new=(200 downTo 151).map{row(it)};engine.messageResult(engine.messagePage(false)!!,new)
        val older=engine.messagePage(true)!!;engine.messageResult(engine.messagePage(false)!!,listOf(row(151).copy(deleted=true)))
        engine.messageResult(older,listOf(row(151),row(150)));assertTrue(engine.snapshot().messages.first{it.id==uuid(151)}.deleted)}
    @Test fun routingRequiresKnownTypeAndUUID(){assertEquals(id,engine.notification("missed_call",id));assertNull(engine.notification("other",id));assertNull(engine.notification("message","https://e.invalid"))}
    @Test fun currentReadDeniedEvictsPrivateRowsButAnOldDenialCannotTouchANewRoute(){
        val inbox=engine.inboxPage(false)!!;engine.inboxResult(inbox,listOf(CommsThread(id,"Anunciante","2026-01-01T00:00:00Z",1)))
        ready();engine.messageResult(engine.messagePage(false)!!,listOf(row(2)));val outgoing=engine.prepareSend("oi",uuid(3))!!
        val stale=engine.messagePage(false)!!;val fresh=engine.messagePage(false)!!
        assertFalse(engine.denyRead(stale));assertEquals(1,engine.snapshot().messages.size)
        assertTrue(engine.denyRead(fresh));val v=engine.snapshot()
        assertTrue(v.threads.isEmpty());assertTrue(v.messages.isEmpty());assertNull(v.pending);assertNull(v.terms);assertEquals(id,v.thread)
        assertFalse(engine.confirm(outgoing,row(5).copy(request=outgoing.request)))
        assertFalse(engine.messageResult(stale,listOf(row(9))))
        engine.open(uuid(90));engine.setTerms(true)
        assertFalse(engine.denyRead(fresh));assertEquals(uuid(90),engine.snapshot().thread);assertEquals(true,engine.snapshot().terms)
    }
    @Test fun temporaryReadFailurePreservesDisplayedRowsAndExplicitRetry(){
        ready();engine.messageResult(engine.messagePage(false)!!,listOf(row(2)));val p=engine.prepareSend("oi",uuid(3))
        val failed=engine.messagePage(false)!!;engine.fail(failed)
        assertEquals(1,engine.snapshot().messages.size);assertEquals(p,engine.retry())
    }
    @Test fun staleHeadNeverResurrectsDeletedTextOrMediaOrUnreadsAReceipt(){
        ready();val sent=row(17).copy(kind="image",text="privado",mediaRef="ref")
        val other=row(18);val receipt="2026-12-01T10:00:02Z"
        fun head(vararg rows:CommsMessage){assertTrue(engine.messageResult(engine.messagePage(false)!!,rows.toList()))}
        head(sent,other);head(sent.copy(deleted=true,readAt=receipt),other.copy(readAt=receipt))
        head(sent,other)
        val state=engine.snapshot().messages.associateBy{it.id}
        val deleted=state.getValue(sent.id);assertTrue(deleted.deleted);assertEquals("",deleted.text);assertNull(deleted.mediaRef)
        assertEquals(receipt,deleted.readAt);assertEquals(receipt,state.getValue(other.id).readAt)
    }
    @Test fun liveInboxRefreshReplacesLoadedWindowWithoutDroppingSecondPageOrArchivedRows(){
        fun tabs(first:Int,count:Int)=List(count){i->CommsThread(uuid(first-i),"Pessoa","2026-01-01T12:00:00Z",1)}
        engine.inboxResult(engine.inboxPage(false)!!,tabs(100,30));engine.inboxResult(engine.inboxPage(true)!!,tabs(70,30))
        val delayed=engine.inboxPage(true)!!;val fresh=engine.inboxPage(false)!!
        val replacement=(tabs(101,60).filter{it.id!=uuid(55)}+tabs(41,1))
        assertTrue(engine.inboxWindow(fresh,replacement,30));assertEquals(60,engine.snapshot().threads.size)
        assertFalse(engine.snapshot().threads.any{it.id==uuid(55)});assertEquals(uuid(41),engine.inboxPage(true)!!.cursor?.id)
        assertFalse(engine.inboxResult(delayed,tabs(40,30)))
        assertTrue(engine.inboxWindow(engine.inboxPage(false)!!,tabs(44,43),13));assertFalse(engine.snapshot().mayLoadThreads)
        assertTrue(engine.inboxWindow(engine.inboxPage(false)!!,emptyList(),0));assertTrue(engine.snapshot().threads.isEmpty())
    }

    @Test fun refreshedSecondPageRedactsMediaWhileKeepingAnchorCursorAndNewMessage(){
        ready()
        val first=(100 downTo 51).map{row(it)}
        val older=(50 downTo 1).map{row(it).let{m->if(it==22)m.copy(text="foto privada",kind="image",mediaRef="private-ref") else m}}
        engine.messageResult(engine.messagePage(false)!!,first);engine.messageResult(engine.messagePage(true)!!,older)
        val firstAnchor=engine.snapshot().messages.first().id
        val fresh=engine.messagePage(false)!!;val head=(101 downTo 52).map{row(it)}
        val requested=(older+first.last()).map{it.id}
        val tombstones=(older+first.last()).map{if(it.id==uuid(22))it.copy(deleted=true) else it}.filter{it.id!=uuid(23)}
        assertTrue(engine.messageRefresh(fresh,head,requested,tombstones))
        val after=engine.snapshot().messages
        val dead=after.single{it.id==uuid(22)}
        assertTrue(dead.deleted);assertNull(dead.mediaRef);assertEquals("",dead.text)
        assertFalse(after.any{it.id==uuid(23)});assertTrue(after.any{it.id==uuid(101)})
        assertEquals(firstAnchor,after.first().id);assertEquals(uuid(1),engine.messagePage(true)!!.cursor?.id)
    }
    @Test fun staleOrForeignHistoricalBatchCannotMutateTheActiveConversation(){
        ready();val first=(100 downTo 51).map{row(it)}
        engine.messageResult(engine.messagePage(false)!!,first);val attached=engine.messagePage(false)!!
        assertFalse(engine.messageRefresh(attached,first,listOf(uuid(30)),listOf(row(30).copy(thread=uuid(44)))))
        assertEquals(50,engine.snapshot().messages.size);engine.back();engine.open(id)
        assertFalse(engine.messageRefresh(attached,first,listOf(uuid(30)),listOf(row(30))))
        assertTrue(engine.snapshot().messages.isEmpty());engine.logout()
        assertFalse(engine.messageRefresh(attached,first,emptyList(),emptyList()))
    }

    @Test fun failedHistoryReadKeepsRowsButAuthDenialEvictsWithoutFabricatingDeletion(){
        ready();val first=(100 downTo 51).map{row(it)};val second=(50 downTo 1).map{row(it)}
        engine.messageResult(engine.messagePage(false)!!,first);engine.messageResult(engine.messagePage(true)!!,second)
        val original=engine.snapshot();engine.fail(engine.messagePage(false)!!)
        assertEquals(original,engine.snapshot());assertFalse(engine.snapshot().messages.any{it.deleted})
        val old=engine.messagePage(false)!!;val denied=engine.messagePage(false)!!
        assertTrue(engine.denyRead(denied));assertTrue(engine.snapshot().messages.isEmpty())
        assertFalse(engine.messageRefresh(old,first,second.map{it.id},second));assertNull(engine.snapshot().terms)
    }
}
