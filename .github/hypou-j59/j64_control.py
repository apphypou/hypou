"""J64 conditional local pg_trgm / exact feed schema / seed-omitted media settings.
Prior unchanged same-run J63 must complete. No app/provider routines or real data.
"""
import os,re
from pathlib import Path
import control as j59
import stock
import j61_control as old
import j61_shape as shape
import j61_catalog as catalog
import j62_control as j62
import j62_policy as policy
import j62_rte_evolution as evolution
import j63_control as j63
import j63_meta as previous
import j64_meta as meta
import j64_ext as ext
ORDINALS=(156,157)
check=old.check
NEW_POLICY=("public","runtime_settings","Service manages runtime settings")
JOB_POLICY=j63.JOB_POLICY
def labels(completed):
    common=("sterile","catalog","stock","bucket","routine151","shape155","absence152","extensions","shape147","policy","columns","invariant","keyset")+tuple(k for k,_ in previous.protected_groups(155))+("identity155",)
    return common+tuple(k for k,_ in ext.groups(completed))+("extension_snapshot",)+tuple(k for k,_ in meta.groups(completed))+("target_snapshot","settings_identity")
def trace_plan():
    rows=["J64:155:package_before"]+["J64:155:base:"+v for v in labels(155)]+["J64:155:base_verified"]
    for i in ORDINALS:
        rows+=["J64:%d:package_pre"%i]+["J64:%d:pre:"%i+v for v in labels(i-1)]+["J64:%d:%s"%(i,v)for v in ("pre_equal","source_possible","source_ack")]
        rows+=["J64:%d:post:"%i+v for v in labels(i)]+["J64:%d:%s"%(i,v)for v in ("catalog_delta","policy_delta","extension_delta","target_delta","identity_delta","post_verified","commit_possible","commit_ack","package_post")]
        rows+=["J64:%d:readback:"%i+v for v in labels(i)]+["J64:%d:fresh_verified"%i]
    return tuple(rows+["J64:157:done"])
TRACE=frozenset(trace_plan())|frozenset("J64:package_"+category+"_hold"for category in ext.PACKAGE_HOLDS)
TRACE=TRACE|frozenset("J64:hook_"+v+"_hold" for v in ext.HOOK_HOLDS)
TARGET_TRANSPORT_CATEGORIES=('startup_nonzero','startup_exit127','read_eof','frame_invalid','deadline','pipe_closed')
TARGET_TRANSPORT_HOLDS=tuple("transport_"+phase+"_"+v for phase in ("write","read") for v in TARGET_TRANSPORT_CATEGORIES)
TARGET_HOLDS=meta.TARGET_HOLDS+TARGET_TRANSPORT_HOLDS
TRACE=TRACE|frozenset("J64:target_"+v+"_hold" for v in TARGET_HOLDS)
TRACE=TRACE|frozenset("J64:extension_"+v+"_hold" for cats in ext.EXTENSION_HOLD_GROUPS.values() for v in cats)
def note(label):
    check(label in TRACE)
    b=(label+"\n").encode("ascii");check(os.write(3,b)==len(b))
def marker(s,i,label):
    check(i in ORDINALS and label in ("source","commit"))
    b=("J64:%d:%s"%(i,label)).encode("ascii")
    s.write(b"SELECT '"+b+b"';\n");check(s.line(len(b)+1)==b+b"\n")
def sterile(s,completed,readonly):
    if completed in (155,156):return j63.sterile_after(s,readonly)
    check(completed==157)
    # Exact prior J63 sterile query, sole additional table runtime_settings.
    names=old.EXPECTED_NAMES+("public.ai_consent_receipts","public.background_jobs","public.push_delivery_receipts","public.runtime_settings")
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
def capture_after(s,root,completed,readonly,inv,emit):
    check(completed in (155,156,157) and (inv is not None or completed==155))
    s.write(old.SCOPE)
    emit("sterile");sterile(s,completed,readonly)
    emit("catalog");frames=catalog.frames()
    check(type(frames)is tuple and 1<=len(frames)<=32)
    lines=[]
    for sql,cap in frames:
        check(type(sql)is bytes and type(cap)is int and 1<=cap<=1048576)
        s.write(sql);lines.append(s.line(cap))
    snap=catalog.parse(tuple(lines));check(snap is not None)
    emit("stock");s.write(stock.QUERY);stock_line=s.line(71)
    check(re.fullmatch(rb'stock:[0-9a-f]{64}\n',stock_line)is not None)
    emit("bucket");s.write(old.BUCKET_SQL);bucket=s.line(72)
    check(re.fullmatch(rb'BUCKET:[0-9a-f]{64}\n',bucket)is not None)
    invariant=(stock_line,bucket)
    if inv is not None:check(invariant==inv[0])
    emit("routine151");old.scalar(s,old.batch.routine_check_sql(root,151).encode())
    emit("shape155");old.scalar(s,j63.shape_after(155))
    emit("absence152");old.scalar(s,j62.ABSENCE)
    emit("extensions");s.write(j62.EXTENSIONS);extension_hash=s.line(69)
    check(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",extension_hash)is not None)
    emit("shape147");old.scalar(s,shape.check_sql(147).encode())
    s.write(old.RESTORE)
    emit("policy");oid,policies=policy.read(s)
    emit("columns");s.write(old.SCOPE);s.write(evolution.COL_SQL);cols=evolution.parse_catalog(s.line(evolution.COL_CAP));s.write(old.RESTORE)
    # Only extHash may intentionally differ from the actual J63 baseline;
    # full exact extension-object delta independently proved below at156.
    emit("invariant")
    if inv is not None:check((invariant,oid,cols)==(inv[0],inv[2],inv[3]))
    if inv is not None and completed==155:check(extension_hash==inv[1])
    emit("keyset");check({("policy",)+k for k in policies if k[0]=="public"}=={k for k in snap if k[:2]==("policy","public")})
    s.write(old.SCOPE)
    for label,items in previous.protected_groups(155):
        emit(label);old.scalar(s,previous.bool_sql(items))
    emit("identity155");s.write(previous.ID_SQL);identity=previous.parse_id(s.line(previous.ID_CAP),155)
    s.write(old.RESTORE)
    return ((snap,policies),identity),(invariant,extension_hash,oid,cols)
def settings_identity(s,completed):
    s.write(b"SELECT coalesce(to_regclass('public.runtime_settings')::oid::text,'ABSENT');\n")
    raw=s.line(16)
    if completed<157:check(raw==b"ABSENT\n");return None
    check(re.fullmatch(rb"[1-9][0-9]{0,9}\n",raw)is not None)
    oid=int(raw);check(previous.oid(oid));return oid
def hook_scalar(s,sql):
    s.write(sql);raw=s.line(8)
    if raw==b"t\n":return
    if raw==b"f\n":
        s.write(ext.hook_diag_sql());d=s.line(16)
        matches=[v for v in ext.HOOK_HOLDS if d==(v+"\n").encode("ascii")]
        if len(matches)==1:note("J64:hook_"+matches[0]+"_hold")
    check(False)
def extension_scalar(s,label,sql):
    s.write(sql);raw=s.line(8)
    if raw==b"t\n":return
    if raw==b"f\n":
        s.write(ext.extension_diag_sql(label));d=s.line(32)
        matches=[v for v in ext.EXTENSION_HOLD_GROUPS[label] if d==(v+"\n").encode("ascii")]
        if len(matches)==1:note("J64:extension_"+matches[0]+"_hold")
    check(False)
def target_snapshot(s,completed):
    try:s.write(meta.TARGET_SQL)
    except j59.TransportFault as exc:
        if exc.category in TARGET_TRANSPORT_CATEGORIES:note("J64:target_transport_write_"+exc.category+"_hold")
        raise
    try:raw=s.line(meta.TARGET_CAP)
    except j59.TransportFault as exc:
        if exc.category in TARGET_TRANSPORT_CATEGORIES:note("J64:target_transport_read_"+exc.category+"_hold")
        raise
    try:return meta.parse_targets(raw,completed)
    except meta.TargetHold as exc:
        if exc.category in meta.TARGET_HOLDS:note("J64:target_"+exc.category+"_hold")
        raise
def capture(s,root,completed,readonly,inv,emit):
    data,newinv=capture_after(s,root,completed,readonly,inv,emit)
    s.write(old.SCOPE)
    for label,items in ext.groups(completed):
        emit(label);sql=previous.bool_sql(items)
        if label=="extension_hooks":hook_scalar(s,sql)
        elif label in ext.EXTENSION_HOLD_GROUPS:extension_scalar(s,label,sql)
        else:old.scalar(s,sql)
    emit("extension_snapshot");s.write(ext.SNAP_SQL);es=ext.parse_snap(s.line(ext.CAP),completed)
    for label,items in meta.groups(completed):
        emit(label);old.scalar(s,previous.bool_sql(items))
    emit("target_snapshot");targets=target_snapshot(s,completed)
    emit("settings_identity");sid=settings_identity(s,completed)
    s.write(old.RESTORE)
    return (data,es,targets,sid),newinv
def policy_delta(i,b,a,sid):
    check(type(i)is int and i in ORDINALS)
    if i==156:check(b==a and sid is None);return True
    check(set(a)-set(b)=={NEW_POLICY} and set(b)<=set(a) and all(b[k]==a[k]for k in b))
    j=b[JOB_POLICY];r=a[NEW_POLICY]
    check(len(j)==len(r)==9 and r[1]==sid and r[2:]==j[2:] and r[2]=="*"and r[3]is True and r[5:7]==("true","true")and r[0]not in {x[0]for x in b.values()})
    return True
def sequence(root,sources,connect,probe):
    check(type(sources)is dict and set(sources)==set(ORDINALS))
    check(meta.admit(156,sources[156])==sources[156])
    check(type(sources[157])is bytes and (len(sources[157]),meta.D(sources[157]))==meta.DERIVATIVE)
    note("J64:155:package_before");package=probe()
    def fresh(completed,inv,label):
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
            result,newinv=capture(s,root,completed,True,inv,lambda step:note(label+step))
            s.write(b"ROLLBACK;\n");s.finish()
        return result,newinv
    current,inv=fresh(155,None,"J64:155:base:");note("J64:155:base_verified")
    for i in ORDINALS:
        p="J64:%d:"%i
        note(p+"package_pre");check(probe()==package)
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
            before,got=capture(s,root,i-1,False,inv,lambda step:note(p+"pre:"+step))
            note(p+"pre_equal");check(got==inv and before==current)
            note(p+"source_possible");s.write(sources[i]);marker(s,i,"source");note(p+"source_ack")
            after,a_inv=capture(s,root,i,False,inv,lambda step:note(p+"post:"+step))
            ((b,bid),be,bt,bs)=before;((a,aid),ae,at,ass)=after
            note(p+"catalog_delta");check(meta.delta(i,b[0],a[0])is True)
            note(p+"policy_delta");check(policy_delta(i,b[1],a[1],ass)is True)
            note(p+"extension_delta")
            if i==156:check(ext.delta(be,ae)is True and inv[1]!=a_inv[1])
            else:check(be==ae and inv==a_inv)
            note(p+"target_delta");check(meta.target_delta(bt,at)is True)
            note(p+"identity_delta");check(bid==aid and (bs is None and (ass is None if i==156 else previous.oid(ass)))and(ass is None or ass not in (aid.jobs,aid.suspensions,aid.receipts)))
            check(probe()==package)
            note(p+"post_verified");note(p+"commit_possible")
            s.write(b"COMMIT;\n");marker(s,i,"commit");note(p+"commit_ack");s.finish()
        note(p+"package_post");check(probe()==package)
        readback,got=fresh(i,a_inv,p+"readback:")
        check(readback==after and got==a_inv);current=readback;inv=a_inv
        note(p+"fresh_verified")
    note("J64:157:done");return ORDINALS
def run(root,cid,work):
    root=Path(root).resolve(strict=True)
    def probe():
        try:return ext.package(cid,work)
        except ext.PackageHold as e:
            note("J64:package_"+e.category+"_hold")
            raise
    try:return sequence(root,{i:meta.read_source(root,i)for i in ORDINALS},lambda:j59.Session(cid,work),probe)
    except Exception:raise old.HOLD("J64 not verified; dispose without retry")from None
