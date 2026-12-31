"""HELD source-only J73 176–180 exact inherited capture/projection.
Requires official actual175, exact prior source rebind and independent review.
No runtime, data, provider, worker or application routine invocation.
Only source-proven #177 ACL expectation changes in inherited guards.
"""
import re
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
import j72_capture as c72
import j72_meta as m72
import j73_meta as meta
ck=prior.ck
check=old.check
STAGES=meta.STAGES
ORDINALS=meta.ORDINALS
def stage_ok(stage):meta.stage_ok(stage)
def suspension_groups177():
    # This sole changed ACL expression appears exactly twice in prior groups:
    # suspension and staff (staff_shape includes security_shape).
    old_acl=shape.exact_function_acl(m65.SUSPENSION,shape.FALL)
    new_acl=shape.exact_function_acl(m65.SUSPENSION,shape.AUTH)
    groups=c65.new_groups(160);out=[]
    ck(sum(items.count(old_acl)for _,items in groups)==2 and sum(items.count(new_acl)for _,items in groups)==0)
    for label,items in groups:
        if label in ("suspension","staff"):ck(items.count(old_acl)==1);items=tuple(new_acl if x==old_acl else x for x in items)
        else:ck(old_acl not in items)
        out.append((label,items))
    return tuple(out)
def capture_inherited177(s,root,stage,readonly,inv,emit):
    ck(type(stage)is int and stage in (177,178,179,180))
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
    emit("shape155");old.scalar(s,c72.shape_after172())
    emit("absence152");old.scalar(s,j62.ABSENCE)
    emit("extensions");s.write(j62.EXTENSIONS);ex=s.line(69);check(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ex)is not None and ex==inv[1])
    emit("shape147");old.scalar(s,shape.check_sql(147).encode());s.write(old.RESTORE)
    emit("policy");uid,pol=policy.read(s)
    emit("columns");s.write(old.SCOPE);s.write(evo.COL_SQL);cols=evo.parse_catalog(s.line(evo.COL_CAP));s.write(old.RESTORE)
    emit("invariant");check(uid==inv[2]and cols==inv[3])
    emit("keyset");check({("policy",)+k for k in pol if k[0]=="public"}=={k for k in snap if k[:2]==("policy","public")})
    s.write(old.SCOPE)
    for label,items in c72.protected_groups172():
        emit(label);old.scalar(s,prior.bool_sql(items))
    emit("identity155");s.write(prior.ID_SQL);identity=prior.parse_id(s.line(prior.ID_CAP),155);s.write(old.RESTORE)
    s.write(old.SCOPE)
    for label,items in ext.groups(157):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("extension_snapshot");s.write(ext.SNAP_SQL);es=ext.parse_snap(s.line(ext.CAP),157)
    for label,items in prior_meta.groups(157):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("settings_identity");sid=j64.settings_identity(s,157);s.write(old.RESTORE)
    core=(((snap,pol),identity),es,None,sid)
    s.write(old.SCOPE)
    for label,items in suspension_groups177():emit(label);old.scalar(s,prior.bool_sql(items))
    emit("context");s.write(m65.oid_sql());ctx=m65.parse_context(s.line(256));check(ctx[3:]==(16,2950)and uid[1]==2950 and ctx[0]!=uid[0])
    emit("raw_stock");s.write(c65.STOCK_SQL);raw=c65.parse_stock(s.line(c65.STOCK_CAP));raw_by_name=r65.parse_raw_stock(raw,pol,ctx[1])
    emit("stage_targets");s.write(c65.target_sql(160));targets=j68.parse_c65_targets(s.line(c65.TARGET_CAP),167)
    emit("binding");m65.expected_ast(pol,uid,ctx)
    check({("policy",)+k for k in pol if k[0]=="public"or k[:2]==("storage","objects")}=={k for k in snap if k[:2]==("policy","public")or k[:3]==("policy","storage","objects")})
    check(set(m65.NEW_STORAGE)<=set(pol)and dict((v[0],v)for v in targets)["is_user_suspended"][1]==ctx[0])
    s.write(old.RESTORE)
    return (160,core,inv,ctx,raw_by_name,targets),bu

def capture_base177(s,root,stage,readonly,inv,inv71,emit):
    # Inherited J64/J65/J68 scope uses exact existing stage167 checks. Only
    # c66 groups, column/target parsers change, because #171 adds exact fields.
    inherited,bu=capture_inherited177(s,root,stage,readonly,inv,emit)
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

def capture68_177(s,root,stage,readonly,inv,inv71,emit):
    b=capture_base177(s,root,stage,readonly,inv,inv71,emit)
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

def capture69_177(s,root,stage,readonly,inv,inv71,emit):
    inherited=capture68_177(s,root,stage,readonly,inv,inv71,emit)
    profile_oid=inherited[0][4][4];item_oid=inherited[0][4][3];match_oid=inv[3].matches.oid
    ck(all(prior.oid(v)for v in (profile_oid,item_oid,match_oid))and len({profile_oid,item_oid,match_oid})==3)
    s.write(old.SCOPE)
    for label,items in m69.groups(169):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j69_targets");s.write(m69.targets_sql(169));targets=m69.parse_targets(s.line(m69.TARGET_CAP),169)
    emit("j69_trigger_rows");s.write(m69.TRIGGER_SQL);triggers=m69.parse_triggers(s.line(m69.TRIGGER_CAP),169,profile_oid,item_oid,targets[m69.FUNS[0][1]][0])
    emit("j69_index_rows");s.write(m69.INDEX_SQL);indexes=m69.parse_indexes(s.line(m69.INDEX_CAP),169,match_oid)
    s.write(old.RESTORE)
    return (169,inherited,profile_oid,item_oid,match_oid,targets,triggers,indexes)

def capture_prior177(s,root,stage,readonly,inv,emit):
    ck(type(stage)is int and stage in(177,178,179,180))
    # Future stages retain exactly stage171 inventory/routine receipts.
    # Strict same-session zero row guards independently on before and after.
    s.write(old.SCOPE);emit("j71_inventory_safety");old.scalar(s,prior.bool_sql(inventory.groups(171)))
    emit("j71_inventory_catalog");s.write(inventory.CAT_SQL);inv71=inventory.parse_catalog(s.line(inventory.CAT_CAP),171);s.write(old.RESTORE)
    inherited=capture69_177(s,root,stage,readonly,inv,inv71,emit)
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


# All prior171–175 scopes and proofs remain exact except that source177
# restricts three helper ACLs. No old policy or stored context is rewritten.
@dataclass(frozen=True)
class Frame:
    stage:int
    inherited:c72.Frame
    new:meta.Receipt
def labels(stage):
    stage_ok(stage);return c72.labels(175)+meta.labels(stage)
def capture(s,root,stage,readonly,inv,emit):
    stage_ok(stage)
    if stage<177:
        inherited=c72.capture(s,root,175,readonly,inv,emit)
    else:
        prior71=capture_prior177(s,root,stage,readonly,inv,emit)
        ck(isinstance(prior71,c71.Frame)and prior71.stage==171)
        # Exact J72 final-stage sterile scope and all already approved new
        # job/cleanup/body/trigger metadata; none changes in 176–180.
        s.write(old.SCOPE);emit("j72_sterile_scope");old.scalar(s,prior.bool_sql(c72.SAFETY));s.write(old.RESTORE)
        extra=m72.capture(s,175,prior71,emit)
        inherited=c72.Frame(175,prior71,extra)
    ck(isinstance(inherited,c72.Frame)and inherited.stage==175)
    new=meta.capture(s,stage,inherited,emit)
    return Frame(stage,inherited,new)
def projection(s,f,md5,pair,media_pair,cleanup_pair,inv,prior166_sha,prior167_sha):
    ck(isinstance(f,Frame)and type(pair)is tuple and len(pair)==2 and type(media_pair)is tuple and len(media_pair)==2 and type(cleanup_pair)is tuple and len(cleanup_pair)==2 and len(set(pair+media_pair+cleanup_pair))==6 and all(prior.oid(v)for v in pair+media_pair+cleanup_pair))
    ck(m72.cleanup_ids(f.inherited.new)==cleanup_pair)
    c72.projection(s,f.inherited,md5,pair,media_pair,inv,prior166_sha,prior167_sha)
def catalog_delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is dict and type(a)is dict)
    add,drop,change=meta.catalog_sets(i)
    ck((set(a)-set(b),set(b)-set(a),{k for k in set(a)&set(b)if b[k]!=a[k]})==(add,drop,change));return True
def inherited_target_delta(i,b,a,bt,at):
    ck(type(i)is int and i in ORDINALS)
    # J65 and J66 older fingerprints include proacl. Exactly these three
    # other digests change when the independently proven ACL177 changes.
    bx,by=b[0],a[0];cx,cy=b[1],a[1]
    old={r[0]:r for r in bx};new={r[0]:r for r in by}
    ck(set(old)==set(new)==set(r65.FIXED)and len(bx)==len(by)==len(old))
    for n,x in old.items():
        y=new[n];ck(x[:4]==y[:4]and x[5:]==y[5:]and ((x[4]!=y[4])is(i==177 and n=="is_user_suspended")))
        if n=="is_user_suspended":ck(x[1]==bt[n][0]and y[1]==at[n][0]and x[3]==bt[n][3]and y[3]==at[n][3])
    ck(set(cx)==set(cy)=={v[0]for v in r66.TARGETS})
    for n,x in cx.items():
        y=cy[n];ck(x[:3]==y[:3]and x[4:]==y[4:]and ((x[3]!=y[3])is(i==177 and n in("is_staff","has_role"))))
        if n in("is_staff","has_role"):ck(x[0]==bt[n][0]and y[0]==at[n][0]and x[2]==bt[n][3]and y[2]==at[n][3])
    return True
def transition(i,b,a,emit):
    ck(type(i)is int and i in ORDINALS and isinstance(b,Frame)and isinstance(a,Frame)and (b.stage,a.stage)==(i-1,i))
    bj,bh,bb,bi,bs,bp,br=c72.raw_frames(b.inherited);aj,ah,ab,ai,acs,ap,ar=c72.raw_frames(a.inherited)
    emit("catalog_delta");ck(catalog_delta(i,bs,acs)is True)
    emit("exact_acl_body_delta");ck(meta.delta(i,b.new,a.new)is True)
    emit("inherited_target_acl_delta");ck(inherited_target_delta(i,(bi[5],bb[6]),(ai[5],ab[6]),b.new.targets,a.new.targets)is True)
    emit("all_prior_metadata_equal")
    ck(b.inherited.stage==a.inherited.stage==175 and b.inherited.new==a.inherited.new and bp==ap and br==ar)
    x,y=b.inherited.inherited,a.inherited.inherited
    ck(x.stage==y.stage==171 and x.inventory==y.inventory and x.owner==y.owner and x.acl==y.acl and x.defaults==y.defaults and x.targets==y.targets and x.triggers==y.triggers)
    ck(bj[:1]==aj[:1]and bj[2:]==aj[2:]and bh[1:]==ah[1:]and bb[:1]==ab[:1]and bb[2:6]==ab[2:6]and bb[7:]==ab[7:]and bi[:1]==ai[:1]and bi[2:5]==ai[2:5])
    ck(bi[1][0][1]==ai[1][0][1]and bi[1][1:]==ai[1][1:])
    return True
