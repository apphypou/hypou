"""Focused synthetic listing video lifecycle, journal and local inspection gate. No host/provider/production claim."""
import os,runpy,sys,re,json,hashlib,subprocess,time
from pathlib import Path
from xml.etree import ElementTree as ET
BASE="6a2dac4550cc8e0527b852ac8a15d924da971225"
BRANCH="refs/heads/kmp-native/android-listing-media-local-focused"
SCOPE="offline-android-listing-media-local-focused"
MODULE="feature-market"
HOST_IDS={'feature-market:jvmTest': ['app.hypou.market.ListingVideoCompletionV4Test#canceledOrFailedNewReadNeverRearmsPreviousWitness[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#crossPhaseCrossReadAndCrossCasReceiptsCannotAdvanceEvenWithSameRaw[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#decoderRejectsScopeCorruptionOldVersionAndImpossibleFields[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#exactFallbackAndAllPhasesRetainImmutableV3Manifest[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#freshSnapshotRejectsPhotoRowReplacementMissingBytesOrOwnerChange[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#lostCasReadbackOrRetiredLeaseNeverGrantsEffectAndNeverRollsBack[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#phaseTransitionsRejectCrossPlanProofAndNeverReclaimRestoredIntent[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#presentSnapshotRequiresExactOwnedVideoAndCanonicalFirstPhoto[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#reentrantReadDuringCommitCannotMintOrDispatchStaleAuthority[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#restoredReadAttemptExpiresAnUntakenFreshEffectTicket[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#sameKeyCasClaimsOnceAndRestoredIntentNeverIssuesAnotherTicket[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#terminalRequiresRealReceiptExactStatusRowsPhotosAndSameVideoBytes[jvm]', 'app.hypou.market.ListingVideoCompletionV4Test#ticketChecksExactCurrentRawAndCannotBeRearmed[jvm]', 'app.hypou.market.ListingVideoMixedV4OutboxTest#allSevenV4PhasesAreHeldBesideV1V2V3AndNeverUseOrdinaryMutation[jvm]', 'app.hypou.market.ListingVideoMixedV4OutboxTest#defaultOptOutAndRetiredOrVanishedV4ReadFailClosedWithoutCleanup[jvm]', 'app.hypou.market.ListingVideoMixedV4OutboxTest#malformedForeignWrongKeyOrInvalidNestedV3BlocksInventoryAndEveryCleanup[jvm]', 'app.hypou.market.ListingVideoMixedV4OutboxTest#v1AcknowledgementRetainsAllSharedV2V3V4JpegsIncludingTerminal[jvm]', 'app.hypou.market.ListingVideoMixedV4OutboxTest#v1FreshRevisionKeepsV4PhotoRefsAndOldCanonicalProtection[jvm]'], 'feature-market:testDebugUnitTest': ['app.hypou.market.AndroidListingRemovalAdmissionTest#absentTargetPermitIsOneShotAndAnyLaterOccupancyRetiresGuard', 'app.hypou.market.AndroidListingRemovalAdmissionTest#callbackOccupancyAfterFirstAbsenceCannotGrantPermit', 'app.hypou.market.AndroidListingRemovalAdmissionTest#danglingLinkDirectoryAndBlankRegularAreOccupiedNotAbsence', 'app.hypou.market.AndroidListingRemovalAdmissionTest#everyOccupiedCanonicalJournalIsHeldWithoutAnyMutation', 'app.hypou.market.AndroidListingRemovalAdmissionTest#exactOwnerProcessLeaseExcludesCompetingInstanceAndExpiresAtExit', 'app.hypou.market.AndroidListingRemovalAdmissionTest#ordinaryCurrentPredicateFailureRetiresTakenGuardPermanently', 'app.hypou.market.AndroidListingVideoCompletionBridgeTest#exactLocalVaultAndSameOwnerLeaseAreRequiredAndTicketExpiresAtExit', 'app.hypou.market.AndroidListingVideoCompletionBridgeTest#missingExactPrivateVideoCannotUpgradeV3OrClaimObject']}
HOST_ORDER=("feature-market:jvmTest","feature-market:testDebugUnitTest")
API_IDS=['app.hypou.market.AndroidListingVideoFrameDecodeTest#audioOnlyPcmSilenceNeverCommits', 'app.hypou.market.AndroidListingVideoFrameDecodeTest#genuineLocalPreviewVerifiesOneStreamAndRemovesOnlyItsPrivateSnapshot', 'app.hypou.market.AndroidListingVideoFrameDecodeTest#genuineTwoFrameH264DownscalesAndCommitsExactBytes', 'app.hypou.market.AndroidListingVideoFrameDecodeTest#malformedTextNeverCommits', 'app.hypou.market.AndroidListingVideoFrameDecodeTest#truncatedMp4HeaderNeverCommits', 'app.hypou.market.AndroidListingVideoFrameDecodeTest#unsupportedY4mContainerNeverCommits', 'app.hypou.market.AndroidListingVideoFrameDecodeTest#validMp4MisdeclaredWebmNeverCommits', 'app.hypou.market.ListingFormLocalVideoInspectionProof#defaultOffDoesNotMountInspectionAndOrdinarySubmitRemains', 'app.hypou.market.ListingFormLocalVideoInspectionProof#exactAdmissionIsOneShotAndRejectsExistingListing', 'app.hypou.market.ListingFormLocalVideoInspectionProof#explicitLocalInspectionHasNoOrdinarySaveAndNeverAutoLaunches', 'app.hypou.market.ListingFormLocalVideoInspectionProof#explicitSyntheticPickerResultRetainsLocalOnlySelectionUntilRemoved', 'app.hypou.market.ListingFormLocalVideoInspectionProof#lateExplicitRequestCanOnlyTombstoneOrdinarySubmitNotAcquireANewForm', 'app.hypou.market.ListingFormLocalVideoInspectionProof#mismatchedRepositoryCannotAcquireInspectionOrFallbackToPhotoSave', 'app.hypou.market.ListingFormLocalVideoInspectionProof#retiredOrRemovedBindingNeverDowngradesMountedFormToOrdinarySave']
RETAINED_API=['app.hypou.market.AndroidListingVideoFrameDecodeTest#audioOnlyPcmSilenceNeverCommits', 'app.hypou.market.AndroidListingVideoFrameDecodeTest#genuineTwoFrameH264DownscalesAndCommitsExactBytes', 'app.hypou.market.AndroidListingVideoFrameDecodeTest#malformedTextNeverCommits', 'app.hypou.market.AndroidListingVideoFrameDecodeTest#truncatedMp4HeaderNeverCommits', 'app.hypou.market.AndroidListingVideoFrameDecodeTest#unsupportedY4mContainerNeverCommits', 'app.hypou.market.AndroidListingVideoFrameDecodeTest#validMp4MisdeclaredWebmNeverCommits']
API_INV=Path("qa/android/listing-media-local-focused-api.json")
API_SHA="42f6cb5742e2b20cb2629724f05848b3b69b3a0971c0ab231eecbe9c631d1c8f"
g=runpy.run_path("qa/android/combined-isolated-coverage.py",run_name="_immutable_coverage_primitives")
require=g["require"];sha=g["sha"];load=g["load"];write=g["write"];proof=g["proof"]
def identity():
    s=os.environ.get("GITHUB_SHA","");r=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",s) and s!=BASE and re.fullmatch("[1-9][0-9]{0,20}",r) and os.environ.get("GITHUB_RUN_ATTEMPT")=="1" and os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"source":s,"parent":BASE,"runId":r,"runAttempt":"1","scope":SCOPE,
        "diagnosticOnly":True,"focusedOnly":True,"syntheticOnly":True,"deviceApi":35,"ordinaryGateValidated":False,"releaseCandidateValidation":False,
        "sameProcessStressValidated":False,"sameProcessStressUnresolved":True,"full1280Validated":False,"actualHostMount":False,
        "launcherValidated":False,"cameraBindingValidated":False,"syntheticCommsActivitiesValidated":False,
        "production":False,"provider":False,"staging":False,"physical":False,"roomJoined":False,"callMutation":False,
        "actualListingHostMounted":False,"videoObjectUploaded":False,"wholeListingRemoved":False,"cameraRecording":False}
def same(j):return type(j) is dict and all(type(j.get(k)) is type(v) and j.get(k)==v for k,v in identity().items())
def inventory():
    require(sha(API_INV)==API_SHA and load(API_INV)=={MODULE:API_IDS})
    require(tuple(HOST_IDS)==HOST_ORDER and [len(HOST_IDS[k]) for k in HOST_ORDER]==[18,8])
    require(all(len(ids)==len(set(ids)) and all(g["JVM_PATTERN"].fullmatch(v) if k.endswith(":jvmTest") else g["PATTERN"].fullmatch(v) for v in ids) for k,ids in HOST_IDS.items()))
    require(all(v.startswith("app.hypou.market.") for ids in HOST_IDS.values() for v in ids))
    require(len(API_IDS)==14 and len(set(API_IDS))==14 and all(g["PATTERN"].fullmatch(v) and v.startswith(("app.hypou.market.ListingFormLocalVideoInspectionProof#","app.hypou.market.AndroidListingVideoFrameDecodeTest#")) for v in API_IDS))
    prior=Path("qa/android/combined-isolated-1280-inventory.json")
    require(sha(prior)==g["TARGET_SHA"]);old=load(prior)
    require(all(not set(ids)&set(old["host"][k]) for k,ids in HOST_IDS.items()))
    require(len(RETAINED_API)==6 and len(set(RETAINED_API))==6 and set(API_IDS)&set(old["api"][MODULE])==set(RETAINED_API))
    require({x for x in old["api"][MODULE] if x.startswith("app.hypou.market.AndroidListingVideoFrameDecodeTest#")}==set(RETAINED_API))
    return {MODULE:API_IDS}
def apk_state():
    p=proof();off,app=g["off_receipt"](p);require(off["apkSha256"]==sha(app))
    analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
    require(analyzer.is_absolute() and analyzer.is_file() and os.access(analyzer,os.X_OK))
    before=sha(app);raw=g["fixed_capture"]([str(analyzer),"manifest","print",str(app)])
    require(hashlib.sha256(raw).hexdigest()==off["manifestSha256"] and sha(app)==before)
    test=g["apk_path"](MODULE);tb=sha(test)
    meta=g["manifest_ok"](g["fixed_capture"]([str(analyzer),"manifest","print",str(test)]),MODULE)
    require(sha(test)==tb and sha(app)==before)
    return {"appSha256":before,"appManifestSha256":off["manifestSha256"],"offReceiptSha256":sha(p/"selection-off.json"),
        "testApk":{**meta,"sha256":tb},"listingVideoStatusFlagFalse":True}
def bind():
    inventory();write(proof()/"selection-apks.json",{**identity(),**apk_state()})
def check_apks():
    inventory();j=load(proof()/"selection-apks.json");require(same(j) and j=={**identity(),**apk_state()});return j
def host_argv(task):
    require(task in HOST_ORDER and len(g["FLAGS"])==19)
    args=["timeout","--kill-after=10s","540s","bash","gradlew","--continue","--console=plain","--no-build-cache",*g["FLAGS"]]
    if task.endswith(":jvmTest"):args.append("-PjvmOnly=true")
    args.append(":"+task)
    for cls in sorted({x.split("#")[0] for x in HOST_IDS[task]}):args.extend(["--tests",cls])
    return args
def host_reports():
    reports={}
    for task in HOST_ORDER:
        report=g["collect_host"](task,HOST_IDS[task])
        strict=g["strict_cases"](g["host_paths"](task),HOST_IDS[task])
        require(report==g["collect_host"](task,HOST_IDS[task]))
        reports[task]={"result":report,"strictXmlExact":strict}
    return reports
def other_host_absent():
    return all(not g["host_paths"](k) for k in g["HOST_COUNTS"] if k not in HOST_ORDER)
def host_run():
    check_apks();require(not any(g["host_paths"](k) for k in g["HOST_COUNTS"]))
    exits={k:None for k in HOST_ORDER}
    for task in HOST_ORDER:
        require(not g["host_paths"](task))
        try:rc=subprocess.run(host_argv(task),stdin=subprocess.DEVNULL).returncode
        except OSError:rc=125
        exits[task]=rc
        if type(rc) is not int or rc!=0:break
    reports=host_reports();other=other_host_absent()
    valid=other and all(type(exits[k]) is int and exits[k]==0 and reports[k]["result"]["exact"] is True and reports[k]["strictXmlExact"] is True for k in HOST_ORDER)
    write(proof()/"focused-host.json",{**identity(),"gradleExit":exits,"results":reports,"otherHostXmlAbsent":other,"valid":valid})
    return 0 if valid else 1
def host_verified():
    p=proof()/"focused-host.json"
    if not g["regular_path"](p):return False
    j=load(p);reports=host_reports();other=other_host_absent()
    require(same(j) and j["results"]==reports and j["otherHostXmlAbsent"] is other and set(j["gradleExit"])==set(HOST_ORDER) and type(j["valid"]) is bool)
    require(all(type(v) is int or v is None for v in j["gradleExit"].values()))
    require(j["valid"]==(other and all(j["gradleExit"][k]==0 and reports[k]["result"]["exact"] is True and reports[k]["strictXmlExact"] is True for k in HOST_ORDER)))
    return j["valid"]
def api_argv():
    inventory();require(len(g["FLAGS"])==19)
    return ["timeout","--kill-after=10s","900s","bash","gradlew","--console=plain",*g["FLAGS"],
        "-Pandroid.testInstrumentationRunnerArguments.class="+",".join(API_IDS),":"+MODULE+":connectedDebugAndroidTest"]
def raw_hashes():
    return {str(p):sha(p) for p in g["xml_paths"](MODULE)}
MARKET_ABSENT_GUEST=r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
raw=$(pidof app.hypou.market.kmp.test; rc=$?; printf '|%s' "$rc")
[ "$raw" = '|1' ] && printf 'ABSENT\n'
"""
def market_absent(args):
    try:
        adb,serial,_,_,_=g["owner_args"](*args)
        if not g["owner_checked"](args):return False
        return g["owner_lib"]()["fixed_command"]([adb,"-s",serial,"shell",MARKET_ABSENT_GUEST],timeout=8,maximum=32)==b"ABSENT\n" and g["owner_checked"](args)
    except (ValueError,OSError,KeyError,TypeError,subprocess.SubprocessError):return False
def wait_market_absent(args):
    for attempt in range(4):
        if market_absent(args):return True
        if attempt<3:time.sleep(.5)
    return False
def execute(args):
    p=proof();check_apks();require(host_verified() and g["owner_checked"](args))
    require(not any(g["xml_paths"](k) for k in g["FULL_COUNTS"]) and wait_market_absent(args))
    receipt={"expected":14,"preAbsent":True,"postAbsent":False,"ownerBeforeAfter":False,"gradleExit":None,"state":"HELD","rawXmlSha256":{}}
    try:
        receipt["gradleExit"]=subprocess.run(api_argv(),stdin=subprocess.DEVNULL).returncode
        receipt["rawXmlSha256"]=raw_hashes()
        require(g["owner_checked"](args));check_apks()
        receipt["postAbsent"]=wait_market_absent(args);require(receipt["postAbsent"])
        receipt["ownerBeforeAfter"]=True
        rc=receipt["gradleExit"];require(type(rc) is int and 0<=rc<124)
        receipt["state"]="COMPLETED"
    finally:
        write(p/"focused-api-run.json",{**identity(),**receipt})
    return 0 if receipt["state"]=="COMPLETED" and receipt["gradleExit"]==0 and g["strict_cases"](g["xml_paths"](MODULE),API_IDS) else 1
def verify():
    p=proof();target=inventory()
    apks=False
    try:check_apks();apks=True
    except (ValueError,KeyError,TypeError,OSError,subprocess.SubprocessError,ET.ParseError):pass
    host_ok=host_verified();h=host_reports();raw=raw_hashes()
    recp=p/"focused-api-run.json";completed=False;rc=1
    if g["regular_path"](recp):
        rec=load(recp);require(same(rec) and rec["expected"]==14 and rec["state"] in ("HELD","COMPLETED"))
        if rec["state"]=="COMPLETED":
            require(rec["rawXmlSha256"]==raw and all(rec.get(k) is True for k in ("preAbsent","postAbsent","ownerBeforeAfter")) and type(rec["gradleExit"]) is int and 0<=rec["gradleExit"]<124)
            completed=True;rc=rec["gradleExit"]
    clp=p/"selection-cleanup.json";cleanup=False
    if g["regular_path"](clp):
        cl=load(clp);require(same(cl) and cl["cleanupCategory"] in g["CLEANUP_CATEGORIES"].values() and type(cl["cleanupVerified"]) is bool and cl["cleanupVerified"]==(cl["cleanupCategory"]=="VERIFIED"));cleanup=cl["cleanupVerified"]
    collect=runpy.run_path("qa/android/verify-instrumentation.py",run_name="_focused_strict")["collect"]
    result=collect(Path("."),target);require(raw==raw_hashes())
    cli_path=p/"focused-strict-instrumentation.json";require(not cli_path.exists() and not cli_path.is_symlink())
    cli=subprocess.run([sys.executable,"-I","-B","qa/android/verify-instrumentation.py",".",str(API_INV),str(cli_path),"--gradle-exit",str(rc)],stdin=subprocess.DEVNULL,timeout=60)
    original=load(cli_path);require(original=={**result,"inventorySha256":API_SHA,"gradleExitCode":rc,"valid":result["valid"] and rc==0})
    require(cli.returncode==(0 if original["valid"] else 1) and raw==raw_hashes())
    strict=g["strict_cases"](g["xml_paths"](MODULE),API_IDS)
    other_absent=all(not g["xml_paths"](k) for k in g["FULL_COUNTS"] if k!=MODULE)
    if apks:check_apks()
    require(host_ok==host_verified() and h==host_reports() and raw==raw_hashes())
    ok=apks and host_ok and completed and cleanup and rc==0 and original["valid"] is True and strict and other_absent
    refs={name:sha(p/name) for name in ("selection-off.json","selection-apks.json","focused-host.json","focused-api-run.json","selection-cleanup.json") if g["regular_path"](p/name)}
    if ok:require(len(refs)==5)
    write(p/"focused-observation.json",{**identity(),"hostExpected":26,"hostPassed":sum(v["result"]["passed"] for v in h.values()),"hostExact":host_ok,
        "apiExpected":14,"newApiExpected":8,"retainedApiExpected":6,"apiPassed":result["passed"],"apiStrictXmlExact":strict,"apiRawXmlSha256":raw,
        "originalVerifierReceiptSha256":sha(cli_path),"fixedReceiptSha256":refs,"otherModuleXmlAbsent":other_absent,"ownerBeforeAfterVerified":completed,
        "cleanupVerified":cleanup,"apksBound":apks,"focusedExactPassed":40 if ok else None,"valid":bool(ok)})
    print("Focused listing media synthetic gate:", "PASS" if ok else "HELD")
    return 0 if ok else 1
def main(argv):
    identity();p=proof()
    if argv==["bind-apks"]:bind();return 0
    if argv==["host-run"]:return host_run()
    if argv==["verify"]:return verify()
    if len(argv)==6 and argv[0] in ("owner","host","cleanup-list","run"):
        if argv[0]=="owner":return 0 if g["owner_checked"](argv[1:]) else 1
        if argv[0]=="host":print(g["host_state"](argv[1:]));return 0
        if argv[0]=="cleanup-list":print(g["cleanup_list"](argv[1:]));return 0
        return execute(argv[1:])
    if len(argv)==2 and argv[0]=="cleanup":
        require(argv[1] in g["CLEANUP_CATEGORIES"].values())
        write(p/"selection-cleanup.json",{**identity(),"cleanupCategory":argv[1],"cleanupVerified":argv[1]=="VERIFIED"});return 0
    return 1
if __name__=="__main__":
    try:raise SystemExit(main(sys.argv[1:]))
    except (ValueError,KeyError,TypeError,IndexError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("Focused listing media fixed gate held.");raise SystemExit(1)
