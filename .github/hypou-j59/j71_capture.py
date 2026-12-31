"""HELD source-only #171 capture adapter. No SQL execution on import.
Source lineage: exact J68 dropped-context correction, held J69 and
held J70 capture controller. Actual #170 receipt and every later predecessor
correction must rebind this module before runtime publication. No broad acceptance or mutable patch.
"""
import re,os
import control as j59
import j61_control as old
import j61_shape as shape
import j63_meta as prior
import j66_capture as c66
import j66_meta as m66
import j66_receipts as r66
import j68_control as j68
import j68_meta as h68
import j68_raw as hraw
import j69_control as j69
import j69_meta as m69
import j69_acl as acl70
import j70_control as j70
import j71_inventory_meta as inventory
import j71_routines as routines
from dataclasses import dataclass
ck=prior.ck
def stage_ok(stage):ck(type(stage)is int and stage in(170,171))
def replace_one(values,old,new):
    ck(type(values)is tuple and type(old)is tuple and type(new)is tuple and len(old)==len(new))
    out=values
    for x,y in zip(old,new):
        ck(out.count(x)==1);out=tuple(y if k==x else k for k in out)
    return out
def stage_groups(stage):
    stage_ok(stage);groups=c66.groups(165)
    if stage==170:return groups
    result=[]
    for label,items in groups:
        if label=="new_indexes":
            name="trade_item_reservations_pkey";tab="trade_item_reservations"
            a=c66.index(name,tab,("item_id",),(0,),("uuid",),("uuid_ops",),None,True)
            b=c66.index(name,tab,("item_id","match_id"),(0,0),("uuid","uuid"),("uuid_ops","uuid_ops"),None,True)
            items=replace_one(items,a,b)
        if label=="new_functions":items=routines.inherited_function_gates(171)
        if label=="reservations":
            tab="trade_item_reservations"
            a=("(SELECT count(*) FROM pg_attribute WHERE attrelid='public.trade_item_reservations'::regclass AND attnum>0)=2",
               shape.exact_constraint(tab,"trade_item_reservations_pkey","PRIMARY KEY (item_id)"),
               "(SELECT count(*) FROM pg_constraint WHERE conrelid='public.trade_item_reservations'::regclass)=3",
               shape.trigger("matches","reserve_trade_items","reserve_trade_items",19,("status",)))
            b=("(SELECT count(*) FROM pg_attribute WHERE attrelid='public.trade_item_reservations'::regclass AND attnum>0)=3",
               shape.exact_constraint(tab,"trade_item_reservations_pkey","PRIMARY KEY (item_id, match_id)"),
               "(SELECT count(*) FROM pg_constraint WHERE conrelid='public.trade_item_reservations'::regclass)=4",
               shape.trigger("matches","zz_reserve_trade_items","reserve_trade_items",19,()))
            items=replace_one(items,a,b)
        result.append((label,items))
    ck(tuple(x for x,_ in result)==tuple(x for x,_ in groups));return tuple(result)
def parse_columns171(raw,ctx,inv71):
    rows=r66.frame(raw,r66.COL_CAP);ck(type(rows)is list and 1<=len(rows)<=256)
    rels={"items":ctx[3],"profiles":ctx[4],"trade_item_reservations":ctx[6]};d={};last=None
    for r in rows:
        ck(type(r)is list and len(r)==10 and type(r[1])is str and r[1]in rels and prior.oid(r[0])and r[0]==rels[r[1]])
        ck(type(r[2])is int and 1<=r[2]<=32767 and type(r[3])is str and bool(r[3])and type(r[4])is int and 0<=r[4]<=4294967295 and type(r[5])is int and type(r[6])is int and 0<=r[6]<=4294967295 and type(r[7])is bool and type(r[8])is bool and prior.digest(r[9]))
        k=(r[1],r[2]);ck(k not in d and(last is None or last<k));d[k]=tuple(r);last=k
    ck(set(k[0]for k in d)==set(rels))
    # Existing coordinates and reservation ID fields remain explicitly gated.
    for n in ("latitude","longitude"):
        vals=[v for k,v in d.items()if k[0]=="profiles"and v[3]==n and not v[8]];ck(len(vals)==1 and vals[0][4:7]==(701,-1,0))
    for n in ("latitude","longitude"):
        vals=[v for k,v in d.items()if k[0]=="items"and v[3]==n and not v[8]];ck(len(vals)==1 and vals[0][4:9]==(701,-1,0,False,False))
    for n in ("item_id","match_id"):
        vals=[v for k,v in d.items()if k[0]=="trade_item_reservations"and v[3]==n and not v[8]];ck(len(vals)==1 and vals[0][4:9]==(2950,-1,0,True,False))
    for k in (0,2):
        t=inv71.tables[k];name=t.header[2];ck(t.header[1]==rels[name])
        found=tuple(v for x,v in d.items()if x[0]==name)
        ck(len(found)==len(t.attributes))
        for r,a in zip(found,t.attributes):ck(r[:9]==(t.header[1],name,a[0],a[1],a[2],a[4],a[5],a[7],a[6]))
    return d
# Fixed rejection-only reasons; never emit data, digests, OIDs, row values or errors.
TARGET_TRANSPORT=tuple("tgt_"+phase+"_"+why+"_hold"for phase in("write","line")for why in("startup_nonzero","startup_exit127","read_eof","frame_invalid","deadline","pipe_closed","unconfirmed"))
TARGET_REASONS=TARGET_TRANSPORT+("tgt_frame_hold","tgt_json_hold","tgt_rows_hold","tgt_body_directory_hold","tgt_duplicate_oid_hold","tgt_ctx_staff_hold","tgt_ctx_match_hold","tgt_ctx_role_hold","tgt_internal_hold")+tuple("tgt_row%d_%s_hold"%(i,k)for i in range(7)for k in("shape","order","oid","definer","body","other","defaults"))
ck(len(TARGET_REASONS)==len(set(TARGET_REASONS)))
def target_note(reason):
    ck(reason in TARGET_REASONS);v=(reason+"\n").encode("ascii");ck(os.write(5,v)==len(v))
def target_quiet(_reason):pass
def target_step(phase,action,emit=target_note):
    ck(phase in("write","line"))
    try:return action()
    except Exception as e:
        why=e.category if isinstance(e,j59.TransportFault) and e.category in("startup_nonzero","startup_exit127","read_eof","frame_invalid","deadline","pipe_closed")else"unconfirmed"
        reason="tgt_"+phase+"_"+why+"_hold";ck(reason in TARGET_TRANSPORT);emit(reason);raise
# Fixed rejection-only adaptive body classification. The current row digest
# already exists inside the strict parser; never emit it or a raw length.
ADAPTIVE_OLD166="e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1"
ADAPTIVE_OLD164="3b20f63922ecf742417344e57dae94b3bd0533a50e57f65531b079ccfb2f9f2d"
ADAPTIVE_EXPECTED="7f2bb3fe929e979a10b8ec470803a3b93139215e5e608902c1eaf1379dcf1eaf2"
ADAPTIVE_REASONS=("adaptive_prior166_hold","adaptive_prior164_hold","adaptive_probe_identity_hold","adaptive_probe_unconfirmed_hold")+tuple("adaptive_unknown_shape%d_hold"%i for i in range(32))
ck(len(ADAPTIVE_REASONS)==len(set(ADAPTIVE_REASONS)))
def adaptive_note(reason):
    ck(reason in ADAPTIVE_REASONS);v=(reason+"\n").encode("ascii");ck(os.write(6,v)==len(v))
def adaptive_quiet(_oid,_digest):pass
def adaptive_query(oid,digest):
    ck(prior.oid(oid)and prior.digest(digest)and digest not in(ADAPTIVE_EXPECTED,ADAPTIVE_OLD166,ADAPTIVE_OLD164))
    # Exact already-rejected physical row only. Server computes a 5-bit
    # shape classifier: expected UTF8 bytes, char count, LF count, 80-char
    # anchored prefix and suffix. Neither prosrc nor any hash/length is read out.
    return ("WITH q AS (SELECT p.prosrc FROM pg_proc p WHERE p.oid="+str(oid)+"::oid AND p.oid=to_regprocedure('public.adaptive_feed(uuid,jsonb,integer,uuid[])') AND p.prosecdef AND encode(sha256(convert_to(p.prosrc,'UTF8')),'hex')='"+digest+"') "
      "SELECT CASE WHEN (SELECT count(*) FROM q)=1 THEN (SELECT 'adaptive_unknown_shape'||("
      "(CASE WHEN octet_length(convert_to(prosrc,'UTF8'))=6321 THEN 1 ELSE 0 END)+"
      "(CASE WHEN char_length(prosrc)=6319 THEN 2 ELSE 0 END)+"
      "(CASE WHEN char_length(prosrc)-char_length(replace(prosrc,chr(10),''))=73 THEN 4 ELSE 0 END)+"
      "(CASE WHEN encode(sha256(convert_to(left(prosrc,80),'UTF8')),'hex')='9e7061c00d1a0810f96bf32114cd8764ea3615c2c7ae70c60953aaabe7c2c323' THEN 8 ELSE 0 END)+"
      "(CASE WHEN encode(sha256(convert_to(right(prosrc,80),'UTF8')),'hex')='45ea62965433856386766032e31d86fcb0bce65be4efc09eb5dec26a85fb76cf' THEN 16 ELSE 0 END)"
      ")::text||'_hold' FROM q) ELSE 'adaptive_probe_identity_hold' END;\n").encode()
def adaptive_probe(s,oid,digest,emit=adaptive_note):
    ck(prior.oid(oid)and prior.digest(digest)and digest!=ADAPTIVE_EXPECTED)
    if digest==ADAPTIVE_OLD166:emit("adaptive_prior166_hold");return
    if digest==ADAPTIVE_OLD164:emit("adaptive_prior164_hold");return
    reason="adaptive_probe_unconfirmed_hold"
    try:
        s.write(adaptive_query(oid,digest));v=s.line(64)
        reason=next(k for k in ADAPTIVE_REASONS[2:]if v==(k+"\n").encode("ascii"))
    except Exception:pass
    emit(reason)
def _parse_targets171(raw,ctx,emit,body_probe):
    def require(ok,reason):
        ck(reason in TARGET_REASONS)
        if ok is not True:emit(reason);ck(False)
    wanted=r66.TARGETS
    try:rows=r66.frame(raw,r66.TGT_CAP)
    except Exception:
        good=type(raw)is bytes and 1<len(raw)<r66.TGT_CAP and raw.endswith(b"\n")and raw.count(b"\n")==1
        emit("tgt_json_hold"if good else"tgt_frame_hold");raise
    require(type(rows)is list and len(rows)==len(wanted),"tgt_rows_hold");out={}
    bodies={v[0]:v[10]for v in routines.FUNS if v[0]in("create_proposal","reserve_trade_items","adaptive_feed")}
    require(set(bodies)=={"create_proposal","reserve_trade_items","adaptive_feed"},"tgt_body_directory_hold")
    for i,(v,(n,a,h,h2,default,onset))in enumerate(zip(rows,wanted)):
        expected=bodies[n]if n in bodies else(h2 if h2 else h)
        def row(ok,k):require(ok,"tgt_row%d_%s_hold"%(i,k))
        row(type(v)is list and len(v)==6,"shape");row(type(v[0])is int and v[0]==i,"order");row(prior.oid(v[1]),"oid");row(v[2]is True,"definer")
        if i==6 and v[3]!=expected and prior.digest(v[3]):
            # Still reject the same row, even if diagnostic transport fails.
            try:body_probe(v[1],v[3])
            except Exception:pass
        row(v[3]==expected,"body");row(prior.digest(v[4]),"other");row(v[5]==default,"defaults")
        out[n]=tuple(v[1:])
    require(len({v[0]for v in out.values()})==len(out),"tgt_duplicate_oid_hold")
    require(out["is_staff"][0]==ctx[0],"tgt_ctx_staff_hold");require(out["is_match_participant"][0]==ctx[1],"tgt_ctx_match_hold");require(out["has_role"][0]==ctx[2],"tgt_ctx_role_hold")
    return out
def parse_targets171(raw,ctx,emit=target_quiet,body_probe=adaptive_quiet):
    emitted=False
    def mark(reason):
        nonlocal emitted
        ck(reason in TARGET_REASONS and not emitted);emitted=True;emit(reason)
    try:return _parse_targets171(raw,ctx,mark,body_probe)
    except Exception:
        if not emitted:mark("tgt_internal_hold")
        raise
def capture_base171(s,root,readonly,inv,inv71,emit):
    # Inherited J64/J65/J68 scope uses exact existing stage167 checks. Only
    # c66 groups, column/target parsers change, because #171 adds exact fields.
    inherited,bu=j68.capture_inherited(s,root,167,readonly,inv,emit)
    ck(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None)
    digest=bu[7:-1].decode("ascii")
    s.write(old.SCOPE)
    for label,items in stage_groups(171):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j66_context");s.write(m66.CTX_SQL);ctx=m66.parse_ctx(s.line(512),165)
    emit("j66_buckets");s.write(r66.BUCKET_SQL);buckets=r66.parse_buckets(s.line(r66.BUCKET_CAP),165,digest)
    emit("j66_columns");s.write(r66.COL_SQL);cols=parse_columns171(s.line(r66.COL_CAP),ctx,inv71)
    emit("j66_targets");target_step("write",lambda:s.write(r66.targets_sql(165)));target_raw=target_step("line",lambda:s.line(r66.TGT_CAP));targets=parse_targets171(target_raw,ctx,emit=target_note,body_probe=lambda oid,digest:adaptive_probe(s,oid,digest))
    emit("j66_event");s.write(r66.EVENT_ID_SQL);event=r66.parse_event(s.line(16))
    emit("j66_coordinates");s.write(r66.COORD_SQL);r=s.line(32768);row=r66.frame(r,32768)
    ck(type(row)is list and len(row)==3 and prior.oid(row[0])and type(row[1])is str and type(row[2])is str and bool(row[1])and bool(row[2]))
    node=j68.policy.parse_node(row[1]);ck(m66.check_coordinate_ast(node,*r66.coord_columns(cols),ctx)is True);coord=(row[0],node,row[2])
    emit("j66_binding");pol=inherited[1][0][0][1]
    ck({k for k in m66.DROP_STORAGE if k in pol}==set()and m66.RES_POLICY in pol)
    s.write(old.RESTORE)
    return (167,inherited,digest,buckets,ctx,cols,targets,event,coord)
def capture68_171(s,root,readonly,inv,inv71,emit):
    b=capture_base171(s,root,readonly,inv,inv71,emit)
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
def capture69_171(s,root,readonly,inv,inv71,emit):
    inherited=capture68_171(s,root,readonly,inv,inv71,emit)
    profile_oid=inherited[0][4][4];item_oid=inherited[0][4][3];match_oid=inv[3].matches.oid
    ck(all(prior.oid(v)for v in (profile_oid,item_oid,match_oid))and len({profile_oid,item_oid,match_oid})==3)
    s.write(old.SCOPE)
    for label,items in m69.groups(169):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j69_targets");s.write(m69.targets_sql(169));targets=m69.parse_targets(s.line(m69.TARGET_CAP),169)
    emit("j69_trigger_rows");s.write(m69.TRIGGER_SQL);triggers=m69.parse_triggers(s.line(m69.TRIGGER_CAP),169,profile_oid,item_oid,targets[m69.FUNS[0][1]][0])
    emit("j69_index_rows");s.write(m69.INDEX_SQL);indexes=m69.parse_indexes(s.line(m69.INDEX_CAP),169,match_oid)
    s.write(old.RESTORE)
    return (169,inherited,profile_oid,item_oid,match_oid,targets,triggers,indexes)
@dataclass(frozen=True)
class Frame:
    stage:int
    inherited:tuple
    inventory:inventory.Inventory
    owner:int
    acl:tuple
    defaults:dict
    targets:dict
    triggers:dict
def labels():
    return ("j71_inventory_safety","j71_inventory_catalog")+j70.labels(170)+("j71_routine_gates","j71_trigger_gates","j71_target_rows","j71_trigger_rows")
def capture(s,root,stage,readonly,inv,emit):
    stage_ok(stage)
    # Strict same-session zero row guards independently on before and after.
    s.write(old.SCOPE);emit("j71_inventory_safety");old.scalar(s,prior.bool_sql(inventory.groups(stage)))
    emit("j71_inventory_catalog");s.write(inventory.CAT_SQL);inv71=inventory.parse_catalog(s.line(inventory.CAT_CAP),stage);s.write(old.RESTORE)
    if stage==170:
        receipt=j70.capture(s,root,170,readonly,inv,emit)
        ck(type(receipt)is tuple and len(receipt)==5 and receipt[0]==170)
        _,inherited,owner,defaults,acl=receipt
        ck(inventory.historical_context(inherited[1][1],170,inv71)==inherited[1][1])
    else:
        inherited=capture69_171(s,root,readonly,inv,inv71,emit)
        # Byte-identical J70 post-stage gates and raw parser; no ACL delta171.
        s.write(old.SCOPE);emit("j70_owner");old.scalar(s,prior.bool_sql(j70.OWNER_GATES));s.write(j70.OWNER_SQL);owner=r66.parse_event(s.line(16))
        emit("j70_default_acl");s.write(acl70.DEFAULT_SQL);defaults=acl70.parse_defaults(s.line(acl70.DEFAULT_CAP),owner)
        emit("j70_scope");s.write(acl70.SCOPE_SQL);acl=acl70.parse(s.line(acl70.CAP),170,owner)
        emit("j70_effective");old.scalar(s,prior.bool_sql(j70.effective(170)))
        s.write(old.RESTORE)
    ck(owner==inv71.owner)
    s.write(old.SCOPE)
    for label,items in routines.groups(stage):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j71_target_rows");s.write(routines.targets_sql(stage));targets=routines.parse_targets(s.line(routines.TARGET_CAP),stage)
    emit("j71_trigger_rows");s.write(routines.TRIGGER_SQL);triggers=routines.parse_triggers(s.line(routines.TRIGGER_CAP),stage,{"items":inherited[3],"matches":inherited[4]},targets)
    s.write(old.RESTORE)
    return Frame(stage,inherited,inv71,owner,acl,defaults,targets,triggers)
def projection(s,frame,md5,prior_pair,media_pair,inv,prior166_sha,prior167_sha):
    ck(isinstance(frame,Frame))
    j70.projection(s,(170,frame.inherited,frame.owner,frame.defaults,frame.acl),md5,prior_pair,media_pair,inv,prior166_sha,prior167_sha)
def columns_delta(b,a,bi,ai):
    add={("items",i)for i in(21,22,23)}|{("trade_item_reservations",3)}
    ck(set(a)-set(b)==add and set(b)<=set(a))
    for key,x in b.items():
        y=a[key];ck(x[:9]==y[:9])
        if key[0]=="items":
            pos=key[1];old_attr=bi.tables[0].attributes[pos-1];new_attr=ai.tables[0].attributes[pos-1]
            ck(old_attr[0]==new_attr[0]==pos and old_attr[3]==new_attr[3]and new_attr[11]is False and new_attr[12]is None)
            ck((x[9]!=y[9])is old_attr[11])
        else:ck(x==y)
    return True
def c66_target_delta(b,a,bt,at):
    names={"create_proposal","reserve_trade_items","adaptive_feed"}
    ck(set(a)==set(b)=={v[0]for v in r66.TARGETS})
    for n,x in b.items():
        y=a[n];ck(x[:2]==y[:2]and x[4]==y[4]and ((x[2]!=y[2])is(n in names))and ((x[3]!=y[3])is(n=="create_proposal")))
        if n in names:
            ck(x[0]==bt[n][0]and y[0]==at[n][0]and x[2]==bt[n][3]and y[2]==at[n][3])
    return True
def catalog_delta(b,a):
    add,drop,change=inventory.catalog_sets();radd,rdrop,rchange=routines.catalog_sets()
    ck(not(add&radd or drop&rdrop or change&rchange))
    ck((set(a)-set(b),set(b)-set(a),{k for k in set(b)&set(a)if b[k]!=a[k]})==(add|radd,drop|rdrop,change|rchange))
    return True
def transition(b,a,emit):
    ck(isinstance(b,Frame)and isinstance(a,Frame)and (b.stage,a.stage)==(170,171))
    x,y=b.inherited,a.inherited;xh,yh=x[1],y[1];xb,yb=xh[0],yh[0];xx,yy=xb[1],yb[1];xc,yc=xx[1],yy[1]
    ((xs,xp),xi),xe,xl,xsid=xc;((ys,yp),yi),ye,yl,ysid=yc
    emit("catalog_delta");ck(catalog_delta(xs,ys)is True)
    emit("inventory_delta");ck(inventory.delta(b.inventory,a.inventory)is True)
    emit("inherited_columns");ck(columns_delta(xb[5],yb[5],b.inventory,a.inventory)is True)
    emit("inherited_targets");ck(c66_target_delta(xb[6],yb[6],b.targets,a.targets)is True)
    fids={v[0]for v in xb[6].values()}|{v[1]for v in xx[5]}|{v[0]for v in xh[3].values()}|{v[0]for v in x[5].values()}|{v[0]for v in b.acl[5].values()}
    emit("routine_delta");ck(routines.target_delta(b.targets,a.targets,frozenset(fids))is True)
    tids={v[0]for v in x[6].values()}|set(xh[4]);emit("trigger_delta");ck(routines.trigger_delta(b.triggers,a.triggers,frozenset(tids))is True)
    # #169 snapshot captures all items/profiles triggers. Exactly guard added;
    # it must bind same raw trigger OID/name/function and digest as new gate.
    emit("inherited_trigger_delta");key=(y[3],"guard_item_inventory")
    ck(set(y[6])-set(x[6])=={key}and set(x[6])<=set(y[6])and all(x[6][k]==y[6][k]for k in x[6]))
    g=a.triggers["guard_item_inventory"];ck(y[6][key]==(g[0],"O",g[2],g[5]))
    emit("all_other_metadata_equal")
    ck(b.owner==a.owner==b.inventory.owner==a.inventory.owner and b.acl==a.acl and b.defaults==a.defaults)
    ck(x[0]==y[0]==169 and x[2:6]==y[2:6]and x[7]==y[7])
    ck(xh[1:]==yh[1:]and xb[:1]==yb[:1]and xb[2:5]==yb[2:5]and xb[7:]==yb[7:]and xx[0]==yy[0]and xx[2:]==yy[2:])
    ck(xp==yp and xi==yi and xe==ye and xl==yl and xsid==ysid)
    return True
