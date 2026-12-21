// Standalone offline counterexample on the immutable previous state machines. Not an app target.
package app.hypou.comms
fun main() {
    val f=CommsFixture();val state=CommsSession(f.account);state.open(f.thread);state.setTerms(true)
    val p=state.prepareSend("oi","11111111-1111-4111-8111-111111111111")!!
    val row=CommsMessage("22222222-2222-4222-8222-222222222222",f.thread,f.account,"2026-01-01T00:00:00Z","oi","text",false,p.request)
    check(state.messageResult(state.messagePage(false)!!,listOf(row)))
    // Emit state after realtime accepted the send. An unrelated new draft can now be typed.
    val before=state.snapshot();check(before.pending==null)
    val lateAccepted=state.confirm(p,row)
    println("late_http_accepted=$lateAccepted pending_after_realtime=${state.snapshot().pending!=null} same_thread=${state.snapshot().thread==p.thread}")
    // Historical iOS catch for a GET 401/403 invoked precisely this method.
    state.fail(state.messagePage(false)!!);println("cached_after_denial=${state.snapshot().messages.size}")
    val file=ChatMediaRules().select(f.thread,f.account,"33333333-3333-4333-8333-333333333333","image/jpeg",128)!!
    val a=ChatMediaAttempt(file);check(a.startUpload());state.back();a.uploadConfirmed()
    // This mirrors the old call site's unconditional continuation after upload finished.
    println("old_eligible_write_after_leaving=${a.beginWrite()}")
}
