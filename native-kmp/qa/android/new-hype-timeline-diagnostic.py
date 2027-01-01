"""Exact predecessor-class NewHype + Timeline same-process diagnostic; never an aggregate gate."""
import os,runpy,sys
from pathlib import Path
from xml.etree import ElementTree as ET
import subprocess
BASE="fe75a9100bd744e963ec7b84bf880bad8943d735"
CASES=["app.hypou.comms.AndroidNewHypeProof#atomicOpeningPermitStopsConnectionAndBodyDispatchWhenRouteRetiresOnIo","app.hypou.comms.AndroidNewHypeProof#backDuringHeldMembershipCannotDispatchMarker","app.hypou.comms.AndroidNewHypeProof#classifierRequiresExplicitNullsAndAcceptedStatus","app.hypou.comms.AndroidNewHypeProof#directHostRouteDoesNotMarkOpeningWithoutKnownHypeTap","app.hypou.comms.AndroidNewHypeProof#failedReadReceiptDoesNotMarkOrImplicitlyRetryOpening","app.hypou.comms.AndroidNewHypeProof#membershipFreshAcceptedAndExactPersonalReceiptGateOneWrite","app.hypou.comms.AndroidNewHypeProof#newHypeMovesToOrdinaryInboxOnlyAfterExplicitTapAndConfirmedOpening","app.hypou.comms.AndroidNewHypeProof#replacementOwnerCannotWriteAfterPriorMembershipRead","app.hypou.comms.AndroidNewHypeProof#retiredRouteCallbackAfterEitherFreshReadCannotDispatchWrite","app.hypou.comms.ChatTimelineUiTest#olderPagePreservesPriorBoundaryAndNewConversationStartsAtOwnTail","app.hypou.comms.ChatTimelineUiTest#opensLatestAndFollowsNewMessageOnlyAtTail"]
LABEL="new_hype_timeline_eleven"
m=runpy.run_path("qa/android/combined-final.py",run_name="_immutable_full_gate")
g=m["main"].__globals__
require=g["require"]
orig_identity=g["identity"];orig_command=g["command"];orig_main=g["main"]
def identity():
    j=orig_identity()
    require(j["source"]!=BASE)
    return {**j,"parent":BASE,"scope":"optional-android-new-hype-timeline-pair-diagnostic",
            "releaseCandidateValidation":False,"full1213Validated":False,"original49Validated":False,
            "priorCommsFirstRun":"53204244670","priorCommsFirstZipSha256":"5dca7a9d72289d65566ffae3fc1fad45417d7c5bdd6b15bb30fd91c70951dd07"}
def command(module,ids,nonce=None,cohort=None):
    require(module=="feature-comms" and ids==CASES and cohort==LABEL)
    original=g["comms_cohorts"](g["plan"]()["api"][module])["original49"]
    require(len(original)==49 and len(CASES)==11 and [x for x in original if x.split("#",1)[0] in ("app.hypou.comms.AndroidNewHypeProof","app.hypou.comms.ChatTimelineUiTest")]==CASES)
    argv=orig_command(module,original,nonce,"original49")
    old="-Pandroid.testInstrumentationRunnerArguments.class="+",".join(original)
    require(argv.count(old)==1)
    return [("-Pandroid.testInstrumentationRunnerArguments.class="+",".join(CASES)) if v==old else v for v in argv]
def execute(args):
    p=g["proof"]();root=p/"comms-cohorts";folder=root/LABEL
    g["plan"]();require(g["owner_checked"](args));g["check_apks"]()
    require(not any(g["xml_paths"](k) for k in g["FULL_COUNTS"]))
    require(g["wait_comms_absent"](args));g["clean_new_dir"](root);g["clean_new_dir"](folder)
    rec={"preAbsent":True,"postAbsent":False,"ownerBeforeAfter":False,"gradleExit":None,
         "state":"HELD","expected":11,"cases":CASES,"rawXmlSha256":{}}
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
def verify():
    p=g["proof"]();g["check_apks"]();folder=p/"comms-cohorts"/LABEL
    rec=g["load"](folder/"focused-result.json");cl=g["load"](p/"selection-cleanup.json")
    require(g["same"](rec) and g["same"](cl) and cl["cleanupVerified"] is True and rec["cases"]==CASES)
    files=sorted((folder/"raw").rglob("TEST-*.xml"));actual={str(g["safe_relative"](x,folder/"raw")):g["sha"](x) for x in files}
    require(actual==rec["rawXmlSha256"])
    exact=g["strict_cases"](files,CASES)
    completed=rec["state"]=="COMPLETED" and rec["preAbsent"] is True and rec["postAbsent"] is True and rec["ownerBeforeAfter"] is True
    expected_classes=["app.hypou.comms.AndroidNewHypeProof"]*9+["app.hypou.comms.ChatTimelineUiTest"]*2
    allowed_classes=frozenset(expected_classes)
    classes=[]
    if len(files)==1:
        root=ET.fromstring(files[0].read_bytes())
        for row in root.iter("testcase"):
            clazz=row.get("classname")
            require(len(classes)<len(expected_classes) and clazz in allowed_classes)
            classes.append(clazz)
    correct_order=(classes==expected_classes)
    passed=completed and rec["gradleExit"]==0 and rec.get("exactXml") is True and exact and correct_order
    g["write"](p/"focused-observation.json",{**identity(),"cases":CASES,"focusedPassOnly":bool(passed),
        "ownerBeforeAfter":completed,"cleanupVerified":True,"rawXmlSha256":actual,"predecessorClassSequenceExact":correct_order,"observedClassSequence":classes})
    return 0 if passed else 1
g.update(identity=identity,command=command,execute=execute)
def main(argv):
    if argv==["verify"]:return verify()
    allowed=(argv==["bind-apks"] or len(argv)==6 and argv[0] in ("owner","host","cleanup-list","run") or len(argv)==2 and argv[0]=="cleanup")
    require(allowed);return orig_main(argv)
if __name__=="__main__":
    try:raise SystemExit(main(sys.argv[1:]))
    except (ValueError,KeyError,TypeError,IndexError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("NewHype and Timeline predecessor diagnostic held.");raise SystemExit(1)
