"""Verify exact previously compiled process-death ZIP. No device or provider access."""
import hashlib,json,pathlib,re,stat,sys,zipfile
ZIP_SHA="ca14db66f5c6167a3bd613fc4d85b6e32412618d87cf5de8a969538b519c25c1"
COMPILE_HEAD="b7e511d7f7e7cb35e866c1c4a325d01f719b41fb"
COMPILE_RUN=52627419682
ART=18190555996
APP="f918ff1a361a73f29dcbc3bde703d7edf47bbe13e1928ffd907310b2c49cd1f8"
TEST="dd964ca8c6986a245a30851614d6a050f4280e5374215811771d9c5447e594c6"
FIXTURE="01e3596495740412552837810e1a74c5ff106e4e01f56b8ac2177173a628d30f"
PINS={"app-debug.apk":APP,"process-fixture-debug-androidTest.apk":TEST,
      "compile-only.json":"b7fc44d7faf15569b282b6a6f6c57124ab66c1f13d1621728426890f4697104b",
      "ordinary-off.json":"1cd834b9239f25f63f2f9cd069f53c0b0d0c213935579d2f64110130a92c1eeb",
      "app-manifest.xml":"389f2e615814c3ec466df763914c7bdaf420e019caa91054e06ab47cc36fe03e",
      "test-manifest.xml":"feb96a6f9a2948c98e7b842efb4c8878c572f2b1ca48a50caba52fd6a21689f9"}
FILES=set(PINS)|{"resolved.json","SHA256SUMS.txt"}
def need(ok):
    if not ok:raise RuntimeError("compile artifact held")
def digest(path):
    with path.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def unique(pairs):
    result={}
    for k,v in pairs:
        need(k not in result);result[k]=v
    return result
def jsonfile(p,limit=262144):
    need(p.is_file() and 0<p.stat().st_size<=limit)
    return json.loads(p.read_text(),object_pairs_hook=unique)
def main(args):
    need(len(args)==5)
    meta,run,archive,out=map(pathlib.Path,args[1:])
    a=jsonfile(meta);r=jsonfile(run)
    w=a.get("workflow_run",{})
    need(a.get("id")==ART and a.get("name")=="hypou-offline-process-death-compile-only" and
         a.get("size_in_bytes")==16950515 and a.get("digest")=="sha256:"+ZIP_SHA and a.get("expired") is False and
         w.get("id")==COMPILE_RUN and w.get("head_sha")==COMPILE_HEAD and
         w.get("head_branch")=="kmp-native/android-process-death-compile")
    need(r.get("id")==COMPILE_RUN and r.get("head_sha")==COMPILE_HEAD and r.get("status")=="completed" and
         r.get("conclusion")=="success" and r.get("run_attempt")==1 and
         r.get("head_branch")=="kmp-native/android-process-death-compile")
    need(archive.stat().st_size==16950515 and digest(archive)==ZIP_SHA)
    out.mkdir(mode=0o700,exist_ok=False)
    with zipfile.ZipFile(archive) as z:
        rows=z.infolist()
        need(len(rows)==8 and set(x.filename for x in rows)==FILES and all(not x.is_dir() for x in rows))
        need(sum(x.file_size for x in rows)<=20*1024*1024)
        for x in rows:
            mode=(x.external_attr>>16)&0xffff
            need(not stat.S_ISLNK(mode) and 0<x.file_size<=18*1024*1024)
            dest=out/x.filename
            with z.open(x) as src,dest.open("xb") as dst:
                while data:=src.read(65536):dst.write(data)
            need(dest.stat().st_size==x.file_size)
            dest.chmod(0o600)
    sums={}
    for line in (out/"SHA256SUMS.txt").read_text().splitlines():
        m=re.fullmatch(r"([0-9a-f]{64})  ([a-zA-Z0-9.-]+)",line);need(m and m[2] not in sums)
        sums[m[2]]=m[1]
    need(set(sums)==FILES-{"SHA256SUMS.txt"})
    for n,h in sums.items():need(digest(out/n)==h)
    for n,h in PINS.items():need(sums[n]==h)
    need((out/"app-debug.apk").stat().st_size==16766625 and
         (out/"process-fixture-debug-androidTest.apk").stat().st_size==1151677)
    c=jsonfile(out/"compile-only.json");o=jsonfile(out/"ordinary-off.json")
    need(c.get("schema")=="hypou-offline-process-death-compile-v1" and c.get("source")==COMPILE_HEAD and
         c.get("runId")==str(COMPILE_RUN) and c.get("runAttempt")=="1" and c.get("fixtureSourceSha256")==FIXTURE and
         c.get("appApkSha256")==APP and c.get("testApkSha256")==TEST and c.get("ordinaryOffReceiptSha256")==PINS["ordinary-off.json"] and
         c.get("appManifestSha256")==PINS["app-manifest.xml"] and c.get("testManifestSha256")==PINS["test-manifest.xml"])
    for k in ("compiled","fixtureDefinedOnlyInTestApk","exactPhaseMethodsDefined","providerFlagsOff","stagingOff",
              "testKnownFcmLiveKitClassesAbsent","testKnownProviderManifestEntriesAbsent","sourceOverlayRestored"):
        need(c.get(k) is True)
    for k in ("appLaunched","instrumentationExecuted","backendTested","providerTested","apkPublished","testDependencyResolutionProven"):
        need(c.get(k) is False)
    need(o.get("apkSha256")==APP and o.get("manifestSha256")==PINS["app-manifest.xml"] and
         o.get("manifestVerified") is True and o.get("resolutionSha256")==sums["resolved.json"] and
         all(o.get(k) is False for k in ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    print(json.dumps({"compileArtifactId":ART,"compileZipSha256":ZIP_SHA,"compileSource":COMPILE_HEAD,
        "compileRunId":COMPILE_RUN,"appApkSha256":APP,"testApkSha256":TEST,"exactArtifactVerified":True},sort_keys=True))
if __name__=="__main__":main(sys.argv)
