"""Fail closed on missing, duplicate, skipped, failed or unexpected fixture instrumentation."""
from __future__ import annotations
import argparse, collections, hashlib, json, pathlib, xml.etree.ElementTree as ET

def verify(base: pathlib.Path, inventory: dict) -> dict:
    if not inventory:
        raise ValueError("empty reviewed inventory")
    totals = {}
    for module, wanted in inventory.items():
        if not wanted or len(set(wanted)) != len(wanted):
            raise ValueError(f"{module}: empty or duplicate expected cases")
        matches = sorted((base/module/"build/outputs/androidTest-results/connected").rglob("TEST-*.xml"))
        if not matches:
            raise ValueError(f"{module}: no connected XML (NO-SOURCE is not a pass)")
        results = collections.Counter()
        for f in matches:
            root=ET.parse(f).getroot()
            if root.tag not in {"testsuite","testsuites"}: raise ValueError(f"{module}: malformed suite")
            for case in root.iter("testcase"):
                key=f"{case.attrib['classname']}#{case.attrib['name']}"
                results[key] += 1
                if any(case.find(tag) is not None for tag in ("failure", "error", "skipped")):
                    raise ValueError(f"{module}: non-pass {key}")
        if results != collections.Counter(wanted):
            raise ValueError(f"{module}: expected vs observed differ: missing={sorted(set(wanted)-results.keys())}, unexpected={sorted(results.keys()-set(wanted))}, duplicate={sorted(k for k,v in results.items() if v>1)}")
        totals[module]={"passed":len(results),"cases":sorted(results)}
    return {"scope":"offline-compose-instrumentation","deviceApi":35,"physical":False,"realProvider":False,"staging":False,"passed":sum(t['passed'] for t in totals.values()),"modules":totals}
if __name__=="__main__":
    p=argparse.ArgumentParser();p.add_argument("base",type=pathlib.Path);p.add_argument("inventory",type=pathlib.Path);p.add_argument("out",type=pathlib.Path);a=p.parse_args()
    result=verify(a.base,json.loads(a.inventory.read_text()))
    result["inventorySha256"]=hashlib.sha256(a.inventory.read_bytes()).hexdigest()
    a.out.write_text(json.dumps(result,indent=2)+"\n");print(f"Verified {result['passed']} named offline Android cases.")
