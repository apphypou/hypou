#!/usr/bin/env python3
"""Explicit, zero-cost host JVM gate; never builds iOS/Android or uses production credentials."""
import argparse
import datetime
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

MODS=("shared","feature-account","feature-explore","feature-market","feature-comms")
BASE=Path(__file__).resolve().parent

def routes(repo):
    spec=json.loads((BASE/"routes.json").read_text())
    problems=[]
    for section, file in [("product","ProductRoutes.tsx"),("admin","adminRoutes.tsx")]:
        source=repo/"src/routes"/file
        if not source.is_file():
            problems.append(f"Missing legacy source: {file}")
            continue
        if section=="admin" and not re.search(r"<Route\s+index\b[^>]*(?:AdminDashboard)",source.read_text()):problems.append("Missing /admin index dashboard")
        actual=re.findall(r'<Route\s+(?:[^>]*?\s)?path="([^"]+)"',source.read_text())
        required=[i["path"] for i in spec[section]]
        if sorted(actual)!=sorted(required) or len(set(required))!=len(required):
            problems.append(dict(group=section,missing=sorted(set(actual)-set(required)),stale=sorted(set(required)-set(actual)),actualCount=len(actual),matrixCount=len(required)))
    return problems

def observe(files,started_ns):
    cases={}
    for file in files:
        if file.stat().st_mtime_ns < started_ns: continue
        try: tree=ET.parse(file)
        except ET.ParseError: return {"status":"INVALID_XML"}
        for case in tree.findall(".//testcase"):
            k=(case.get("classname"),case.get("name"))
            if None in k or k in cases: return {"status":"INVALID_CASE"}
            cases[k]="failed" if case.find("failure") is not None or case.find("error") is not None else "skipped" if case.find("skipped") is not None else "passed"
    failed=sum(value=="failed" for value in cases.values()); passed=sum(value=="passed" for value in cases.values())
    return {"status":"FAILED" if failed else "PASSED" if passed else "NO_EXECUTED_TESTS","passed":passed,"skipped":len(cases)-passed-failed,"failed":failed}

def main():
    p=argparse.ArgumentParser();p.add_argument("--repo",type=Path,default=BASE.parents[1]);p.add_argument("--route-only",action="store_true")
    p.add_argument("--with-bridge",action="store_true",help="Also require :bridge:jvmTest on candidates with the authenticated bridge")
    p.add_argument("--gradle",help="Existing executable, or repository wrapper when available");p.add_argument("--output",type=Path,required=True,help="New directory outside repo")
    a=p.parse_args();repo=a.repo.resolve();mobile=repo/"native-kmp";out=a.output.resolve()
    if out.is_relative_to(repo):p.error("output directory must be outside repository")
    out.mkdir(parents=True,exist_ok=False)
    def git(*args):
        proc=subprocess.run(["git","-C",str(repo),*args],capture_output=True,text=True)
        return proc.stdout.strip() if proc.returncode==0 else None
    report=dict(time=datetime.datetime.now(datetime.timezone.utc).isoformat(),sha=git("rev-parse","HEAD"),dirty=git("status","--porcelain") not in ("",),gate="routes" if a.route_only else "KMP JVM common tests + routes",routeErrors=routes(repo),platformsNotTested=["Android UI/SDK","Apple framework/SwiftUI","devices","backend"])
    modules=(*MODS,"bridge") if a.with_bridge else MODS
    failed=bool(report["routeErrors"])
    if not a.route_only:
        gradle=a.gradle or (str(mobile/"gradlew") if (mobile/"gradlew").is_file() else shutil.which("gradle"))
        absent=[m for m in modules if not (mobile/m/"src").is_dir()]
        if absent or not gradle:report.update(error={"missingModules":absent,"gradleMissing":not gradle});failed=True
        else:
            cmd=[gradle,"--no-daemon","--no-build-cache","--max-workers=2","--rerun-tasks","--console=plain","-PjvmOnly=true",*[f":{m}:jvmTest" for m in modules]]
            start=time.time_ns()
            try:
                with (out/"gradle.log").open("w") as f:proc=subprocess.run(cmd,cwd=mobile,stdout=f,stderr=subprocess.STDOUT,timeout=1800)
                report["gradleExit"]=proc.returncode;failed|=proc.returncode!=0
            except (OSError,subprocess.TimeoutExpired) as e:report["error"]=str(e);failed=True
            report["modules"]={m:observe((mobile/m/"build/test-results/jvmTest").glob("TEST-*.xml"),start) for m in modules}
            failed|=any(v["status"]!="PASSED" for v in report["modules"].values())
            if (out/"gradle.log").is_file():report["logSHA256"]=hashlib.sha256((out/"gradle.log").read_bytes()).hexdigest()
    report["status"]="FAILED" if failed else "PASSED"
    (out/"report.json").write_text(json.dumps(report,indent=2)+"\n");print(json.dumps(report,indent=2));return int(failed)

if __name__=="__main__":sys.exit(main())
