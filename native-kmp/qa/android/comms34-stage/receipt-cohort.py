"""Original Comms34 one-process cohort with only Q019/Q025 fixed stage evidence; no ordinary/production promotion."""
import hashlib,json,os,re,runpy,secrets,signal,subprocess,sys,tempfile,time,xml.etree.ElementTree as ET
from pathlib import Path
ROOT=Path("qa/android")
HERE=ROOT/"comms34-stage"
F=runpy.run_path(str(ROOT/"comms-diagnostic/fresh-process.py"),run_name="_owner")
L=runpy.run_path(str(HERE/"listener-monitor.py"),run_name="_listener")
PARENT="abafedf9583c47ba511d1d3a96a284ea0ef3f1d8"
BRANCH="refs/heads/kmp-native/android-comms34-receipt-cohort-diagnostic"
RECEIPT_PREFIX_SOURCE="9ca949d4e3f7f8987defb9c13f27acdc36f4079c"
PREFIX_ORDER=["Q001","Q007","Q003","Q002","Q006","Q004","Q005","Q008","Q010","Q009","Q012","Q011","Q013","Q014","Q022","Q021","Q017","Q018","Q015","Q019"]
CHUNKS=[{"chunk":1,"className":"EXACT_ORIGINAL_COMMS34_COHORT_WITH_TWO_PROBES","methods":{"app.hypou.comms.AndroidBulkArchiveProof#selectionExcludesNewHypesAndOnlyExplicitConfirmationDispatches":"Q001","app.hypou.comms.AndroidDetailArchiveProof#backDuringHeldArchivePrecheckCannotDispatchOrPublishLateReceipt":"Q002","app.hypou.comms.AndroidDetailArchiveProof#changedOrUnknownMembershipStatusBeforeConfirmationNeverWritesArchive":"Q003","app.hypou.comms.AndroidDetailArchiveProof#closedDetailArchivesOnlyAfterExplicitConfirmationAndExactReceipt":"Q004","app.hypou.comms.AndroidDetailArchiveProof#exactCurrentStatusDenialRetiresPrivateDetailWithoutArchiveWrite":"Q005","app.hypou.comms.AndroidDetailArchiveProof#replacementSessionForSameOwnerDropsLateArchiveAndKeepsCurrentDetail":"Q006","app.hypou.comms.AndroidDetailArchiveProof#unconfirmedArchiveStaysInDetailAndManualRecheckDoesNotDuplicateWrite":"Q007","app.hypou.comms.AndroidInboxEmptyDiscoveryTest#directThreadNeverExposesEmptyInboxDiscoveryUntilExplicitBack":"Q008","app.hypou.comms.AndroidInboxEmptyDiscoveryTest#explicitDiscoveryOnlyAfterFreshActiveEmptyAndNeverArchiveErrorOrDenial":"Q009","app.hypou.comms.AndroidInboxEmptyDiscoveryTest#obsoleteActiveEmptyReceiptCannotCreateDiscoveryInArchivedScope":"Q010","app.hypou.comms.AndroidInboxProof#consentRequiresCorrectOwnerAndValidTimestamp":"Q011","app.hypou.comms.AndroidInboxProof#privateInboxPreviewReadAndRevocation":"Q012","app.hypou.comms.AndroidMissedCallHistoryProof#inboxRouteShowsReadOnlyMissedCallAndReturnsToInbox":"Q013","app.hypou.comms.AndroidMissedCallHistoryProof#unavailableRetryAndInactiveRouteAreDistinctFromEmpty":"Q014","app.hypou.comms.AndroidNewHypeProof#atomicOpeningPermitStopsConnectionAndBodyDispatchWhenRouteRetiresOnIo":"Q015","app.hypou.comms.AndroidNewHypeProof#backDuringHeldMembershipCannotDispatchMarker":"Q016","app.hypou.comms.AndroidNewHypeProof#classifierRequiresExplicitNullsAndAcceptedStatus":"Q017","app.hypou.comms.AndroidNewHypeProof#directHostRouteDoesNotMarkOpeningWithoutKnownHypeTap":"Q018","app.hypou.comms.AndroidNewHypeProof#failedReadReceiptDoesNotMarkOrImplicitlyRetryOpening":"Q019","app.hypou.comms.AndroidNewHypeProof#membershipFreshAcceptedAndExactPersonalReceiptGateOneWrite":"Q020","app.hypou.comms.AndroidNewHypeProof#newHypeMovesToOrdinaryInboxOnlyAfterExplicitTapAndConfirmedOpening":"Q021","app.hypou.comms.AndroidNewHypeProof#replacementOwnerCannotWriteAfterPriorMembershipRead":"Q022","app.hypou.comms.AndroidNewHypeProof#retiredRouteCallbackAfterEitherFreshReadCannotDispatchWrite":"Q023","app.hypou.comms.ChatMessageReadabilityUiTest#onlyCanonicalOwnRowsShowSentOrValidReadAndInvalidClockIsNotInvented":"Q024","app.hypou.comms.ChatMessageReadabilityUiTest#realConversationUsesExistingOneItemPerMessageAndNoExtraRequestsFromPresentation":"Q025","app.hypou.comms.ChatMessageReadabilityUiTest#renderedBubblesDistinguishOwnPeerSystemDeletedAndExactReadStatus":"Q026","app.hypou.comms.ChatTimelineUiTest#olderPagePreservesPriorBoundaryAndNewConversationStartsAtOwnTail":"Q027","app.hypou.comms.ChatTimelineUiTest#opensLatestAndFollowsNewMessageOnlyAtTail":"Q028","app.hypou.comms.CommsUIProof#archiveAndModerationRequireUserActions":"Q029","app.hypou.comms.CommsUIProof#permissionCancelAndExplicitSendAreSeparate":"Q030","app.hypou.comms.CommsUIProof#signingOutDiscardsStagedAudioWithoutSendingItToEitherAccount":"Q031","app.hypou.comms.CommsUIProof#stalePermissionAfterBackgroundCannotStartCapture":"Q032","app.hypou.comms.CommsUIProof#uncertainAudioVerificationIsReadOnlyAndExplicitRetryReusesOriginalRequest":"Q033","app.hypou.comms.CommsUIProof#uncertainPhotoAndVideoVerificationNeverPostsAgain":"Q034"}}]
TEST_SOURCES=[["feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/AndroidBulkArchiveProof.kt","cf68dcab75600a15c7993ea163688f984c3e65daf74e18bd15b0076375830ded"],["feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/AndroidDetailArchiveProof.kt","21922ad0db907de9907c607459fba0a175ba003e9c58008aef90da381f484e5f"],["feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/AndroidInboxEmptyDiscoveryTest.kt","7afdd4cab98bfaca9489f8a30d181bc8e817d754528ebbe75e70ace1f70f97e7"],["feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/AndroidInboxProof.kt","1d0d738c4b8ab2917767b417f0e220102454710e6278d81e2395141fbc344dce"],["feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/AndroidMissedCallHistoryProof.kt","87922bbdfc6c0663ae0f1621d0ae40c1c1675b2aa7c615bbb7db5506dd93a83c"],["feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/AndroidNewHypeProof.kt","101e0d25cc12e6d02bac666b893f0a1c700a185210db965fbaba55b072c3ed82"],["feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/ChatMessageReadabilityUiTest.kt","418556cacb654573161cf134b651e89f99cd60abc88f61cacd170d370037765b"],["feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/ChatTimelineUiTest.kt","722714206f0bb45c22dd15ad5a6d8b1ba6b11eab63cc2276434c9c3f88b4f957"],["feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/CommsUIProof.kt","6725d9d8e9f81d597ec64d173b21dcd2f6228d126092975ef20fcda2b3a52741"]]
SELECTOR="app.hypou.comms.AndroidBulkArchiveProof#selectionExcludesNewHypesAndOnlyExplicitConfirmationDispatches,app.hypou.comms.AndroidDetailArchiveProof#backDuringHeldArchivePrecheckCannotDispatchOrPublishLateReceipt,app.hypou.comms.AndroidDetailArchiveProof#changedOrUnknownMembershipStatusBeforeConfirmationNeverWritesArchive,app.hypou.comms.AndroidDetailArchiveProof#closedDetailArchivesOnlyAfterExplicitConfirmationAndExactReceipt,app.hypou.comms.AndroidDetailArchiveProof#exactCurrentStatusDenialRetiresPrivateDetailWithoutArchiveWrite,app.hypou.comms.AndroidDetailArchiveProof#replacementSessionForSameOwnerDropsLateArchiveAndKeepsCurrentDetail,app.hypou.comms.AndroidDetailArchiveProof#unconfirmedArchiveStaysInDetailAndManualRecheckDoesNotDuplicateWrite,app.hypou.comms.AndroidInboxEmptyDiscoveryTest#directThreadNeverExposesEmptyInboxDiscoveryUntilExplicitBack,app.hypou.comms.AndroidInboxEmptyDiscoveryTest#explicitDiscoveryOnlyAfterFreshActiveEmptyAndNeverArchiveErrorOrDenial,app.hypou.comms.AndroidInboxEmptyDiscoveryTest#obsoleteActiveEmptyReceiptCannotCreateDiscoveryInArchivedScope,app.hypou.comms.AndroidInboxProof#consentRequiresCorrectOwnerAndValidTimestamp,app.hypou.comms.AndroidInboxProof#privateInboxPreviewReadAndRevocation,app.hypou.comms.AndroidMissedCallHistoryProof#inboxRouteShowsReadOnlyMissedCallAndReturnsToInbox,app.hypou.comms.AndroidMissedCallHistoryProof#unavailableRetryAndInactiveRouteAreDistinctFromEmpty,app.hypou.comms.AndroidNewHypeProof#atomicOpeningPermitStopsConnectionAndBodyDispatchWhenRouteRetiresOnIo,app.hypou.comms.AndroidNewHypeProof#backDuringHeldMembershipCannotDispatchMarker,app.hypou.comms.AndroidNewHypeProof#classifierRequiresExplicitNullsAndAcceptedStatus,app.hypou.comms.AndroidNewHypeProof#directHostRouteDoesNotMarkOpeningWithoutKnownHypeTap,app.hypou.comms.AndroidNewHypeProof#failedReadReceiptDoesNotMarkOrImplicitlyRetryOpening,app.hypou.comms.AndroidNewHypeProof#membershipFreshAcceptedAndExactPersonalReceiptGateOneWrite,app.hypou.comms.AndroidNewHypeProof#newHypeMovesToOrdinaryInboxOnlyAfterExplicitTapAndConfirmedOpening,app.hypou.comms.AndroidNewHypeProof#replacementOwnerCannotWriteAfterPriorMembershipRead,app.hypou.comms.AndroidNewHypeProof#retiredRouteCallbackAfterEitherFreshReadCannotDispatchWrite,app.hypou.comms.ChatMessageReadabilityUiTest#onlyCanonicalOwnRowsShowSentOrValidReadAndInvalidClockIsNotInvented,app.hypou.comms.ChatMessageReadabilityUiTest#realConversationUsesExistingOneItemPerMessageAndNoExtraRequestsFromPresentation,app.hypou.comms.ChatMessageReadabilityUiTest#renderedBubblesDistinguishOwnPeerSystemDeletedAndExactReadStatus,app.hypou.comms.ChatTimelineUiTest#olderPagePreservesPriorBoundaryAndNewConversationStartsAtOwnTail,app.hypou.comms.ChatTimelineUiTest#opensLatestAndFollowsNewMessageOnlyAtTail,app.hypou.comms.CommsUIProof#archiveAndModerationRequireUserActions,app.hypou.comms.CommsUIProof#permissionCancelAndExplicitSendAreSeparate,app.hypou.comms.CommsUIProof#signingOutDiscardsStagedAudioWithoutSendingItToEitherAccount,app.hypou.comms.CommsUIProof#stalePermissionAfterBackgroundCannotStartCapture,app.hypou.comms.CommsUIProof#uncertainAudioVerificationIsReadOnlyAndExplicitRetryReusesOriginalRequest,app.hypou.comms.CommsUIProof#uncertainPhotoAndVideoVerificationNeverPostsAgain"
CLASSES=["app.hypou.comms.AndroidBulkArchiveProof","app.hypou.comms.AndroidDetailArchiveProof","app.hypou.comms.AndroidInboxEmptyDiscoveryTest","app.hypou.comms.AndroidInboxProof","app.hypou.comms.AndroidMissedCallHistoryProof","app.hypou.comms.AndroidNewHypeProof","app.hypou.comms.ChatMessageReadabilityUiTest","app.hypou.comms.ChatTimelineUiTest","app.hypou.comms.CommsUIProof"]
STAGES={"Q019":["NH_RIG_READY","NH_MOUNT_RETURNED","NH_HYPE_VISIBLE","NH_OPEN_TAP_RETURNED","NH_FAILED_NOTICE_VISIBLE","NH_RETRY_TAP_RETURNED","NH_SECOND_PATCH_OBSERVED","NH_IDLE","NH_FINAL_ASSERTED"],"Q025":["RD_RIG_READY","RD_MOUNT_RETURNED","RD_READY_VISIBLE","RD_INITIAL_IDLE","RD_COUNTS_CAPTURED","RD_SCROLL_0","RD_BUBBLE_0","RD_SCROLL_1","RD_BUBBLE_1","RD_SCROLL_2","RD_BUBBLE_2","RD_SCROLL_3","RD_BUBBLE_3","RD_TARGET_SCROLL","RD_RECEIPT_ASSERTED","RD_DELETED_HIDDEN","RD_FINAL_IDLE","RD_COUNTS_ASSERTED","RD_NO_SEND_ASSERTED"]}
PRIOR_COHORT_SOURCE="8d60ac699b10433e8da496c4a5aaaa4a2e31182d"
PRIOR_COHORT_ZIP="16f40de8782cc3efb55951ed4616ca984d5de60ffe87746f0afdf73ab1eee5e6"
PRIOR_COHORT_RECEIPT="d51b459f19d31ce4ffca7a3bc2ef12837e83c7ddb2d673ad828e520336eb8380"
PRIOR_FOCUSED_ZIP="aa46f8eaf9137baa7439dece9da6da9a97e455ae048f73ccf3b163e6562fe42a"
PRIOR_FOCUSED_RECEIPT="983eb1606c7eea1e440ce1071db22afa0b8228bcb9a17624da88569b92747792"
LISTENER="app.hypou.comms.HypouCommsCohortStageListener"
PACKAGE=F["PACKAGE"];RUNNER=F["RUNNER"]
SCOPE="optional-android-comms34-receipt-single-process-cohort"
UNIT_RECEIPT="547e08c6f4948bc9fd1506e5b9b374bd796536821a5219e87be1337dda0f7cd9"
UNIT_ZIP="ed41f71a01e6d673a0222f1e159757b0d4dc165de9cd3a63fab75b99144ce46a"
PRODUCT_SHA="621fa78484648cf35d71ce06615cd855a4119a96f5c0d654110f0e7feca2f4f6"
PRESENTATION_SHA="75ad66703664d450124a17c8f504a24b8caa4cb9af1c26d6a524bf6326acd613"
SCREEN8_ZIP="e0b863a69b67cfb4fe45b24ba2f25a8b35389316d6ba7d3a2cf4bd8e04eaad06"
UNIT_SOURCE="731f0755fdc7d669f3ae3e3c62743a461bad015c"
FEATURE_SOURCE="69bed06bf820bbbb50e72add1256af5921e0d84b"
FEATURE_INVENTORY_SHA="4067efdb0d71458baba9e9ef863c3f08487d42eb927bb8cc610d70aa9482305e"
GATEWAY_SHA="82d1d5eef51b81529dad7a295444aa6daffa58b6712e35830895cb2613c59b92"
DEFINITE=frozenset("""EXIT_SELF SIGNALED LOW_MEMORY CRASH CRASH_NATIVE ANR
INITIALIZATION_FAILURE PERMISSION_CHANGE EXCESSIVE_RESOURCE_USAGE USER_REQUESTED
USER_STOPPED DEPENDENCY_DIED OTHER FREEZER PACKAGE_STATE_CHANGE PACKAGE_UPDATED""".split())
HELD_EXIT=frozenset("""HELD_UNKNOWN HELD_HEADER HELD_PACKAGE HELD_RECORD HELD_TIMESTAMP HELD_PROCESS
HELD_MATCH_REASON HELD_MULTIPLE HELD_CLOCK HELD_UNKNOWN_OUTPUT HELD_NO_MATCH HELD_READY NO_READY
HELD_PID_INITIAL_ABSENT HELD_PID_INITIAL_AMBIGUOUS HELD_PID_POLL_AMBIGUOUS HELD_PID_CHANGED
HELD_START HELD_START_CHANGED HELD_TIME HELD_TIMEOUT HELD_DUMP HELD_OVERSIZE HELD_RECHECK
HELD_GUEST_OUTPUT HELD_UNAVAILABLE HELD_WATCH_STOPPED""".split())
PID_PREFIXES=("HELD_PID_INITIAL_AMBIGUOUS","HELD_PID_POLL_AMBIGUOUS")
PID_REJECTIONS=frozenset("CAP MULTI_CANONICAL MULTI_EMITTER_PRESENT MULTI_EMITTER_ABSENT MULTI_EMITTER_AMBIGUOUS STATUS_MISMATCH EMPTY_STATUS MISSING_LF SCALAR_FORMAT LINE_SHAPE".split())
RUNNER_FAILURES=frozenset("""CHAT_READ_DENIED COMPOSE_TIMEOUT CANCELLATION ASSERTION OUT_OF_MEMORY
ILLEGAL_STATE ILLEGAL_ARGUMENT NULL_POINTER SECURITY LINKAGE RUNTIME ERROR OTHER""".split())
CLEANUP={0:"VERIFIED",2:"OWNER_HELD",3:"GENERATION_HELD",4:"SIGNAL_HELD",5:"PROCESS_HELD",6:"DEVICE_LIST_HELD",7:"UNCLASSIFIED_HELD"}

def require(ok):
    if not ok:raise ValueError("gateway screen gate held")
def replace_one(s,a,b,n=1):
    require(s.count(a)==n)
    return s.replace(a,b)
def test_guest(chunk):
    require(chunk in CHUNKS)
    methods=chunk["methods"];size=len(methods)
    mapping=";".join('m["'+method+'"]="'+case+'"' for method,case in methods.items())+";"+";".join('classes["'+klass+'"]=1' for klass in CLASSES)
    return r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
pid=$(pidof app.hypou.comms.kmp.test; rc=$?; printf '|%s' "$rc")
[ "$pid" = '|1' ] || { printf 'PRE_LIVE_OR_HELD\n'; exit; }
fixed=$(
 (
   toybox timeout -k 1 720 am instrument --user 0 -w -r -e class '__SELECTOR__' -e hypouOwnedCommsDiagnostic '__NONCE__' -e listener __LISTENER__ -e hypouOwnedCommsCohortStageDiagnostic '__NONCE__' -e hypouOwnedCommsExitDiagnostic 1 app.hypou.comms.kmp.test/app.hypou.comms.HypouOwnedCommsTestRunner | head -c 65537
   [ "$?" = 0 ] || exit 1
   printf '__END_HYPOU_ISOLATED__\n'
 ) | awk '
   BEGIN{want=__SIZE__;__MAPPING__}
   function fail(){bad=1}
   function reset(){c=0;t=0;n=0;u=0;id=0;s=0;heading=0;te="";cl=""}
   {
     if(sentinel){fail();next}
     if($0=="__END_HYPOU_ISOLATED__"){sentinel=1;next}
     bytes+=length($0)+1;if(bytes>65536 || length($0)>4096 || NR>2048 || $0 ~ /[[:cntrl:]]/){fail();next}
     if(final){fail();next}
     if(index($0,"INSTRUMENTATION_STATUS: class=")==1 && count<want){cl=substr($0,length("INSTRUMENTATION_STATUS: class=")+1);if(++c!=1 || !(cl in classes))fail();next}
     if(index($0,"INSTRUMENTATION_STATUS: test=")==1 && count<want){
       te=substr($0,length("INSTRUMENTATION_STATUS: test=")+1)
       if(++t!=1)fail();next
     }
     if($0=="INSTRUMENTATION_STATUS: numtests=" want && count<want){if(++n!=1)fail();next}
     if($0=="INSTRUMENTATION_STATUS: current=" (count+1) && count<want){if(++u!=1)fail();next}
     if($0=="INSTRUMENTATION_STATUS: id=AndroidJUnitRunner" && count<want){if(++id!=1)fail();next}
     if(($0=="INSTRUMENTATION_STATUS: stream=" || $0=="INSTRUMENTATION_STATUS: stream=.") && count<want){
       if(++s!=1 || (stage==0 && $0!="INSTRUMENTATION_STATUS: stream=") || (stage==1 && $0!="INSTRUMENTATION_STATUS: stream=."))fail();next
     }
     if(stage==0 && c==1 && s==1 && (count==0 || cl!=lastcl) && $0==cl ":"){if(++heading!=1)fail();next}
     if($0=="" && !final)next
     if(($0=="INSTRUMENTATION_STATUS_CODE: 1" && stage==0) || ($0=="INSTRUMENTATION_STATUS_CODE: 0" && stage==1)){
       key=cl "#" te
       if(c!=1 || t!=1 || n!=1 || u!=1 || id!=1 || s!=1 || !(key in m) || heading!=((stage==0 && (count==0 || cl!=lastcl))?1:0))fail()
       if(stage==0){if(key in seen)fail();active=key;lastcl=cl;stage=1}
       else{if(key!=active || key in seen)fail();seen[key]=1;order=order (count?",":"") m[key];count++;stage=0}
       reset();next
     }
     if(count==want && stage==0 && $0=="INSTRUMENTATION_RESULT: stream=" && ++stream==1)next
     if(count==want && stage==0 && stream==1 && $0 ~ /^Time: [0-9]+(\.[0-9]+)?$/ && ++total==1)next
     if(count==want && stage==0 && stream==1 && total==1 && $0=="OK (" want " tests)" && ++ok==1)next
     if(count==want && stage==0 && stream==1 && total==1 && ok==1 && $0=="INSTRUMENTATION_CODE: -1"){final=1;next}
     fail()
   }
   END{if(!bad && sentinel==1 && final==1 && stage==0 && count==want)print "AM_EXACT_CLASS_PASS:" order;else print "AM_HELD"}'
) || fixed=AM_HELD
case "$fixed" in AM_EXACT_CLASS_PASS:Q[0-9][0-9][0-9]*|AM_HELD) printf '%s\n' "$fixed";; *) printf 'AM_HELD\n';; esac
""".replace("__SELECTOR__",SELECTOR).replace("__SIZE__",str(size)).replace("__MAPPING__",mapping).replace("__LISTENER__",LISTENER)

def source_run():
    source=os.environ.get("GITHUB_SHA","");run=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch(r"[0-9a-f]{40}",source) and source not in (PARENT,RECEIPT_PREFIX_SOURCE) and re.fullmatch(r"[1-9][0-9]{0,20}",run) and os.environ.get("GITHUB_RUN_ATTEMPT")=="1")
    require(os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    return source,run
def identity():
    s,r=source_run()
    return {"schema":1,"source":s,"runId":r,"runAttempt":"1","scope":SCOPE,"diagnosticOnly":True,
        "ordinaryGateValidated":False,"full116GateValidated":False,"production":False,"provider":False,
        "staging":False,"physical":False,"selected":34,"persistentStateExplicitlyCleared":False,"receiptKind":"derived-fixed-listener-not-gradle-xml",
        "priorGatewayUnitSource":UNIT_SOURCE,"priorGatewayUnitReceiptSha256":UNIT_RECEIPT,"priorGatewayUnitZipSha256":UNIT_ZIP,
        "priorScreen8Source":"bcb800fe60f7ee6152eb065f1e2557de9a3405f4","priorScreen8ZipSha256":SCREEN8_ZIP,"priorScreen8BodyPass":8,"screen8Repeated":False,
        "priorCohortSource":PRIOR_COHORT_SOURCE,"priorCohortZipSha256":PRIOR_COHORT_ZIP,"priorCohortReceiptSha256":PRIOR_COHORT_RECEIPT,
        "priorFocusedSource":PARENT,"priorFocusedZipSha256":PRIOR_FOCUSED_ZIP,"priorFocusedReceiptSha256":PRIOR_FOCUSED_RECEIPT,"priorFocusedBodyPass":2,
        "priorReceiptUnitSource":"b496dea45a95d92de400da2cb502076f33e0728e","priorReceiptUnitPass":63,
        "priorReceiptUnitReceiptSha256":"d780cba6f8279c81904436a4477151765d2de04bfb90587a300d38c000180924",
        "priorReceiptPrefixSource":RECEIPT_PREFIX_SOURCE,"priorReceiptPrefixRunId":"53026338291","priorReceiptPrefixArtifact":"18354844943",
        "priorReceiptPrefixZipSha256":"5c5d77d028e42008889de2119e104e068b3d7d2788d8b53d9a6292308fe3dcaa",
        "priorReceiptPrefixObservationSha256":"4364d0e772a84492e0f84c382813ba5d298bf97bf99d1796ff42070a4b90f377",
        "priorReceiptPrefixBodyPass":20,"priorReceiptPrefixComparable":True,"priorReceiptPrefixStrictValid":False,
        "priorCohortObservedPasses":23,"priorCohortFailed":1,"priorCohortStartedPartial":1,"priorCohortNotObserved":9,"fullCohortRepeated":True,
        "featureSource":FEATURE_SOURCE,"featureInventorySha256":FEATURE_INVENTORY_SHA,
        "priorLegacyUnitPasses":40,"priorNewUnitPasses":12,"unitTestsRepeated":False,
        "realGatewayScreenActivationIsolated":True,"trancheBActivationAllowed":False}
def bound_local(j):
    i=identity();return isinstance(j,dict) and all(j.get(k)==v for k,v in i.items())
def proof():
    p=Path(os.environ["RUNNER_TEMP"])/"hypou-comms34-receipt-cohort-proof"
    require(p.is_absolute() and p.is_dir() and not p.is_symlink());return p
def write(path,j):
    require(path.parent.is_dir() and not path.parent.is_symlink() and not path.exists() and not path.is_symlink())
    with path.open("x",encoding="utf-8") as f:json.dump(j,f,sort_keys=True,separators=(",",":"));f.write("\n")
def checked_file(p):
    require(p.is_file() and not any(x.is_symlink() for x in (p,*p.parents)));return p
def sha(p):return F["sha"](checked_file(p))
def apk():
    paths=list((Path("feature-comms")/"build/outputs/apk/androidTest/debug").glob("*.apk"))
    require(len(paths)==1)
    return checked_file(paths[0])
def manifest_ok(raw):
    require(F["manifest_ok"](raw))
    a="{http://schemas.android.com/apk/res/android}"
    m=ET.fromstring(raw);sdk=m.findall("uses-sdk");inst=m.findall("instrumentation")
    require(sdk[0].get(a+"targetSdkVersion")=="35")
    return {"package":PACKAGE,"targetPackage":PACKAGE,"runner":RUNNER,"minSdk":24,"targetSdk":35}
def fixed_capture(argv,timeout=25,limit=200000):
    p=subprocess.run(argv,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=timeout)
    require(p.returncode==0 and 0<len(p.stdout)<=limit)
    return p.stdout
def verify_sources():
    inventory=HERE/"inventory.json"
    require(sha(inventory)=="79900d72f8f5825a7b02a164f34e2701b777198c04dc82b265b7c472c862cc84")
    inv=F["load"](inventory)
    require(inv.get("parent")==PARENT and inv.get("selected")==34 and inv.get("stages")==STAGES and
        inv.get("selector")==SELECTOR and inv.get("ids")=={v:k for k,v in CHUNKS[0]["methods"].items()})
    require(all(sha(Path(path))==expected for path,expected in TEST_SOURCES))
    require(sha(Path("feature-comms/src/androidMain/kotlin/app/hypou/comms/ChatMessagePresentation.kt"))==PRESENTATION_SHA)
    require(sha(Path("feature-comms/src/androidMain/kotlin/app/hypou/comms/CommsScreen.kt"))==PRODUCT_SHA)
    require(sha(Path("feature-comms/src/androidMain/kotlin/app/hypou/comms/AndroidCommsGateway.kt"))==GATEWAY_SHA)
def off_app():
    j=F["load"](proof()/"receipt-cohort-off.json")
    require(j.get("scope")=="ordinary-android-compile-off" and j.get("manifestVerified") is True and all(j.get(k) is False for k in ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    a=Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")
    require(sha(a)==j.get("apkSha256"))
    return j,a
def local_bind():
    verify_sources()
    _,a=off_app();p=apk()
    analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
    require(analyzer.is_absolute() and analyzer.is_file())
    raw=fixed_capture([str(analyzer),"manifest","print",str(p)])
    m=manifest_ok(raw)
    require(m["minSdk"]==24 and m["targetSdk"]==35 and m["package"]==PACKAGE and m["targetPackage"]==PACKAGE and m["runner"]==RUNNER)
    write(proof()/"receipt-cohort-apk.json",{**identity(),"appSha256":sha(a),"testApkSha256":sha(p),
        "offReceiptSha256":sha(proof()/"receipt-cohort-off.json"),"testSourcesVerified":True,"screenSourceSha256":PRODUCT_SHA,"gatewaySourceSha256":GATEWAY_SHA,"presentationSourceSha256":PRESENTATION_SHA,"manifest":m})
    print("COMMS34_STAGE_TEST_APK_TARGET35_VERIFIED")
def check_bind():
    verify_sources();j=F["load"](proof()/"receipt-cohort-apk.json");_,a=off_app();p=apk()
    require(bound_local(j) and j.get("appSha256")==sha(a) and j.get("testApkSha256")==sha(p) and
        j.get("offReceiptSha256")==sha(proof()/"receipt-cohort-off.json") and
        j.get("testSourcesVerified") is True and j.get("screenSourceSha256")==PRODUCT_SHA and j.get("gatewaySourceSha256")==GATEWAY_SHA and j.get("presentationSourceSha256")==PRESENTATION_SHA)
    require(j.get("manifest")=={"package":PACKAGE,"targetPackage":PACKAGE,"runner":RUNNER,"minSdk":24,"targetSdk":35})
    return p,j["testApkSha256"]
def args_checked(a):
    adb,serial,pid,shell,generation=a
    require(Path(adb).is_absolute() and serial=="emulator-5556" and re.fullmatch("[1-9][0-9]{0,8}",pid) and re.fullmatch("[1-9][0-9]{0,8}",shell) and re.fullmatch("[1-9][0-9]{0,18}",generation))
    return adb,serial,int(pid),int(shell),generation
def owner(a):return F["owner"](*a)=="OWNER_EXACT"

def listener_receipt(j,nonce,s,r,chunk):
    expected=L["IDS"][chunk]
    def held():return "HELD",{k:"NOT_OBSERVED" for k in sorted(expected)},[],False,{k:[] for k in sorted(expected) if k in STAGES}
    if not F["bound"](j,s,r,"optional-comms34-stage-junit-listener") or j.get("errors")!=[] or j.get("chunk")!=chunk:return held()
    events=j.get("events",[])
    if type(events) is not list or not events or len(events)>L["MAX_EVENTS"]:return held()
    o=L["Observer"](nonce.encode("ascii"),chunk)
    for n,e in enumerate(events,1):
        if type(e) is not dict or set(e)!={"sequence","phase","category","caseId"} or type(e["sequence"]) is not int or e["sequence"]!=n:return held()
        try:row=o.prefix+L["TARGET"]+b":"+e["phase"].encode("ascii")+b":"+e["category"].encode("ascii")+b":"+e["caseId"].encode("ascii")
        except (AttributeError,UnicodeError):return held()
        if not o.accept(row):return held()
    if o.target is None:return held()
    order=[e["caseId"] for e in events if e["phase"]=="TEST_STARTED"]
    states={k:o.results.get(k,"NOT_OBSERVED") for k in sorted(expected)}
    if o.active:states[o.active]="STARTED_PARTIAL" if o.fault is None else "PARTIAL_"+o.fault
    return {"TERMINAL_PASS":"EXACT_CLASS_PASS","TERMINAL_FAIL":"EXACT_CLASS_FAILURE"}.get(o.state,"PARTIAL"),states,order,bool(order),o.stages

def runner_receipt(j,s,r):
    if not F["bound"](j,s,r,"optional-ordinary-comms-crash-diagnostic") or j.get("errors")!=[]:return "HELD","NONE"
    ev=j.get("events",[])
    if type(ev) is not list or len(ev)<1 or len(ev)>9:return "HELD","NONE"
    for n,e in enumerate(ev,1):
        if type(e) is not dict or type(e.get("sequence")) is not int or e.get("sequence")!=n:return "HELD","NONE"
        if n==1:
            if e.get("phase")!="READY" or e.get("category")!="NONE":return "HELD","NONE"
        elif e.get("phase")!="EXCEPTION" or e.get("category") not in RUNNER_FAILURES:return "HELD","NONE"
    return ("READY_NO_EXCEPTION","NONE") if len(ev)==1 else ("EXCEPTION",ev[1]["category"])
def exit_receipt(j,s,r):
    if not F["bound"](j,s,r,"optional-ordinary-comms-guest-exit-reason"):return "HELD_UNCLASSIFIED",False,"NONE"
    reason=j.get("reason")
    if type(reason) is not str:return "HELD_UNCLASSIFIED",False,"NONE"
    if reason in DEFINITE:return reason,True,"NONE"
    if reason in HELD_EXIT:return reason,False,"NONE"
    for prefix in PID_PREFIXES:
        for subtype in PID_REJECTIONS:
            if reason==prefix+"_"+subtype:return prefix,False,subtype
    return "HELD_UNCLASSIFIED",False,"NONE"
def stock_receipt(j,s,r,ex,gen):
    expected={"schema":1,"scope":"optional-standalone-comms-stock-termination","diagnosticOnly":True,
        "ordinaryGateValidated":False,"source":s,"runId":r,"runAttempt":"1","exitReason":"USER_REQUESTED","stockCategory":"FINISHED_INSTRUMENTATION"}
    return "FINISHED_INSTRUMENTATION" if ex=="USER_REQUESTED" and gen is True and j==expected and type(j.get("schema")) is int and j.get("diagnosticOnly") is True and j.get("ordinaryGateValidated") is False else "NONE"
def read_private(path):
    try:return F["load"](path)
    except (ValueError,OSError,TypeError):return {}
ABSENT_GUEST=r"""exec 2>/dev/null
pid=$(pidof app.hypou.comms.kmp.test; rc=$?; printf '|%s' "$rc")
if [ "$pid" = '|1' ]; then printf 'ABSENT\n'; else printf 'LIVE_OR_HELD\n'; fi
"""
def stages_complete(j):return j["stageOrders"]==STAGES

def classify(j):
    if not all(j.get(k) is True for k in ("preProcessAbsentObserved","freshProcessObserved","postProcessAbsentObserved","sameOwnedAvdVerified","testApkVerified")):return "HELD_PROCESS_OR_OWNER"
    if j["exitReason"]=="CRASH_NATIVE" and j["exitGenerationVerified"]:return "ISOLATED_CLASS_NATIVE_CRASH"
    if j["amCategory"]=="AM_EXACT_CLASS_PASS":
        if j["listenerCategory"]!="EXACT_CLASS_PASS" or j["amOrder"]!=j["startedOrder"]:return "HELD_AM_LISTENER_CONTRADICTION"
        if j["runnerCategory"]!="READY_NO_EXCEPTION":return "HELD_RUNNER_OBSERVATION"
        if not stages_complete(j):return "HELD_STAGE_INCOMPLETE"
        if not j["exitGenerationVerified"]:return "ISOLATED_CLASS_BODY_PASS_EXIT_HELD"
        return "ISOLATED_CLASS_EXACT_PASS" if j["exitReason"]=="EXIT_SELF" else "ISOLATED_CLASS_BODY_PASS_EXIT_OTHER"
    if j["listenerCategory"]=="EXACT_CLASS_FAILURE" and j["amCategory"]=="AM_HELD":return "ISOLATED_CLASS_JUNIT_FAILURE"
    return "HELD_INCOMPLETE"

def blank(chunk):
    return {"chunk":chunk["chunk"],"className":chunk["className"],"expected":len(chunk["methods"]),
        "testApkVerified":False,"preProcessAbsentObserved":False,"freshProcessObserved":False,
        "postProcessAbsentObserved":False,"sameOwnedAvdVerified":False,"exitGenerationVerified":False,
        "amCategory":"AM_NOT_RUN","listenerCategory":"HELD","runnerCategory":"HELD","runnerFailureCategory":"NONE",
        "exitReason":"HELD_UNCLASSIFIED","pidRejectionCategory":"NONE","stockCategory":"NONE","rawJunitClassPass":False,"cases":{k:"NOT_OBSERVED" for k in sorted(chunk["methods"].values())},
        "startedOrder":[],"amOrder":[],"stageOrders":{k:[] for k in sorted(STAGES)},"result":"NOT_RUN_PRIOR_HELD"}
def am_receipt(raw,chunk):
    expected=set(chunk["methods"].values())
    if raw==b"AM_HELD\n":return "AM_HELD",[]
    if raw==b"PRE_LIVE_OR_HELD\n":return "PRE_LIVE_OR_HELD",[]
    if re.fullmatch(rb"AM_EXACT_CLASS_PASS:Q[0-9]{3}(?:,Q[0-9]{3}){33}\n",raw):
        order=raw[:-1].split(b":",1)[1].decode("ascii").split(",")
        if len(order)==len(expected) and set(order)==expected:return "AM_EXACT_CLASS_PASS",order
    return "AM_TRANSPORT_HELD",[]
def run_class(a,digest,chunk,guest,installed,nonces):
    j=blank(chunk);j["result"]="HELD_PREFLIGHT"
    src,run=source_run();adb,serial,_,_,_=a
    if not owner(a) or installed()!=b"APK_EXACT\n" or guest(ABSENT_GUEST)!=b"ABSENT\n":return j
    check_bind();j["testApkVerified"]=True
    nonce=secrets.token_hex(16);require(nonce not in nonces);nonces.add(nonce)
    env=dict(os.environ,HYPOU_COMMS_DIAGNOSTIC_NONCE=nonce)
    j["result"]="HELD_MONITOR_START"
    with tempfile.TemporaryDirectory(prefix="hypou-comms34-stage-",dir=os.environ["RUNNER_TEMP"]) as name:
        priv=Path(name);procs=[]
        try:
            for script,file,extra in ((HERE/"listener-monitor.py","listener.json",[str(chunk["chunk"])]),
                (ROOT/"comms-diagnostic/monitor.py","runner.json",[]),
                (HERE/"stock-exit-monitor.py","comms-exit-observations.json",[])):
                procs.append(subprocess.Popen([sys.executable,"-I","-B",str(script),adb,serial,str(priv/file),*extra],
                    stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,env=env))
            time.sleep(1)
            if all(q.poll() is None for q in procs) and owner(a) and installed()==b"APK_EXACT\n":
                am=guest(test_guest(chunk).replace("__NONCE__",nonce),timeout=730,maximum=190)
                j["amCategory"],j["amOrder"]=am_receipt(am,chunk)
                j["preProcessAbsentObserved"]=j["amCategory"] in ("AM_EXACT_CLASS_PASS","AM_HELD")
                if j["preProcessAbsentObserved"]:
                    deadline=time.monotonic()+8
                    while procs[-1].poll() is None and time.monotonic()<deadline:time.sleep(.2)
                for q in procs:F["stop"](q)
                ls,states,order,started,stages=listener_receipt(read_private(priv/"listener.json"),nonce,src,run,chunk["chunk"])
                rs,rf=runner_receipt(read_private(priv/"runner.json"),src,run)
                ex,gen,pidrej=exit_receipt(read_private(priv/"comms-exit-observations.json"),src,run)
                stock=stock_receipt(read_private(priv/"comms-stock-observations.json"),src,run,ex,gen)
                j.update(listenerCategory=ls,cases=states,startedOrder=order,runnerCategory=rs,runnerFailureCategory=rf,
                    exitReason=ex,exitGenerationVerified=gen,pidRejectionCategory=pidrej,stockCategory=stock,stageOrders=stages,freshProcessObserved=j["preProcessAbsentObserved"] and started,
                    rawJunitClassPass=ls=="EXACT_CLASS_PASS")
                if owner(a) and installed()==b"APK_EXACT\n":
                    check_bind()
                    j["postProcessAbsentObserved"]=guest(ABSENT_GUEST)==b"ABSENT\n"
                    j["sameOwnedAvdVerified"]=owner(a) and installed()==b"APK_EXACT\n"
                j["result"]=classify(j)
        except (OSError,subprocess.SubprocessError,ValueError,KeyError,TypeError):j["result"]="HELD_OBSERVATION"
        finally:
            for q in procs:F["stop"](q)
    return j
def observe(a):
    p,digest=check_bind()
    j={**identity(),"testApkVerified":False,"chunks":[blank(c) for c in CHUNKS],"result":"HELD_PREFLIGHT"}
    if owner(a):
        adb,serial,_,_,_=a
        def guest(s,timeout=20,maximum=64):return F["fixed_command"]([adb,"-s",serial,"shell",s],timeout=timeout,maximum=maximum)
        def installed():return guest(F["APK_GUEST"].replace("__APK_SHA__",digest),maximum=32)
        if installed()==b"APK_ABSENT\n" and guest(ABSENT_GUEST)==b"ABSENT\n" and owner(a):
            j["result"]="HELD_APK_INSTALL"
            try:
                r=subprocess.run([adb,"-s",serial,"install","-t","--user","0",str(p)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=45)
                if r.returncode==0 and installed()==b"APK_EXACT\n" and owner(a):
                    check_bind();j["testApkVerified"]=True
            except (OSError,subprocess.SubprocessError,ValueError):pass
        else:j["result"]="HELD_APK_NOT_ABSENT"
        if j["testApkVerified"]:
            nonces=set()
            for i,chunk in enumerate(CHUNKS):
                c=run_class(a,digest,chunk,guest,installed,nonces);j["chunks"][i]=c
                # Never rerun a class. Continue only with positive ownership,
                # local installed APK and process absence after preceding class.
                if not (c["sameOwnedAvdVerified"] and c["postProcessAbsentObserved"]):break
            j["result"]="ISOLATED_COMMS34_STAGE_EXACT_PASS" if all(c["result"]=="ISOLATED_CLASS_EXACT_PASS" for c in j["chunks"]) else "ISOLATED_COMMS34_STAGE_HELD"
    write(proof()/"receipt-cohort-private-observation.json",j)
    return 0 if j["result"]=="ISOLATED_COMMS34_STAGE_EXACT_PASS" else 2

_EMPTY_DEVICES=b"List of devices attached\n\n"
_RETIRING_OWNED_DEVICES=frozenset((b"List of devices attached\nemulator-5556\tdevice\n\n",
                                    b"List of devices attached\nemulator-5556\toffline\n\n"))
def confirm_empty_after_owned_exit(a,p):
    if os.environ.get("ANDROID_SERIAL")!=a[1] or any(os.environ.get(k) for k in F["ENV_NAMES"]):return 6
    deadline=time.monotonic()+4
    for attempt in range(4):
        if p.exists():return 5
        if os.environ.get("ANDROID_SERIAL")!=a[1] or any(os.environ.get(k) for k in F["ENV_NAMES"]):return 6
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

def cleanup(a):
    if not owner(a):return 2
    try:subprocess.run([a[0],"-s",a[1],"emu","kill"],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=10)
    except (OSError,subprocess.SubprocessError):pass
    p=Path("/proc")/str(a[2]);deadline=time.monotonic()+8
    while p.exists() and time.monotonic()<deadline:time.sleep(.2)
    if p.exists():
        if F["host_binding"](a[2],a[3])!=a[4]:return 3
        try:os.kill(a[2],signal.SIGTERM)
        except OSError:return 4
        deadline=time.monotonic()+8
        while p.exists() and time.monotonic()<deadline:time.sleep(.2)
    if p.exists():return 5
    return confirm_empty_after_owned_exit(a,p)

def check_chunks(j):
    require(bound_local(j) and type(j.get("testApkVerified")) is bool)
    rows=j.get("chunks")
    require(type(rows) is list and len(rows)==1)
    observed=[]
    for c,w in zip(rows,CHUNKS):
        require(type(c) is dict and c.get("chunk")==w["chunk"] and c.get("className")==w["className"] and c.get("expected")==len(w["methods"]))
        require(set(c)==set(blank(w)))
        require(all(type(c[k]) is bool for k in ("testApkVerified","preProcessAbsentObserved","freshProcessObserved","postProcessAbsentObserved","sameOwnedAvdVerified","exitGenerationVerified","rawJunitClassPass")))
        require(type(c["cases"]) is dict and set(c["cases"])==set(w["methods"].values()))
        allowed={"PASSED","NOT_OBSERVED","STARTED_PARTIAL","IGNORED","ASSUMPTION","PARTIAL_ASSUMPTION"}|{x.decode("ascii") for x in L["FAILURES"]}|{"PARTIAL_"+x.decode("ascii") for x in L["FAILURES"]}
        require(all(x in allowed for x in c["cases"].values()))
        order=c["startedOrder"];require(type(order) is list and len(order)==len(set(order)) and set(order)<=set(c["cases"]))
        require(c["amCategory"] in ("AM_NOT_RUN","AM_EXACT_CLASS_PASS","AM_HELD","PRE_LIVE_OR_HELD","AM_TRANSPORT_HELD"))
        am=c["amOrder"];require(type(am) is list)
        require((len(am)==len(c["cases"]) and set(am)==set(c["cases"])) if c["amCategory"]=="AM_EXACT_CLASS_PASS" else am==[])
        require(c["listenerCategory"] in ("HELD","PARTIAL","EXACT_CLASS_PASS","EXACT_CLASS_FAILURE"))
        require(c["runnerCategory"] in ("HELD","READY_NO_EXCEPTION","EXCEPTION") and c["runnerFailureCategory"] in RUNNER_FAILURES|{"NONE"})
        require(c["exitReason"] in DEFINITE|HELD_EXIT|{"HELD_UNCLASSIFIED"} and c["exitGenerationVerified"]==(c["exitReason"] in DEFINITE))
        require(c["pidRejectionCategory"] in PID_REJECTIONS|{"NONE"} and (c["pidRejectionCategory"]=="NONE" or c["exitReason"] in PID_PREFIXES and not c["exitGenerationVerified"]))
        require(type(c["stageOrders"]) is dict and set(c["stageOrders"])==set(STAGES) and all(type(v) is list and v==STAGES[k][:len(v)] for k,v in c["stageOrders"].items()))
        require(c["stockCategory"] in ("NONE","FINISHED_INSTRUMENTATION") and (c["stockCategory"]=="NONE" or c["exitGenerationVerified"] and c["exitReason"]=="USER_REQUESTED"))
        require(c["rawJunitClassPass"]==(c["listenerCategory"]=="EXACT_CLASS_PASS"))
        if c["rawJunitClassPass"]:require(set(c["cases"].values())=={"PASSED"} and set(order)==set(c["cases"]))
        held=("NOT_RUN_PRIOR_HELD","HELD_PREFLIGHT","HELD_MONITOR_START","HELD_OBSERVATION")
        require(c["result"] in held or c["result"]==classify(c))
        if observed and not (observed[-1]["sameOwnedAvdVerified"] and observed[-1]["postProcessAbsentObserved"]):require(c==blank(w))
        observed.append(c)
    return all(c["result"]=="ISOLATED_CLASS_EXACT_PASS" for c in rows)
def stock_completion(j):
    c=j["chunks"][0]
    return bool(j["testApkVerified"] and c["result"]=="ISOLATED_CLASS_BODY_PASS_EXIT_OTHER" and
        c["exitReason"]=="USER_REQUESTED" and c["exitGenerationVerified"] and c["stockCategory"]=="FINISHED_INSTRUMENTATION" and
        c["amCategory"]=="AM_EXACT_CLASS_PASS" and c["listenerCategory"]=="EXACT_CLASS_PASS" and
        c["rawJunitClassPass"] and c["runnerCategory"]=="READY_NO_EXCEPTION" and c["runnerFailureCategory"]=="NONE" and
        c["amOrder"]==c["startedOrder"] and len(c["amOrder"])==34 and stages_complete(c) and
        set(c["cases"].values())=={"PASSED"} and all(c[k] is True for k in
        ("testApkVerified","preProcessAbsentObserved","freshProcessObserved","postProcessAbsentObserved","sameOwnedAvdVerified")))
def finish(cleaned,rc):
    require(cleaned in tuple(map(str,CLEANUP)) and rc in ("0","2"))
    p=proof();j=read_private(p/"receipt-cohort-private-observation.json")
    if not j:j={**identity(),"testApkVerified":False,"chunks":[blank(c) for c in CHUNKS],"result":"HELD_NO_OBSERVATION"}
    all_pass=check_chunks(j)
    result=j.get("result")
    require(result in ("ISOLATED_COMMS34_STAGE_EXACT_PASS","ISOLATED_COMMS34_STAGE_HELD","HELD_PREFLIGHT","HELD_APK_INSTALL","HELD_APK_NOT_ABSENT","HELD_NO_OBSERVATION"))
    valid=all_pass and j["testApkVerified"] and result=="ISOLATED_COMMS34_STAGE_EXACT_PASS" and rc=="0" and cleaned=="0"
    if result=="ISOLATED_COMMS34_STAGE_EXACT_PASS" and not valid and cleaned=="0":result="HELD_RECEIPT_CONSISTENCY"
    j["observationResult"]=result;j["cleanupCategory"]=CLEANUP[int(cleaned)];j["cleanupVerified"]=cleaned=="0"
    j["result"]=result if cleaned=="0" else "HELD_CLEANUP";j["valid"]=bool(valid)
    j["stockCompletionEvidence"]="EXACT_34_PASS_FINISHED_INSTRUMENTATION" if cleaned=="0" and rc=="2" and result=="ISOLATED_COMMS34_STAGE_HELD" and stock_completion(j) else "NONE"
    j["priorReceiptPrefixOrderMatched"]=j["chunks"][0]["startedOrder"][:20]==PREFIX_ORDER
    j["comparableCompletedReceiptCohortEvidence"]=bool(j["priorReceiptPrefixOrderMatched"] and
        (j["valid"] or j["stockCompletionEvidence"]=="EXACT_34_PASS_FINISHED_INSTRUMENTATION"))
    write(p/"receipt-cohort-observation.json",j)
    print("Comms34 receipt cohort diagnostic:",j["result"],"ordinary, full116 and real provider unchanged.")
    return 0 if valid else 2
def verify_final():
    j=read_private(proof()/"receipt-cohort-observation.json")
    all_pass=check_chunks(j)
    require(type(j.get("cleanupVerified")) is bool and j.get("cleanupCategory") in CLEANUP.values() and
        j["cleanupVerified"]==(j["cleanupCategory"]=="VERIFIED") and type(j.get("valid")) is bool)
    observed=j.get("observationResult")
    require(observed in ("ISOLATED_COMMS34_STAGE_EXACT_PASS","ISOLATED_COMMS34_STAGE_HELD","HELD_PREFLIGHT","HELD_APK_INSTALL","HELD_APK_NOT_ABSENT","HELD_NO_OBSERVATION","HELD_RECEIPT_CONSISTENCY"))
    require(j["result"]==(observed if j["cleanupVerified"] else "HELD_CLEANUP"))
    expected=all_pass and j["testApkVerified"] and j["cleanupVerified"] and observed=="ISOLATED_COMMS34_STAGE_EXACT_PASS"
    require(j["valid"]==expected)
    stock=j["cleanupVerified"] and observed=="ISOLATED_COMMS34_STAGE_HELD" and stock_completion(j)
    require(j.get("stockCompletionEvidence")==("EXACT_34_PASS_FINISHED_INSTRUMENTATION" if stock else "NONE"))
    require(type(j.get("priorReceiptPrefixOrderMatched")) is bool and j["priorReceiptPrefixOrderMatched"]==(j["chunks"][0]["startedOrder"][:20]==PREFIX_ORDER))
    require(type(j.get("comparableCompletedReceiptCohortEvidence")) is bool and j["comparableCompletedReceiptCohortEvidence"]==bool(j["priorReceiptPrefixOrderMatched"] and
        (j["valid"] or j["stockCompletionEvidence"]=="EXACT_34_PASS_FINISHED_INSTRUMENTATION")))
    return 0 if expected else 2

def main(argv):
    source_run()
    if argv==["--bind-apk"]:local_bind();return 0
    if argv==["--verify-final"]:return verify_final()
    if len(argv)==6 and argv[0] in ("--observe","--cleanup"):
        a=args_checked(argv[1:])
        return observe(a) if argv[0]=="--observe" else cleanup(a)
    if len(argv)==3 and argv[0]=="--finish":return finish(*argv[1:])
    return 7 if argv[:1]==["--cleanup"] else 2
if __name__=="__main__":
    try:sys.exit(main(sys.argv[1:]))
    except (ValueError,OSError,KeyError,TypeError,AttributeError,subprocess.SubprocessError):
        print("Comms34 receipt cohort diagnostic: fixed gate held.");sys.exit(7 if sys.argv[1:2]==["--cleanup"] else 2)
