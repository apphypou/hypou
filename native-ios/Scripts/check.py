#!/usr/bin/env python3
"""Host/routing gates, not a substitute for an Apple simulator/device. Offline, stdlib only."""
import argparse
import datetime as dt
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile

PACKAGES = (".", "Features/Account", "Features/Explore", "Features/Market", "Features/Comms")
BASE = Path(__file__).resolve().parents[1]


def counts(log):
    # Match each framework's final summary, *not* the sum of repeated XCTest suite summaries.
    totals = re.findall(r"Executed (\d+) tests?, with (?:(\d+) tests? skipped and )?(\d+) failures?", log)
    classic = max((int(n) - int(s or 0) for n, s, f in totals if int(f) == 0), default=0)
    # A run whose entire content is skipped must not be green. Do not credit Swift Testing
    # when skip accounting is ambiguous; XCTest packages can still earn their own credit.
    st = re.findall(r"Test run with (\d+) tests?(?: in \d+ suites?)? passed", log)
    modern = int(st[-1]) if st and not re.search(r"\bskipped\b", log, re.I) else 0
    return max(classic, modern)


def evaluate(code, log):
    if code: return "FAILED"
    return "PASSED" if counts(log) else "NO_EXECUTED_TESTS"


def routes(repo):
    matrix = json.loads((BASE / "QA/routes.json").read_text())
    def declared(path):
        source = (repo / path).read_text()
        return re.findall(r'<Route\s+(?:[^>]*?\s)?path="([^"]+)"', source)
    diagnostics = []
    for group, path in (("product", "src/routes/ProductRoutes.tsx"), ("admin", "src/routes/adminRoutes.tsx")):
        actual = declared(path)
        wanted = [row["path"] for row in matrix[group]]
        if len(set(wanted)) != len(wanted) or sorted(actual) != sorted(wanted):
            diagnostics.append(dict(group=group, missing=sorted(set(actual)-set(wanted)), stale=sorted(set(wanted)-set(actual)), duplicates=len(wanted)-len(set(wanted))))
    return diagnostics


def git_sha(repo):
    p = subprocess.run(["git", "-C", str(repo), "rev-parse", "HEAD"], capture_output=True, text=True)
    return p.stdout.strip() if not p.returncode else None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", type=Path, default=BASE.parent)
    ap.add_argument("--route-only", action="store_true")
    ap.add_argument("--output", type=Path, required=True, help="A fresh directory for the report and logs")
    args = ap.parse_args()
    repo = args.repo.resolve()
    args.output.mkdir(parents=True, exist_ok=False)
    failures = False
    report = dict(sha=git_sha(repo), at=dt.datetime.now(dt.timezone.utc).isoformat(), gate="routes" if args.route_only else "routes+host-XCTest", packages=[])
    try:
        report["routeErrors"] = routes(repo)
    except (OSError, KeyError, ValueError) as e:
        report["routeErrors"] = [str(e)]
    failures |= bool(report["routeErrors"])
    swift = shutil.which("swift")
    if not args.route_only:
        for name in PACKAGES:
            path = repo / "native-ios" / name
            item = dict(package=name)
            report["packages"].append(item)
            if not (path / "Package.swift").is_file(): item["status"] = "MISSING_PACKAGE"
            elif not swift: item["status"] = "MISSING_SWIFT"
            else:
                with tempfile.TemporaryDirectory() as scratch:
                    try:
                        command = [swift, "test", "-j", "2", "--package-path", str(path), "--scratch-path", scratch]
                        p = subprocess.run(command, text=True, errors="replace", stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=300)
                        log = p.stdout
                        item.update(status=evaluate(p.returncode, log), exit=p.returncode, observedTests=counts(log))
                    except subprocess.TimeoutExpired as e:
                        log = (e.stdout or b"").decode("utf-8", errors="replace") if isinstance(e.stdout, bytes) else (e.stdout or "")
                        item["status"] = "TIMEOUT"
                    filename = (name.replace("/", "-").strip(".") or "foundation") + ".log"
                    (args.output / filename).write_text(log)
                    item.update(log=filename, sha256=hashlib.sha256(log.encode()).hexdigest())
            failures |= item["status"] != "PASSED"
    report["status"] = "FAILED" if failures else "PASSED"
    (args.output / "report.json").write_text(json.dumps(report, indent=2) + "\n")
    print(json.dumps(report, indent=2))
    return int(failures)

if __name__ == "__main__": sys.exit(main())
