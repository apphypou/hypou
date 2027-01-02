"""Isolated API36 compile-only Stage A. No device, test execution or release validation."""
import hashlib,json,os,re,runpy,sys,subprocess
from pathlib import Path
from xml.etree import ElementTree as ET
from zipfile import ZipFile

PARENT="6abaac9ae25f3db5572342eb4baf2c15c2575bd2"
TREE="0da1ae7e9cf51cf1771975c39efeca1ac79abe5b"
BRANCH="refs/heads/kmp-native/android-sdk36-stage-a-compile-v1"
MODULES=("androidApp","bridge","shared","feature-account","feature-comms","feature-explore","feature-market")
TEST_MODULES=("feature-explore","androidApp","feature-account","feature-comms","feature-market")
A="{http://schemas.android.com/apk/res/android}"
ROOT=Path("qa/android")

def need(ok):
    if not ok:raise ValueError("SDK36 Stage A fixed gate held")
def digest(b):return hashlib.sha256(b).hexdigest()
def is_sha(s):return type(s) is str and re.fullmatch(r"[0-9a-f]{64}",s) is not None
def sha(p):
    need(p.is_file() and not any(q.is_symlink() for q in (p,*p.parents)))
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def path_bytes(p,max_bytes):
    need(p.is_file() and not any(q.is_symlink() for q in (p,*p.parents)))
    need(0<p.stat().st_size<=max_bytes)
    b=p.read_bytes();need(0<len(b)<=max_bytes);return b
def unique(pairs):
    d={}
    for k,v in pairs:
        need(k not in d);d[k]=v
    return d
def json_bytes(b):return json.loads(b,object_pairs_hook=unique)
def load(p):return json_bytes(path_bytes(p,2_000_000))
def write(p,value):
    need(p.parent.is_dir() and not p.parent.is_symlink() and not p.exists() and not p.is_symlink())
    with p.open("x",encoding="utf-8") as f:json.dump(value,f,separators=(",",":"),sort_keys=True);f.write("\n")
def identity():
    s=os.environ.get("GITHUB_SHA","");r=os.environ.get("GITHUB_RUN_ID","")
    need(re.fullmatch("[0-9a-f]{40}",s) and s!=PARENT and re.fullmatch("[1-9][0-9]{0,20}",r))
    need(os.environ.get("GITHUB_RUN_ATTEMPT")=="1" and os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"scope":"isolated-android-sdk36-stage-a-compile-only","source":s,"parent":PARENT,
            "parentTree":TREE,"runId":r,"runAttempt":"1","provider":False,"production":False,"staging":False,
            "physical":False,"appLaunched":False,"emulatorStarted":False,"androidTestsExecuted":False,
            "hostGradleTestsExecuted":False,"releaseSigning":False,"releaseValidated":False,"target36Validated":False}
def proof():
    root=Path.cwd();need(root==Path(os.environ["GITHUB_WORKSPACE"])/"native-kmp")
    p=Path(os.environ["RUNNER_TEMP"])/"hypou-combined-final-proof"
    need(p.is_absolute() and all(x.is_dir() and not any(y.is_symlink() for y in (x,*x.parents)) and x.stat().st_uid==os.getuid() for x in (root,p)))
    return p
def props(b):
    result={}
    for line in b.decode("ascii","strict").splitlines():
        if not line or line.startswith("#"):continue
        key,sep,value=line.partition("=")
        need(sep=="=" and re.fullmatch(r"[A-Za-z0-9_.-]+",key) and key not in result)
        result[key]=value
    return result
def stable_sdk(sdk):
    platform=sdk/"platforms/android-36"
    sp=platform/"source.properties";raw=path_bytes(sp,65536);p=props(raw)
    need(p.get("AndroidVersion.ApiLevel")=="36" and p.get("AndroidVersion.CodeName","REL") in ("","REL"))
    rev=p.get("Pkg.Revision");need(type(rev) is str and re.fullmatch(r"[1-9][0-9]{0,3}",rev))
    # The exact platform package identity and API are independent of revision.
    pkg=platform/"package.xml";xml=path_bytes(pkg,65536);doc=ET.fromstring(xml)
    local=[x for x in doc if x.tag.split("}")[-1]=="localPackage"]
    need(len(local)==1 and local[0].get("path")=="platforms;android-36" and local[0].get("obsolete") not in ("true","1"))
    levels=[x.text for x in local[0].iter() if x.tag.split("}")[-1]=="api-level"]
    need(levels==["36"])
    jar=platform/"android.jar";need(0<jar.stat().st_size<=200_000_000)
    bt=sdk/"build-tools/35.0.0/source.properties";bt_raw=path_bytes(bt,65536)
    need(props(bt_raw).get("Pkg.Revision")=="35.0.0")
    return {"apiLevel":36,"platformRevision":rev,"sourcePropertiesSha256":digest(raw),"packageXmlSha256":digest(xml),
            "androidJarSha256":sha(jar),"buildTools":"35.0.0","buildToolsPropertiesSha256":digest(bt_raw),
            "aapt2Sha256":sha(sdk/"build-tools/35.0.0/aapt2")}
def sdk_snapshot():
    sdk=Path(os.environ["ANDROID_HOME"]).resolve(strict=True)
    need(Path(os.environ["ANDROID_SDK_ROOT"]).resolve(strict=True)==sdk)
    return stable_sdk(sdk)
def gradle_ok(g,s):
    expected={"schema":1,"gradle":"8.11.1","jdk":21,"applicationId":"app.hypou.nativepreview",
              "appTargetSdk":35,"versionCode":1,"versionName":"0.1-dev"}
    need(type(g) is dict and set(g)==set(expected)|{"modules"} and all(type(g[k]) is type(v) and g[k]==v for k,v in expected.items()))
    modules=g["modules"];need(type(modules) is dict and set(modules)=={":"+m for m in MODULES})
    row={"agp":"8.10.1","compileSdk":36,"minSdk":24,"buildTools":"35.0.0","platformJarSha256":s["androidJarSha256"],"platformBootClasspathVerified":True}
    for x in modules.values():
        need(type(x) is dict and set(x)==set(row) and all(type(x[k]) is type(v) and x[k]==v for k,v in row.items()))
    return True
def app_manifest_ok(raw):
    m=ET.fromstring(raw);sdks=m.findall("uses-sdk")
    need(m.tag=="manifest" and m.get("package")=="app.hypou.nativepreview" and len(sdks)==1 and not m.findall("instrumentation"))
    need(sdks[0].get(A+"minSdkVersion")=="24" and sdks[0].get(A+"targetSdkVersion")=="35")
    need(m.get(A+"versionCode")=="1" and m.get(A+"versionName")=="0.1-dev")
    return True
def zip_digest(path,required):
    before=sha(path);need(0<path.stat().st_size<=200_000_000)
    with ZipFile(path) as z:
        names=z.namelist();need(len(names)==len(set(names)) and set(required)<=set(names) and z.testzip() is None)
    need(sha(path)==before);return before
def aar_receipts():
    rows={}
    for m in MODULES:
        if m=="androidApp":continue
        p=Path(m)/"build/outputs/aar";files=list(p.glob("*.aar"))
        need(len(files)==1 and files[0].name==m+"-debug.aar")
        rows[m]={"sha256":zip_digest(files[0],("AndroidManifest.xml","classes.jar")),"debugAarAssembled":True}
    return rows
def main(argv):
    i=identity();p=proof()
    if argv==["sdk-pre"]:
        write(p/"sdk36-platform.json",{**i,"platform":sdk_snapshot()});return 0
    need(argv==["verify"])
    s=load(p/"sdk36-platform.json");need(set(s)==set(i)|{"platform"} and all(type(s[k]) is type(v) and s[k]==v for k,v in i.items()))
    need(s["platform"]==sdk_snapshot())
    g=load(p/"sdk36-gradle.json");need(gradle_ok(g,s["platform"]))
    donor=runpy.run_path(str(ROOT/"combined-isolated-coverage.py"),run_name="_sdk36_exact_compile_primitives")
    off,app=donor["off_receipt"](p)
    appsha=zip_digest(app,("AndroidManifest.xml","classes.dex"))
    need(appsha==off["apkSha256"])
    sdk=Path(os.environ["ANDROID_HOME"])
    analyzer=sdk/"cmdline-tools/latest/bin/apkanalyzer";aapt2=sdk/"build-tools/35.0.0/aapt2"
    donor["bound_source_activities"]()
    raw,camera=donor["camera_apk_binding"](app,analyzer,aapt2,"app.hypou.nativepreview")
    need(camera["manifestXmlSha256"]==off["manifestSha256"] and app_manifest_ok(raw))
    donor["camera_binding_ok"](camera,appsha)
    need(donor["synthetic_activity_binding"](raw,False))
    launcher=runpy.run_path(str(ROOT/"sdk36-stage-a-launcher.py"),run_name="_sdk36_exact_launcher")
    launcher_receipt=launcher["bind"](Path.cwd(),p,i,Path.cwd()/app,off,analyzer,aapt2,lambda phase:None)
    need(launcher["check"](Path.cwd(),p,i,Path.cwd()/app,off,launcher_receipt))
    tests={}
    for m in TEST_MODULES:
        path=donor["apk_path"](m);before=zip_digest(path,("AndroidManifest.xml","classes.dex"))
        if m=="feature-comms":
            r,c=donor["camera_apk_binding"](path,analyzer,aapt2,"app.hypou.comms.kmp.test");donor["camera_binding_ok"](c,before)
        else:r=donor["fixed_capture"]([str(analyzer),"manifest","print",str(path)]);c=None
        need(donor["synthetic_activity_binding"](r,m=="feature-comms"))
        meta=donor["manifest_ok"](r,m);need(sha(path)==before)
        tests[m]={**meta,"sha256":before,"manifestSha256":digest(r),"camera":c}
    aars=aar_receipts()
    need(sha(app)==appsha and donor["off_receipt"](p)==(off,app) and s["platform"]==sdk_snapshot())
    need(load(p/"sdk36-platform.json")==s and load(p/"sdk36-gradle.json")==g)
    need(all(sha(donor["apk_path"](m))==tests[m]["sha256"] for m in TEST_MODULES))
    need(all(sha(Path(m)/"build/outputs/aar"/(m+"-debug.aar"))==row["sha256"] for m,row in aars.items()))
    write(p/"sdk36-compile.json",{**i,"compileSdk":36,"targetSdk":35,"minSdk":24,
        "compiledAppAndFiveTestApks":True,"compiledSixDebugLibraryAars":True,"ordinaryOffVerified":True,
        "ordinaryOffReceiptSha256":sha(p/"selection-off.json"),"platformReceiptSha256":sha(p/"sdk36-platform.json"),
        "gradleReceiptSha256":sha(p/"sdk36-gradle.json"),"appSha256":appsha,"appManifestSha256":digest(raw),
        "appCamera":camera,"appLauncher":launcher_receipt,"testApks":tests,"libraryAars":aars,
        "appSyntheticActivitiesAbsent":True,"otherTestApksSyntheticActivitiesAbsent":True,
        "syntheticCommsTestActivitiesExact":True,"listingVideoStatusFlagFalse":True})
    return 0
if __name__=="__main__":
    try:raise SystemExit(main(sys.argv[1:]))
    except (ValueError,KeyError,TypeError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("SDK36 Stage A fixed gate held.");raise SystemExit(1)
