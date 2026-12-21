#!/usr/bin/env python3
"""Manual gate. Build Android debug preview and compile instrumented tests, without executing them."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import sys
import time

MODULES = ("androidApp", "feature-account", "feature-explore", "feature-market", "feature-comms")


def observed_test_classes(module, started):
    # Unique output paths, fresh bytes, class magic and JUnit4 method-annotation descriptor.
    # This proves compilation of test code, not execution (or a count of instrumentation methods).
    seen = set()
    for klass in (module / "build").glob("**/*.class"):
        rel = klass.relative_to(module / "build")
        if not any("androidtest" in part.lower() for part in rel.parts):
            continue
        if klass.stat().st_mtime_ns < started:
            continue
        data = klass.read_bytes()
        if data.startswith(bytes.fromhex("cafebabe")) and b"Lorg/junit/Test;" in data:
            seen.add((klass.name, hashlib.sha256(data).hexdigest()))
    return sorted(seen)


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--repo", required=True, type=Path, help="Immutable candidate worktree or explicitly labeled verified projection")
    p.add_argument("--gradle", required=True, type=Path, help="Absolute path to an already installed Gradle or wrapper")
    p.add_argument("--output", required=True, type=Path, help="New directory outside the worktree")
    a = p.parse_args()
    repo, out, gradle = a.repo.resolve(), a.output.resolve(), a.gradle.resolve()
    if out.is_relative_to(repo): p.error("Output must be outside repository")
    out.mkdir(parents=True, exist_ok=False)
    mobile = repo / "native-kmp"
    command = [str(gradle), "--no-daemon", "--no-build-cache", "--rerun-tasks", "--max-workers=1",
               "--console=plain", "-Pkotlin.compiler.execution.strategy=in-process",
               ":androidApp:assembleDebug", ":androidApp:compileDebugAndroidTestKotlin",
               *[f":{m}:compileDebugAndroidTestKotlinAndroid" for m in MODULES if m != "androidApp"]]
    start = time.time_ns()
    report = dict(command=command, execution="COMPILE_ONLY", deviceTestsRun=0, modules={})
    failed = False
    try:
        with (out / "gradle.log").open("w") as f:
            res = subprocess.run(command, cwd=mobile, stdout=f, stderr=subprocess.STDOUT, timeout=2400)
        report["gradleExit"] = res.returncode
        failed = res.returncode != 0
    except (OSError, subprocess.TimeoutExpired) as e:
        report["error"] = str(e)
        failed = True
    for m in MODULES:
        cases = observed_test_classes(mobile / m, start)
        report["modules"][m] = dict(compiledJUnitClasses=cases, status="COMPILED" if cases else "MISSING_NEW_TEST_CLASSES")
        failed |= not bool(cases)
    apks = list((mobile/"androidApp/build/outputs/apk/debug").glob("*.apk"))
    if len(apks) == 1 and apks[0].stat().st_mtime_ns >= start:
        report["apk"] = dict(name=apks[0].name, bytes=apks[0].stat().st_size,
                             sha256=hashlib.file_digest(apks[0].open("rb"), "sha256").hexdigest())
    else:
        report["apkError"] = "Expected one freshly packaged APK"; failed = True
    if (out/"gradle.log").is_file():
        report["logSHA256"] = hashlib.sha256((out/"gradle.log").read_bytes()).hexdigest()
    report["status"] = "FAILED" if failed else "COMPILED"
    (out/"report.json").write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps(report,indent=2))
    return int(failed)


if __name__ == "__main__": sys.exit(main())
