"""HELD #187 stage-aware inherited capture. Requires actual186 and exact future rebind.
Every copied predecessor source has one precise intended adaptation. No monkeypatch,
no SQL execution on import, no application routine calls.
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
import j73_meta as m73
import hashlib,json
import control as j59
import j73_capture as c73
import j74_capture as c74
import j74_meta as m74
import j75_routines as new
ck=prior.ck
check=old.check
def changed_body(n):
    rows=[v[10]for v in new.FUNS if v[0]==n];ck(len(rows)==1);return rows[0]
def protected_groups187():
    groups=c72.protected_groups172()
    a=prior.routine(prior.ENQUEUE,prior.BODY155,("p_user_id",),("uuid",),None,"public")
    b=prior.routine(prior.ENQUEUE,changed_body("enqueue_account_deletion"),("p_user_id",),("uuid",),None,"public")
    ck(sum(items.count(a)for _,items in groups)==1 and sum(items.count(b)for _,items in groups)==0)
    out=[]
    for label,items in groups:
        if label=="deletion_body":ck(items.count(a)==1);items=tuple(b if v==a else v for v in items)
        else:ck(a not in items)
        out.append((label,items))
    return tuple(out)
def sterile187(s,readonly):
    # Original J64:157 exact sterile directory with solely new empty
    # trade_item_reservations added after164. All old checks preserved.
    names=old.EXPECTED_NAMES+("public.ai_consent_receipts","public.background_jobs","public.push_delivery_receipts","public.runtime_settings")
    names+=("public.trade_item_reservations","public.video_viewers")
    table_names=sorted(n.split('.')[1] for n in names if n.startswith('public.'))
    conds=['NOT EXISTS(SELECT 1 FROM '+n+')' for n in names]
    conds.extend([
        "(SELECT array_agg(c.relname::text ORDER BY c.relname::text COLLATE \"C\") FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relkind IN ('r','p')) = ARRAY["+','.join("'"+n+"'" for n in table_names)+"]::text[]",
        "to_regclass('storage.prefixes') IS NULL",
        "current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['pg_catalog']::name[]",
        "current_setting('transaction_read_only')="+("'on'" if readonly else "'off'"),
        "current_setting('TimeZone')='UTC' and current_setting('DateStyle') like 'ISO,%' and current_setting('server_version_num')='170012'",
        j59.WORKER,
    ])
    old.scalar(s,("SELECT ("+' AND '.join(conds)+") IS TRUE;\n").encode())
    s.write(b"SELECT CASE WHEN to_regclass('vault.secrets') is null then 'ABSENT' else 'PRESENT' end;\n")
    vault=s.line(8);check(vault in (b'ABSENT\n',b'PRESENT\n'))
    if vault==b'PRESENT\n':old.scalar(s,b'SELECT NOT EXISTS(SELECT 1 FROM vault.secrets);\n')
def parse_c66_targets187(raw,ctx):
    wanted=r66.TARGETS;rows=r66.frame(raw,r66.TGT_CAP)
    ck(type(rows)is list and len(rows)==len(wanted));out={}
    bodies={v[0]:v[10]for v in routines.FUNS if v[0]in("create_proposal","reserve_trade_items","adaptive_feed")}
    ck(set(bodies)=={"create_proposal","reserve_trade_items","adaptive_feed"});bodies["reserve_trade_items"]=changed_body("reserve_trade_items")
    for i,(v,(n,a,h,h2,default,onset))in enumerate(zip(rows,wanted)):
        expected=bodies[n]if n in bodies else(h2 if h2 else h)
        ck(type(v)is list and len(v)==6 and type(v[0])is int and v[0]==i and prior.oid(v[1])and v[2]is True and v[3]==expected and prior.digest(v[4])and v[5]==default)
        out[n]=tuple(v[1:])
    ck(len({v[0]for v in out.values()})==len(out))
    ck(out["is_staff"][0]==ctx[0]and out["is_match_participant"][0]==ctx[1]and out["has_role"][0]==ctx[2]);return out
def parse_acl187(raw,owner_oid):
    stage=170
    table_rights=lambda st:acl70.table_rights(st)-{acl70.grant("anon","INSERT")}
    acl=acl70.acl;CAP=acl70.CAP;col_rights=acl70.col_rights;INSERT_COLS=acl70.INSERT_COLS;FUNS=acl70.FUNS;routine_rights=acl70.routine_rights
    GUARD_OLD=acl70.GUARD_OLD;GUARD_NEW=changed_body("enforce_messages_update_guard");WAIT_OLD=acl70.WAIT_OLD;WAIT_NEW=acl70.WAIT_NEW;UPTIME=acl70.UPTIME
    ck(type(stage)is int and stage in (169,170)and prior.oid(owner_oid))
    ck(type(raw)is bytes and 1<len(raw)<CAP and raw.endswith(b"\n")and raw.count(b"\n")==1)
    x=json.loads(raw);ck(type(x)is list and len(x)==9 and prior.oid(x[0])and x[1]==owner_oid and x[2]is False and prior.digest(x[3])and acl(x[4])==table_rights(stage))
    ck(type(x[5])is list and 1<=len(x[5])<=128);cols={}
    for i,row in enumerate(x[5],1):
        ck(type(row)is list and len(row)==6 and type(row[0])is int and row[0]==i and type(row[1])is str and len(row[1])>0 and row[2]is False and type(row[3])is bool and prior.digest(row[4]))
        expected=new.message_col_rights(187,row[1]);ck(acl(row[5])==expected and row[3]is(not expected)and row[1]not in cols)
        cols[row[1]]=(i,row[4],expected)
    ck(INSERT_COLS|{"read_at"}<=set(cols))
    ck(type(x[6])is list and len(x[6])==3 and prior.oid(x[7])and type(x[8])is int and x[8]==0)
    out={}
    for i,(row,sig)in enumerate(zip(x[6],FUNS)):
        ck(type(row)is list and len(row)==9 and type(row[0])is int and row[0]==i and prior.oid(row[1])and row[2]==owner_oid and type(row[4])is bool and prior.digest(row[5])and prior.digest(row[6]))
        expected_ret=(2279,(x[7]if stage==169 else 3802),2278)[i]
        expected_body=((GUARD_OLD if stage==169 else GUARD_NEW),(WAIT_OLD if stage==169 else WAIT_NEW),UPTIME)[i]
        ck(row[3]==expected_ret and row[5]==expected_body and row[7]==("NULL::text"if i==1 else None))
        rights=acl(row[8]);wanted=routine_rights(sig,stage)
        ck(row[4]is False and rights==wanted)
        out[sig]=(row[1],row[2],row[3],row[4],row[5],row[6],row[7],rights)
    ck(len({v[0]for v in out.values()})==3)
    return (x[0],owner_oid,x[3],table_rights(stage),cols,out,x[7],x[8])
def parse_j71_targets187(raw):
    stage=171;wanted=routines.wanted;frame=policy.frame;TARGET_CAP=routines.TARGET_CAP;lang=routines.lang
    want=wanted(stage);rows=frame(raw,TARGET_CAP);ck(type(rows)is list and len(rows)==len(want));out={}
    for i,(x,v)in enumerate(zip(rows,want)):
        ck(type(x)is list and len(x)==7 and type(x[0])is int and x[0]==i and prior.oid(x[1]) and x[2]==lang(v[0],stage) and type(x[3])is bool and x[3] is v[6] and x[4]==(changed_body(v[0])if v[0]in("create_quantity_proposal","reserve_trade_items")else v[10])and prior.digest(x[5])and x[6]==v[8])
        out[v[0]]=tuple(x[1:])
    ck(len({v[0]for v in out.values()})==len(out));return out
def parse_j72_targets187(b):
    stage=175;functions=m72.functions;p=policy;TARGET_CAP=m72.TARGET_CAP;body=m72.body
    want=functions(stage);rows=p.frame(b,TARGET_CAP);ck(type(rows)is list and len(rows)==len(want));out={}
    for i,(x,v)in enumerate(zip(rows,want)):
        ck(type(x)is list and len(x)==6 and type(x[0])is int and x[0]==i and prior.oid(x[1])and x[2]is True and x[3]==(changed_body(v[1])if v[1]=="soft_delete_message"else body(v,stage))and prior.digest(x[4])and x[5]==v[10])
        out[v[1]]=(x[1],x[3],x[4],x[5])
    ck(len({v[0]for v in out.values()})==len(out));return out
def parse_j74_targets187(frame,owner):
    stage=186;stage_ok=m74.stage_ok;p=policy;TARGET_CAP=m74.TARGET_CAP;FUNS=m74.FUNS;body=m74.body;lang=m74.lang;roles=m74.roles;acl_rows=m74.acl_rows
    stage_ok(stage);ck(prior.oid(owner));rows=p.frame(frame,TARGET_CAP)
    ck(type(rows)is list and len(rows)==len(FUNS));out={}
    for i,(x,v)in enumerate(zip(rows,FUNS)):
        ck(type(x)is list and len(x)==9 and type(x[0])is int and x[0]==i and prior.oid(x[1])and type(x[2])is int and x[2]==owner and x[3]is v[9] and x[4]==(changed_body(v[1])if v[1]in("soft_delete_item","increment_video_view")else body(v,stage))and prior.digest(x[5])and x[6]==lang(v,stage))
        ck(type(x[7])is str and bool(x[7])and len(x[7])<=8192)
        ck(type(x[8])is list and len(x[8])==len(roles(v,stage)))
        ck(all(type(z)is list and len(z)==4 and all(type(t)is str for t in z[:3])and z[3]is False for z in x[8])and x[8]==acl_rows(v,stage))
        out[v[1]]=(x[1],x[2],x[3],x[4],x[5],x[6],x[7],tuple(tuple(z)for z in x[8]))
    ck(len({t[0]for t in out.values()})==len(out));return out
def capture_inherited187(s,root,stage,readonly,inv,emit):
    ck(type(stage)is int and stage==187)
    # Exact inherited J64/J65 capture steps; only expected bucket digest
    # evolution and sterile directory change are handled separately.
    s.write(old.SCOPE)
    emit("sterile");sterile187(s,readonly)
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
    for label,items in protected_groups187():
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

def capture_base187(s,root,stage,readonly,inv,inv71,emit):
    # Inherited J64/J65/J68 scope uses exact existing stage167 checks. Only
    # c66 groups, column/target parsers change, because #171 adds exact fields.
    inherited,bu=capture_inherited187(s,root,stage,readonly,inv,emit)
    ck(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None)
    digest=bu[7:-1].decode("ascii")
    s.write(old.SCOPE)
    for label,items in c71.stage_groups(171):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j66_context");s.write(m66.CTX_SQL);ctx=m66.parse_ctx(s.line(512),165)
    emit("j66_buckets");s.write(r66.BUCKET_SQL);buckets=r66.parse_buckets(s.line(r66.BUCKET_CAP),165,digest)
    emit("j66_columns");s.write(r66.COL_SQL);cols=c71.parse_columns171(s.line(r66.COL_CAP),ctx,inv71)
    emit("j66_targets");s.write(r66.targets_sql(165));targets=parse_c66_targets187(s.line(r66.TGT_CAP),ctx)
    emit("j66_event");s.write(r66.EVENT_ID_SQL);event=r66.parse_event(s.line(16))
    emit("j66_coordinates");s.write(r66.COORD_SQL);r=s.line(32768);row=r66.frame(r,32768)
    ck(type(row)is list and len(row)==3 and prior.oid(row[0])and type(row[1])is str and type(row[2])is str and bool(row[1])and bool(row[2]))
    node=j68.policy.parse_node(row[1]);ck(m66.check_coordinate_ast(node,*r66.coord_columns(cols),ctx)is True);coord=(row[0],node,row[2])
    emit("j66_binding");pol=inherited[1][0][0][1]
    ck({k for k in m66.DROP_STORAGE if k in pol}==set()and m66.RES_POLICY in pol)
    s.write(old.RESTORE)
    return (167,inherited,digest,buckets,ctx,cols,targets,event,coord)

def capture68_187(s,root,stage,readonly,inv,inv71,emit):
    b=capture_base187(s,root,stage,readonly,inv,inv71,emit)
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

def capture69_187(s,root,stage,readonly,inv,inv71,emit):
    inherited=capture68_187(s,root,stage,readonly,inv,inv71,emit)
    profile_oid=inherited[0][4][4];item_oid=inherited[0][4][3];match_oid=inv[3].matches.oid
    ck(all(prior.oid(v)for v in (profile_oid,item_oid,match_oid))and len({profile_oid,item_oid,match_oid})==3)
    s.write(old.SCOPE)
    for label,items in m69.groups(169):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j69_targets");s.write(m69.targets_sql(169));targets=m69.parse_targets(s.line(m69.TARGET_CAP),169)
    emit("j69_trigger_rows");s.write(m69.TRIGGER_SQL);triggers=m69.parse_triggers(s.line(m69.TRIGGER_CAP),169,profile_oid,item_oid,targets[m69.FUNS[0][1]][0])
    emit("j69_index_rows");s.write(m69.INDEX_SQL);indexes=m69.parse_indexes(s.line(m69.INDEX_CAP),169,match_oid)
    s.write(old.RESTORE)
    return (169,inherited,profile_oid,item_oid,match_oid,targets,triggers,indexes)

def effective187():
    old_checks=j70.effective(170)
    obj="'public.messages'::regclass::oid"
    old_insert="NOT EXISTS(SELECT 1 FROM pg_attribute a WHERE a.attrelid="+obj+" AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege('authenticated'::name,"+obj+",a.attnum,'INSERT') IS DISTINCT FROM (a.attname IN ("+",".join(shape.lit(n)for n in sorted(acl70.INSERT_COLS))+")) OR has_column_privilege('authenticated'::name,"+obj+",a.attnum,'INSERT WITH GRANT OPTION') IS DISTINCT FROM false))"
    ck(old_checks.count(old_insert)==1)
    out=[]
    for check in old_checks:
        if check==old_insert:out.extend(new.effective_messages187())
        else:out.append(check)
    return tuple(out)

def capture_prior187(s,root,stage,readonly,inv,emit):
    ck(type(stage)is int and stage==187)
    # Future stages retain exactly stage171 inventory/routine receipts.
    # Strict same-session zero row guards independently on before and after.
    s.write(old.SCOPE);emit("j71_inventory_safety");old.scalar(s,prior.bool_sql(inventory.groups(171)))
    emit("j71_inventory_catalog");s.write(inventory.CAT_SQL);inv71=inventory.parse_catalog(s.line(inventory.CAT_CAP),171);s.write(old.RESTORE)
    inherited=capture69_187(s,root,stage,readonly,inv,inv71,emit)
    # Preserve the J70 gates except the exact five #187 column revocations.
    s.write(old.SCOPE);emit("j70_owner");old.scalar(s,prior.bool_sql(j70.OWNER_GATES));s.write(j70.OWNER_SQL);owner=r66.parse_event(s.line(16))
    emit("j70_default_acl");s.write(acl70.DEFAULT_SQL);defaults=acl70.parse_defaults(s.line(acl70.DEFAULT_CAP),owner)
    emit("j70_scope");s.write(acl70.SCOPE_SQL);acl=parse_acl187(s.line(acl70.CAP),owner)
    emit("j70_effective");old.scalar(s,prior.bool_sql(effective187()))
    s.write(old.RESTORE)
    ck(owner==inv71.owner)
    s.write(old.SCOPE)
    for label,items in routines.groups(171):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j71_target_rows");s.write(routines.targets_sql(171));targets=parse_j71_targets187(s.line(routines.TARGET_CAP))
    emit("j71_trigger_rows");s.write(routines.TRIGGER_SQL);triggers=routines.parse_triggers(s.line(routines.TRIGGER_CAP),171,{"items":inherited[3],"matches":inherited[4]},targets)
    s.write(old.RESTORE)
    return c71.Frame(171,inherited,inv71,owner,acl,defaults,targets,triggers)


def capture72_187(s,prior71Frame,emit):
    stage=175;stage_ok=m72.stage_ok;jobs_gate=m72.jobs_gate;JOBS_SQL=m72.JOBS_SQL;JOBS_CAP=m72.JOBS_CAP;parse_jobs=m72.parse_jobs;function_gates=m72.function_gates;targets_sql=m72.targets_sql;TARGET_CAP=m72.TARGET_CAP;POLICY_SQL=m72.POLICY_SQL;POLICY_CAP=m72.POLICY_CAP;parse_policies=m72.parse_policies;TRIGGER_SQL=m72.TRIGGER_SQL;TRIGGER_CAP=m72.TRIGGER_CAP;parse_trigger=m72.parse_trigger;Receipt=m72.Receipt
    stage_ok(stage);s.write(old.SCOPE)
    emit("j72_jobs_gate");old.scalar(s,prior.bool_sql(jobs_gate(stage)))
    emit("j72_jobs_raw");s.write(JOBS_SQL);jobs=parse_jobs(s.line(JOBS_CAP),stage)
    emit("j72_function_gates");old.scalar(s,prior.bool_sql(function_gates(stage)))
    emit("j72_targets");s.write(targets_sql(stage));targets=parse_j72_targets187(s.line(TARGET_CAP))
    emit("j72_policies");s.write(POLICY_SQL);pol=parse_policies(s.line(POLICY_CAP),stage,prior71Frame,targets)
    emit("j72_trigger");s.write(TRIGGER_SQL);tr=parse_trigger(s.line(TRIGGER_CAP),stage,prior71Frame,targets)
    s.write(old.RESTORE);return Receipt(stage,jobs,targets,pol,tr)
def capture74_187(s,inv,pol,uid,auth_role,emit):
    stage=186;stage_ok=m74.stage_ok;SCOPE=m74.SCOPE;REL_SQL=m74.REL_SQL;REL_CAP=m74.REL_CAP;parse_rels=m74.parse_rels;function_gates=m74.function_gates;TARGET_SQL=m74.TARGET_SQL;TARGET_CAP=m74.TARGET_CAP;table_gates=m74.table_gates;TABLE_SQL=m74.TABLE_SQL;TABLE_CAP=m74.TABLE_CAP;parse_table=m74.parse_table;parse_policy_scope=m74.parse_policy_scope;Receipt=m74.Receipt
    stage_ok(stage);ck(isinstance(inv,inventory.Inventory)and inv.stage==171)
    owner=inv.owner
    s.write(old.SCOPE);emit("j74_scope");old.scalar(s,prior.bool_sql(SCOPE))
    emit("j74_relations");s.write(REL_SQL);rels,colacls=parse_rels(s.line(REL_CAP),inv)
    emit("j74_function_gates");old.scalar(s,prior.bool_sql(function_gates(stage)))
    emit("j74_function_rows");s.write(TARGET_SQL);targets=parse_j74_targets187(s.line(TARGET_CAP),owner)
    emit("j74_table_acl");old.scalar(s,prior.bool_sql(table_gates(stage)));s.write(TABLE_SQL);table=parse_table(s.line(TABLE_CAP),stage,owner,rels)
    emit("j74_policy_trees");policies=parse_policy_scope(pol,stage,rels,uid,auth_role)
    s.write(old.RESTORE);return Receipt(stage,owner,rels,colacls,targets,table,policies)
def capture187(s,root,readonly,inv,emit):
    prior71=capture_prior187(s,root,187,readonly,inv,emit)
    ck(isinstance(prior71,c71.Frame)and prior71.stage==171)
    s.write(old.SCOPE);emit("j72_sterile_scope");old.scalar(s,prior.bool_sql(c72.SAFETY));s.write(old.RESTORE)
    extra=capture72_187(s,prior71,emit);f72=c72.Frame(175,prior71,extra)
    m=m73.capture(s,180,f72,emit);f73=c73.Frame(180,f72,m)
    j,h,b,inner,snap,pol,rawstock=c72.raw_frames(f72)
    ck(type(inv[2])is tuple and len(inv[2])==2 and inv[2][1]==2950 and prior.oid(inv[2][0])and prior.oid(inner[3][2]))
    f74=capture74_187(s,prior71.inventory,pol,inv[2][0],inner[3][2],emit)
    return c74.Frame(186,f73,f74)
