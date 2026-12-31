"""J71 #171 controller, bound to exact independently verified disposable #170 predecessor.
The isolated workflow and outer source closure admit only the pinned #171 source.
"""
import hashlib,os,re,stat
from pathlib import Path
import control as j59
import j61_control as old
import j63_meta as prior
import j64_ext as ext
import j70_control as j70
import j71_capture as cap
ck=prior.ck
ORDINALS=(171,)
PIN=("supabase/migrations/20261019120000_item_inventory.sql",21054,"d77db78be70019b55b657cd48a3e7bb7ac6be4baae74f5ad2415aa1e3106918b","9fab6fdc08695ea804059f5c10f545dc90960d3d")
ACTUAL_PREDECESSOR=("f0383931f4107b9a5a46e2db1dbbf512b3203195",52911409988,163809505420,18307508915,8070,"259689aa1ecd15280aa9915a8410dcd833f6d4cc7153809274e888e047fd700c")
def admit(raw):
    ck(type(raw)is bytes and len(raw)==PIN[1]and raw.endswith(b"\n")and hashlib.sha256(raw).hexdigest()==PIN[2]and hashlib.sha1(b"blob "+str(PIN[1]).encode()+b"\0"+raw).hexdigest()==PIN[3])
    return raw
def read_source(root):
    f=root/PIN[0];ck(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode)and f.stat().st_nlink==1 and f.stat().st_size==PIN[1]);return admit(f.read_bytes())
def trace_plan():
    labels=cap.labels();p="J71:171:"
    ck(len(set(labels))==len(labels))
    return tuple(["J71:170:package_before","J71:170:base_seed"]+["J71:170:base:"+v for v in labels]+["J71:170:base_projection","J71:170:base_verified",p+"package_pre"]+[p+"pre:"+v for v in labels]+[p+"pre_equal",p+"pre_projection",p+"source_possible",p+"source_ack"]+[p+"post:"+v for v in labels]+[p+v for v in ("catalog_delta","inventory_delta","inherited_columns","inherited_targets","routine_delta","trigger_delta","inherited_trigger_delta","all_other_metadata_equal","post_projection","package_checked","post_verified","commit_possible","commit_ack","package_post")]+[p+"readback:"+v for v in labels]+[p+"readback_projection",p+"fresh_verified",p+"done"])
TRACE=frozenset(trace_plan());ck(len(TRACE)==len(trace_plan()))
def note(label):
    ck(label in TRACE);b=(label+"\n").encode("ascii");ck(os.write(3,b)==len(b))
def marker(s,label):
    ck(label in("source","commit"));v=("J71:171:"+label).encode("ascii")
    s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def sequence(root,raw,connect,probe,legacy_stock_md5,prior_pair,media_pair,prior_bucket_sha):
    source=admit(raw)
    ck(type(legacy_stock_md5)is str and re.fullmatch("[0-9a-f]{32}",legacy_stock_md5)is not None)
    ck(type(prior_pair)is tuple and len(prior_pair)==2 and type(media_pair)is tuple and len(media_pair)==2 and all(prior.oid(v)for v in prior_pair+media_pair)and len(set(prior_pair+media_pair))==4 and prior.digest(prior_bucket_sha))
    note("J71:170:package_before");pkg=probe()
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);note("J71:170:base_seed")
        inv,prior166_sha=j70.seed(s,prior_bucket_sha)
        current=cap.capture(s,root,170,True,inv,lambda v:note("J71:170:base:"+v))
        note("J71:170:base_projection");cap.projection(s,current,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
        s.write(b"ROLLBACK;\n");s.finish()
    note("J71:170:base_verified")
    p="J71:171:";note(p+"package_pre");ck(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
        before=cap.capture(s,root,170,False,inv,lambda v:note(p+"pre:"+v))
        note(p+"pre_equal");ck(before==current)
        note(p+"pre_projection");cap.projection(s,before,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
        note(p+"source_possible");s.write(source);marker(s,"source");note(p+"source_ack")
        after=cap.capture(s,root,171,False,inv,lambda v:note(p+"post:"+v))
        ck(cap.transition(before,after,lambda v:note(p+v))is True)
        note(p+"post_projection");cap.projection(s,after,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
        note(p+"package_checked");ck(probe()==pkg);note(p+"post_verified")
        note(p+"commit_possible");s.write(b"COMMIT;\n");marker(s,"commit");note(p+"commit_ack");s.finish()
    note(p+"package_post");ck(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
        fresh=cap.capture(s,root,171,True,inv,lambda v:note(p+"readback:"+v))
        ck(fresh==after);note(p+"readback_projection");cap.projection(s,fresh,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
        s.write(b"ROLLBACK;\n");s.finish()
    note(p+"fresh_verified");note(p+"done")
    return ORDINALS,prior_pair,media_pair,prior_bucket_sha
def run(root,cid,work,legacy_stock_md5,prior_pair,media_pair,prior_bucket_sha):
    root=Path(root).resolve(strict=True)
    try:return sequence(root,read_source(root),lambda:j59.Session(cid,work),lambda:ext.package(cid,work),legacy_stock_md5,prior_pair,media_pair,prior_bucket_sha)
    except Exception:raise old.HOLD("J71 not verified; dispose without retry")from None
