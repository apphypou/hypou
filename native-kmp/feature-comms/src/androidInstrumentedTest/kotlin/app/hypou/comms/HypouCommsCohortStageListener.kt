package app.hypou.comms

import android.os.Build
import android.util.Log
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CancellationException
import org.junit.runner.Description
import org.junit.runner.Result
import org.junit.runner.notification.Failure
import org.junit.runner.notification.RunListener

/** Test APK only. Stock JUnit result is untouched. Fixed diagnostic categories
 * never include throwable messages, causes, stack traces or foreign test IDs. */
class HypouCommsCohortStageListener:RunListener() {
    private val target="app.hypou.comms.kmp.test"
    private val expectedSelector="app.hypou.comms.AndroidBulkArchiveProof#selectionExcludesNewHypesAndOnlyExplicitConfirmationDispatches,app.hypou.comms.AndroidDetailArchiveProof#backDuringHeldArchivePrecheckCannotDispatchOrPublishLateReceipt,app.hypou.comms.AndroidDetailArchiveProof#changedOrUnknownMembershipStatusBeforeConfirmationNeverWritesArchive,app.hypou.comms.AndroidDetailArchiveProof#closedDetailArchivesOnlyAfterExplicitConfirmationAndExactReceipt,app.hypou.comms.AndroidDetailArchiveProof#exactCurrentStatusDenialRetiresPrivateDetailWithoutArchiveWrite,app.hypou.comms.AndroidDetailArchiveProof#replacementSessionForSameOwnerDropsLateArchiveAndKeepsCurrentDetail,app.hypou.comms.AndroidDetailArchiveProof#unconfirmedArchiveStaysInDetailAndManualRecheckDoesNotDuplicateWrite,app.hypou.comms.AndroidInboxEmptyDiscoveryTest#directThreadNeverExposesEmptyInboxDiscoveryUntilExplicitBack,app.hypou.comms.AndroidInboxEmptyDiscoveryTest#explicitDiscoveryOnlyAfterFreshActiveEmptyAndNeverArchiveErrorOrDenial,app.hypou.comms.AndroidInboxEmptyDiscoveryTest#obsoleteActiveEmptyReceiptCannotCreateDiscoveryInArchivedScope,app.hypou.comms.AndroidInboxProof#consentRequiresCorrectOwnerAndValidTimestamp,app.hypou.comms.AndroidInboxProof#privateInboxPreviewReadAndRevocation,app.hypou.comms.AndroidMissedCallHistoryProof#inboxRouteShowsReadOnlyMissedCallAndReturnsToInbox,app.hypou.comms.AndroidMissedCallHistoryProof#unavailableRetryAndInactiveRouteAreDistinctFromEmpty,app.hypou.comms.AndroidNewHypeProof#atomicOpeningPermitStopsConnectionAndBodyDispatchWhenRouteRetiresOnIo,app.hypou.comms.AndroidNewHypeProof#backDuringHeldMembershipCannotDispatchMarker,app.hypou.comms.AndroidNewHypeProof#classifierRequiresExplicitNullsAndAcceptedStatus,app.hypou.comms.AndroidNewHypeProof#directHostRouteDoesNotMarkOpeningWithoutKnownHypeTap,app.hypou.comms.AndroidNewHypeProof#failedReadReceiptDoesNotMarkOrImplicitlyRetryOpening,app.hypou.comms.AndroidNewHypeProof#membershipFreshAcceptedAndExactPersonalReceiptGateOneWrite,app.hypou.comms.AndroidNewHypeProof#newHypeMovesToOrdinaryInboxOnlyAfterExplicitTapAndConfirmedOpening,app.hypou.comms.AndroidNewHypeProof#replacementOwnerCannotWriteAfterPriorMembershipRead,app.hypou.comms.AndroidNewHypeProof#retiredRouteCallbackAfterEitherFreshReadCannotDispatchWrite,app.hypou.comms.ChatMessageReadabilityUiTest#onlyCanonicalOwnRowsShowSentOrValidReadAndInvalidClockIsNotInvented,app.hypou.comms.ChatMessageReadabilityUiTest#realConversationUsesExistingOneItemPerMessageAndNoExtraRequestsFromPresentation,app.hypou.comms.ChatMessageReadabilityUiTest#renderedBubblesDistinguishOwnPeerSystemDeletedAndExactReadStatus,app.hypou.comms.ChatTimelineUiTest#olderPagePreservesPriorBoundaryAndNewConversationStartsAtOwnTail,app.hypou.comms.ChatTimelineUiTest#opensLatestAndFollowsNewMessageOnlyAtTail,app.hypou.comms.CommsUIProof#archiveAndModerationRequireUserActions,app.hypou.comms.CommsUIProof#permissionCancelAndExplicitSendAreSeparate,app.hypou.comms.CommsUIProof#signingOutDiscardsStagedAudioWithoutSendingItToEitherAccount,app.hypou.comms.CommsUIProof#stalePermissionAfterBackgroundCannotStartCapture,app.hypou.comms.CommsUIProof#uncertainAudioVerificationIsReadOnlyAndExplicitRetryReusesOriginalRequest,app.hypou.comms.CommsUIProof#uncertainPhotoAndVideoVerificationNeverPostsAgain"
    private val methods=mapOf(
        "app.hypou.comms.AndroidBulkArchiveProof#selectionExcludesNewHypesAndOnlyExplicitConfirmationDispatches" to "Q001",
        "app.hypou.comms.AndroidDetailArchiveProof#backDuringHeldArchivePrecheckCannotDispatchOrPublishLateReceipt" to "Q002",
        "app.hypou.comms.AndroidDetailArchiveProof#changedOrUnknownMembershipStatusBeforeConfirmationNeverWritesArchive" to "Q003",
        "app.hypou.comms.AndroidDetailArchiveProof#closedDetailArchivesOnlyAfterExplicitConfirmationAndExactReceipt" to "Q004",
        "app.hypou.comms.AndroidDetailArchiveProof#exactCurrentStatusDenialRetiresPrivateDetailWithoutArchiveWrite" to "Q005",
        "app.hypou.comms.AndroidDetailArchiveProof#replacementSessionForSameOwnerDropsLateArchiveAndKeepsCurrentDetail" to "Q006",
        "app.hypou.comms.AndroidDetailArchiveProof#unconfirmedArchiveStaysInDetailAndManualRecheckDoesNotDuplicateWrite" to "Q007",
        "app.hypou.comms.AndroidInboxEmptyDiscoveryTest#directThreadNeverExposesEmptyInboxDiscoveryUntilExplicitBack" to "Q008",
        "app.hypou.comms.AndroidInboxEmptyDiscoveryTest#explicitDiscoveryOnlyAfterFreshActiveEmptyAndNeverArchiveErrorOrDenial" to "Q009",
        "app.hypou.comms.AndroidInboxEmptyDiscoveryTest#obsoleteActiveEmptyReceiptCannotCreateDiscoveryInArchivedScope" to "Q010",
        "app.hypou.comms.AndroidInboxProof#consentRequiresCorrectOwnerAndValidTimestamp" to "Q011",
        "app.hypou.comms.AndroidInboxProof#privateInboxPreviewReadAndRevocation" to "Q012",
        "app.hypou.comms.AndroidMissedCallHistoryProof#inboxRouteShowsReadOnlyMissedCallAndReturnsToInbox" to "Q013",
        "app.hypou.comms.AndroidMissedCallHistoryProof#unavailableRetryAndInactiveRouteAreDistinctFromEmpty" to "Q014",
        "app.hypou.comms.AndroidNewHypeProof#atomicOpeningPermitStopsConnectionAndBodyDispatchWhenRouteRetiresOnIo" to "Q015",
        "app.hypou.comms.AndroidNewHypeProof#backDuringHeldMembershipCannotDispatchMarker" to "Q016",
        "app.hypou.comms.AndroidNewHypeProof#classifierRequiresExplicitNullsAndAcceptedStatus" to "Q017",
        "app.hypou.comms.AndroidNewHypeProof#directHostRouteDoesNotMarkOpeningWithoutKnownHypeTap" to "Q018",
        "app.hypou.comms.AndroidNewHypeProof#failedReadReceiptDoesNotMarkOrImplicitlyRetryOpening" to "Q019",
        "app.hypou.comms.AndroidNewHypeProof#membershipFreshAcceptedAndExactPersonalReceiptGateOneWrite" to "Q020",
        "app.hypou.comms.AndroidNewHypeProof#newHypeMovesToOrdinaryInboxOnlyAfterExplicitTapAndConfirmedOpening" to "Q021",
        "app.hypou.comms.AndroidNewHypeProof#replacementOwnerCannotWriteAfterPriorMembershipRead" to "Q022",
        "app.hypou.comms.AndroidNewHypeProof#retiredRouteCallbackAfterEitherFreshReadCannotDispatchWrite" to "Q023",
        "app.hypou.comms.ChatMessageReadabilityUiTest#onlyCanonicalOwnRowsShowSentOrValidReadAndInvalidClockIsNotInvented" to "Q024",
        "app.hypou.comms.ChatMessageReadabilityUiTest#realConversationUsesExistingOneItemPerMessageAndNoExtraRequestsFromPresentation" to "Q025",
        "app.hypou.comms.ChatMessageReadabilityUiTest#renderedBubblesDistinguishOwnPeerSystemDeletedAndExactReadStatus" to "Q026",
        "app.hypou.comms.ChatTimelineUiTest#olderPagePreservesPriorBoundaryAndNewConversationStartsAtOwnTail" to "Q027",
        "app.hypou.comms.ChatTimelineUiTest#opensLatestAndFollowsNewMessageOnlyAtTail" to "Q028",
        "app.hypou.comms.CommsUIProof#archiveAndModerationRequireUserActions" to "Q029",
        "app.hypou.comms.CommsUIProof#permissionCancelAndExplicitSendAreSeparate" to "Q030",
        "app.hypou.comms.CommsUIProof#signingOutDiscardsStagedAudioWithoutSendingItToEitherAccount" to "Q031",
        "app.hypou.comms.CommsUIProof#stalePermissionAfterBackgroundCannotStartCapture" to "Q032",
        "app.hypou.comms.CommsUIProof#uncertainAudioVerificationIsReadOnlyAndExplicitRetryReusesOriginalRequest" to "Q033",
        "app.hypou.comms.CommsUIProof#uncertainPhotoAndVideoVerificationNeverPostsAgain" to "Q034"
    )
    private var nonce:String?=null
    private var emissions=0

    private fun caseId(d:Description?)=if(d!=null && d.className!=null && d.methodName!=null)methods[d.className+"#"+d.methodName] else null
    private fun emit(phase:String,category:String="NONE",id:String="NONE"){
        val n=nonce ?:return
        if(++emissions>132)return
        try{Log.i("HypouCommsCohortStageDiag","v1:"+n+":"+target+":"+phase+":"+category+":"+id)}
        catch(_:Throwable){/* observation only */}
    }
    private fun observe(block:()->Unit){try{block()}catch(_:Throwable){/* observation only */}}
    // Direct top-level class identity only. Never emit class names, Throwable
    // messages, causes or stack text. Fixed labels retain unknowns as held.
    private fun kind(e:Throwable?) : String {
        val named=when(e?.javaClass?.name){
            "java.lang.RuntimeException"->"RUNTIME_EXACT"
            "androidx.compose.ui.test.BeginningOfCascadingComposeErrors"->"COMPOSE_CASCADE_HEADER"
            "androidx.compose.ui.test.AndroidComposeUiTestTimeoutException"->"ANDROID_COMPOSE_TIMEOUT"
            "androidx.compose.ui.test.junit4.android.ComposeNotIdleException"->"COMPOSE_NOT_IDLE"
            "androidx.compose.ui.test.android.PixelCopyException"->"PIXEL_COPY"
            "androidx.test.espresso.PerformException"->"ESPRESSO_PERFORM"
            "androidx.test.espresso.NoMatchingViewException"->"ESPRESSO_NO_VIEW"
            "androidx.test.espresso.AmbiguousViewMatcherException"->"ESPRESSO_AMBIGUOUS_VIEW"
            "androidx.test.espresso.AppNotIdleException"->"ESPRESSO_NOT_IDLE"
            "androidx.test.espresso.NoMatchingRootException"->"ESPRESSO_NO_ROOT"
            "androidx.test.espresso.IdlingResourceTimeoutException"->"ESPRESSO_IDLING_TIMEOUT"
            else->null
        }
        if(named!=null)return named
        return when(e){
        null->"NO_THROWABLE"
        is ComposeTimeoutException->"COMPOSE_TIMEOUT"
        is AssertionError->"ASSERTION"
        is CancellationException->"CANCELLATION"
        is VerifyError->"VERIFY_ERROR"
        is NoSuchMethodError->"NO_SUCH_METHOD_ERROR"
        is NoClassDefFoundError->"NO_CLASS_DEF_ERROR"
        is IncompatibleClassChangeError->"INCOMPATIBLE_CLASS_CHANGE_ERROR"
        is LinkageError->"OTHER_LINKAGE"
        is IllegalStateException->"ILLEGAL_STATE"
        is IllegalArgumentException->"ILLEGAL_ARGUMENT"
        is NullPointerException->"NULL_POINTER"
        is SecurityException->"SECURITY"
        is OutOfMemoryError->"OUT_OF_MEMORY"
        is RuntimeException->"RUNTIME_OTHER_SUBTYPE"
        is Error->"ERROR"
        else->"OTHER"
        }
    }
    override fun testRunStarted(description:Description?){
        observe{
            HypouCommsFocusedProbe.stop();nonce=null;emissions=0
            val i=InstrumentationRegistry.getInstrumentation()
            val args=InstrumentationRegistry.getArguments()
            val n=args.getString("hypouOwnedCommsCohortStageDiagnostic")?:return@observe
            val selected=args.getString("class")?:return@observe
            if(selected!=expectedSelector)return@observe
            if(!Regex("[0-9a-f]{32}").matches(n) || args.getString("hypouOwnedCommsDiagnostic")!=n ||
                args.getString("hypouOwnedCommsExitDiagnostic")!="1" || args.containsKey("hypouOwnedCommsTypedDiagnostic") ||
                args.getString("listener")!="app.hypou.comms.HypouCommsCohortStageListener" ||
                Build.VERSION.SDK_INT!=35 || Build.HARDWARE !in setOf("ranchu","goldfish") ||
                i.context.packageName!=target || i.targetContext.packageName!=target)return@observe
            nonce=n
            emit("READY")
        }
    }
    private fun methodEvent(phase:String,d:Description?,category:String="NONE"){
        val id=caseId(d)
        if(id!=null)emit(phase,category,id) else emit("UNEXPECTED_TEST")
    }
    override fun testStarted(description:Description?){observe{
        methodEvent("TEST_STARTED",description)
        val id=caseId(description)
        if(nonce!=null && id!=null)HypouCommsFocusedProbe.start(id){stage->emit("STAGE",stage,id)}
    }}
    override fun testFailure(failure:Failure?){observe{methodEvent("TEST_FAILURE",failure?.description,kind(failure?.exception))}}
    override fun testAssumptionFailure(failure:Failure?){observe{methodEvent("ASSUMPTION",failure?.description)}}
    override fun testIgnored(description:Description?){observe{methodEvent("IGNORED",description)}}
    override fun testFinished(description:Description?){observe{HypouCommsFocusedProbe.stop();methodEvent("TEST_FINISHED",description)}}
    override fun testRunFinished(result:Result?){observe{
        HypouCommsFocusedProbe.stop()
        val p=when{
            result==null || result.runCount!=methods.size || result.ignoreCount!=0 || result.assumptionFailureCount!=0 -> "RUN_OTHER_HELD"
            result.failureCount==0 -> "RUN_EXACT_CLASS_PASS"
            result.failureCount in 1..methods.size -> "RUN_EXACT_CLASS_FAIL"
            else -> "RUN_OTHER_HELD"
        }
        emit(p)
    }}
}

