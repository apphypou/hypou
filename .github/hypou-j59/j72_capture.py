"""HELD source-only J72 172–175 inherited receipt capture/projection.
Requires actual same-run171, exact rebind of all predecessor files and new
independent review. No SQL/provider/client execution or runtime activation.
The copied inherited functions have narrow, source-derived replacements;
never mutate imported historical modules or widen their accepted states.
"""
import hashlib,re
from dataclasses import dataclass
import stock
import j61_control as old
import j61_catalog as catalog
import j61_shape as shape
import j62_control as j62
import j62_policy as policy
import j62_rte_evolution as evo
import j63_control as j63
import j63_meta as prior
import j64_control as j64
import j64_ext as ext
import j64_meta as prior_meta
import j65_control as j65
import j65_meta as m65
import j65_capture as c65
import j65_receipts as r65
import j66_control as j66
import j66_meta as m66
import j66_receipts as r66
import j68_control as j68
import j68_meta as h68
import j68_raw as hraw
import j69_meta as m69
import j69_acl as acl70
import j70_control as j70
import j71_capture as c71
import j71_inventory_meta as inventory
import j71_routines as routines
# New exact stage metadata helper supplied separately; no executable bridge
# until frozen and all previous official receipts are verified.
import j72_meta as meta
ck=prior.ck
check=old.check
ORDINALS=(172,173,174,175)
STAGES=(171,)+ORDINALS
KINDS=("moderation","wishlist","push","account_deletion")
OLD_KIND=shape.check_in("background_jobs","background_jobs_kind_check","kind",KINDS)
NEW_KIND=shape.check_in("background_jobs","background_jobs_kind_check","kind",KINDS+("chat_media_cleanup",))
def stage_ok(stage):ck(type(stage)is int and stage in STAGES)
def shape_after172():
    raw=j63.shape_after(155);a,b=OLD_KIND.encode(),NEW_KIND.encode()
    ck(raw.count(a)==1 and raw.count(b)==0)
    return raw.replace(a,b)
def protected_groups172():
    groups=prior.protected_groups(155);out=[]
    ck(sum(items.count(OLD_KIND)for _,items in groups)==1 and sum(items.count(NEW_KIND)for _,items in groups)==0)
    for label,items in groups:
        if label=="jobs_shape":ck(items.count(OLD_KIND)==1);items=tuple(NEW_KIND if v==OLD_KIND else v for v in items)
        else:ck(OLD_KIND not in items)
        out.append((label,items))
    return tuple(out)
def capture_inherited172(s,root,stage,readonly,inv,emit):
    ck(type(stage)is int and stage in (172,173,174,175))
    # Exact inherited J64/J65 capture steps; only expected bucket digest
    # evolution and sterile directory change are handled separately.
    s.write(old.SCOPE)
    emit("sterile");j66.sterile(s,165,readonly)
    emit("catalog");frames=catalog.frames();check(type(frames)is tuple and 1<=len(frames)<=32)
    lines=[]
    for sql,cap in frames:
        check(type(sql)is bytes and type(cap)is int and 1<=cap<=1048576);s.write(sql);lines.append(s.line(cap))
    snap=catalog.parse(tuple(lines));check(snap is not None)
    emit("stock");s.write(stock.QUERY);st=s.line(71);check(re.fullmatch(rb"stock:[0-9a-f]{64}\n",st)is not None and st==inv[0][0])
    emit("bucket");s.write(old.BUCKET_SQL);bu=s.line(72);check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None)
    emit("routine151");old.scalar(s,old.batch.routine_check_sql(root,151).encode())
    emit("shape155");old.scalar(s,shape_after172())
    emit("absence152");old.scalar(s,j62.ABSENCE)
    emit("extensions");s.write(j62.EXTENSIONS);ex=s.line(69);check(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ex)is not None and ex==inv[1])
    emit("shape147");old.scalar(s,shape.check_sql(147).encode());s.write(old.RESTORE)
    emit("policy");uid,pol=policy.read(s)
    emit("columns");s.write(old.SCOPE);s.write(evo.COL_SQL);cols=evo.parse_catalog(s.line(evo.COL_CAP));s.write(old.RESTORE)
    emit("invariant");check(uid==inv[2]and cols==inv[3])
    emit("keyset");check({("policy",)+k for k in pol if k[0]=="public"}=={k for k in snap if k[:2]==("policy","public")})
    s.write(old.SCOPE)
    for label,items in protected_groups172():
        emit(label);old.scalar(s,prior.bool_sql(items))
    emit("identity155");s.write(prior.ID_SQL);identity=prior.parse_id(s.line(prior.ID_CAP),155);s.write(old.RESTORE)
    s.write(old.SCOPE)
    for label,items in ext.groups(157):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("extension_snapshot");s.write(ext.SNAP_SQL);es=ext.parse_snap(s.line(ext.CAP),157)
    for label,items in prior_meta.groups(157):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("settings_identity");sid=j64.settings_identity(s,157);s.write(old.RESTORE)
    core=(((snap,pol),identity),es,None,sid)
    s.write(old.SCOPE)
    for label,items in c65.new_groups(160):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("context");s.write(m65.oid_sql());ctx=m65.parse_context(s.line(256));check(ctx[3:]==(16,2950)and uid[1]==2950 and ctx[0]!=uid[0])
    emit("raw_stock");s.write(c65.STOCK_SQL);raw=c65.parse_stock(s.line(c65.STOCK_CAP));raw_by_name=r65.parse_raw_stock(raw,pol,ctx[1])
    emit("stage_targets");s.write(c65.target_sql(160));targets=j68.parse_c65_targets(s.line(c65.TARGET_CAP),167)
    emit("binding");m65.expected_ast(pol,uid,ctx)
    check({("policy",)+k for k in pol if k[0]=="public"or k[:2]==("storage","objects")}=={k for k in snap if k[:2]==("policy","public")or k[:3]==("policy","storage","objects")})
    check(set(m65.NEW_STORAGE)<=set(pol)and dict((v[0],v)for v in targets)["is_user_suspended"][1]==ctx[0])
    s.write(old.RESTORE)
    return (160,core,inv,ctx,raw_by_name,targets),bu

def capture_base172(s,root,stage,readonly,inv,inv71,emit):
    # Inherited J64/J65/J68 scope uses exact existing stage167 checks. Only
    # c66 groups, column/target parsers change, because #171 adds exact fields.
    inherited,bu=capture_inherited172(s,root,stage,readonly,inv,emit)
    ck(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None)
    digest=bu[7:-1].decode("ascii")
    s.write(old.SCOPE)
    for label,items in c71.stage_groups(171):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j66_context");s.write(m66.CTX_SQL);ctx=m66.parse_ctx(s.line(512),165)
    emit("j66_buckets");s.write(r66.BUCKET_SQL);buckets=r66.parse_buckets(s.line(r66.BUCKET_CAP),165,digest)
    emit("j66_columns");s.write(r66.COL_SQL);cols=c71.parse_columns171(s.line(r66.COL_CAP),ctx,inv71)
    emit("j66_targets");s.write(r66.targets_sql(165));targets=c71.parse_targets171(s.line(r66.TGT_CAP),ctx)
    emit("j66_event");s.write(r66.EVENT_ID_SQL);event=r66.parse_event(s.line(16))
    emit("j66_coordinates");s.write(r66.COORD_SQL);r=s.line(32768);row=r66.frame(r,32768)
    ck(type(row)is list and len(row)==3 and prior.oid(row[0])and type(row[1])is str and type(row[2])is str and bool(row[1])and bool(row[2]))
    node=j68.policy.parse_node(row[1]);ck(m66.check_coordinate_ast(node,*r66.coord_columns(cols),ctx)is True);coord=(row[0],node,row[2])
    emit("j66_binding");pol=inherited[1][0][0][1]
    ck({k for k in m66.DROP_STORAGE if k in pol}==set()and m66.RES_POLICY in pol)
    s.write(old.RESTORE)
    return (167,inherited,digest,buckets,ctx,cols,targets,event,coord)

def capture68_172(s,root,stage,readonly,inv,inv71,emit):
    b=capture_base172(s,root,stage,readonly,inv,inv71,emit)
    pol=b[1][1][0][0][1];role=b[1][3][2];rel=b[1][3][1]
    s.write(old.SCOPE);emit("j68_safety");old.scalar(s,prior.bool_sql(h68.SAFETY))
    emit("j68_functions");old.scalar(s,prior.bool_sql(h68.function_gates(167)))
    emit("j68_raw_context")
    j68.raw_context_step("ctx_folder_write_hold",lambda:s.write(b"SELECT 'storage.foldername(text)'::regprocedure::oid::bigint;\n"))
    folder_raw=j68.raw_context_step("ctx_folder_line_hold",lambda:s.line(16))
    folder=j68.raw_context_step("ctx_folder_parse_hold",lambda:r66.parse_event(folder_raw))
    j68.raw_context_step("ctx_catalog_write_hold",lambda:s.write(hraw.CAT_SQL))
    catalog_raw=j68.raw_context_step("ctx_catalog_line_hold",lambda:s.line(hraw.CAT_CAP))
    context=hraw.parse_context(catalog_raw,inv[2][0],b[4][0],folder,rel,b[4][3],emit=j68.raw_context_note)
    # Exact current 23 columns bound to independent inventory; use only old
    # historical 20 names for stored #167 policy RTEs. Raw policy rows alone
    # are never changed or re-rendered by this projection.
    ctx=inventory.historical_context(context,171,inv71)
    emit("j68_policies");s.write(h68.POLICY_SQL);pair=h68.check_policies(s.line(h68.POLICY_CAP),167,pol,ctx,rel,role)
    emit("j68_targets");s.write(h68.NEW_TARGET_SQL);targets=h68.new_targets(s.line(h68.NEW_TARGET_CAP),167)
    emit("j68_triggers");s.write(h68.TRIGGER_SQL);triggers=h68.parse_triggers(s.line(h68.TRIGGER_CAP))
    emit("j68_buckets");ck(h68.bucket_gate(b[3],167)is True and r66.bucket_hash(b[3])==b[2])
    s.write(old.RESTORE)
    return (b,ctx,pair,targets,triggers)

def capture69_172(s,root,stage,readonly,inv,inv71,emit):
    inherited=capture68_172(s,root,stage,readonly,inv,inv71,emit)
    profile_oid=inherited[0][4][4];item_oid=inherited[0][4][3];match_oid=inv[3].matches.oid
    ck(all(prior.oid(v)for v in (profile_oid,item_oid,match_oid))and len({profile_oid,item_oid,match_oid})==3)
    s.write(old.SCOPE)
    for label,items in m69.groups(169):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j69_targets");s.write(m69.targets_sql(169));targets=m69.parse_targets(s.line(m69.TARGET_CAP),169)
    emit("j69_trigger_rows");s.write(m69.TRIGGER_SQL);triggers=m69.parse_triggers(s.line(m69.TRIGGER_CAP),169,profile_oid,item_oid,targets[m69.FUNS[0][1]][0])
    emit("j69_index_rows");s.write(m69.INDEX_SQL);indexes=m69.parse_indexes(s.line(m69.INDEX_CAP),169,match_oid)
    s.write(old.RESTORE)
    return (169,inherited,profile_oid,item_oid,match_oid,targets,triggers,indexes)

def capture_prior(s,root,stage,readonly,inv,emit):
    stage_ok(stage)
    if stage==171:return c71.capture(s,root,171,readonly,inv,emit)
    # Future stages retain exactly stage171 inventory/routine receipts.
    # Strict same-session zero row guards independently on before and after.
    s.write(old.SCOPE);emit("j71_inventory_safety");old.scalar(s,prior.bool_sql(inventory.groups(171)))
    emit("j71_inventory_catalog");s.write(inventory.CAT_SQL);inv71=inventory.parse_catalog(s.line(inventory.CAT_CAP),171);s.write(old.RESTORE)
    inherited=capture69_172(s,root,stage,readonly,inv,inv71,emit)
    # Byte-identical J70 post-stage gates and raw parser; no ACL delta171.
    s.write(old.SCOPE);emit("j70_owner");old.scalar(s,prior.bool_sql(j70.OWNER_GATES));s.write(j70.OWNER_SQL);owner=r66.parse_event(s.line(16))
    emit("j70_default_acl");s.write(acl70.DEFAULT_SQL);defaults=acl70.parse_defaults(s.line(acl70.DEFAULT_CAP),owner)
    emit("j70_scope");s.write(acl70.SCOPE_SQL);acl=acl70.parse(s.line(acl70.CAP),170,owner)
    emit("j70_effective");old.scalar(s,prior.bool_sql(j70.effective(170)))
    s.write(old.RESTORE)
    ck(owner==inv71.owner)
    s.write(old.SCOPE)
    for label,items in routines.groups(171):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j71_target_rows");s.write(routines.targets_sql(171));targets=routines.parse_targets(s.line(routines.TARGET_CAP),171)
    emit("j71_trigger_rows");s.write(routines.TRIGGER_SQL);triggers=routines.parse_triggers(s.line(routines.TRIGGER_CAP),171,{"items":inherited[3],"matches":inherited[4]},targets)
    s.write(old.RESTORE)
    return c71.Frame(171,inherited,inv71,owner,acl,defaults,targets,triggers)

# Source-wide immutable safety: #172 CHECK is data-free and dormant routines
# never invoked. #174 lock/UPDATE can affect no row; reject enabled statement
# UPDATE triggers, rule rewrite, column-dependent foreign-key side effects,
# any existing application/storage/worker rows and non-owner contexts.
SAFETY=(
 "current_user='postgres' AND session_user='postgres' AND current_setting('session_replication_role')='origin' AND current_setting('standard_conforming_strings')='on'",
 "EXISTS(SELECT 1 FROM pg_roles WHERE rolname='postgres' AND NOT rolsuper AND rolbypassrls)",
 "NOT EXISTS(SELECT 1 FROM public.background_jobs) AND NOT EXISTS(SELECT 1 FROM public.items) AND NOT EXISTS(SELECT 1 FROM public.trade_item_reservations) AND NOT EXISTS(SELECT 1 FROM public.matches) AND NOT EXISTS(SELECT 1 FROM public.match_items)",
 "NOT EXISTS(SELECT 1 FROM public.messages) AND NOT EXISTS(SELECT 1 FROM public.conversations) AND NOT EXISTS(SELECT 1 FROM public.item_images) AND NOT EXISTS(SELECT 1 FROM public.item_videos) AND NOT EXISTS(SELECT 1 FROM storage.objects)",
 "NOT EXISTS(SELECT 1 FROM pg_trigger WHERE tgrelid='public.items'::regclass AND tgenabled IN ('O','A') AND (tgtype::integer&1)=0 AND (tgtype::integer&16)<>0)",
 "NOT EXISTS(SELECT 1 FROM pg_rewrite WHERE ev_class='public.items'::regclass)",
 "NOT EXISTS(SELECT 1 FROM pg_constraint c JOIN pg_attribute a ON a.attrelid='public.items'::regclass AND a.attname='reserved_quantity' AND a.attnum>0 AND NOT a.attisdropped WHERE c.contype='f' AND ((c.conrelid=a.attrelid AND a.attnum=ANY(c.conkey)) OR (c.confrelid=a.attrelid AND a.attnum=ANY(c.confkey))))",
)
PRE172=(
 "(SELECT count(*) FROM pg_constraint WHERE conrelid='public.background_jobs'::regclass AND conname='background_jobs_kind_check' AND contype='c' AND convalidated)=1",
 "NOT EXISTS(SELECT 1 FROM pg_constraint c JOIN pg_depend d ON d.refclassid='pg_constraint'::regclass AND d.refobjid=c.oid WHERE c.conrelid='public.background_jobs'::regclass AND c.conname='background_jobs_kind_check')",
)
CLEANUP_KEYS=(("storage","objects","Owners can remove unreferenced item image uploads"),("storage","objects","Owners can remove unreferenced item video uploads"))
def cleanup_keys(stage):
    stage_ok(stage);return CLEANUP_KEYS[:0 if stage<173 else 1 if stage<175 else 2]
@dataclass(frozen=True)
class Frame:
    stage:int
    inherited:c71.Frame
    new:object
def labels(stage):
    stage_ok(stage);return c71.labels()+("j72_sterile_scope",)+meta.labels(stage)
def capture(s,root,stage,readonly,inv,emit):
    stage_ok(stage)
    inherited=capture_prior(s,root,stage,readonly,inv,emit)
    ck(isinstance(inherited,c71.Frame)and inherited.stage==171)
    s.write(old.SCOPE);emit("j72_sterile_scope");old.scalar(s,prior.bool_sql(SAFETY+(PRE172 if stage==171 else ())));s.write(old.RESTORE)
    extra=meta.capture(s,stage,inherited,emit)
    return Frame(stage,inherited,extra)
def raw_frames(f):
    ck(isinstance(f,Frame)and isinstance(f.inherited,c71.Frame));stage_ok(f.stage)
    # J71 -> J69 frame -> J68 frame -> base -> J65 inherited -> catalog
    j=f.inherited.inherited;h=j[1];base=h[0];inner=base[1]
    ((snap,pol),identity),exts,unused,sid=inner[1]
    return j,h,base,inner,snap,pol,inner[4]
def project_stock(stage,raw,pair,media_pair,cleanup_pair):
    stage_ok(stage);keys=m65.NEW_STORAGE+h68.ADD+cleanup_keys(stage)
    ck(type(pair)is tuple and len(pair)==2 and type(media_pair)is tuple and len(media_pair)==2 and type(cleanup_pair)is tuple and len(cleanup_pair)==len(cleanup_keys(stage)))
    ids=pair+media_pair+cleanup_pair
    ck(len(ids)==len(keys)and all(prior.oid(v)for v in ids)and len(set(ids))==len(ids))
    fixed={k[2]:oid for k,oid in zip(keys,ids)}
    ck(len(fixed)==len(keys)and not(set(fixed)&set(r65.LEGACY_EXCLUDES)))
    ck(all(n in raw and raw[n][0]==oid for n,oid in fixed.items()))
    names={k[2]for k in cleanup_keys(stage)};all_new={k[2]for k in CLEANUP_KEYS}
    ck(set(raw)&all_new==names)
    # Re-run exact previously reviewed prior-name projection in memory only,
    # excluding solely verified physical additional policy IDs. Never invoke
    # old SQL against changed state: it would include the new rows.
    prior_raw={n:v for n,v in raw.items()if n not in names}
    expected,_=h68.stock_projection(167,prior_raw,pair,media_pair)
    members=[z for _,z in sorted(v for n,v in raw.items()if n not in set(r65.LEGACY_EXCLUDES)|set(fixed))]
    actual=hashlib.md5(b"["+b", ".join(members)+b"]").hexdigest();ck(actual==expected)
    retired=",".join(shape.lit(n)for n in sorted(r65.LEGACY_EXCLUDES))
    clauses=" OR ".join("(p.polname="+shape.lit(n)+" AND p.oid="+str(v)+"::oid)"for n,v in fixed.items())
    query=("SELECT md5(coalesce(jsonb_agg(to_jsonb(p) order by p.oid)::text,'[]')) from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname not in ("+retired+") AND NOT ("+clauses+");\n").encode()
    return actual,query
def projection(s,f,md5,pair,media_pair,inv,prior166_sha,prior167_sha):
    j,h,base,inner,snap,pol,raw=raw_frames(f);cleanup=meta.cleanup_ids(f.new)
    ck(type(pair)is tuple and len(pair)==2 and type(media_pair)is tuple and len(media_pair)==2 and type(cleanup)is tuple and len(cleanup)==len(cleanup_keys(f.stage))and len(set(pair+media_pair+cleanup))==4+len(cleanup))
    # Same projected legacy baseline and exact original physical four policy
    # receipts; no generic exclusion. Additional names/OIDs independently
    # bound to their strict hraw policy and routine metadata by meta.capture.
    ck(h[2]==media_pair and base[2]==prior167_sha and j65.accepted(inner)==pair)
    got,sql=project_stock(f.stage,raw,pair,media_pair,cleanup);ck(got==md5)
    if not cleanup:
        c71.projection(s,f.inherited,md5,pair,media_pair,inv,prior166_sha,prior167_sha);return
    s.write(old.SCOPE);s.write(sql);ck(s.line(33)==md5.encode()+b"\n")
    ck(r66.bucket_hash(h68.project_buckets(base[3],167))==prior166_sha)
    prev=inv[0][1];ck(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",prev)is not None and r66.bucket_hash(h68.project_buckets(base[3],167,True))==prev[7:-1].decode("ascii"))
    s.write(h68.BUCKET_PRIOR_SQL);ck(s.line(72)==b"BUCKET:"+prior166_sha.encode()+b"\n")
    s.write(h68.BUCKET_LEGACY_SQL);ck(s.line(72)==prev);s.write(old.RESTORE)
def catalog_delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is dict and type(a)is dict)
    add,drop,change=meta.catalog_sets(i)
    ck((set(a)-set(b),set(b)-set(a),{k for k in set(a)&set(b)if a[k]!=b[k]})==(add,drop,change));return True
def policies_delta(i,b,a,br,ar):
    ck(type(i)is int and i in ORDINALS)
    added=set(cleanup_keys(i))-set(cleanup_keys(i-1))
    names={k[2]for k in added}
    ck(set(a)-set(b)==added and set(b)<=set(a)and all(b[k]==a[k]for k in b))
    ck(set(ar)-set(br)==names and set(br)<=set(ar)and all(br[n]==ar[n]for n in br))
    ck(all(a[k][0]==ar[k[2]][0]and a[k][0]not in {v[0]for v in b.values()}for k in added))
    return True
def transition(i,b,a,emit):
    ck(type(i)is int and i in ORDINALS and isinstance(b,Frame)and isinstance(a,Frame)and (b.stage,a.stage)==(i-1,i))
    bj,bh,bb,bi,bs,bp,br=raw_frames(b);aj,ah,ab,ai,acs,ap,ar=raw_frames(a)
    emit("catalog_delta");ck(catalog_delta(i,bs,acs)is True)
    emit("policy_delta");ck(policies_delta(i,bp,ap,br,ar)is True)
    # Exact pre-existing function and trigger IDs across all prior scopes.
    prior_fids={v[0]for v in bb[6].values()}|{v[1]for v in bi[5]}|{v[0]for v in bh[3].values()}|{v[0]for v in bj[5].values()}|{v[0]for v in b.inherited.acl[5].values()}|{v[0]for v in b.inherited.targets.values()}
    prior_tids={v[0]for v in bj[6].values()}|set(bh[4])|{v[0]for v in b.inherited.triggers.values()}
    emit("new_metadata_delta");ck(meta.delta(i,b.new,a.new,frozenset(prior_fids),frozenset(prior_tids))is True)
    emit("all_prior_metadata_equal")
    x,y=b.inherited,a.inherited
    ck(x.stage==y.stage==171 and x.inventory==y.inventory and x.owner==y.owner and x.acl==y.acl and x.defaults==y.defaults and x.targets==y.targets and x.triggers==y.triggers)
    ck(bj[:1]==aj[:1]and bj[2:]==aj[2:]and bh[1:]==ah[1:]and bb[:1]==ab[:1]and bb[2:]==ab[2:]and bi[:1]==ai[:1]and bi[2:4]==ai[2:4]and bi[5:]==ai[5:])
    # Inner raw snapshot catalog and physical policies were checked above;
    # all other protected identity/extension/settings fields unchanged.
    ck(bi[1][0][1]==ai[1][0][1]and bi[1][1:]==ai[1][1:])
    return True
