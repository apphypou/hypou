"""Isolated actual Android staged-listing host synthetic JVM tests; not an ordinary Android gate."""
import hashlib,json,os,re,subprocess,sys,xml.etree.ElementTree as ET
from pathlib import Path

BRANCH="refs/heads/kmp-native/android-listing-staged-host-unit-diagnostic"
PARENT="7be70407d160cc7fa3247769e1ef628be09205b5"
SCOPE="optional-android-listing-staged-host-synthetic-unit"
EXPECTED={"app.hypou.bridge.AndroidListingVideoCredentialVaultTest":["beforeStoreAndClearInvalidatesExactOldEpochEvenIfObserverMissesNull","failedStoreHoldsAcrossNewObservedHostUntilSuccessfulWrite","sameScopeObservedHostSharesWitnessButOpeningRetiresPriorGeneration","unobservedOrdinaryHostUsesOriginalVaultAndBlocksSameScopeWitness","priorOrdinaryScopeCannotLaterInventObservedGeneration","differentVaultScopesDoNotInvalidateEachOtherAndRegistryExhaustionHolds"],"app.hypou.market.ListingVideoOwnerReadFenceTest":["constructionIsInertAndActualOwnedReaderUsesOnlyExactGet","alteredOwnerItemProjectionOrMethodsNeverAcquireCredentialOrCallApi","invalidOrUnavailableLocalCredentialRetiresBeforeDispatch","readWithRotatedCredentialNeverPublishesEvenWhenHttpSucceeded","lateRouteRetirementAndCredentialDenialCannotAuthorizeReceipt","stillCurrentOrdinaryDenialRemainsUnknownNotAbsence","excessiveMetadataNeverMaterializesOwnerObservation"]}
MODULES={"app.hypou.bridge.AndroidListingVideoCredentialVaultTest":"bridge","app.hypou.market.ListingVideoOwnerReadFenceTest":"feature-market"}
MAX_XML=1_000_000

def require(ok):
    if not ok: raise ValueError("synthetic listing staged host gate held")

def source_identity(env):
    src=env.get("GITHUB_SHA","");run=env.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",src) and src!=PARENT and
            re.fullmatch("[1-9][0-9]{0,20}",run) and env.get("GITHUB_RUN_ATTEMPT")=="1" and
            env.get("GITHUB_REPOSITORY")=="apphypou/hypou" and env.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"source":src,"parent":PARENT,"runId":run,"runAttempt":"1",
            "scope":SCOPE,"tasks":[":bridge:testDebugUnitTest",":feature-market:testDebugUnitTest"],"diagnosticOnly":True,
            "ordinaryGateValidated":False,"fullAndroidValidated":False,"stagedVideoStatusActivated":False,"videoDeliveryValidated":False,"runtimeEnabled":False,"uiTestsExecuted":False,
            "provider":False,"production":False,"staging":False,"emulator":False,"physical":False,"expected":13,
            "receiptKind":"derived-local-exact-Gradle-XML-fixed-statuses"}

def no_symlinks(p):
    return not any(q.is_symlink() for q in (p,*p.parents))

def checked_file(p,maximum):
    require(no_symlinks(p) and p.is_file() and 0<p.stat().st_size<=maximum)
    raw=p.read_bytes()
    require(0<len(raw)<=maximum)
    return raw

def digest(raw): return hashlib.sha256(raw).hexdigest()
def unique_object(pairs):
    result={}
    for key,val in pairs:
        require(key not in result);result[key]=val
    return result

def bind_off(p,apk):
    raw=checked_file(p,200_000)
    j=json.loads(raw,object_pairs_hook=unique_object)
    require(isinstance(j,dict) and j.get("scope")=="ordinary-android-compile-off" and
            j.get("manifestVerified") is True and [j.get(k) for k in ("artifactRows","uniqueArtifactRows","identicalRepeatedArtifactRows")]==[110,107,3] and all(j.get(k) is False for k in
            ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    require(no_symlinks(apk) and apk.is_file() and apk.stat().st_size>0)
    with apk.open("rb") as f: app=hashlib.file_digest(f,"sha256").hexdigest()
    require(j.get("apkSha256")==app and all(re.fullmatch("[0-9a-f]{64}",j.get(k,"")) for k in
            ("manifestSha256","resolutionSha256","buildConfigSha256")))
    return digest(raw),app

def blank(cls):
    return {"class":cls,"expected":len(EXPECTED[cls]),"xmlStatus":"NOT_OBSERVED","rawSha256":None,
            "cases":{name:"NOT_OBSERVED" for name in EXPECTED[cls]},"passed":0,"failed":0,"skipped":0,"missing":len(EXPECTED[cls])}

def parse_xml(raw,cls):
    j=blank(cls);j["xmlStatus"]="HELD";j["rawSha256"]=digest(raw) if raw else None
    try:
        require(type(raw) is bytes and 0<len(raw)<=MAX_XML and b"<!DOCTYPE" not in raw and b"<!ENTITY" not in raw)
        suite=ET.fromstring(raw)
        require(suite.tag=="testsuite" and suite.get("name")==cls)
        counts={}
        for k in ("tests","failures","errors","skipped"):
            n=suite.get(k,"")
            require(re.fullmatch("0|[1-9][0-9]?",n));counts[k]=int(n)
        cases=suite.findall("testcase")
        require(list(suite.iter("testcase"))==cases and len(cases)==counts["tests"]<=len(EXPECTED[cls]))
        observed={}
        totals={"failures":0,"errors":0,"skipped":0}
        for c in cases:
            n=c.get("name")
            require(n in j["cases"] and n not in observed and c.get("classname")==cls)
            direct=[x.tag for x in c if x.tag in ("failure","error","skipped")]
            allstate=[x.tag for x in c.iter() if x.tag in ("failure","error","skipped")]
            require(direct==allstate and len(direct)<=1)
            if direct:
                a=direct[0];totals[{"failure":"failures","error":"errors","skipped":"skipped"}[a]]+=1
                observed[n]={"failure":"FAILED","error":"FAILED","skipped":"SKIPPED"}[a]
            else:observed[n]="PASSED"
        require(all(totals[k]==counts[k] for k in totals))
        require(all(len(list(suite.iter(k)))==totals[v] for k,v in
                    (("failure","failures"),("error","errors"),("skipped","skipped"))))
        j["cases"].update(observed)
        j["passed"]=sum(v=="PASSED" for v in observed.values())
        j["failed"]=sum(v=="FAILED" for v in observed.values())
        j["skipped"]=sum(v=="SKIPPED" for v in observed.values())
        j["missing"]=j["expected"]-len(observed)
        j["xmlStatus"]="EXACT_SET" if j["missing"]==0 else "PARTIAL_SET"
        return j
    except (ValueError,ET.ParseError,TypeError):return j

def compile_identity(identity,off,config,apk_tests):
    return {**identity,"offReceiptSha256":off[0],"offlineAppSha256":off[1],
            "generatedFlagFalse":True,"buildConfigSha256":digest(config),
            "instrumentationCompiledOnly":True,"testApks":apk_tests}
def path_sha(p):
    require(no_symlinks(p) and p.is_file() and 0<p.stat().st_size<=600*1024*1024)
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def compiled_sources(identity,off):
    cfg=list(Path("androidApp/build/generated").rglob("BuildConfig.java"))
    cfg=[p for p in cfg if str(p).endswith("/app/hypou/nativepreview/BuildConfig.java")]
    require(len(cfg)==1)
    raw=checked_file(cfg[0],200000)
    text=raw.decode("utf-8")
    require(re.findall(r"\bboolean\s+HYPOU_ANDROID_LISTING_VIDEO_STATUS\s*=\s*([^;]+);",text)==["false"])
    off_json=json.loads(checked_file(Path(os.environ["RUNNER_TEMP"])/"hypou-listing-staged-host-unit-proof/ordinary-off.json",200000))
    require(digest(raw)==off_json["buildConfigSha256"])
    analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
    require(analyzer.is_absolute() and analyzer.is_file())
    out={}
    for module,pkg,target in [("androidApp","app.hypou.nativepreview.test","app.hypou.nativepreview"),("feature-market","app.hypou.market.kmp.test","app.hypou.market.kmp.test")]:
        files=list((Path(module)/"build/outputs/apk/androidTest/debug").glob("*.apk"));require(len(files)==1)
        p=files[0]
        before=path_sha(p)
        done=subprocess.run([str(analyzer),"manifest","print",str(p)],stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=30)
        require(done.returncode==0 and 0<len(done.stdout)<=1000000 and b"<!DOCTYPE" not in done.stdout and b"<!ENTITY" not in done.stdout)
        m=ET.fromstring(done.stdout);a="{http://schemas.android.com/apk/res/android}"
        sdk=m.findall("uses-sdk");runner=m.findall("instrumentation")
        require(m.tag=="manifest" and m.get("package")==pkg and len(sdk)==len(runner)==1)
        require(sdk[0].get(a+"minSdkVersion")=="24" and runner[0].get(a+"name")=="androidx.test.runner.AndroidJUnitRunner" and runner[0].get(a+"targetPackage")==target)
        target_sdk=sdk[0].get(a+"targetSdkVersion","")
        require(re.fullmatch("[0-9]{2}",target_sdk) and 24<=int(target_sdk)<=35)
        if module=="feature-market":require(target_sdk=="35")
        require(path_sha(p)==before)
        out[module]={"sha256":before,"package":pkg,"targetPackage":target,"runner":"androidx.test.runner.AndroidJUnitRunner","minSdk":24,"targetSdk":int(target_sdk)}
    return compile_identity(identity,off,raw,out)
def summarize(identity,off,gradle_ok,rows,inventory_exact,compiled=None):
    require(set(rows)==set(EXPECTED))
    counts={k:sum(row[k] for row in rows.values()) for k in ("passed","failed","skipped","missing")}
    require(sum(counts.values())==13)
    valid=bool(off is not None and compiled is not None and all(gradle_ok.values()) and inventory_exact and
               all(r["xmlStatus"]=="EXACT_SET" for r in rows.values()) and counts=={"passed":13,"failed":0,"skipped":0,"missing":0})
    return {**identity,"offVerified":off is not None,"offReceiptSha256":off[0] if off else None,
            "offlineAppSha256":off[1] if off else None,"gradleResults":{k:"EXIT_ZERO" if v else "EXIT_NONZERO" for k,v in gradle_ok.items()},"compiledApksVerified":compiled is not None,"compiledReceiptSha256":compiled,
            "xmlFileInventoryExact":inventory_exact,
            "counts":counts,"classes":[rows[c] for c in EXPECTED],"valid":valid,
            "result":"SYNTHETIC_LISTING_STAGED_HOST_UNIT_13_EXACT_PASS" if valid else "HELD_SYNTHETIC_LISTING_STAGED_HOST_UNIT"}

def main(argv):
    identity=source_identity(os.environ)
    root=Path(os.environ["RUNNER_TEMP"])/"hypou-listing-staged-host-unit-proof"
    require(root.is_absolute() and no_symlinks(root) and root.is_dir())
    compile_path=root/"compiled.json"
    app=Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")
    if argv==["--bind-compile"]:
        off=bind_off(root/"ordinary-off.json",app)
        j=compiled_sources(identity,off)
        require(not compile_path.exists() and not compile_path.is_symlink())
        with compile_path.open("x",encoding="utf-8") as f:json.dump(j,f,sort_keys=True,separators=(",",":"));f.write("\n")
        print("LISTING_STAGED_HOST_OFF_COMPILE_VERIFIED");return 0
    require(len(argv)==2 and all(x in ("0","1") for x in argv))
    out=root/"listing-staged-host-unit.json"
    require(not out.exists() and not out.is_symlink())
    try:
        off=bind_off(root/"ordinary-off.json",app)
        raw=checked_file(compile_path,200000)
        require(json.loads(raw,object_pairs_hook=unique_object)==compiled_sources(identity,off))
        compiled=digest(raw)
    except (ValueError,OSError,TypeError,AttributeError,ET.ParseError,subprocess.SubprocessError):
        off=None;compiled=None
    rows={cls:blank(cls) for cls in EXPECTED};inventory_exact=True
    for cls,module in MODULES.items():
        xml=Path(module)/"build/test-results/testDebugUnitTest"
        files=[]
        if no_symlinks(xml) and xml.is_dir():files=sorted(xml.glob("TEST-*.xml"))
        expected_names={"TEST-"+cls+".xml"}
        inventory_exact=inventory_exact and len(files)==1 and {p.name for p in files}==expected_names
        p=xml/("TEST-"+cls+".xml")
        try:rows[cls]=parse_xml(checked_file(p,MAX_XML),cls)
        except (ValueError,OSError):pass
    j=summarize(identity,off,{"bridge":argv[0]=="0","feature-market":argv[1]=="0"},rows,inventory_exact,compiled)
    with out.open("x",encoding="utf-8") as f:json.dump(j,f,sort_keys=True,separators=(",",":"));f.write("\n")
    print(j["result"],j["counts"]["passed"],"/13; ordinary and real listing-video status unchanged.")
    return 0 if j["valid"] else 2
if __name__=="__main__":
    try:sys.exit(main(sys.argv[1:]))
    except (ValueError,OSError,KeyError,TypeError,AttributeError,ET.ParseError,subprocess.SubprocessError):
        print("HELD_SYNTHETIC_LISTING_STAGED_HOST_UNIT");sys.exit(2)
