"""One isolated combined Android media QA run. Never validates ordinary 860/878."""
import hashlib, json, os, re, runpy, subprocess, sys, time
from pathlib import Path
from xml.etree import ElementTree as ET

PARENT="b50a67c11da32ae8f837e386ce09aa88c74ba412"
BRANCH="refs/heads/kmp-native/android-media-private-playback"
FULL_SHA="251e30186e72986ebce0104bc4de75bc0a783d595dfa51054b28af2e504256f8"
TARGET_SHA="d37741e383f00b951933e802feef8de8775c6f977525c6826ec6a8f582590679"
FULL_COUNTS={"androidApp":33,"feature-account":32,"feature-comms":49,"feature-explore":55,"feature-market":78}
ORDER=("feature-comms",)
ADDED={"feature-comms":["app.hypou.comms.ChatCameraLocalCallerProof#explicitCaptureBuildsOneScopedIntentOnly","app.hypou.comms.ChatCameraLocalCallerProof#sameUidSyntheticResultPreparesOnlyAfterExplicitEligibilityAndDeletesBeforePublication","app.hypou.comms.ChatCameraLocalCallerProof#cancelledResultAndReplayedCallbackCannotTouchReplacement","app.hypou.comms.ChatCameraLocalCallerProof#retiredOwnerCannotReopenOrPublishLateResult","app.hypou.comms.ChatCameraLocalCallerProof#deadlineAndUnexpectedSecondBackgroundDiscardOutputs","app.hypou.comms.ChatCameraLocalCallerProof#providerRootAndContractRejectUnscopedUris","app.hypou.comms.ChatCameraLocalCallerProof#exactProcessRootFencePreventsSecondCallerAndReleasesAfterCleanup","app.hypou.comms.ChatAttachmentSelectionUiProof#deferredOpaqueSelectionWaitsForFreshForegroundHeadAndOnlyExplicitSendWrites","app.hypou.comms.ChatAttachmentSelectionUiProof#cancellationInvalidUriAndRemovedDeferredSelectionNeverOpenLocalInput","app.hypou.comms.ChatAttachmentSelectionUiProof#oldOwnerCallbackCannotReturnSelectionToReplacementForm","app.hypou.comms.ChatAttachmentSelectionUiProof#credentialRetirementDuringActualBoundedReadClosesAndCannotStageOrSend","app.hypou.comms.ChatAttachmentSelectionUiProof#ownerDisposalDuringHeldImageTransformWipesUnpublishedBytesAndNeverRestoresSelection","app.hypou.comms.ChatAttachmentSelectionUiProof#ambiguousSelectedVideoVerificationIsReadOnlyAndNeverPostsAgain","app.hypou.comms.ChatCameraSelectionCoordinatorProof#returnedCaptureRequiresNewHeadAndDistinctLocalPermitAfterDelegatedStop","app.hypou.comms.ChatCameraSelectionCoordinatorProof#refreshedHeadCannotAdoptCaptureFromRotatedCredential","app.hypou.comms.ChatCameraSelectionCoordinatorProof#staleAndroidXResultCannotAdoptReplacementAndImmediateResultIsNotOverwritten","app.hypou.comms.ChatCameraSelectionCoordinatorProof#suspendedStartAndBackgroundCannotCloseAReplacement","app.hypou.comms.ChatCameraSelectionCoordinatorProof#secondStopAndDeadlineRetireExactOutputBeforeLateResult","app.hypou.comms.ChatCameraSelectionCoordinatorProof#routeRetirementAfterActualPreparationWipesUnpublishedBytes","app.hypou.comms.ChatCameraSelectionCoordinatorProof#publicationRefusalWipesPreparedBytesAfterRawDeletion","app.hypou.comms.ChatCameraSelectionCoordinatorProof#registrationCleanupHoldCannotPrepareOrAcceptAnotherLaunch","app.hypou.comms.ChatCameraSelectionCoordinatorProof#registrationTimeUnexpectedResultNeverLaunchesOrPublishes","app.hypou.comms.ChatAttachmentNativeMetadataProof#silentAudioReadsOnceAndPreservesExactPayload","app.hypou.comms.ChatAttachmentNativeMetadataProof#silentColorVideoReadsOnceAndPreservesExactPayload","app.hypou.comms.ChatAttachmentNativeMetadataProof#audioDeclaredAsVideoIsNotPublished","app.hypou.comms.ChatAttachmentNativeMetadataProof#videoDeclaredAsAudioIsNotPublished","app.hypou.comms.ChatAttachmentSelectionUiProof#removedDraftAndConfirmedSendWipeTheirExactOwnedPayloads","app.hypou.comms.ChatAttachmentSelectionUiProof#disposalRetiresSelectedDraftButCannotWipeReplacement","app.hypou.comms.ChatAttachmentSelectionUiProof#disposalDuringHeldUploadDefersWipeButNeverPublishesOldReceipt","app.hypou.comms.ChatAttachmentSelectionUiProof#lateDeniedUploadFromDisposedFormDoesNotRefreshReplacement","app.hypou.comms.BoundVoiceCaptureUiProof#synchronousInterruptionCannotRestoreRecordingOrPublish","app.hypou.comms.BoundVoiceCaptureUiProof#stalePermissionCannotStartReplacementVoiceOrCompetingCamera","app.hypou.comms.BoundVoiceCaptureUiProof#heldCleanupAfterExplicitFinishWipesBufferAndBlocksGalleryCameraUntilRetry","app.hypou.comms.BoundVoiceCaptureUiProof#explicitFinishHandsOneExactLocalDraftAfterCleanupAndPermissionThrowRecovers","app.hypou.comms.AndroidChatWriteAuthorityProof#cameraIdentitySurvivesOnlyExpectedHeadRenewalAndNeverRefreshesCredentials","app.hypou.comms.AndroidChatWriteAuthorityProof#cameraIdentityRetirementInFlightCannotRearmOldFormOrIdentity","app.hypou.comms.AndroidChatWriteAuthorityProof#cameraWitnessRequiresOpenStatusExactLocalValidatorAndExplicitFormIdentity","app.hypou.comms.AndroidChatWriteAuthorityProof#cameraWitnessPreservesCancellationAndOptionalCallbackFailureDoesNotBroadenAuthority","app.hypou.comms.ChatAttachmentSelectionUiProof#configuredCameraStagesSameUidPhotoAfterExplicitGestureAndNewHead","app.hypou.comms.ChatAttachmentSelectionUiProof#configuredCameraAndGalleryClaimsExcludeEachOtherUntilExplicitCleanup","app.hypou.comms.ChatAttachmentSelectionUiProof#replacedConfiguredCameraFormRetiresExactOutputAndCannotAdoptLateResult","app.hypou.comms.ChatAttachmentSelectionUiProof#sharedConfiguredVoiceCameraGalleryUseOneExactAdmissionScope","app.hypou.comms.ChatAttachmentSelectionUiProof#configuredFormWithoutSyntheticGalleryOrWithReplacedPortNeverLaunchesThem","app.hypou.comms.AndroidPrivateVoiceReadinessProof#exactFdGeneratedBytesReadOnceAndDeletionCannotTouchReplacement","app.hypou.comms.AndroidPrivateVoiceReadinessProof#sameNameReplacementIsNeverReadOrUnlinkedAndReservationHolds","app.hypou.comms.AndroidPrivateVoiceReadinessProof#startupSweepsOnlyExactGeneratedOrphansAndNeverReturnsTheirBytes","app.hypou.comms.AndroidPrivateVoiceReadinessProof#startupRefusesSymlinkAndNeverTouchesOutsideTarget","app.hypou.comms.AndroidPrivateVoiceReadinessProof#fakeAndroidRegistryRetainsExactPendingOperationUntilItsResultWithoutStartingMic","app.hypou.comms.ChatGallerySelectionExchangeProof#logicalRetirementKeepsExactRegistrationUntilLateResultAndNeverAdoptsUri","app.hypou.comms.ChatGallerySelectionExchangeProof#prematureRegistrationCallbackCannotBelongToNotYetLaunchedRequest","app.hypou.comms.ChatGallerySelectionExchangeProof#throwingLaunchIsUncertainAndRequiresExactResultBeforeRelease","app.hypou.comms.ChatGallerySelectionExchangeProof#exactOldResultCannotRetireReplacementArbiterClaim","app.hypou.comms.ChatGallerySelectionExchangeProof#unregisterFailureRetainsExactRegistrationUntilExplicitRetry","app.hypou.comms.ChatGallerySelectionExchangeProof#invalidSchemeIsAnExactReturnedCancellationNotAStreamAdmission","app.hypou.comms.ChatGallerySelectionExchangeProof#registrationFailureWithoutExactHandleRemainsHeldWithoutInventedCleanup","app.hypou.comms.ChatGallerySelectionExchangeProof#throwingCurrentPredicateFailsClosedAndRetiresExactObservedResult","app.hypou.comms.ChatGallerySelectionExchangeProof#cancelledCurrentPredicatePreservesCancellationAndRetiresObservedResult","app.hypou.comms.ChatGallerySelectionExchangeProof#throwingResultConsumerCannotLeaveClaimOrReplayOldUri","app.hypou.comms.ChatAttachmentSelectionUiProof#retiredExternalGalleryHoldsSharedCaptureUntilExactLateResultThenNeverAdoptsIt","app.hypou.comms.ChatAttachmentSelectionUiProof#returnedExternalGalleryCancellationReleasesExactClaimWithoutAnyContentRead","app.hypou.comms.ChatAttachmentSelectionUiProof#throwingExternalGalleryLaunchRemainsHeldUntilExactResultNotListenerUnregister","app.hypou.comms.AndroidPrivateVoiceReadinessProof#oversizedSparseOutputFailsBeforeAllocatingReturnedBytesAndDiscardsExactInode","app.hypou.comms.AndroidPrivateVoiceReadinessProof#exactCompletedAacAudioMetadataReturnsOnlySamePrivateBytes","app.hypou.comms.AndroidPrivateVoiceReadinessProof#exactCompletedVideoMetadataCannotPublishVoiceDraft","app.hypou.comms.AndroidPrivateVoiceReadinessProof#oversizedPrivateVoiceCannotReachNativeMetadataReaders","app.hypou.comms.AndroidPrivateVoiceReadinessProof#twoRealAacTracksCannotBePublishedAsSingleVoiceRecording","app.hypou.comms.ChatPrivatePlaybackProof#exactSignedObjectRejectsExternalOriginWrongPathDuplicateTokenAndFragment","app.hypou.comms.ChatPrivatePlaybackProof#boundedExactGeneratedPayloadUsesOneNonredirectGetAndRetiresOwnedBytes","app.hypou.comms.ChatPrivatePlaybackProof#redirectWrongMimeEncodingAndOversizeNeverOpenBodyOrRetry","app.hypou.comms.ChatPrivatePlaybackProof#credentialOrRouteRetiredDuringReadClosesAndWipesScratch","app.hypou.comms.ChatPrivatePlaybackProof#declaredSizeMismatchCannotPublishEvenThoughReadEndedCleanly","app.hypou.comms.ChatPrivatePlaybackUiProof#generatedSilentAudioPreparesLocallyPlaysOnlyOnExplicitTapAndReleasesOwnedBuffer","app.hypou.comms.ChatPrivatePlaybackUiProof#generatedColorVideoUsesLocalSurfaceAndReleasesAfterExplicitPlayback","app.hypou.comms.ChatPrivatePlaybackUiProof#generatedImageDecodedLocallyAndRetiredOnClose","app.hypou.comms.ChatPrivatePlaybackUiProof#revokedLocalCredentialClosesExactPreparedPayloadWithoutStartingPlayback","app.hypou.comms.ChatPrivatePlaybackUiProof#retiredViewerCallbackCannotCloseOrWipeReplacementPayload","app.hypou.comms.ChatTimelineBubbleProof#ownTextPreservesCaptionReadStatusAndExplicitDelete","app.hypou.comms.ChatTimelineBubbleProof#typedMediaCardsAreExplicitAndNeverFabricateAudioDurationOrPreview","app.hypou.comms.ChatTimelineBubbleProof#deletedAndInvalidMediaNeverExposeOpenOrDeleteActions","app.hypou.comms.ChatAttachmentSelectionUiProof#typedAttachmentSheetDoesNotLaunchUntilChoiceAndRejectsMismatchedDeclaredMimeBeforeOpening","app.hypou.comms.ChatAttachmentSelectionUiProof#typedPhotoChoiceStagesOnlySelectedMimeAndRequiresExplicitSend","app.hypou.comms.ChatAttachmentSelectionUiProof#typedSheetCancelNeverClaimsOrLaunchesGallery","app.hypou.comms.ChatPrivatePlaybackUiProof#fullscreenPhotoPinchChangesRealZoomAndKeepsExplicitClose","app.hypou.comms.AndroidChatWriteAuthorityProof#configuredHostRefreshAdmitsFreshCameraHeadWithoutWideningOldHeadOrAutoSend","app.hypou.comms.AndroidChatWriteAuthorityProof#configuredHostClosedStatusRetiresPendingCameraAndLateResultIsInert","app.hypou.comms.AndroidChatWriteAuthorityProof#configuredHostReplacementRetiresOldCaptureAndCannotUseOldVoiceFactory","app.hypou.comms.AndroidPrivatePlaybackHostProof#typedHostTapSignsExactObjectOnceAndShowsOwnedLocalImageNotRemoteViewer","app.hypou.comms.AndroidPrivatePlaybackHostProof#routeRetiredDuringBoundedLocalDownloadWipesScratchAndCannotOpenOldViewer","app.hypou.comms.AndroidChatCrossActivityLifecycleProof#defaultOffCompositionNeverSuppliesNativeActivityCaptureHost","app.hypou.comms.AndroidChatCrossActivityLifecycleProof#realActivityStopAndCameraRegistryReturnRequireFreshHeadBeforeGeneratedJpegCanPublish","app.hypou.comms.AndroidChatCrossActivityLifecycleProof#realGalleryResultDeliveredAcrossActivityStopThenFreshHeadAdmitsOnlyGeneratedSilentAudio","app.hypou.comms.AndroidChatCrossActivityLifecycleProof#retiredRealGalleryResultOnlyCompletesExactOldRegistrationWithoutReadingAudio"]}
CLASSES=["app.hypou.comms.ChatCameraLocalCallerProof","app.hypou.comms.ChatAttachmentSelectionUiProof","app.hypou.comms.ChatCameraSelectionCoordinatorProof","app.hypou.comms.ChatAttachmentNativeMetadataProof","app.hypou.comms.BoundVoiceCaptureUiProof","app.hypou.comms.AndroidChatWriteAuthorityProof","app.hypou.comms.AndroidPrivateVoiceReadinessProof","app.hypou.comms.ChatGallerySelectionExchangeProof","app.hypou.comms.ChatPrivatePlaybackProof","app.hypou.comms.ChatPrivatePlaybackUiProof","app.hypou.comms.ChatTimelineBubbleProof","app.hypou.comms.AndroidPrivatePlaybackHostProof","app.hypou.comms.AndroidChatCrossActivityLifecycleProof"]
HOST_CASES={
  "app.hypou.comms.BoundVoicePermissionReceiptTest": [
    "pendingCleanupDoesNotUnregisterUntilExactResultAndNeverDeliversRetiredGrant",
    "unknownLaunchCannotBeTreatedAsCompletedByUnregister",
    "prematureRegistryResultCannotStartOrLaunchPermissionRequest",
    "unconfirmedUnregisterHoldsExactReferenceAndRetriesOnlyAfterObservedResult",
    "lateResultReleasesOnlyOriginalArbiterReservationAfterFormRetirement"
  ],
  "app.hypou.comms.BoundVoiceFinishTest": [
    "finishHandsExactBytesOnlyAfterCleanupAndMakesNewCaptureAvailable",
    "incompleteCleanupNeverHandsBytesAndBlocksGalleryCameraUntilExactRetry",
    "retirementDuringFinalizingWipesLateBytesAndDoesNotRetireNewCamera",
    "routeRetirementDuringFinishDiscardsBytesWithNoSendAuthority",
    "metadataHandleMustReleaseBeforeTemporaryFileDeletion",
    "staleRouteBetweenPermissionAndStartReleasesReservation",
    "throwingRouteAtExplicitFinishCleansExactRecorderWithoutReturningBytes",
    "cancelledRouteAtExplicitFinishRetainsFailedCleanupAndOriginalCancellation"
  ],
  "app.hypou.comms.ChatCaptureArbiterTest": [
    "excludesOtherKindsAndOtherScopesForEachKind",
    "delayedOldCallbackCannotCleanReplacement",
    "cleanupFailRetainsExclusionAndAllowsOnlyExactTicketToRetry",
    "retirementIsStickyAcrossAttemptsAndStaleScopeDoesNotRetireNewOne",
    "cancellationRetainsPermitButDoesNotSwallowOriginal",
    "reentrantCompletionCannotReopenScopeOrGetAReplacementDuringRelease",
    "reentrantScopeRetirementConfirmsCleanupOnlyNotContinuedAdmission",
    "foreignScopesAndTicketsNeverActOnArbiter",
    "unconfirmedRecorderReleaseDefersTemporaryFileAndPreservesExactHandles",
    "permissionUnregisterFailureDoesNotPreventStoppingRecorder",
    "unresolvedFileDeletionKeepsReplacementBlockedUntilConfirmed",
    "ledgerCannotRegisterTwiceOrAfterRetirement",
    "cancellationFromUnregisterStillAttemptsRecorderAndFileThenPropagates",
    "unconfirmedExtractorReleaseRetainsExactFileAndArbiterUntilRetry"
  ],
  "app.hypou.comms.VoiceButtonAttemptTest": [
    "synchronousInterruptionDoesNotRestoreRecordingAfterStartReturns",
    "throwingPermissionLaunchDoesNotStrandButtonWhenCleanupConfirmed",
    "unconfirmedLaunchCleanupBlocksAllModesAndStaleResultNeverStartsRecorder",
    "latePermissionCallbackCannotResolveAReplacementPermissionRequest",
    "lateInterruptionCannotCancelNewRecording",
    "retiringPendingPermissionMakesLaterGrantInert",
    "staleRouteCannotStartAfterUserGrant",
    "disposingIdleButtonDoesNotCancelAnotherCaptureSharingRoute",
    "routeOwnerMayRetireBeforeButtonWithoutFalseStrandedCleanup",
    "deniedPermissionNeverStartsRecorderAndDoesNotRetryImplicitly"
  ],
  "app.hypou.comms.ChatDraftPayloadTest": [
    "retireWithoutLoanWipesAndDeniesEveryLaterBorrow",
    "heldWriteKeepsExactBytesUntilLoanEndsThenWipes",
    "normalBorrowKeepsOwnedPayloadForExplicitReceiptFlow",
    "failedBorrowRetainsOnlyUntilExactFormRetires",
    "cancellationAfterRetireWipesBeforeCoroutineCompletes",
    "noSecondLoanCanBorrowCurrentOrReplacementPayload"
  ],
  "app.hypou.comms.ChatAttachmentLocalReadTest": [
    "rawMimeCapsMatchExistingImageVideoAudioLimits",
    "exactCapsReturnOnlyCurrentOwnedBytesAndCloseStream",
    "overCapProbesExactlyOneAdditionalByteAndNeverReturnsPayload",
    "highlyFragmentedShortReadsKeepExactOrderAcrossChunks",
    "invalidZeroNegativeOverreportedEmptyAndNullStreamsFailClosed",
    "retiredBeforeOpenDoesNotTouchProviderAndRetiredDuringOpenCloses",
    "ownerRouteGenerationAndCredentialRetirementDuringReadNeverReturnsBytes",
    "retireDuringCloseOrFinalHandoffRejectsCompletedBytes",
    "streamReadExceptionAndCloseExceptionBothRetireOwnedScratch",
    "canceledCoroutineAfterReadClosesAndDropsBytes",
    "jpegOutputOwnsOneCappedResultAndRejectsFurtherAccess",
    "jpegOverLimitOrInvalidRangeIsStickyAndEmptyCannotEscape"
  ],
  "app.hypou.comms.ChatAttachmentMetadataBytesTest": [
    "onlyExistingAudioVideoCapAndNonemptyBorrowAccepted",
    "randomReadsReturnExactRangeShortTailZeroAndEofWithoutMutatingBorrow",
    "malformedPositionRangeAndSizeRetireWithoutOutputAccess",
    "borrowedPayloadCannotAliasDestinationAndBeOverwritten",
    "alreadyRetiredWitnessCannotExposeLengthOrBytesOrRearm",
    "retirementOrExceptionDuringCopyRejectsAndWipesOnlyCopiedRange",
    "closeIsIdempotentDetachesBorrowButPreservesCallerOwnership"
  ],
  "app.hypou.comms.ChatAttachmentPrepareTest": [
    "audioVideoMetadataUsesTheExactSingleBoundedReadAndTransfersOnlyOwnedBytes",
    "imageReturnsOnlyNewBoundedCandidateAndRetiresRawBytes",
    "badSchemeMimeAndPreRetirementNeverOpenInput",
    "ownerRouteGenerationAndCredentialLossAtProviderBoundariesCloseAndHold",
    "retiredOrFailedTransformCannotPublishRawOrEncodedCandidate",
    "emptyOversizeOrAliasedImageOutputFailsClosedAndWipes",
    "promptCancellationBetweenIOCompletionAndCallerReturnWipesEncodedAndRaw",
    "exactLocalCredentialReplacementOnCallerReturnWipesCompletedAV"
  ],
  "app.hypou.comms.ChatCameraCaptureGateTest": [
    "noAllocationWithoutExplicitEligibleActionAndOneExactLaunch",
    "beforeLaunchRetiredForegroundOrExplicitCancelCleansExactTarget",
    "launchFailureAndFalseOrEmptyResultNeverPrepare",
    "successfulResultRevokesBeforePreparationAndFinishesOnlyAfterCleanup",
    "expectedDelegatedStopKeepsOnlyPendingResultButOtherStopRetiresPreparation",
    "closeOrOwnerRetirementIsStickyAndNoStaleCallbackCanRearm",
    "expiredExternalCaptureAndReturnedOrPreparingWorkCannotPublish",
    "ownerOrTimeChangeDuringCleanupRejectsOtherwisePreparedDraft",
    "unconfirmedGrantOrCleanupHoldsUntilExactDisposalAndDoesNotPublish",
    "forgedTicketAndPriorGenerationCannotClaimOrCompleteCurrentFile",
    "rootFenceBlocksReplacementAcrossDisposedGateUntilExactCleanup",
    "repeatedOldCleanupCannotReleaseReplacementRootToken",
    "oneRootCompletionCannotAffectOtherRootAndOnlyExactTokenCompletes",
    "disposedOldResourceNeverTouchesSameNameReplacementEvenOnRepeatedCalls",
    "cleanupRequiresBothOperationsAndKeepsExactTokenUntilRetry",
    "resourceWithoutExactActiveTokenCannotInvokeAnyRawOperation"
  ],
  "app.hypou.comms.ChatNativePlaybackFenceTest": [
    "uncertainReleaseBlocksReplacementUntilExactOldCleanupConfirms",
    "thrownReleaseRetainsExactOldTokenAndCannotCleanNewPlayer",
    "reentrantCleanupCannotClaimOrRetryOtherPlayer"
  ],
  "app.hypou.comms.LocalImageTransformTest": [
    "originalFitCannotPanBeyondImage",
    "limitsPanToActualFittedImageAndNotScreenRectangle",
    "pinchAroundFingerFocusPreservesClampedAnchorAndCapsScale",
    "invalidGeometryNeverInventsTransform"
  ]
}
HOST_EXPECTED=93
INSTRUMENTED_EXPECTED=92
MAX_XML=1_000_000
PATTERN=re.compile(r"[A-Za-z][A-Za-z0-9_.]*#[A-Za-z][A-Za-z0-9_]*")
RUNNER="androidx.test.runner.AndroidJUnitRunner"
TEST_MANIFESTS={
    "androidApp":("app.hypou.nativepreview.test","app.hypou.nativepreview",RUNNER),
    "feature-explore":("app.hypou.explore.kmp.test","app.hypou.explore.kmp.test",RUNNER),
    "feature-comms":("app.hypou.comms.kmp.test","app.hypou.comms.kmp.test","app.hypou.comms.HypouOwnedCommsTestRunner"),
    "feature-market":("app.hypou.market.kmp.test","app.hypou.market.kmp.test",RUNNER)}
FLAGS=("-Phypou.enableStaging=false","-Phypou.stagingHost=","-Phypou.stagingPublicKey=",
    "-Phypou.androidGoogleEnabled=false","-Phypou.androidGoogleWebClientId=","-Phypou.androidPreviewLinks=false",
    "-Phypou.enableVoiceSdk=false","-Phypou.androidVoiceEnabled=false","-Phypou.androidLiveKitHost=",
    "-Phypou.enableFcmSdk=false","-Phypou.androidFcmEnabled=false","-Phypou.androidFcmExpectedOrigin=",
    "-Phypou.androidFcmProjectId=","-Phypou.androidFcmExpectedProjectId=","-Phypou.androidFcmSenderId=",
    "-Phypou.androidFcmAppId=","-Phypou.androidFcmExpectedAppId=","-Phypou.androidFcmPublicClientKey=")
ROOT=Path("qa/android")
SCOPE="optional-android-cross-activity-lifecycle-qa"

def require(ok):
    if not ok:raise ValueError("feature subset gate held")

def regular_path(path):
    return path.is_file() and not any(p.is_symlink() for p in (path,*path.parents))

def sha(path):
    require(regular_path(path))
    with path.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()

def load(path):
    require(regular_path(path) and path.stat().st_size<=2000000)
    return json.loads(path.read_text(encoding="utf-8"))

def write(path,value):
    require(path.parent.is_dir() and not path.parent.is_symlink() and not path.exists() and not path.is_symlink())
    with path.open("x",encoding="utf-8") as f:json.dump(value,f,separators=(",",":"),sort_keys=True);f.write("\n")

def run_identity():
    source=os.environ.get("GITHUB_SHA","");run=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",source) and source!=PARENT and re.fullmatch("[1-9][0-9]{0,20}",run))
    require(os.environ.get("GITHUB_RUN_ATTEMPT")=="1" and os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"source":source,"parent":PARENT,"runId":run,"runAttempt":"1","scope":SCOPE,"diagnosticOnly":True,
            "ordinaryGateValidated":False,"production":False,"provider":False,"staging":False,"physical":False}

def proof_root():
    path=Path(os.environ["RUNNER_TEMP"])/"hypou-media-combined-proof"
    require(path.is_absolute() and path.is_dir() and not path.is_symlink())
    return path

def identity_matches(j,identity):
    return type(j) is dict and all(j.get(k)==v for k,v in identity.items())

def plan(full,target):
    require(type(full) is dict and type(target) is dict and set(full)==set(FULL_COUNTS) and set(target)==set(ORDER))
    for m,ids in full.items():
        require(type(ids) is list and len(ids)==FULL_COUNTS[m] and len(set(ids))==len(ids) and all(type(x) is str and PATTERN.fullmatch(x) for x in ids))
    ids=target["feature-comms"]
    require(type(ids) is list and ids==ADDED["feature-comms"] and len(ids)==INSTRUMENTED_EXPECTED and
        len(set(ids))==INSTRUMENTED_EXPECTED and all(PATTERN.fullmatch(x) and x.split("#",1)[0] in CLASSES for x in ids)
        and {x.split("#",1)[0] for x in ids}==set(CLASSES))
    require(not set(ids).intersection(x for values in full.values() for x in values))
    require(sum(map(len,full.values()))==247)
    return target

def checked_plan():
    f=ROOT/"expected-instrumentation.json";t=ROOT/"media-combined-inventory.json"
    require(sha(f)==FULL_SHA and sha(t)==TARGET_SHA)
    return plan(load(f),load(t))

def fixed_capture(argv,timeout=25,limit=200000):
    p=subprocess.run(argv,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=timeout)
    require(p.returncode==0 and 0<len(p.stdout)<=limit)
    return p.stdout

def manifest_ok(raw,module):
    a="{http://schemas.android.com/apk/res/android}"
    m=ET.fromstring(raw);sdk=m.findall("uses-sdk");inst=m.findall("instrumentation")
    pkg,target,runner=TEST_MANIFESTS[module]
    require(m.tag=="manifest" and m.get("package")==pkg and len(sdk)==1 and len(inst)==1)
    require(sdk[0].get(a+"minSdkVersion")=="24" and inst[0].get(a+"name")==runner and inst[0].get(a+"targetPackage")==target)
    ts=sdk[0].get(a+"targetSdkVersion","")
    require(re.fullmatch("[0-9]{2}",ts) and 24<=int(ts)<=35)
    require(module=="feature-comms" and ts=="35")
    return {"package":pkg,"targetPackage":target,"runner":runner,"minSdk":24,"targetSdk":int(ts)}

def apk_path(module):
    paths=list((Path(module)/"build/outputs/apk/androidTest/debug").glob("*.apk"))
    require(len(paths)==1 and regular_path(paths[0]))
    return paths[0]

def off_receipt(proof):
    off=load(proof/"selection-off.json")
    require(off.get("scope")=="ordinary-android-compile-off" and off.get("manifestVerified") is True and off.get("artifactRows")==110 and off.get("uniqueArtifactRows")==107 and off.get("identicalRepeatedArtifactRows")==3 and all(off.get(k) is False for k in ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    app=Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")
    require(sha(app)==off.get("apkSha256"))
    require(all(re.fullmatch("[0-9a-f]{64}",off.get(k,"")) for k in ("manifestSha256","resolutionSha256","buildConfigSha256")))
    return off,app

def camera_apk_binding(path,analyzer,aapt2,package):
    # Existing V2 strict table/path primitives are loaded unchanged, in a
    # separate private namespace for each exact package (never dynamic input).
    require(package in ("app.hypou.nativepreview","app.hypou.comms.kmp.test"))
    before=sha(path)
    m=fixed_capture([str(analyzer),"manifest","print",str(path)],limit=1_000_000)
    p=fixed_capture([str(analyzer),"resources","xml","--file","/res/xml/hypou_chat_camera_paths.xml",str(path)],limit=65536)
    t=fixed_capture([str(aapt2),"dump","resources",str(path)],limit=8*1024*1024)
    v=runpy.run_path(str(ROOT/"camera-compiled-proof.py"),run_name="_exact_camera_table")
    require(v["PACKAGE"]=="app.hypou.nativepreview")
    table=v["exact_resource_table"]
    # The app manifest gate stays byte-for-byte original. Only the isolated
    # test APK's expected package changes for the strict resource table.
    if package=="app.hypou.comms.kmp.test":table.__globals__["PACKAGE"]=package
    rid=table(t)
    require(v["verified_paths"](p))
    if package=="app.hypou.nativepreview":
        binding=v["verified_manifest"](m,rid)
    else:
        root=v["parse"](m);a=v["A"]
        require(root.tag=="manifest" and root.get("package")==package)
        apps=root.findall("application");require(len(apps)==1)
        require(not any(e.get(a+"name") in v["FORBIDDEN"] for e in root if e.tag.startswith("uses-permission")))
        authority=package+".hypou.comms.camera"
        matches=[q for q in root.iter("provider") if q.get(a+"name")==v["PROVIDER"] or authority in q.get(a+"authorities","").split(";")]
        require(len(matches)==1 and matches[0] in apps[0].findall("provider"))
        q=matches[0]
        require(q.attrib=={a+"name":v["PROVIDER"],a+"authorities":authority,a+"exported":"false",a+"grantUriPermissions":"true"})
        children=list(q);require(len(children)==1 and children[0].tag=="meta-data" and len(children[0])==0)
        meta=children[0].attrib
        require(set(meta)=={a+"name",a+"resource"} and meta[a+"name"]=="android.support.FILE_PROVIDER_PATHS")
        require(re.fullmatch(r"0x7f[0-9a-f]{6}",rid))
        if meta[a+"resource"] in ("@xml/hypou_chat_camera_paths","@app.hypou.comms.kmp.test:xml/hypou_chat_camera_paths"):
            binding="EXACT_NAMED_RESOURCE_TABLE"
        else:
            require(meta[a+"resource"]=="@ref/"+rid)
            binding="EXACT_ID_RESOURCE_TABLE"
    decoded,resource=v["apk_receipt"](path)
    require(before==decoded==sha(path))
    return m,{"resourceBinding":binding,"apkSha256":decoded,"manifestXmlSha256":hashlib.sha256(m).hexdigest(),
        "pathsXmlSha256":hashlib.sha256(p).hexdigest(),"resourceTableSha256":hashlib.sha256(t).hexdigest(),
        "binaryPathsEntrySha256":resource,"narrowUriProviderVerified":True,"broadPermissionsAbsent":True}
def camera_binding_ok(j,apk_sha):
    require(type(j) is dict and set(j)=={"resourceBinding","apkSha256","manifestXmlSha256","pathsXmlSha256","resourceTableSha256",
        "binaryPathsEntrySha256","narrowUriProviderVerified","broadPermissionsAbsent"})
    require(j["apkSha256"]==apk_sha and all(re.fullmatch("[0-9a-f]{64}",j[k]) for k in ("manifestXmlSha256","pathsXmlSha256","resourceTableSha256","binaryPathsEntrySha256")))
    require(j["resourceBinding"] in ("EXACT_NAMED_RESOURCE_TABLE","EXACT_ID_RESOURCE_TABLE") and j["narrowUriProviderVerified"] is True and j["broadPermissionsAbsent"] is True)

_SYNTHETIC_ACTIVITY_NAMES=frozenset(("app.hypou.comms.CaptureRegistryHostActivity","app.hypou.comms.SyntheticMediaReturnActivity"))
def synthetic_activity_binding(raw,expected,source_only=False):
    root=ET.fromstring(raw);a="{http://schemas.android.com/apk/res/android}"
    require(root.tag=="manifest")
    apps=root.findall("application");require(len(apps)==1)
    app=apps[0]
    matched=[x for x in app.findall("activity") if x.get(a+"name") in _SYNTHETIC_ACTIVITY_NAMES]
    require(not any(x.get(a+"targetActivity") in _SYNTHETIC_ACTIVITY_NAMES or x.get(a+"name") in _SYNTHETIC_ACTIVITY_NAMES for x in app.findall("activity-alias")))
    if expected:
        require(len(matched)==2 and {x.get(a+"name") for x in matched}==_SYNTHETIC_ACTIVITY_NAMES)
        require(all(x.get(a+"exported")=="false" and x.get(a+"permission") is None and x.get(a+"process") is None and
                    x.get(a+"taskAffinity") is None and x.get(a+"isolatedProcess") is None and not x.findall("intent-filter")
                    for x in matched))
    else:require(not matched)
    if source_only:
        require(expected and list(root)==apps and list(app)==matched and
                all(set(x.attrib)=={a+"name",a+"exported",a+"theme"} and
                    x.get(a+"theme")=="@android:style/Theme.Material.Light.NoActionBar" and not list(x) for x in matched))
    return True

def bind_apks(identity,proof):
    checked_plan();off,app=off_receipt(proof)
    test_manifest=Path("feature-comms/src/androidInstrumentedTest/AndroidManifest.xml")
    require(regular_path(test_manifest) and synthetic_activity_binding(test_manifest.read_bytes(),True,source_only=True))
    analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
    aapt2=Path(os.environ["ANDROID_HOME"])/"build-tools/35.0.0/aapt2"
    require(all(x.is_absolute() and x.is_file() for x in (analyzer,aapt2)))
    print("CAMERA_SELECTION_APK_GATE:APP_BEGIN")
    app_manifest,app_camera=camera_apk_binding(app,analyzer,aapt2,"app.hypou.nativepreview")
    require(synthetic_activity_binding(app_manifest,False))
    require(app_camera["manifestXmlSha256"]==off.get("manifestSha256"))
    print("CAMERA_SELECTION_APK_GATE:APP_VERIFIED")
    apks={}
    for m in ORDER:
        path=apk_path(m)
        print("CAMERA_SELECTION_APK_GATE:TEST_BEGIN")
        manifest,test_camera=camera_apk_binding(path,analyzer,aapt2,"app.hypou.comms.kmp.test")
        print("CAMERA_SELECTION_APK_GATE:TEST_RESOURCE_VERIFIED")
        meta=manifest_ok(manifest,m)
        require(synthetic_activity_binding(manifest,True))
        print("CAMERA_SELECTION_APK_GATE:TEST_IDENTITY_VERIFIED")
        apks[m]={**meta,"sha256":sha(path),"camera":test_camera}
    write(proof/"selection-apks.json",{**identity,"appSha256":sha(app),"offReceiptSha256":sha(proof/"selection-off.json"),
        "appCamera":app_camera,"testApks":apks,"syntheticTestActivitiesExact":True,"appSyntheticActivitiesAbsent":True})
    print("CAMERA_SELECTION_EXACT_COMPILED_APP_AND_TEST_URI_PROVIDER_BOUND")

def check_apks(identity,proof):
    off,app=off_receipt(proof);j=load(proof/"selection-apks.json")
    require(identity_matches(j,identity) and j.get("appSha256")==sha(app) and j.get("offReceiptSha256")==sha(proof/"selection-off.json") and set(j.get("testApks",{}))==set(ORDER))
    require(j.get("syntheticTestActivitiesExact") is True and j.get("appSyntheticActivitiesAbsent") is True)
    camera_binding_ok(j.get("appCamera"),sha(app))
    require(j["appCamera"]["manifestXmlSha256"]==off.get("manifestSha256"))
    for m in ORDER:
        t=j["testApks"][m];pkg,target,runner=TEST_MANIFESTS[m]
        require(t.get("sha256")==sha(apk_path(m)) and [t.get(k) for k in ("package","targetPackage","runner","minSdk")]==[pkg,target,runner,24])
        require(type(t.get("targetSdk")) is int and m=="feature-comms" and t["targetSdk"]==35)
        camera_binding_ok(t.get("camera"),t["sha256"])
    return j

def owner_lib():
    return runpy.run_path(str(ROOT/"comms-diagnostic/fresh-process.py"),run_name="_feature_owner")

def owner_args(adb,serial,pid,shell,generation):
    require(Path(adb).is_absolute() and serial=="emulator-5556" and re.fullmatch("[1-9][0-9]{0,8}",pid) and re.fullmatch("[1-9][0-9]{0,8}",shell) and re.fullmatch("[1-9][0-9]{0,18}",generation))
    return adb,serial,int(pid),int(shell),generation

def owner_checked(args):
    return owner_lib()["owner"](*owner_args(*args))=="OWNER_EXACT"

def host_state(args):
    adb,serial,pid,shell,generation=owner_args(*args)
    if not (Path("/proc")/str(pid)).exists():return "HOST_ABSENT"
    return "HOST_EXACT" if owner_lib()["host_binding"](pid,shell)==generation else "HOST_HELD"

# Host ADB retires its transport asynchronously after the owned emulator exits.
# Only the exact old singleton may still be retiring; no additional emulator
# or device command, no new signal, and never accept a nonempty list.
_EMPTY_DEVICES=b"List of devices attached\n\n"
_RETIRING_OWNED_DEVICES=frozenset((b"List of devices attached\nemulator-5556\tdevice\n\n",
                                    b"List of devices attached\nemulator-5556\toffline\n\n"))
def confirm_empty_after_owned_exit(a,p,F):
    deadline=time.monotonic()+4
    for attempt in range(4):
        if p.exists():return 5
        remaining=deadline-time.monotonic()
        if remaining<=0:return 6
        devices=F["fixed_command"]([a[0],"devices"],timeout=min(1.0,remaining),maximum=128).replace(b"\r",b"")
        if p.exists():return 5
        if time.monotonic()>deadline:return 6
        if devices==_EMPTY_DEVICES:return 0
        if devices not in _RETIRING_OWNED_DEVICES or attempt==3:return 6
        remaining=deadline-time.monotonic()
        if remaining<=0:return 6
        time.sleep(min(.2,remaining))
    return 6
CLEANUP_CATEGORIES={0:"VERIFIED",5:"HELD_PROCESS",6:"HELD_DEVICE_LIST",7:"HELD_TRANSPORT"}
def cleanup_list(args):
    a=owner_args(*args)
    require(os.environ.get("ANDROID_SERIAL")==a[1] and not any(os.environ.get(k) for k in ("ADB_SERVER_SOCKET","ANDROID_ADB_SERVER_ADDRESS","ANDROID_ADB_SERVER_PORT")))
    return CLEANUP_CATEGORIES[confirm_empty_after_owned_exit(a,Path("/proc")/str(a[2]),owner_lib())]


def digest(raw):return hashlib.sha256(raw).hexdigest()

def blank(cls):
    return {"class":cls,"expected":len(HOST_CASES[cls]),"xmlStatus":"NOT_OBSERVED","rawSha256":None,
            "cases":{name:"NOT_OBSERVED" for name in HOST_CASES[cls]},"passed":0,"failed":0,"skipped":0,"missing":len(HOST_CASES[cls])}

def parse_xml(raw,cls):
    j=blank(cls);j["xmlStatus"]="HELD";j["rawSha256"]=digest(raw) if raw else None
    try:
        require(type(raw) is bytes and 0<len(raw)<=MAX_XML and b"<!DOCTYPE" not in raw and b"<!ENTITY" not in raw)
        suite=ET.fromstring(raw)
        require(suite.tag=="testsuite" and suite.get("name")==cls)
        counts={}
        for k in ("tests","failures","errors","skipped"):
            n=suite.get(k,"")
            require(re.fullmatch("0|[1-9][0-9]?",n));counts[k]=int(n)
        cases=suite.findall("testcase")
        require(list(suite.iter("testcase"))==cases and len(cases)==counts["tests"]<=len(HOST_CASES[cls]))
        observed={}
        totals={"failures":0,"errors":0,"skipped":0}
        for c in cases:
            n=c.get("name")
            require(n in j["cases"] and n not in observed and c.get("classname")==cls)
            direct=[x.tag for x in c if x.tag in ("failure","error","skipped")]
            allstate=[x.tag for x in c.iter() if x.tag in ("failure","error","skipped")]
            require(direct==allstate and len(direct)<=1)
            if direct:
                a=direct[0];totals[{"failure":"failures","error":"errors","skipped":"skipped"}[a]]+=1
                observed[n]={"failure":"FAILED","error":"FAILED","skipped":"SKIPPED"}[a]
            else:observed[n]="PASSED"
        require(all(totals[k]==counts[k] for k in totals))
        require(all(len(list(suite.iter(k)))==totals[v] for k,v in
                    (("failure","failures"),("error","errors"),("skipped","skipped"))))
        j["cases"].update(observed)
        j["passed"]=sum(v=="PASSED" for v in observed.values())
        j["failed"]=sum(v=="FAILED" for v in observed.values())
        j["skipped"]=sum(v=="SKIPPED" for v in observed.values())
        j["missing"]=j["expected"]-len(observed)
        j["xmlStatus"]="EXACT_SET" if j["missing"]==0 else "PARTIAL_SET"
        return j
    except (ValueError,ET.ParseError,TypeError):return j


def host_observation(identity,proof,rc):
    require(rc in ("0","1"))
    # These host tests are actual Gradle XMLs from exactly the four
    # selected source classes; compile, APK identity and OFF are separate.
    checked_plan();check_apks(identity,proof)
    require(sum(map(len,HOST_CASES.values()))==HOST_EXPECTED and len(HOST_CASES)==11)
    root=Path("feature-comms/build/test-results/testDebugUnitTest")
    require(not any(p.is_symlink() for p in (root,*root.parents)))
    files=sorted(root.glob("TEST-*.xml")) if root.is_dir() else []
    expected={"TEST-"+cls+".xml" for cls in HOST_CASES}
    inventory=(len(files)==len(expected) and {p.name for p in files}==expected)
    rows={}
    for cls in HOST_CASES:
        p=root/("TEST-"+cls+".xml")
        if not p.exists():rows[cls]=blank(cls);continue
        require(regular_path(p) and 0<p.stat().st_size<=MAX_XML)
        raw=p.read_bytes();require(0<len(raw)<=MAX_XML)
        rows[cls]=parse_xml(raw,cls)
        require(regular_path(p) and 0<p.stat().st_size<=MAX_XML)
        check=p.read_bytes();require(0<len(check)<=MAX_XML and digest(check)==rows[cls]["rawSha256"])
    require(files==(sorted(root.glob("TEST-*.xml")) if root.is_dir() else []))
    counts={k:sum(r[k] for r in rows.values()) for k in ("passed","failed","skipped","missing")}
    require(sum(counts.values())==HOST_EXPECTED)
    exact=bool(rc=="0" and inventory and all(r["xmlStatus"]=="EXACT_SET" for r in rows.values()) and
        counts=={"passed":HOST_EXPECTED,"failed":0,"skipped":0,"missing":0})
    return {**identity,"hostTask":":feature-comms:testDebugUnitTest","gradleExit":rc,
        "expected":HOST_EXPECTED,"classes":[rows[c] for c in HOST_CASES],"counts":counts,
        "xmlFileInventoryExact":inventory,"valid":exact,"apkReceiptSha256":sha(proof/"selection-apks.json"),
        "derivedFixedStatusesOnly":True}

def host_verified(identity,proof):
    try:
        receipt=load(proof/"selection-host.json")
        return receipt==host_observation(identity,proof,"0") and receipt.get("valid") is True
    except (ValueError,OSError,KeyError,TypeError,ET.ParseError,subprocess.SubprocessError):return False

def host_finish(identity,proof,rc):
    result=host_observation(identity,proof,rc)
    write(proof/"selection-host.json",result)
    print("Combined media host fixed evidence:",result["counts"]["passed"],"/93",("PASS" if result["valid"] else "HOLD"))
    return 0 if result["valid"] else 1

def xml_paths(module):
    root=Path(module)/"build/outputs/androidTest-results/connected"
    for p in (root,*root.parents):
        require(not p.is_symlink())
    if not root.exists():return []
    require(root.is_dir())
    require(not any(p.is_symlink() for p in root.rglob("*")))
    paths=sorted(root.rglob("TEST-*.xml"))
    require(len(paths)<=128 and all(p.is_file() and 0<p.stat().st_size<=2000000 for p in paths))
    for p in paths:
        raw=p.read_bytes().upper();require(b"<!DOCTYPE" not in raw and b"<!ENTITY" not in raw)
    return paths

def command(module,ids):
    require(module in ORDER and ids and all(PATTERN.fullmatch(x) for x in ids))
    require(module=="feature-comms" and ids==ADDED[module]);s=",".join(ids)
    return ["timeout","--kill-after=10s","420s","bash","gradlew","--console=plain",*FLAGS,
            "-Pandroid.testInstrumentationRunnerArguments.class="+s,
            ":"+module+":connectedDebugAndroidTest"]

def execute(identity,proof,args):
    target=checked_plan();check_apks(identity,proof)
    require(host_verified(identity,proof))
    require(not any(xml_paths(m) for m in FULL_COUNTS))
    statuses={m:{"state":"NOT_RUN_AFTER_HOLD","gradleExit":None} for m in ORDER}
    stop=False
    for m in ORDER:
        if stop:continue
        try:
            require(owner_checked(args));check_apks(identity,proof);require(not xml_paths(m))
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):
            statuses[m]={"state":"HELD_PRECHECK","gradleExit":None};stop=True;continue
        try:
            p=subprocess.run(command(m,target[m]),stdin=subprocess.DEVNULL)
            rc=p.returncode
        except OSError:
            statuses[m]={"state":"HELD_TRANSPORT","gradleExit":None};stop=True;continue
        try:
            require(owner_checked(args));check_apks(identity,proof)
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):
            statuses[m]={"state":"HELD_POSTCHECK","gradleExit":rc};stop=True;continue
        if type(rc) is not int or rc<0 or rc>=124:
            statuses[m]={"state":"HELD_TIMEOUT_OR_TRANSPORT","gradleExit":rc};stop=True;continue
        statuses[m]={"state":"COMPLETED","gradleExit":rc}
    write(proof/"selection-module-runs.json",{**identity,"inventorySha256":TARGET_SHA,"states":statuses})
    if any(v["state"]!="COMPLETED" or v["gradleExit"]!=0 for v in statuses.values()):return 1
    return 0

def count_group(ids,states):
    values=[states.get(x,"notRun") for x in ids]
    return {"expected":len(ids),"passed":values.count("passed"),"failed":values.count("failure"),
            "errored":values.count("error"),"skipped":values.count("skipped"),"notRun":values.count("notRun"),
            "duplicate":values.count("duplicate")}

def verify(identity,proof):
    target=checked_plan()
    # If early boot/build failed, still issue only a fixed held receipt.
    runs=proof/"selection-module-runs.json";cleanup=proof/"selection-cleanup.json"
    statuses={m:{"state":"NOT_RUN_AFTER_HOLD","gradleExit":None} for m in ORDER}
    if runs.is_file() and not runs.is_symlink():
        j=load(runs);require(identity_matches(j,identity) and j.get("inventorySha256")==TARGET_SHA and set(j.get("states",{}))==set(ORDER));statuses=j["states"]
    clean=False;cleanup_category="HELD_NO_RECEIPT"
    if cleanup.is_file() and not cleanup.is_symlink():
        j=load(cleanup);require(identity_matches(j,identity) and j.get("cleanupCategory") in CLEANUP_CATEGORIES.values())
        require(type(j.get("cleanupVerified")) is bool and j["cleanupVerified"]==(j["cleanupCategory"]=="VERIFIED"))
        clean=j["cleanupVerified"];cleanup_category=j["cleanupCategory"]
    # A missing build gate is a held result, not a success.
    apks=False
    try:check_apks(identity,proof);apks=True
    except (ValueError,OSError,KeyError):pass
    collect=runpy.run_path(str(ROOT/"verify-instrumentation.py"),run_name="_feature_verify")["collect"]
    require(not any(xml_paths(m) for m in FULL_COUNTS if m not in target))
    hashes={}
    for m in target:
        for p in xml_paths(m):hashes[str(p)]=sha(p)
    raw=collect(Path("."),target)
    require(hashes=={str(p):sha(p) for m in target for p in xml_paths(m)})
    require(not any(xml_paths(m) for m in FULL_COUNTS if m not in target))
    host_ok=host_verified(identity,proof)
    modules={};ok=apks and clean and host_ok
    for m,ids in target.items():
        z=raw["modules"][m];s=statuses[m]
        state=s.get("state");rc=s.get("gradleExit")
        require(state in ("NOT_RUN_AFTER_HOLD","HELD_PRECHECK","HELD_TRANSPORT","HELD_TIMEOUT_OR_TRANSPORT","HELD_POSTCHECK","COMPLETED"))
        require(rc is None or type(rc) is int)
        states=z["results"]
        require(set(states)<=set(ids) and all(v in ("passed","failure","error","skipped","duplicate") for v in states.values()))
        new=set(ADDED[m]);a=count_group([x for x in ids if x in new],states);b=count_group([x for x in ids if x not in new],states)
        exact=z["exact"] is True and z["passed"]==len(ids) and state=="COMPLETED" and rc==0
        ok=ok and exact
        modules[m]={"state":state,"gradleExit":rc,"ownerBeforeAfterVerified":state=="COMPLETED","added":a,"inherited":b,
                    "unexpectedCount":len(z["unexpected"]),"duplicateCount":len(z["duplicate"]),"issueCount":len(z["issues"]),
                    "results":states,"exactPassed":exact}
    full=load(ROOT/"expected-instrumentation.json")
    require(sum(map(len,full.values()))==247)
    groups={g:{k:sum(v[g][k] for v in modules.values()) for k in ("expected","passed","failed","errored","skipped","notRun","duplicate")} for g in ("added","inherited")}
    owner_all=all(v["ownerBeforeAfterVerified"] for v in modules.values())
    report={**identity,"inventorySha256":TARGET_SHA,"fullInventorySha256":FULL_SHA,"expectedDeviceApi":35,
            "deviceApi":35 if any(v["ownerBeforeAfterVerified"] for v in modules.values()) else None,"ownedApi35BeforeAfterAll":owner_all,
            "selected":INSTRUMENTED_EXPECTED,"addedExpected":INSTRUMENTED_EXPECTED,"inheritedExpected":0,"nonselectedInherited":247,
            "hostExpected":HOST_EXPECTED,"hostAllExact":host_ok,"hostReceiptSha256":sha(proof/"selection-host.json") if host_ok else None,
            "combinedExpected":HOST_EXPECTED+INSTRUMENTED_EXPECTED,"combinedObservedPassed":HOST_EXPECTED+groups["added"]["passed"] if host_ok else None,
            "combinedExactPassed":HOST_EXPECTED+INSTRUMENTED_EXPECTED if ok else None,
            "noExistingOrdinaryCasesSelected":True,"cameraActivityLaunched":False,"externalGrantValidated":False,"cameraProductCallerActivated":False,"sameUidSyntheticLocalProviderOnly":True,"syntheticJpegPreparationValidated":bool(ok),"realPickerProviderValidated":False,"externalCameraActivityValidated":False,"voiceCaptureValidated":False,"privateRemoteMediaValidated":False,"realCameraCodecValidated":False,"nativeMetadataForSyntheticAVValidated":bool(ok),"syntheticDraftOwnershipAndRetirementValidated":bool(ok),"syntheticConfiguredCameraUiValidated":bool(ok),"syntheticSharedCaptureUiValidated":bool(ok),"syntheticCameraCredentialHandoffValidated":bool(ok),"syntheticBoundVoiceUiValidated":bool(ok),"syntheticGalleryExactReturnLifecycleValidated":bool(ok),"syntheticVoicePrivateFdAndPermissionReceiptValidated":bool(ok),"syntheticVoiceRecordingMetadataValidated":bool(ok),"syntheticPrivatePlaybackTransportValidated":bool(ok),"syntheticGeneratedLocalViewerLifecycleValidated":bool(ok),"syntheticTypedAttachmentActionSheetValidated":bool(ok),"syntheticCanonicalTypedMessageBubbleValidated":bool(ok),"syntheticLocalFullscreenZoomViewerValidated":bool(ok),"actualTypedMediaHostActivated":False,"syntheticActualTypedMediaHostPathValidated":bool(ok),"syntheticActualCaptureHostBindingValidated":bool(ok),"syntheticActualGatewayLocalViewerHostPathValidated":bool(ok),"syntheticDefaultOffCaptureHostValidated":bool(ok),"syntheticRealActivityLifecycleBindingValidated":bool(ok),"syntheticSameUidCameraActivityResultValidated":bool(ok),"syntheticRealGalleryRegistryResultValidated":bool(ok),"syntheticRetiredGalleryResultCleanupValidated":bool(ok),"syntheticExplicitReturnActivityLaunched":bool(ok),"actualPrivatePlaybackProductCallerActivated":False,"realExternalGalleryReturnValidated":False,"realMicrophonePermissionReturnValidated":False,"actualActivityLifecycleBindingValidated":False,"actualAndroidBoundVoicePortValidated":False,"audioPlaybackOrVideoFrameDecodeValidated":False,"added":groups["added"],"inherited":groups["inherited"],"selectedCasesPassed":groups["added"]["passed"]+groups["inherited"]["passed"],
            "apksBound":apks,"cleanupVerified":clean,"cleanupCategory":cleanup_category,"valid":bool(ok),"modules":modules,"rawXmlSha256":hashes}
    write(proof/"selection-observation.json",report)
    print("Combined media fixed instrumented evidence:",report["selectedCasesPassed"],"/92; host93 exact:",str(host_ok),"; combined gate:",("PASS" if ok else "HOLD"),"; ordinary gate unchanged.")
    return 0 if ok else 1

def main():
    mode=sys.argv[1];identity=run_identity();proof=proof_root()
    if mode=="bind-apks" and len(sys.argv)==2:bind_apks(identity,proof);return 0
    if mode=="host-finish" and len(sys.argv)==3:return host_finish(identity,proof,sys.argv[2])
    if mode=="owner" and len(sys.argv)==7:return 0 if owner_checked(sys.argv[2:]) else 1
    if mode=="host" and len(sys.argv)==7:print(host_state(sys.argv[2:]));return 0
    if mode=="cleanup-list" and len(sys.argv)==7:print(cleanup_list(sys.argv[2:]));return 0
    if mode=="run" and len(sys.argv)==7:return execute(identity,proof,sys.argv[2:])
    if mode=="cleanup" and len(sys.argv)==3:
        require(sys.argv[2] in CLEANUP_CATEGORIES.values());write(proof/"selection-cleanup.json",{**identity,"cleanupCategory":sys.argv[2],"cleanupVerified":sys.argv[2]=="VERIFIED"});return 0
    if mode=="verify" and len(sys.argv)==2:return verify(identity,proof)
    return 1

if __name__=="__main__":
    try:raise SystemExit(main())
    except (ValueError,KeyError,TypeError,IndexError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("Optional feature subset: fixed gate held.");raise SystemExit(1)
