"""J73 #176–180 controller bound to exact independently verified disposable #175 predecessor.
The isolated workflow and outer source closure admit only five pinned originals/derivatives.
"""
import hashlib,os,re,stat
from pathlib import Path
import control as j59
import j64_ext as ext
import j61_control as old
import j63_meta as prior
import j70_control as previous
import j72_meta as m72
import j73_capture as cap
import j73_meta as meta
ck=prior.ck
ORDINALS=(176,177,178,179,180)
PINS={
 176:("supabase/migrations/20261022080000_restrict_call_expiry_rpc.sql",175,"41a93e8100e00e94bf98784fba86756ae5d6c6afd64d78df9498339538c20e80","63a259a94046d4f5f78b4c2210f1e486bc97dba3"),
 177:("supabase/migrations/20261022090000_restrict_public_status_helpers.sql",499,"1868a8b4485177026df1649501356caaf945f3f590596498e045d15a003f84d0","f5d379fc71038cb0624ad914735ac4f80e93531a"),
 178:("supabase/migrations/20261022100000_restrict_legacy_waitlist_position.sql",103,"0d2f5d9b42451c42199fad9f61d2aa93ea06edc47c254b2a5c23a2340e89a4a1","8e23afcf3d20b1577014bccd4201065de54d0c5a"),
 179:("supabase/migrations/20261022110000_filter_hidden_items_from_public_ratings.sql",1729,"1cca1391389dabc03e15e71d6147b1eda72ecf137d990c66aee3326dc6fbe3d7","8ece249b7c1cf3c8a7899d2b3237451441bce974"),
 180:("supabase/migrations/20261022120000_restrict_legacy_nearby_items_rpc.sql",282,"cbae541c4a3c8abf19d130d970e469c5f7f7624a6980b68a7aa6d991c57e4977","3220b10512bfce3c3e3f51ba7bf3cc7e2f764008"),
}
WRAPPERS={
 176:(4,160,"47951ffa94cf602bd3aaf7f7f664c9d635b244d5c45a2889ddff1c777476e28a"),
 177:(8,484,"65fe86b1e0baee673f4472195914460fc172f3bd6ae40086eb3f5f6c8f2c73fe"),
 178:(3,88,"a8447783d3453a7da429294af5d19816a8df6b63110cb6b51ee98d57283a63f3"),
}
BEGIN=(b"BEGIN;\n","b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce")
COMMIT=(b"COMMIT;\n","e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3")
ACTUAL_PREDECESSOR=("f612e3c1e186649b735436d78b56ccca59bc1c2c",52924224435,163851349562,18314075547,10064,"38047cc302c9cf802350da67d915da88f04af12a7be6ec70b08c3bd6dbdfd835")
def admit(i,raw):
    ck(type(i)is int and i in PINS and type(raw)is bytes)
    _,n,h,g=PINS[i]
    ck(len(raw)==n and raw.endswith(b"\n")and hashlib.sha256(raw).hexdigest()==h and hashlib.sha1(b"blob "+str(n).encode()+b"\0"+raw).hexdigest()==g)
    if i not in WRAPPERS:return raw
    last,n,sha=WRAPPERS[i];wrappers=((1,*BEGIN),(last,*COMMIT))
    lines=raw.splitlines(keepends=True)
    ck(len(lines)==last and tuple((j,l)for j,l in enumerate(lines,1)if l in(b"BEGIN;\n",b"COMMIT;\n"))==tuple((j,v)for j,v,h in wrappers))
    for j,v,h in wrappers:ck(lines[j-1]==v and hashlib.sha256(v).hexdigest()==h)
    d=b"".join(l for j,l in enumerate(lines,1)if j not in {v[0]for v in wrappers})
    ck(d!=raw and len(d)==n and hashlib.sha256(d).hexdigest()==sha);return d
def read_source(root,i):
    ck(type(i)is int and i in PINS)
    path,n,_,_=PINS[i];f=root/path
    ck(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode)and f.stat().st_nlink==1 and f.stat().st_size==n)
    raw=f.read_bytes();admit(i,raw);return raw
def trace_plan():
    rows=["J73:175:package_before","J73:175:base_seed"]+["J73:175:base:"+v for v in cap.labels(175)]+["J73:175:base_projection","J73:175:base_verified"]
    for i in ORDINALS:
        p="J73:%d:"%i
        rows+=[p+"package_pre"]+[p+"pre:"+v for v in cap.labels(i-1)]+[p+"pre_equal",p+"pre_projection",p+"source_possible",p+"source_ack"]
        rows+=[p+"post:"+v for v in cap.labels(i)]+[p+v for v in ("catalog_delta","exact_acl_body_delta","inherited_target_acl_delta","all_prior_metadata_equal","post_projection","package_checked","post_verified","commit_possible","commit_ack","package_post")]
        rows+=[p+"readback:"+v for v in cap.labels(i)]+[p+"readback_projection",p+"fresh_verified"]
    return tuple(rows+["J73:180:done"])
TRACE=frozenset(trace_plan());ck(len(TRACE)==len(trace_plan()))
def note(label):
    ck(label in TRACE);b=(label+"\n").encode("ascii");ck(os.write(3,b)==len(b))
def marker(s,i,label):
    ck(type(i)is int and i in ORDINALS and label in("source","commit"))
    v=("J73:%d:%s"%(i,label)).encode("ascii");s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def sequence(root,originals,connect,probe,legacy_stock_md5,prior_pair,media_pair,cleanup_pair,prior_bucket_sha):
    ck(type(originals)is dict and set(originals)==set(ORDINALS)and type(legacy_stock_md5)is str and re.fullmatch("[0-9a-f]{32}",legacy_stock_md5)is not None)
    ck(type(prior_pair)is tuple and len(prior_pair)==2 and type(media_pair)is tuple and len(media_pair)==2 and type(cleanup_pair)is tuple and len(cleanup_pair)==2 and all(prior.oid(v)for v in prior_pair+media_pair+cleanup_pair)and len(set(prior_pair+media_pair+cleanup_pair))==6 and prior.digest(prior_bucket_sha))
    sources={i:admit(i,originals[i])for i in ORDINALS}
    ck(all((sources[i]==originals[i])is(i not in WRAPPERS)for i in ORDINALS))
    note("J73:175:package_before");pkg=probe()
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);note("J73:175:base_seed")
        inv,prior166_sha=previous.seed(s,prior_bucket_sha)
        current=cap.capture(s,root,175,True,inv,lambda v:note("J73:175:base:"+v))
        note("J73:175:base_projection");cap.projection(s,current,legacy_stock_md5,prior_pair,media_pair,cleanup_pair,inv,prior166_sha,prior_bucket_sha)
        s.write(b"ROLLBACK;\n");s.finish()
    note("J73:175:base_verified")
    for i in ORDINALS:
        p="J73:%d:"%i;note(p+"package_pre");ck(probe()==pkg)
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
            before=cap.capture(s,root,i-1,False,inv,lambda v:note(p+"pre:"+v))
            note(p+"pre_equal");ck(before==current)
            note(p+"pre_projection");cap.projection(s,before,legacy_stock_md5,prior_pair,media_pair,cleanup_pair,inv,prior166_sha,prior_bucket_sha)
            note(p+"source_possible");s.write(sources[i]);marker(s,i,"source");note(p+"source_ack")
            after=cap.capture(s,root,i,False,inv,lambda v:note(p+"post:"+v))
            ck(cap.transition(i,before,after,lambda v:note(p+v))is True)
            note(p+"post_projection");cap.projection(s,after,legacy_stock_md5,prior_pair,media_pair,cleanup_pair,inv,prior166_sha,prior_bucket_sha)
            note(p+"package_checked");ck(probe()==pkg);note(p+"post_verified")
            note(p+"commit_possible");s.write(b"COMMIT;\n");marker(s,i,"commit");note(p+"commit_ack");s.finish()
        note(p+"package_post");ck(probe()==pkg)
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
            fresh=cap.capture(s,root,i,True,inv,lambda v:note(p+"readback:"+v))
            ck(fresh==after);note(p+"readback_projection");cap.projection(s,fresh,legacy_stock_md5,prior_pair,media_pair,cleanup_pair,inv,prior166_sha,prior_bucket_sha)
            s.write(b"ROLLBACK;\n");s.finish()
        current=fresh;note(p+"fresh_verified")
    ck(m72.cleanup_ids(current.inherited.new)==cleanup_pair)
    note("J73:180:done");return ORDINALS,prior_pair,media_pair,cleanup_pair,prior_bucket_sha
def run(root,cid,work,legacy_stock_md5,prior_pair,media_pair,cleanup_pair,prior_bucket_sha):
    root=Path(root).resolve(strict=True)
    try:return sequence(root,{i:read_source(root,i)for i in ORDINALS},lambda:j59.Session(cid,work),lambda:ext.package(cid,work),legacy_stock_md5,prior_pair,media_pair,cleanup_pair,prior_bucket_sha)
    except Exception:raise old.HOLD("J73 not verified; dispose without retry")from None
