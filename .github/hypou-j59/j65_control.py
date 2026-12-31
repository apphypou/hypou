"""J65 exact disposable 158–160 controller proposal.
Requires verified same-run J64 157 and outer legacy storage fingerprint.
No application/worker invocation, provider/network, 161+, or production.
"""
import os,re
from pathlib import Path
import control as j59
import j61_control as old
import j61_catalog as catalog
import j62_control as j62
import j62_policy as policy
import j62_rte_evolution as evolution
import j63_meta as prior
import j64_control as j64
import j64_ext as ext
import j64_meta as prior_meta
import stock
import j65_meta as m
import j65_receipts as rec
import j65_capture as extra

ORDINALS=(158,159,160)
check=old.check
def labels(stage):
    check(type(stage)is int and stage in rec.STAGES)
    base=j64.labels(157)
    if stage>=159:base=tuple(v for v in base if v!="target_snapshot")
    return base+tuple(k for k,_ in extra.new_groups(stage))+("context","raw_stock","stage_targets","binding")
def trace_plan():
    rows=["J65:157:package_before","J65:157:base_seed"]
    rows+=["J65:157:base:"+v for v in labels(157)]+["J65:157:base_projection","J65:157:base_verified"]
    for i in ORDINALS:
        p="J65:%d:"%i
        rows+=[p+"package_pre"]+[p+"pre:"+v for v in labels(i-1)]+[p+"pre_equal",p+"pre_projection",p+"source_possible",p+"source_ack"]
        rows+=[p+"post:"+v for v in labels(i)]+[p+v for v in ("catalog_delta","policy_delta","target_delta","identity_delta","stock_delta","post_projection","package_checked","post_verified","commit_possible","commit_ack","package_post")]
        rows+=[p+"readback:"+v for v in labels(i)]+[p+"readback_projection",p+"fresh_verified"]
    return tuple(rows+["J65:160:done"])
TRACE=frozenset(trace_plan())
check(len(TRACE)==len(trace_plan()))
def note(label):
    check(label in TRACE)
    b=(label+"\n").encode("ascii");check(os.write(3,b)==len(b))
def marker(s,i,label):
    check(type(i)is int and i in ORDINALS and label in ("source","commit"))
    b=("J65:%d:%s"%(i,label)).encode("ascii")
    s.write(b"SELECT '"+b+b"';\n");check(s.line(len(b)+1)==b+b"\n")
def seed(s):
    # Same fresh read-only snapshot; rerun full exact J64 capture after this.
    s.write(old.SCOPE);j64.sterile(s,157,True)
    s.write(stock.QUERY);st=s.line(71);check(re.fullmatch(rb"stock:[0-9a-f]{64}\n",st)is not None)
    s.write(old.BUCKET_SQL);bu=s.line(72);check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None)
    s.write(j62.EXTENSIONS);ex=s.line(69);check(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ex)is not None)
    s.write(old.RESTORE);uid,_=policy.read(s)
    s.write(old.SCOPE);s.write(evolution.COL_SQL);cols=evolution.parse_catalog(s.line(evolution.COL_CAP));s.write(old.RESTORE)
    return ((st,bu),ex,uid,cols)
def capture(s,root,stage,readonly,inv,emit):
    check(stage in rec.STAGES and inv is not None)
    # Reuse actual J64 capture_after and exact remaining groups. Do
    # not call old trace-emitting diagnostic wrappers in this lane:
    # any failure stays a J65 success-prefix hold.
    data,got=j64.capture_after(s,root,157,readonly,inv,emit)
    s.write(old.SCOPE)
    for label,items in ext.groups(157):
        emit(label);old.scalar(s,prior.bool_sql(items))
    emit("extension_snapshot");s.write(ext.SNAP_SQL);es=ext.parse_snap(s.line(ext.CAP),157)
    for label,items in prior_meta.groups(157):
        emit(label);old.scalar(s,prior.bool_sql(items))
    legacy_targets=None
    if stage<=158:
        emit("target_snapshot");s.write(prior_meta.TARGET_SQL);legacy_targets=prior_meta.parse_targets(s.line(prior_meta.TARGET_CAP),157)
    emit("settings_identity");sid=j64.settings_identity(s,157);s.write(old.RESTORE)
    core=(data,es,legacy_targets,sid)
    check(got==inv)
    ((snap,pol),identity),es,legacy_targets,sid=core
    s.write(old.SCOPE)
    for label,items in extra.new_groups(stage):
        emit(label);old.scalar(s,prior.bool_sql(items))
    emit("context");s.write(m.oid_sql());ctx=m.parse_context(s.line(256))
    check(ctx[3:]==(16,2950) and inv[2][1]==2950 and ctx[0]!=inv[2][0])
    emit("raw_stock");s.write(extra.STOCK_SQL);raw=extra.parse_stock(s.line(extra.STOCK_CAP))
    raw_by_name=rec.parse_raw_stock(raw,pol,ctx[1])
    emit("stage_targets");s.write(extra.target_sql(stage));targets=extra.parse_targets(s.line(extra.TARGET_CAP),stage)
    emit("binding");m.expected_ast(pol,inv[2],ctx)
    check({("policy",)+k for k in pol if k[0]=="public" or k[:2]==("storage","objects")}=={k for k in snap if k[:2]==("policy","public") or k[:3]==("policy","storage","objects")})
    check({k for k in m.NEW_STORAGE if k in pol}==(set()if stage==157 else set(m.NEW_STORAGE)))
    by=rec.target_rows(stage,targets);check(by["is_user_suspended"][1]==ctx[0])
    if legacy_targets is not None:
        check(len(legacy_targets)==4 and all((v[0],v[1],v[2],v[3],v[5])==(n,r[1],r[2],r[3],r[5])for n,(v,r) in enumerate(zip(legacy_targets,targets[:4]))))
    s.write(old.RESTORE)
    return (stage,core,inv,ctx,raw_by_name,targets)
def accepted(frame):
    stage,core,inv,ctx,raw,targets=frame
    if stage==157:return ()
    pol=core[0][0][1];ids=tuple(pol[k][0]for k in m.NEW_STORAGE)
    check(len(ids)==2 and all(prior.oid(x)for x in ids)and ids[0]!=ids[1])
    check(all(raw[k[2]][0]==oid for k,oid in zip(m.NEW_STORAGE,ids)))
    return ids
def projection_sql(ids):
    check(type(ids)is tuple and (not ids or (len(ids)==2 and all(prior.oid(x)for x in ids) and ids[0]!=ids[1])))
    # Exact historical names only. New names are never blanket excluded:
    # each is tied to accepted same-session physical policy OID.
    names=",".join(prior.literal(n)for n in sorted(rec.LEGACY_EXCLUDES))
    clause=""
    if ids:
        clause=" AND NOT ("+" OR ".join("(p.polname="+prior.literal(k[2])+" AND p.oid="+str(oid)+"::oid)"for k,oid in zip(m.NEW_STORAGE,ids))+")"
    return ("SELECT md5(coalesce(jsonb_agg(to_jsonb(p) order by p.oid)::text,'[]')) from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname not in ("+names+")"+clause+";\n").encode()
def verify_projection(s,frame,digest):
    check(type(digest)is str and re.fullmatch("[0-9a-f]{32}",digest)is not None)
    ids=accepted(frame);by_name=dict(zip((k[2]for k in m.NEW_STORAGE),ids))
    check(rec.projected_stock(frame[0],frame[4],by_name,rec.LEGACY_EXCLUDES)==digest)
    s.write(old.SCOPE);s.write(projection_sql(ids))
    check(s.line(33)==digest.encode("ascii")+b"\n");s.write(old.RESTORE)
def transition(i,b,a,emit):
    check(type(i)is int and i in ORDINALS and (b[0],a[0])==(i-1,i))
    _,bc,binv,bctx,br,bt=b;_,ac,ainv,actx,ar,at=a
    ((bs,bp),bi),be,btarget,bsid=bc;((ass,ap),ai),ae,atarget,asid=ac
    emit("catalog_delta");check(m.delta(i,bs,ass)is True)
    emit("policy_delta");check(m.storage_delta(i,bp,ap,binv[2],bctx)is True)
    emit("target_delta")
    tb=rec.target_rows(i-1,bt);ta=rec.target_rows(i,at)
    check(set(ta)-set(tb)==({"set_staff_role"}if i==158 else set())and set(tb)<=set(ta))
    for k,x in tb.items():
        y=ta[k];check(x[:3]==y[:3] and x[4:]==y[4:])
        change=(i==159 and k=="recommended_items")or(i==160 and k in ("claim_background_jobs","finish_background_job"))
        check((x[3]!=y[3]) is change)
    if i==158:
        check(btarget==atarget and ta["set_staff_role"][1]not in {x[1]for x in tb.values()})
    emit("identity_delta");check(binv==ainv and bctx==actx and bi==ai and be==ae and prior.oid(bsid)and bsid==asid)
    emit("stock_delta")
    check(set(ar)-set(br)==({k[2]for k in m.NEW_STORAGE}if i==158 else set()))
    check(set(br)<=set(ar)and all(br[k]==ar[k]for k in br))
    if i!=158:check(accepted(b)==accepted(a))
    return True
def sequence(root,sources,connect,probe,legacy_stock_md5):
    check(type(sources)is dict and set(sources)==set(ORDINALS))
    check(type(legacy_stock_md5)is str and re.fullmatch("[0-9a-f]{32}",legacy_stock_md5)is not None)
    for i in ORDINALS:check(m.admit(i,sources[i])==sources[i])
    note("J65:157:package_before");pkg=probe()
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
        note("J65:157:base_seed");inv=seed(s)
        current=capture(s,root,157,True,inv,lambda step:note("J65:157:base:"+step))
        note("J65:157:base_projection");verify_projection(s,current,legacy_stock_md5)
        s.write(b"ROLLBACK;\n");s.finish()
    note("J65:157:base_verified")
    for i in ORDINALS:
        p="J65:%d:"%i
        note(p+"package_pre");check(probe()==pkg)
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
            before=capture(s,root,i-1,False,inv,lambda step:note(p+"pre:"+step))
            note(p+"pre_equal");check(before==current)
            note(p+"pre_projection");verify_projection(s,before,legacy_stock_md5)
            note(p+"source_possible");s.write(sources[i]);marker(s,i,"source");note(p+"source_ack")
            after=capture(s,root,i,False,inv,lambda step:note(p+"post:"+step))
            check(transition(i,before,after,lambda step:note(p+step))is True)
            note(p+"post_projection");verify_projection(s,after,legacy_stock_md5)
            note(p+"package_checked");check(probe()==pkg)
            note(p+"post_verified");note(p+"commit_possible");s.write(b"COMMIT;\n");marker(s,i,"commit");note(p+"commit_ack");s.finish()
        note(p+"package_post");check(probe()==pkg)
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
            fresh=capture(s,root,i,True,inv,lambda step:note(p+"readback:"+step))
            check(fresh==after);note(p+"readback_projection");verify_projection(s,fresh,legacy_stock_md5)
            s.write(b"ROLLBACK;\n");s.finish()
        current=fresh;note(p+"fresh_verified")
    ids=accepted(current);check(len(ids)==2)
    note("J65:160:done");return ORDINALS,ids
def run(root,cid,work,legacy_stock_md5):
    root=Path(root).resolve(strict=True)
    try:return sequence(root,{i:m.read_source(root,i)for i in ORDINALS},lambda:j59.Session(cid,work),lambda:ext.package(cid,work),legacy_stock_md5)
    except Exception:raise old.HOLD("J65 not verified; dispose without retry")from None
