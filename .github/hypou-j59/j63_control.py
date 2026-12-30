"""J63 source-bound sterile schema only: #154 derivative then exact #155.
No invocation of app routines, worker, client flow, provider or network activation.
The preceding unchanged full J62 source/omission verification runs first.
"""
import os,re,stat
from pathlib import Path
import control as j59
import stock
import j61_control as old
import j61_catalog as catalog
import j61_shape as shape
import j62_control as previous
import j62_policy as policy
import j62_rte_evolution as evolution
import j63_meta as meta

ORDINALS=(154,155)
check=old.check
NEW_POLICY=("public","push_delivery_receipts","Service manages push receipts")
JOB_POLICY=("public","background_jobs","Service manages background jobs")
def capture_labels(completed):
    # Fixed, data-free diagnostics. Existing 153 capture unchanged.
    common=("prior_capture",) if completed==153 else ("sterile","catalog","stock","bucket","routine151","shape151","absence152","extensions","shape147","policies","columns","invariant","keyset")
    return common+tuple(label for label,_ in meta.protected_groups(completed))+("identity",)
def trace_plan():
    rows=["J63:153:base:"+x for x in capture_labels(153)]+["J63:153:base_verified"]
    for i in ORDINALS:
        rows += ["J63:%d:pre:"%i+x for x in capture_labels(i-1)]+["J63:%d:%s"%(i,x)for x in ("pre_equal","source_possible","source_ack")]
        rows += ["J63:%d:post:"%i+x for x in capture_labels(i)]+["J63:%d:%s"%(i,x)for x in ("delta","policy_delta","identity_delta","post_verified","commit_possible","commit_ack")]
        rows += ["J63:%d:readback:"%i+x for x in capture_labels(i)]+["J63:%d:fresh_verified"%i]
    return tuple(rows+["J63:155:done"])
TRACE=frozenset(trace_plan())
def note(label):
    check(label in TRACE)
    b=(label+"\n").encode("ascii");check(os.write(3,b)==len(b))
def read_source(root,i):
    check(type(i)is int and i in meta.PINS)
    p,n,_,_=meta.PINS[i];f=root/p
    check(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode) and f.stat().st_nlink==1 and f.stat().st_size==n)
    raw=f.read_bytes();check(meta.verify_original(i,raw) is True)
    return raw
def admitted(root):
    # Never retain original154 in the source map; no other SQL can be sent.
    return {154:meta.admit154(read_source(root,154)),155:meta.admit155(read_source(root,155))}
def marker(s,i,label):
    check(i in ORDINALS and label in ("source","commit"))
    b=("J63:%d:%s"%(i,label)).encode("ascii")
    s.write(b"SELECT '"+b+b"';\n");check(s.line(len(b)+1)==b+b"\n")

def sterile_after(s,readonly):
    # Exact old.sterile checks, sole extra allowed public table is new receipts.
    names=old.EXPECTED_NAMES+("public.ai_consent_receipts","public.background_jobs","public.push_delivery_receipts")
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
def shape_after(completed):
    check(completed in ORDINALS)
    # Preserve every old #151 condition except the source-exact enlarged
    # kind constraint. No global mutation or changed historical helper.
    prior=shape.check_in("background_jobs","background_jobs_kind_check","kind",("moderation","wishlist"))
    values=("moderation","wishlist","push")+(("account_deletion",)if completed==155 else ())
    replacement=shape.check_in("background_jobs","background_jobs_kind_check","kind",values)
    sql=shape.check_sql(151);check(sql.count(prior)==1)
    return sql.replace(prior,replacement).encode()
def capture_after(s,root,completed,readonly,inv,emit):
    check(completed in ORDINALS and inv is not None)
    # Preserve old.capture and previous.capture protocol, with only exact
    # extra table and expanded kind check at the new phases.
    s.write(old.SCOPE)
    emit("sterile");sterile_after(s,readonly)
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
    invariant=(stock_line,bucket);check(invariant==inv[0])
    emit("routine151");old.scalar(s,old.batch.routine_check_sql(root,151).encode())
    emit("shape151");old.scalar(s,shape_after(completed))
    emit("absence152");old.scalar(s,previous.ABSENCE)
    emit("extensions");s.write(previous.EXTENSIONS);ext=s.line(69)
    check(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ext)is not None)
    emit("shape147");old.scalar(s,shape.check_sql(147).encode())
    s.write(old.RESTORE)
    emit("policies");oid,policies=policy.read(s)
    emit("columns");s.write(old.SCOPE);s.write(evolution.COL_SQL);cols=evolution.parse_catalog(s.line(evolution.COL_CAP));s.write(old.RESTORE)
    emit("invariant");check((invariant,ext,oid,cols)==inv)
    emit("keyset");check({("policy",)+k for k in policies if k[0]=="public"}=={k for k in snap if k[:2]==("policy","public")})
    return (snap,policies),inv
def capture(s,root,completed,readonly,inv,emit):
    if completed==153:
        emit("prior_capture")
        data,newinv=previous.capture(s,root,readonly,inv)
    else:data,newinv=capture_after(s,root,completed,readonly,inv,emit)
    s.write(old.SCOPE)
    for label,items in meta.protected_groups(completed):
        emit(label);old.scalar(s,meta.bool_sql(items))
    emit("identity");s.write(meta.ID_SQL);identity=meta.parse_id(s.line(meta.ID_CAP),completed)
    s.write(old.RESTORE)
    return (data,identity),newinv
def policy_delta(i,before,after,identity):
    check(type(i)is int and i in ORDINALS)
    if i==155:check(before==after);return True
    check(set(after)-set(before)=={NEW_POLICY}and set(before)<=set(after)and all(before[k]==after[k]for k in before))
    j=before[JOB_POLICY];r=after[NEW_POLICY]
    # Exact existing service-only TRUE/TRUE policy is independently shape and
    # effective-ACL proved; new single policy must match its role/command/
    # permissive/deparse/AST fields byte-for-byte modulo existing J62 offsets.
    check(len(j)==len(r)==9 and j[1]==identity.jobs and r[1]==identity.receipts and r[2:]==j[2:])
    check(r[2]=="*" and r[3]is True and r[5:7]==("true","true") and r[0]!=j[0] and r[0] not in {x[0]for x in before.values()})
    return True
def sequence(root,sources,connect):
    # Independent re-admission of exact permitted stream at the only writer.
    # Original154 cannot satisfy this gate, and #152/#156+ are absent.
    check(type(sources)is dict and set(sources)==set(ORDINALS))
    check(type(sources[154])is bytes and (len(sources[154]),meta.D(sources[154]))==meta.DERIVATIVE154)
    check(meta.admit155(sources[155])==sources[155])
    def fresh(completed,inv,label):
        with connect() as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
            result,newinv=capture(s,root,completed,True,inv,lambda step:note(label+step))
            s.write(b"ROLLBACK;\n");s.finish()
        return result,newinv
    current,inv=fresh(153,None,"J63:153:base:")
    note("J63:153:base_verified")
    for i in ORDINALS:
        p="J63:%d:"%i
        with connect() as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
            before,got=capture(s,root,i-1,False,inv,lambda step:note(p+"pre:"+step))
            note(p+"pre_equal");check(got==inv and before==current)
            note(p+"source_possible");s.write(sources[i]);marker(s,i,"source");note(p+"source_ack")
            after,got=capture(s,root,i,False,inv,lambda step:note(p+"post:"+step))
            check(got==inv)
            b,bid=before;a,aid=after
            note(p+"delta");check(meta.check_delta(i,b[0],a[0])is True)
            note(p+"policy_delta");check(policy_delta(i,b[1],a[1],aid)is True)
            note(p+"identity_delta");check(meta.check_ids(i,bid,aid)is True)
            note(p+"post_verified")
            note(p+"commit_possible");s.write(b"COMMIT;\n");marker(s,i,"commit");note(p+"commit_ack");s.finish()
        readback,got=fresh(i,inv,p+"readback:")
        check(got==inv and readback==after and meta.fresh_same(aid,readback[1])is True)
        current=readback;note(p+"fresh_verified")
    note("J63:155:done");return ORDINALS
def run(root,cid,work):
    root=Path(root).resolve(strict=True)
    try:return sequence(root,admitted(root),lambda:j59.Session(cid,work))
    except Exception:raise old.HOLD("J63 not verified; dispose without retry")from None
