"""J61 exact-history schema-only controller. Run exclusively after verified isolated J60."""
import os,re
from pathlib import Path
import control as j59
import stock
import j61_batch as batch
import j61_shape as shape

ORDINALS=tuple(range(145,152))
HOLD=j59.Hold
check=j59.check
SCOPE=j59.SCOPE
RESTORE=j59.RESTORE
READONLY=j59.READONLY
BUCKET_SQL=(b"SELECT 'BUCKET:'||encode(sha256(convert_to("
    b"(SELECT jsonb_agg(to_jsonb(b) ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') "
    b"WHERE (SELECT count(*)=5 FROM storage.buckets);\n")
BEGIN=b'BEGIN ISOLATION LEVEL REPEATABLE READ;\n'
EXPECTED_NAMES=j59.EMPTY_NAMES+('public.profile_directory','public.wishlist_items','public.wishlist_item_matches')
def note(i,step):
    check(type(i) is int and 144<=i<=151 and step in ('base','pre','source_possible','source_ack','post','commit_possible','commit_ack','verify','done'))
    data=f'J61:{i}:{step}\n'.encode()
    check(os.write(3,data)==len(data))
def scalar(s,sql,want=b't\n'):
    s.write(sql)
    check(s.line(max(len(want),8))==want)
def named_marker(s,i,label):
    label=f'J61:{i}:{label}'.encode()
    s.write(b"SELECT '"+label+b"';\n")
    check(s.line(len(label)+1)==label+b'\n')
def sterile(s,completed,read_only):
    names=EXPECTED_NAMES+(('public.ai_consent_receipts',) if completed>=147 else ())+(('public.background_jobs',) if completed>=148 else ())
    table_names=sorted(n.split('.')[1] for n in names if n.startswith('public.'))
    conds=['NOT EXISTS(SELECT 1 FROM '+n+')' for n in names]
    conds.extend([
        "(SELECT array_agg(c.relname::text ORDER BY c.relname::text COLLATE \"C\") FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relkind IN ('r','p')) = ARRAY["+','.join("'"+n+"'" for n in table_names)+"]::text[]",
        "to_regclass('storage.prefixes') IS NULL",
        "current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['pg_catalog']::name[]",
        "current_setting('transaction_read_only')="+("'on'" if read_only else "'off'"),
        "current_setting('TimeZone')='UTC' and current_setting('DateStyle') like 'ISO,%' and current_setting('server_version_num')='170012'",
        j59.WORKER,
    ])
    scalar(s,("SELECT ("+' AND '.join(conds)+") IS TRUE;\n").encode())
    s.write(b"SELECT CASE WHEN to_regclass('vault.secrets') is null then 'ABSENT' else 'PRESENT' end;\n")
    vault=s.line(8);check(vault in (b'ABSENT\n',b'PRESENT\n'))
    if vault==b'PRESENT\n':scalar(s,b'SELECT NOT EXISTS(SELECT 1 FROM vault.secrets);\n')
def capture(s,completed,readonly,catalog,root,base_invariants=None):
    s.write(SCOPE)
    sterile(s,completed,readonly)
    frames=catalog.frames()
    check(type(frames) is tuple and 1<=len(frames)<=32)
    lines=[]
    for sql,cap in frames:
        check(type(sql) is bytes and type(cap) is int and 1<=cap<=1048576)
        s.write(sql);lines.append(s.line(cap))
    snap=catalog.parse(tuple(lines))
    check(snap is not None)
    s.write(stock.QUERY);stock_line=s.line(71)
    check(re.fullmatch(rb'stock:[0-9a-f]{64}\n',stock_line) is not None)
    s.write(BUCKET_SQL);bucket=s.line(72)
    check(re.fullmatch(rb'BUCKET:[0-9a-f]{64}\n',bucket) is not None)
    invariant=(stock_line,bucket)
    if base_invariants is not None:check(invariant==base_invariants)
    if completed>=145:
        # check source body not merely presence; other old bodies/metadata are in independent delta.
        scalar(s,batch.routine_check_sql(root,completed).encode())
        scalar(s,shape.check_sql(completed).encode())
    s.write(RESTORE)
    return snap,invariant
def sequence(root,sources,connect,catalog):
    def fresh(i,baseline=None):
        with connect() as s:
            scalar(s,b'SELECT true;\n')
            s.write(READONLY)
            data=capture(s,i,True,catalog,root,baseline)
            s.write(b'ROLLBACK;\n');s.finish()
        return data
    note(144,'base')
    current,invariant=fresh(144)
    check(catalog.check_base(current) is True)
    for i in ORDINALS:
        note(i,'pre')
        with connect() as s:
            scalar(s,b'SELECT true;\n')
            s.write(BEGIN)
            before,_=capture(s,i-1,False,catalog,root,invariant)
            check(before==current)
            note(i,'source_possible')
            s.write(sources[i])
            named_marker(s,i,'source')
            note(i,'source_ack')
            after,_=capture(s,i,False,catalog,root,invariant)
            check(catalog.check_delta(i,before,after) is True)
            note(i,'post')
            note(i,'commit_possible')
            s.write(b'COMMIT;\n')
            named_marker(s,i,'commit')
            note(i,'commit_ack')
            s.finish()
        readback,_=fresh(i,invariant)
        check(readback==after)
        current=readback
        note(i,'verify')
    note(151,'done')
    return ORDINALS
def run(root,cid,work,catalog):
    root=Path(root).resolve(strict=True)
    sources={i:batch.source(root,i) for i in ORDINALS}
    check(all(sql.endswith(b'\n') and len(sql)<1048576 for sql in sources.values()))
    try:return sequence(root,sources,lambda:j59.Session(cid,work),catalog)
    except Exception:raise HOLD('J61 not verified; dispose disposable without replay') from None
