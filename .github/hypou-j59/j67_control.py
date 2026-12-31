"""J67 exact original166, adaptive_feed stored-body correction only.
Requires the same run's verified J66 through165; no 167+, app routine calls,
provider actions or production. Only metadata capture, one pinned original.
"""
import hashlib,json,os,re,stat
from pathlib import Path
import control as j59
import j61_control as old
import j62_control as j62
import j62_policy as policy
import j62_rte_evolution as evo
import j63_meta as prior
import j64_ext as ext
import j66_control as j66
import j66_meta as m
import j66_capture as extra
import j66_receipts as r
import stock
check=old.check
ORDINALS=(166,)
PIN=("supabase/migrations/20261003210200_fix_feed_pool_type.sql",7189,"b511dd6fbcb424c3b9f569008ec4c572c587ac13fbdf8acbae9a7435653a1abb","5c3c9f1bed6203ca13ea69bd00a22da0e0154418")
OLD_BODY="3b20f63922ecf742417344e57dae94b3bd0533a50e57f65531b079ccfb2f9f2d"
NEW_BODY="e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1"
NAME="adaptive_feed"
KEY=prior.fn(NAME,"uuid,jsonb,integer,uuid[]")
def admit(raw):
    check(type(raw)is bytes and len(raw)==PIN[1]and raw.endswith(b"\n")and hashlib.sha256(raw).hexdigest()==PIN[2]and hashlib.sha1(b"blob "+str(PIN[1]).encode()+b"\0"+raw).hexdigest()==PIN[3])
    return raw
def read_source(root):
    f=root/PIN[0]
    check(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode)and f.stat().st_nlink==1 and f.stat().st_size==PIN[1])
    return admit(f.read_bytes())
def labels():return j66.labels(165)
def trace_plan():
    p="J67:166:"
    return tuple(["J67:165:package_before","J67:165:base_seed"]+["J67:165:base:"+v for v in labels()]+["J67:165:base_projection","J67:165:base_verified",p+"package_pre"]+[p+"pre:"+v for v in labels()]+[p+"pre_equal",p+"pre_projection",p+"source_possible",p+"source_ack"]+[p+"post:"+v for v in labels()]+[p+v for v in ("catalog_delta","body_delta","all_other_metadata_equal","post_projection","package_checked","post_verified","commit_possible","commit_ack","package_post")]+[p+"readback:"+v for v in labels()]+[p+"readback_projection",p+"fresh_verified",p+"done"])
TRACE=frozenset(trace_plan());check(len(TRACE)==len(trace_plan()))
def note(label):
    check(label in TRACE);b=(label+"\n").encode("ascii");check(os.write(3,b)==len(b))
def marker(s,label):
    check(label in ("source","commit"));b=("J67:166:"+label).encode("ascii");s.write(b"SELECT '"+b+b"';\n");check(s.line(len(b)+1)==b+b"\n")
def seed(s,prior_bucket_sha):
    # The current bucket digest is bound to the just-verified same-run J66
    # receipt. Its inverse chat-media public projection is only used for the
    # already-verified prior J66 invariant, not a new acceptance path.
    s.write(old.SCOPE);j66.sterile(s,165,True)
    s.write(stock.QUERY);st=s.line(71);check(re.fullmatch(rb"stock:[0-9a-f]{64}\n",st)is not None)
    s.write(old.BUCKET_SQL);current=s.line(72);check(current==b"BUCKET:"+prior_bucket_sha.encode("ascii")+b"\n")
    s.write(j66.PROJECT_BUCKET_SQL);bu=s.line(72);check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None and bu!=current)
    s.write(j62.EXTENSIONS);ex=s.line(69);check(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ex)is not None)
    s.write(old.RESTORE);uid,_=policy.read(s)
    s.write(old.SCOPE);s.write(evo.COL_SQL);cols=evo.parse_catalog(s.line(evo.COL_CAP));s.write(old.RESTORE)
    return ((st,bu),ex,uid,cols)
def parse_targets(raw,stage,ctx):
    check(type(stage)is int and stage in (165,166))
    if stage==165:return r.parse_targets(raw,165,ctx)
    rows=r.frame(raw,r.TGT_CAP);wanted=r.TARGETS
    check(type(rows)is list and len(rows)==len(wanted));out={}
    for i,(v,(n,a,h,h2,default,onset))in enumerate(zip(rows,wanted)):
        expected=NEW_BODY if n==NAME else (h2 if h2 else h)
        check(type(v)is list and len(v)==6 and type(v[0])is int and v[0]==i and prior.oid(v[1])and v[2]is True and v[3]==expected and prior.digest(v[4])and v[5]==default)
        out[n]=tuple(v[1:])
    check(len({v[0]for v in out.values()})==len(out))
    check(out["is_staff"][0]==ctx[0]and out["is_match_participant"][0]==ctx[1]and out["has_role"][0]==ctx[2])
    return out
def capture(s,root,stage,readonly,inv,emit):
    check(type(stage)is int and stage in (165,166))
    inherited,bu=j66.capture_inherited(s,root,165,readonly,inv,emit)
    check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None)
    digest=bu[7:-1].decode("ascii")
    s.write(old.SCOPE)
    for label,items in extra.groups(165):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j66_context");s.write(m.CTX_SQL);ctx=m.parse_ctx(s.line(512),165)
    emit("j66_buckets");s.write(r.BUCKET_SQL);buckets=r.parse_buckets(s.line(r.BUCKET_CAP),165,digest)
    emit("j66_columns");s.write(r.COL_SQL);cols=r.parse_columns(s.line(r.COL_CAP),165,ctx)
    emit("j66_targets");s.write(r.targets_sql(165));targets=parse_targets(s.line(r.TGT_CAP),stage,ctx)
    emit("j66_event");s.write(r.EVENT_ID_SQL);event=r.parse_event(s.line(16))
    emit("j66_coordinates");coord=None
    if stage>=164:
        s.write(r.COORD_SQL);raw=s.line(32768);ck=r.frame(raw,32768)
        check(type(ck)is list and len(ck)==3 and prior.oid(ck[0])and type(ck[1])is str and type(ck[2])is str and ck[1]and ck[2])
        node=policy.parse_node(ck[1]);check(m.check_coordinate_ast(node,*r.coord_columns(cols),ctx)is True);coord=(ck[0],node,ck[2])
    emit("j66_binding")
    pol=inherited[1][0][0][1]
    check({k for k in m.DROP_STORAGE if k in pol}==(set(m.DROP_STORAGE)if stage==160 else set()))
    check((m.RES_POLICY in pol)==(stage>=164))
    if stage<=161:m.expected_staff(pol,inv[2],ctx)
    s.write(old.RESTORE)
    return (stage,inherited,digest,buckets,ctx,cols,targets,event,coord)
def projection(s,frame,md5,pair,inv,prior_bucket_sha):
    check(frame[2]==prior_bucket_sha)
    j66.verify_projection(s,frame,md5,pair,inv)
def transition(b,a,emit):
    check(type(b)is tuple and type(a)is tuple and len(b)==len(a)==9 and (b[0],a[0])==(165,166))
    bb,ab=b[1],a[1]
    bs,ass=bb[1][0][0][0],ab[1][0][0][0]
    emit("catalog_delta");check(type(bs)is dict and type(ass)is dict and set(bs)==set(ass) and KEY in bs and {k for k in bs if bs[k]!=ass[k]}=={KEY})
    bt,at=b[6],a[6]
    emit("body_delta");check(set(bt)==set(at) and NAME in bt and bt[NAME][2]==OLD_BODY and at[NAME][2]==NEW_BODY)
    check(bt[NAME][:2]==at[NAME][:2] and bt[NAME][3:]==at[NAME][3:] and all(bt[k]==at[k]for k in bt if k!=NAME))
    emit("all_other_metadata_equal")
    # Exact original snapshot equality except explicitly named full catalog
    # body record and separately pinned target body digest.
    check(bb[0]==ab[0] and bb[2:]==ab[2:] and bb[1][1:]==ab[1][1:] and bb[1][0][1:]==ab[1][0][1:] and bb[1][0][0][1:]==ab[1][0][0][1:])
    check(b[2:6]==a[2:6] and b[7:]==a[7:])
    return True
def sequence(root,source,connect,probe,legacy_stock_md5,prior_pair,prior_bucket_sha):
    check(admit(source)==source and type(legacy_stock_md5)is str and re.fullmatch("[0-9a-f]{32}",legacy_stock_md5)is not None)
    check(type(prior_pair)is tuple and len(prior_pair)==2 and all(prior.oid(x)for x in prior_pair)and prior_pair[0]!=prior_pair[1] and prior.digest(prior_bucket_sha))
    note("J67:165:package_before");pkg=probe()
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);note("J67:165:base_seed");inv=seed(s,prior_bucket_sha)
        current=capture(s,root,165,True,inv,lambda v:note("J67:165:base:"+v));note("J67:165:base_projection");projection(s,current,legacy_stock_md5,prior_pair,inv,prior_bucket_sha)
        s.write(b"ROLLBACK;\n");s.finish()
    note("J67:165:base_verified")
    p="J67:166:";note(p+"package_pre");check(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN);before=capture(s,root,165,False,inv,lambda v:note(p+"pre:"+v))
        note(p+"pre_equal");check(before==current);note(p+"pre_projection");projection(s,before,legacy_stock_md5,prior_pair,inv,prior_bucket_sha)
        note(p+"source_possible");s.write(source);marker(s,"source");note(p+"source_ack")
        after=capture(s,root,166,False,inv,lambda v:note(p+"post:"+v));check(transition(before,after,lambda v:note(p+v))is True)
        note(p+"post_projection");projection(s,after,legacy_stock_md5,prior_pair,inv,prior_bucket_sha)
        note(p+"package_checked");check(probe()==pkg);note(p+"post_verified");note(p+"commit_possible");s.write(b"COMMIT;\n");marker(s,"commit");note(p+"commit_ack");s.finish()
    note(p+"package_post");check(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);fresh=capture(s,root,166,True,inv,lambda v:note(p+"readback:"+v))
        check(fresh==after);note(p+"readback_projection");projection(s,fresh,legacy_stock_md5,prior_pair,inv,prior_bucket_sha);s.write(b"ROLLBACK;\n");s.finish()
    note(p+"fresh_verified");note(p+"done");return ORDINALS,prior_pair,prior_bucket_sha
def run(root,cid,work,legacy_stock_md5,prior_pair,prior_bucket_sha):
    root=Path(root).resolve(strict=True)
    try:return sequence(root,read_source(root),lambda:j59.Session(cid,work),lambda:ext.package(cid,work),legacy_stock_md5,prior_pair,prior_bucket_sha)
    except Exception:raise old.HOLD("J67 not verified; dispose without retry")from None
