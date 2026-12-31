"""HELD #187 exact staged capture and full immutable transition.
No activation until actual186, exact predecessor rebind and independent full scope review.
No actual application routine invocation, worker/provider/production.
"""
import hashlib,re
from dataclasses import dataclass
import j61_control as old
import j61_shape as shape
import j62_policy as policy
import j63_meta as prior
import j65_control as j65
import j65_meta as m65
import j65_receipts as r65
import j66_receipts as r66
import j68_meta as h68
import j69_acl as acl70
import j72_capture as c72
import j72_meta as m72
import j74_capture as previous
import j75_inherited as inc
import j75_bucket as bucket
import j75_routines as new
import j75_metadata as extra
ck=prior.ck
STAGES=(186,187)
def stage_ok(stage):ck(type(stage)is int and stage in STAGES)
DIR_CAP=524288
DIR_SQL=b"""WITH ns AS (SELECT oid,nspname::text n FROM pg_namespace WHERE nspname IN ('public','auth','storage'))
SELECT json_build_array(
(SELECT json_agg(json_build_array(c.oid::bigint,n.n,c.relname::text,c.relkind::text,c.relowner::bigint) ORDER BY c.oid) FROM pg_class c JOIN ns n ON n.oid=c.relnamespace),
(SELECT json_agg(json_build_array(p.oid::bigint,n.n,p.proname::text,replace(oidvectortypes(p.proargtypes),', ',','),encode(sha256(convert_to(to_jsonb(p)::text,'UTF8')),'hex')) ORDER BY p.oid) FROM pg_proc p JOIN ns n ON n.oid=p.pronamespace),
(SELECT json_agg(json_build_array(t.oid::bigint,t.tgrelid::bigint,t.tgname::text,t.tgfoid::bigint,t.tgisinternal,encode(sha256(convert_to(to_jsonb(t)::text,'UTF8')),'hex')) ORDER BY t.oid) FROM pg_trigger t JOIN pg_class c ON c.oid=t.tgrelid JOIN ns n ON n.oid=c.relnamespace)
)::text;
"""
@dataclass(frozen=True)
class Directory:
    rels:dict
    funcs:dict
    triggers:dict
def parse_dir(frame):
    a=policy.frame(frame,DIR_CAP);ck(type(a)is list and len(a)==3)
    rels={};funcs={};trigs={};last=0
    ck(type(a[0])is list and 1<=len(a[0])<=2048)
    for x in a[0]:
        ck(type(x)is list and len(x)==5 and prior.oid(x[0])and x[0]>last and x[1]in("public","auth","storage")and type(x[2])is str and bool(x[2])and type(x[3])is str and len(x[3])==1 and prior.oid(x[4]))
        rels[x[0]]=tuple(x[1:]);last=x[0]
    ck(len({(v[0],v[1])for v in rels.values()})==len(rels))
    ck(type(a[1])is list and 1<=len(a[1])<=2048);last=0
    for x in a[1]:
        ck(type(x)is list and len(x)==5 and prior.oid(x[0])and x[0]>last and x[1]in("public","auth","storage")and type(x[2])is str and bool(x[2])and type(x[3])is str and prior.digest(x[4]))
        funcs[x[0]]=tuple(x[1:]);last=x[0]
    ck(len({v[:3]for v in funcs.values()})==len(funcs))
    ck(type(a[2])is list and 1<=len(a[2])<=2048);last=0
    for x in a[2]:
        ck(type(x)is list and len(x)==6 and prior.oid(x[0])and x[0]>last and x[1]in rels and type(x[2])is str and bool(x[2])and prior.oid(x[3])and type(x[4])is bool and prior.digest(x[5]))
        trigs[x[0]]=tuple(x[1:]);last=x[0]
    ck(len({v[:2]for v in trigs.values()})==len(trigs))
    return Directory(rels,funcs,trigs)
def directory_delta(b,a,rr,meta):
    ck(isinstance(b,Directory)and isinstance(a,Directory)and isinstance(rr,new.Receipt)and isinstance(meta,extra.Receipt)and rr.stage==meta.stage==187)
    view=meta.viewer;ck(isinstance(view,extra.Viewer))
    want={view.oid:("public","video_viewers","r",rr.owner),view.pk:("public","video_viewers_pkey","i",rr.owner)}
    ck(len(want)==2 and set(a.rels)-set(b.rels)==set(want)and set(b.rels)<=set(a.rels)and all(b.rels[k]==a.rels[k]for k in b.rels)and all(a.rels[k]==v for k,v in want.items()))
    added={rr.targets[n][0]:n for n in new.NEW_FUNS};changed={rr.targets[v[0]][0]:v for v in new.FUNS if v[0]not in new.NEW_FUNS}
    ck(len(added)==2 and len(changed)==10 and set(a.funcs)-set(b.funcs)==set(added)and set(b.funcs)<=set(a.funcs))
    ck({k for k in b.funcs if b.funcs[k]!=a.funcs[k]}==set(changed))
    for k,n in added.items():ck(a.funcs[k][:3]==("public",n,""))
    for k,v in changed.items():ck(a.funcs[k][:3]==b.funcs[k][:3]==("public",v[0],v[1]))
    added_tr={r[2]:(r[3],r[1],r[4],False,r[20])for r in rr.triggers.values()}
    added_tr.update({k:(r[1],r[2],r[3],True,r[24])for k,r in meta.triggers.items()})
    ck(len(added_tr)==13 and set(a.triggers)-set(b.triggers)==set(added_tr)and set(b.triggers)<=set(a.triggers)and all(b.triggers[k]==a.triggers[k]for k in b.triggers)and all(a.triggers[k]==v for k,v in added_tr.items()))
    return True
@dataclass(frozen=True)
class Frame:
    stage:int
    inherited:previous.Frame
    directory:Directory
    routines:new.Receipt
    metadata:extra.Receipt
    bucket:bucket.Receipt
def labels(stage):stage_ok(stage);return previous.labels(186)+("j75_physical_directory",)+new.labels(stage)+extra.labels(stage)+bucket.labels()
def raw_frames(f):
    ck(isinstance(f,Frame));return c72.raw_frames(f.inherited.inherited.inherited)
def capture(s,root,stage,readonly,inv,bucket_sha,prior_rows,emit):
    stage_ok(stage);ck(type(readonly)is bool and prior.digest(bucket_sha))
    if stage==186:p=previous.capture(s,root,186,readonly,inv,emit)
    else:p=inc.capture187(s,root,readonly,inv,emit)
    ck(isinstance(p,previous.Frame)and p.stage==186 and p.inherited.stage==180 and p.inherited.inherited.stage==175 and p.inherited.inherited.inherited.stage==171)
    j,h,base,inner,snap,pol,raw=c72.raw_frames(p.inherited.inherited)
    ck(base[2]==bucket_sha and r66.bucket_hash(base[3])==bucket_sha)
    if prior_rows is None:ck(stage==186 and readonly);prior_rows=base[3]
    else:ck(type(prior_rows)is tuple and prior_rows==base[3])
    owner=p.inherited.inherited.inherited.owner;uid,role=inv[2][0],inner[3][2]
    items,profiles=base[4][3],base[4][4];video=h[1].rels["v"].oid;obj=inner[3][1]
    ck(all(prior.oid(v)for v in (owner,uid,role,items,profiles,video,obj)))
    s.write(old.SCOPE);emit("j75_physical_directory");s.write(DIR_SQL);directory=parse_dir(s.line(DIR_CAP));s.write(old.RESTORE)
    rr=new.capture(s,stage,pol,uid,role,owner,items,profiles,emit)
    md=extra.capture(s,stage,pol,role,uid,obj,profiles,video,owner,emit)
    bk=bucket.capture(s,bucket_sha,prior_rows,"fresh"if readonly else"pre"if stage==186 else"post",emit)
    return Frame(stage,p,directory,rr,md,bk)
def project_stock187(raw,pair,media,cleanup,avatar):
    ck(type(avatar)is tuple and len(avatar)==2 and len(set(pair+media+cleanup+avatar))==8 and all(prior.oid(v)for v in avatar))
    keys=m65.NEW_STORAGE+h68.ADD+c72.cleanup_keys(175)+extra.AVATAR_KEYS
    ids=pair+media+cleanup+avatar;fixed={k[2]:v for k,v in zip(keys,ids)}
    ck(len(keys)==len(ids)==len(fixed)==8 and not(set(fixed)&set(r65.LEGACY_EXCLUDES)))
    ck(all(n in raw and raw[n][0]==v for n,v in fixed.items()))
    added={k[2]for k in extra.AVATAR_KEYS};ck(set(raw)&added==added)
    prior_raw={n:v for n,v in raw.items()if n not in added}
    expected,_=c72.project_stock(175,prior_raw,pair,media,cleanup)
    members=[z for _,z in sorted(v for n,v in raw.items()if n not in set(r65.LEGACY_EXCLUDES)|set(fixed))]
    actual=hashlib.md5(b"["+b", ".join(members)+b"]").hexdigest();ck(actual==expected)
    retired=",".join(shape.lit(n)for n in sorted(r65.LEGACY_EXCLUDES))
    clauses=" OR ".join("(p.polname="+shape.lit(n)+" AND p.oid="+str(v)+"::oid)"for n,v in fixed.items())
    query=("SELECT md5(coalesce(jsonb_agg(to_jsonb(p) order by p.oid)::text,'[]')) from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname not in ("+retired+") AND NOT ("+clauses+");\n").encode()
    return actual,query
def projection(s,f,md5,pair,media,cleanup,inv,prior166_sha,prior167_sha):
    ck(isinstance(f,Frame)and f.stage in STAGES and f.bucket.digest==prior167_sha)
    if f.stage==186:
        ck(extra.avatar_ids(f.metadata)==())
        previous.projection(s,f.inherited,md5,pair,media,cleanup,inv,prior166_sha,prior167_sha);return
    j,h,base,inner,snap,pol,raw=raw_frames(f)
    ck(type(pair)is tuple and len(pair)==2 and type(media)is tuple and len(media)==2 and type(cleanup)is tuple and len(cleanup)==2)
    ck(h[2]==media and base[2]==prior167_sha and j65.accepted(inner)==pair and m72.cleanup_ids(f.inherited.inherited.inherited.new)==cleanup)
    avatar=extra.avatar_ids(f.metadata);got,sql=project_stock187(raw,pair,media,cleanup,avatar);ck(got==md5)
    s.write(old.SCOPE);s.write(sql);ck(s.line(33)==md5.encode()+b"\n")
    ck(r66.bucket_hash(h68.project_buckets(base[3],167))==prior166_sha)
    prev=inv[0][1];ck(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",prev)is not None and r66.bucket_hash(h68.project_buckets(base[3],167,True))==prev[7:-1].decode("ascii"))
    s.write(h68.BUCKET_PRIOR_SQL);ck(s.line(72)==b"BUCKET:"+prior166_sha.encode()+b"\n")
    s.write(h68.BUCKET_LEGACY_SQL);ck(s.line(72)==prev);s.write(old.RESTORE)
def catalog_delta(b,a):
    add,drop,change=new.catalog_sets();add|=extra.catalog_additions()
    ck(type(b)is dict and type(a)is dict and len(add)==20 and not drop and len(change)==18)
    ck((set(a)-set(b),set(b)-set(a),{k for k in set(a)&set(b)if a[k]!=b[k]})==(add,drop,change));return True
def policy_delta(b,a,br,ar,rr,md):
    keys=set(extra.AVATAR_KEYS+(extra.VIEW_KEY,new.SWIPE_KEY));ck(len(keys)==4 and set(a)-set(b)==keys and set(b)<=set(a)and all(a[k]==b[k]for k in b))
    ck(all(len(v)==9 and prior.oid(v[0])for v in (*b.values(),*a.values()))and len({v[0]for v in b.values()})==len(b)and len({v[0]for v in a.values()})==len(a))
    ck(not {a[k][0]for k in keys}&{v[0]for v in b.values()})
    ck(tuple(a[k][0]for k in extra.AVATAR_KEYS)==extra.avatar_ids(md)and a[extra.VIEW_KEY]==md.policy and a[new.SWIPE_KEY]==rr.swipe)
    names={k[2]for k in extra.AVATAR_KEYS}
    ck(set(ar)-set(br)==names and set(br)<=set(ar)and all(ar[k]==br[k]for k in br))
    ck(all(ar[k[2]][0]==a[k][0]for k in extra.AVATAR_KEYS));return True
def body_delta(b,a,changed,index,rr):
    ck(type(b)is dict and type(a)is dict and set(b)==set(a)and set(changed)<=set(b))
    for n,x in b.items():
        y=a[n];ck(type(x)is tuple and type(y)is tuple and len(x)==len(y)and x[:index]==y[:index]and x[index+1:]==y[index+1:]and ((x[index]!=y[index])is(n in changed)))
        if n in changed:ck(x[0]==y[0]==rr.targets[n][0]and y[index]==rr.targets[n][3]==inc.changed_body(n))
    return True
def old_acl_delta(b,a,rr):
    ck(type(b)is tuple and type(a)is tuple and len(b)==len(a)==8 and b[:3]==a[:3]and b[6:]==a[6:])
    ck(type(b[4])is dict and type(a[4])is dict and set(b[4])==set(a[4])and acl70.INSERT_COLS|{"read_at"}<=set(b[4]))
    for n,x in b[4].items():
        y=a[4][n];ck(type(x)is tuple and type(y)is tuple and len(x)==len(y)==3 and x[:2]==y[:2]and prior.digest(x[1]))
        if n in acl70.INSERT_COLS:ck(x[2]==frozenset((acl70.grant("authenticated","INSERT"),))and y[2]==frozenset())
        else:ck(x==y)
    ck(b[3]-a[3]=={acl70.grant("anon","INSERT")}and a[3]<=b[3])
    ck(set(b[5])==set(a[5])==set(acl70.FUNS))
    for n,x in b[5].items():
        y=a[5][n];ck(x[:4]==y[:4]and x[5:]==y[5:]and ((x[4]!=y[4])is(n==acl70.FUNS[0])))
        if n==acl70.FUNS[0]:ck(x[0]==y[0]==rr.targets["enforce_messages_update_guard"][0]and y[4]==rr.targets["enforce_messages_update_guard"][3])
    return True
def transition(b,a,emit):
    ck(isinstance(b,Frame)and isinstance(a,Frame)and(b.stage,a.stage)==STAGES)
    bj,bh,bb,bi,bs,bp,br=raw_frames(b);aj,ah,ab,ai,acs,ap,ar=raw_frames(a)
    emit("catalog_delta");ck(catalog_delta(bs,acs)is True)
    emit("all_policy_and_stock_delta");ck(policy_delta(bp,ap,br,ar,a.routines,a.metadata)is True)
    prior_policy=frozenset(v[0]for v in bp.values());prior_trig=frozenset(b.directory.triggers);prior_rel=frozenset(b.directory.rels);prior_target=frozenset(b.directory.funcs)
    emit("routine_acl_trigger_delta");ck(new.delta(b.routines,a.routines,prior_policy,prior_trig,prior_target)is True)
    emit("avatar_viewer_delta");ck(extra.delta(b.metadata,a.metadata,prior_policy,prior_trig,prior_rel)is True)
    emit("all_physical_identity_delta");ck(directory_delta(b.directory,a.directory,a.routines,a.metadata)is True)
    emit("avatar_bucket_idempotent");ck(b.bucket==a.bucket)
    # Exact earlier raw stage adapters: every unchanged object remains equal.
    emit("prior_body_acl_delta")
    ck(body_delta(bb[6],ab[6],{"reserve_trade_items"},2,a.routines)is True)
    p,q=b.inherited,a.inherited
    ck(p.stage==q.stage==186 and p.new.stage==q.new.stage==186 and p.new.owner==q.new.owner and p.new.rels==q.new.rels and p.new.colacls==q.new.colacls and p.new.table==q.new.table and p.new.policies==q.new.policies)
    ck(body_delta(p.new.targets,q.new.targets,{"soft_delete_item","increment_video_view"},3,a.routines)is True)
    p,q=p.inherited,q.inherited
    ck(p.stage==q.stage==180 and p.new==q.new)
    p,q=p.inherited,q.inherited
    ck(p.stage==q.stage==175 and p.new.stage==q.new.stage==175 and p.new.jobs==q.new.jobs and p.new.policies==q.new.policies and p.new.trigger==q.new.trigger)
    ck(body_delta(p.new.targets,q.new.targets,{"soft_delete_message"},1,a.routines)is True)
    p,q=p.inherited,q.inherited
    ck(p.stage==q.stage==171 and p.inventory==q.inventory and p.owner==q.owner and p.defaults==q.defaults and p.triggers==q.triggers)
    ck(body_delta(p.targets,q.targets,{"create_quantity_proposal","reserve_trade_items"},3,a.routines)is True and old_acl_delta(p.acl,q.acl,a.routines)is True)
    emit("prior_raw_trigger_delta")
    add69={(r[3],r[1]):(r[2],r[6],r[4],r[20])for n,r in a.routines.triggers.items()if n in("items","profiles")}
    ck(len(add69)==2 and set(aj[6])-set(bj[6])==set(add69)and set(bj[6])<=set(aj[6])and all(bj[6][k]==aj[6][k]for k in bj[6])and all(aj[6][k]==v for k,v in add69.items()))
    add68=extra.item_video_fk_additions(a.metadata)
    ck(len(add68)==2 and set(ah[4])-set(bh[4])==set(add68)and set(bh[4])<=set(ah[4])and all(bh[4][k]==ah[4][k]for k in bh[4])and all(ah[4][k]==v for k,v in add68.items()))
    emit("all_prior_metadata_equal")
    ck(bj[:1]==aj[:1]and bj[2:6]==aj[2:6]and bj[7:]==aj[7:]and bh[1:4]==ah[1:4]and bb[:1]==ab[:1]and bb[2:6]==ab[2:6]and bb[7:]==ab[7:]and bi[:1]==ai[:1]and bi[2:4]==ai[2:4]and bi[5:]==ai[5:])
    ck(bi[1][0][1]==ai[1][0][1]and bi[1][1:]==ai[1][1:])
    return True
