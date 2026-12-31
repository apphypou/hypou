"""J72 #172–175 controller bound to exact independently verified disposable #171 predecessor.
The isolated workflow and outer source closure admit only four pinned source originals/derivative.
"""
import hashlib,os,re,stat
from pathlib import Path
import control as j59
import j64_ext as ext
import j61_control as old
import j63_meta as prior
import j70_control as previous
import j72_capture as cap
import j72_meta as meta
ck=prior.ck
ORDINALS=(172,173,174,175)
PINS={
 172:("supabase/migrations/20261021230000_deleted_chat_media_cleanup.sql",3146,"e73cc830e2f11ee0fe09b9160986e970f158489cd17bf681a0491aa6cb61b236","8ab093cd40ea6c365df82b1a5155e8b4ffbd0c90"),
 173:("supabase/migrations/20261021233000_unreferenced_item_upload_cleanup.sql",1142,"195756b17d9d05b77098b6cd0319d2a9bcf0fd6273c8412d8d3e2cc8a285ac0c","4a39a234b93dc103508a3193084863e68eec5cce"),
 174:("supabase/migrations/20261022050000_release_deleted_trade_inventory.sql",1414,"b16dc79c9577e60946945c5552357a83127d7a32bf8de422ee85622e1a0cb499","91975399ce35bc83a8747db407afd324ae23c7da"),
 175:("supabase/migrations/20261022060000_unreferenced_video_upload_cleanup.sql",995,"ee3b5036188fb8cb52ec5e433f6f3254bb0e7140550dacfad7f67b07e7bf27d0","38b16bdd90c70ad358aed7a2c96def1493d4d4ce"),
}
WRAPPERS=((1,b"BEGIN;\n","b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"),(23,b"COMMIT;\n","e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"))
DERIVED=(1127,"9a3f923ec775e74b31de0218456159383b12a11287eb8db88e9a54bcf1256a3e")
ACTUAL_PREDECESSOR=("5ff2d9c1a5d5f1d7bb5e0a58cab2da5c7d99ea4f",52921502454,163842465811,18312601721,8758,"6645e58479d177c1599fb68839ea41696bd815595f0cbcb337c2de1ce5dc6f51")
def admit(i,raw):
    ck(type(i)is int and i in PINS and type(raw)is bytes)
    _,n,h,g=PINS[i]
    ck(len(raw)==n and raw.endswith(b"\n")and hashlib.sha256(raw).hexdigest()==h and hashlib.sha1(b"blob "+str(n).encode()+b"\0"+raw).hexdigest()==g)
    if i!=173:return raw
    lines=raw.splitlines(keepends=True)
    ck(len(lines)==23 and tuple((j,l)for j,l in enumerate(lines,1)if l in(b"BEGIN;\n",b"COMMIT;\n"))==tuple((j,v)for j,v,h in WRAPPERS))
    for j,v,h in WRAPPERS:ck(lines[j-1]==v and hashlib.sha256(v).hexdigest()==h)
    d=b"".join(l for j,l in enumerate(lines,1)if j not in {v[0]for v in WRAPPERS})
    ck(d!=raw and len(d)==DERIVED[0]and hashlib.sha256(d).hexdigest()==DERIVED[1]);return d
def read_source(root,i):
    ck(type(i)is int and i in PINS)
    path,n,_,_=PINS[i];f=root/path
    ck(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode)and f.stat().st_nlink==1 and f.stat().st_size==n)
    raw=f.read_bytes();admit(i,raw);return raw
def trace_plan():
    rows=["J72:171:package_before","J72:171:base_seed"]+["J72:171:base:"+v for v in cap.labels(171)]+["J72:171:base_projection","J72:171:base_verified"]
    for i in ORDINALS:
        p="J72:%d:"%i
        rows+=[p+"package_pre"]+[p+"pre:"+v for v in cap.labels(i-1)]+[p+"pre_equal",p+"pre_projection",p+"source_possible",p+"source_ack"]
        rows+=[p+"post:"+v for v in cap.labels(i)]+[p+v for v in ("catalog_delta","policy_delta","new_metadata_delta","all_prior_metadata_equal","post_projection","package_checked","post_verified","commit_possible","commit_ack","package_post")]
        rows+=[p+"readback:"+v for v in cap.labels(i)]+[p+"readback_projection",p+"fresh_verified"]
    return tuple(rows+["J72:175:done"])
TRACE=frozenset(trace_plan());ck(len(TRACE)==len(trace_plan()))
def note(label):
    ck(label in TRACE);b=(label+"\n").encode("ascii");ck(os.write(3,b)==len(b))
def marker(s,i,label):
    ck(type(i)is int and i in ORDINALS and label in("source","commit"))
    v=("J72:%d:%s"%(i,label)).encode("ascii");s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def sequence(root,originals,connect,probe,legacy_stock_md5,prior_pair,media_pair,prior_bucket_sha):
    ck(type(originals)is dict and set(originals)==set(ORDINALS)and type(legacy_stock_md5)is str and re.fullmatch("[0-9a-f]{32}",legacy_stock_md5)is not None)
    ck(type(prior_pair)is tuple and len(prior_pair)==2 and type(media_pair)is tuple and len(media_pair)==2 and all(prior.oid(v)for v in prior_pair+media_pair)and len(set(prior_pair+media_pair))==4 and prior.digest(prior_bucket_sha))
    sources={i:admit(i,originals[i])for i in ORDINALS}
    ck(all((sources[i]==originals[i])is(i!=173)for i in ORDINALS))
    note("J72:171:package_before");pkg=probe()
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);note("J72:171:base_seed")
        inv,prior166_sha=previous.seed(s,prior_bucket_sha)
        current=cap.capture(s,root,171,True,inv,lambda v:note("J72:171:base:"+v))
        note("J72:171:base_projection");cap.projection(s,current,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
        s.write(b"ROLLBACK;\n");s.finish()
    note("J72:171:base_verified")
    for i in ORDINALS:
        p="J72:%d:"%i;note(p+"package_pre");ck(probe()==pkg)
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
            before=cap.capture(s,root,i-1,False,inv,lambda v:note(p+"pre:"+v))
            note(p+"pre_equal");ck(before==current)
            note(p+"pre_projection");cap.projection(s,before,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
            note(p+"source_possible");s.write(sources[i]);marker(s,i,"source");note(p+"source_ack")
            after=cap.capture(s,root,i,False,inv,lambda v:note(p+"post:"+v))
            ck(cap.transition(i,before,after,lambda v:note(p+v))is True)
            note(p+"post_projection");cap.projection(s,after,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
            note(p+"package_checked");ck(probe()==pkg);note(p+"post_verified")
            note(p+"commit_possible");s.write(b"COMMIT;\n");marker(s,i,"commit");note(p+"commit_ack");s.finish()
        note(p+"package_post");ck(probe()==pkg)
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
            fresh=cap.capture(s,root,i,True,inv,lambda v:note(p+"readback:"+v))
            ck(fresh==after);note(p+"readback_projection");cap.projection(s,fresh,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
            s.write(b"ROLLBACK;\n");s.finish()
        current=fresh;note(p+"fresh_verified")
    ids=meta.cleanup_ids(current.new)
    ck(type(ids)is tuple and len(ids)==2 and all(prior.oid(v)for v in ids)and len(set(prior_pair+media_pair+ids))==6)
    note("J72:175:done");return ORDINALS,prior_pair,media_pair,ids,prior_bucket_sha
def run(root,cid,work,legacy_stock_md5,prior_pair,media_pair,prior_bucket_sha):
    root=Path(root).resolve(strict=True)
    try:return sequence(root,{i:read_source(root,i)for i in ORDINALS},lambda:j59.Session(cid,work),lambda:ext.package(cid,work),legacy_stock_md5,prior_pair,media_pair,prior_bucket_sha)
    except Exception:raise old.HOLD("J72 not verified; dispose without retry")from None
