"""Focused four existing child chrome navigation cases; correction only, not an aggregate gate."""
import hashlib,json,os,re,runpy,subprocess,sys
from pathlib import Path
from xml.etree import ElementTree as ET

ROOT=Path("qa/android")
PARENT="6a2dac4550cc8e0527b852ac8a15d924da971225"
BRANCH="refs/heads/kmp-native/android-child-chrome-focused"
SCOPE="offline-android-child-chrome-focused-4"
INVENTORY=ROOT/"child-chrome-focused-api.json"
INVENTORY_SHA="066b30648020a067c5e820819d08d0a4bb72b923f50a7feebdf721c2ae5cb7f4"
B=runpy.run_path(str(ROOT/"combined-isolated-coverage.py"),run_name="_reviewed_off_and_owner")
require=B["require"];sha=B["sha"];load=B["load"];write=B["write"];proof=B["proof"];xml_paths=B["xml_paths"]
ORDER=("androidApp",)
COUNTS={"androidApp":4}
CASES=["app.hypou.nativepreview.HostAdaptiveNavigationTest#barAndRailRetainSelectionAndContentDuringWindowResize","app.hypou.nativepreview.HostAdaptiveNavigationTest#navigationBadgeUsesDestinationSemanticsAndNeverMasksFailureAsZero","app.hypou.nativepreview.HostAdaptiveNavigationTest#focusedActualCommsConversationAndHistoryHideBarAndRailWithoutDraftRemount","app.hypou.nativepreview.HostAdaptiveNavigationTest#exactOldCommsChromeReporterCannotHideReplacementOwnerTabOrRoute"]

def identity():
    s=os.environ.get("GITHUB_SHA","");r=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",s) and s!=PARENT and re.fullmatch("[1-9][0-9]{0,20}",r))
    require(os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH and os.environ.get("GITHUB_RUN_ATTEMPT")=="1")
    return {"schema":1,"source":s,"parent":PARENT,"runId":r,"runAttempt":"1","scope":SCOPE,
            "diagnosticOnly":True,"syntheticOnly":True,"deviceApi":35,"physical":False,"provider":False,"production":False,"staging":False,
            "ordinaryGateValidated":False,"combinedExactPassed":None,"sameProcessStressValidated":False,"sameProcessStressUnresolved":True,
            "launcherValidated":False,"cameraBindingValidated":False,"syntheticCommsActivitiesValidated":False,"releaseCandidateValidation":False,
            "hostJvmValidated":False,"full1280Validated":False,"nativeFailureRootCauseUnresolved":True,"sourceCorrectionOnly":True,"prior1277Of1280Held":True,"priorRun":"53221584379","priorZipSha256":"482e095e4d72ca4aaf618261134acd1e3075d1cbf1a9fcac812fc2425cdb9c99","inventorySha256":INVENTORY_SHA}

def same(value):
    ident=identity();return all(type(value.get(k)) is type(v) and value.get(k)==v for k,v in ident.items())

def plan():
    require(sha(INVENTORY)==INVENTORY_SHA)
    old=ROOT/"combined-isolated-1280-api-inventory.json";require(sha(old)==B["API_SHA"])
    old=load(old);j=load(INVENTORY)
    require(set(old)==set(B["ORDER"]) and set(j)==set(ORDER))
    for m in ORDER:
        v=j[m];require(type(v) is list and len(v)==COUNTS[m] and len(set(v))==len(v))
        require(all(type(x) is str and B["PATTERN"].fullmatch(x) for x in v) and v==CASES and set(v)<=set(old[m]))
    require(sha(INVENTORY)==INVENTORY_SHA);return j

def command(m,ids):
    require(m in ORDER and ids==plan()[m])
    # Exact ordinary connected command shape and all 19 immutable OFF options.
    require(len(B["FLAGS"])==19)
    return ["timeout","--kill-after=10s","900s","bash","gradlew","--console=plain",*B["FLAGS"],"-Pandroid.testInstrumentationRunnerArguments.hypouOwnedFocusDiagnostic=1","-Pandroid.testInstrumentationRunnerArguments.class="+",".join(ids),":"+m+":connectedDebugAndroidTest"]

def apk_state():
    p=proof();off,app=B["off_receipt"](p)
    require(off.get("apkSha256")==sha(app))
    analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
    require(analyzer.is_absolute() and analyzer.is_file() and os.access(analyzer,os.X_OK))
    before=sha(app)
    manifest=B["fixed_capture"]([str(analyzer),"manifest","print",str(app)])
    require(hashlib.sha256(manifest).hexdigest()==off["manifestSha256"] and sha(app)==before)
    tests={}
    for m in ORDER:
        a=B["apk_path"](m);before_test=sha(a)
        projection=B["manifest_ok"](B["fixed_capture"]([str(analyzer),"manifest","print",str(a)]),m)
        require(sha(a)==before_test);tests[m]={**projection,"sha256":before_test}
    require(sha(app)==before)
    return {"appSha256":before,"appManifestSha256":off["manifestSha256"],"offReceiptSha256":sha(p/"selection-off.json"),"listingVideoStatusFlagFalse":True,"testApks":tests}

def bind_apks():
    plan();write(proof()/"focus-apks.json",{**identity(),**apk_state()})

def check_apks():
    j=load(proof()/"focus-apks.json");require(same(j) and j=={**identity(),**apk_state()})

def raw_map(module):
    return {str(p):sha(p) for p in xml_paths(module)}

def execute(args):
    selected=plan();check_apks()
    require(not any(xml_paths(m) for m in B["ORDER"]))
    states={m:{"state":"NOT_RUN_AFTER_HOLD","gradleExit":None,"ownerBefore":False,"ownerAfter":False,"raw":{}} for m in ORDER}
    stop=False
    for m in ORDER:
        if stop:continue
        v=states[m]
        try:
            require(B["owner_checked"](args));check_apks();require(not xml_paths(m));v["ownerBefore"]=True
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):
            v["state"]="HELD_PRECHECK";stop=True;continue
        try:
            rc=subprocess.run(command(m,selected[m]),stdin=subprocess.DEVNULL).returncode
            v["gradleExit"]=rc
        except OSError:
            v["state"]="HELD_TRANSPORT";stop=True;continue
        try:
            require(B["owner_checked"](args));check_apks();v["ownerAfter"]=True
            v["raw"]=raw_map(m)
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):
            v["state"]="HELD_POSTCHECK";stop=True;continue
        if type(rc) is not int or rc<0 or rc>=124:
            v["state"]="HELD_TIMEOUT_OR_TRANSPORT";stop=True;continue
        v["state"]="COMPLETED"
    write(proof()/"focus-module-runs.json",{**identity(),"states":states})
    return 0 if all(v["state"]=="COMPLETED" and v["gradleExit"]==0 for v in states.values()) else 1

def verify():
    p=proof();target=plan();check_apks()
    runs=load(p/"focus-module-runs.json");cleanup=load(p/"selection-cleanup.json")
    require(same(runs) and same(cleanup) and set(runs["states"])==set(ORDER))
    require(not any(xml_paths(m) for m in B["ORDER"] if m not in ORDER))
    all_raw={m:raw_map(m) for m in ORDER}
    state=runs["states"]
    complete=all(v["state"]=="COMPLETED" and type(v["gradleExit"]) is int and v["gradleExit"]==0 and v["ownerBefore"] is True and v["ownerAfter"] is True and v["raw"]==all_raw[m] for m,v in state.items())
    clean=cleanup.get("cleanupCategory")=="VERIFIED" and cleanup.get("cleanupVerified") is True
    strict=all(B["strict_cases"](xml_paths(m),target[m]) for m in ORDER)
    result=p/"focus-api-raw-result.json";require(not result.exists() and not result.is_symlink())
    cli=subprocess.run([sys.executable,"-I","-B",str(ROOT/"verify-instrumentation.py"),".",str(INVENTORY),str(result),"--gradle-exit",str(0 if complete else 1)],stdin=subprocess.DEVNULL,timeout=30).returncode
    require(cli in (0,1))
    cli_receipt=load(result);verifier=runpy.run_path(str(ROOT/"verify-instrumentation.py"),run_name="_strict_api_readback")
    own=verifier["collect"](Path("."),target);own["inventorySha256"]=INVENTORY_SHA;own["gradleExitCode"]=0 if complete else 1
    own["valid"]=own["valid"] and complete
    require(cli_receipt==own and (cli==0)==own["valid"])
    require(type(own["expected"]) is int and own["expected"]==4 and all(raw_map(m)==all_raw[m] for m in ORDER))
    check_apks();require(not any(xml_paths(m) for m in B["ORDER"] if m not in ORDER))
    passed=bool(complete and clean and strict and own["valid"] and own["passed"]==4)
    write(p/"focus-observation.json",{**identity(),"expected":4,"passed":own["passed"],"failed":own["failed"],"errored":own["errored"],"skipped":own["skipped"],"notRun":own["notRun"],
        "rawXmlSha256":all_raw,"rawResultSha256":sha(result),"apksReceiptSha256":sha(p/"focus-apks.json"),"moduleRunsSha256":sha(p/"focus-module-runs.json"),
        "cleanupReceiptSha256":sha(p/"selection-cleanup.json"),"offReceiptSha256":sha(p/"selection-off.json"),"allApksVerified":True,"ownerBeforeAfterVerified":complete,"cleanupVerified":clean,"strictXmlVerified":strict,"focusedExactPassed":passed})
    return 0 if passed else 1

def main(argv):
    identity();p=proof()
    if argv==["bind-apks"]:bind_apks();return 0
    if len(argv)==6 and argv[0] in ("owner","host","cleanup-list","run"):
        if argv[0]=="owner":return 0 if B["owner_checked"](argv[1:]) else 1
        if argv[0]=="host":print(B["host_state"](argv[1:]));return 0
        if argv[0]=="cleanup-list":print(B["cleanup_list"](argv[1:]));return 0
        return execute(argv[1:])
    if len(argv)==2 and argv[0]=="cleanup":
        require(argv[1] in B["CLEANUP_CATEGORIES"].values());write(p/"selection-cleanup.json",{**identity(),"cleanupCategory":argv[1],"cleanupVerified":argv[1]=="VERIFIED"});return 0
    if argv==["verify"]:return verify()
    return 1
if __name__=="__main__":
    try:raise SystemExit(main(sys.argv[1:]))
    except (ValueError,KeyError,TypeError,IndexError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("Focused child chrome synthetic gate held.");raise SystemExit(1)
