"""HELD source-only J61 #147 diagnostic. Reuse exact J61 controller and checkers.
No seed, app client, real account, external network, worker, migration #148+,
or #147 commit. Entry must be in the existing separately reviewed disposable
PG17 wrapper after J60 exact #144 verification. Failure always disposes DB.
"""
import os,re,stat
from pathlib import Path
import j61_control as old
import j61_batch as batch
import j61_shape as shape
import j61_catalog as catalog
import stock
import control as j59

ORDINALS=(145,146,147)
LABELS=frozenset(("scope","sterile_public_rows","sterile_auth_rows","sterile_storage_rows",
    "sterile_table_directory","sterile_identity","sterile_settings","sterile_workers","sterile_vault_presence",
    "sterile_vault_empty","sterile_full","catalog_frame","catalog_decode","stock","bucket",
    "routine","shape_rows","shape_full","restore","delta_add","delta_delete","delta_change","delta_full",
    "rollback","fresh146","complete")+tuple("shape_%02d"%i for i in range(9)))
OUTCOMES=frozenset(("enter","ok","value_hold","frame_invalid","closed","transport_unconfirmed",
    "startup_nonzero","startup_exit127","read_eof","deadline","pipe_closed"))
def check(x):old.check(x)
def emit(label,outcome):
    check(label in LABELS and outcome in OUTCOMES)
    data=f'J61D:{label}:{outcome}\n'.encode("ascii")
    check(os.write(4,data)==len(data))
def boundary(label,fn):
    emit(label,"enter")
    try:value=fn()
    except j59.TransportFault as e:
        emit(label,e.category if e.category in OUTCOMES else "transport_unconfirmed");raise
    except Exception:
        emit(label,"closed");raise
    emit(label,"ok");return value
def predicate(label,s,expr):
    # Only source-pinned predicates from old sterility/shape checks. Never print SQL,
    # raw psql output, row data, identifiers from observations, or provider credentials.
    emit(label,"enter")
    try:
        s.write(("SELECT ("+expr+") IS TRUE;\n").encode())
        reply=s.line(8)
    except j59.TransportFault as e:
        emit(label,e.category if e.category in OUTCOMES else "transport_unconfirmed");raise
    except Exception:
        emit(label,"closed");raise
    if reply==b't\n':emit(label,"ok");return
    emit(label,"value_hold" if reply==b'f\n' else "frame_invalid")
    raise old.HOLD("J61 #147 diagnostic predicate held")
def same(label,actual,expected):
    emit(label,"enter")
    if actual!=expected:
        emit(label,"value_hold");raise old.HOLD("J61 #147 diagnostic equality held")
    emit(label,"ok")
def sterile_breakdown(s):
    names=old.EXPECTED_NAMES+("public.ai_consent_receipts",)
    for kind in ("public","auth","storage"):
        p=["NOT EXISTS(SELECT 1 FROM "+n+")" for n in names if n.startswith(kind+".")]
        check(bool(p));predicate("sterile_"+kind+"_rows",s," AND ".join(p))
    table_names=sorted(n.split(".")[1] for n in names if n.startswith("public."))
    predicate("sterile_table_directory",s,
       "(SELECT array_agg(c.relname::text ORDER BY c.relname::text COLLATE \"C\") FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relkind IN ('r','p')) = ARRAY["+','.join("'"+n+"'" for n in table_names)+"]::text[] AND to_regclass('storage.prefixes') IS NULL")
    predicate("sterile_identity",s,"current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['pg_catalog']::name[]")
    predicate("sterile_settings",s,"current_setting('transaction_read_only')='off' and current_setting('TimeZone')='UTC' and current_setting('DateStyle') like 'ISO,%' and current_setting('server_version_num')='170012'")
    predicate("sterile_workers",s,j59.WORKER)
    def vault():
        s.write(b"SELECT CASE WHEN to_regclass('vault.secrets') is null then 'ABSENT' else 'PRESENT' end;\n")
        value=s.line(8);check(value in (b'ABSENT\n',b'PRESENT\n'));return value
    if boundary("sterile_vault_presence",vault)==b'PRESENT\n':
        predicate("sterile_vault_empty",s,"NOT EXISTS(SELECT 1 FROM vault.secrets)")
    # Original complete sterility gate retained, not replaced by smaller probes.
    boundary("sterile_full",lambda:old.sterile(s,147,False))
def capture147(s,root,invariant):
    boundary("scope",lambda:s.write(old.SCOPE))
    sterile_breakdown(s)
    def frame():
        frames=catalog.frames();check(type(frames) is tuple and 1<=len(frames)<=32)
        lines=[]
        for sql,cap in frames:
            check(type(sql) is bytes and type(cap) is int and 1<=cap<=1048576)
            s.write(sql);lines.append(s.line(cap))
        return tuple(lines)
    lines=boundary("catalog_frame",frame)
    snap=boundary("catalog_decode",lambda:catalog.parse(lines));check(snap is not None)
    def stock_gate():
        s.write(stock.QUERY);line=s.line(71)
        check(re.fullmatch(rb"stock:[0-9a-f]{64}\n",line) is not None and line==invariant[0])
    boundary("stock",stock_gate)
    def bucket_gate():
        s.write(old.BUCKET_SQL);line=s.line(72)
        check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",line) is not None and line==invariant[1])
    boundary("bucket",bucket_gate)
    boundary("routine",lambda:old.scalar(s,batch.routine_check_sql(root,147).encode()))
    # Exactly the existing 9 #147 shape expressions, no alternative or relaxation.
    checks=shape.ORDS[147];check(type(checks) is list and len(checks)==9)
    tables=["auth.users","public.user_roles","public.items","public.profiles","public.matches","public.match_items","public.notifications","public.messages","public.wishlist_items","public.wishlist_item_matches","storage.objects","public.ai_consent_receipts"]
    predicate("shape_rows",s," AND ".join(shape.no_rows(tables)))
    for i,q in enumerate(checks):predicate("shape_%02d"%i,s,q)
    boundary("shape_full",lambda:old.scalar(s,shape.check_sql(147).encode()))
    boundary("restore",lambda:s.write(old.RESTORE))
    return snap
def sequence(root,sources,connect):
    def fresh(i,invariant=None):
        with connect() as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
            data=old.capture(s,i,True,catalog,root,invariant)
            s.write(b"ROLLBACK;\n");s.finish()
        return data
    old.note(144,"base")
    current,invariant=fresh(144)
    check(catalog.check_base(current) is True)
    for i in (145,146):
        # Exactly the old verified sequence and full checks for prerequisites.
        old.note(i,"pre")
        with connect() as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
            before,_=old.capture(s,i-1,False,catalog,root,invariant);check(before==current)
            old.note(i,"source_possible");s.write(sources[i]);old.named_marker(s,i,"source");old.note(i,"source_ack")
            after,_=old.capture(s,i,False,catalog,root,invariant)
            check(catalog.check_delta(i,before,after) is True);old.note(i,"post")
            old.note(i,"commit_possible");s.write(b"COMMIT;\n");old.named_marker(s,i,"commit");old.note(i,"commit_ack");s.finish()
        readback,_=fresh(i,invariant);check(readback==after);current=readback;old.note(i,"verify")
    i=147
    old.note(i,"pre")
    with connect() as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
        before,_=old.capture(s,146,False,catalog,root,invariant);check(before==current)
        old.note(i,"source_possible");s.write(sources[i]);old.named_marker(s,i,"source");old.note(i,"source_ack")
        after=capture147(s,root,invariant)
        a=set(after);b=set(before)
        same("delta_add",a-b,catalog.A[i])
        same("delta_delete",b-a,catalog.D[i])
        same("delta_change",{k for k in a&b if after[k]!=before[k]},catalog.C[i])
        boundary("delta_full",lambda:check(catalog.check_delta(i,before,after) is True))
        old.note(i,"post")
        def rollback():
            s.write(b"ROLLBACK;\n");old.named_marker(s,i,"rollback");s.finish()
        boundary("rollback",rollback)
    def fresh146():
        got,_=fresh(146,invariant);check(got==current)
    boundary("fresh146",fresh146)
    emit("complete","ok")
    # Intentionally no J61 full-scope receipt, no commit #147, no #148–151.
    raise old.HOLD("diagnostic-only #147 rollback verified; dispose")
def run(root,cid,work):
    # FD4 belongs to the independently created private fixed diagnostic trace.
    st=os.fstat(4);check(stat.S_ISREG(st.st_mode) and st.st_uid==os.getuid() and st.st_nlink==1 and (st.st_mode&0o077)==0 and st.st_size==0)
    root=Path(root).resolve(strict=True)
    sources={i:batch.source(root,i) for i in ORDINALS}
    check(all(sql.endswith(b"\n") and len(sql)<1048576 for sql in sources.values()))
    try:sequence(root,sources,lambda:j59.Session(cid,work))
    except Exception:raise old.HOLD("J61 diagnostic not committed; dispose") from None
    raise old.HOLD("unexpected diagnostic completion")
