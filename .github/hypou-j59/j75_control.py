"""J75 exact #187 wrapper-only derivative after verified disposable #186.
The isolated workflow admits one pinned source, one same-value avatar metadata
update and no app client, provider, worker or production calls.
"""
import os,re
from pathlib import Path
import control as j59
import j64_ext as ext
import j61_control as old
import j63_meta as prior
import j70_control as previous
import j75_capture as cap
import j75_bucket as bucket
import j75_metadata as extra
ck=prior.ck
ORDINALS=(187,)
ACTUAL_PREDECESSOR=("1d995f02c7bfc6f2b71fb2008ac4a2aba3a7a788",53028393041,164198472286,18355504710,13352,"61e05acdb440d65f9c75b40830e987c154b54a68c31796f5d9b644c8b41b72f9")
def trace_plan():
    p="J75:187:"
    rows=["J75:186:package_before","J75:186:base_seed"]+["J75:186:base:"+v for v in cap.labels(186)]+["J75:186:base_projection","J75:186:base_verified",p+"package_pre"]+[p+"pre:"+v for v in cap.labels(186)]+[p+"pre_equal",p+"pre_projection",p+"source_possible",p+"source_ack"]+[p+"post:"+v for v in cap.labels(187)]
    rows += [p+v for v in ("catalog_delta","all_policy_and_stock_delta","routine_acl_trigger_delta","avatar_viewer_delta","all_physical_identity_delta","avatar_bucket_idempotent","prior_body_acl_delta","prior_raw_trigger_delta","all_prior_metadata_equal","post_projection","package_checked","post_verified","commit_possible","commit_ack","package_post")]
    rows += [p+"readback:"+v for v in cap.labels(187)]+[p+"readback_projection",p+"fresh_verified",p+"done"]
    return tuple(rows)
TRACE=frozenset(trace_plan());ck(len(TRACE)==len(trace_plan()))
def note(label):
    ck(label in TRACE);v=(label+"\n").encode("ascii");ck(os.write(3,v)==len(v))
def marker(s,label):
    ck(label in("source","commit"));v=("J75:187:"+label).encode("ascii")
    s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def sequence(root,original,connect,probe,md5,pair,media,cleanup,bucket_sha):
    ck(type(md5)is str and re.fullmatch("[0-9a-f]{32}",md5)is not None and prior.digest(bucket_sha))
    ck(type(pair)is tuple and len(pair)==2 and type(media)is tuple and len(media)==2 and type(cleanup)is tuple and len(cleanup)==2 and all(prior.oid(v)for v in pair+media+cleanup)and len(set(pair+media+cleanup))==6)
    source=bucket.admit(original);ck(source!=original)
    note("J75:186:package_before");pkg=probe()
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);note("J75:186:base_seed")
        inv,prior166_sha=previous.seed(s,bucket_sha)
        current=cap.capture(s,root,186,True,inv,bucket_sha,None,lambda v:note("J75:186:base:"+v))
        prior_rows=current.bucket.buckets
        note("J75:186:base_projection");cap.projection(s,current,md5,pair,media,cleanup,inv,prior166_sha,bucket_sha)
        s.write(b"ROLLBACK;\n");s.finish()
    note("J75:186:base_verified")
    p="J75:187:";note(p+"package_pre");ck(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
        before=cap.capture(s,root,186,False,inv,bucket_sha,prior_rows,lambda v:note(p+"pre:"+v))
        note(p+"pre_equal");ck(before==current)
        note(p+"pre_projection");cap.projection(s,before,md5,pair,media,cleanup,inv,prior166_sha,bucket_sha)
        note(p+"source_possible");s.write(source);marker(s,"source");note(p+"source_ack")
        after=cap.capture(s,root,187,False,inv,bucket_sha,prior_rows,lambda v:note(p+"post:"+v))
        ck(cap.transition(before,after,lambda v:note(p+v))is True)
        note(p+"post_projection");cap.projection(s,after,md5,pair,media,cleanup,inv,prior166_sha,bucket_sha)
        note(p+"package_checked");ck(probe()==pkg);note(p+"post_verified")
        note(p+"commit_possible");s.write(b"COMMIT;\n");marker(s,"commit");note(p+"commit_ack");s.finish()
    note(p+"package_post");ck(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
        fresh=cap.capture(s,root,187,True,inv,bucket_sha,prior_rows,lambda v:note(p+"readback:"+v))
        ck(fresh==after and bucket.invariant(before.bucket,after.bucket,fresh.bucket)is True)
        note(p+"readback_projection");cap.projection(s,fresh,md5,pair,media,cleanup,inv,prior166_sha,bucket_sha)
        s.write(b"ROLLBACK;\n");s.finish()
    note(p+"fresh_verified");note(p+"done")
    avatar=extra.avatar_ids(fresh.metadata);ck(len(avatar)==2 and len(set(pair+media+cleanup+avatar))==8)
    return ORDINALS,pair,media,cleanup,avatar,bucket_sha
def run(root,cid,work,md5,pair,media,cleanup,bucket_sha):
    root=Path(root).resolve(strict=True)
    try:return sequence(root,bucket.read_source(root),lambda:j59.Session(cid,work),lambda:ext.package(cid,work),md5,pair,media,cleanup,bucket_sha)
    except Exception:raise old.HOLD("J75 not verified; dispose without retry")from None
