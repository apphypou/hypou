"""Focused diagnostic of the exact repeated Timeline failure; never an aggregate gate."""
import os,runpy,sys
from pathlib import Path
from xml.etree import ElementTree as ET
import subprocess
BASE="b9cc69c23b58441c2bc7921153ebaf079c08595b"
CASE="app.hypou.comms.ChatTimelineUiTest#opensLatestAndFollowsNewMessageOnlyAtTail"
LABEL="timeline_focus_one"
m=runpy.run_path("qa/android/combined-final.py",run_name="_immutable_full_gate")
g=m["main"].__globals__
require=g["require"]
orig_identity=g["identity"];orig_command=g["command"];orig_main=g["main"]
def identity():
    j=orig_identity()
    require(j["source"]!=BASE)
    return {**j,"parent":BASE,"scope":"optional-android-timeline-fresh-one-diagnostic",
            "releaseCandidateValidation":False,"full1213Validated":False,"original49Validated":False,
            "priorV4Run":"53196460640","priorV4ZipSha256":"aa6170e04df7c99ee8fbc6c6655ef6c24f468a93659b084333ccc1275ae2f7d5"}
def command(module,ids,nonce=None,cohort=None):
    require(module=="feature-comms" and ids==[CASE] and cohort==LABEL)
    original=g["comms_cohorts"](g["plan"]()["api"][module])["original49"]
    require(len(original)==49 and CASE in original)
    argv=orig_command(module,original,nonce,"original49")
    old="-Pandroid.testInstrumentationRunnerArguments.class="+",".join(original)
    require(argv.count(old)==1)
    return [("-Pandroid.testInstrumentationRunnerArguments.class="+CASE) if v==old else v for v in argv]
def execute(args):
    p=g["proof"]();root=p/"comms-cohorts";folder=root/LABEL
    g["plan"]();require(g["owner_checked"](args));g["check_apks"]()
    require(not any(g["xml_paths"](k) for k in g["FULL_COUNTS"]))
    require(g["wait_comms_absent"](args));g["clean_new_dir"](root);g["clean_new_dir"](folder)
    rec={"preAbsent":True,"postAbsent":False,"ownerBeforeAfter":False,"gradleExit":None,
         "state":"HELD","expected":1,"case":CASE,"rawXmlSha256":{}}
    try:
        rec["gradleExit"]=g["observed_comms"]([CASE],args,folder,LABEL)
        rec.update(g["capture_cohort"](LABEL,[CASE],folder))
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
    require(g["same"](rec) and g["same"](cl) and cl["cleanupVerified"] is True and rec["case"]==CASE)
    files=sorted((folder/"raw").rglob("TEST-*.xml"));actual={str(g["safe_relative"](x,folder/"raw")):g["sha"](x) for x in files}
    require(actual==rec["rawXmlSha256"])
    exact=g["strict_cases"](files,[CASE])
    completed=rec["state"]=="COMPLETED" and rec["preAbsent"] is True and rec["postAbsent"] is True and rec["ownerBeforeAfter"] is True
    passed=completed and rec["gradleExit"]==0 and rec.get("exactXml") is True and exact
    g["write"](p/"focused-observation.json",{**identity(),"case":CASE,"focusedPassOnly":bool(passed),
        "ownerBeforeAfter":completed,"cleanupVerified":True,"rawXmlSha256":actual})
    return 0 if passed else 1
g.update(identity=identity,command=command,execute=execute)
def main(argv):
    if argv==["verify"]:return verify()
    allowed=(argv==["bind-apks"] or len(argv)==6 and argv[0] in ("owner","host","cleanup-list","run") or len(argv)==2 and argv[0]=="cleanup")
    require(allowed);return orig_main(argv)
if __name__=="__main__":
    try:raise SystemExit(main(sys.argv[1:]))
    except (ValueError,KeyError,TypeError,IndexError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("Focused timeline diagnostic held.");raise SystemExit(1)
