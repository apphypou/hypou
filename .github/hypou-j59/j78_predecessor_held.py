"""J77 sealed disposable migrations 189–199. Exact source, per-ordinal commit and fresh independent sessions. No clients or providers."""
import os
from pathlib import Path
import control as j59
import j64_ext as ext
import j77_dependencies_adapter_held as depadapter
import j78_bridge_held as bridge78
def bridge_note78(v):
    expected=tuple("J78:199:handoff:"+k for k in bridge78.labels());ck(v in expected)
    b=v.encode("ascii")+b"\n";ck(os.write(6,b)==len(b))
import j61_control as old
import j63_meta as prior
import j76_control as controller76
import j76_capture as previous
import j77_source_held as source
import j77_typed_held as typed
import j77_legacy_invariant_held as legacy
import j77_assembly_held as a77
ck=typed.ck
ORDINALS=tuple(range(189,200))
ACTUAL_PREDECESSOR=("1dd7a7346afeb484950eedb3005c70b2a5abe4ae",53040057203,164237064278,18361247196,15360,"831fa937498eea7280032c780b0f6540d1018f5652e520a3e5ac25817c11ba23")
def local_mark(s,i,p):
    ck(type(i)is int and i in ORDINALS and p in("source","commit"))
    v=("J77:"+str(i)+":"+p).encode("ascii");s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def note(label,expected):
    ck(type(label)is str and label in expected)
    v=label.encode("ascii")+b"\n";ck(os.write(3,v)==len(v))
def list_labels(dep):
    # run() always binds the checksummed dependency transport.
    def live(st):return a77.labels(st)+dep.labels(st)
    before=["J77:188:package","J77:188:seed","J77:188:bucket"]+["J77:188:full:"+v for v in previous.labels(188)]+["J77:188:full_projection"]+["J77:188:base:"+v for v in legacy.labels(188)]+["J77:188:anchor"]+["J77:188:base:"+v for v in live(188)[len(legacy.labels(188)):]]+["J77:188:anchored"]
    for i in ORDINALS:
        p="J77:"+str(i)+":"
        before += [p+"package_pre",p+"source_admission"]+[p+"pre:"+v for v in live(i-1)]+[p+v for v in("pre_equal","source_possible","source_ack")]+[p+"post:"+v for v in live(i)]+[p+v for v in("typed_transition","dependency_transition","post_verified","commit_possible","commit_ack","package_post")]+[p+"fresh:"+v for v in live(i)]+[p+"fresh_verified",p+"done"]
    ck(len(before)==len(set(before))and all(type(x)is str and x.startswith("J77:")and len(x.encode("ascii"))<=130 for x in before))
    return tuple(before)
def sequence(root,read,connect,probe,md5,pair,media,cleanup,avatar,bucket,dep,emit):
    # Exact 8 storage bindings, actual188 re-capture, absolute old checks and
    # immutable trusted source are the start. No fabricated observations.
    ck(type(md5)is str and len(md5)==32 and all(c in "0123456789abcdef"for c in md5) and typed.sha(bucket))
    ck(all(type(t)is tuple and len(t)==2 for t in (pair,media,cleanup,avatar))and all(typed.oid(i)for i in pair+media+cleanup+avatar)and len(set(pair+media+cleanup+avatar))==8)
    expected=list_labels(dep);position=0
    def say(v):
        nonlocal position
        ck(position<len(expected)and expected[position]==v);emit(v);position+=1
    def sink(prefix):return lambda z:say(prefix+z)
    say("J77:188:package");pkg=probe();a77.package_value(pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
        say("J77:188:seed");inv,prior166=controller76.seed187(s,bucket)
        say("J77:188:bucket");pr=previous.seed_bucket(s,bucket)
        f=previous.capture(s,root,188,True,inv,bucket,pr,sink("J77:188:full:"))
        say("J77:188:full_projection");previous.projection(s,f,md5,pair,media,cleanup,avatar,inv,prior166,bucket)
        ell=legacy.capture(s,188,True,sink("J77:188:base:"))
        say("J77:188:anchor");anchor=a77.anchor(f,ell,pair,media,cleanup,avatar,inv,md5,prior166,bucket,pkg)
        base=a77.combine(s,188,ell,anchor,sink("J77:188:base:"))
        db=dep.capture(s,188,base,anchor,sink("J77:188:base:"))
        s.write(b"ROLLBACK;\n");s.finish()
    say("J77:188:anchored")
    prev,prevdep=base,db;last=188
    for i in ORDINALS:
        ck(source.ordinal_after(last,i)==i);p="J77:"+str(i)+":"
        say(p+"package_pre");ck(probe()==pkg);say(p+"source_admission")
        raw=read(root,i);payload=source.admit(i,raw);ck(typed.check_source(i,raw,payload))
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
            before=a77.capture(s,i-1,False,anchor,sink(p+"pre:"))
            bd=dep.capture(s,i-1,before,anchor,sink(p+"pre:"))
            say(p+"pre_equal");ck(before==prev and bd==prevdep)
            say(p+"source_possible");s.write(payload);local_mark(s,i,"source");say(p+"source_ack")
            after=a77.capture(s,i,False,anchor,sink(p+"post:"))
            ad=dep.capture(s,i,after,anchor,sink(p+"post:"))
            say(p+"typed_transition");ck(a77.typed_delta(i,before,after,anchor))
            say(p+"dependency_transition");ck(dep.transition(i,bd,ad,before,after,anchor))
            say(p+"post_verified");ck(probe()==pkg)
            say(p+"commit_possible");s.write(b"COMMIT;\n");local_mark(s,i,"commit");say(p+"commit_ack");s.finish()
        say(p+"package_post");ck(probe()==pkg)
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
            fresh=a77.capture(s,i,True,anchor,sink(p+"fresh:"))
            fd=dep.capture(s,i,fresh,anchor,sink(p+"fresh:"))
            ck(fresh==after and fd==ad)
            s.write(b"ROLLBACK;\n");s.finish()
        say(p+"fresh_verified");say(p+"done");prev,prevdep,last=fresh,fd,i
    ck(position==len(expected)and last==199 and typed.verify(prev.typed,a77.physical.PRIVATE_DEFAULTS,a77.physical.PRIVATE_PIN))
    stamp=bridge78.prove(connect,anchor,prev,prevdep,bridge_note78)
    return (ORDINALS,pair,media,cleanup,avatar,bucket),stamp
TRACE=list_labels(depadapter)
TRACESET=frozenset(TRACE)
def run(root,cid,work,md5,pair,media,cleanup,avatar,bucket):
    try:
        root=Path(root).resolve(strict=True)
        return sequence(root,source.read_source,lambda:j59.Session(cid,work),lambda:ext.package(cid,work),md5,pair,media,cleanup,avatar,bucket,depadapter,lambda label:note(label,TRACESET))
    except Exception:raise old.HOLD("J77 not verified; dispose without retry") from None
