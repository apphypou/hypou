"""HELD runner adapter for exact same-run ordinary OFF launcher on Linux.
Not a workflow entry point. Caller is combined-isolated-coverage bind/check.
Only fixed SDK inspection commands; no build, device, provider or network.
"""
import hashlib,json,os,re,runpy,selectors,signal,stat,subprocess,tempfile,time
from pathlib import Path
from zipfile import ZipFile
import io

HERE=Path(__file__).resolve().parent
PIN=HERE/"hypou-launcher-admission-pin-held.json"
PARSER=HERE/"hypou-launcher-held-v3.py"
DECODER=HERE/"hypou-launcher-png-samples-held.py"
PIN_SHA="b376b2a91f7449ed9a1d975cbe69243bde5693f2b820150c797d316b39984564"
PARSER_SHA="8961e4c10c727756dc920466a3366920f54b186dd2f1e9a2035c8fa4562a7ad9"
DECODER_SHA="8a8f420dc8c21e403abe10f31994e01924b7a1ff115278f7f8d2adc403f80c10"
APK_REL=Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")
MAX_APK=100_000_000
SCOPE="ordinary-off-compiled-launcher"
AAPT2_VERSION_LINE=re.compile(rb"Android Asset Packaging Tool \(aapt\) 2\.19-[1-9][0-9]{0,15}\n")
AAPT2_VERSION_PREFIX_BYTES=len(b"Android Asset Packaging Tool (aapt) 2.19-")
COMMANDS={"aapt2Version":65536,"resourceTable":8*1024*1024,"typedManifest":1_000_000,"analyzerManifest":1_000_000,"adaptiveIcon":65536,"adaptiveRound":65536,"adaptiveInset":65536}
# Diagnostic phase only. Values are fixed source literals and existing
# command labels mapped to fixed stages. No receipt values or exception text.
PHASE_COMMANDS={'aapt2Version': 'AAPT2_VERSION', 'resourceTable': 'RESOURCE_TABLE', 'typedManifest': 'TYPED_MANIFEST', 'analyzerManifest': 'ANALYZER_MANIFEST', 'adaptiveIcon': 'ADAPTIVE_ICON', 'adaptiveRound': 'ADAPTIVE_ROUND', 'adaptiveInset': 'ADAPTIVE_INSET'}
PHASES=frozenset("LAUNCHER_"+v for v in ('ROOT_ADMISSION', 'SOURCE_PINS', 'PARSER_LOAD', 'OWNED_APK', 'SDK_ROOT', 'SDK_AAPT2', 'SDK_ANALYZER', 'JAVA', 'TEMP_CREATE', 'COPY_BIND', 'RESOURCE_TABLE_PARSE', 'ZIP_MEMBERS', 'MANIFEST_SHA', 'MANIFEST_PROJECTION', 'TYPED_CLOSURE', 'PIXELS', 'FINAL_STABLE', 'FINAL_SOURCE', 'PRIVATE_CLEANUP', 'FINAL_RECEIPT')) | frozenset("LAUNCHER_"+v+"_"+t for v in PHASE_COMMANDS.values() for t in ("PRE","CAPTURE","POST","EXIT","UTF8"))

def need(x):
    if not x:raise ValueError("compiled launcher gate held")

def digest(b):return hashlib.sha256(b).hexdigest()

def is_sha(v):return type(v) is str and re.fullmatch("[0-9a-f]{64}",v) is not None

def command_output(label,rc,out,err):
    if label=="aapt2Version":
        # AOSP Android 15 VersionCommand writes its sole version line to stderr.
        need(rc==0 and out==b"" and AAPT2_VERSION_LINE.fullmatch(err) is not None)
        return err,{"stdoutSha256":digest(out),"stdoutBytes":len(out),"stderrSha256":digest(err),"stderrBytes":len(err),"versionLineVerified":True}
    need(rc==0 and bool(out) and not err)
    return out,{"stdoutSha256":digest(out),"stdoutBytes":len(out),"stderrSha256":digest(err)}

def check_command_receipt(label,l,x):
    fields={"stdoutSha256","stdoutBytes","stderrSha256"}
    if label=="aapt2Version":
        need(type(x) is dict and set(x)==fields|{"stderrBytes","versionLineVerified"})
        need(x["stdoutSha256"]==digest(b"") and type(x["stdoutBytes"]) is int and x["stdoutBytes"]==0)
        need(is_sha(x["stderrSha256"]) and x["stderrSha256"]!=digest(b"") and type(x["stderrBytes"]) is int)
        need(AAPT2_VERSION_PREFIX_BYTES+2<=x["stderrBytes"]<=AAPT2_VERSION_PREFIX_BYTES+17 and x["versionLineVerified"] is True)
    else:
        need(type(x) is dict and set(x)==fields)
        need(is_sha(x["stdoutSha256"]) and type(x["stdoutBytes"]) is int and 0<x["stdoutBytes"]<=l and x["stderrSha256"]==digest(b""))

def fingerprint(s):
    return s.st_dev,s.st_ino,s.st_size,s.st_mtime_ns,s.st_ctime_ns,s.st_mode,s.st_uid,s.st_nlink

def read_file(path,limit,owned=True):
    path=Path(path)
    need(path.is_absolute() and not any(p.is_symlink() for p in (path,*path.parents)))
    fd=os.open(path,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
    try:
        s=os.fstat(fd)
        need(stat.S_ISREG(s.st_mode) and s.st_nlink==1 and (not owned or s.st_uid==os.getuid()) and 0<s.st_size<=limit)
        with os.fdopen(os.dup(fd),"rb") as f:b=f.read(s.st_size+1)
        end=os.fstat(fd);listed=os.stat(path,follow_symlinks=False)
        tok=fingerprint(s)
        need(len(b)==s.st_size and tok==fingerprint(end)==fingerprint(listed))
        return b,tok
    finally:os.close(fd)

def read_exact(path,limit,expected,owned=True):
    b,tok=read_file(path,limit,owned);need(digest(b)==expected);return b,tok

def pins(root):
    b,_=read_exact(PIN,16000,PIN_SHA);j=json.loads(b)
    need(type(j) is dict and set(j)=={"schema","source","rows"} and j["schema"]==1 and j["source"]=="d0c18bde135f7a9eb674ad1a1eaec3567e40676b")
    rows=j["rows"];need(type(rows) is list and len(rows)==20 and len({r["path"] for r in rows})==20)
    content={}
    for row in rows:
        path=Path(row["path"])
        need(path.parts[0]=="native-kmp" and path.parts[1:4]==("androidApp","src","main") and ".." not in path.parts and not path.is_absolute())
        target=root/Path(*path.parts[1:])
        data,_=read_exact(target,1_000_000,row["sha256"])
        need(len(data)==row["bytes"] and hashlib.sha1(b"blob "+str(len(data)).encode()+b"\0"+data).hexdigest()==row["gitBlob"])
        content[row["path"]]=data
    need(sum(r["kind"]=="PNG" for r in rows)==15 and sum(r["kind"]=="XML" for r in rows)==4 and sum(r["kind"]=="manifest" for r in rows)==1)
    read_exact(PARSER,32_000,PARSER_SHA);read_exact(DECODER,32_000,DECODER_SHA)
    return rows,content

def tool(path,sdk,expected_rel):
    p=Path(path);need(p==sdk/expected_rel and p.is_absolute())
    real=p.resolve(strict=True)
    need(real.is_relative_to(sdk) and real.name==p.name)
    if expected_rel=="build-tools/35.0.0/aapt2":
        need(real==p)
    else:
        # Only the installed cmdline-tools/latest alias may resolve to a
        # canonical version directory within the same SDK package.
        need(real.parent.name=="bin" and real.parent.parent.parent==sdk/"cmdline-tools")
    need(os.access(real,os.X_OK));b,tok=read_file(real,100_000_000,owned=False)
    props=real.parent/"source.properties" if real.name=="aapt2" else real.parent.parent/"source.properties"
    prop,ptok=read_file(props,65536,owned=False)
    if real.name=="aapt2":need(b"Pkg.Revision=35.0.0" in prop.splitlines())
    else:need(any(x.startswith(b"Pkg.Revision=") for x in prop.splitlines()))
    return real,digest(b),tok,props,digest(prop),ptok

def limited_capture(argv,env,output_limit,seconds=35):
    # Drain stdout and stderr concurrently with a real byte cap and wall
    # deadline. Popen.communicate / subprocess.run PIPE is not bounded.
    need(type(argv) is list and argv and type(output_limit) is int and 0<output_limit<=8*1024*1024)
    child=subprocess.Popen(argv,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.PIPE,env=env,
        shell=False,start_new_session=True,close_fds=True)
    end=time.monotonic()+seconds
    try:
        with selectors.DefaultSelector() as sel:
            for pipe,limit in ((child.stdout,output_limit),(child.stderr,65536)):
                sel.register(pipe,selectors.EVENT_READ,(bytearray(),limit))
            selected={key.fileobj:key.data[0] for key in sel.get_map().values()}
            while sel.get_map():
                left=end-time.monotonic();need(left>0)
                ready=sel.select(left);need(bool(ready))
                for key,_ in ready:
                    buf,maximum=key.data
                    b=os.read(key.fd,min(65536,maximum-len(buf)+1))
                    if not b:sel.unregister(key.fileobj)
                    else:buf.extend(b);need(len(buf)<=maximum)
            left=end-time.monotonic();need(left>0)
            rc=child.wait(timeout=left)
            out,err=map(bytes,(selected[child.stdout],selected[child.stderr]))
            return rc,out,err
    finally:
        if child.returncode is None:
            try:os.killpg(child.pid,signal.SIGKILL)
            except ProcessLookupError:pass
            child.wait(timeout=5)
        child.stdout.close();child.stderr.close()

def root_check(root,proof,identity,app,off):
    root=Path(root);proof=Path(proof);app=Path(app)
    need(root==Path(os.environ["GITHUB_WORKSPACE"])/"native-kmp" and root.is_absolute() and app==root/APK_REL)
    need(proof==Path(os.environ["RUNNER_TEMP"])/"hypou-combined-final-proof" and proof.is_absolute())
    need(all(p.is_dir() and not any(q.is_symlink() for q in (p,*p.parents)) and p.stat().st_uid==os.getuid() for p in (root,proof)))
    need(all(identity.get(k) is False for k in ("provider","staging","physical","production")))
    need(identity.get("source")==os.environ["GITHUB_SHA"] and identity.get("runId")==os.environ["GITHUB_RUN_ID"] and identity.get("runAttempt")==os.environ["GITHUB_RUN_ATTEMPT"]=="1")
    need(os.environ["GITHUB_REPOSITORY"]=="apphypou/hypou" and os.environ["GITHUB_REF"]=="refs/heads/kmp-native/android-sdk36-stage-b2-software-smoke-v1")
    need(off.get("scope")=="ordinary-android-compile-off" and off.get("manifestVerified") is True)
    need(is_sha(off.get("apkSha256")) and is_sha(off.get("manifestSha256")))
    off_bytes,_=read_file(proof/"selection-off.json",2_000_000)
    need(json.loads(off_bytes)==off)
    return digest(off_bytes)

def bind(root,proof,identity,app,off,analyzer,aapt2,phase):
    """Return receipt only after all compiled checks. Caller passes absolute
    root/app paths from exact existing ordinary OFF assembly, no user inputs."""
    root=Path(root);proof=Path(proof);app=Path(app)
    def report(label):
        # A diagnostic callback can never mask the original gate exception
        # or change a successful gate. Fixed names only; no other values.
        if label in PHASES:
            try:phase(label)
            except Exception:pass
    report("LAUNCHER_ROOT_ADMISSION")
    offsha=root_check(root,proof,identity,app,off)
    report("LAUNCHER_SOURCE_PINS")
    rows,src=pins(root)
    report("LAUNCHER_PARSER_LOAD")
    gate=runpy.run_path(str(PARSER),run_name="_launcher_compiled_gate")
    report("LAUNCHER_OWNED_APK")
    apk,tok=read_exact(app,MAX_APK,off["apkSha256"])
    report("LAUNCHER_SDK_ROOT")
    sdk=Path(os.environ["ANDROID_HOME"]).resolve(strict=True)
    report("LAUNCHER_SDK_AAPT2")
    aa=tool(Path(aapt2),sdk,"build-tools/35.0.0/aapt2")
    report("LAUNCHER_SDK_ANALYZER")
    az=tool(Path(analyzer),sdk,"cmdline-tools/latest/bin/apkanalyzer")
    report("LAUNCHER_JAVA")
    java_home=Path(os.environ["JAVA_HOME"]).resolve(strict=True)
    need((java_home/"bin/java").is_file())
    outputs={}
    report("LAUNCHER_TEMP_CREATE")
    with tempfile.TemporaryDirectory(prefix="launcher-",dir=proof) as tmp:
        work=Path(tmp);need(stat.S_IMODE(work.stat().st_mode)==0o700)
        report("LAUNCHER_COPY_BIND")
        copy=work/"app.apk"
        fd=os.open(copy,os.O_WRONLY|os.O_NOFOLLOW|os.O_CREAT|os.O_EXCL|os.O_CLOEXEC,0o400)
        with os.fdopen(fd,"wb") as f:f.write(apk)
        _,copytok=read_exact(copy,MAX_APK,off["apkSha256"])
        env={"PATH":"/usr/bin:/bin","JAVA_HOME":str(java_home),"ANDROID_HOME":str(sdk),"ANDROID_SDK_ROOT":str(sdk),
             "HOME":str(work),"TMPDIR":str(work),"LC_ALL":"C","LANG":"C"}
        def stable():
            need(read_exact(app,MAX_APK,off["apkSha256"])[1]==tok)
            need(read_exact(copy,MAX_APK,off["apkSha256"])[1]==copytok)
            for real,sha,t,props,psha,pt in (aa,az):
                need(read_exact(real,100_000_000,sha,owned=False)[1]==t and read_exact(props,65536,psha,owned=False)[1]==pt)
            need(root_check(root,proof,identity,app,off)==offsha)
        def run(label,argv):
            need(label in COMMANDS and label not in outputs)
            report("LAUNCHER_"+PHASE_COMMANDS[label]+"_PRE")
            stable()
            report("LAUNCHER_"+PHASE_COMMANDS[label]+"_CAPTURE")
            rc,out,err=limited_capture(argv,env,COMMANDS[label])
            report("LAUNCHER_"+PHASE_COMMANDS[label]+"_POST")
            stable()
            report("LAUNCHER_"+PHASE_COMMANDS[label]+"_EXIT")
            accepted,outputs[label]=command_output(label,rc,out,err)
            report("LAUNCHER_"+PHASE_COMMANDS[label]+"_UTF8")
            return accepted.decode("utf-8","strict")
        run("aapt2Version",[str(aa[0]),"version"])
        table=run("resourceTable",[str(aa[0]),"dump","resources",str(copy)])
        report("LAUNCHER_RESOURCE_TABLE_PARSE")
        ids,files=gate["table"](table)
        report("LAUNCHER_ZIP_MEMBERS")
        gate["verify_zip_members"](apk,off["apkSha256"],files.values())
        def x(label,path):
            # Actual member path comes from parsed table (or fixed manifest).
            need(path=="AndroidManifest.xml" or path in files.values())
            return run(label,[str(aa[0]),"dump","xmltree","--file",path,str(copy)])
        typed=x("typedManifest","AndroidManifest.xml")
        pm=run("analyzerManifest",[str(az[0]),"manifest","print",str(copy)])
        report("LAUNCHER_MANIFEST_SHA")
        need(digest(pm.encode())==off["manifestSha256"])
        report("LAUNCHER_MANIFEST_PROJECTION")
        gate["manifest_projection"](pm,ids)
        adaptive=x("adaptiveIcon",files[(gate["ICON"],"anydpi-v26")])
        rnd=x("adaptiveRound",files[(gate["ROUND"],"anydpi-v26")])
        wrap=x("adaptiveInset",files[(gate["WRAP"],"default")])
        report("LAUNCHER_TYPED_CLOSURE")
        gate["verify_xml"](ids,typed,adaptive,rnd,wrap)
        report("LAUNCHER_PIXELS")
        with ZipFile(io.BytesIO(apk)) as z:gate["verify_pixels"](files,rows,src.__getitem__,z.read)
        report("LAUNCHER_FINAL_STABLE")
        stable()
        report("LAUNCHER_FINAL_SOURCE")
        need(pins(root)[1]==src and set(outputs)==set(COMMANDS))
        report("LAUNCHER_PRIVATE_CLEANUP")
    need(not work.exists() and read_exact(app,MAX_APK,off["apkSha256"])[1]==tok and root_check(root,proof,identity,app,off)==offsha)
    report("LAUNCHER_FINAL_RECEIPT")
    return {"schema":1,"scope":SCOPE,"source":identity["source"],"runId":identity["runId"],"runAttempt":identity["runAttempt"],
        "apkSha256":off["apkSha256"],"manifestXmlSha256":off["manifestSha256"],"offReceiptSha256":offsha,
        "pinSha256":PIN_SHA,"parserSha256":PARSER_SHA,"decoderSha256":DECODER_SHA,"aapt2Sha256":aa[1],"aapt2PackageSha256":aa[4],
        "apkanalyzerSha256":az[1],"apkanalyzerPackageSha256":az[4],"commands":outputs,
        "verifiedPng":15,"verifiedAdaptive":2,"verifiedInset":1,"verifiedColor":1,"allDensityFallbacks":True,
        "sourceClosureVerified":True,"typedReferencesVerified":True,"decodedSamplePixelsVerified":True,"privateCopyRemoved":True,
        "launcherVisualDevice":False,"provider":False,"production":False}

def check(root,proof,identity,app,off,r):
    root=Path(root);app=Path(app)
    offsha=root_check(root,proof,identity,app,off);read_exact(app,MAX_APK,off["apkSha256"]);pins(root)
    scalar={"schema":1,"scope":SCOPE,"source":identity["source"],"runId":identity["runId"],"runAttempt":identity["runAttempt"],
        "apkSha256":off["apkSha256"],"manifestXmlSha256":off["manifestSha256"],"offReceiptSha256":offsha,"pinSha256":PIN_SHA,
        "parserSha256":PARSER_SHA,"decoderSha256":DECODER_SHA,"verifiedPng":15,"verifiedAdaptive":2,"verifiedInset":1,"verifiedColor":1,
        "allDensityFallbacks":True,"sourceClosureVerified":True,"typedReferencesVerified":True,"decodedSamplePixelsVerified":True,
        "privateCopyRemoved":True,"launcherVisualDevice":False,"provider":False,"production":False}
    hashes={"aapt2Sha256","aapt2PackageSha256","apkanalyzerSha256","apkanalyzerPackageSha256"}
    need(type(r) is dict and set(r)==set(scalar)|hashes|{"commands"})
    need(all(type(r[k]) is type(v) and r[k]==v for k,v in scalar.items()) and all(is_sha(r[k]) for k in hashes))
    c=r["commands"];need(type(c) is dict and set(c)==set(COMMANDS))
    for label,l in COMMANDS.items():
        check_command_receipt(label,l,c[label])
    need(c["analyzerManifest"]["stdoutSha256"]==off["manifestSha256"])
    return True
