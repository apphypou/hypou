"""J76 isolated #188 wrapper-only metadata derivative after raw187.
No client, worker, provider or production actions. One fresh readback.
"""
import os,re,stat
from pathlib import Path
import control as j59
import j64_ext as ext
import j61_control as old
import j63_meta as prior
from j69_control import check,stock,h68,j62,policy,evo
from j75_inherited import sterile187
import j76_capture as cap
import j76_meta as meta
ck=prior.ck
ORDINALS=(188,)
ACTUAL_PREDECESSOR=("3e4e2269add04d3b3af1c987c34760ac508ecb9b",53034145394,164217550479,18359536186,14595,"1b7a01ff28c0e61d6a8d087014097940c7904d2e5d13a5473bfcf845e3eb5620")
def trace_plan():
    p="J76:188:"
    out=["J76:187:package_before","J76:187:base_seed","J76:187:base_bucket_seed"]+["J76:187:base:"+v for v in cap.labels(187)]+["J76:187:base_projection","J76:187:base_verified",p+"package_pre"]+[p+"pre:"+v for v in cap.labels(187)]+[p+"pre_equal",p+"pre_projection",p+"source_possible",p+"source_ack"]+[p+"post:"+v for v in cap.labels(188)]
    out += [p+v for v in ("catalog_delta","exact_dormant_metadata_delta","all_physical_identity_delta","prior_jobs_delta","prior_raw_trigger_delta","all_prior_metadata_equal","post_projection","package_checked","post_verified","commit_possible","commit_ack","package_post")]
    out += [p+"readback:"+v for v in cap.labels(188)]+[p+"readback_projection",p+"fresh_verified",p+"done"]
    return tuple(out)
TRACE=frozenset(trace_plan());ck(len(TRACE)==len(trace_plan()))
def note(label):
    ck(label in TRACE);v=(label+"\n").encode("ascii");ck(os.write(3,v)==len(v))
def marker(s,label):
    ck(label in("source","commit"));v=("J76:188:"+label).encode("ascii")
    s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def seed187(s,prior_bucket_sha):
    # Same exact J68/J67 actual stock baseline. Bind current raw bucket digest
    # to preceding same-run167, compute only the two already verified inverse
    # projections (item public to166; item+chat public to the historical scope).
    s.write(old.SCOPE);sterile187(s,True)
    s.write(stock.QUERY);st=s.line(71);check(re.fullmatch(rb"stock:[0-9a-f]{64}\n",st)is not None)
    s.write(old.BUCKET_SQL);current=s.line(72);check(current==b"BUCKET:"+prior_bucket_sha.encode("ascii")+b"\n")
    s.write(h68.BUCKET_PRIOR_SQL);prev=s.line(72);check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",prev)is not None and prev!=current)
    s.write(h68.BUCKET_LEGACY_SQL);bu=s.line(72);check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None and len({bu,prev,current})==3)
    s.write(j62.EXTENSIONS);ex=s.line(69);check(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ex)is not None)
    s.write(old.RESTORE);uid,_=policy.read(s)
    s.write(old.SCOPE);s.write(evo.COL_SQL);cols=evo.parse_catalog(s.line(evo.COL_CAP));s.write(old.RESTORE)
    return ((st,bu),ex,uid,cols),prev[7:-1].decode("ascii")

def sequence(root,original,connect,probe,md5,pair,media,cleanup,avatar,bucket_sha):
    ck(type(md5)is str and re.fullmatch("[0-9a-f]{32}",md5)is not None and prior.digest(bucket_sha))
    ck(all(type(x)is tuple and len(x)==2 for x in(pair,media,cleanup,avatar))and all(prior.oid(v)for v in pair+media+cleanup+avatar)and len(set(pair+media+cleanup+avatar))==8)
    source=meta.admit(original);ck(source!=original)
    note("J76:187:package_before");pkg=probe()
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);note("J76:187:base_seed")
        inv,prior166_sha=seed187(s,bucket_sha)
        note("J76:187:base_bucket_seed");prior_rows=cap.seed_bucket(s,bucket_sha)
        current=cap.capture(s,root,187,True,inv,bucket_sha,prior_rows,lambda v:note("J76:187:base:"+v))
        note("J76:187:base_projection");cap.projection(s,current,md5,pair,media,cleanup,avatar,inv,prior166_sha,bucket_sha)
        s.write(b"ROLLBACK;\n");s.finish()
    note("J76:187:base_verified")
    p="J76:188:";note(p+"package_pre");ck(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
        before=cap.capture(s,root,187,False,inv,bucket_sha,prior_rows,lambda v:note(p+"pre:"+v))
        note(p+"pre_equal");ck(before==current)
        note(p+"pre_projection");cap.projection(s,before,md5,pair,media,cleanup,avatar,inv,prior166_sha,bucket_sha)
        note(p+"source_possible");s.write(source);marker(s,"source");note(p+"source_ack")
        after=cap.capture(s,root,188,False,inv,bucket_sha,prior_rows,lambda v:note(p+"post:"+v))
        ck(cap.transition(before,after,lambda v:note(p+v))is True)
        note(p+"post_projection");cap.projection(s,after,md5,pair,media,cleanup,avatar,inv,prior166_sha,bucket_sha)
        note(p+"package_checked");ck(probe()==pkg);note(p+"post_verified")
        note(p+"commit_possible");s.write(b"COMMIT;\n");marker(s,"commit");note(p+"commit_ack");s.finish()
    note(p+"package_post");ck(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
        fresh=cap.capture(s,root,188,True,inv,bucket_sha,prior_rows,lambda v:note(p+"readback:"+v))
        ck(fresh==after)
        note(p+"readback_projection");cap.projection(s,fresh,md5,pair,media,cleanup,avatar,inv,prior166_sha,bucket_sha)
        s.write(b"ROLLBACK;\n");s.finish()
    note(p+"fresh_verified");note(p+"done")
    return ORDINALS,pair,media,cleanup,avatar,bucket_sha
def read_source(root):
    p=root/meta.ORIGINAL[0];ck(p.resolve(strict=True)==p)
    st=p.lstat();ck(stat.S_ISREG(st.st_mode)and st.st_nlink==1 and st.st_size==meta.ORIGINAL[1])
    with p.open("rb")as f:
        current=os.fstat(f.fileno());ck((st.st_dev,st.st_ino,st.st_size)==(current.st_dev,current.st_ino,current.st_size))
        v=f.read(meta.ORIGINAL[1]+1)
    ck(len(v)==meta.ORIGINAL[1]);return v
def run(root,cid,work,md5,pair,media,cleanup,avatar,bucket_sha):
    try:
        root=Path(root).resolve(strict=True)
        return sequence(root,read_source(root),lambda:j59.Session(cid,work),lambda:ext.package(cid,work),md5,pair,media,cleanup,avatar,bucket_sha)
    except Exception:raise old.HOLD("J76 not verified; dispose without retry")from None
