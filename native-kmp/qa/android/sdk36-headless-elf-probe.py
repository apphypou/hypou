"""Held, read-only installed SDK no-cache ELF closure probe. No emulator main/AVD,
SDK manager, download, package install, privilege, device, provider or runtime.
Only the exact preinstalled official launcher and x86_64 headless engine are
inspected. Every possible candidate is validated before the trusted system
ELF loader --inhibit-cache --list mode maps dependencies (no program main).
Unknown/absent/install-required/ambiguous dependencies fail closed.
"""
import os,sys,re,stat,struct,hashlib,json,itertools,selectors,subprocess,time
from pathlib import Path
from xml.etree import ElementTree as ET

SDK=Path("/usr/local/lib/android/sdk")
ANCHOR="70ea2453f2df274f99f139ccdb4747a87ffa81ce"
LOADER_ALIAS=Path("/lib64/ld-linux-x86-64.so.2")
LOADER_CANON=Path("/usr/lib/x86_64-linux-gnu/ld-linux-x86-64.so.2")
SYSTEM_ROOT=Path("/usr/lib/x86_64-linux-gnu")
SONAME=re.compile(r"[A-Za-z0-9_.+-]{1,128}\Z")
HEX=re.compile(r"[0-9a-f]{64}\Z")
SHA1=re.compile(r"[0-9a-f]{40}\Z")
RUN=re.compile(r"[1-9][0-9]{0,20}\Z")
ADDR=r"0x[0-9a-fA-F]{1,16}"
MAX_FILE=268435456
MAX_TOTAL=1_300_000_000
MAX_LIST=65536
MAX_ERR=16384
CATEGORIES=frozenset(("SDK_ROOT_HELD","EMULATOR_NOT_PREINSTALLED","SDK_METADATA_HELD","ELF_HELD",
    "TRUSTED_LOADER_HELD","LOADER_UNRESOLVED","LOADER_OUTPUT_HELD","LIBRARY_PATH_HELD",
    "CLOSURE_AMBIGUOUS","CLOSURE_INCOMPLETE","FILE_CHANGED","BUDGET_HELD","ENVIRONMENT_HELD",
    "RUNNER_PROVENANCE_HELD","STATIC_CANDIDATE_HELD","LOADER_DIAGNOSTICS_HELD"))
class Held(ValueError):
    def __init__(self,category):
        super().__init__("HELD")
        self.category=category if category in CATEGORIES else "ELF_HELD"
def need(x,category="ELF_HELD"):
    if not x:raise Held(category)
def strict_bytes(read,off,n,size):
    need(type(off) is int and type(n) is int and 0<=off<=size and 0<=n<=size-off)
    b=read(off,n);need(type(b) is bytes and len(b)==n);return b
def cstring(data,off,cap=512):
    need(type(off) is int and 0<=off<len(data))
    end=data.find(b"\0",off,min(len(data),off+cap+1));need(off<end)
    try:v=data[off:end].decode("ascii")
    except UnicodeError:raise Held("ELF_HELD")
    need(all(32<=ord(c)<=126 for c in v));return v
def parse_elf(read,size,exec_required=False):
    """Pure bounded ELF64 LE x86_64 program-header/dynamic string reader.
    No arbitrary executable invocation or section-table assumptions."""
    need(type(size) is int and 64<=size<=MAX_FILE)
    h=struct.unpack("<16sHHIQQQIHHHHHH",strict_bytes(read,0,64,size))
    ident,etype,machine,version,entry,phoff,shoff,flags,ehsize,phentsize,phnum,_,_,_=h
    need(ident[:7]==b"\x7fELF\x02\x01\x01" and ident[7] in (0,3) and ident[8]==0 and ident[9:]==b"\0"*7)
    need(etype in (2,3) and machine==62 and version==1 and ehsize==64 and phentsize==56 and 1<=phnum<=256 and flags==0)
    pbytes=strict_bytes(read,phoff,phentsize*phnum,size);loads=[];dyn=[];interp=[]
    for i in range(phnum):
        ptype,pflags,poff,va,pa,filesz,memsz,align=struct.unpack_from("<IIQQQQQQ",pbytes,i*56)
        need(poff<=size and filesz<=size-poff and memsz<=2**63 and va<=2**64-1-memsz)
        if ptype==1: # PT_LOAD
            need(filesz<=memsz and (align in (0,1) or (align&(align-1))==0))
            loads.append((poff,va,filesz))
        elif ptype==2:dyn.append((poff,filesz))
        elif ptype==3:
            need(1<filesz<=256)
            b=strict_bytes(read,poff,filesz,size);need(b.endswith(b"\0") and b.count(b"\0")==1)
            interp.append(b[:-1].decode("ascii"))
    need(loads and len(dyn)==1 and len(interp)<=1)
    if exec_required:need(interp==[str(LOADER_ALIAS)] and entry>0)
    elif interp:need(interp==[str(LOADER_ALIAS)])
    off,n=dyn[0];need(16<=n<=65536 and n%16==0)
    d=strict_bytes(read,off,n,size);entries=[];done=False
    for i in range(0,n,16):
        tag,val=struct.unpack_from("<qQ",d,i)
        if tag==0:
            need(val==0);done=True;continue
        need(not done)
        entries.append((tag,val))
    need(done)
    def single(tag,required):
        a=[v for k,v in entries if k==tag]
        need(len(a)==1 if required else len(a)<=1)
        return a[0] if a else None
    addr=single(5,True);sz=single(10,True)
    need(1<=sz<=16_777_216 and addr<=2**64-1-sz)
    matches=[poff+addr-va for poff,va,filesz in loads if va<=addr and addr-va<=filesz and sz<=filesz-(addr-va)]
    need(len(matches)==1)
    strings=strict_bytes(read,matches[0],sz,size);need(strings[0]==0)
    needed=[cstring(strings,v,128) for tag,v in entries if tag==1]
    need(len(needed)<=128 and len(needed)==len(set(needed)) and all(SONAME.fullmatch(x) for x in needed))
    son=single(14,False);soname=None if son is None else cstring(strings,son,128)
    need(soname is None or SONAME.fullmatch(soname))
    rp=single(15,False);run=single(29,False);need(not(rp is not None and run is not None))
    rpath=None if rp is None and run is None else cstring(strings,rp if rp is not None else run,1024)
    # Audit/filter/auxiliary tags can introduce libraries outside DT_NEEDED.
    need(not any(k in (0x6ffffefb,0x6ffffefc,0x7ffffffd,0x7fffffff) for k,_ in entries))
    return {"needed":tuple(needed),"soname":soname,"rpath":rpath,"interp":interp[0] if interp else None}

def text_lines(raw,cap=MAX_LIST):
    need(type(raw) is bytes and 0<len(raw)<=cap and raw.endswith(b"\n"),"LOADER_OUTPUT_HELD")
    need(all(c==9 or c==10 or 32<=c<=126 for c in raw),"LOADER_OUTPUT_HELD")
    lines=raw.decode("ascii").split("\n")[:-1]
    need(1<=len(lines)<=256 and all(0<len(l)<=1024 for l in lines),"LOADER_OUTPUT_HELD")
    return lines
def parse_loader(raw):
    """Strict actual glibc --list shape, no raw addresses/paths in output."""
    rows={};vdso=False;loader=False
    for line in text_lines(raw):
        v=re.fullmatch(r"[ \t]+linux-vdso\.so\.1[ \t]+\("+ADDR+r"\)",line)
        if v:
            need(not vdso,"LOADER_OUTPUT_HELD");vdso=True;continue
        direct=re.fullmatch(r"[ \t]+(/(?:lib64|lib/x86_64-linux-gnu|usr/lib/x86_64-linux-gnu)/ld-linux-x86-64\.so\.2)[ \t]+\("+ADDR+r"\)",line)
        if direct:
            need(not loader,"LOADER_OUTPUT_HELD");loader=True;rows["ld-linux-x86-64.so.2"]=direct.group(1);continue
        m=re.fullmatch(r"[ \t]+([A-Za-z0-9_.+-]{1,128})[ \t]+=>[ \t]+(/[A-Za-z0-9_./+-]{1,512})[ \t]+\("+ADDR+r"\)",line)
        need(m is not None,"LOADER_OUTPUT_HELD")
        name,path=m.groups()
        need(name not in rows and all(x not in (".","..","") for x in path.split("/")[1:]),"LOADER_OUTPUT_HELD")
        if name=="ld-linux-x86-64.so.2":
            need(not loader and path in (str(LOADER_ALIAS),str(LOADER_CANON),"/lib/x86_64-linux-gnu/ld-linux-x86-64.so.2"),"LOADER_OUTPUT_HELD")
            loader=True
        rows[name]=path
    need(vdso and loader and 1<=len(rows)<=192,"LOADER_OUTPUT_HELD")
    return rows

def exact_reachable(root_info,infos):
    """All loader-listed real dependencies must be reachable via DT_NEEDED,
    with only the trusted loader intrinsic additionally permitted."""
    seen=set();todo=list(root_info["needed"])
    while todo:
        k=todo.pop()
        if k in seen:continue
        need(k in infos,"CLOSURE_INCOMPLETE")
        seen.add(k);need(len(seen)<=192,"CLOSURE_INCOMPLETE")
        son=infos[k]["soname"];need(son==k,"CLOSURE_INCOMPLETE")
        todo.extend(infos[k]["needed"])
    need(set(infos)==seen|{"ld-linux-x86-64.so.2"},"CLOSURE_INCOMPLETE")
    return seen

def pure_profiles(dirs):
    """Order-insensitive proof across complete fixed SDK source profiles:
    pre-Vulkan and current Vulkan. If shadowing changes mapping, HOLD."""
    need(type(dirs) is tuple and len(dirs) in (3,4) and len(set(dirs))==len(dirs),"LIBRARY_PATH_HELD")
    need(tuple(x.rsplit("/",1)[-1] for x in dirs[:3])==("lib64","gles_swiftshader","libstdc++"),"LIBRARY_PATH_HELD")
    if len(dirs)==4:need(dirs[3].rsplit("/",1)[-1]=="vulkan","LIBRARY_PATH_HELD")
    return tuple(itertools.permutations(dirs[:3]))+(tuple(itertools.permutations(dirs)) if len(dirs)==4 else ())

def compare_closures(closures):
    need(type(closures) is list and bool(closures),"CLOSURE_AMBIGUOUS")
    first=closures[0]
    need(all(type(c) is dict and c==first for c in closures),"CLOSURE_AMBIGUOUS")
    return first

def file_sig(st):return (st.st_dev,st.st_ino,st.st_mode,st.st_uid,st.st_size,st.st_mtime_ns,st.st_ctime_ns)
def trusted_regular(st,system):
    need(stat.S_ISREG(st.st_mode) and not(st.st_mode&(stat.S_ISUID|stat.S_ISGID|0o022))
        and st.st_uid in ((0,) if system else (0,os.getuid())),"LIBRARY_PATH_HELD")
def contained(p,root):return p==root or root in p.parents
def alias_origin_allowed(raw,canonical,resolved_parent):
    # glibc DSO l_origin uses the directory spelling of its realname. A
    # cross-parent alias could shift $ORIGIN relative resolution. Permit only
    # identical canonical parent, except the exact intrinsic system loader
    # aliases whose ELF is independently required to have no RPATH/NEEDED.
    intrinsic=canonical==LOADER_CANON and str(raw) in (
        str(LOADER_ALIAS),str(LOADER_CANON),"/lib/x86_64-linux-gnu/ld-linux-x86-64.so.2")
    return intrinsic or resolved_parent==canonical.parent
def canonical_path(raw,sdk_root,system_only=False):
    p=Path(raw);need(p.is_absolute(),"LIBRARY_PATH_HELD")
    try:q=p.resolve(strict=True)
    except (OSError,RuntimeError):raise Held("LIBRARY_PATH_HELD")
    system=contained(q,SYSTEM_ROOT)
    need(system or (not system_only and contained(q,sdk_root)),"LIBRARY_PATH_HELD")
    need(alias_origin_allowed(p,q,p.parent.resolve(strict=True)),"LIBRARY_PATH_HELD")
    return q,system

class Inspector:
    def __init__(self,deadline):self.deadline=deadline;self.total=0;self.cache={}
    def remain(self):
        x=self.deadline-time.monotonic();need(x>0,"BUDGET_HELD");return x
    def inspect(self,p,system=False,exe=False):
        self.remain()
        if p in self.cache:
            value,sig=self.cache[p];need(file_sig(p.lstat())==sig,"FILE_CHANGED")
            if exe:need(value["elf"]["interp"]==str(LOADER_ALIAS),"ELF_HELD")
            return value
        pre=p.lstat();trusted_regular(pre,system);need(64<=pre.st_size<=MAX_FILE)
        need(self.total+pre.st_size<=MAX_TOTAL,"BUDGET_HELD")
        fd=os.open(p,os.O_RDONLY|os.O_CLOEXEC|os.O_NOFOLLOW|os.O_NONBLOCK)
        try:
            st=os.fstat(fd);need(file_sig(st)==file_sig(pre),"FILE_CHANGED")
            info=parse_elf(lambda off,n:os.pread(fd,n,off),st.st_size,exe)
            h=hashlib.sha256();offset=0
            while offset<st.st_size:
                self.remain();b=os.pread(fd,min(1_048_576,st.st_size-offset),offset);need(bool(b),"FILE_CHANGED")
                offset+=len(b);h.update(b)
            need(file_sig(os.fstat(fd))==file_sig(st)==file_sig(p.lstat()),"FILE_CHANGED")
        finally:os.close(fd)
        self.total+=pre.st_size
        value={"sha":h.hexdigest(),"elf":info,"system":system}
        self.cache[p]=(value,file_sig(pre));return value
    def recheck(self):
        # Rehash every exact mapped file after the last dependency probe.
        # Same total cap as initial read, never accept a changed closure.
        for p,(value,sig) in self.cache.items():
            self.remain();need(file_sig(p.lstat())==sig,"FILE_CHANGED")
            fd=os.open(p,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
            try:
                need(file_sig(os.fstat(fd))==sig,"FILE_CHANGED")
                h=hashlib.sha256();offset=0;size=sig[4]
                while offset<size:
                    self.remain();b=os.pread(fd,min(1_048_576,size-offset),offset);need(bool(b),"FILE_CHANGED")
                    offset+=len(b);h.update(b)
                need(h.hexdigest()==value["sha"] and file_sig(os.fstat(fd))==file_sig(p.lstat())==sig,"FILE_CHANGED")
            finally:os.close(fd)

def trusted_metadata(p,limit):
    st=p.lstat();trusted_regular(st,False);need(0<st.st_size<=limit,"SDK_METADATA_HELD")
    fd=os.open(p,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
    try:
        need(file_sig(os.fstat(fd))==file_sig(st),"FILE_CHANGED")
        b=bytearray()
        while len(b)<st.st_size:
            chunk=os.read(fd,st.st_size-len(b));need(bool(chunk),"FILE_CHANGED");b.extend(chunk)
        need(file_sig(os.fstat(fd))==file_sig(p.lstat())==file_sig(st),"FILE_CHANGED")
        return bytes(b)
    finally:os.close(fd)

def metadata(root):
    raw=trusted_metadata(root/"source.properties",65536);props={}
    for line in raw.decode("ascii").splitlines():
        if not line or line.startswith("#"):continue
        k,sep,v=line.partition("=");need(sep=="=" and re.fullmatch(r"[A-Za-z0-9_.-]+",k) and k not in props,"SDK_METADATA_HELD");props[k]=v
    rev=props.get("Pkg.Revision","")
    need(re.fullmatch(r"[1-9][0-9]{0,3}(?:\.[0-9]{1,5}){1,2}",rev) and props.get("Pkg.Desc")=="Android Emulator","SDK_METADATA_HELD")
    xml=trusted_metadata(root/"package.xml",65536)
    need(b"<!DOCTYPE" not in xml.upper() and b"<!ENTITY" not in xml.upper(),"SDK_METADATA_HELD")
    doc=ET.fromstring(xml);loc=[x for x in doc.iter() if x.tag.split("}")[-1]=="localPackage"]
    need(len(loc)==1 and loc[0].get("path")=="emulator" and loc[0].get("obsolete") not in ("true","1"),"SDK_METADATA_HELD")
    rv=[x for x in loc[0] if x.tag.split("}")[-1]=="revision"];need(len(rv)==1,"SDK_METADATA_HELD")
    out={}
    for v in rv[0]:
        k=v.tag.split("}")[-1];need(k in ("major","minor","micro") and k not in out and type(v.text) is str and re.fullmatch(r"[0-9]{1,5}",v.text),"SDK_METADATA_HELD");out[k]=int(v.text)
    components=[int(v) for v in rev.split(".")];components+=([0]*(3-len(components)))
    need("major" in out and [out.get(k,0) for k in ("major","minor","micro")]==components,"SDK_METADATA_HELD")
    return {"revision":rev,"propertiesSha256":hashlib.sha256(raw).hexdigest(),"packageXmlSha256":hashlib.sha256(xml).hexdigest()}

def clean_env():
    # Root's future fresh runner must not have launcher or dynamic-linker
    # environment overrides. We never alter host env or system configuration.
    names=("LD_LIBRARY_PATH","LD_PRELOAD","LD_AUDIT","GLIBC_TUNABLES","ANDROID_EMULATOR_USE_SYSTEM_LIBS",
           "ANDROID_EMULATOR_LAUNCHER_DIR","ANDROID_PRODUCT_OUT","ANDROID_BUILD_TOP","ANDROID_EMULATOR_DEBUG")
    need(not any(os.environ.get(k) for k in names) and not any(k.startswith("LD_") and v for k,v in os.environ.items()),"ENVIRONMENT_HELD")
    q=Path("/etc/ld.so.preload")
    if q.exists() or q.is_symlink():
        s=q.lstat();trusted_regular(s,True);need(s.st_size==0,"ENVIRONMENT_HELD")
    return {"LC_ALL":"C","LANG":"C","PATH":"/usr/bin:/bin"}

def capture_raw(args,env,inspector):
    # Only callers below build fixed arguments for trusted root-owned glibc.
    end=time.monotonic()+min(3.0,inspector.remain())
    p=subprocess.Popen(args,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.PIPE,env=env)
    buffers={p.stdout:bytearray(),p.stderr:bytearray()}
    limits={p.stdout:MAX_LIST,p.stderr:MAX_ERR}
    try:
        with selectors.DefaultSelector() as sel:
            for f in buffers:sel.register(f,selectors.EVENT_READ)
            while sel.get_map():
                left=end-time.monotonic();need(left>0,"BUDGET_HELD")
                events=sel.select(left);need(bool(events),"BUDGET_HELD")
                for key,_ in events:
                    f=key.fileobj;b=os.read(f.fileno(),4096)
                    if not b:sel.unregister(f);continue
                    buffers[f].extend(b);need(len(buffers[f])<=limits[f],"LOADER_OUTPUT_HELD")
        left=end-time.monotonic();need(left>0,"BUDGET_HELD")
        rc=p.wait(timeout=left)
        stdout=bytes(buffers[p.stdout]);stderr=bytes(buffers[p.stderr])
        return rc,stdout,stderr
    except subprocess.TimeoutExpired:raise Held("BUDGET_HELD")
    finally:
        if p.poll() is None:
            p.kill();p.wait(timeout=3)
        for f in buffers:f.close()

def capture_list(loader,target,profile,env,inspector):
    # Never consult ld.so.cache; the future real boot does NOT inherit this
    # diagnostic override. Only static prechecked candidates can be mapped.
    args=[str(loader),"--inhibit-cache"]
    if profile:args+=["--library-path",":".join(profile)]
    args+=["--list",str(target)]
    rc,stdout,stderr=capture_raw(args,env,inspector)
    if rc!=0 or b"=> not found" in stdout:raise Held("LOADER_UNRESOLVED")
    need(stderr==b"","LOADER_OUTPUT_HELD");return parse_loader(stdout)

def parse_loader_diagnostics(raw):
    # glibc documentation publishes these exact fields. Ignore other
    # diagnostic fields without recording them; sanitized env contains no
    # credentials. No target binary is passed to this diagnostic.
    need(type(raw) is bytes and 0<len(raw)<=MAX_LIST and raw.endswith(b"\n") and all(c==9 or c==10 or 32<=c<=126 for c in raw),"LOADER_DIAGNOSTICS_HELD")
    lines=raw.decode("ascii").split("\n")[:-1]
    need(1<=len(lines)<=2048 and all(0<len(x)<=2048 for x in lines),"LOADER_DIAGNOSTICS_HELD")
    dirs={};hw=None
    for line in lines:
        if line.startswith("path.system_dirs["):
            m=re.fullmatch(r'path\.system_dirs\[0x([0-9a-f]+)\]="(/[A-Za-z0-9_./+-]{1,256}/)"',line)
            need(m is not None,"LOADER_DIAGNOSTICS_HELD")
            i=int(m.group(1),16);need(i not in dirs,"LOADER_DIAGNOSTICS_HELD")
            dirs[i]=m.group(2).rstrip("/")
        if line.startswith("dl_hwcaps_subdirs="):
            need(hw is None,"LOADER_DIAGNOSTICS_HELD")
            m=re.fullmatch(r'dl_hwcaps_subdirs="(x86-64-v4:x86-64-v3:x86-64-v2)"',line)
            need(m is not None,"LOADER_DIAGNOSTICS_HELD");hw=m.group(1)
    allowed={"/lib","/usr/lib","/lib64","/usr/lib64","/lib/x86_64-linux-gnu","/usr/lib/x86_64-linux-gnu"}
    need(hw is not None and 1<=len(dirs)<=6 and set(dirs)==set(range(len(dirs))) and len(set(dirs.values()))==len(dirs)
         and set(dirs.values())<=allowed and bool(set(dirs.values())&{"/lib/x86_64-linux-gnu","/usr/lib/x86_64-linux-gnu"}),"LOADER_DIAGNOSTICS_HELD")
    return tuple(dirs[i] for i in range(len(dirs))),tuple(hw.split(":"))

def mountpoint_text(raw):
    # Linux mountinfo escapes exactly these four bytes. Decode rather than
    # silently dropping an escaped nested mount that can cover an SDK DSO.
    escapes={"040":" ","011":"\t","012":"\n","134":"\\"}
    out=[];i=0
    while i<len(raw):
        if raw[i]=="\\":
            key=raw[i+1:i+4];need(key in escapes,"RUNNER_PROVENANCE_HELD")
            out.append(escapes[key]);i+=4
        else:
            need(raw[i]!="\0","RUNNER_PROVENANCE_HELD");out.append(raw[i]);i+=1
    v="".join(out)
    need(v=="/" or (v.startswith("/") and all(x not in ("",".","..") for x in v.split("/")[1:])),"RUNNER_PROVENANCE_HELD")
    return Path(v)
def no_nested_trusted_mounts(mounts,sdk):
    roots=(sdk,SYSTEM_ROOT,Path("/usr/lib"),Path("/usr/lib64"),Path("/lib"),Path("/lib64"))
    need(not any(p!=Path("/") and any(contained(p,r) for r in roots) for p,_ in mounts),"RUNNER_PROVENANCE_HELD")
def local_runner_provenance(sdk):
    # Workflow separately pins official hosted runner context/image; this
    # independent read-only check refuses a changed/unknown image or SDK
    # mounted from another workspace/network filesystem. No secrets printed.
    need(os.environ.get("HYPOU_PROBE_RUNNER_ENVIRONMENT")=="github-hosted"
         and os.environ.get("RUNNER_OS")=="Linux" and os.environ.get("RUNNER_ARCH")=="X64"
         and os.environ.get("ImageOS")=="ubuntu24" and os.environ.get("ImageVersion")=="20261129.29","RUNNER_PROVENANCE_HELD")
    workspace=Path(os.environ.get("GITHUB_WORKSPACE","")).resolve(strict=True)
    need(workspace==Path("/home/runner/work/hypou/hypou") and not contained(sdk,workspace),"RUNNER_PROVENANCE_HELD")
    path=Path("/proc/self/mountinfo")
    with path.open("rb") as f:raw=f.read(262145)
    need(0<len(raw)<=262144 and raw.endswith(b"\n"),"RUNNER_PROVENANCE_HELD")
    mounts=[]
    for line in raw.decode("ascii").splitlines():
        left,sep,right=line.partition(" - ");a=left.split();b=right.split()
        need(sep and len(a)>=6 and len(b)>=3,"RUNNER_PROVENANCE_HELD")
        mounts.append((mountpoint_text(a[4]),b[0]))
    no_nested_trusted_mounts(mounts,sdk)
    for target in (sdk,LOADER_CANON,SYSTEM_ROOT,workspace):
        matches=[(len(p.parts),p,fs) for p,fs in mounts if contained(target,p)]
        need(matches,"RUNNER_PROVENANCE_HELD")
        top=max(x[0] for x in matches);chosen=[(p,f) for n,p,f in matches if n==top]
        need(len(chosen)==1 and chosen[0][1] in ("ext4","xfs","btrfs"),"RUNNER_PROVENANCE_HELD")
        # SDK and system libraries must come from the ordinary VM root image,
        # not a separate custom/mounted volume over their path.
        if target!=workspace:need(chosen[0][0]==Path("/"),"RUNNER_PROVENANCE_HELD")
    return {"githubHosted":True,"imageOS":"ubuntu24","imageVersion":"20261129.29","knownLocalFilesystem":True,"sdkAndSystemOnRootImage":True,"noNestedTrustedMounts":True}

def probe_directory(path,root,system_dirs):
    # Exact prechecked candidate dirs; no glob of filesystem or private mount.
    p=Path(path)
    if not p.exists() and not p.is_symlink():return None
    q=p.resolve(strict=True)
    allowed=contained(q,root) or contained(q,SYSTEM_ROOT) or q in system_dirs
    need(allowed and q.is_dir(),"STATIC_CANDIDATE_HELD")
    st=q.stat();need(st.st_uid in (0,os.getuid()) and not(st.st_mode&0o022),"STATIC_CANDIDATE_HELD")
    return q

def prechecked_candidates(root_info,target,root,profiles,diagnostics,inspector):
    """Before any target loader mapping: inspect every possible DT_NEEDED
    candidate in the exact no-cache built-in dirs and bounded SDK/RPATH dirs,
    including declared glibc hwcaps. Any audit/filter/unknown/ambiguity in
    candidate metadata holds. No arbitrary cache or unvalidated candidate.
    """
    system_raw,hw=diagnostics
    system_dirs={Path(x).resolve(strict=True) for x in system_raw if Path(x).exists()}
    need(SYSTEM_ROOT in system_dirs,"STATIC_CANDIDATE_HELD")
    dirs=set(system_dirs)
    for prof in profiles:
        for d in prof:
            q=probe_directory(d,root,system_dirs)
            if q is not None:dirs.add(q)
    for p in check_rpath(root_info,target,root):
        q=probe_directory(p,root,system_dirs)
        if q is not None:dirs.add(q)
    names=set(root_info["needed"]);names.add("ld-linux-x86-64.so.2")
    candidates={};done=set()
    while True:
        inspector.remain()
        need(1<=len(names)<=192 and 1<=len(dirs)<=40,"STATIC_CANDIDATE_HELD")
        expanded=set(dirs)
        for d in dirs:
            for cap in hw:
                q=probe_directory(d/"glibc-hwcaps"/cap,root,system_dirs)
                if q is not None:expanded.add(q)
        need(len(expanded)<=96,"STATIC_CANDIDATE_HELD")
        pending=[(name,d) for name in sorted(names) for d in sorted(expanded) if (name,d) not in done]
        if not pending:break
        for name,d in pending:
            inspector.remain();done.add((name,d))
            raw=d/name
            if not raw.exists() and not raw.is_symlink():continue
            p,system=canonical_path(str(raw),root/"lib64")
            if name=="ld-linux-x86-64.so.2":need(system and p==LOADER_CANON,"TRUSTED_LOADER_HELD")
            v=inspector.inspect(p,system)
            need(v["elf"]["soname"]==name,"STATIC_CANDIDATE_HELD")
            candidates.setdefault(name,{})[p]=v["sha"]
            names.update(v["elf"]["needed"])
            for r in check_rpath(v["elf"],p,root):
                q=probe_directory(r,root,system_dirs)
                if q is not None:dirs.add(q)
            need(sum(len(x) for x in candidates.values())<=384,"STATIC_CANDIDATE_HELD")
    need(set(candidates)==names and candidates.get("ld-linux-x86-64.so.2") is not None,"STATIC_CANDIDATE_HELD")
    return candidates

def resolve_mapping(rows,root,inspector,candidates):
    resolved={}
    for name,raw in rows.items():
        p,system=canonical_path(raw,root/"lib64")
        if name=="ld-linux-x86-64.so.2":need(system and p==LOADER_CANON,"TRUSTED_LOADER_HELD")
        need(name in candidates and p in candidates[name],"STATIC_CANDIDATE_HELD")
        v=inspector.inspect(p,system)
        need(v["sha"]==candidates[name][p] and v["elf"]["soname"]==name,"CLOSURE_INCOMPLETE")
        resolved[name]=(str(p),v["sha"],v["elf"])
    return resolved

def check_rpath(info,p,root):
    raw=info["rpath"]
    if raw is None:return ()
    # No empty, cwd or arbitrary path segments. $ORIGIN-relative paths may
    # resolve inside the exact installed SDK lib64 or trusted system root.
    fields=raw.split(":");need(1<=len(fields)<=16 and all(fields),"LIBRARY_PATH_HELD")
    result=[]
    for f in fields:
        if f.startswith("$ORIGIN/"):p0=p.parent/f[len("$ORIGIN/"):]
        elif f.startswith("${ORIGIN}/"):p0=p.parent/f[len("${ORIGIN}/"):]
        elif f in ("$ORIGIN","${ORIGIN}"):p0=p.parent
        elif f.startswith("/"):p0=Path(f)
        else:raise Held("LIBRARY_PATH_HELD")
        need("$" not in str(p0) and "{" not in str(p0),"LIBRARY_PATH_HELD")
        canonical=p0.resolve(strict=False)
        need(contained(canonical,root) or contained(canonical,SYSTEM_ROOT),"LIBRARY_PATH_HELD")
        result.append(canonical)
    return tuple(result)

def closure(loader,target,root,info,profiles,env,inspector,diagnostics):
    candidates=prechecked_candidates(info,target,root,profiles,diagnostics,inspector)
    candidate_count=sum(len(x) for x in candidates.values())
    candidate_hash=hashlib.sha256(json.dumps([(name,sorted(paths.values())) for name,paths in sorted(candidates.items())],separators=(",",":")).encode()).hexdigest()
    closures=[]
    for profile in profiles:
        inspector.remain()
        rows=capture_list(loader,target,profile,env,inspector)
        values=resolve_mapping(rows,root,inspector,candidates)
        infos={k:v[2] for k,v in values.items()}
        exact_reachable(info,infos)
        for _,(path,_,elf) in values.items():check_rpath(elf,Path(path),root)
        closures.append(values)
    same=compare_closures(closures)
    normalized=[(name,sha) for name,(_,sha,_) in sorted(same.items())]
    return {"profilesVerified":len(profiles),"resolvedCount":len(same),"precheckedCandidates":candidate_count,"candidateSha256":candidate_hash,"cacheInhibited":True,
            "closureSha256":hashlib.sha256(json.dumps(normalized,separators=(",",":")).encode()).hexdigest(),
            "pulseDirectNeeded":"libpulse.so.0" in info["needed"],"pulseResolved":"libpulse.so.0" in same}

def probe():
    deadline=time.monotonic()+90
    need(os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_RUN_ATTEMPT")=="1","ENVIRONMENT_HELD")
    source=os.environ.get("GITHUB_SHA","");run=os.environ.get("GITHUB_RUN_ID","")
    need(SHA1.fullmatch(source) and RUN.fullmatch(run),"ENVIRONMENT_HELD")
    env=clean_env()
    try:root=SDK.resolve(strict=True)
    except OSError:raise Held("SDK_ROOT_HELD")
    need(root==SDK and all(Path(os.environ.get(k,"")).resolve(strict=True)==SDK for k in ("ANDROID_HOME","ANDROID_SDK_ROOT")),"SDK_ROOT_HELD")
    provenance=local_runner_provenance(root)
    emu=root/"emulator";launcher=emu/"emulator";headless=emu/"qemu/linux-x86_64/qemu-system-x86_64-headless"
    for p in (launcher,headless):
        need(p.exists(),"EMULATOR_NOT_PREINSTALLED")
        need(p.resolve(strict=True)==p and os.access(p,os.R_OK|os.X_OK),"ELF_HELD")
    m=metadata(emu)
    need(LOADER_ALIAS.resolve(strict=True)==LOADER_CANON,"TRUSTED_LOADER_HELD")
    i=Inspector(deadline)
    ld=i.inspect(LOADER_CANON,system=True)
    need(ld["elf"]["soname"]=="ld-linux-x86-64.so.2" and not ld["elf"]["needed"] and ld["elf"]["rpath"] is None,"TRUSTED_LOADER_HELD")
    l=i.inspect(launcher,exe=True);h=i.inspect(headless,exe=True)
    dirs=(emu/"lib64",emu/"lib64/gles_swiftshader",emu/"lib64/libstdc++")
    need(all(d.is_dir() and d.resolve(strict=True)==d for d in dirs),"LIBRARY_PATH_HELD")
    vk=emu/"lib64/vulkan"
    if vk.exists() or vk.is_symlink():need(vk.is_dir() and vk.resolve(strict=True)==vk,"LIBRARY_PATH_HELD");dirs=dirs+(vk,)
    profiles=pure_profiles(tuple(map(str,dirs)))
    rc,raw,err=capture_raw([str(LOADER_CANON),"--list-diagnostics"],env,i)
    need(rc==0 and err==b"","LOADER_DIAGNOSTICS_HELD");diagnostics=parse_loader_diagnostics(raw)
    first=closure(LOADER_CANON,launcher,emu,l["elf"],((),),env,i,diagnostics)
    second=closure(LOADER_CANON,headless,emu,h["elf"],profiles,env,i,diagnostics)
    i.recheck();need(metadata(emu)==m,"FILE_CHANGED")
    return {"schema":1,"scope":"preinstalled-sdk-headless-elf-closure-only","source":source,"runId":run,"anchor":ANCHOR,
            "status":"ELF_CLOSURE_RESOLVED_NO_CACHE","runnerProvenance":provenance,"sdkMetadata":m,"trustedLoaderSha256":ld["sha"],
            "launcherSha256":l["sha"],"headlessSha256":h["sha"],"launcher":first,"headless":second,
            "systemPulseCanonicalExists":Path("/usr/lib/x86_64-linux-gnu/libpulse.so.0").exists(),
            "emulatorMainExecuted":False,"guestStarted":False,"sdkDownloaded":False,"network":False,
            "privilegeChanged":False,"device":False,"provider":False,"runtimeValidated":False}

def main():
    if sys.argv[1:]!=["--probe"]:return 2
    try:out=probe()
    except Held as e:
        out={"schema":1,"scope":"preinstalled-sdk-headless-elf-closure-only","status":"HELD",
             "category":e.category,"emulatorMainExecuted":False,"guestStarted":False,"sdkDownloaded":False,
             "network":False,"privilegeChanged":False,"device":False,"provider":False,"runtimeValidated":False}
    except (OSError,ValueError,UnicodeError,KeyError,TypeError,struct.error,ET.ParseError,subprocess.SubprocessError):
        out={"schema":1,"scope":"preinstalled-sdk-headless-elf-closure-only","status":"HELD","category":"ELF_HELD",
             "emulatorMainExecuted":False,"guestStarted":False,"sdkDownloaded":False,"network":False,
             "privilegeChanged":False,"device":False,"provider":False,"runtimeValidated":False}
    # A failure still binds to the exact hosted source/run when available;
    # no fabricated identity when the environment itself is malformed.
    if out["status"]=="HELD":
        out["anchor"]=ANCHOR
        s=os.environ.get("GITHUB_SHA","");r=os.environ.get("GITHUB_RUN_ID","")
        if os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_RUN_ATTEMPT")=="1" and SHA1.fullmatch(s) and RUN.fullmatch(r):
            out["source"]=s;out["runId"]=r
    print(json.dumps(out,separators=(",",":"),sort_keys=True))
    return 0 if out["status"]=="ELF_CLOSURE_RESOLVED_NO_CACHE" else 2
if __name__=="__main__":raise SystemExit(main())
