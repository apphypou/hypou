"""One isolated optional Android feature subset. Never validates ordinary 860/878."""
import hashlib, json, os, re, runpy, subprocess, sys, time
from pathlib import Path
from xml.etree import ElementTree as ET

PARENT="47fd81774a7418f496277c0a8107f14e0a287e96"
BRANCH="refs/heads/kmp-native/android-account-avatar-diagnostic"
FULL_SHA="251e30186e72986ebce0104bc4de75bc0a783d595dfa51054b28af2e504256f8"
TARGET_SHA="dc3ff99d5856c5f5002652e4095aeacded60ad83eb8f7035ece24003f4090c88"
FULL_COUNTS={"androidApp":33,"feature-account":32,"feature-comms":49,"feature-explore":55,"feature-market":78}
ORDER=("feature-account",)
ADDED={"feature-account":["app.hypou.account.AndroidProfileAvatarUiProof#exactHomeMemberExplicitPhotoSelectionPreviewAndSaveOnlyOnce","app.hypou.account.AndroidProfileAvatarUiProof#homeWithoutExactHostMemberWitnessOffersNoAvatarPicker","app.hypou.account.AndroidProfileAvatarUiProof#onboardingNewPickerRetiresPreviousDraftAndContinueWaitsForExactNewResult","app.hypou.account.AndroidProfileAvatarUiProof#replacingRegistryNeverRelaunchesOldAttemptAndStaleCallbackCannotOpenImage","app.hypou.account.AndroidProfileAvatarUiProof#uncertainLaunchCannotRepeatAndOldOwnerCallbackCannotAttachToNewOwner","app.hypou.account.AndroidProfileAvatarUiProof#pausedUploadCannotPublishOrPatchUntilFreshExplicitSave","app.hypou.account.AndroidProfileAvatarUiProof#settingsUsesSameExplicitPhotoSaveWithoutOldAutomaticUpload","app.hypou.account.AndroidTypedRegionUiProof#providerOffManualProfileHasNoSearchAndClearsChangedPair","app.hypou.account.AndroidTypedRegionUiProof#establishedUserExplicitSearchAndSelectionOnlyWritesRoundedPair","app.hypou.account.AndroidTypedRegionUiProof#newOnboardingSelectionUsesPlainInsertAndMovesToInterests","app.hypou.account.AndroidTypedRegionUiProof#editingManualTextAfterSuggestionRetiresCoordinatesBeforeSave","app.hypou.account.AndroidTypedRegionUiProof#oldSearchCannotPopulateAfterPauseResumeOrDispatchProfileWrite","app.hypou.account.AndroidTypedRegionUiProof#replacingLookupPortRetiresOldResultAndDoesNotCallNewPortWithoutTap"]}
INHERITED={"feature-account":["app.hypou.account.NativeAccountFlowTest#sameOwnerOnboardingNotifiesHostOnlyAfterFreshProfile","app.hypou.account.NativeAccountFlowTest#staleEditorAfterIdentitySwitchCannotMutateNewAccount","app.hypou.account.AndroidOnboardingFinalChoiceTest#exploreChoiceIsExplicitAndRetiredHostTapCannotComplete","app.hypou.account.AndroidOnboardingFinalChoiceTest#finalPageDoesNotCompleteAndBackPreservesInterestsThenFirstListingIsExplicit","app.hypou.account.AndroidOnboardingFinalChoiceTest#unknownFinalChoiceCannotBeDiscardedByBackAndSameChoiceOnlyVerifies","app.hypou.account.NativeInterestSettingsUiTest#failedBlockedReadDoesNotPreventIndependentInterestsOrAvatarEntry","app.hypou.account.AndroidProfileAvatarHomeProof#homeAvatarTicketRetiresOnEditAndPauseAndNeverRebindsOnReturn"]}
CLASSES=("app.hypou.account.AndroidProfileAvatarUiProof","app.hypou.account.AndroidTypedRegionUiProof")
PATTERN=re.compile(r"[A-Za-z][A-Za-z0-9_.]*#[A-Za-z][A-Za-z0-9_]*")
RUNNER="androidx.test.runner.AndroidJUnitRunner"
TEST_MANIFESTS={
    "androidApp":("app.hypou.nativepreview.test","app.hypou.nativepreview",RUNNER),
    "feature-account":("app.hypou.account.kmp.test","app.hypou.account.kmp.test",RUNNER),
    "feature-explore":("app.hypou.explore.kmp.test","app.hypou.explore.kmp.test",RUNNER),
    "feature-comms":("app.hypou.comms.kmp.test","app.hypou.comms.kmp.test","app.hypou.comms.HypouOwnedCommsTestRunner"),
    "feature-market":("app.hypou.market.kmp.test","app.hypou.market.kmp.test",RUNNER)}
FLAGS=("-Phypou.enableStaging=false","-Phypou.stagingHost=","-Phypou.stagingPublicKey=",
    "-Phypou.androidGoogleEnabled=false","-Phypou.androidGoogleWebClientId=","-Phypou.androidPreviewLinks=false","-Phypou.androidListingVideoStatus=false",
    "-Phypou.enableVoiceSdk=false","-Phypou.androidVoiceEnabled=false","-Phypou.androidLiveKitHost=",
    "-Phypou.enableFcmSdk=false","-Phypou.androidFcmEnabled=false","-Phypou.androidFcmExpectedOrigin=",
    "-Phypou.androidFcmProjectId=","-Phypou.androidFcmExpectedProjectId=","-Phypou.androidFcmSenderId=",
    "-Phypou.androidFcmAppId=","-Phypou.androidFcmExpectedAppId=","-Phypou.androidFcmPublicClientKey=")
ROOT=Path("qa/android")
SCOPE="optional-android-account-avatar-ui"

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
    path=Path(os.environ["RUNNER_TEMP"])/"hypou-android-account-avatar-proof"
    require(path.is_absolute() and path.is_dir() and not path.is_symlink())
    return path

def identity_matches(j,identity):
    return type(j) is dict and all(j.get(k)==v for k,v in identity.items())

def plan(full,target):
    require(type(full) is dict and type(target) is dict and set(full)==set(FULL_COUNTS) and set(target)==set(ORDER))
    for m,ids in full.items():
        require(type(ids) is list and len(ids)==FULL_COUNTS[m] and len(set(ids))==len(ids) and all(type(x) is str and PATTERN.fullmatch(x) for x in ids))
    ids=target["feature-account"]
    require(type(ids) is list and ids==ADDED["feature-account"]+INHERITED["feature-account"] and len(ids)==20 and
        len(set(ids))==20 and all(PATTERN.fullmatch(x) for x in ids))
    require([sum(x.startswith(c+"#") for x in ADDED["feature-account"]) for c in CLASSES]==[7,6])
    require(not set(ADDED["feature-account"]).intersection(x for values in full.values() for x in values))
    require(set(INHERITED["feature-account"])<=set(full["feature-account"]))
    require(sum(map(len,full.values()))==247)
    return target

def checked_plan():
    f=ROOT/"expected-instrumentation.json";t=ROOT/"account-avatar-ui-inventory.json"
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
    require(module=="feature-account" and ts=="35")
    return {"package":pkg,"targetPackage":target,"runner":runner,"minSdk":24,"targetSdk":int(ts)}

def apk_path(module):
    paths=list((Path(module)/"build/outputs/apk/androidTest/debug").glob("*.apk"))
    require(len(paths)==1 and regular_path(paths[0]))
    return paths[0]

def off_receipt(proof):
    off=load(proof/"ordinary-off.json")
    require(off.get("manifestVerified") is True and off.get("artifactRows")==110 and off.get("uniqueArtifactRows")==107 and off.get("identicalRepeatedArtifactRows")==3 and all(off.get(k) is False for k in ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    app=Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")
    require(off.get("scope")=="ordinary-android-compile-off" and sha(app)==off.get("apkSha256"))
    configs=[p for p in Path("androidApp/build/generated").rglob("BuildConfig.java")
        if str(p).endswith("/app/hypou/nativepreview/BuildConfig.java")]
    require(len(configs)==1 and sha(configs[0])==off.get("buildConfigSha256"))
    require(re.findall(r"\bboolean\s+HYPOU_ANDROID_LISTING_VIDEO_STATUS\s*=\s*([^;]+);",configs[0].read_text())==["false"])
    return off,app

def checked_unit(proof,identity):
    u=load(proof/"account-avatar-unit.json")
    require(all(u.get(k)==identity[k] for k in ("source","parent","runId","runAttempt")) and
        u.get("scope")=="optional-android-account-avatar-unit" and u.get("valid") is True and
        u.get("syntheticProfileAvatar") is True and u.get("actualAvatarUpload") is False and u.get("actualPersonalImage") is False and u.get("actualAccountWrite") is False and
        u.get("gradleResult")=="EXIT_ZERO" and u.get("generatedFlagFalse") is True and
        u.get("result")=="SYNTHETIC_ANDROID_PROFILE_AVATAR_UNIT_105_EXACT_PASS" and
        u.get("offReceiptSha256")==sha(proof/"ordinary-off.json") and
        u.get("counts")=={"passed":105,"missing":0,"failed":0,"skipped":0} and
        all(u.get(k) is False for k in ("ordinaryGateValidated","provider","production","staging","physical","emulator")))
    classes=u.get("classes")
    require(type(classes) is list and len(classes)==7)
    expected={"app.hypou.account.AndroidLogoutParityTest":19,"app.hypou.account.AccountTest":37,"app.hypou.account.AndroidScheduledDeletionTest":12,"app.hypou.account.AccountWorkflowIsolationTest":8,"app.hypou.account.AndroidTypedRegionProfileTest":11,"app.hypou.account.AndroidProfileLocationEditTest":7,"app.hypou.account.AndroidProfileAvatarTest":11}
    require({r.get("class"):r.get("passed") for r in classes}==expected and all(r.get("xmlStatus")=="EXACT_SET" and r.get("expected")==expected.get(r.get("class")) and r.get("missing")==0 and r.get("failed")==0 and r.get("skipped")==0 for r in classes))
    return sha(proof/"account-avatar-unit.json")

def bind_apks(identity,proof):
    checked_plan();off,app=off_receipt(proof);unit_sha=checked_unit(proof,identity)
    analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
    require(analyzer.is_absolute() and analyzer.is_file())
    apks={}
    for m in ORDER:
        path=apk_path(m);meta=manifest_ok(fixed_capture([str(analyzer),"manifest","print",str(path)]),m)
        apks[m]={**meta,"sha256":sha(path)}
    write(proof/"avatar-ui-apks.json",{**identity,"appSha256":sha(app),"offReceiptSha256":sha(proof/"ordinary-off.json"),"unitReceiptSha256":unit_sha,"testApks":apks})
    print("Isolated Android profile avatar: exact OFF app and account test APK min24 target35 bound.")
    
def check_apks(identity,proof):
    off,app=off_receipt(proof);j=load(proof/"avatar-ui-apks.json");unit_sha=checked_unit(proof,identity)
    require(identity_matches(j,identity) and j.get("appSha256")==sha(app) and j.get("offReceiptSha256")==sha(proof/"ordinary-off.json") and j.get("unitReceiptSha256")==unit_sha and set(j.get("testApks",{}))==set(ORDER))
    for m in ORDER:
        t=j["testApks"][m];pkg,target,runner=TEST_MANIFESTS[m]
        require(t.get("sha256")==sha(apk_path(m)) and [t.get(k) for k in ("package","targetPackage","runner","minSdk")]==[pkg,target,runner,24])
        require(type(t.get("targetSdk")) is int and 24<=t["targetSdk"]<=35)
        require(m=="feature-account" and t["targetSdk"]==35)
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
    require(module=="feature-account" and ids==ADDED[module]+INHERITED[module]);s=",".join(ids)
    return ["timeout","--kill-after=10s","420s","bash","gradlew","--console=plain",*FLAGS,
            "-Pandroid.testInstrumentationRunnerArguments.class="+s,
            ":"+module+":connectedDebugAndroidTest"]

def execute(identity,proof,args):
    target=checked_plan();check_apks(identity,proof)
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
    write(proof/"avatar-ui-module-runs.json",{**identity,"inventorySha256":TARGET_SHA,"states":statuses})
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
    runs=proof/"avatar-ui-module-runs.json";cleanup=proof/"avatar-ui-cleanup.json"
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
    modules={};ok=apks and clean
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
            "selected":20,"addedExpected":13,"inheritedExpected":7,"nonselectedInherited":240,
            "noExistingOrdinaryCasesSelected":False,"syntheticProfileAvatarUiValidated":bool(ok),"actualAvatarUpload":False,"actualPersonalImage":False,"actualAccountWrite":False,"generatedFlagFalse":apks,"added":groups["added"],"inherited":groups["inherited"],"selectedCasesPassed":groups["added"]["passed"]+groups["inherited"]["passed"],
            "apksBound":apks,"cleanupVerified":clean,"cleanupCategory":cleanup_category,"valid":bool(ok),"modules":modules,"rawXmlSha256":hashes}
    write(proof/"avatar-ui-observation.json",report)
    print("Optional Android feature subset raw passes:",report["selectedCasesPassed"],"/20; isolated synthetic Android avatar UI gate result:",("PASS" if ok else "HOLD"),"; ordinary gate unchanged.")
    return 0 if ok else 1

def main():
    mode=sys.argv[1];identity=run_identity();proof=proof_root()
    if mode=="bind-apks" and len(sys.argv)==2:bind_apks(identity,proof);return 0
    if mode=="owner" and len(sys.argv)==7:return 0 if owner_checked(sys.argv[2:]) else 1
    if mode=="host" and len(sys.argv)==7:print(host_state(sys.argv[2:]));return 0
    if mode=="cleanup-list" and len(sys.argv)==7:print(cleanup_list(sys.argv[2:]));return 0
    if mode=="run" and len(sys.argv)==7:return execute(identity,proof,sys.argv[2:])
    if mode=="cleanup" and len(sys.argv)==3:
        require(sys.argv[2] in CLEANUP_CATEGORIES.values());write(proof/"avatar-ui-cleanup.json",{**identity,"cleanupCategory":sys.argv[2],"cleanupVerified":sys.argv[2]=="VERIFIED"});return 0
    if mode=="verify" and len(sys.argv)==2:return verify(identity,proof)
    return 1

if __name__=="__main__":
    try:raise SystemExit(main())
    except (ValueError,KeyError,TypeError,IndexError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("Optional feature subset: fixed gate held.");raise SystemExit(1)
