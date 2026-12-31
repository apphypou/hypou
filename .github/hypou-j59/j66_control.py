"""J66 exact conditional disposable originals 161–165.
Requires same-run J65 terminal160 and validated pair, no 166+, no providers.
"""
import os,re
from pathlib import Path
import control as j59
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
import j66_meta as m
import j66_receipts as r
import j66_capture as extra
ORDINALS=m.ORDINALS
check=old.check
def labels(stage):
    check(type(stage)is int and stage in m.STAGES)
    return j65.labels(160)+tuple(k for k,_ in extra.groups(stage))+("j66_context","j66_buckets","j66_columns","j66_targets","j66_event","j66_coordinates","j66_binding")
def trace_plan():
    rows=["J66:160:package_before","J66:160:base_seed"]+["J66:160:base:"+v for v in labels(160)]+["J66:160:base_projection","J66:160:base_verified"]
    for i in ORDINALS:
        p="J66:%d:"%i
        rows+=[p+"package_pre"]+[p+"pre:"+v for v in labels(i-1)]+[p+"pre_equal",p+"pre_projection",p+"source_possible",p+"source_ack"]
        rows+=[p+"post:"+v for v in labels(i)]+[p+v for v in ("catalog_delta","policy_delta","identity_delta","stock_delta","bucket_delta","columns_delta","targets_delta","event_delta","post_projection","package_checked","post_verified","commit_possible","commit_ack","package_post")]
        rows+=[p+"readback:"+v for v in labels(i)]+[p+"readback_projection",p+"fresh_verified"]
    return tuple(rows+["J66:165:done"])
TRACE=frozenset(trace_plan());check(len(TRACE)==len(trace_plan()))
def note(label):
    check(label in TRACE);b=(label+"\n").encode("ascii");check(os.write(3,b)==len(b))
def marker(s,i,label):
    check(type(i)is int and i in ORDINALS and label in ("source","commit"))
    b=("J66:%d:%s"%(i,label)).encode("ascii");s.write(b"SELECT '"+b+b"';\n");check(s.line(len(b)+1)==b+b"\n")
def sterile(s,stage,readonly):
    # Original J64:157 exact sterile directory with solely new empty
    # trade_item_reservations added after164. All old checks preserved.
    names=old.EXPECTED_NAMES+("public.ai_consent_receipts","public.background_jobs","public.push_delivery_receipts","public.runtime_settings")
    if stage>=164:names+=("public.trade_item_reservations",)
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
def capture_inherited(s,root,stage,readonly,inv,emit):
    # Exact inherited J64/J65 capture steps; only expected bucket digest
    # evolution and sterile directory change are handled separately.
    s.write(old.SCOPE)
    emit("sterile");sterile(s,stage,readonly)
    emit("catalog");frames=catalog.frames();check(type(frames)is tuple and 1<=len(frames)<=32)
    lines=[]
    for sql,cap in frames:
        check(type(sql)is bytes and type(cap)is int and 1<=cap<=1048576);s.write(sql);lines.append(s.line(cap))
    snap=catalog.parse(tuple(lines));check(snap is not None)
    emit("stock");s.write(stock.QUERY);st=s.line(71);check(re.fullmatch(rb"stock:[0-9a-f]{64}\n",st)is not None and st==inv[0][0])
    emit("bucket");s.write(old.BUCKET_SQL);bu=s.line(72);check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None)
    emit("routine151");old.scalar(s,old.batch.routine_check_sql(root,151).encode())
    emit("shape155");old.scalar(s,j63.shape_after(155))
    emit("absence152");old.scalar(s,j62.ABSENCE)
    emit("extensions");s.write(j62.EXTENSIONS);ex=s.line(69);check(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ex)is not None and ex==inv[1])
    emit("shape147");old.scalar(s,shape.check_sql(147).encode());s.write(old.RESTORE)
    emit("policy");uid,pol=policy.read(s)
    emit("columns");s.write(old.SCOPE);s.write(evo.COL_SQL);cols=evo.parse_catalog(s.line(evo.COL_CAP));s.write(old.RESTORE)
    emit("invariant");check(uid==inv[2]and cols==inv[3])
    emit("keyset");check({("policy",)+k for k in pol if k[0]=="public"}=={k for k in snap if k[:2]==("policy","public")})
    s.write(old.SCOPE)
    for label,items in prior.protected_groups(155):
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
    emit("stage_targets");s.write(c65.target_sql(160));targets=c65.parse_targets(s.line(c65.TARGET_CAP),160)
    emit("binding");m65.expected_ast(pol,uid,ctx)
    check({("policy",)+k for k in pol if k[0]=="public"or k[:2]==("storage","objects")}=={k for k in snap if k[:2]==("policy","public")or k[:3]==("policy","storage","objects")})
    check(set(m65.NEW_STORAGE)<=set(pol)and r65.target_rows(160,targets)["is_user_suspended"][1]==ctx[0])
    s.write(old.RESTORE)
    return (160,core,inv,ctx,raw_by_name,targets),bu
def capture(s,root,stage,readonly,inv,emit):
    check(type(stage)is int and stage in m.STAGES)
    if stage==160:
        inherited=j65.capture(s,root,160,readonly,inv,emit);bu=inv[0][1]
    else:inherited,bu=capture_inherited(s,root,stage,readonly,inv,emit)
    check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None)
    digest=bu[7:-1].decode("ascii")
    s.write(old.SCOPE)
    for label,items in extra.groups(stage):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j66_context");s.write(m.CTX_SQL);ctx=m.parse_ctx(s.line(512),stage)
    emit("j66_buckets");s.write(r.BUCKET_SQL);buckets=r.parse_buckets(s.line(r.BUCKET_CAP),stage,digest)
    emit("j66_columns");s.write(r.COL_SQL);cols=r.parse_columns(s.line(r.COL_CAP),stage,ctx)
    emit("j66_targets");s.write(r.targets_sql(stage));targets=r.parse_targets(s.line(r.TGT_CAP),stage,ctx)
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
PROJECT_BUCKET_SQL=b"""SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(CASE WHEN b.id='chat-media' THEN jsonb_set(to_jsonb(b),'{public}','true'::jsonb,false) ELSE to_jsonb(b) END ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets);
"""
def verify_projection(s,frame,md5,pair,inv):
    stage,base,digest,buckets,ctx,cols,targets,event,coord=frame
    check(j65.accepted(base)==pair);j65.verify_projection(s,base,md5)
    # Independently compare complete raw bucket JSONB projected old digest,
    # then exact same-session stock SQL digest; no broad row normalization.
    prev=inv[0][1];check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",prev)is not None)
    projected=[]
    for raw in buckets:
        vr=r.obj(raw)
        if vr["id"]=="chat-media"and stage>160:
            check(vr["public"]is False and raw.count(b'"public": false')==1)
            raw=raw.replace(b'"public": false',b'"public": true')
        projected.append(raw)
    check(r.bucket_hash(tuple(projected))==prev[7:-1].decode("ascii"))
    s.write(old.SCOPE);s.write(old.BUCKET_SQL if stage==160 else PROJECT_BUCKET_SQL);check(s.line(72)==prev);s.write(old.RESTORE)
def transition(i,b,a,emit):
    check(type(i)is int and i in ORDINALS and (b[0],a[0])==(i-1,i))
    _,bb,bd,br,bc,bcol,bt,be,bco=b;_,ab,ad,ar,ac,acol,at,ae,aco=a
    check(prior.digest(bd)and prior.digest(ad)and r.bucket_hash(br)==bd and r.bucket_hash(ar)==ad and prior.oid(be)and prior.oid(ae)and type(bc)is tuple and type(ac)is tuple and len(bc)==len(ac)==15)
    _,bcore,binv,bctx,braw,btargets=bb;_,acore,ainv,actx,araw,atargets=ab
    ((bs,bp),bi),bx,bl,bsid=bcore;((ass,ap),ai),ax,al,asid=acore
    emit("catalog_delta");check(m.delta(i,bs,ass)is True)
    emit("policy_delta");check(m.policy_delta(i,bp,ap,binv[2],ac,actx[2])is True)
    emit("identity_delta")
    check(binv==ainv and bctx==actx and bi==ai and bx==ax and bl==al and bsid==asid and btargets==atargets)
    check(bc[:6]==ac[:6]and bc[7:]==ac[7:]and (bc[6]==0 and prior.oid(ac[6])if i==164 else bc[6]==ac[6]))
    emit("stock_delta")
    removed={k[2]for k in m.DROP_STORAGE}if i==161 else set()
    check(set(braw)-set(araw)==removed and set(araw)<=set(braw)and all(araw[k]==braw[k]for k in araw))
    check(j65.accepted(bb)==j65.accepted(ab))
    emit("bucket_delta");check(r.bucket_delta(i,br,ar)is True and ((bd!=ad)is(i==161)))
    emit("columns_delta");check(r.column_delta(i,bcol,acol)is True and (bco is None and aco is not None if i==164 else bco==aco))
    emit("targets_delta");check(r.target_delta(i,bt,at)is True)
    emit("event_delta");check((be!=ae)is(i==165))
    return True
def sequence(root,sources,connect,probe,legacy_stock_md5,prior_pair):
    check(type(sources)is dict and set(sources)==set(ORDINALS) and type(legacy_stock_md5)is str and re.fullmatch("[0-9a-f]{32}",legacy_stock_md5)is not None)
    check(type(prior_pair)is tuple and len(prior_pair)==2 and all(prior.oid(x)for x in prior_pair)and prior_pair[0]!=prior_pair[1])
    for i in ORDINALS:check(m.admit(i,sources[i])==sources[i])
    note("J66:160:package_before");pkg=probe()
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);note("J66:160:base_seed");inv=j65.seed(s)
        current=capture(s,root,160,True,inv,lambda step:note("J66:160:base:"+step));note("J66:160:base_projection");verify_projection(s,current,legacy_stock_md5,prior_pair,inv)
        s.write(b"ROLLBACK;\n");s.finish()
    note("J66:160:base_verified")
    for i in ORDINALS:
        p="J66:%d:"%i;note(p+"package_pre");check(probe()==pkg)
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN);before=capture(s,root,i-1,False,inv,lambda step:note(p+"pre:"+step))
            note(p+"pre_equal");check(before==current);note(p+"pre_projection");verify_projection(s,before,legacy_stock_md5,prior_pair,inv)
            note(p+"source_possible");s.write(sources[i]);marker(s,i,"source");note(p+"source_ack")
            after=capture(s,root,i,False,inv,lambda step:note(p+"post:"+step));check(transition(i,before,after,lambda step:note(p+step))is True)
            note(p+"post_projection");verify_projection(s,after,legacy_stock_md5,prior_pair,inv);note(p+"package_checked");check(probe()==pkg)
            note(p+"post_verified");note(p+"commit_possible");s.write(b"COMMIT;\n");marker(s,i,"commit");note(p+"commit_ack");s.finish()
        note(p+"package_post");check(probe()==pkg)
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);fresh=capture(s,root,i,True,inv,lambda step:note(p+"readback:"+step))
            check(fresh==after);note(p+"readback_projection");verify_projection(s,fresh,legacy_stock_md5,prior_pair,inv);s.write(b"ROLLBACK;\n");s.finish()
        current=fresh;note(p+"fresh_verified")
    note("J66:165:done");return ORDINALS,prior_pair,current[2]
def run(root,cid,work,legacy_stock_md5,prior_pair):
    root=Path(root).resolve(strict=True)
    try:return sequence(root,{i:m.read_source(root,i)for i in ORDINALS},lambda:j59.Session(cid,work),lambda:ext.package(cid,work),legacy_stock_md5,prior_pair)
    except Exception:raise old.HOLD("J66 not verified; dispose without retry")from None
