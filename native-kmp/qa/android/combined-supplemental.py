"""Isolated combined supplemental Android test gate, not the original mandatory gate."""
import hashlib,json,os,re,runpy,subprocess,sys,time
from pathlib import Path
from xml.etree import ElementTree as ET
ROOT=Path("qa/android")
PARENT="897c774fc94f3de8b3930ffbe078a71f345df393"
BASELINE="083bb498f3f051d00db067a6e1f80ba7fba7123a"
BRANCH="refs/heads/kmp-native/android-combined-supplemental-diagnostic"
SCOPE="optional-android-combined-integration-supplemental"
TARGET_SHA="6f64a2b070c847822c71a5e9a53f3007c430a521340b8c5c4ef9ad684b7108f2"
FULL_SHA="251e30186e72986ebce0104bc4de75bc0a783d595dfa51054b28af2e504256f8"
ORDER=("androidApp","feature-account","feature-market","feature-comms")
API_COUNTS={"feature-comms":76,"androidApp":7,"feature-market":15,"feature-account":3}
HOST_COUNTS={"bridge:jvmTest":24,"feature-account:jvmTest":166,"feature-comms:jvmTest":45,"feature-comms:testDebugUnitTest":146,"feature-explore:jvmTest":114,"feature-market:jvmTest":184,"feature-market:testDebugUnitTest":97,"shared:jvmTest":10,"bridge:testDebugUnitTest":13}
FULL_COUNTS={"androidApp":33,"feature-account":32,"feature-comms":49,"feature-explore":55,"feature-market":78}
HOST_TOTAL=799
API_TOTAL=101
PATTERN=re.compile(r"[A-Za-z][A-Za-z0-9_.]*#[A-Za-z][A-Za-z0-9_]*")
JVM_PATTERN=re.compile(r"[A-Za-z][A-Za-z0-9_.]*#[A-Za-z][A-Za-z0-9_]*\[jvm\]")
TEST_MANIFESTS={"androidApp":("app.hypou.nativepreview.test","app.hypou.nativepreview","androidx.test.runner.AndroidJUnitRunner"),"feature-account":("app.hypou.account.kmp.test","app.hypou.account.kmp.test","androidx.test.runner.AndroidJUnitRunner"),"feature-market":("app.hypou.market.kmp.test","app.hypou.market.kmp.test","androidx.test.runner.AndroidJUnitRunner"),"feature-comms":("app.hypou.comms.kmp.test","app.hypou.comms.kmp.test","app.hypou.comms.HypouOwnedCommsTestRunner")}
FLAGS=("-Phypou.enableStaging=false","-Phypou.stagingHost=","-Phypou.stagingPublicKey=",
    "-Phypou.androidGoogleEnabled=false","-Phypou.androidGoogleWebClientId=","-Phypou.androidPreviewLinks=false","-Phypou.androidListingVideoStatus=false",
    "-Phypou.enableVoiceSdk=false","-Phypou.androidVoiceEnabled=false","-Phypou.androidLiveKitHost=",
    "-Phypou.enableFcmSdk=false","-Phypou.androidFcmEnabled=false","-Phypou.androidFcmExpectedOrigin=",
    "-Phypou.androidFcmProjectId=","-Phypou.androidFcmExpectedProjectId=","-Phypou.androidFcmSenderId=",
    "-Phypou.androidFcmAppId=","-Phypou.androidFcmExpectedAppId=","-Phypou.androidFcmPublicClientKey=")
def require(v):
    if not v:raise ValueError("supplemental integration gate held")
def regular_path(path):
    return path.is_file() and not any(p.is_symlink() for p in (path,*path.parents))

def sha(path):
    require(regular_path(path))
    with path.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()

def load(path):
    require(regular_path(path) and path.stat().st_size<=2000000)
    return json.loads(path.read_text(encoding="utf-8"))

def write(path,value):
    require(path.parent.is_dir() and not path.parent.is_symlink() and not path.exists() and not path.is_symlink())
    with path.open("x",encoding="utf-8") as f:json.dump(value,f,separators=(",",":"),sort_keys=True);f.write("\n")

def identity():
    s=os.environ.get("GITHUB_SHA","");r=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",s) and s!=PARENT and re.fullmatch("[1-9][0-9]{0,20}",r) and os.environ.get("GITHUB_RUN_ATTEMPT")=="1" and os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"source":s,"parent":PARENT,"runId":r,"runAttempt":"1","scope":SCOPE,"diagnosticOnly":True,"ordinaryGateValidated":False,"production":False,"provider":False,"staging":False,"physical":False,
            "baselineSource":BASELINE,"baselineRun":"53030229338","baselineZipSha256":"8e81ff079417ca78c94902fc760cbbe8f6ab68a51b8163893a888b969c0aaab7","baseline831Of860NativeLegacyHeld":True}
def proof():
    p=Path(os.environ["RUNNER_TEMP"])/"hypou-combined-supplemental-proof"
    require(p.is_absolute() and p.is_dir() and not p.is_symlink());return p
def same(j):
    return isinstance(j,dict) and all(j.get(k)==v for k,v in identity().items())
def plan():
    f=ROOT/"expected-instrumentation.json";t=ROOT/"combined-supplemental-inventory.json"
    require(sha(f)==FULL_SHA and sha(t)==TARGET_SHA)
    full=load(f);j=load(t)
    require(j.get("schema")==1 and j.get("baselineRun")==53030229338 and j.get("baselineZipSha256")==identity()["baselineZipSha256"])
    require(set(full)==set(FULL_COUNTS) and all(len(v)==FULL_COUNTS[k] and len(set(v))==len(v) for k,v in full.items()))
    require(set(j["host"])==set(HOST_COUNTS) and set(j["api"])==set(API_COUNTS))
    for section,counts in ((j["host"],HOST_COUNTS),(j["api"],API_COUNTS)):
        for k,v in section.items():
            pat=JVM_PATTERN if section is j["host"] and k.endswith(":jvmTest") else PATTERN
            require(type(v) is list and len(v)==counts[k] and len(set(v))==len(v) and all(type(x) is str and pat.fullmatch(x) for x in v))
    require(sum(map(len,j["host"].values()))==HOST_TOTAL and sum(map(len,j["api"].values()))==API_TOTAL)
    require(not set(x for values in j["api"].values() for x in values).intersection(x for values in full.values() for x in values))
    require(sum(map(len,full.values()))==247);return j
def fixed_capture(argv,timeout=25,limit=200000):
    p=subprocess.run(argv,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=timeout)
    require(p.returncode==0 and 0<len(p.stdout)<=limit)
    return p.stdout

def manifest_ok(raw,module):
    a="{http://schemas.android.com/apk/res/android}";m=ET.fromstring(raw);sdk=m.findall("uses-sdk");inst=m.findall("instrumentation");pkg,target,runner=TEST_MANIFESTS[module]
    require(m.tag=="manifest" and m.get("package")==pkg and len(sdk)==1 and len(inst)==1)
    require(sdk[0].get(a+"minSdkVersion")=="24" and sdk[0].get(a+"targetSdkVersion")=="35" and inst[0].get(a+"name")==runner and inst[0].get(a+"targetPackage")==target)
    return {"package":pkg,"targetPackage":target,"runner":runner,"minSdk":24,"targetSdk":35}
def apk_path(module):
    paths=list((Path(module)/"build/outputs/apk/androidTest/debug").glob("*.apk"))
    require(len(paths)==1 and regular_path(paths[0]))
    return paths[0]

def off_receipt(proof):
    off=load(proof/"selection-off.json")
    require(off.get("scope")=="ordinary-android-compile-off" and off.get("manifestVerified") is True and off.get("artifactRows")==110 and off.get("uniqueArtifactRows")==107 and off.get("identicalRepeatedArtifactRows")==3 and all(off.get(k) is False for k in ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    app=Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")
    require(sha(app)==off.get("apkSha256"))
    require(all(re.fullmatch("[0-9a-f]{64}",off.get(k,"")) for k in ("manifestSha256","resolutionSha256","buildConfigSha256")))
    configs=[p for p in Path("androidApp/build/generated").rglob("BuildConfig.java")
        if str(p).endswith("/app/hypou/nativepreview/BuildConfig.java")]
    require(len(configs)==1 and sha(configs[0])==off.get("buildConfigSha256"))
    require(re.findall(r"\bboolean\s+HYPOU_ANDROID_LISTING_VIDEO_STATUS\s*=\s*([^;]+);",configs[0].read_text())==["false"])
    return off,app

def camera_apk_binding(path,analyzer,aapt2,package):
    # Existing V2 strict table/path primitives are loaded unchanged, in a
    # separate private namespace for each exact package (never dynamic input).
    require(package in ("app.hypou.nativepreview","app.hypou.comms.kmp.test"))
    before=sha(path)
    m=fixed_capture([str(analyzer),"manifest","print",str(path)],limit=1_000_000)
    p=fixed_capture([str(analyzer),"resources","xml","--file","/res/xml/hypou_chat_camera_paths.xml",str(path)],limit=65536)
    t=fixed_capture([str(aapt2),"dump","resources",str(path)],limit=8*1024*1024)
    v=runpy.run_path(str(ROOT/"camera-compiled-proof.py"),run_name="_exact_camera_table")
    require(v["PACKAGE"]=="app.hypou.nativepreview")
    table=v["exact_resource_table"]
    # The app manifest gate stays byte-for-byte original. Only the isolated
    # test APK's expected package changes for the strict resource table.
    if package=="app.hypou.comms.kmp.test":table.__globals__["PACKAGE"]=package
    rid=table(t)
    require(v["verified_paths"](p))
    if package=="app.hypou.nativepreview":
        binding=v["verified_manifest"](m,rid)
    else:
        root=v["parse"](m);a=v["A"]
        require(root.tag=="manifest" and root.get("package")==package)
        apps=root.findall("application");require(len(apps)==1)
        require(not any(e.get(a+"name") in v["FORBIDDEN"] for e in root if e.tag.startswith("uses-permission")))
        authority=package+".hypou.comms.camera"
        matches=[q for q in root.iter("provider") if q.get(a+"name")==v["PROVIDER"] or authority in q.get(a+"authorities","").split(";")]
        require(len(matches)==1 and matches[0] in apps[0].findall("provider"))
        q=matches[0]
        require(q.attrib=={a+"name":v["PROVIDER"],a+"authorities":authority,a+"exported":"false",a+"grantUriPermissions":"true"})
        children=list(q);require(len(children)==1 and children[0].tag=="meta-data" and len(children[0])==0)
        meta=children[0].attrib
        require(set(meta)=={a+"name",a+"resource"} and meta[a+"name"]=="android.support.FILE_PROVIDER_PATHS")
        require(re.fullmatch(r"0x7f[0-9a-f]{6}",rid))
        if meta[a+"resource"] in ("@xml/hypou_chat_camera_paths","@app.hypou.comms.kmp.test:xml/hypou_chat_camera_paths"):
            binding="EXACT_NAMED_RESOURCE_TABLE"
        else:
            require(meta[a+"resource"]=="@ref/"+rid)
            binding="EXACT_ID_RESOURCE_TABLE"
    decoded,resource=v["apk_receipt"](path)
    require(before==decoded==sha(path))
    return m,{"resourceBinding":binding,"apkSha256":decoded,"manifestXmlSha256":hashlib.sha256(m).hexdigest(),
        "pathsXmlSha256":hashlib.sha256(p).hexdigest(),"resourceTableSha256":hashlib.sha256(t).hexdigest(),
        "binaryPathsEntrySha256":resource,"narrowUriProviderVerified":True,"broadPermissionsAbsent":True}
def camera_binding_ok(j,apk_sha):
    require(type(j) is dict and set(j)=={"resourceBinding","apkSha256","manifestXmlSha256","pathsXmlSha256","resourceTableSha256",
        "binaryPathsEntrySha256","narrowUriProviderVerified","broadPermissionsAbsent"})
    require(j["apkSha256"]==apk_sha and all(re.fullmatch("[0-9a-f]{64}",j[k]) for k in ("manifestXmlSha256","pathsXmlSha256","resourceTableSha256","binaryPathsEntrySha256")))
    require(j["resourceBinding"] in ("EXACT_NAMED_RESOURCE_TABLE","EXACT_ID_RESOURCE_TABLE") and j["narrowUriProviderVerified"] is True and j["broadPermissionsAbsent"] is True)

def bind_apks():
    plan();p=proof();off,app=off_receipt(p)
    analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer";aapt2=Path(os.environ["ANDROID_HOME"])/"build-tools/35.0.0/aapt2"
    require(all(x.is_absolute() and x.is_file() for x in (analyzer,aapt2)))
    _,app_camera=camera_apk_binding(app,analyzer,aapt2,"app.hypou.nativepreview");require(app_camera["manifestXmlSha256"]==off["manifestSha256"])
    apks={}
    for m in ORDER:
        path=apk_path(m);before=sha(path)
        if m=="feature-comms":
            raw,camera=camera_apk_binding(path,analyzer,aapt2,"app.hypou.comms.kmp.test");camera_binding_ok(camera,before)
        else:raw=fixed_capture([str(analyzer),"manifest","print",str(path)]);camera=None
        meta=manifest_ok(raw,m);require(sha(path)==before)
        apks[m]={**meta,"sha256":before,"camera":camera}
    write(p/"selection-apks.json",{**identity(),"inventorySha256":TARGET_SHA,"appSha256":sha(app),"offReceiptSha256":sha(p/"selection-off.json"),"appCamera":app_camera,"listingVideoStatusFlagFalse":True,"testApks":apks})
def check_apks():
    p=proof();off,app=off_receipt(p);j=load(p/"selection-apks.json")
    require(same(j) and j.get("inventorySha256")==TARGET_SHA and j.get("appSha256")==sha(app) and j.get("offReceiptSha256")==sha(p/"selection-off.json") and set(j.get("testApks",{}))==set(ORDER))
    require(j.get("listingVideoStatusFlagFalse") is True);camera_binding_ok(j["appCamera"],sha(app));require(j["appCamera"]["manifestXmlSha256"]==off["manifestSha256"])
    for m in ORDER:
        t=j["testApks"][m];pkg,target,runner=TEST_MANIFESTS[m]
        require(t.get("sha256")==sha(apk_path(m)) and [t.get(k) for k in ("package","targetPackage","runner","minSdk","targetSdk")]==[pkg,target,runner,24,35])
        if m=="feature-comms":camera_binding_ok(t["camera"],t["sha256"])
        else:require(t["camera"] is None)
    return j
def owner_lib():
    return runpy.run_path(str(ROOT/"comms-diagnostic/fresh-process.py"),run_name="_feature_owner")

def owner_args(adb,serial,pid,shell,generation):
    require(Path(adb).is_absolute() and serial=="emulator-5556" and re.fullmatch("[1-9][0-9]{0,8}",pid) and re.fullmatch("[1-9][0-9]{0,8}",shell) and re.fullmatch("[1-9][0-9]{0,18}",generation))
    return adb,serial,int(pid),int(shell),generation

def owner_checked(args):
    return owner_lib()["owner"](*owner_args(*args))=="OWNER_EXACT"

def host_state(args):
    adb,serial,pid,shell,generation=owner_args(*args)
    if not (Path("/proc")/str(pid)).exists():return "HOST_ABSENT"
    return "HOST_EXACT" if owner_lib()["host_binding"](pid,shell)==generation else "HOST_HELD"

# Host ADB retires its transport asynchronously after the owned emulator exits.
# Only the exact old singleton may still be retiring; no additional emulator
# or device command, no new signal, and never accept a nonempty list.
_EMPTY_DEVICES=b"List of devices attached\n\n"
_RETIRING_OWNED_DEVICES=frozenset((b"List of devices attached\nemulator-5556\tdevice\n\n",
                                    b"List of devices attached\nemulator-5556\toffline\n\n"))
def confirm_empty_after_owned_exit(a,p,F):
    deadline=time.monotonic()+4
    for attempt in range(4):
        if p.exists():return 5
        remaining=deadline-time.monotonic()
        if remaining<=0:return 6
        devices=F["fixed_command"]([a[0],"devices"],timeout=min(1.0,remaining),maximum=128).replace(b"\r",b"")
        if p.exists():return 5
        if time.monotonic()>deadline:return 6
        if devices==_EMPTY_DEVICES:return 0
        if devices not in _RETIRING_OWNED_DEVICES or attempt==3:return 6
        remaining=deadline-time.monotonic()
        if remaining<=0:return 6
        time.sleep(min(.2,remaining))
    return 6
CLEANUP_CATEGORIES={0:"VERIFIED",5:"HELD_PROCESS",6:"HELD_DEVICE_LIST",7:"HELD_TRANSPORT"}
def cleanup_list(args):
    a=owner_args(*args)
    require(os.environ.get("ANDROID_SERIAL")==a[1] and not any(os.environ.get(k) for k in ("ADB_SERVER_SOCKET","ANDROID_ADB_SERVER_ADDRESS","ANDROID_ADB_SERVER_PORT")))
    return CLEANUP_CATEGORIES[confirm_empty_after_owned_exit(a,Path("/proc")/str(a[2]),owner_lib())]


def host_paths(k):
    m,task=k.split(":");p=Path(m)/"build/test-results"/task
    require(not any(x.is_symlink() for x in (p,*p.parents)))
    if not p.exists():return []
    require(p.is_dir() and not any(q.is_symlink() for q in p.iterdir()))
    files=sorted(p.glob("TEST-*.xml"));require(len(files)<=128 and all(x.is_file() and 0<x.stat().st_size<=2000000 for x in files));return files
def collect_host(task,ids):
    states={};hashes={};unexpected=0;duplicates=0;issues=0;valid=set(ids)
    for p in host_paths(task):
        raw=p.read_bytes();require(b"<!DOCTYPE" not in raw.upper() and b"<!ENTITY" not in raw.upper())
        hashes[str(p)]=hashlib.sha256(raw).hexdigest();root=ET.fromstring(raw);require(root.tag=="testsuite")
        tc=list(root.iter("testcase"));cls=root.get("name")
        require(type(cls) is str and p.name=="TEST-"+cls+".xml" and root.get("tests")==str(len(tc)) and all(c.get("classname")==cls for c in tc))
        require(all(root.get(attr)==str(len(list(root.iter(tag)))) for attr,tag in (("failures","failure"),("errors","error"),("skipped","skipped"))))
        for c in tc:
            name=str(c.get("classname"))+"#"+str(c.get("name"))
            if name not in valid:unexpected+=1;continue
            flags=[x for x in ("failure","error","skipped") if next(c.iter(x),None) is not None]
            if len(flags)>1:issues+=1;continue
            if name in states:duplicates+=1;continue
            states[name]=flags[0] if flags else "passed"
    result={"expected":len(ids),"passed":sum(v=="passed" for v in states.values()),"notRun":len(valid-set(states)),"unexpected":unexpected,"duplicate":duplicates,"issues":issues,"nonpassing":{x:v for x,v in states.items() if v!="passed"},"rawXmlSha256":hashes}
    result["exact"]=result["passed"]==len(ids) and not unexpected and not duplicates and not issues and result["notRun"]==0 and not result["nonpassing"];return result
def host_results():return {k:collect_host(k,v) for k,v in plan()["host"].items()}
def host_runs():
    check_apks();tasks=plan()["host"];require(not any(host_paths(k) for k in tasks))
    groups=[("jvm",sorted(k for k in tasks if k.endswith(":jvmTest")))]
    groups += [(k,[k]) for k in sorted(tasks) if k.endswith(":testDebugUnitTest")]
    statuses={}
    for key,ks in groups:
        if key=="jvm":args=["-PjvmOnly=true",*[":"+k for k in ks]]
        else:
            args=[":"+key]
            for c in sorted(set(x.split("#")[0] for x in tasks[key])):args.extend(["--tests",c])
        try:rc=subprocess.run(["timeout","--kill-after=10s","540s","bash","gradlew","--continue","--console=plain","--no-build-cache",*FLAGS,*args],stdin=subprocess.DEVNULL).returncode
        except OSError:rc=125
        for k in ks:statuses[k]=rc
    j={**identity(),"inventorySha256":TARGET_SHA,"gradleExit":statuses,"tasks":host_results()}
    j["valid"]=set(statuses)==set(tasks) and all(v==0 for v in statuses.values()) and all(v["exact"] for v in j["tasks"].values());write(proof()/"selection-host.json",j)
    return 0 if j["valid"] else 1
def host_verified():
    p=proof()/"selection-host.json"
    if not regular_path(p):return False
    j=load(p);tasks=plan()["host"];require(same(j) and j.get("inventorySha256")==TARGET_SHA and set(j["gradleExit"])==set(j["tasks"])==set(tasks))
    require(j["tasks"]==host_results() and type(j.get("valid")) is bool)
    exact=all(type(v) is int and v==0 for v in j["gradleExit"].values()) and all(v["exact"] for v in j["tasks"].values())
    require(j["valid"]==exact);return exact
def xml_paths(module):
    root=Path(module)/"build/outputs/androidTest-results/connected"
    for p in (root,*root.parents):
        require(not p.is_symlink())
    if not root.exists():return []
    require(root.is_dir())
    require(not any(p.is_symlink() for p in root.rglob("*")))
    paths=sorted(root.rglob("TEST-*.xml"))
    require(len(paths)<=128 and all(p.is_file() and 0<p.stat().st_size<=2000000 for p in paths))
    for p in paths:
        raw=p.read_bytes().upper();require(b"<!DOCTYPE" not in raw and b"<!ENTITY" not in raw)
    return paths

def command(m,ids):
    require(m in ORDER and ids==plan()["api"][m] and ids)
    return ["timeout","--kill-after=10s","540s","bash","gradlew","--console=plain",*FLAGS,"-Pandroid.testInstrumentationRunnerArguments.class="+",".join(ids),":"+m+":connectedDebugAndroidTest"]
def execute(args):
    target=plan()["api"];check_apks();require(host_verified());require(not any(xml_paths(m) for m in FULL_COUNTS))
    states={m:{"state":"NOT_RUN_AFTER_HOLD","gradleExit":None} for m in ORDER};stop=False
    for m in ORDER:
        if stop:continue
        try:require(owner_checked(args));check_apks();require(not xml_paths(m))
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):
            states[m]={"state":"HELD_PRECHECK","gradleExit":None};stop=True;continue
        try:rc=subprocess.run(command(m,target[m]),stdin=subprocess.DEVNULL).returncode
        except OSError:states[m]={"state":"HELD_TRANSPORT","gradleExit":None};stop=True;continue
        try:require(owner_checked(args));check_apks()
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):
            states[m]={"state":"HELD_POSTCHECK","gradleExit":rc};stop=True;continue
        if type(rc) is not int or rc<0 or rc>=124:
            states[m]={"state":"HELD_TIMEOUT_OR_TRANSPORT","gradleExit":rc};stop=True;continue
        states[m]={"state":"COMPLETED","gradleExit":rc}
    write(proof()/"selection-module-runs.json",{**identity(),"inventorySha256":TARGET_SHA,"states":states})
    return 0 if all(v["state"]=="COMPLETED" and v["gradleExit"]==0 for v in states.values()) else 1
def verify():
    p=proof();target=plan()["api"];runs=p/"selection-module-runs.json";clean=p/"selection-cleanup.json"
    states={m:{"state":"NOT_RUN_AFTER_HOLD","gradleExit":None} for m in ORDER}
    if regular_path(runs):
        j=load(runs);require(same(j) and j.get("inventorySha256")==TARGET_SHA and set(j.get("states",{}))==set(ORDER));states=j["states"]
    cleanup=False
    if regular_path(clean):
        j=load(clean);require(same(j) and j.get("cleanupCategory") in CLEANUP_CATEGORIES.values() and type(j.get("cleanupVerified")) is bool and j["cleanupVerified"]==(j["cleanupCategory"]=="VERIFIED"));cleanup=j["cleanupVerified"]
    apks=False
    try:check_apks();apks=True
    except (ValueError,OSError,KeyError):pass
    host_ok=host_verified();require(not any(xml_paths(m) for m in FULL_COUNTS if m not in target))
    hashes={str(p):sha(p) for m in target for p in xml_paths(m)}
    collect=runpy.run_path(str(ROOT/"verify-instrumentation.py"),run_name="_feature_verify")["collect"]
    raw=collect(Path("."),target);require(hashes=={str(p):sha(p) for m in target for p in xml_paths(m)})
    modules={};ok=apks and cleanup and host_ok
    for m,ids in target.items():
        z=raw["modules"][m];s=states[m];state=s.get("state");rc=s.get("gradleExit")
        require(state in ("NOT_RUN_AFTER_HOLD","HELD_PRECHECK","HELD_TRANSPORT","HELD_TIMEOUT_OR_TRANSPORT","HELD_POSTCHECK","COMPLETED") and (rc is None or type(rc) is int))
        exact=z["exact"] is True and z["passed"]==len(ids) and state=="COMPLETED" and rc==0;ok=ok and exact
        require(set(z["results"])<=set(ids))
        modules[m]={"state":state,"gradleExit":rc,"ownerBeforeAfterVerified":state=="COMPLETED","expected":len(ids),"passed":z["passed"],"failed":z["failed"],"errored":z["errored"],"notRun":len(z["missing"]),"results":z["results"],"exactPassed":exact}
    report={**identity(),"inventorySha256":TARGET_SHA,"originalTestInventorySha256":FULL_SHA,"original247ApiUnselected":247,"hostExpected":HOST_TOTAL,"hostAllExact":host_ok,"apiExpected":API_TOTAL,"apiPassed":sum(v["passed"] for v in modules.values()),"combinedExpected":HOST_TOTAL+API_TOTAL,"combinedExactPassed":HOST_TOTAL+API_TOTAL if ok else None,"apksBound":apks,"cleanupVerified":cleanup,"modules":modules,"rawXmlSha256":hashes,"valid":bool(ok),"voiceCaptureReal":False,"cameraActivityLaunched":False,"providerReadValidated":False,"actualAccountDeletion":False,"actualHostVideoProviderRead":False}
    write(p/"selection-observation.json",report);print("Supplemental integration:", "PASS" if ok else "HELD","API",report["apiPassed"],"/",API_TOTAL,"; original mandatory unchanged")
    return 0 if ok else 1
def main(argv):
    identity();p=proof()
    if argv==["bind-apks"]:bind_apks();return 0
    if argv==["host-run"]:return host_runs()
    if len(argv)==6 and argv[0] in ("owner","host","cleanup-list","run"):
        if argv[0]=="owner":return 0 if owner_checked(argv[1:]) else 1
        if argv[0]=="host":print(host_state(argv[1:]));return 0
        if argv[0]=="cleanup-list":print(cleanup_list(argv[1:]));return 0
        return execute(argv[1:])
    if len(argv)==2 and argv[0]=="cleanup":
        require(argv[1] in CLEANUP_CATEGORIES.values());write(p/"selection-cleanup.json",{**identity(),"cleanupCategory":argv[1],"cleanupVerified":argv[1]=="VERIFIED"});return 0
    if argv==["verify"]:return verify()
    return 1
if __name__=="__main__":
    try:raise SystemExit(main(sys.argv[1:]))
    except (ValueError,KeyError,TypeError,IndexError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("Supplemental integration fixed gate held.");raise SystemExit(1)
