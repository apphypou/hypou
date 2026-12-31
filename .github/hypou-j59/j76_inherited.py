"""#188 verifier preserves actual187 including five column-level INSERT revocations.
Only the job-kind definition and exact seven new dormant trigger metadata may vary.
"""
import j75_inherited as inc
from j75_inherited import (re,old,stock,catalog,shape,policy,evo,j62,prior,ext,prior_meta,j64,c73,m65,c65,j68,r65,ck,check,c71,m66,r66,h68,hraw,m69,inventory,j70,acl70,routines,m72,m73,c72,c74,m74)
import j76_meta as meta
def protected_groups188():
    groups=inc.protected_groups187()
    ck(sum(items.count(meta.OLD_KIND)for _,items in groups)==1 and sum(items.count(meta.NEW_KIND)for _,items in groups)==0)
    out=[]
    for label,items in groups:
        if label=="jobs_shape":ck(items.count(meta.OLD_KIND)==1);items=tuple(meta.NEW_KIND if x==meta.OLD_KIND else x for x in items)
        else:ck(meta.OLD_KIND not in items)
        out.append((label,items))
    return tuple(out)
def shape_after188():
    oldsql=c72.shape_after172();a,b=meta.OLD_KIND.encode(),meta.NEW_KIND.encode();ck(oldsql.count(a)==1 and oldsql.count(b)==0);return oldsql.replace(a,b)

def capture_inherited188(s,root,stage,readonly,inv,emit):
    ck(type(stage)is int and stage==188)
    # Exact inherited J64/J65 capture steps; only expected bucket digest
    # evolution and sterile directory change are handled separately.
    s.write(old.SCOPE)
    emit("sterile");inc.sterile187(s,readonly)
    emit("catalog");frames=catalog.frames();check(type(frames)is tuple and 1<=len(frames)<=32)
    lines=[]
    for sql,cap in frames:
        check(type(sql)is bytes and type(cap)is int and 1<=cap<=1048576);s.write(sql);lines.append(s.line(cap))
    snap=catalog.parse(tuple(lines));check(snap is not None)
    emit("stock");s.write(stock.QUERY);st=s.line(71);check(re.fullmatch(rb"stock:[0-9a-f]{64}\n",st)is not None and st==inv[0][0])
    emit("bucket");s.write(old.BUCKET_SQL);bu=s.line(72);check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None)
    emit("routine151");old.scalar(s,old.batch.routine_check_sql(root,151).encode())
    emit("shape155");old.scalar(s,shape_after188())
    emit("absence152");old.scalar(s,j62.ABSENCE)
    emit("extensions");s.write(j62.EXTENSIONS);ex=s.line(69);check(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ex)is not None and ex==inv[1])
    emit("shape147");old.scalar(s,shape.check_sql(147).encode());s.write(old.RESTORE)
    emit("policy");uid,pol=policy.read(s)
    emit("columns");s.write(old.SCOPE);s.write(evo.COL_SQL);cols=evo.parse_catalog(s.line(evo.COL_CAP));s.write(old.RESTORE)
    emit("invariant");check(uid==inv[2]and cols==inv[3])
    emit("keyset");check({("policy",)+k for k in pol if k[0]=="public"}=={k for k in snap if k[:2]==("policy","public")})
    s.write(old.SCOPE)
    for label,items in protected_groups188():
        emit(label);old.scalar(s,prior.bool_sql(items))
    emit("identity155");s.write(prior.ID_SQL);identity=prior.parse_id(s.line(prior.ID_CAP),155);s.write(old.RESTORE)
    s.write(old.SCOPE)
    for label,items in ext.groups(157):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("extension_snapshot");s.write(ext.SNAP_SQL);es=ext.parse_snap(s.line(ext.CAP),157)
    for label,items in prior_meta.groups(157):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("settings_identity");sid=j64.settings_identity(s,157);s.write(old.RESTORE)
    core=(((snap,pol),identity),es,None,sid)
    s.write(old.SCOPE)
    for label,items in c73.suspension_groups177():emit(label);old.scalar(s,prior.bool_sql(items))
    emit("context");s.write(m65.oid_sql());ctx=m65.parse_context(s.line(256));check(ctx[3:]==(16,2950)and uid[1]==2950 and ctx[0]!=uid[0])
    emit("raw_stock");s.write(c65.STOCK_SQL);raw=c65.parse_stock(s.line(c65.STOCK_CAP));raw_by_name=r65.parse_raw_stock(raw,pol,ctx[1])
    emit("stage_targets");s.write(c65.target_sql(160));targets=j68.parse_c65_targets(s.line(c65.TARGET_CAP),167)
    emit("binding");m65.expected_ast(pol,uid,ctx)
    check({("policy",)+k for k in pol if k[0]=="public"or k[:2]==("storage","objects")}=={k for k in snap if k[:2]==("policy","public")or k[:3]==("policy","storage","objects")})
    check(set(m65.NEW_STORAGE)<=set(pol)and dict((v[0],v)for v in targets)["is_user_suspended"][1]==ctx[0])
    s.write(old.RESTORE)
    return (160,core,inv,ctx,raw_by_name,targets),bu


def capture_base188(s,root,stage,readonly,inv,inv71,emit):
    # Inherited J64/J65/J68 scope uses exact existing stage167 checks. Only
    # c66 groups, column/target parsers change, because #171 adds exact fields.
    inherited,bu=capture_inherited188(s,root,stage,readonly,inv,emit)
    ck(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None)
    digest=bu[7:-1].decode("ascii")
    s.write(old.SCOPE)
    for label,items in c71.stage_groups(171):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j66_context");s.write(m66.CTX_SQL);ctx=m66.parse_ctx(s.line(512),165)
    emit("j66_buckets");s.write(r66.BUCKET_SQL);buckets=r66.parse_buckets(s.line(r66.BUCKET_CAP),165,digest)
    emit("j66_columns");s.write(r66.COL_SQL);cols=c71.parse_columns171(s.line(r66.COL_CAP),ctx,inv71)
    emit("j66_targets");s.write(r66.targets_sql(165));targets=inc.parse_c66_targets187(s.line(r66.TGT_CAP),ctx)
    emit("j66_event");s.write(r66.EVENT_ID_SQL);event=r66.parse_event(s.line(16))
    emit("j66_coordinates");s.write(r66.COORD_SQL);r=s.line(32768);row=r66.frame(r,32768)
    ck(type(row)is list and len(row)==3 and prior.oid(row[0])and type(row[1])is str and type(row[2])is str and bool(row[1])and bool(row[2]))
    node=j68.policy.parse_node(row[1]);ck(m66.check_coordinate_ast(node,*r66.coord_columns(cols),ctx)is True);coord=(row[0],node,row[2])
    emit("j66_binding");pol=inherited[1][0][0][1]
    ck({k for k in m66.DROP_STORAGE if k in pol}==set()and m66.RES_POLICY in pol)
    s.write(old.RESTORE)
    return (167,inherited,digest,buckets,ctx,cols,targets,event,coord)


def capture68_188(s,root,stage,readonly,inv,inv71,emit):
    b=capture_base188(s,root,stage,readonly,inv,inv71,emit)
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


def capture69_188(s,root,stage,readonly,inv,inv71,emit):
    inherited=capture68_188(s,root,stage,readonly,inv,inv71,emit)
    profile_oid=inherited[0][4][4];item_oid=inherited[0][4][3];match_oid=inv[3].matches.oid
    ck(all(prior.oid(v)for v in (profile_oid,item_oid,match_oid))and len({profile_oid,item_oid,match_oid})==3)
    s.write(old.SCOPE)
    for label,items in m69.groups(169):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j69_targets");s.write(m69.targets_sql(169));targets=m69.parse_targets(s.line(m69.TARGET_CAP),169)
    emit("j69_trigger_rows");s.write(m69.TRIGGER_SQL);triggers=m69.parse_triggers(s.line(m69.TRIGGER_CAP),169,profile_oid,item_oid,targets[m69.FUNS[0][1]][0])
    emit("j69_index_rows");s.write(m69.INDEX_SQL);indexes=m69.parse_indexes(s.line(m69.INDEX_CAP),169,match_oid)
    s.write(old.RESTORE)
    return (169,inherited,profile_oid,item_oid,match_oid,targets,triggers,indexes)


def capture_prior188(s,root,stage,readonly,inv,emit):
    ck(type(stage)is int and stage==188)
    # Future stages retain exactly stage171 inventory/routine receipts.
    # Strict same-session zero row guards independently on before and after.
    s.write(old.SCOPE);emit("j71_inventory_safety");old.scalar(s,prior.bool_sql(inventory.groups(171)))
    emit("j71_inventory_catalog");s.write(inventory.CAT_SQL);inv71=inventory.parse_catalog(s.line(inventory.CAT_CAP),171);s.write(old.RESTORE)
    inherited=capture69_188(s,root,stage,readonly,inv,inv71,emit)
    # Byte-identical J70 post-stage gates and raw parser; no ACL delta171.
    s.write(old.SCOPE);emit("j70_owner");old.scalar(s,prior.bool_sql(j70.OWNER_GATES));s.write(j70.OWNER_SQL);owner=r66.parse_event(s.line(16))
    emit("j70_default_acl");s.write(acl70.DEFAULT_SQL);defaults=acl70.parse_defaults(s.line(acl70.DEFAULT_CAP),owner)
    emit("j70_scope");s.write(acl70.SCOPE_SQL);acl=inc.parse_acl187(s.line(acl70.CAP),owner)
    emit("j70_effective");old.scalar(s,prior.bool_sql(inc.effective187()))
    s.write(old.RESTORE)
    ck(owner==inv71.owner)
    s.write(old.SCOPE)
    for label,items in routines.groups(171):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j71_target_rows");s.write(routines.targets_sql(171));targets=inc.parse_j71_targets187(s.line(routines.TARGET_CAP))
    emit("j71_trigger_rows");s.write(routines.TRIGGER_SQL);triggers=routines.parse_triggers(s.line(routines.TRIGGER_CAP),171,{"items":inherited[3],"matches":inherited[4]},targets)
    s.write(old.RESTORE)
    return c71.Frame(171,inherited,inv71,owner,acl,defaults,targets,triggers)



def capture72_188(s,prior71Frame,emit):
    stage=175;stage_ok=m72.stage_ok;jobs_gate=meta.jobs_gate;JOBS_SQL=m72.JOBS_SQL;JOBS_CAP=m72.JOBS_CAP;parse_jobs=meta.parse_jobs;function_gates=m72.function_gates;targets_sql=m72.targets_sql;TARGET_CAP=m72.TARGET_CAP;POLICY_SQL=m72.POLICY_SQL;POLICY_CAP=m72.POLICY_CAP;parse_policies=m72.parse_policies;TRIGGER_SQL=m72.TRIGGER_SQL;TRIGGER_CAP=m72.TRIGGER_CAP;parse_trigger=m72.parse_trigger;Receipt=m72.Receipt
    stage_ok(stage);s.write(old.SCOPE)
    emit("j72_jobs_gate");old.scalar(s,prior.bool_sql(jobs_gate(188)))
    emit("j72_jobs_raw");s.write(JOBS_SQL);jobs=parse_jobs(s.line(JOBS_CAP),188)
    emit("j72_function_gates");old.scalar(s,prior.bool_sql(function_gates(stage)))
    emit("j72_targets");s.write(targets_sql(stage));targets=inc.parse_j72_targets187(s.line(TARGET_CAP))
    emit("j72_policies");s.write(POLICY_SQL);pol=parse_policies(s.line(POLICY_CAP),stage,prior71Frame,targets)
    emit("j72_trigger");s.write(TRIGGER_SQL);tr=parse_trigger(s.line(TRIGGER_CAP),stage,prior71Frame,targets)
    s.write(old.RESTORE);return Receipt(stage,jobs,targets,pol,tr)

def capture188(s,root,readonly,inv,emit):
    prior71=capture_prior188(s,root,188,readonly,inv,emit)
    ck(isinstance(prior71,c71.Frame)and prior71.stage==171)
    s.write(old.SCOPE);emit("j72_sterile_scope");old.scalar(s,prior.bool_sql(c72.SAFETY));s.write(old.RESTORE)
    extra=capture72_188(s,prior71,emit);f72=c72.Frame(175,prior71,extra)
    m=m73.capture(s,180,f72,emit);f73=c73.Frame(180,f72,m)
    j,h,b,inner,snap,pol,rawstock=c72.raw_frames(f72)
    ck(type(inv[2])is tuple and len(inv[2])==2 and inv[2][1]==2950 and prior.oid(inv[2][0])and prior.oid(inner[3][2]))
    f74=inc.capture74_187(s,prior71.inventory,pol,inv[2][0],inner[3][2],emit)
    return c74.Frame(186,f73,f74)

