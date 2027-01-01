"""Standalone exact NewHype9 diagnostic only, with no aggregate/stress promotion."""
import runpy,sys
from pathlib import Path
from xml.etree import ElementTree as ET
import subprocess

BASE="d70b9bc735b921c7ad74f6031cb54309e99ee750"
BRANCH="refs/heads/kmp-native/android-new-hype-native-diagnostic"
LABEL="legacy_new_hype"
CASES=[
    "app.hypou.comms.AndroidNewHypeProof#atomicOpeningPermitStopsConnectionAndBodyDispatchWhenRouteRetiresOnIo",
    "app.hypou.comms.AndroidNewHypeProof#backDuringHeldMembershipCannotDispatchMarker",
    "app.hypou.comms.AndroidNewHypeProof#classifierRequiresExplicitNullsAndAcceptedStatus",
    "app.hypou.comms.AndroidNewHypeProof#directHostRouteDoesNotMarkOpeningWithoutKnownHypeTap",
    "app.hypou.comms.AndroidNewHypeProof#failedReadReceiptDoesNotMarkOrImplicitlyRetryOpening",
    "app.hypou.comms.AndroidNewHypeProof#membershipFreshAcceptedAndExactPersonalReceiptGateOneWrite",
    "app.hypou.comms.AndroidNewHypeProof#newHypeMovesToOrdinaryInboxOnlyAfterExplicitTapAndConfirmedOpening",
    "app.hypou.comms.AndroidNewHypeProof#replacementOwnerCannotWriteAfterPriorMembershipRead",
    "app.hypou.comms.AndroidNewHypeProof#retiredRouteCallbackAfterEitherFreshReadCannotDispatchWrite"
]
m=runpy.run_path("qa/android/combined-isolated-coverage.py",run_name="_immutable_isolated_1251")
g=m["main"].__globals__
require=g["require"]
orig_identity=g["identity"];orig_main=g["main"]
g["BRANCH"]=BRANCH

def identity():
    j=orig_identity()
    require(j["source"]!=BASE)
    return {**j,"parent":BASE,"scope":"optional-android-new-hype-native-nine-diagnostic",
            "isolatedCoverageOnly":False,"releaseCandidateValidation":False,
            "full1251Validated":False,"original49Validated":False,
            "sameProcessStressValidated":False,"sameProcessStressUnresolved":True,
            "priorNativeHoldSource":BASE,"priorNativeHoldRun":"53214213680",
            "priorNativeHoldJob":"164789805207","priorNativeHoldArtifact":"18432072291",
            "priorNativeHoldZipSha256":"ef26ac5bcfe5cee8442336f27fa1d72e7075fcba753ac9725a4d948c3530dc8f"}

def selected():
    inv=g["plan"]()
    require(g["comms_cohorts"](inv["api"]["feature-comms"])[LABEL]==CASES and len(CASES)==9)
    return CASES

def execute(args):
    p=g["proof"]();root=p/"comms-cohorts";folder=root/LABEL
    selected();require(g["owner_checked"](args));g["check_apks"]()
    require(not any(g["xml_paths"](k) for k in g["FULL_COUNTS"]))
    require(g["wait_comms_absent"](args));g["clean_new_dir"](root);g["clean_new_dir"](folder)
    rec={"preAbsent":True,"postAbsent":False,"ownerBeforeAfter":False,"gradleExit":None,
         "state":"HELD","expected":9,"cases":CASES,"rawXmlSha256":{}}
    try:
        rec["gradleExit"]=g["observed_comms"](CASES,args,folder,LABEL)
        rec.update(g["capture_cohort"](LABEL,CASES,folder))
        require(g["owner_checked"](args));g["check_apks"]()
        rec["postAbsent"]=g["wait_comms_absent"](args);require(rec["postAbsent"])
        rec["ownerBeforeAfter"]=True
        rc=rec["gradleExit"];require(type(rc) is int and 0<=rc<124)
        rec["state"]="COMPLETED"
    finally:
        g["write"](folder/"focused-result.json",{**identity(),**rec})
    return 0 if rec["state"]=="COMPLETED" and rec["gradleExit"]==0 and rec.get("exactXml") is True else 1

def unsupported_category(folder):
    # A label here is optional scope-bound evidence, not acceptance or a cause.
    try:
        b=g["load"](folder/"final-comms-diagnostic-binding.json")
        require(g["same"](b) and b["diagnosticOnly"] is True and b["affectsGate"] is False
                and all(b[k] is True for k in ("observerStarted","preProcessAbsent","postProcessAbsent","ownerBeforeAfterVerified"))
                and b["cohort"]==LABEL and b["selectedCount"]==9 and b["cohortPlanSha256"]==g["cohort_plan_digest"](CASES))
        names=("comms-exit-observations.json","comms-native-observations.json")
        rows=[]
        for name in names:
            path=folder/name
            require(g["sha"](path)==b["fixedReceiptSha256"][name]);rows.append(g["load"](path))
        e,n=rows;j=identity()
        common={"schema":1,"diagnosticOnly":True,"ordinaryGateValidated":False,
                "source":j["source"],"runId":j["runId"],"runAttempt":j["runAttempt"]}
        require(type(e.get("schema")) is int and type(n.get("schema")) is int
                and e=={**common,"scope":"optional-ordinary-comms-guest-exit-reason","reason":"CRASH_NATIVE"}
                and e["diagnosticOnly"] is True and e["ordinaryGateValidated"] is False)
        fixed=frozenset(("UNSUPPORTED_SIGNAL_PAIR_HELD","UNSUPPORTED_SIGNAL_GRAMMAR_HELD","UNSUPPORTED_RECORD_LINE_HELD"))
        label=n["rejectionCategory"]
        require(type(label) is str and label in fixed and n=={**common,"scope":"optional-ordinary-comms-guest-native-category",
                "exitReason":"CRASH_NATIVE","nativeCategory":"NATIVE=HELD","rejectionCategory":label,
                "timeRejectionCategory":"NONE","scalarRejectionCategory":"NONE","frameRejectionCategory":"NONE"}
                and n["diagnosticOnly"] is True and n["ordinaryGateValidated"] is False)
        return label
    except (ValueError,KeyError,TypeError,OSError):
        return "NONE"

def verify():
    selected();p=g["proof"]();g["check_apks"]();folder=p/"comms-cohorts"/LABEL
    rec=g["load"](folder/"focused-result.json");cl=g["load"](p/"selection-cleanup.json")
    require(g["same"](rec) and g["same"](cl) and cl["cleanupVerified"] is True and rec["cases"]==CASES)
    files=sorted((folder/"raw").rglob("TEST-*.xml"))
    actual={str(g["safe_relative"](x,folder/"raw")):g["sha"](x) for x in files}
    require(actual==rec["rawXmlSha256"])
    exact=g["strict_cases"](files,CASES)
    completed=rec["state"]=="COMPLETED" and rec["preAbsent"] is True and rec["postAbsent"] is True and rec["ownerBeforeAfter"] is True
    passed=completed and rec["gradleExit"]==0 and rec.get("exactXml") is True and exact
    g["write"](p/"focused-observation.json",{**identity(),"cases":CASES,"focusedPassOnly":bool(passed),
        "ownerBeforeAfter":completed,"cleanupVerified":True,"rawXmlSha256":actual,
        "nativeUnsupportedCategory":unsupported_category(folder),"nativeCauseEstablished":False})
    return 0 if passed else 1

g.update(identity=identity,execute=execute)

def main(argv):
    if argv==["verify"]:return verify()
    allowed=(argv==["bind-apks"] or len(argv)==6 and argv[0] in ("owner","host","cleanup-list","run") or len(argv)==2 and argv[0]=="cleanup")
    require(allowed);return orig_main(argv)

if __name__=="__main__":
    try:raise SystemExit(main(sys.argv[1:]))
    except (ValueError,KeyError,TypeError,IndexError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("NewHype standalone native diagnostic held.");raise SystemExit(1)
