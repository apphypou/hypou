"""Optional native tombstone protobuf category on one owned synthetic API35 AVD.
No coverage, native root cause, release, raw stack/log/XML/APK or physical/provider claim."""
import json,os,re,runpy,secrets,subprocess,sys,time
from pathlib import Path
from xml.etree import ElementTree as ET
ROOT=Path("qa/android")
PARENT="30acc10b3dacda7672e3ba5a76e0266c187dc981"
BRANCH="refs/heads/kmp-native/android-native-protobuf-diagnostic"
SCOPE="offline-android-native-protobuf-collector-diagnostic-v3"
B=runpy.run_path(str(ROOT/"combined-isolated-coverage.py"),run_name="_immutable_off_owner")
F=runpy.run_path(str(ROOT/"comms-diagnostic/fresh-process.py"),run_name="_immutable_manual_owner")
E=runpy.run_path(str(ROOT/"comms-diagnostic/exit-monitor.py"),run_name="_immutable_exit_monitor")
require=B["require"];sha=B["sha"];load=B["load"];write=B["write"];proof=B["proof"]
MODULE="feature-comms"
LEGACY9=["app.hypou.comms.AndroidNewHypeProof#atomicOpeningPermitStopsConnectionAndBodyDispatchWhenRouteRetiresOnIo","app.hypou.comms.AndroidNewHypeProof#backDuringHeldMembershipCannotDispatchMarker","app.hypou.comms.AndroidNewHypeProof#classifierRequiresExplicitNullsAndAcceptedStatus","app.hypou.comms.AndroidNewHypeProof#directHostRouteDoesNotMarkOpeningWithoutKnownHypeTap","app.hypou.comms.AndroidNewHypeProof#failedReadReceiptDoesNotMarkOrImplicitlyRetryOpening","app.hypou.comms.AndroidNewHypeProof#membershipFreshAcceptedAndExactPersonalReceiptGateOneWrite","app.hypou.comms.AndroidNewHypeProof#newHypeMovesToOrdinaryInboxOnlyAfterExplicitTapAndConfirmedOpening","app.hypou.comms.AndroidNewHypeProof#replacementOwnerCannotWriteAfterPriorMembershipRead","app.hypou.comms.AndroidNewHypeProof#retiredRouteCallbackAfterEitherFreshReadCannotDispatchWrite"]
COLLECTOR="app.hypou.comms.NativeTombstoneCollectorProof#collectExactPriorNativeCrash"
FIRST_GUEST=r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
nonce='__NONCE__'
held(){ printf 'FIRST_HELD\n'; exit; }
pid=$(pidof app.hypou.comms.kmp.test; rc=$?; printf '|%s' "$rc")
[ "$pid" = '|1' ] || held
fixed=$(
  (
    toybox timeout -k 1 120 am instrument --user 0 -w -r -e class '__LEGACY9__' -e hypouOwnedFocusDiagnostic 1 -e hypouOwnedCommsDiagnostic "$nonce" -e hypouOwnedCommsExitDiagnostic 1 -e hypouNativeTombstoneNonce "$nonce" app.hypou.comms.kmp.test/app.hypou.comms.HypouOwnedCommsTestRunner
    rc=$?
    printf '\n__HYPOU_NATIVE_FIRST_END_%s__\n' "$rc"
  ) | head -c 65537 | awk '
    { bytes+=length($0)+1;if(bytes>65536 || done)bad=1
      if($0 ~ /^__HYPOU_NATIVE_FIRST_END_(0|[1-9][0-9]{0,2})__$/){
        x=$0;sub(/^__HYPOU_NATIVE_FIRST_END_/,"",x);sub(/__$/,"",x)
        if(x+0>=124)bad=1;done=1
      } }
    END {if(!bad && done==1) print "FIRST_RETURNED";else print "FIRST_HELD"}'
) || fixed=FIRST_HELD
case "$fixed" in FIRST_RETURNED|FIRST_HELD) printf '%s\n' "$fixed";; *) held;; esac
"""
COLLECTOR_GUEST=r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
nonce='__NONCE__'
held(){ printf 'COLLECTOR_HELD\n'; exit; }
__GET_READY__
__PROC_NOT_VISIBLE__
ready=$(get_ready) || held
read -r package pid ticks <<EOF_READY
$ready
EOF_READY
[ "$package" = app.hypou.comms.kmp.test ] && [ "$package $pid $ticks" = "$ready" ] || held
old=$(pidof "$package"; rc=$?; printf '|%s' "$rc")
[ "$old" = '|1' ] && proc_not_visible || held
# Android15 PackageManagerShellCommand.java blob 7a53fe78... emits uid:
# after exact package name. Require sole user0 row; raw never leaves guest.
raw=$( (toybox timeout -k 1 5 pm list packages -U --user 0 "$package"; rc=$?; printf '|%s' "$rc") | head -c 129) || held
[ "$(printf '%s' "$raw" | wc -c)" -le 128 ] || held
uid=$(printf '%s' "$raw" | awk '
  NR==1 && /^package:app[.]hypou[.]comms[.]kmp[.]test uid:1[0-9]{4}$/ {uid=substr($2,5);next}
  NR==2 && $0=="|0" {ok=1;next}
  {bad=1}
  END {if(bad || NR!=2 || !ok || uid=="")exit 1;print uid}') || held
fixed=$(
(
  toybox timeout -k 1 25 am instrument --user 0 -w -r -e class 'app.hypou.comms.NativeTombstoneCollectorProof#collectExactPriorNativeCrash' -e hypouNativeCollector 1 -e hypouNativeCollectorNonce "$nonce" -e hypouNativeOldPid "$pid" -e hypouNativeOldUid "$uid" "$package/app.hypou.comms.HypouOwnedCommsTestRunner" | head -c 65537
  [ "$?" = 0 ] || exit 1
  printf '__HYPOU_NATIVE_COLLECTOR_END__\n'
) | awk '
  BEGIN{cl="app.hypou.comms.NativeTombstoneCollectorProof";te="collectExactPriorNativeCrash"}
  function fail(){bad=1}
  function reset(){c=0;t=0;n=0;u=0;id=0;s=0}
  {
    if(sentinel){fail();next}
    if($0=="__HYPOU_NATIVE_COLLECTOR_END__"){sentinel=1;next}
    bytes+=length($0)+1
    if(bytes>65536 || length($0)>4096 || NR>2048 || $0 ~ /[[:cntrl:]]/ || final){fail();next}
    if($0 ~ /^INSTRUMENTATION_STATUS: hypouNativeProjection=/ && stage==1 && !proj && !pending){
        x=substr($0,length("INSTRUMENTATION_STATUS: hypouNativeProjection=")+1);pending=1;next
    }
    if(pending){
        if($0!="INSTRUMENTATION_STATUS_CODE: 71"){fail();next}
        pending=0;proj++
        if(x=="HELD")category="HELD"
        else if(x ~ /^(SEGV|ABRT|BUS|ILL|FPE):(MAPERR|ACCERR|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE):(JNI_DETECTED|CHECK_FAILED|UNKNOWN_HELD)$/){
            split(x,z,":")
            if((z[1]!="SEGV" && z[2]!="OTHER") || (z[4]=="NONE" && z[5]!="NONE"))fail()
            else if(z[6]!="UNKNOWN_HELD" && (z[1]!="ABRT" || z[2]!="OTHER" || z[3]!="LIBC" || z[4]!="ART"))fail()
            else category=x
        }else fail()
        next
    }
    if($0=="INSTRUMENTATION_STATUS: class=" cl && stage<2){if(++c!=1)fail();next}
    if($0=="INSTRUMENTATION_STATUS: test=" te && stage<2){if(++t!=1)fail();next}
    if($0=="INSTRUMENTATION_STATUS: numtests=1" && stage<2){if(++n!=1)fail();next}
    if($0=="INSTRUMENTATION_STATUS: current=1" && stage<2){if(++u!=1)fail();next}
    if($0=="INSTRUMENTATION_STATUS: id=AndroidJUnitRunner" && stage<2){if(++id!=1)fail();next}
    if(($0=="INSTRUMENTATION_STATUS: stream=" || $0=="INSTRUMENTATION_STATUS: stream=.") && stage<2){if(++s!=1)fail();next}
    if(stage==0 && s==1 && $0==cl ":")next
    if($0=="" && !final)next
    if(($0=="INSTRUMENTATION_STATUS_CODE: 1" && stage==0) || ($0=="INSTRUMENTATION_STATUS_CODE: 0" && stage==1)){
      if(c!=1 || t!=1 || n!=1 || u!=1 || id!=1 || s!=1 || (stage==1 && proj!=1))fail()
      stage++;reset();next
    }
    if(stage==2 && $0=="INSTRUMENTATION_RESULT: stream=" && ++stream==1)next
    if(stage==2 && stream==1 && $0 ~ /^Time: [0-9]+(\.[0-9]+)?$/ && ++total==1)next
    if(stage==2 && stream==1 && total==1 && $0=="OK (1 test)" && ++ok==1)next
    if(stage==2 && stream==1 && total==1 && ok==1 && $0=="INSTRUMENTATION_CODE: -1"){final=1;next}
    fail()
  }
  END{
    if(!bad && sentinel==1 && final==1 && stage==2 && proj==1 && !pending && category!="HELD")
        print "COLLECTOR=" category
    else print "COLLECTOR_HELD"
  }'
) || fixed=COLLECTOR_HELD
case "$fixed" in COLLECTOR=*) printf '%s\n' "$fixed";; *) held;; esac
"""
PHASES=["READY","NEW_HYPE_BACK_FIXTURE","NEW_HYPE_BACK_MOUNT","NEW_HYPE_BACK_INBOX","NEW_HYPE_BACK_OPEN",
        "NEW_HYPE_BACK_ENTERED","NEW_HYPE_BACK_NAVIGATE","NEW_HYPE_BACK_RELEASE","NEW_HYPE_BACK_RETURN_AND_DISCONNECT"]
FILES=("comms-observations.json","comms-exit-observations.json","comms-native-observations.json")
CATEGORIES=re.compile(r"(SEGV|ABRT|BUS|ILL|FPE):(MAPERR|ACCERR|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE)")

def identity():
    s=os.environ.get("GITHUB_SHA","");r=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",s) and s!=PARENT and re.fullmatch("[1-9][0-9]{0,20}",r) and os.environ.get("GITHUB_RUN_ATTEMPT")=="1"
        and os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"scope":SCOPE,"source":s,"parent":PARENT,"runId":r,"runAttempt":"1","diagnosticOnly":True,"affectsGate":False,
        "ordinaryGateValidated":False,"sameProcessStressUnresolved":True,"sameProcessStressValidated":False,"combinedExactPassed":None,
        "nativeFailureRootCauseUnresolved":True,"releaseCandidateValidation":False,"physical":False,"production":False,"provider":False,"staging":False,
        "launcherValidated":False,"cameraBindingValidated":False,"syntheticCommsActivitiesValidated":False,"coverageClaim":False,
        "priorIntegratedRun":"53221584379","priorIntegratedArtifact":"18434283670","priorIntegratedZipSha256":"482e095e4d72ca4aaf618261134acd1e3075d1cbf1a9fcac812fc2425cdb9c99",
        "priorIntegrated1277Of1280Held":True,"priorExactNativeHeld":True,
        "priorDiagnosticRun":"53226699024","priorDiagnosticJob":"164829900213","priorDiagnosticArtifact":"18436656539",
        "priorDiagnosticZipSha256":"7a3a1b5b4b6d8953b2455205be71469ddce586fb2e3800ff030b7c9243d4cb31",
        "priorDiagnosticStockReason":"HELD_PID_POLL_AMBIGUOUS_MULTI_EMITTER_PRESENT","priorCollectorNotAttempted":True,
        "priorProjectionRun":"53228493965","priorProjectionJob":"164835704538","priorProjectionArtifact":"18437512550",
        "priorProjectionZipSha256":"7a58bff9e507e63ac009b1b4569ee3c0da38d91dc6575394a4628cfc155582ba",
        "priorProjectionCategory":"ABRT:OTHER:LIBC:ART:OTHER","priorProjectionVerified":True}
def same(j):
    return type(j) is dict and all(type(j.get(k)) is type(v) and j.get(k)==v for k,v in identity().items())
def plan():
    p=ROOT/"expected-instrumentation.json";require(sha(p)==B["FULL_SHA"])
    require(sha(ROOT/"native-protobuf-schema-android15-r17.proto")=="10ac2bc9bc0b6c1d2be35465b2aba475ccb9c71a03ceb3457f14c85f06f2e2a0")
    old=load(p)[MODULE];require(len(old)==49 and len(set(old))==49)
    selected=[x for x in old if x.startswith("app.hypou.comms.AndroidNewHypeProof#")]
    require(selected==LEGACY9 and len(selected)==9 and COLLECTOR not in old)
    return selected
def apk_state():
    p=proof();off,app=B["off_receipt"](p);analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
    require(analyzer.is_absolute() and analyzer.is_file() and os.access(analyzer,os.X_OK))
    before=sha(app);manifest=B["fixed_capture"]([str(analyzer),"manifest","print",str(app)])
    import hashlib
    require(hashlib.sha256(manifest).hexdigest()==off["manifestSha256"] and sha(app)==before)
    test=B["apk_path"](MODULE);digest=sha(test)
    meta=B["manifest_ok"](B["fixed_capture"]([str(analyzer),"manifest","print",str(test)]),MODULE)
    require(meta=={"package":F["PACKAGE"],"targetPackage":F["PACKAGE"],"runner":F["RUNNER"],"minSdk":24,"targetSdk":35}
        and sha(test)==digest and sha(app)==before)
    return {"appSha256":before,"appManifestSha256":off["manifestSha256"],"offReceiptSha256":sha(p/"selection-off.json"),
        "listingVideoStatusFlagFalse":True,"testApk":{**meta,"sha256":digest}}
def bind():
    plan();write(proof()/"focus-apks.json",{**identity(),**apk_state()})
def check_apks():
    j=load(proof()/"focus-apks.json");require(same(j) and j=={**identity(),**apk_state()});return j
def guest(adb,serial,script,timeout,maximum=128):
    return F["fixed_command"]([adb,"-s",serial,"shell",script],timeout=timeout,maximum=maximum)
def package_state(adb,serial,test_sha):
    require(re.fullmatch("[0-9a-f]{64}",test_sha))
    return guest(adb,serial,F["APK_GUEST"].replace("__APK_SHA__",test_sha),20,32)
def scripts(nonce):
    require(re.fullmatch("[0-9a-f]{32}",nonce))
    g=E["GUEST"];a=g.index("get_ready() {");b=g.index("# The sentinel tracks",a)
    ready=g[a:b].rstrip()
    require(ready.startswith("get_ready() {") and ready.endswith("}") and ready.count("HypouCommsExitDiag")==3)
    first=FIRST_GUEST.replace("__NONCE__",nonce).replace("__LEGACY9__",",".join(plan()))
    a=g.index("proc_not_visible() {");b=g.index("ready=''",a)
    gone=g[a:b].rstrip();require(gone.startswith("proc_not_visible() {") and gone.endswith("}"))
    collector=COLLECTOR_GUEST.replace("__NONCE__",nonce).replace("__GET_READY__",ready).replace("__PROC_NOT_VISIBLE__",gone)
    require("__NONCE__" not in first+collector and "__GET_READY__" not in collector and "__PROC_NOT_VISIBLE__" not in collector and "__LEGACY9__" not in first)
    return first,collector
def valid_category(raw):
    if type(raw) is not bytes or len(raw)>128 or not raw.startswith(b"COLLECTOR=") or not raw.endswith(b"\n"):return None
    try:c=raw[10:-1].decode("ascii")
    except UnicodeError:return None
    m=CATEGORIES.fullmatch(c)
    if not m or (m[1]!="SEGV" and m[2]!="OTHER") or (m[4]=="NONE" and m[5]!="NONE"):return None
    return c
ABORT_FAMILIES=("JNI_DETECTED","CHECK_FAILED","UNKNOWN_HELD")
def family_for_category(category,family):
    return family in ABORT_FAMILIES and (family=="UNKNOWN_HELD" or category.split(":")[:4]==["ABRT","OTHER","LIBC","ART"])
def valid_projection(raw):
    if type(raw) is not bytes or len(raw)>128 or not raw.endswith(b"\n"):return None
    category,sep,tail=raw[:-1].rpartition(b":")
    if not sep:return None
    try:family=tail.decode("ascii")
    except UnicodeError:return None
    c=valid_category(category+b"\n")
    if c is None or not family_for_category(c,family):return None
    return c,family
def fixed_receipts():
    p=proof();out={}
    for n in FILES:
        f=p/n
        if B["regular_path"](f):out[n]=sha(f)
    return out
# Original stock receipt stays HELD on a later multi-PID observation.
# The exact poll label can only follow successful original initial singleton
# READY PID + matching kernel start ticks + start-time proof. We neither
# classify the second PID nor accept it as the victim; separate collector
# uses the old nonce-bound READY emitter and its own app UID exit record.
NONE="NONE"
EXACT_STOCK="EXACT_STOCK_NATIVE_TEXT_HELD"
AMBIGUOUS_STOCK="INITIAL_EXACT_EMITTER_STOCK_AMBIGUOUS"
MULTI_REASON="HELD_PID_POLL_AMBIGUOUS_MULTI_EMITTER_PRESENT"
PHASE_SCOPE="optional-full-integration-comms-phase-diagnostic"
EXIT_SCOPE="optional-ordinary-comms-guest-exit-reason"
NATIVE_SCOPE="optional-ordinary-comms-guest-native-category"
COMMON={"schema","scope","diagnosticOnly","ordinaryGateValidated","source","runId","runAttempt"}
def receipt_ok(j,scope,extra):
    i=identity()
    return type(j) is dict and set(j)==COMMON|set(extra) and type(j.get("schema")) is int and j["schema"]==1 and j.get("scope")==scope and all(
        type(j.get(k)) is type(i[k]) and j.get(k)==i[k] for k in ("source","runId","runAttempt")) and j.get("diagnosticOnly") is True and j.get("ordinaryGateValidated") is False
def admission_from(phase,exit_receipt,native,refs,native_absent):
    try:
        require(receipt_ok(phase,PHASE_SCOPE,{"events","errors"}) and receipt_ok(exit_receipt,EXIT_SCOPE,{"reason"}))
        require(phase["errors"]==[] and type(phase["events"]) is list and len(phase["events"])==len(PHASES))
        ev=phase["events"];require(all(type(x) is dict and set(x)=={"sequence","phase","category","monotonicNs"} for x in ev))
        require([x["phase"] for x in ev]==PHASES and [x["sequence"] for x in ev]==list(range(1,len(PHASES)+1))
            and all(type(x["sequence"]) is int and x["category"]=="NONE" and type(x["monotonicNs"]) is int and x["monotonicNs"]>0 for x in ev)
            and all(a["monotonicNs"]<=b["monotonicNs"] for a,b in zip(ev,ev[1:])))
        require(type(refs) is dict and all(type(k) is str and type(v) is str and re.fullmatch("[0-9a-f]{64}",v) for k,v in refs.items()))
        if exit_receipt["reason"]=="CRASH_NATIVE":
            require(not native_absent and set(refs)==set(FILES) and receipt_ok(native,NATIVE_SCOPE,
                {"exitReason","nativeCategory","rejectionCategory","timeRejectionCategory","scalarRejectionCategory","frameRejectionCategory"}))
            require(native["exitReason"]=="CRASH_NATIVE" and native["nativeCategory"]=="NATIVE=HELD" and native["rejectionCategory"]=="UNSUPPORTED_HELD"
                and all(native[k]=="NONE" for k in ("timeRejectionCategory","scalarRejectionCategory","frameRejectionCategory")))
            return EXACT_STOCK
        if exit_receipt["reason"]==MULTI_REASON:
            require(native_absent is True and native is None and set(refs)==set(FILES[:2]))
            return AMBIGUOUS_STOCK
        return NONE
    except (ValueError,KeyError,TypeError,OSError):return NONE
def collector_admission():
    p=proof()
    try:
        refs=fixed_receipts()
        if not set(FILES[:2])<=set(refs):return NONE
        native_path=p/FILES[2];absent=not native_path.exists() and not native_path.is_symlink()
        if not absent and FILES[2] not in refs:return NONE
        result=admission_from(load(p/FILES[0]),load(p/FILES[1]),None if absent else load(native_path),refs,absent)
        return result if fixed_receipts()==refs else NONE
    except (ValueError,KeyError,TypeError,OSError):return NONE
def admission_model():
    import copy
    i=identity()
    def rec(scope,extra):
        return {k:i[k] for k in ("schema","source","runId","runAttempt","diagnosticOnly","ordinaryGateValidated")}|{"scope":scope}|extra
    phase=rec(PHASE_SCOPE,{"events":[{"sequence":i+1,"phase":p,"category":"NONE","monotonicNs":100+i} for i,p in enumerate(PHASES)],"errors":[]})
    multi=rec(EXIT_SCOPE,{"reason":MULTI_REASON})
    exact=rec(EXIT_SCOPE,{"reason":"CRASH_NATIVE"})
    native=rec(NATIVE_SCOPE,{"exitReason":"CRASH_NATIVE","nativeCategory":"NATIVE=HELD","rejectionCategory":"UNSUPPORTED_HELD",
        "timeRejectionCategory":"NONE","scalarRejectionCategory":"NONE","frameRejectionCategory":"NONE"})
    refs={k:"a"*64 for k in FILES[:2]};allrefs={**refs,FILES[2]:"b"*64}
    require(admission_from(phase,multi,None,refs,True)==AMBIGUOUS_STOCK)
    require(admission_from(phase,exact,native,allrefs,False)==EXACT_STOCK)
    cases=[]
    for reason in ("HELD_PID_INITIAL_AMBIGUOUS_MULTI_EMITTER_PRESENT","HELD_PID_POLL_AMBIGUOUS_MULTI_EMITTER_ABSENT",
        "HELD_PID_POLL_AMBIGUOUS_MULTI_EMITTER_AMBIGUOUS","HELD_PID_POLL_AMBIGUOUS_MULTI_CANONICAL","HELD_PID_CHANGED","HELD_START","USER_REQUESTED","CRASH_NATIVE"):
        cases.append((phase,{**multi,"reason":reason},None,refs,True))
    for key,val in (("source","f"*40),("scope",NATIVE_SCOPE),("runId","2"),("schema",True),("diagnosticOnly",False),("ordinaryGateValidated",True)):
        cases.append((phase,{**multi,key:val},None,refs,True))
    cases += [(phase,multi,native,allrefs,False),(phase,multi,None,refs,False),(phase,multi,None,allrefs,True),
        (phase,multi,None,{FILES[0]:"a"*64},True),(phase,multi,None,{**refs,FILES[1]:"bad"},True),
        (phase,{**multi,"extra":"bad"},None,refs,True),(phase,exact,native,refs,False)]
    for idx,key,val in ((0,"phase","OTHER"),(8,"phase","NEW_HYPE_BACK_DISCONNECT_ACK"),(4,"sequence",True),(5,"monotonicNs",1),(7,"category","OTHER"),(6,"extra","bad")):
        bad=copy.deepcopy(phase);bad["events"][idx][key]=val;cases.append((bad,multi,None,refs,True))
    cases.append(({**phase,"errors":["HELD"]},multi,None,refs,True))
    require(all(admission_from(*c)==NONE for c in cases))
    print("Native protobuf separate admission model: 2 positive / "+str(len(cases))+" denied.")
    return 0

def execute(args):
    p=proof();plan();apk=check_apks();digest=apk["testApk"]["sha256"]
    a=B["owner_args"](*args);adb,serial=a[:2]
    flags={"ownerBefore":False,"preProcessAbsent":False,"installedOnce":False,"installedExactBeforeFirst":False,"firstReturned":False,
        "victimAbsent":False,"firstBoundNative":False,"collectorAdmission":NONE,"installedExactBeforeCollector":False,"collectorAttempted":False,"collectorProcessAbsent":False,
        "installedExactAfterCollector":False,"ownerAfter":False,"category":None,"abortFamily":None}
    procs=[]
    try:
        require(not any((p/n).exists() or (p/n).is_symlink() for n in FILES))
        require(B["owner_checked"](args) and not any(B["xml_paths"](k) for k in B["ORDER"]))
        flags["ownerBefore"]=True
        require(B["wait_comms_absent"](args));flags["preProcessAbsent"]=True
        require(package_state(adb,serial,digest)==b"APK_ABSENT\n")
        require(B["owner_checked"](args));check_apks()
        test=B["apk_path"](MODULE);require(sha(test)==digest)
        installed=subprocess.run([adb,"-s",serial,"install","-t","--user","0",str(test)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=45)
        require(installed.returncode==0);flags["installedOnce"]=True
        require(B["owner_checked"](args) and package_state(adb,serial,digest)==b"APK_EXACT\n" and B["wait_comms_absent"](args))
        flags["installedExactBeforeFirst"]=True
        nonce=secrets.token_hex(16);first,collector=scripts(nonce)
        env={**os.environ,"HYPOU_COMMS_DIAGNOSTIC_NONCE":nonce}
        for script,name in (("final-comms-phase-monitor.py",FILES[0]),("final-comms-stock-exit-monitor.py",FILES[1])):
            procs.append(subprocess.Popen([sys.executable,"-I","-B",str(ROOT/script),adb,serial,str(p/name)],
                env=env,stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL))
        time.sleep(1);require(len(procs)==2 and all(x.poll() is None for x in procs) and B["owner_checked"](args))
        first_result=guest(adb,serial,first,130,32);flags["firstReturned"]=first_result==b"FIRST_RETURNED\n"
        # Finish the original observer before another same-package process.
        try:procs[1].wait(12)
        except subprocess.TimeoutExpired:pass
        for x in procs:B["end_observer"](x)
        procs=[]
        require(B["owner_checked"](args) and B["wait_comms_absent"](args));flags["victimAbsent"]=True
        require(flags["firstReturned"]);admission=collector_admission();require(admission in (EXACT_STOCK,AMBIGUOUS_STOCK))
        flags["collectorAdmission"]=admission;flags["firstBoundNative"]=admission==EXACT_STOCK
        refs=fixed_receipts();require(B["owner_checked"](args));check_apks()
        require(package_state(adb,serial,digest)==b"APK_EXACT\n" and B["wait_comms_absent"](args))
        flags["installedExactBeforeCollector"]=True;flags["collectorAttempted"]=True
        result=guest(adb,serial,collector,40,128)
        require(B["owner_checked"](args) and B["wait_comms_absent"](args));flags["collectorProcessAbsent"]=True
        require(package_state(adb,serial,digest)==b"APK_EXACT\n");flags["installedExactAfterCollector"]=True
        check_apks();require(B["owner_checked"](args) and fixed_receipts()==refs and collector_admission()==admission)
        flags["ownerAfter"]=True;projection=valid_projection(result)
        if projection is not None:flags["category"],flags["abortFamily"]=projection
    except (ValueError,KeyError,TypeError,OSError,ET.ParseError,subprocess.SubprocessError):pass
    finally:
        for x in procs:B["end_observer"](x)
        write(p/"native-protobuf-run.json",{**identity(),**flags,"fixedReceiptSha256":fixed_receipts(),"apksReceiptSha256":sha(p/"focus-apks.json")})
    return 0 if all(v is True for k,v in flags.items() if k not in ("category","abortFamily","firstBoundNative","collectorAdmission")) and flags["collectorAdmission"] in (EXACT_STOCK,AMBIGUOUS_STOCK) and flags["firstBoundNative"]==(flags["collectorAdmission"]==EXACT_STOCK) and flags["category"] is not None else 1

def verify():
    p=proof();plan();check_apks()
    r=load(p/"native-protobuf-run.json");c=load(p/"selection-cleanup.json")
    require(same(r) and same(c) and r["fixedReceiptSha256"]==fixed_receipts() and r["apksReceiptSha256"]==sha(p/"focus-apks.json"))
    names=("ownerBefore","preProcessAbsent","installedOnce","installedExactBeforeFirst","firstReturned","victimAbsent",
        "installedExactBeforeCollector","collectorAttempted","collectorProcessAbsent","installedExactAfterCollector","ownerAfter")
    require(all(type(r[k]) is bool for k in names))
    require(c["cleanupCategory"] in B["CLEANUP_CATEGORIES"].values() and type(c["cleanupVerified"]) is bool and
        c["cleanupVerified"]==(c["cleanupCategory"]=="VERIFIED"))
    category=r["category"]
    require(category is None or (type(category) is str and valid_category(("COLLECTOR="+category+"\n").encode("ascii"))==category))
    family=r["abortFamily"]
    require((category is None and family is None) or (type(family) is str and category is not None and family_for_category(category,family)))
    admission=collector_admission()
    require(r["collectorAdmission"] in (NONE,EXACT_STOCK,AMBIGUOUS_STOCK) and type(r["firstBoundNative"]) is bool and
        r["firstBoundNative"]==(r["collectorAdmission"]==EXACT_STOCK))
    ok=all(r[k] is True for k in names) and category is not None and admission in (EXACT_STOCK,AMBIGUOUS_STOCK) and r["collectorAdmission"]==admission and c["cleanupVerified"] is True
    write(p/"native-protobuf-observation.json",{**identity(),"legacySelectorCount":9,"collectorSelectorCount":1,
        "collectorAdmission":r["collectorAdmission"],"firstBoundNative":r["firstBoundNative"],
        "originalTextNativeCategoryHeld":admission==EXACT_STOCK,"originalStockAmbiguityHeld":admission==AMBIGUOUS_STOCK,
        "independentApplicationExitInfoNativeProjectionVerified":bool(ok),
        "abortFamily":family if ok else None,"independentAbortFamilyVerified":bool(ok and family!="UNKNOWN_HELD"),
        "fixedCategory":category if ok else None,"collectorExact":bool(ok),"cleanupVerified":c["cleanupVerified"],
        "runReceiptSha256":sha(p/"native-protobuf-run.json"),"cleanupReceiptSha256":sha(p/"selection-cleanup.json"),"offReceiptSha256":sha(p/"selection-off.json")})
    return 0 if ok else 1

def main(argv):
    identity()
    if argv==["model-admission"]:return admission_model()
    p=proof()
    if argv==["bind-apks"]:bind();return 0
    if argv==["verify"]:return verify()
    if len(argv)==6 and argv[0] in ("owner","host","cleanup-list","run"):
        if argv[0]=="owner":return 0 if B["owner_checked"](argv[1:]) else 1
        if argv[0]=="host":print(B["host_state"](argv[1:]));return 0
        if argv[0]=="cleanup-list":print(B["cleanup_list"](argv[1:]));return 0
        return execute(argv[1:])
    if len(argv)==2 and argv[0]=="cleanup":
        require(argv[1] in B["CLEANUP_CATEGORIES"].values())
        write(p/"selection-cleanup.json",{**identity(),"cleanupCategory":argv[1],"cleanupVerified":argv[1]=="VERIFIED"});return 0
    return 1
if __name__=="__main__":
    try:raise SystemExit(main(sys.argv[1:]))
    except (ValueError,KeyError,TypeError,IndexError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("Native protobuf diagnostic held.");raise SystemExit(1)
