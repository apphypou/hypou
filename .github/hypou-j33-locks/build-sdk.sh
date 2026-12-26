#!/usr/bin/env bash
set -euo pipefail
unset XCODE_XCCONFIG_FILE
export PYTHONDONTWRITEBYTECODE=1
kind="${1:?Google or Voice}"
root="$(pwd -P)"
evidence="$RUNNER_TEMP/hypou-j33-evidence"
case "$kind" in
  Google)
    expected=960058ff31b9bb46bd0e9caed6c41f0998df01c8c4667885971c871dc0b64ce9
    project=HypouKMP-GoogleStaging.xcodeproj
    flag=HYPOU_GOOGLE_SDK_LINKED
    ;;
  Voice)
    expected=553e17ca1789422257cb5c9a6f396eacf92010af15ae34a31f1340d3f3fe67d8
    project=HypouKMP-VoiceStaging.xcodeproj
    flag=HYPOU_STAGING_VOICE_ADAPTER
    ;;
  *) exit 2;;
esac
lock="$root/.github/hypou-j33-locks/$kind-Package.resolved"
printf '%s  %s\n' "$expected" "$lock" | shasum -a 256 -c -
cd "$root/native-kmp/iosApp"
if [[ "$kind" == Google ]]; then
  python3 qa/test-google-staging-project.py
  python3 qa/google-staging-project.py --check-lock "$lock"
  python3 qa/google-staging-project.py --create
else
  python3 qa/prepare-voice-staging-project.py
fi
resolved="$project/project.xcworkspace/xcshareddata/swiftpm/Package.resolved"
mkdir -p "$(dirname "$resolved")"
cp "$lock" "$resolved"
base_hash="$(shasum -a 256 HypouKMP.xcodeproj/project.pbxproj)"
derived="$RUNNER_TEMP/hypou-j33-$kind-derived"
packages="$RUNNER_TEMP/hypou-j33-$kind-packages"
args=(-project "$project" -scheme HypouKMP -configuration Debug -sdk iphonesimulator
  -destination 'generic/platform=iOS Simulator' -derivedDataPath "$derived"
  -clonedSourcePackagesDirPath "$packages" -onlyUsePackageVersionsFromResolvedFile
  -disableAutomaticPackageResolution CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO
  ARCHS=x86_64 ONLY_ACTIVE_ARCH=YES HYPOU_STAGING_ENABLED=NO HYPOU_STAGING_PUSH_ENABLED=NO
  HYPOU_STAGING_VOICE_ENABLED=NO HYPOU_STAGING_LIVEKIT_HOST= HYPOU_STAGING_HOST=
  HYPOU_STAGING_PUBLIC_KEY= HYPOU_PREVIEW_INFO_PLIST=Info.plist
  ENABLE_DEBUG_DYLIB=NO LD_GENERATE_MAP_FILE=YES)
xcodebuild "${args[@]}" -showBuildSettings -json > "$RUNNER_TEMP/$kind-settings.json"
cmp "$lock" "$resolved"
python3 - "$RUNNER_TEMP/$kind-settings.json" "$flag" <<'PYSET'
import json,sys
rows=json.load(open(sys.argv[1]))
s=next(r["buildSettings"] for r in rows if r["target"]=="HypouKMP")
assert {"DEBUG","HYPOU_BRAND_VISUAL",sys.argv[2]} <= set(s["SWIFT_ACTIVE_COMPILATION_CONDITIONS"].split())
assert not {"HYPOU_STAGING_GOOGLE_LOGIN","HYPOU_STAGING_APPLE_LOGIN"} & set(s["SWIFT_ACTIVE_COMPILATION_CONDITIONS"].split())
assert s["INFOPLIST_FILE"]=="Info.plist"
assert s["ENABLE_DEBUG_DYLIB"]=="NO"
for k in ("HYPOU_STAGING_ENABLED","HYPOU_STAGING_PUSH_ENABLED","HYPOU_STAGING_VOICE_ENABLED","CODE_SIGNING_ALLOWED","CODE_SIGNING_REQUIRED"):
    assert s[k]=="NO",k
for k in ("HYPOU_STAGING_HOST","HYPOU_STAGING_PUBLIC_KEY","HYPOU_STAGING_LIVEKIT_HOST"):
    assert not s.get(k),k
PYSET
xcodebuild "${args[@]}" build 2>&1 | tee "$evidence/$kind-build.log"
cmp "$lock" "$resolved"
test "$base_hash" = "$(shasum -a 256 HypouKMP.xcodeproj/project.pbxproj)"
# Independently verify the actual checked-out revisions against the reviewed lock.
python3 - "$lock" "$packages" "$evidence/$kind-checkouts.json" <<'PYC'
import json,pathlib,subprocess,sys
lock,packages,out=map(pathlib.Path,sys.argv[1:])
wanted={p["identity"]:p["state"]["revision"] for p in json.loads(lock.read_bytes())["pins"]}
actual={}
for f in (packages/"checkouts").iterdir():
    if not f.is_dir(): continue
    ident=f.name.lower()
    assert ident in wanted, ident
    rev=subprocess.check_output(["git","-C",str(f),"rev-parse","HEAD"],text=True).strip()
    assert ident not in actual and rev==wanted[ident],ident
    actual[ident]=rev
assert actual==wanted,(sorted(actual),sorted(wanted))
out.write_text(json.dumps(actual,indent=2)+"\n")
PYC
app="$derived/Build/Products/Debug-iphonesimulator/HypouKMP.app"
test -s "$app/HypouKMP"
xcrun lipo "$app/HypouKMP" -verify_arch x86_64
if [[ "$kind" == Voice ]]; then
  python3 - "$packages/artifacts" "$evidence/Voice-binary-slices.json" <<'PYBIN'
import json,pathlib,plistlib,subprocess,sys
artifacts,out=map(pathlib.Path,sys.argv[1:])
result={}
for name in ("LiveKitWebRTC","RustLiveKitFFI"):
    items=list(artifacts.rglob(name+".xcframework"))
    assert len(items)==1,(name,items)
    p=items[0]
    meta=plistlib.loads((p/"Info.plist").read_bytes())
    slices=[x for x in meta["AvailableLibraries"] if x["SupportedPlatform"]=="ios" and x.get("SupportedPlatformVariant")=="simulator" and "x86_64" in x["SupportedArchitectures"]]
    assert len(slices)==1,name
    d=slices[0]
    binary=p/d["LibraryIdentifier"]/d["LibraryPath"]
    if binary.is_dir():
        binary=binary/binary.stem
    subprocess.run(["xcrun","lipo",str(binary),"-verify_arch","x86_64"],check=True)
    result[name]={"identifier":d["LibraryIdentifier"],"architectures":d["SupportedArchitectures"]}
out.write_text(json.dumps(result,indent=2)+"\n")
PYBIN
fi
# Explicitly capture compile evidence and link map; static packages need not appear in otool -L.
python3 - "$kind" "$derived" "$app" "$evidence" "$expected" <<'PYREC'
import hashlib,json,pathlib,plistlib,re,sys
kind,derived,app,evidence,lockhash=sys.argv[1:]
derived,app,evidence=map(pathlib.Path,(derived,app,evidence))
log=(evidence/(kind+"-build.log")).read_text(errors="replace")
assert "** BUILD SUCCEEDED **" in log
files=("NativeAccountSocial.swift",) if kind=="Google" else ("NativeCall.swift","LiveKitVoiceRoom.swift","AuthenticatedHost.swift")
for name in files:
    assert any(name in l and ("SwiftCompile" in l or "swift-frontend" in l or "Compiling" in l) for l in log.splitlines()), name
maps=list(derived.rglob("HypouKMP-LinkMap-*.txt"))
assert maps, "No app linker map"
objects=[]
for i,f in enumerate(maps):
    raw=f.read_text(errors="replace")
    assert "# Object files:" in raw and "# Sections:" in raw
    objects.append(raw.split("# Object files:",1)[1].split("# Sections:",1)[0])
    (evidence/(kind+"-link-map-"+str(i)+".txt")).write_text(raw)
maptext="\n".join(objects)
terms=("GoogleSignIn",) if kind=="Google" else ("HypouLiveKitRooms","LiveKit")
for term in terms:
    assert re.search(r"(?m)^\[\s*\d+\].*"+r"(?<![A-Za-z0-9_])"+re.escape(term)+r"(?![A-Za-z0-9_])",maptext),term
plist=plistlib.loads((app/"Info.plist").read_bytes())
for key in ("HypouStagingEnabled","HypouStagingPushEnabled","HypouStagingVoiceEnabled"):
    assert plist[key]=="NO", key
for key in ("HypouStagingHost","HypouStagingPublicKey","HypouStagingLiveKitHost"):
    assert not plist[key],key
assert "CFBundleURLTypes" not in plist
assert not plist.get("GIDClientID") and not plist.get("GIDServerClientID")
receipt={"gate":"offline-sdk-compile-link-only","kind":kind,"lockSHA256":lockhash,"appSHA256":hashlib.sha256((app/"HypouKMP").read_bytes()).hexdigest(),"arch":"x86_64","compileSources":files,"linkedProducts":terms,"offlineSettingsVerified":True,"sdkBuildExecuted":True,"providerCallsExecuted":False,"appLaunched":False,"signingEnabled":False}
(evidence/(kind+"-receipt.json")).write_text(json.dumps(receipt,indent=2)+"\n")
print(json.dumps(receipt,indent=2))
PYREC
