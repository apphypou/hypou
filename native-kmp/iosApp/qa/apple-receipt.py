"""Validate local Simulator evidence; never fetches, starts a device or signs anything."""
import hashlib, json, plistlib, re, sys
from pathlib import Path

def require(ok, message):
    if not ok: raise ValueError(message)

def sdk_major(version):
    m=re.fullmatch(r"(\d+)(?:\.\d+){0,2}",version.strip())
    require(m is not None and int(m.group(1))>=26,"Use Apple iOS Simulator SDK 26 ou posterior para validar Liquid Glass.")
    return int(m.group(1))

def simulator(devices, udid):
    found = [(runtime, d) for runtime, items in devices.get("devices", {}).items()
             if runtime.startswith("com.apple.CoreSimulator.SimRuntime.iOS-")
             for d in items if d.get("udid", "").lower() == udid.lower() and d.get("isAvailable") is True
             and d.get("deviceTypeIdentifier", "").startswith("com.apple.CoreSimulator.SimDeviceType.iPhone-")]
    require(len(found) == 1, "Escolha um único simulador iPhone disponível de xcrun simctl list devices available.")
    runtime=found[0][0]
    suffix=runtime.removeprefix("com.apple.CoreSimulator.SimRuntime.iOS-")
    sdk_major(suffix.replace("-","."))
    return runtime

def test_counts(s):
    keys = ("passedTests", "failedTests", "skippedTests", "totalTestCount")
    require(all(type(s.get(k)) is int for k in keys), "Formato de xcresult desconhecido; inspecione o .xcresult.")
    require(tuple(s[k] for k in keys) == (14, 0, 0, 14), "Eram esperados exatamente quatorze testes de UI, aprovados e não pulados.")
    return {k:s[k] for k in keys}

def app_plist(p):
    require(p.get("CFBundleExecutable") == "HypouKMP" and p.get("CFBundleIdentifier") == "app.hypou.kmp.dev", "App Debug inesperado.")
    require(p.get("CFBundleSupportedPlatforms") == ["iPhoneSimulator"], "Não é um aplicativo de simulador iOS.")
    require(p.get("HypouStagingEnabled") == "NO" and not p.get("HypouStagingHost") and not p.get("HypouStagingPublicKey"), "Esse app não está isolado da homologação.")
    require(p.get("HypouStagingPushEnabled", "NO") == "NO", "Push não deve estar habilitado no gate offline.")
    require(p.get("HypouStagingVoiceEnabled", "NO") == "NO" and not p.get("HypouStagingLiveKitHost"), "Voice must remain disabled in the offline gate.")
    require(not p.get("CFBundleURLTypes") and not p.get("HypouPreviewEmailLinks"), "Callbacks não devem estar registrados neste gate offline.")
    require(bool(p.get("NSMicrophoneUsageDescription")), "Falta a justificativa localizada para a ação explícita de áudio.")

def digest(p):
    h=hashlib.sha256()
    with p.open("rb") as f:
        for b in iter(lambda:f.read(2**20),b""): h.update(b)
    return h.hexdigest()

def finish(proof, mode, app, fw, arch):
    require(mode in ("build","test") and arch in ("arm64","x86_64"), "Modo/arquitetura inesperados.")
    sha=(proof/"source.txt").read_text().strip()
    require(bool(re.fullmatch(r"[0-9a-f]{40}",sha)), "Commit inválido.")
    app_plist(plistlib.loads((app/"Info.plist").read_bytes()))
    privacy=plistlib.loads((app/"PrivacyInfo.xcprivacy").read_bytes())
    require(any(r.get("NSPrivacyAccessedAPIType")=="NSPrivacyAccessedAPICategoryUserDefaults"
        and "CA92.1" in r.get("NSPrivacyAccessedAPITypeReasons",[]) for r in privacy.get("NSPrivacyAccessedAPITypes",[])), "Manifesto de privacidade ausente.")
    require((proof/"Result.xcresult").is_dir(), "Falta o .xcresult desta execução.")
    sdk_major((proof/"sdk.txt").read_text())
    data={"source":sha, "gate":"xcode-simulator-"+mode, "xcode":(proof/"xcode.txt").read_text().strip(),
          "simulatorSDK":(proof/"sdk.txt").read_text().strip(), "architecture":arch, "offlineFixtures":True,
          "appBinarySHA256":digest(app/"HypouKMP"),"hypouSharedStaticBinarySHA256":digest(fw),
          "resultBundle":"Result.xcresult","simulatorUiTestExecuted":mode=="test","testCounts":None}
    if mode=="test":
        runtime=(proof/"runtime.txt").read_text().strip()
        require(runtime.startswith("com.apple.CoreSimulator.SimRuntime.iOS-"),"Runtime iOS ausente.")
        sdk_major(runtime.removeprefix("com.apple.CoreSimulator.SimRuntime.iOS-").replace("-","."))
        data["runtime"]=runtime
        data["testCounts"]=test_counts(json.loads((proof/"test-summary.json").read_text()))
    (proof/"receipt.json").write_text(json.dumps(data,indent=2)+"\n")

if __name__=="__main__":
    try:
        if len(sys.argv)==2 and sys.argv[1]=="check-sdk":
            print(sdk_major(sys.stdin.read()))
        elif len(sys.argv)==3 and sys.argv[1]=="check-simulator":
            print(simulator(json.load(sys.stdin),sys.argv[2]))
        elif len(sys.argv)==7 and sys.argv[1]=="finish":
            finish(Path(sys.argv[2]),sys.argv[3],Path(sys.argv[4]),Path(sys.argv[5]),sys.argv[6])
        else: raise ValueError("Argumentos inválidos para o verificador local.")
    except (OSError,ValueError,KeyError,plistlib.InvalidFileException) as e:
        sys.exit(str(e))
