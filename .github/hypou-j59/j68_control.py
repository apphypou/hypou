"""J68 held exact one-step wrapper derivative167 after same-run verified166.
No 168+, external provider/network/client actions or production.
"""
import os,re,json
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
import j66_control as j66
import j66_meta as m
import j66_receipts as r
import j66_capture as extra
import j67_control as j67
import j68_meta as h
import j68_raw as hraw
ORDINALS=(167,)
check=old.check
def labels():return j67.labels()+("j68_safety","j68_functions","j68_raw_context","j68_policies","j68_targets","j68_triggers","j68_buckets")
def trace_plan():
    p="J68:167:"
    return tuple(["J68:166:package_before","J68:166:base_seed"]+["J68:166:base:"+v for v in labels()]+["J68:166:base_projection","J68:166:base_verified",p+"package_pre"]+[p+"pre:"+v for v in labels()]+[p+"pre_equal",p+"pre_projection",p+"source_possible",p+"source_ack"]+[p+"post:"+v for v in labels()]+[p+v for v in ("catalog_delta","policy_delta","stock_delta","bucket_delta","validator_delta","new_functions","all_other_metadata_equal","post_projection","package_checked","post_verified","commit_possible","commit_ack","package_post")]+[p+"readback:"+v for v in labels()]+[p+"readback_projection",p+"fresh_verified",p+"done"])
TRACE=frozenset(trace_plan());check(len(TRACE)==len(trace_plan()))
def note(label):
    check(label in TRACE);b=(label+"\n").encode("ascii");check(os.write(3,b)==len(b))
RAW_CONTEXT_TRANSPORT=("ctx_folder_write_hold","ctx_folder_line_hold","ctx_folder_parse_hold","ctx_catalog_write_hold","ctx_catalog_line_hold")
RAW_CONTEXT_REASONS=frozenset(RAW_CONTEXT_TRANSPORT+hraw.CTX_REASONS)
check(len(RAW_CONTEXT_REASONS)==170)
def raw_context_note(reason):
    check(type(reason)is str and reason in RAW_CONTEXT_REASONS)
    b=(reason+"\n").encode("ascii");check(os.write(4,b)==len(b))
def raw_context_step(reason,action):
    check(reason in RAW_CONTEXT_TRANSPORT)
    try:return action()
    except Exception:
        raw_context_note(reason);raise
def marker(s,label):
    check(label in ("source","commit"));b=("J68:167:"+label).encode("ascii");s.write(b"SELECT '"+b+b"';\n");check(s.line(len(b)+1)==b+b"\n")
def parse_c65_targets(raw,stage):
    check(type(stage)is int and stage in (166,167))
    if stage==166:return c65.parse_targets(raw,160)
    rows=policy.frame(raw,c65.TARGET_CAP);check(type(rows)is list and len(rows)==len(r65.FIXED));out=[]
    for i,(row,n)in enumerate(zip(rows,r65.FIXED)):
        check(type(row)is list and len(row)==6 and type(row[0])is int and row[0]==i and prior.oid(row[1])and row[2]is True and row[3]==(h.MEDIA_NEW if n=="validate_item_media_url"else r65.BODIES[n][1])and prior.digest(row[4])and row[5]==r65.DEFAULTS[i])
        out.append((n,*row[1:]))
    check(len({v[1]for v in out})==len(out));return tuple(out)
def capture_inherited(s,root,stage,readonly,inv,emit):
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
    emit("stage_targets");s.write(c65.target_sql(160));targets=parse_c65_targets(s.line(c65.TARGET_CAP),stage)
    emit("binding");m65.expected_ast(pol,uid,ctx)
    check({("policy",)+k for k in pol if k[0]=="public"or k[:2]==("storage","objects")}=={k for k in snap if k[:2]==("policy","public")or k[:3]==("policy","storage","objects")})
    check(set(m65.NEW_STORAGE)<=set(pol)and dict((v[0],v)for v in targets)["is_user_suspended"][1]==ctx[0])
    s.write(old.RESTORE)
    return (160,core,inv,ctx,raw_by_name,targets),bu
def capture_base(s,root,stage,readonly,inv,emit):
    check(type(stage)is int and stage in (166,167))
    inherited,bu=capture_inherited(s,root,stage,readonly,inv,emit)
    check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None)
    digest=bu[7:-1].decode("ascii")
    s.write(old.SCOPE)
    for label,items in extra.groups(165):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j66_context");s.write(m.CTX_SQL);ctx=m.parse_ctx(s.line(512),165)
    emit("j66_buckets");s.write(r.BUCKET_SQL);buckets=r.parse_buckets(s.line(r.BUCKET_CAP),165,digest)
    emit("j66_columns");s.write(r.COL_SQL);cols=r.parse_columns(s.line(r.COL_CAP),165,ctx)
    emit("j66_targets");s.write(r.targets_sql(165));targets=j67.parse_targets(s.line(r.TGT_CAP),166,ctx)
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
def capture(s,root,stage,readonly,inv,emit):
    b=capture_base(s,root,stage,readonly,inv,emit)
    pol=b[1][1][0][0][1];role=b[1][3][2];rel=b[1][3][1]
    s.write(old.SCOPE);emit("j68_safety");old.scalar(s,prior.bool_sql(h.SAFETY))
    emit("j68_functions");old.scalar(s,prior.bool_sql(h.function_gates(stage)))
    emit("j68_raw_context")
    raw_context_step("ctx_folder_write_hold",lambda:s.write(b"SELECT 'storage.foldername(text)'::regprocedure::oid::bigint;\n"))
    folder_raw=raw_context_step("ctx_folder_line_hold",lambda:s.line(16))
    folder=raw_context_step("ctx_folder_parse_hold",lambda:r.parse_event(folder_raw))
    raw_context_step("ctx_catalog_write_hold",lambda:s.write(hraw.CAT_SQL))
    catalog_raw=raw_context_step("ctx_catalog_line_hold",lambda:s.line(hraw.CAT_CAP))
    ctx=hraw.parse_context(catalog_raw,inv[2][0],b[4][0],folder,rel,b[4][3],emit=raw_context_note)
    emit("j68_policies");s.write(h.POLICY_SQL);pair=h.check_policies(s.line(h.POLICY_CAP),stage,pol,ctx,rel,role)
    emit("j68_targets");s.write(h.NEW_TARGET_SQL);targets=h.new_targets(s.line(h.NEW_TARGET_CAP),stage)
    emit("j68_triggers");s.write(h.TRIGGER_SQL);triggers=h.parse_triggers(s.line(h.TRIGGER_CAP))
    emit("j68_buckets");check(h.bucket_gate(b[3],stage)is True and r.bucket_hash(b[3])==b[2])
    s.write(old.RESTORE)
    return (b,ctx,pair,targets,triggers)
def projection(s,frame,md5,prior_pair,inv,prior_bucket_sha):
    base,ctx,pair,targets,triggers=frame;stage=base[0]
    check(stage in (166,167)and type(pair)is tuple and len(pair)==(2 if stage==167 else 0))
    check(j65.accepted(base[1])==prior_pair)
    # Exact physical identities only; no generic exclusion or raw exports.
    got,sql=h.stock_projection(stage,base[1][4],prior_pair,pair);check(got==md5)
    s.write(old.SCOPE);s.write(sql);check(s.line(33)==md5.encode()+b"\n")
    # First compare the full captured raw bytes after undoing precisely the
    # two new bucket public flips to actual preceding J67's digest. Also
    # independently preserve original J66 legacy chat public projection.
    check(r.bucket_hash(h.project_buckets(base[3],stage))==prior_bucket_sha)
    prev=inv[0][1];check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",prev)is not None and r.bucket_hash(h.project_buckets(base[3],stage,True))==prev[7:-1].decode("ascii"))
    s.write(old.BUCKET_SQL if stage==166 else h.BUCKET_PRIOR_SQL);check(s.line(72)==b"BUCKET:"+prior_bucket_sha.encode()+b"\n")
    s.write(j66.PROJECT_BUCKET_SQL if stage==166 else h.BUCKET_LEGACY_SQL);check(s.line(72)==prev)
    s.write(old.RESTORE)
def transition(b,a,emit,prior_pair):
    bb,bc,bpair,bt,btr=b;ab,ac,apair,at,atr=a
    check((bb[0],ab[0])==(166,167)and bpair==()and type(apair)is tuple and len(apair)==2 and len(set(prior_pair+apair))==4)
    x,y=bb[1],ab[1];xcore,ycore=x[1],y[1];((xs,xp),xi),xe,xl,xsid=xcore;((ys,yp),yi),ye,yl,ysid=ycore
    emit("catalog_delta");check(h.catalog_delta(xs,ys)is True)
    emit("policy_delta");check(h.policy_delta(xp,yp)is True)
    emit("stock_delta");check(h.raw_delta(x[4],y[4])is True)
    check(j65.accepted(x)==j65.accepted(y)==prior_pair)
    emit("bucket_delta");check(h.bucket_delta(bb[3],ab[3])is True and bb[2]!=ab[2])
    emit("validator_delta")
    xrows={v[0]:v for v in x[5]};yrows={v[0]:v for v in y[5]};name="validate_item_media_url"
    check(set(xrows)==set(yrows)==set(r65.FIXED) and all(xrows[k]==yrows[k]for k in xrows if k!=name))
    check(xrows[name][3]==h.MEDIA_OLD and yrows[name][3]==h.MEDIA_NEW and xrows[name][:3]==yrows[name][:3] and xrows[name][4:]==yrows[name][4:])
    emit("new_functions");check(bt=={}and set(at)=={v[0]for v in h.FUNS} and all(prior.oid(v[0])for v in at.values()) and len({v[0]for v in at.values()})==2)
    old_oids={v[1]for v in x[5]}|{v[0]for v in bb[6].values()}
    check(all(v[0]not in old_oids for v in at.values()))
    emit("all_other_metadata_equal");check(x[0]==y[0]and x[2:4]==y[2:4] and xi==yi and xe==ye and xl==yl and xsid==ysid)
    check(bb[4:]==ab[4:]and bc==ac and btr==atr)
    return True
def sequence(root,original,connect,probe,legacy_stock_md5,prior_pair,prior_bucket_sha):
    derivative=h.derive(original);check(type(legacy_stock_md5)is str and re.fullmatch("[0-9a-f]{32}",legacy_stock_md5)is not None)
    check(type(prior_pair)is tuple and len(prior_pair)==2 and all(prior.oid(x)for x in prior_pair)and prior_pair[0]!=prior_pair[1] and prior.digest(prior_bucket_sha))
    note("J68:166:package_before");pkg=probe()
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);note("J68:166:base_seed");inv=j67.seed(s,prior_bucket_sha)
        current=capture(s,root,166,True,inv,lambda v:note("J68:166:base:"+v));note("J68:166:base_projection");projection(s,current,legacy_stock_md5,prior_pair,inv,prior_bucket_sha)
        s.write(b"ROLLBACK;\n");s.finish()
    note("J68:166:base_verified")
    p="J68:167:";note(p+"package_pre");check(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN);before=capture(s,root,166,False,inv,lambda v:note(p+"pre:"+v))
        note(p+"pre_equal");check(before==current);note(p+"pre_projection");projection(s,before,legacy_stock_md5,prior_pair,inv,prior_bucket_sha)
        note(p+"source_possible");s.write(derivative);marker(s,"source");note(p+"source_ack")
        after=capture(s,root,167,False,inv,lambda v:note(p+"post:"+v));check(transition(before,after,lambda v:note(p+v),prior_pair)is True)
        note(p+"post_projection");projection(s,after,legacy_stock_md5,prior_pair,inv,prior_bucket_sha)
        note(p+"package_checked");check(probe()==pkg);note(p+"post_verified");note(p+"commit_possible");s.write(b"COMMIT;\n");marker(s,"commit");note(p+"commit_ack");s.finish()
    note(p+"package_post");check(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);fresh=capture(s,root,167,True,inv,lambda v:note(p+"readback:"+v))
        check(fresh==after);note(p+"readback_projection");projection(s,fresh,legacy_stock_md5,prior_pair,inv,prior_bucket_sha);s.write(b"ROLLBACK;\n");s.finish()
    note(p+"fresh_verified");note(p+"done");return ORDINALS,prior_pair,fresh[2],fresh[0][2]
def run(root,cid,work,legacy_stock_md5,prior_pair,prior_bucket_sha):
    root=Path(root).resolve(strict=True)
    try:return sequence(root,h.read_source(root),lambda:j59.Session(cid,work),lambda:ext.package(cid,work),legacy_stock_md5,prior_pair,prior_bucket_sha)
    except Exception:raise old.HOLD("J68 not verified; dispose without retry")from None
