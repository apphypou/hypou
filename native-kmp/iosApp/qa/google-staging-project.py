#!/usr/bin/env python3
"""Generate an opt-in sibling Xcode project locally. Never contact a service or edit the base project."""
import argparse
import json
import re
from pathlib import Path
from tempfile import TemporaryDirectory

URL = "https://github.com/google/GoogleSignIn-iOS.git"
VERSION = "10.1.0"
REVISION = "bfaebbc04a4d13ed7a89b0fc1fb8ad66b362cc1c"
BASE = "HypouKMP.xcodeproj"
GENERATED = "HypouKMP-GoogleStaging.xcodeproj"
PACKAGE = "A12026122600000000000001"
PRODUCT = "A12026122600000000000002"
BUILD = "A12026122600000000000003"
SCHEME = "xcshareddata/xcschemes/HypouKMP.xcscheme"


def attach_to_object(project, object_id, old, new):
    # Project objects occupy individual lines. Refuse ambiguous edits or template drift.
    pattern = re.compile(r"^\s*" + object_id + r"\s*=\s*\{.*$", re.MULTILINE)
    match = pattern.search(project)
    if not match or len(pattern.findall(project)) != 1 or match[0].count(old) != 1:
        raise ValueError("Xcode project template changed; review the package graph.")
    return project[:match.start()] + match[0].replace(old, new) + project[match.end():]


def google_project(project):
    if any(key in project for key in (PACKAGE, PRODUCT, BUILD, URL, "HYPOU_GOOGLE_SDK_LINKED")):
        raise ValueError("Google dependency already exists or IDs collide.")
    # One application target; no framework injection into XCTest or the shared KMP graph.
    project = attach_to_object(project, "000000000000000000000001",
        "packageReferences = (", "packageReferences = (" + PACKAGE + ", ")
    project = attach_to_object(project, "00000000000000000000000B",
        "packageProductDependencies = (", "packageProductDependencies = (" + PRODUCT + ", ")
    project = attach_to_object(project, "00000000000000000000000A",
        "files = (", "files = (" + BUILD + ", ")
    # The compile-time requirement proves linkage, never enables the login by itself.
    project = attach_to_object(project, "000000000000000000000013",
        'SWIFT_ACTIVE_COMPILATION_CONDITIONS = "$(inherited) HYPOU_BRAND_VISUAL";',
        'SWIFT_ACTIVE_COMPILATION_CONDITIONS = "$(inherited) HYPOU_BRAND_VISUAL HYPOU_GOOGLE_SDK_LINKED";')
    marker = "\t\t000000000000000000000015 = {"
    if project.count(marker) != 1:
        raise ValueError("Xcode project insertion anchor changed.")
    additions = [
        f'\t\t{PACKAGE} = {{ isa = XCRemoteSwiftPackageReference; repositoryURL = "{URL}"; requirement = {{ kind = exactVersion; version = {VERSION}; }}; }};',
        f'\t\t{PRODUCT} = {{ isa = XCSwiftPackageProductDependency; package = {PACKAGE}; productName = GoogleSignIn; }};',
        f'\t\t{BUILD} = {{ isa = PBXBuildFile; productRef = {PRODUCT}; }};',
    ]
    return project.replace(marker, "\n".join(additions) + "\n" + marker)


def google_scheme(scheme):
    old = "container:" + BASE
    if old not in scheme or GENERATED in scheme:
        raise ValueError("Unexpected scheme template.")
    return scheme.replace(old, "container:" + GENERATED).replace('buildForArchiving="YES"', 'buildForArchiving="NO"')


def create(root):
    src = root / BASE
    dest = root / GENERATED
    if dest.exists() or dest.is_symlink():
        raise ValueError("Generated project already exists; keep it or move it aside before generating a fresh copy.")
    graph = google_project((src / "project.pbxproj").read_text())
    scheme = google_scheme((src / SCHEME).read_text())
    # Only copy public project definitions. Never copy local signing/configuration or workspace state.
    with TemporaryDirectory(dir=root, prefix=".google-project-") as scratch:
        staged = Path(scratch) / GENERATED
        (staged / SCHEME).parent.mkdir(parents=True)
        (staged / "project.pbxproj").write_text(graph)
        (staged / SCHEME).write_text(scheme)
        staged.rename(dest)
    return dest


def check_lock(lock):
    data = json.loads(lock.read_text())
    pins = data.get("pins")
    if not isinstance(pins, list):
        raise ValueError("Missing SwiftPM pins.")
    matched = [p for p in pins if p.get("identity", "").lower() == "googlesignin-ios"]
    if len(matched) != 1:
        raise ValueError("GoogleSignIn absent or duplicated in lockfile.")
    p = matched[0]
    if p.get("kind") != "remoteSourceControl" or p.get("location") != URL:
        raise ValueError("Unexpected GoogleSignIn repository.")
    if p.get("state", {}).get("version") != VERSION or p.get("state", {}).get("revision") != REVISION:
        raise ValueError("GoogleSignIn lockfile does not match the verified official release.")
    # This is only a direct dependency check. The resolved transitive pins require separate review.
    return len(pins)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    cmd = parser.add_mutually_exclusive_group(required=True)
    cmd.add_argument("--create", action="store_true")
    cmd.add_argument("--check-lock", type=Path)
    args = parser.parse_args()
    if args.create:
        print(create(Path(__file__).resolve().parents[1]).name)
    else:
        print(f"GoogleSignIn {VERSION} matches official origin and revision; review all {check_lock(args.check_lock)} resolved pins.")
    return 0

if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError, AttributeError, TypeError) as e:
        raise SystemExit(str(e)) from None
