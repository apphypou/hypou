"""Focused eight existing typed-head synthetic tests. Diagnostic only, no aggregate or release."""
import os,runpy,sys,re,json,hashlib,subprocess,secrets
from pathlib import Path
from xml.etree import ElementTree as ET
BASE="6abaac9ae25f3db5572342eb4baf2c15c2575bd2"
BRANCH="refs/heads/kmp-native/android-typed-head-eight-focused"
SCOPE="offline-android-typed-head-eight-focused-diagnostic"
MODULE="feature-comms"
LABEL="typed_head_focus"
API_IDS=["app.hypou.comms.AndroidRealMessageOutcomeScreenProof#canceledReadNeverRetiresPersistedAttempt","app.hypou.comms.AndroidRealMessageOutcomeScreenProof#currentAllowedEmptyPageRetainsAttemptAndDoesNotSend","app.hypou.comms.AndroidRealMessageOutcomeScreenProof#exactCurrent401RetiresPersistedAttemptOnlyAfterHttpDenial","app.hypou.comms.AndroidRealMessageOutcomeScreenProof#exactCurrent403RetiresPersistedAttemptOnlyAfterHttpDenial","app.hypou.comms.AndroidRealMessageOutcomeScreenProof#exceptionalReadDeniedIsTransientAndNeverRetiresPersistedAttempt","app.hypou.comms.AndroidRealMessageOutcomeScreenProof#lateDeniedReadAfterBackDoesNotErasePersistedAttempt","app.hypou.comms.AndroidRealMessageOutcomeScreenProof#oldDeniedHeadCannotRetireAfterNewHeadAllowedEmpty","app.hypou.comms.AndroidRealMessageOutcomeScreenProof#sameSessionRotatedBearerDoesNotAuthorizeOld403"]
API_INV=Path("qa/android/typed-head-eight-api.json")
API_SHA="94f0e016a5ab40dddd96a37796dd12bff252bde34fd664b643bdc31befb3ee13"
g=runpy.run_path("qa/android/combined-isolated-coverage.py",run_name="_immutable_coverage_primitives")
require=g["require"];sha=g["sha"];load=g["load"];write=g["write"];proof=g["proof"]
ROOT=Path("qa/android")
def identity():
    s=os.environ.get("GITHUB_SHA","");r=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",s) and s!=BASE and re.fullmatch("[1-9][0-9]{0,20}",r) and os.environ.get("GITHUB_RUN_ATTEMPT")=="1" and os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"source":s,"parent":BASE,"runId":r,"runAttempt":"1","scope":SCOPE,
        "diagnosticOnly":True,"focusedOnly":True,"syntheticOnly":True,"deviceApi":35,"ordinaryGateValidated":False,"releaseCandidateValidation":False,
        "full1288Validated":False,"sameProcessStressValidated":False,"sameProcessStressUnresolved":True,
        "launcherValidated":False,"cameraBindingValidated":False,"syntheticCommsActivitiesValidated":False,"production":False,"provider":False,"staging":False,"physical":False,
        "priorIntegratedRun":"53226425343","priorIntegratedJob":"164829057601","priorIntegratedArtifact":"18438085482","priorIntegratedZipSha256":"8d93bbca9b6dc5688d341cc795cce903559f06c6ef1652578f5c692a60d784b9","priorPartialCoverage1284Of1288":True}
def same(j):return type(j) is dict and all(type(j.get(k)) is type(v) and j.get(k)==v for k,v in identity().items())
def inventory():
    require(sha(API_INV)==API_SHA and load(API_INV)=={MODULE:API_IDS})
    require(len(API_IDS)==8 and len(set(API_IDS))==8 and all(g["PATTERN"].fullmatch(v) and v.startswith("app.hypou.comms.AndroidRealMessageOutcomeScreenProof#") for v in API_IDS))
    prior=Path("qa/android/combined-isolated-1288-inventory.json")
    require(sha(prior)==g["TARGET_SHA"]);old=load(prior)
    require([x for x in old["api"][MODULE] if x.startswith("app.hypou.comms.AndroidRealMessageOutcomeScreenProof#")]==API_IDS)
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
def command(module,ids,nonce=None,cohort=None):
    inventory();require(module==MODULE and ids==API_IDS and cohort==LABEL and len(g["FLAGS"])==19)
    diag=[]
    if nonce is not None:
        require(type(nonce) is str and re.fullmatch("[0-9a-f]{32}",nonce))
        diag=["-Pandroid.testInstrumentationRunnerArguments.hypouOwnedCommsDiagnostic="+nonce,
              "-Pandroid.testInstrumentationRunnerArguments.hypouOwnedCommsExitDiagnostic=1"]
    return ["timeout","--kill-after=10s","900s","bash","gradlew","--console=plain",*g["FLAGS"],
        "-Pandroid.testInstrumentationRunnerArguments.hypouOwnedFocusDiagnostic=1",*diag,
        "-Pandroid.testInstrumentationRunnerArguments.class="+",".join(API_IDS),":"+MODULE+":connectedDebugAndroidTest"]
owner_args=g["owner_args"];wait_comms_absent=g["wait_comms_absent"];end_observer=g["end_observer"]
regular_path=g["regular_path"];cohort_plan_digest=g["cohort_plan_digest"]
def observed_comms(ids,args,p,cohort):
    # The actual Gradle invocation and test outcome stay authoritative. Fixed
    # monitor receipts cannot make it pass or suppress/replace tests.
    require(p.is_dir() and not p.is_symlink() and p.parent==proof()/"comms-cohorts")
    adb,serial,_,_,_=owner_args(*args)
    names=("comms-observations.json","comms-exit-observations.json","comms-native-observations.json","comms-stock-observations.json")
    clean_paths=all(not (p/n).exists() and not (p/n).is_symlink() for n in names)
    pre=clean_paths and wait_comms_absent(args);require(pre);started=False;procs=[];nonce=None
    try:
        if pre:
            try:
                n=secrets.token_hex(16)
                env={**os.environ,"HYPOU_COMMS_DIAGNOSTIC_NONCE":n}
                for script,name in (("final-comms-phase-monitor.py",names[0]),("final-comms-stock-exit-monitor.py",names[1])):
                    procs.append(subprocess.Popen([sys.executable,"-I","-B",str(ROOT/script),adb,serial,str(p/name)],
                        env=env,stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL))
                started=len(procs)==2 and all(q.poll() is None for q in procs)
                if started:nonce=n
            except (OSError,subprocess.SubprocessError):pass
            if not started:
                for q in procs:end_observer(q)
                procs=[]
        return subprocess.run(command("feature-comms",ids,nonce,cohort),stdin=subprocess.DEVNULL).returncode
    finally:
        # Gradle already waited for the exact module. Allow the exit observer
        # a bounded record-drain interval; terminate only the local handles.
        if started and len(procs)==2 and procs[1].poll() is None:
            try:procs[1].wait(5)
            except (OSError,subprocess.SubprocessError):pass
        for q in procs:end_observer(q)
        post=wait_comms_absent(args)
        details={}
        scopes=dict(zip(names,("optional-full-integration-comms-phase-diagnostic",
            "optional-ordinary-comms-guest-exit-reason","optional-ordinary-comms-guest-native-category",
            "optional-standalone-comms-stock-termination")))
        for n in names:
            f=p/n
            if regular_path(f):
                try:
                    j=load(f);i=identity()
                    if type(j) is dict and type(j.get("schema")) is int and j["schema"]==1 and j.get("scope")==scopes[n] and all(j.get(k)==i[k] for k in ("source","runId","runAttempt")) and j.get("diagnosticOnly") is True and j.get("ordinaryGateValidated") is False:
                        details[n]=sha(f)
                except (ValueError,OSError,KeyError,TypeError):pass
        try:
            write(p/"final-comms-diagnostic-binding.json",{**identity(),"observerStarted":started,
                "preProcessAbsent":pre,"postProcessAbsent":post,
                "ownerBeforeAfterVerified":bool(pre and post),"fixedReceiptSha256":details if started and pre and post else {},
                "diagnosticOnly":True,"affectsGate":False,"cohort":cohort,"selectedCount":len(ids),"cohortPlanSha256":cohort_plan_digest(ids)})
        except (ValueError,OSError,KeyError,TypeError,subprocess.SubprocessError):pass
def raw_hashes():
    return {str(p):sha(p) for p in g["xml_paths"](MODULE)}
def execute(args):
    p=proof();folder=p/"comms-cohorts"/LABEL
    check_apks();require(g["owner_checked"](args))
    require(not any(g["xml_paths"](k) for k in g["FULL_COUNTS"]) and g["wait_comms_absent"](args))
    g["clean_new_dir"](folder.parent);g["clean_new_dir"](folder)
    receipt={"expected":8,"preAbsent":True,"postAbsent":False,"ownerBeforeAfter":False,"gradleExit":None,"state":"HELD","rawXmlSha256":{}}
    try:
        receipt["gradleExit"]=observed_comms(API_IDS,args,folder,LABEL)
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
    p=proof();target=inventory();raw=raw_hashes()
    apks=False
    try:check_apks();apks=True
    except (ValueError,KeyError,TypeError,OSError,subprocess.SubprocessError,ET.ParseError):pass
    recp=p/"focused-api-run.json";completed=False;rc=1
    if g["regular_path"](recp):
        rec=load(recp);require(same(rec) and rec["expected"]==8 and rec["state"] in ("HELD","COMPLETED"))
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
    require(raw==raw_hashes())
    ok=apks and completed and cleanup and rc==0 and original["valid"] is True and strict and other_absent
    refs={name:sha(p/name) for name in ("selection-off.json","selection-apks.json","focused-api-run.json","selection-cleanup.json") if g["regular_path"](p/name)}
    if ok:require(len(refs)==4)
    optional=p/"comms-cohorts"/LABEL/"final-comms-diagnostic-binding.json"
    optional_sha=sha(optional) if regular_path(optional) else None
    write(p/"focused-observation.json",{**identity(),"apiExpected":8,"apiPassed":result["passed"],
        "apiStrictXmlExact":strict,"apiRawXmlSha256":raw,"optionalDiagnosticBindingSha256":optional_sha,
        "originalVerifierReceiptSha256":sha(cli_path),"fixedReceiptSha256":refs,"otherModuleXmlAbsent":other_absent,"ownerBeforeAfterVerified":completed,
        "cleanupVerified":cleanup,"apksBound":apks,"focusedExactPassed":8 if ok else None,"valid":bool(ok)})
    print("Focused typed-head eight synthetic gate:", "PASS" if ok else "HELD")
    return 0 if ok else 1
def main(argv):
    identity();p=proof()
    if argv==["bind-apks"]:bind();return 0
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
        print("Focused typed-head eight fixed gate held.");raise SystemExit(1)
