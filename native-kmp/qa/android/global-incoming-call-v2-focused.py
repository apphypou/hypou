"""Focused synthetic global incoming call read/Compose gate. No full-port or provider claim."""
import os,runpy,sys,re,json,hashlib,subprocess
from pathlib import Path
from xml.etree import ElementTree as ET
BASE="8b9bc57ce0d4519e1d676b618342f27b814568af"
BRANCH="refs/heads/kmp-native/android-global-incoming-call-v2"
SCOPE="offline-android-global-incoming-call-v2-focused-screen-readback-retry"
MODULE="feature-comms"
TASK=MODULE+":jvmTest"
HOST_CLASS="app.hypou.comms.GlobalIncomingCallDiscoveryTest"
HOST_IDS=["app.hypou.comms.GlobalIncomingCallDiscoveryTest#globalOwnerReadAndCanonicalConfirmationUseOnlyExactAuthenticatedGet[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#noOrAmbiguousOrForeignOrMalformedGlobalHintNeverCanonicalFetches[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#changedCanonicalStatusIdentityOrThreadNeverPublishesRinging[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#ownerRetiredDuringHeldGlobalReadNeverConfirmsOrPublishes[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#replacementRefreshCannotBeClearedOrOverwrittenByOlderHeldCanonicalRead[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#localDismissAndInspectRequireExactCurrentNoticeAndDoNotWrite[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#reentrantCurrentnessRetirementCannotReleaseOldThreadAndClosedInstanceNeverRearms[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#unavailableOrCanceledReadClearsPreviouslyPresentedCallWithoutNewAction[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#duplicateDecodedListKeysAndNestedValuesAreHeldBeforeCanonicalRead[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#synchronousCancellationOfAnyInitialOrConsumedPredicateRetiresOnlyItsNotice[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#cancellationAfterReentrantReplacementOrCloseNeverRetiresReplacement[jvm]","app.hypou.comms.GlobalIncomingCallDiscoveryTest#liveEnabledLeaseDeniesGestureAndHeldRefreshWithoutAnotherRead[jvm]"]
API_IDS=["app.hypou.comms.GlobalIncomingCallAlertProof#incomingAlertOutsideChatSurvivesTabChangeAndOnlyExplicitInspectReleasesThread","app.hypou.comms.GlobalIncomingCallAlertProof#disabledOrBackgroundAlertNeverReadsAndDismissDoesNotDecline"]
API_INV=Path("qa/android/global-incoming-call-v2-api.json")
API_SHA="e413fc22c22d0be6138ba42c6663ad1adf2f773b3c7aeac6e20b4820be039156"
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
        "priorFocusRun":"53223864881","priorFocusJob":"164820694168","priorFocusArtifact":"18434974251",
        "priorFocusZipSha256":"867b9722d9b1fb22a6521b79e01f8e2f7917c466a9b6441f76579ebe159d83e5",
        "priorFocusHost12Validated":True,"priorFocusApi2NotRun":True,"priorScreenTimeoutReadbackHeld":True}
def same(j):return type(j) is dict and all(type(j.get(k)) is type(v) and j.get(k)==v for k,v in identity().items())
def inventory():
    require(sha(API_INV)==API_SHA and load(API_INV)=={MODULE:API_IDS})
    require(len(HOST_IDS)==12 and len(set(HOST_IDS))==12 and all(g["JVM_PATTERN"].fullmatch(v) and v.startswith(HOST_CLASS+"#") for v in HOST_IDS))
    require(len(API_IDS)==2 and len(set(API_IDS))==2 and all(g["PATTERN"].fullmatch(v) and v.startswith("app.hypou.comms.GlobalIncomingCallAlertProof#") for v in API_IDS))
    prior=Path("qa/android/combined-isolated-1280-inventory.json")
    require(sha(prior)==g["TARGET_SHA"]);old=load(prior)
    require(not set(HOST_IDS)&set(old["host"][TASK]) and not set(API_IDS)&set(old["api"][MODULE]))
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
def host_argv():
    require(len(g["FLAGS"])==19)
    return ["timeout","--kill-after=10s","540s","bash","gradlew","--continue","--console=plain","--no-build-cache",*g["FLAGS"],"-PjvmOnly=true",":"+TASK,"--tests",HOST_CLASS]
def host_run():
    check_apks();require(not g["host_paths"](TASK))
    try:rc=subprocess.run(host_argv(),stdin=subprocess.DEVNULL).returncode
    except OSError:rc=125
    report=g["collect_host"](TASK,HOST_IDS)
    strict=g["strict_cases"](g["host_paths"](TASK),HOST_IDS)
    require(report==g["collect_host"](TASK,HOST_IDS))
    valid=type(rc) is int and rc==0 and report["exact"] is True and strict is True
    write(proof()/"focused-host.json",{**identity(),"task":TASK,"gradleExit":rc,"result":report,"strictXmlExact":strict,"valid":valid})
    return 0 if valid else 1
def host_verified():
    p=proof()/"focused-host.json"
    if not g["regular_path"](p):return False
    j=load(p);report=g["collect_host"](TASK,HOST_IDS)
    strict=g["strict_cases"](g["host_paths"](TASK),HOST_IDS)
    require(report==g["collect_host"](TASK,HOST_IDS))
    require(same(j) and j["task"]==TASK and j["result"]==report and type(j["gradleExit"]) is int and type(j["valid"]) is bool and type(j["strictXmlExact"]) is bool and j["strictXmlExact"]==strict)
    require(j["valid"]==(j["gradleExit"]==0 and report["exact"] is True and strict is True));return j["valid"]
def api_argv():
    inventory();require(len(g["FLAGS"])==19)
    return ["timeout","--kill-after=10s","900s","bash","gradlew","--console=plain",*g["FLAGS"],
        "-Pandroid.testInstrumentationRunnerArguments.hypouOwnedFocusDiagnostic=1",
        "-Pandroid.testInstrumentationRunnerArguments.class="+",".join(API_IDS),":"+MODULE+":connectedDebugAndroidTest"]
def raw_hashes():
    return {str(p):sha(p) for p in g["xml_paths"](MODULE)}
def execute(args):
    p=proof();check_apks();require(host_verified() and g["owner_checked"](args))
    require(not any(g["xml_paths"](k) for k in g["FULL_COUNTS"]) and g["wait_comms_absent"](args))
    receipt={"expected":2,"preAbsent":True,"postAbsent":False,"ownerBeforeAfter":False,"gradleExit":None,"state":"HELD","rawXmlSha256":{}}
    try:
        receipt["gradleExit"]=subprocess.run(api_argv(),stdin=subprocess.DEVNULL).returncode
        receipt["rawXmlSha256"]=raw_hashes()
        require(g["owner_checked"](args));check_apks()
        receipt["postAbsent"]=g["wait_comms_absent"](args);require(receipt["postAbsent"])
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
    host_ok=host_verified();h=g["collect_host"](TASK,HOST_IDS);raw=raw_hashes()
    recp=p/"focused-api-run.json";completed=False;rc=1
    if g["regular_path"](recp):
        rec=load(recp);require(same(rec) and rec["expected"]==2 and rec["state"] in ("HELD","COMPLETED"))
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
    require(host_ok==host_verified() and h==g["collect_host"](TASK,HOST_IDS) and raw==raw_hashes())
    ok=apks and host_ok and completed and cleanup and rc==0 and original["valid"] is True and strict and other_absent
    refs={name:sha(p/name) for name in ("selection-off.json","selection-apks.json","focused-host.json","focused-api-run.json","selection-cleanup.json") if g["regular_path"](p/name)}
    if ok:require(len(refs)==5)
    write(p/"focused-observation.json",{**identity(),"hostExpected":12,"hostPassed":h["passed"],"hostExact":host_ok,
        "apiExpected":2,"apiPassed":result["passed"],"apiStrictXmlExact":strict,"apiRawXmlSha256":raw,
        "originalVerifierReceiptSha256":sha(cli_path),"fixedReceiptSha256":refs,"otherModuleXmlAbsent":other_absent,"ownerBeforeAfterVerified":completed,
        "cleanupVerified":cleanup,"apksBound":apks,"focusedExactPassed":14 if ok else None,"valid":bool(ok)})
    print("Focused global incoming call synthetic gate:", "PASS" if ok else "HELD")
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
        print("Focused global incoming call fixed gate held.");raise SystemExit(1)
