"""Collect every attempted offline Android case; reject incomplete, failed or malformed results."""
from __future__ import annotations
import argparse, collections, hashlib, json, pathlib, xml.etree.ElementTree as ET

def collect(base: pathlib.Path, inventory: dict) -> dict:
    if not inventory:
        raise ValueError("empty reviewed inventory")
    totals = {}
    for module, wanted in inventory.items():
        if not wanted or len(set(wanted)) != len(wanted):
            raise ValueError(f"{module}: empty or duplicate expected cases")
        matches = sorted((base/module/"build/outputs/androidTest-results/connected").rglob("TEST-*.xml"))
        results = collections.defaultdict(list)
        issues = []
        if not matches:
            issues.append("NO-SOURCE or no connected XML")
        for f in matches:
            try:
                root = ET.parse(f).getroot()
                if root.tag not in {"testsuite","testsuites"}:
                    raise ValueError("invalid suite")
                for case in root.iter("testcase"):
                    key = f"{case.attrib['classname']}#{case.attrib['name']}"
                    tags = [tag for tag in ("failure","error","skipped") if case.find(tag) is not None]
                    if len(tags)>1:
                        issues.append("multiple result types")
                    results[key].append(tags[0] if tags else "passed")
            except (ET.ParseError, KeyError, ValueError, OSError):
                issues.append("invalid or unreadable XML")
        wanted_set = set(wanted)
        states = {key: (results[key][0] if len(results[key])==1 else "duplicate")
                  for key in sorted(wanted_set & results.keys())}
        missing = sorted(wanted_set-results.keys())
        unexpected = sorted(results.keys()-wanted_set)
        duplicate = sorted(k for k,v in results.items() if len(v)>1)
        counts = collections.Counter(states.values())
        totals[module] = {"expected":len(wanted), "passed":counts["passed"], "failed":counts["failure"],
                          "errored":counts["error"], "skipped":counts["skipped"], "missing":missing,
                          "unexpected":unexpected, "duplicate":duplicate, "issues":issues,
                          "cases":sorted(states), "results":states,
                          "exact":not (missing or unexpected or duplicate or issues)}
    fields=("expected","passed","failed","errored","skipped")
    summary={k:sum(t[k] for t in totals.values()) for k in fields}
    summary["notRun"]=sum(len(t["missing"]) for t in totals.values())
    summary["valid"]=summary["passed"]==summary["expected"] and all(t["exact"] for t in totals.values())
    return {"scope":"offline-compose-instrumentation","deviceApi":35,"physical":False,
            "realProvider":False,"staging":False,**summary,"modules":totals}

def verify(base: pathlib.Path, inventory: dict) -> dict:
    result=collect(base,inventory)
    if not result["valid"]:
        raise ValueError("incomplete or non-passing instrumentation")
    return result

if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("base",type=pathlib.Path)
    p.add_argument("inventory",type=pathlib.Path)
    p.add_argument("out",type=pathlib.Path)
    p.add_argument("--gradle-exit",type=int,default=0)
    a=p.parse_args()
    result=collect(a.base,json.loads(a.inventory.read_text()))
    result["inventorySha256"]=hashlib.sha256(a.inventory.read_bytes()).hexdigest()
    result["gradleExitCode"]=a.gradle_exit
    result["valid"]=result["valid"] and a.gradle_exit==0
    a.out.write_text(json.dumps(result,indent=2)+"\n")
    print(f"Offline Android cases: {result['passed']}/{result['expected']} passed; "
          f"{result['failed']} failed, {result['errored']} error, {result['skipped']} skipped, {result['notRun']} not run.")
    if not result["valid"]:
        raise SystemExit(1)
