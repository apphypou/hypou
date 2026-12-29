"""Independent nonroot subreaper for one isolated optional process-death run.
No process not descended from this supervisor is signalled. A hard driver exit
cannot bypass this independent bounded cleanup. If the supervisor/host itself
is forcibly destroyed, no cleanup/PASS receipt is synthesized.
"""
import ctypes,hashlib,importlib.util,json,os,pathlib,re,shutil,signal,stat,subprocess as sp,sys,tempfile,time
RUNNER_SHA="b7c9f8f97bd2998ebea69f484e311bd05dfc366905e29cbac72e3acf3b559c90"
COMPILE_HEAD="b7e511d7f7e7cb35e866c1c4a325d01f719b41fb"
ART=18190555996
ZIP_SHA="ca14db66f5c6167a3bd613fc4d85b6e32412618d87cf5de8a969538b519c25c1"
def need(ok):
    if not ok:raise RuntimeError("isolated supervisor held")
def digest(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def read_child(path,uid):
    try:st=path.lstat()
    except FileNotFoundError:return None,None
    need(stat.S_ISREG(st.st_mode) and st.st_uid==uid and st.st_nlink==1 and 0<st.st_size<=65536)
    fd=os.open(path,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC)
    try:
        a=os.fstat(fd);need((a.st_dev,a.st_ino,a.st_size)==(st.st_dev,st.st_ino,st.st_size))
        with os.fdopen(fd,"rb",closefd=False) as f:data=f.read(65537)
        b=os.fstat(fd);need(len(data)==st.st_size and (b.st_dev,b.st_ino,b.st_size)==(st.st_dev,st.st_ino,st.st_size))
    finally:os.close(fd)
    def unique(pairs):
        d={}
        for k,v in pairs:need(k not in d);d[k]=v
        return d
    value=json.loads(data,object_pairs_hook=unique)
    need(type(value) is dict)
    return value,hashlib.sha256(data).hexdigest()
def make_subreaper():
    libc=ctypes.CDLL(None,use_errno=True)
    # Linux prctl PR_SET_CHILD_SUBREAPER=36 / PR_GET_CHILD_SUBREAPER=37.
    need(libc.prctl(36,ctypes.c_ulong(1),0,0,0)==0)
    flag=ctypes.c_int()
    need(libc.prctl(37,ctypes.byref(flag),0,0,0)==0 and flag.value==1)
def reap():
    while True:
        try:pid,_=os.waitpid(-1,os.WNOHANG)
        except ChildProcessError:return
        if pid==0:return
def descendants(m,ns):
    rows=m.own_ns_processes(ns);me=os.getpid();by={w[0]:w for w in rows}
    need(me in by)
    live=[]
    for w in rows:
        if w[0]==me:continue
        item=w;seen=set()
        while item[5]!=me:
            need(item[5] in by and item[5] not in seen)
            seen.add(item[5]);item=by[item[5]]
        live.append(w)
    return live
def stop_residue(m,ns):
    # The child is already reaped; orphans adopted by this subreaper are exact
    # descendants of its only child, in the independently fresh namespace.
    observed=descendants(m,ns);had_residue=bool(observed)
    for sig,seconds in ((signal.SIGTERM,6),(signal.SIGKILL,8)):
        until=time.monotonic()+seconds
        while True:
            reap();rows=descendants(m,ns)
            if not rows:return had_residue
            had_residue=True
            for w in reversed(rows):m.pidfd_signal(w,sig)
            if time.monotonic()>=until:break
            time.sleep(.2)
    reap();need(not descendants(m,ns))
    return had_residue
def main(args):
    def interrupted(signum,frame):raise RuntimeError("isolated supervisor interrupted")
    signal.signal(signal.SIGTERM,interrupted);signal.signal(signal.SIGINT,interrupted);signal.signal(signal.SIGALRM,interrupted)
    need(len(args)==12)
    runner,sdk,java,temp,artifacts,driver,output=map(pathlib.Path,args[1:8]);outer_ns,uid_s,runtime_id,runtime_source=args[8:]
    uid=int(uid_s)
    need(digest(runner)==RUNNER_SHA and temp.resolve()==temp and output.parent.resolve()==output.parent and
         not output.exists() and not output.is_symlink() and re.fullmatch(r"[1-9][0-9]{0,20}",runtime_id) and
         re.fullmatch(r"[0-9a-f]{40}",runtime_source))
    spec=importlib.util.spec_from_file_location("exact_owned_runtime",runner);need(spec and spec.loader)
    m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
    ns=m.base_gate(outer_ns,uid)
    env={"PATH":"/usr/bin:/bin","LC_ALL":"C"}
    m.host_route_gate(env,ns);make_subreaper()
    child_receipt=output.parent/"child-receipt.json"
    need(not child_receipt.exists() and not child_receipt.is_symlink())
    root=pathlib.Path(tempfile.mkdtemp(prefix="hypou-process-owned-",dir=temp))
    st=root.lstat();key=(st.st_dev,st.st_ino)
    child=None;code=None;normal=False;cleanup=False;residue=False;child_data=None;child_sha=None
    try:
        child=sp.Popen(["/usr/bin/python3","-I","-B",str(runner),str(sdk),str(java),str(temp),str(artifacts),
            str(driver),str(child_receipt),outer_ns,str(uid),runtime_id,runtime_source,str(os.getpid()),str(root),str(st.st_ino)],
            env=env,stdin=sp.DEVNULL,stdout=sp.DEVNULL,stderr=sp.DEVNULL,start_new_session=True)
        code=child.wait(timeout=18*60)
    except Exception:
        normal=False
    finally:
        try:
            if child is not None and child.poll() is None:
                m.child_signal(child,signal.SIGTERM)
                try:code=child.wait(timeout=20)
                except sp.TimeoutExpired:
                    m.child_signal(child,signal.SIGKILL);code=child.wait(timeout=8)
            elif child is not None:code=child.returncode
            # Independent observation before any fallback cleanup. A nominal child
            # PASS cannot hide residue requiring emergency stop or removal.
            rows=descendants(m,ns)
            try:remaining=root.lstat()
            except FileNotFoundError:remaining=None
            was_clean=not rows and remaining is None
            residue=stop_residue(m,ns) or remaining is not None
            try:a=root.lstat()
            except FileNotFoundError:a=None
            if a is not None:
                need((a.st_dev,a.st_ino)==key and stat.S_ISDIR(a.st_mode) and
                     a.st_uid==uid and root.parent==temp and shutil.rmtree.avoids_symlink_attacks)
                signal.alarm(60)
                try:shutil.rmtree(root)
                finally:signal.alarm(0)
            need(not root.exists() and not root.is_symlink())
            reap();need(not descendants(m,ns))
            m.host_route_gate(env,ns)
            cleanup=True
            child_data,child_sha=read_child(child_receipt,uid)
            if child_data is not None:
                need(child_data.get("schema")=="hypou-offline-process-death-runtime-v1" and
                    child_data.get("runtimeRunId")==runtime_id and child_data.get("runtimeSource")==runtime_source and
                    child_data.get("compileSource")==COMPILE_HEAD and child_data.get("compileArtifactId")==ART and
                    child_data.get("compileZipSha256")==ZIP_SHA)
            normal=bool(code==0 and was_clean and not residue and child_data and
                child_data.get("passed") is True and child_data.get("outerOwnedEmulatorAndAvdCleanupVerified") is True and
                child_data.get("guestRouteWatchPassed") is True)
        except Exception:
            normal=False
    result={"schema":"hypou-offline-process-death-supervised-v1","runtimeRunId":runtime_id,"runtimeSource":runtime_source,
            "compileSource":COMPILE_HEAD,"compileArtifactId":ART,"compileZipSha256":ZIP_SHA,
            "passed":bool(normal and cleanup),"childExitCode":code,"childReceiptSha256":child_sha,
            "independentSupervisorCleanupVerified":cleanup,"emergencyResidueCleanupRequired":residue,
            "physicalDeviceTested":False,"backendTested":False,"providerTested":False}
    if child_data is not None:
        result["childPhase"]=child_data.get("phase")
        if normal and cleanup:result["verifiedChildProof"]=child_data
    with output.open("x",encoding="utf8") as f:json.dump(result,f,sort_keys=True);f.write("\n");f.flush();os.fsync(f.fileno())
    raise SystemExit(0 if normal and cleanup else 1)
if __name__=="__main__":main(sys.argv)
