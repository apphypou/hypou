package app.hypou.comms

import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.content.Context
import android.content.ContextWrapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

/** Internal fixed-stage observation for the synthetic instrumented gateway only.
 * Production gateways do not implement this interface. The callback contains
 * no chat data and must not throw or block the existing denial path. */
internal fun interface CommsReadDenialDiagnostic { fun readDenialCaught() }

/** Diagnostic-only Android read capability. No production gateway implements it.
 * A denied read is not an empty successful page. */
internal sealed interface AndroidDiagnosticReadOutcome<out T> {
    data class Allowed<T>(val value:T):AndroidDiagnosticReadOutcome<T>
    data object Denied:AndroidDiagnosticReadOutcome<Nothing>
}
internal fun interface AndroidDiagnosticMessageSource {
    suspend fun messagesOutcome(thread:String,before:ChatPageKey?):AndroidDiagnosticReadOutcome<List<CommsMessage>>
}

/** Optional Android host navigation only; no authenticated callback in demo/guest. */
val LocalCommsEmptyDiscovery=staticCompositionLocalOf<(() -> Unit)?>{null}

/** Android-only presentation signal. Reports the rendered child, never a navigation or write action. */
val LocalAndroidCommsChildChrome=compositionLocalOf<(Boolean)->Unit>{{_ -> }}

/** Null by default. Synthetic ports only; no actual hardware activation. */
internal class ChatCaptureHostConfig(
    val cameraPort:ChatCameraLaunchPort,val lifecycle:ChatCameraUiLifecycle,
    val selectionFixture:ChatAttachmentSelectionFixture?=null,
    val voiceFactory:(()->BoundVoicePort)?=null,val galleryPort:ChatGalleryLaunchPort?=null
)
internal val LocalChatCaptureHost=staticCompositionLocalOf<ChatCaptureHostConfig?>{null}

/** Same message row identity, not a mutable read receipt or timestamp.
 * A changed object/ref or deleted row cannot retain an inline native owner. */
private fun samePrivateMediaMessage(a:CommsMessage,b:CommsMessage)=
    !a.deleted && !b.deleted && a.id==b.id && a.thread==b.thread &&
        a.sender==b.sender && a.kind==b.kind && a.mediaRef==b.mediaRef

private class ActivePrivateMedia(val message:CommsMessage,val payload:ChatPrivatePlayback,startInline:Boolean){
    val inlineStart=if(startInline && payload.kind=="audio")ChatInlineAudioStart(payload) else null
    fun retire(){inlineStart?.retire();payload.retire()}
}

@Composable fun CommsScreen() { val fixture=remember{CommsFixture()}; CommsScreen(fixture,fixture=true) }
@Composable fun CommsScreen(service:CommsGateway,conversation:String?=null,fixture:Boolean=false,onPeerBlocked:(String)->Unit={},voiceControls:(@Composable (String,()->Boolean)->Unit)?=null,
    tradeControls:(@Composable (String,()->Boolean)->Unit)?=null,textCheckpoint:AndroidChatTextCheckpoint?=null,conversationRouteSignal:Long?=null) {
    val engine=remember(service){CommsSession(service.account)}
    var s by remember(engine){mutableStateOf(engine.snapshot())}
    var text by remember(engine,s.thread){mutableStateOf(s.pending?.content?:"")}
    var notice by remember(engine,s.thread){mutableStateOf("")};var busy by remember(engine,s.thread){mutableStateOf(false)}
    val context=LocalContext.current
    val captureHost=LocalChatCaptureHost.current
    val activeCaptureHost=remember(engine){java.util.concurrent.atomic.AtomicReference(captureHost)}
    var captureConfigEpoch by remember(engine){mutableIntStateOf(0)}
    var confirmDelete by remember(engine,s.thread){mutableStateOf<CommsMessage?>(null)}
    var play by remember(engine,s.thread){mutableStateOf<Pair<String,String>?>(null)}
    var privatePlay by remember(engine,s.thread){mutableStateOf<ActivePrivateMedia?>(null)}
    val playbackGeneration=remember(engine){java.util.concurrent.atomic.AtomicLong()}
    val inlineRequestGeneration=remember(engine){java.util.concurrent.atomic.AtomicLong(-1)}
    val inlineForeground=remember(engine,context){java.util.concurrent.atomic.AtomicBoolean(false)}
    var inlineVisible by remember(engine,context){mutableStateOf(false)}
    fun setInlineForeground(value:Boolean){inlineForeground.set(value);inlineVisible=value}
    fun closePrivatePlayback(){playbackGeneration.incrementAndGet();inlineRequestGeneration.set(-1);privatePlay?.retire();privatePlay=null}
    val latestInlinePause by rememberUpdatedState<()->Unit>({
        setInlineForeground(false)
        val generation=inlineRequestGeneration.get()
        if(generation>=0 && playbackGeneration.get()==generation)closePrivatePlayback()
    })
    // Only an explicit next tap can wait for/retry the old native cleanup.
    // Never start a newer player while an exact older release is uncertain.
    suspend fun awaitPrivateRelease(route:()->Boolean):Boolean {
        val fence=ChatNativePlaybackProcess.fence
        repeat(20){
            if(!route())return false
            if(fence.available())return route()
            delay(25)
        }
        if(!route())return false
        val released=try{fence.retryHeld()}catch(e:CancellationException){throw e}catch(_:Exception){false}
        return released && route() && fence.available()
    }
    var showTerms by remember(engine,s.thread){mutableStateOf(false)}
    var showReport by remember(engine,s.thread){mutableStateOf(false)};var showBlock by remember(engine,s.thread){mutableStateOf(false)}
    var reason by remember(engine,s.thread){mutableStateOf("Golpe")};var detail by remember(engine,s.thread){mutableStateOf("")}
    var adminBusy by remember(engine){mutableStateOf(false)};var archiveTab by remember(engine){mutableStateOf(false)}
    val admin=service as? ChatAdministration
    val historySource=service as? AndroidMissedCallHistorySource
    val bulkArchive=service as? AndroidBulkArchiveSource
    var selecting by remember(engine,archiveTab){mutableStateOf(false)}
    var selected by remember(engine,archiveTab){mutableStateOf(emptySet<String>())}
    var confirmArchive by remember(engine,archiveTab){mutableStateOf<List<String>?>(null)}
    var detailArchivedNotice by remember(engine){mutableStateOf(false)}
    fun clearSelection(){selecting=false;selected=emptySet();confirmArchive=null}
    var historyOpen by remember(engine){mutableStateOf(false)}
    // A direct host route starts focused only until its existing open attempt settles.
    // Returning to the inbox must not treat the retained incoming hint as a child.
    var awaitingDirectRoute by remember(engine,conversation,conversationRouteSignal){mutableStateOf(conversation!=null)}
    var previews by remember(engine){mutableStateOf(emptyMap<String,String?>())}
    var hypeTitles by remember(engine){mutableStateOf(emptyMap<String,String?>())}
    var confirmedOpenings by remember(engine){mutableStateOf(emptySet<String>())}
    var pendingOpening by remember(engine){mutableStateOf<String?>(null)}
    var visible by remember(engine){ mutableStateOf(true) }
    var inboxReady by remember(engine,archiveTab){mutableStateOf(false)}
    // A successful exact empty active head, not the last cached snapshot.
    var confirmedEmptyHead by remember(engine){mutableStateOf<Long?>(null)}
    val emptyDiscovery=LocalCommsEmptyDiscovery.current
    var accessDenied by remember(engine,s.thread,archiveTab){mutableStateOf(false)}
    var privateEpoch by remember(engine){mutableIntStateOf(0)}
    // Attachment form identity is independent from the foreground/head epoch:
    // DocumentsUI can legitimately stop and resume the same exact form.
    val attachmentGeneration=remember(engine){java.util.concurrent.atomic.AtomicLong(0L)}
    var attachmentEpoch by remember(engine){mutableStateOf(0L)}
    fun retireAttachment(){attachmentEpoch=attachmentGeneration.incrementAndGet()}
    // A new owner, thread or private-data retirement always starts a fresh viewport.
    val timeline=key(engine,s.thread,privateEpoch){rememberLazyListState()}
    val guard=remember(engine){AndroidChatContinuations()}
    val stamp=guard.route
    val textGateway=service as? AndroidCommsGateway
    val durableText=textCheckpoint!=null && textGateway!=null && !fixture
    var checkpointReady by remember(engine,s.thread,privateEpoch,stamp){mutableStateOf(!durableText)}
    var checkpointFailed by remember(engine,s.thread,privateEpoch,stamp){mutableStateOf(false)}
    var discardText by remember(engine,s.thread,privateEpoch,stamp){mutableStateOf(false)}
    var tradeReady by remember(engine,s.thread,privateEpoch,stamp){mutableStateOf(false)}
    var detailArchiveReview by remember(engine,s.thread,privateEpoch,stamp){mutableStateOf<String?>(null)}
    var authority by remember(engine,s.thread,privateEpoch,stamp){mutableStateOf(ChatWriteAuthority.UNKNOWN)}
    var authorityHead by remember(engine,s.thread,privateEpoch,stamp){mutableStateOf<Long?>(null)}
    var localAttachment by remember(engine,s.thread,privateEpoch,stamp){mutableStateOf<ChatLocalAttachmentPermit?>(null)}
    var cameraWitness by remember(engine,s.thread,privateEpoch,stamp){mutableStateOf<ChatCameraCaptureWitness?>(null)}
    SideEffect {
        if(activeCaptureHost.getAndSet(captureHost)!==captureHost){
            retireAttachment();cameraWitness=null;localAttachment=null;authorityHead=null;authority=ChatWriteAuthority.UNKNOWN
            captureConfigEpoch++
        }
    }
    fun current()=guard.currentRoute(stamp)
    fun emptyDiscoveryCurrent():Boolean {
        val head=confirmedEmptyHead ?:return false
        val snapshot=engine.snapshot()
        return emptyDiscovery!=null && !fixture && current() && guard.currentHead(stamp,head) && visible && !accessDenied &&
            !archiveTab && !engine.archived && inboxReady && !adminBusy && !selecting && !historyOpen && !awaitingDirectRoute &&
            snapshot.thread==null && snapshot.threads.isEmpty() && !snapshot.mayLoadThreads
    }
    // Main-thread decision; only the immutable epoch lease crosses into IO.
    fun writeLease():(()->Boolean)? {
        if(!current() || !visible || accessDenied || engine.snapshot().terms!=true)return null
        if(textGateway==null)return {guard.currentRoute(stamp)}
        val head=authorityHead ?: return null
        if(authority!=ChatWriteAuthority.OPEN || !guard.currentHead(stamp,head))return null
        return {guard.currentHead(stamp,head)}
    }
    fun invalidate(){confirmedEmptyHead=null;guard.invalidate();authority=ChatWriteAuthority.UNKNOWN;authorityHead=null;localAttachment=null;cameraWitness=null
        busy=false;adminBusy=false;checkpointReady=!durableText;discardText=false;detailArchiveReview=null;clearSelection()}
    val scope=key(engine,s.thread,privateEpoch){rememberCoroutineScope()}
    fun forgetPrivateUi(){
        historyOpen=false;previews=emptyMap();hypeTitles=emptyMap();confirmedOpenings=emptySet();pendingOpening=null;tradeReady=false;text="";play=null;closePrivatePlayback();confirmDelete=null;showTerms=false
        showBlock=false;showReport=false;detail="";reason="Golpe";notice="";inboxReady=false;detailArchivedNotice=false;retireAttachment();invalidate();privateEpoch++
    }
    fun sync(older:Boolean=false){
        val previous=s
        val next=engine.snapshot()
        val sameThread=previous.thread!=null && previous.thread==next.thread
        // Read position before publishing the new rows. A keyed list normally keeps the
        // current visible message when rows are inserted, which is correct in history
        // but would leave the reader one message behind when they were at the tail.
        val follow=sameThread && next.messages.isNotEmpty() &&
            previous.messages.lastOrNull()?.id!=next.messages.last().id &&
            !timeline.canScrollForward && !timeline.isScrollInProgress
        // Loading older pages while the "older" control itself is the first item
        // must keep the first previously loaded message, not the moved control.
        val olderAnchor=if(sameThread && older && previous.mayLoadMessages &&
            timeline.firstVisibleItemIndex==0 && !timeline.isScrollInProgress)
            previous.messages.firstOrNull()?.id else null
        s=next
        val header=if(next.mayLoadMessages)1 else 0
        if(follow) timeline.requestScrollToItem(next.messages.lastIndex+header)
        else if(olderAnchor!=null) {
            val index=next.messages.indexOfFirst{it.id==olderAnchor}
            if(index>=0)timeline.requestScrollToItem(index+header)
        }
    }
    suspend fun reconcileText(id:String,head:Long){
        val checkpoint=textCheckpoint ?: return
        val gateway=textGateway ?: return
        fun permit()=guard.currentHead(stamp,head)
        if(!durableText || busy || !permit())return
        checkpointReady=false;checkpointFailed=false
        try{
            val saved=checkpoint.load(id,::permit)
            if(!permit())return
            if(saved!=null){
                val receipt=gateway.verifyTextAttempt(saved,{permit() && checkpoint.stillAdmitted()},checkpoint::matchesIdentity)
                if(!permit())return
                if(receipt!=null){
                    // Retire durable bytes only after exact server proof; never issue another send.
                    check(checkpoint.discard(saved,::permit))
                    if(!permit())return
                    engine.confirm(saved,receipt)
                    if(text.trim{it.isWhitespace() || it=='\uFEFF' || it=='\u200B'}==saved.content)text=""
                }else{
                    check(engine.restorePending(saved))
                    text=saved.content
                }
            }
            if(permit())checkpointReady=true
        }catch(e:CancellationException){
            if(!permit())throw e
            checkpointFailed=true;checkpointReady=false
        }catch(e:ChatReadDenied){throw e}
        catch(_:Exception){if(permit()){checkpointFailed=true;checkpointReady=false}}
    }
    suspend fun refresh(older:Boolean=false){
        val exactAttachmentEpoch=attachmentGeneration.get()
        if(!current())return
        val id=engine.snapshot().thread
        if(id==null)confirmedEmptyHead=null
        val p=(if(id==null) engine.inboxPage(older) else engine.messagePage(older))?:return
        val head=if(older)null else guard.beginHead()
        if(!older && id!=null && textGateway!=null){authority=ChatWriteAuthority.UNKNOWN;authorityHead=null;localAttachment=null;cameraWitness=null}
        fun captureConfigCurrent()=activeCaptureHost.get()===captureHost &&
            (captureHost==null || attachmentGeneration.get()==exactAttachmentEpoch)
        fun latest()=current() && captureConfigCurrent() && (head==null || guard.currentHead(stamp,head))
        suspend fun denyCurrentRead(){
            if(!latest())return
            val denied=engine.denyRead(p)
            if(denied || durableText && id!=null){
                val erased=try{textCheckpoint?.retire() ?: true}
                    catch(e:CancellationException){throw e}
                    catch(_:Exception){false}
                if(latest()){
                    if(!denied)engine.retirePrivate();forgetPrivateUi();accessDenied=true;sync()
                    notice=if(erased)"Sem acesso. Toque para tentar novamente." else "Sem acesso. Limpeza local não confirmada."
                }
            }
        }
        val identityFence:((ChatIdentity)->Boolean)?=if(durableText)checkNotNull(textCheckpoint)::matchesCapturedIdentity else null
        val readFence:(()->Boolean)?=if(durableText)({guard.currentRoute(stamp) && captureConfigCurrent() && (head==null || guard.currentHead(stamp,head))}) else null
        var legacyReadDenied=false
        // A denial from the legacy read is classified at its narrow suspend boundary.
        // Handle it outside this try, just like the original ChatReadDenied catch.
        legacyRead@ do {
        try {
            // Bind the exact current session even before the first recovery load. An
            // authoritative denial can then retire only that persisted scope.
            if(durableText){
                try{checkNotNull(textCheckpoint).capture(checkNotNull(readFence))}
                catch(e:CancellationException){throw e}
                catch(e:Exception){if(latest()){checkpointReady=false;checkpointFailed=true};throw e}
            }
            if(id==null){
                val detail=(service as? AndroidCommsGateway)?.inboxDetails(p.cursor,engine.archived,readFence,identityFence)
                val rows=detail?.map{it.thread} ?: admin?.inboxMode(p.cursor,engine.archived) ?: service.inbox(p.cursor)
                if(!current() || !engine.inboxResult(p,rows))return
                previews=(if(older)previews else emptyMap()) + detail.orEmpty().associate{it.thread.id to it.preview}
                hypeTitles=(if(older)hypeTitles else emptyMap()) + detail.orEmpty().associate{it.thread.id.lowercase() to it.newHypeTitle}
                inboxReady=true
            } else {
                val accepted=if(!older){if(durableText)checkNotNull(textGateway).acceptedTermsScoped(readFence,identityFence) else service.acceptedTerms()} else null
                val messages=if(!durableText && textGateway==null && service is AndroidDiagnosticMessageSource){
                    when(val outcome=service.messagesOutcome(id,p.cursor)){
                        is AndroidDiagnosticReadOutcome.Allowed->outcome.value
                        AndroidDiagnosticReadOutcome.Denied->{denyCurrentRead();return}
                    }
                }else if(durableText && !older){
                    // Only a real gateway with the captured durable identity
                    // and exact current head lease may consume the HTTP outcome.
                    val outcome=try{
                        checkNotNull(textGateway).messagesScopedOutcome(id,p.cursor,
                            checkNotNull(readFence),checkNotNull(identityFence))
                    }catch(_:ChatReadDenied){
                        // A throwing adapter/provider error is not the typed
                        // confirmed HTTP denial. Retain the exact old transient
                        // failure behavior, including the active head fence.
                        engine.fail(p)
                        if(latest()){if(!older && pendingOpening==id)pendingOpening=null;sync();notice="Não foi possível atualizar. Tente novamente."}
                        return
                    }
                    when(outcome){
                        is AndroidMessageReadOutcome.Allowed->outcome.messages
                        AndroidMessageReadOutcome.ConfirmedHttpDenied->{denyCurrentRead();return}
                    }
                }else if(durableText)checkNotNull(textGateway).messagesScoped(id,p.cursor,readFence,identityFence)
                else when(val outcome=legacyScreenMessageRead(service,id,p.cursor)){
                    is LegacyScreenMessageOutcome.Allowed->outcome.messages
                    LegacyScreenMessageOutcome.Denied->{legacyReadDenied=true;break@legacyRead}
                }
                // A genuine 401/403 on the exact status query has existing
                // private-route denial semantics. Read authority before consuming
                // this pending message-page request so denyRead(p) remains valid.
                val status=if(!older && textGateway!=null && latest()){
                    val statusHead=checkNotNull(head)
                    try{textGateway.writeAuthority(id,{guard.currentHead(stamp,statusHead) && captureConfigCurrent()},identityFence,
                        captureRouteCurrent=if(captureHost==null)null else ({attachmentGeneration.get()==exactAttachmentEpoch && activeCaptureHost.get()===captureHost}))}
                        catch(e:CancellationException){throw e}
                        catch(e:ChatReadDenied){throw e}
                        catch(_:Exception){ChatAuthorityDecision(ChatWriteAuthority.UNKNOWN,null)}
                }else null
                if(status?.denied==true){
                    // Exact authenticated 401/403 is a normal, explicit
                    // denial result here, not a missing/closed authority.
                    denyCurrentRead();return
                }
                if(!current() || !engine.messageResult(p,messages))return
                if(accepted!=null)engine.setTerms(accepted)
                if(status!=null && latest()){authority=status.authority;localAttachment=status.localAttachment;cameraWitness=status.captureWitness;authorityHead=head}
                if(!older && accepted==true && durableText && latest())reconcileText(id,checkNotNull(head))
                if(!older){if(latest())tradeReady=true;sync()
                    // A rejected read-receipt write is not a confirmed read. It does not
                    // retroactively deny the earlier successful authenticated message read.
                    try{
                        val confirmed=if(durableText)checkNotNull(textGateway).readReceiptOutcome(id,readFence,identityFence)==AndroidReadReceiptOutcome.CONFIRMED
                            else if(service is AndroidCommsGateway)service.readReceiptOutcome(id,null,null)==AndroidReadReceiptOutcome.CONFIRMED
                            else {service.read(id);true}
                        if(!confirmed){if(latest()){if(pendingOpening==id)pendingOpening=null;accessDenied=false;notice="Não foi possível confirmar a leitura."};return}
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){if(latest()){if(pendingOpening==id)pendingOpening=null;accessDenied=false;notice="Não foi possível confirmar a leitura."};return}
                    // Never mark from a mere inbox read, a stale route or an older message page.
                    val gateway=service as? AndroidCommsGateway
                    fun openingCurrent()=latest() && visible && !accessDenied && engine.snapshot().thread==id
                    if(gateway!=null && pendingOpening==id && openingCurrent()){
                        pendingOpening=null
                        // Only the atomic lease crosses into IO; never read Compose state or the session from IO.
                        val openingHead=checkNotNull(head)
                        try{if(gateway.markHypeOpened(id){guard.currentHead(stamp,openingHead)} && openingCurrent())confirmedOpenings=confirmedOpenings+id}
                        catch(e:CancellationException){throw e}
                        catch(_:Exception){if(latest()){accessDenied=false;notice="Não foi possível confirmar a abertura do hype."};return}
                    }
                }
            }
            if(!latest())return
            sync(older);if(!older){
                accessDenied=false;notice=""
                val confirmed=engine.snapshot()
                if(id==null && head!=null && !engine.archived && confirmed.thread==null &&
                    confirmed.threads.isEmpty() && !confirmed.mayLoadThreads)confirmedEmptyHead=head
            }
        } catch(e:CancellationException){engine.fail(p);if(durableText && latest()){checkpointReady=false;checkpointFailed=true};throw e}
        catch(_:ChatReadDenied){legacyReadDenied=true}
        catch(_:Exception){engine.fail(p);if(latest()){if(!older && pendingOpening==id)pendingOpening=null;sync();notice="Não foi possível atualizar. Tente novamente."}}
        } while(false)
        if(legacyReadDenied){
            (service as? CommsReadDenialDiagnostic)?.readDenialCaught()
            denyCurrentRead()
        }
    }
    fun openThread(id:String,markOpening:Boolean){
        if(engine.open(id)){
            historyOpen=false;detailArchivedNotice=false;retireAttachment()
            tradeReady=false;pendingOpening=id.lowercase().takeIf{markOpening && service is AndroidCommsGateway}
            invalidate();sync()
        }
    }
    fun back(){retireAttachment();pendingOpening=null;tradeReady=false;invalidate();engine.back();sync()}
    fun detailArchiveCurrent(thread:String)=current() && visible && tradeReady && !accessDenied &&
        !archiveTab && engine.snapshot().thread==thread
    suspend fun archiveReadDenied(){
        if(!current())return
        val erased=try{textCheckpoint?.retire() ?: true}catch(_:Exception){false}
        if(current()){
            engine.retirePrivate();forgetPrivateUi();accessDenied=true;sync()
            notice=if(erased)"Sem acesso. Toque para tentar novamente." else "Sem acesso. Limpeza local não confirmada."
        }
    }
    fun canReviewDetailArchive(thread:String)=bulkArchive!=null && !fixture && !busy && !adminBusy &&
        detailArchiveCurrent(thread) && AndroidArchiveSelection.valid(thread) &&
        (textGateway==null || authority!=ChatWriteAuthority.UNKNOWN &&
            authorityHead?.let{guard.currentHead(stamp,it)}==true)
    BackHandler(s.thread!=null){back()}
    BackHandler(s.thread==null && selecting && !historyOpen){if(!adminBusy)clearSelection()}
    // A host-restored route is not proof that the user tapped a known new Hype.
    LaunchedEffect(engine,conversation,conversationRouteSignal){if(conversation!=null)openThread(conversation,false);awaitingDirectRoute=false}
    LaunchedEffect(engine,s.thread,visible,archiveTab,captureConfigEpoch){if(visible)refresh()}
    DisposableEffect(engine,s.thread){onDispose{closePrivatePlayback()}}
    DisposableEffect(engine){onDispose{attachmentGeneration.incrementAndGet();guard.invalidate();engine.logout()}}
    DisposableEffect(engine,context){
        fun activity(c:Context):Activity? = when(c){is Activity -> c; is ContextWrapper -> if(c.baseContext===c)null else activity(c.baseContext);else->null}
        val own=activity(context)
        setInlineForeground((own as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED)==true)
        val observer=object:Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(a:Activity){if(a===own && !visible){invalidate();engine.foreground();sync();visible=true}}
            override fun onActivityStopped(a:Activity){if(a===own){confirmedEmptyHead=null;pendingOpening=null;clearSelection();guard.invalidate();closePrivatePlayback();visible=false}}
            override fun onActivityCreated(a:Activity,b:Bundle?){};override fun onActivityResumed(a:Activity){if(a===own)setInlineForeground(true)}
            override fun onActivityPaused(a:Activity){if(a===own)latestInlinePause()};override fun onActivitySaveInstanceState(a:Activity,b:Bundle){}
            override fun onActivityDestroyed(a:Activity){}
        }
        own?.application?.registerActivityLifecycleCallbacks(observer)
        onDispose{inlineForeground.set(false);own?.application?.unregisterActivityLifecycleCallbacks(observer)}
    }
    DisposableEffect(engine,s.thread,visible,privateEpoch,accessDenied){
        val id=s.thread;val sub=if(visible && !accessDenied && id!=null)service.subscribe(id){scope.launch(Dispatchers.Main){if(current() && visible && engine.snapshot().thread==id)refresh()}} else null
        onDispose{sub?.cancel()}
    }
    if(showBlock && admin!=null)AlertDialog(onDismissRequest={if(!adminBusy)showBlock=false},title={Text("Bloquear este usuário?")},text={Text("Você não verá mais os itens desta pessoa e ela não poderá interagir com os seus.")},
        confirmButton={TextButton(enabled=!adminBusy,onClick={val thread=s.thread;if(thread!=null){adminBusy=true;scope.launch{
            try{val peer=admin.block(thread);if(!current())return@launch;onPeerBlocked(peer);showBlock=false;if(engine.snapshot().thread==thread)back();notice="Usuário bloqueado."}
            catch(e:CancellationException){throw e}catch(_:Exception){if(current())notice="Não foi possível confirmar o bloqueio."}finally{if(current())adminBusy=false}
        }}}){Text("Bloquear")}},dismissButton={TextButton(enabled=!adminBusy,onClick={showBlock=false}){Text("Cancelar")}})
    if(showReport && admin!=null)AlertDialog(onDismissRequest={if(!adminBusy)showReport=false},title={Text("Denunciar usuário")},
        text={Column(Modifier.verticalScroll(rememberScrollState())) {
            ChatSafetyRules().reasons.forEach{r->TextButton(onClick={reason=r}){Text((if(r==reason)"✓ " else "")+r)}}
            OutlinedTextField(detail,{detail=it},label={Text("Detalhes (opcional)")})
        }},confirmButton={TextButton(enabled=!adminBusy,onClick={val thread=s.thread;if(thread!=null){adminBusy=true;scope.launch{
            try{admin.report(thread,reason,detail);if(!current())return@launch;showReport=false;detail="";notice="Denúncia enviada para análise."}
            catch(e:CancellationException){throw e}catch(_:Exception){if(current())notice="Não foi possível confirmar a denúncia."}finally{if(current())adminBusy=false}
        }}}){Text("Enviar denúncia")}},dismissButton={TextButton(enabled=!adminBusy,onClick={showReport=false}){Text("Cancelar")}})
    privatePlay?.let{opened->
        if(opened.inlineStart==null)key(opened){PlayPrivateMedia(opened.payload){if(privatePlay===opened)closePrivatePlayback()}}
    }
    LaunchedEffect(privatePlay,s.messages){
        val opened=privatePlay ?:return@LaunchedEffect
        if(opened.inlineStart!=null && s.messages.none{samePrivateMediaMessage(opened.message,it)} &&
            privatePlay===opened)closePrivatePlayback()
    }
    play?.let{p->PlayMedia(p.first,p.second){play=null}}
    confirmDelete?.let{m->AlertDialog(onDismissRequest={confirmDelete=null},title={Text("Excluir sua mensagem?")},confirmButton={TextButton(onClick={
        confirmDelete=null;scope.launch{try{(service as? AndroidChatFiles)?.deleteMine(m);refresh()}catch(e:CancellationException){throw e}catch(_:Exception){if(current())notice="Não foi possível confirmar a exclusão."}}
    }){Text("Excluir")}},dismissButton={TextButton(onClick={confirmDelete=null}){Text("Cancelar")}})}
    if(discardText)AlertDialog(onDismissRequest={if(!busy)discardText=false},title={Text("Descartar tentativa local?")},
        text={Text("Isso remove o texto guardado neste aparelho. Não desfaz uma mensagem que já tenha sido enviada.")},
        confirmButton={TextButton(enabled=!busy,onClick={
            val p=engine.retry()
            if(p!=null && current()){
                discardText=false;busy=true
                scope.launch{try{
                    check(textCheckpoint?.discard(p){guard.currentRoute(stamp)}==true)
                    if(current() && engine.discardPending(p)){text="";sync();notice="Tentativa local descartada."}
                }catch(e:CancellationException){throw e}
                catch(_:Exception){if(current())notice="Não foi possível descartar a tentativa local."}
                finally{if(current())busy=false}}
            }
        },modifier=Modifier.testTag("comms.text-discard-confirm")){Text("Descartar")}},
        dismissButton={TextButton(enabled=!busy,onClick={discardText=false}){Text("Cancelar")}})
    if(showTerms)AlertDialog(onDismissRequest={showTerms=false},title={Text("Termos de uso do chat")},
        text={Text(ChatTermsCopy.text,Modifier.verticalScroll(rememberScrollState()))},confirmButton={TextButton(onClick={showTerms=false;scope.launch{try{service.acceptTerms();refresh()}catch(e:CancellationException){throw e}catch(_:Exception){if(current())notice="Não foi possível salvar seu aceite."}}}){Text("Li e aceito")}},
        dismissButton={TextButton(onClick={showTerms=false}){Text("Cancelar")}})
    detailArchiveReview?.let{thread->
        AlertDialog(onDismissRequest={if(!adminBusy)detailArchiveReview=null},
            title={Text("Arquivar conversa?")},
            text={Text("A conversa fica guardada em Arquivadas. Nenhuma mensagem será excluída.")},
            confirmButton={TextButton(enabled=canReviewDetailArchive(thread),onClick={
                if(!canReviewDetailArchive(thread))return@TextButton
                val source=bulkArchive ?:return@TextButton
                val exactRoute={guard.currentRoute(stamp)}
                val identityFence=if(durableText)checkNotNull(textCheckpoint)::matchesCapturedIdentity else null
                detailArchiveReview=null;adminBusy=true
                scope.launch{
                    try{
                        val result=if(textGateway!=null)textGateway.archiveDetail(thread,exactRoute,identityFence)
                            else source.archiveSelected(listOf(thread),exactRoute)
                        if(!detailArchiveCurrent(thread))return@launch
                        if(result.total==1 && result.confirmed==1 && engine.confirmArchiveReceipt(thread)){
                            back();detailArchivedNotice=true
                        }else notice="Não foi possível confirmar o arquivamento. Verifique antes de tentar novamente."
                    }catch(e:CancellationException){throw e}
                    catch(_:ChatReadDenied){if(detailArchiveCurrent(thread))archiveReadDenied()}
                    catch(_:Exception){if(detailArchiveCurrent(thread))notice="Não foi possível confirmar o arquivamento. Verifique antes de tentar novamente."}
                    finally{if(current())adminBusy=false}
                }
            },modifier=Modifier.testTag("comms.detail.archive.confirm")){Text("Arquivar")}},
            dismissButton={TextButton(enabled=!adminBusy,onClick={detailArchiveReview=null},
                modifier=Modifier.testTag("comms.detail.archive.cancel")){Text("Cancelar")}})
    }
    val eligible=AndroidArchiveSelection.eligible(s.threads.filterNot{r->
        hypeTitles[r.id.lowercase()]!=null && r.id.lowercase() !in confirmedOpenings
    }.map{it.id})
    LaunchedEffect(eligible){selected=selected.intersect(eligible.toSet());if(eligible.isEmpty() && !adminBusy)clearSelection()}
    confirmArchive?.let{ids->
        AlertDialog(onDismissRequest={if(!adminBusy)confirmArchive=null},
            title={Text("Arquivar ${ids.size} conversa(s)?")},
            text={Text("As conversas ficam guardadas em Arquivadas. Nenhuma mensagem será excluída.")},
            confirmButton={TextButton(enabled=!adminBusy && visible && !accessDenied && !archiveTab &&
                current() && ids.all{it in eligible && it in selected},onClick={
                if(adminBusy || bulkArchive==null || !current() || !visible || accessDenied || archiveTab ||
                    ids.any{it !in eligible || it !in selected})return@TextButton
                confirmArchive=null;adminBusy=true
                scope.launch{
                    try{
                        val exactRoute={guard.currentRoute(stamp)}
                        val identityFence=if(durableText)checkNotNull(textCheckpoint)::matchesCapturedIdentity else null
                        val result=if(textGateway!=null)textGateway.archiveSelectedBound(ids,exactRoute,identityFence)
                            else bulkArchive.archiveSelected(ids,exactRoute)
                        if(!current())return@launch
                        clearSelection();refresh()
                        if(current() && !accessDenied)notice=if(result.confirmed==result.total)
                            "${result.confirmed} conversa(s) arquivada(s)."
                        else "${result.confirmed} de ${result.total} confirmadas. Verifique a lista antes de tentar novamente."
                    }catch(e:CancellationException){throw e}
                    catch(_:ChatReadDenied){if(current())archiveReadDenied()}
                    catch(_:Exception){if(current()){clearSelection();notice="Não foi possível confirmar o arquivamento."}}
                    finally{if(current())adminBusy=false}
                }
            },modifier=Modifier.testTag("comms.archive-confirm")){Text("Arquivar")}},
            dismissButton={TextButton(enabled=!adminBusy,onClick={confirmArchive=null}){Text("Cancelar")}})
    }
    val focusedChild=s.thread!=null || awaitingDirectRoute ||
        (historyOpen && s.thread==null && historySource!=null && !fixture)
    val reportChildChrome=LocalAndroidCommsChildChrome.current
    SideEffect { reportChildChrome(focusedChild) }
    if(historyOpen && s.thread==null && historySource!=null && !fixture){
        AndroidMissedCallHistoryScreen(historySource,visible && !accessDenied,stamp,{current()},{historyOpen=false})
        return
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if(fixture)Text("Demonstração local",style=MaterialTheme.typography.labelMedium)
        Text(if(s.thread==null)"Conversas" else s.threads.firstOrNull{it.id==s.thread}?.name?:"Conversa",style=MaterialTheme.typography.headlineMedium)
        if(s.thread==null) {
            if(detailArchivedNotice)Text("Conversa arquivada.",modifier=Modifier.testTag("comms.detail.archive.receipt"))
            if(historySource!=null && !fixture)TextButton(enabled=visible && !accessDenied && !adminBusy && !selecting,onClick={historyOpen=true},
                modifier=Modifier.testTag("comms.calls")){Text("Chamadas")}
            TextButton(onClick={try{context.startActivity(Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:hypouapp@gmail.com")))}catch(_:android.content.ActivityNotFoundException){notice="Contato: hypouapp@gmail.com."}}){Text("Falar com o suporte")}
            if(admin!=null)TextButton(enabled=!adminBusy && !selecting,onClick={if(engine.showArchive(!archiveTab)){invalidate();detailArchivedNotice=false;archiveTab=engine.archived;sync()}}){Text(if(archiveTab)"Voltar para conversas" else "Ver arquivadas")}
            if(inboxReady && s.threads.isEmpty() && !accessDenied){
                Text(if(archiveTab)"Nenhuma conversa arquivada" else "Comece uma conversa por uma troca",style=MaterialTheme.typography.bodyLarge)
                if(emptyDiscoveryCurrent())Button(onClick={if(emptyDiscoveryCurrent())emptyDiscovery?.invoke()},
                    modifier=Modifier.testTag("comms.empty.explore")){Text("Explorar itens")}
            }
            val newHypes=if(archiveTab)emptyList() else s.threads.filter{r->
                hypeTitles[r.id.lowercase()]!=null && r.id.lowercase() !in confirmedOpenings
            }
            val newIds=newHypes.map{it.id}.toSet()
            if(bulkArchive!=null && !fixture && !archiveTab && visible && inboxReady && !accessDenied && eligible.isNotEmpty()){
                if(!selecting)TextButton(enabled=!adminBusy,onClick={selecting=true},modifier=Modifier.testTag("comms.archive-select")){Text("Selecionar conversas")}
                else {
                    Text("${selected.size} selecionada(s)",style=MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        TextButton(enabled=!adminBusy,onClick={selected=if(eligible.all{it in selected})emptySet() else eligible.toSet()},
                            modifier=Modifier.testTag("comms.archive-select-all")){Text(if(eligible.all{it in selected})"Limpar seleção" else "Selecionar visíveis")}
                        TextButton(enabled=!adminBusy,onClick={clearSelection()}){Text("Cancelar")}
                    }
                    Button(enabled=!adminBusy && selected.isNotEmpty(),onClick={
                        if(current() && !adminBusy)confirmArchive=eligible.filter{it in selected}.takeIf{it.isNotEmpty()}
                    },modifier=Modifier.testTag("comms.archive-selected")){Text("Arquivar (${selected.size})")}
                }
            }
            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                if(newHypes.isNotEmpty())item(key="new-hypes-heading"){Text("Novos hypes",style=MaterialTheme.typography.titleMedium)}
                items(newHypes,key={it.id}){r->
                    OutlinedButton(enabled=!selecting && !adminBusy,onClick={openThread(r.id,true)},modifier=Modifier.fillMaxWidth().testTag("comms.new-hype."+r.id)){
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                            Text(hypeTitles[r.id.lowercase()].orEmpty(),style=MaterialTheme.typography.titleMedium)
                            Text(r.name,style=MaterialTheme.typography.bodyMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                        }
                        if(r.unread>0)Badge{Text(if(r.unread==1)"1 não lida" else "${r.unread} não lidas")}
                    }
                }
                items(s.threads.filterNot{it.id in newIds},key={it.id}){r->Column{
                Surface(shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainer){
                    Row(Modifier.fillMaxWidth().clickable(enabled=!adminBusy && (!selecting || r.id in eligible),role=Role.Button,onClick={
                        if(selecting){selected=if(r.id in selected)selected-r.id else selected+r.id}
                        else openThread(r.id,false)
                    }).padding(14.dp),
                        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
                        if(selecting && r.id in eligible)Checkbox(checked=r.id in selected,enabled=!adminBusy,onCheckedChange={checked->selected=if(checked)selected+r.id else selected-r.id},modifier=Modifier.testTag("comms.archive-choice."+r.id))
                        Column(Modifier.weight(1f)){
                            Text(r.name,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                            previews[r.id]?.let{Text(it,style=MaterialTheme.typography.bodyMedium,maxLines=1,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                        }
                        if(r.unread>0)Badge{Text(if(r.unread==1)"1 não lida" else "${r.unread} não lidas")}
                    }
                }
                if(admin!=null && !selecting)TextButton(enabled=!adminBusy,onClick={
                    val archive = !archiveTab
                    if(!current() || !visible || accessDenied || adminBusy)return@TextButton
                    adminBusy=true;scope.launch{
                        try{
                            if(textGateway!=null){
                                val exactRoute={guard.currentRoute(stamp)}
                                val identityFence=if(durableText)checkNotNull(textCheckpoint)::matchesCapturedIdentity else null
                                if(archive)check(textGateway.archiveSelectedBound(listOf(r.id),exactRoute,identityFence).confirmed==1)
                                else textGateway.unarchiveBound(r.id,exactRoute,identityFence)
                            }else admin.archive(r.id,archive)
                            refresh()
                        }catch(e:CancellationException){throw e}
                        catch(_:ChatReadDenied){if(current()){if(textGateway!=null)archiveReadDenied() else notice="Não foi possível confirmar a alteração."}}
                        catch(_:Exception){if(current())notice="Não foi possível confirmar a alteração."}
                        finally{if(current())adminBusy=false}
                    }
                }){Text(if(archiveTab)"Desarquivar" else "Arquivar")}
            }}
                if(s.mayLoadThreads)item{TextButton(enabled=!adminBusy && !selecting,onClick={scope.launch{refresh(true)}}){Text("Mais conversas")}}}
        } else {
            Row{TextButton(onClick={back()}){Text("Voltar")}
                if(admin!=null){TextButton(onClick={showReport=true}){Text("Denunciar")};TextButton(onClick={showBlock=true}){Text("Bloquear")}}}
            val archiveThread=s.thread!!
            if(bulkArchive!=null && !fixture && !archiveTab && tradeReady && !accessDenied){
                TextButton(enabled=canReviewDetailArchive(archiveThread),onClick={
                    if(canReviewDetailArchive(archiveThread))detailArchiveReview=archiveThread
                },modifier=Modifier.testTag("comms.detail.archive")){Text("Arquivar conversa")}
            }
            if(tradeReady && !accessDenied && visible){
                val thread=s.thread!!
                key(engine,thread,stamp){tradeControls?.invoke(thread){
                    current() && visible && tradeReady && !accessDenied && engine.snapshot().thread==thread
                }}
            }
            val writable=writeLease()!=null
            if(textGateway!=null && !accessDenied && !writable && s.terms==true){
                Text(if(authority==ChatWriteAuthority.CLOSED)"Conversa encerrada. Você pode consultar o histórico."
                    else "Não foi possível confirmar que a conversa aceita novos envios.")
                TextButton(enabled=!busy && visible,onClick={scope.launch{refresh()}},
                    modifier=Modifier.testTag("comms.authority.refresh")){Text("Verificar conversa")}
            }
            // Keep a staged session panel mounted during a temporary status read.
            // All new permission/signaling actions still require writeLease. A
            // confirmed closed conversation or route denial retires the panel.
            // Provider flags remain OFF; occupied/in-flight call behavior is a
            // separate staged runtime gate, not validated by ordinary offline tests.
            if(!accessDenied && s.terms==true && (textGateway==null || authority!=ChatWriteAuthority.CLOSED)) {
                val thread=s.thread!!
                key(engine,thread,stamp) {
                    voiceControls?.invoke(thread) {writeLease()!=null && engine.snapshot().thread==thread}
                }
            }
            LazyColumn(Modifier.weight(1f).testTag("chat.timeline"),state=timeline){
                if(s.mayLoadMessages)item(key="older-messages"){TextButton(onClick={scope.launch{refresh(true)}}){Text("Mensagens anteriores")}}
                items(s.messages,key={it.id}){m->
                    val file=service as? AndroidChatFiles
                    val validMedia=file!=null && !m.deleted && ChatMediaRules().ownedObject(m.mediaRef,m.thread,m.sender)!=null
                    val inlineAction=file is AndroidCommsGateway && m.kind=="audio"
                    // A pending Play click is tied to this exact composed row
                    // before any async sign/fetch. Exact row disposal, replacement
                    // or deletion retires that intent, even before prepare.
                    val rowAlive=remember(m.id,m.thread,m.sender,m.kind,m.mediaRef,m.deleted){java.util.concurrent.atomic.AtomicBoolean(true)}
                    DisposableEffect(rowAlive){onDispose{rowAlive.set(false)}}
                    val inline=privatePlay?.takeIf{validMedia && it.inlineStart!=null && samePrivateMediaMessage(it.message,m)}
                    ChatTimelineBubble(m,service.account,
                        showOpen=validMedia && inline==null,
                        openAllowed=current() && visible && !accessDenied && (!inlineAction || inlineVisible),
                        deleteAllowed=file!=null && ChatMediaRules().canDelete(m,service.account),
                        inlineAudioAction=inlineAction,
                        onOpen=open@{
                            if(file==null || !validMedia || !rowAlive.get() || !current() || !visible || accessDenied ||
                                (inlineAction && !inlineForeground.get()) ||
                                engine.snapshot().thread!=m.thread || engine.snapshot().messages.none{samePrivateMediaMessage(m,it)})return@open
                            if(file is AndroidCommsGateway){
                                closePrivatePlayback();play=null
                                val generation=playbackGeneration.get()
                                if(inlineAction)inlineRequestGeneration.set(generation)
                                val route={guard.currentRoute(stamp) && playbackGeneration.get()==generation &&
                                    (!inlineAction || (rowAlive.get() && inlineForeground.get()))}
                                val identityFence=if(durableText)checkNotNull(textCheckpoint)::matchesCapturedIdentity else null
                                scope.launch{
                                    var candidate:ChatPrivatePlayback?=null
                                    var published=false
                                    try{
                                        if(!awaitPrivateRelease(route)){
                                            if(route() && visible)notice="Reprodução anterior ainda não liberada."
                                            return@launch
                                        }
                                        val prepared=file.localPlayback(m,route,identityFence)
                                        candidate=prepared
                                        if(route() && visible && !accessDenied && engine.snapshot().thread==m.thread &&
                                            prepared.valid() && route() && visible && !accessDenied &&
                                            engine.snapshot().messages.any{samePrivateMediaMessage(m,it)}){
                                            if(ChatNativePlaybackProcess.fence.available()){
                                                privatePlay=ActivePrivateMedia(m,prepared,inlineAction);candidate=null;published=true
                                            }else notice="Reprodução anterior ainda não liberada."
                                        }
                                    }catch(e:CancellationException){throw e}
                                    catch(_:Exception){if(route() && visible)notice="Não foi possível abrir a mídia."}
                                    finally{
                                        candidate?.retire()
                                        if(inlineAction && !published)inlineRequestGeneration.compareAndSet(generation,-1)
                                    }
                                }
                            }else scope.launch{try{val url=file.playback(m);if(current() && engine.snapshot().thread==m.thread && !accessDenied)play=url to m.kind}catch(e:CancellationException){throw e}catch(_:Exception){if(current())notice="Não foi possível abrir a mídia."}}
                        },onDelete={
                            if(file!=null && current() && visible && !accessDenied && engine.snapshot().thread==m.thread && ChatMediaRules().canDelete(m,service.account)){
                                if(privatePlay?.let{samePrivateMediaMessage(it.message,m)}==true)closePrivatePlayback()
                                confirmDelete=m
                            }
                        },inlineMedia={
                            if(inline!=null)key(inline){
                                DisposableEffect(inline){onDispose{
                                    inline.retire()
                                    if(privatePlay===inline)closePrivatePlayback()
                                }}
                                PlayPrivateMedia(inline.payload,inline.inlineStart){if(privatePlay===inline)closePrivatePlayback()}
                            }
                        })
                    }}
            if(s.terms==false)TextButton(onClick={showTerms=true}){Text("Ler os termos para conversar")}
            if(!accessDenied && service is AndroidChatFiles && activeCaptureHost.get()===captureHost)key(engine,s.thread,privateEpoch,attachmentEpoch,captureHost){
                val formEpoch=attachmentEpoch
                val headValue=authorityHead
                val local=localAttachment
                val captureHead=remember(engine,formEpoch,stamp,headValue,local,writable,visible,captureHost){
                    if(captureHost==null || headValue==null || local==null || !writable || !visible)null
                    else ChatCameraHeadAdmission(headValue,{guard.currentHead(stamp,headValue)},local)
                }
                val cameraConfig=captureHost?.takeIf{activeCaptureHost.get()===it}?.let{host->
                    ChatCameraUiInput(host.cameraPort,host.lifecycle,cameraWitness,captureHead,
                        terminallyClosed=authority==ChatWriteAuthority.CLOSED || s.terms==false || accessDenied)
                }
                FilePicker(context,s.thread!!,service.account,service,writable,visible,
                    verifyEnabled=s.terms==true && visible,writeLease=::writeLease,authorityHead=authorityHead,
                    localPreparationLease={
                        if(writeLease()==null)null
                        else if(textGateway==null)ChatLocalAttachmentPermit{true}
                        else localAttachment
                    },
                    readLease={if(current() && visible && !accessDenied)({guard.currentRoute(stamp)}) else null},
                    identityCurrent=if(durableText)checkNotNull(textCheckpoint)::matchesCapturedIdentity else null,
                    pickerCurrent={attachmentGeneration.get()==formEpoch && activeCaptureHost.get()===captureHost},selectionFixture=cameraConfig?.let{captureHost?.selectionFixture},
                    cameraUi=cameraConfig,boundVoiceFactory=cameraConfig?.let{captureHost?.voiceFactory},
                    galleryLaunchPort=cameraConfig?.let{captureHost?.galleryPort},typedAttachmentSheet=true){refresh()}
            }
            if(durableText && checkpointFailed && !accessDenied)TextButton(enabled=!busy,onClick={scope.launch{refresh()}},
                modifier=Modifier.testTag("comms.text-recovery-refresh")){Text("Tentativa local indisponível. Verificar novamente")}
            OutlinedTextField(value=if(durableText && !checkpointReady)"" else text,onValueChange={text=it},
                enabled=writable && s.pending==null && checkpointReady,label={Text("Sua mensagem")},modifier=Modifier.fillMaxWidth())
            if(durableText && checkpointReady && s.pending!=null)TextButton(enabled=!busy,onClick={discardText=true},
                modifier=Modifier.testTag("comms.text-discard")){Text("Descartar tentativa local")}
            val verifyOnly=durableText && !writable && s.pending!=null && s.terms==true && visible && !accessDenied && checkpointReady
            Button(enabled=!busy && ((writable && checkpointReady && (s.pending!=null || text.isNotBlank())) || verifyOnly),onClick={
                if(verifyOnly){scope.launch{refresh()};return@Button}
                val permit=writeLease() ?: return@Button
                val p=engine.retry()?:engine.prepareSend(text,UUID.randomUUID().toString());sync()
                if(p==null)notice="Digite de 1 a 4.000 caracteres." else {busy=true;scope.launch {
                    var savedForDispatch=!durableText
                    try {
                        val ack=if(durableText){
                            val checkpoint=checkNotNull(textCheckpoint);val gateway=checkNotNull(textGateway)
                            // Durable storage must acknowledge before any attempt can be dispatched.
                            check(checkpoint.retain(p){guard.currentRoute(stamp)})
                            savedForDispatch=true
                            gateway.sendCheckpointedText(p,{permit() && checkpoint.stillAdmitted()},checkpoint::matchesIdentity)
                        }else if(textGateway!=null)textGateway.sendScoped(p,permit) else service.send(p)
                        if(!current())return@launch
                        if(ack!=null){
                            // Exact server proof retires the local receipt before showing success.
                            if(durableText)check(checkNotNull(textCheckpoint).discard(p){guard.currentRoute(stamp)})
                            if(current() && (engine.confirm(p,ack)||engine.snapshot().pending==null)){
                                if(engine.snapshot().thread==p.thread)text=""
                            }else if(current())notice="Envio não confirmado."
                        }else notice="Envio não confirmado. Tente novamente."
                    }
                    catch(e:CancellationException){if(!current())throw e else if(durableText){checkpointReady=false;checkpointFailed=true}}
                    catch(_:ChatWriteUnavailable){if(current()){authority=ChatWriteAuthority.UNKNOWN;authorityHead=null;localAttachment=null;cameraWitness=null;notice="Conversa indisponível para novos envios. Verifique a conversa."}}
                    catch(_:ChatReadDenied){
                        if(current() && durableText){
                            val erased=try{textCheckpoint?.retire() ?: true}catch(_:Exception){false}
                            if(current()){engine.retirePrivate();forgetPrivateUi();accessDenied=true;sync();notice=if(erased)"Sem acesso. Toque para tentar novamente." else "Sem acesso. Limpeza local não confirmada."}
                        }else if(current())notice="Envio não confirmado. Tente novamente."
                    }
                    catch(_:Exception){if(current())notice=if(savedForDispatch)"Envio não confirmado. Tente novamente." else "Tentativa local não guardada. Nenhum novo envio foi iniciado."}finally{if(current()){busy=false;sync()}}
                }}
            }){Text(if(verifyOnly)"Verificar mensagem" else if(s.pending!=null)"Tentar novamente" else "Enviar")}
        }
        if(notice.isNotBlank()) TextButton(enabled=!adminBusy && !selecting,onClick={scope.launch{refresh()}}){Text(notice)}
    }
}
