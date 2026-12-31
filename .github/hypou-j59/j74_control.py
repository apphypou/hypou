"""J74 #181–186 controller bound to exact independently verified disposable #180 predecessor.
The isolated workflow and outer source closure admit only six pinned originals.
"""
import hashlib,os,re,stat
from pathlib import Path
import control as j59
import j64_ext as ext
import j61_control as old
import j63_meta as prior
import j70_control as previous
import j72_meta as m72
import j74_capture as cap
import j74_meta as meta
ck=prior.ck
ORDINALS=(181,182,183,184,185,186)
PINS={
 181:("supabase/migrations/20261022130000_scope_item_media_metadata_select.sql",489,"38f255ace2b0d1904a7e19f8411bb2e91e73d49afc774ef5a9fcf7916ab4b531","95812f3b76959f7b7329211c641249dd788ac3fa"),
 182:("supabase/migrations/20261022140000_serialize_video_like_toggles.sql",1107,"a85e5c23e504fa7b8353a7fbb3af020d945f8a0671fa24c942674564c72cf7b7","03fa636bee8e55a7f66fb3223e431acfd1371a6f"),
 183:("supabase/migrations/20261022150000_private_video_likes.sql",524,"41cb566d505f7838c2434a64451ec51a322c76b1999b70e0f1ea3f587a3fa50a","e16f2c16ed467242438d07d2f1ba83e7c46bd01e"),
 184:("supabase/migrations/20261022160000_escape_wishlist_like_wildcards.sql",450,"0ac3c5f1a04a7305e8c6b75634a6a5aa178b6964fc7be7b995ae7b645d12ff9e","c37459172df1874b18c3519d84b520ab7c041b87"),
 185:("supabase/migrations/20261022170000_restrict_video_view_counter.sql",548,"9782efef0ceaca23475bba3271d3152bbca65657a5a54e4bbb4c20560c94eb72","5500f70577a15482fa60385199b4639b1da26e0c"),
 186:("supabase/migrations/20261022180000_restrict_authenticated_rpc_surface.sql",963,"a9d1cb6f0e16670053cd31cec9e86238b39ec070277bf03d5ffef6f2a6b98716","02f4d1fce167e9b0ca9a2d3dfcbd34a1ad7806f5"),
}
ACTUAL_PREDECESSOR=("882b8c3906151780715740310ed58db9f870148d",52926799255,163859746448,18314158293,11743,"995ad537d24e11fb312ae66f648b2b9d0d071b344feb150e317491977622489a")
def admit(i,raw):
    ck(type(i)is int and i in PINS and type(raw)is bytes)
    _,n,h,g=PINS[i]
    ck(len(raw)==n and raw.endswith(b"\n")and hashlib.sha256(raw).hexdigest()==h and hashlib.sha1(b"blob "+str(n).encode()+b"\0"+raw).hexdigest()==g)
    return raw
def read_source(root,i):
    ck(type(i)is int and i in PINS)
    path,n,_,_=PINS[i];f=root/path
    ck(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode)and f.stat().st_nlink==1 and f.stat().st_size==n)
    raw=f.read_bytes();admit(i,raw);return raw
def trace_plan():
    rows=["J74:180:package_before","J74:180:base_seed"]+["J74:180:base:"+v for v in cap.labels(180)]+["J74:180:base_projection","J74:180:base_verified"]
    for i in ORDINALS:
        p="J74:%d:"%i
        rows+=[p+"package_pre"]+[p+"pre:"+v for v in cap.labels(i-1)]+[p+"pre_equal",p+"pre_projection",p+"source_possible",p+"source_ack"]
        rows+=[p+"post:"+v for v in cap.labels(i)]+[p+v for v in ("catalog_delta","exact_routine_policy_acl_delta","all_policy_identity_delta","inherited_target_acl_delta","all_prior_metadata_equal","post_projection","package_checked","post_verified","commit_possible","commit_ack","package_post")]
        rows+=[p+"readback:"+v for v in cap.labels(i)]+[p+"readback_projection",p+"fresh_verified"]
    return tuple(rows+["J74:186:done"])
TRACE=frozenset(trace_plan());ck(len(TRACE)==len(trace_plan()))
def note(label):
    ck(label in TRACE);b=(label+"\n").encode("ascii");ck(os.write(3,b)==len(b))
def marker(s,i,label):
    ck(type(i)is int and i in ORDINALS and label in("source","commit"))
    v=("J74:%d:%s"%(i,label)).encode("ascii");s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def sequence(root,originals,connect,probe,legacy_stock_md5,prior_pair,media_pair,cleanup_pair,prior_bucket_sha):
    ck(type(originals)is dict and set(originals)==set(ORDINALS)and type(legacy_stock_md5)is str and re.fullmatch("[0-9a-f]{32}",legacy_stock_md5)is not None)
    ck(type(prior_pair)is tuple and len(prior_pair)==2 and type(media_pair)is tuple and len(media_pair)==2 and type(cleanup_pair)is tuple and len(cleanup_pair)==2 and all(prior.oid(v)for v in prior_pair+media_pair+cleanup_pair)and len(set(prior_pair+media_pair+cleanup_pair))==6 and prior.digest(prior_bucket_sha))
    sources={i:admit(i,originals[i])for i in ORDINALS}
    ck(all(sources[i]==originals[i]for i in ORDINALS))
    note("J74:180:package_before");pkg=probe()
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);note("J74:180:base_seed")
        inv,prior166_sha=previous.seed(s,prior_bucket_sha)
        current=cap.capture(s,root,180,True,inv,lambda v:note("J74:180:base:"+v))
        note("J74:180:base_projection");cap.projection(s,current,legacy_stock_md5,prior_pair,media_pair,cleanup_pair,inv,prior166_sha,prior_bucket_sha)
        s.write(b"ROLLBACK;\n");s.finish()
    note("J74:180:base_verified")
    for i in ORDINALS:
        p="J74:%d:"%i;note(p+"package_pre");ck(probe()==pkg)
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
    ck(m72.cleanup_ids(current.inherited.inherited.new)==cleanup_pair)
    note("J74:186:done");return ORDINALS,prior_pair,media_pair,cleanup_pair,prior_bucket_sha
def run(root,cid,work,legacy_stock_md5,prior_pair,media_pair,cleanup_pair,prior_bucket_sha):
    root=Path(root).resolve(strict=True)
    try:return sequence(root,{i:read_source(root,i)for i in ORDINALS},lambda:j59.Session(cid,work),lambda:ext.package(cid,work),legacy_stock_md5,prior_pair,media_pair,cleanup_pair,prior_bucket_sha)
    except Exception:raise old.HOLD("J74 not verified; dispose without retry")from None
