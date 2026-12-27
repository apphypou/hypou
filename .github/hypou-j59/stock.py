"""Read-only stock metadata consistency guard; isolated source-pinned baseline required."""
import re
QUERY=b"WITH b AS (\n  SELECT c.* FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace\n  WHERE n.nspname='storage' AND c.relname='buckets' AND c.relkind='r'\n), attrs AS (\n  SELECT a.*,d.oid AS default_oid,pg_get_expr(d.adbin,d.adrelid,false) AS expr\n  FROM b JOIN pg_attribute a ON a.attrelid=b.oid AND a.attnum>0\n  LEFT JOIN pg_attrdef d ON d.adrelid=a.attrelid AND d.adnum=a.attnum\n), expected(pos,n,t,nn,expr) AS (VALUES\n (1,'id','text',true,NULL::text),(2,'name','text',true,NULL),(3,'owner','uuid',false,NULL),\n (4,'created_at','timestamp with time zone',false,'now()'),(5,'updated_at','timestamp with time zone',false,'now()'),\n (6,'public','boolean',false,'false'),(7,'avif_autodetection','boolean',false,'false'),\n (8,'file_size_limit','bigint',false,NULL),(9,'allowed_mime_types','text[]',false,NULL),(10,'owner_id','text',false,NULL),\n (11,'type','storage.buckettype',true,'''STANDARD''::storage.buckettype'),\n (12,'versioning_status','text',true,'''DISABLED''::text'),(13,'lifecycle_configuration','jsonb',false,NULL),\n (14,'lifecycle_configuration_generation','uuid',false,NULL)\n), tr AS (\n SELECT t.* FROM b JOIN pg_trigger t ON t.tgrelid=b.oid\n), deps_procs AS (\n SELECT p.* FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace\n WHERE n.nspname='storage' OR p.oid IN (SELECT tgfoid FROM tr)\n), cons AS (\n SELECT c.* FROM pg_constraint c JOIN b ON b.oid=c.conrelid OR b.oid=c.confrelid\n), ix AS (\n SELECT i.* FROM pg_index i JOIN b ON b.oid=i.indrelid\n), rules AS (\n SELECT r.* FROM pg_rewrite r JOIN b ON b.oid=r.ev_class\n), roots(cl,id) AS (\n SELECT 'pg_class'::regclass,b.oid FROM b\n UNION SELECT 'pg_attrdef'::regclass,default_oid FROM attrs WHERE default_oid IS NOT NULL\n UNION SELECT 'pg_trigger'::regclass,oid FROM tr\n UNION SELECT 'pg_constraint'::regclass,oid FROM cons\n UNION SELECT 'pg_class'::regclass,indexrelid FROM ix\n UNION SELECT 'pg_proc'::regclass,oid FROM deps_procs\n UNION SELECT 'pg_rewrite'::regclass,oid FROM rules\n), deps AS (\n SELECT d.* FROM pg_depend d WHERE EXISTS(SELECT 1 FROM roots r WHERE r.cl=d.classid AND r.id=d.objid)\n), inventory AS (\n SELECT jsonb_build_array(\n    -- same disposable cluster only, OID identities intentionally retained\n    (SELECT jsonb_agg(jsonb_build_array(oid,relname,relnamespace,reltype,reloftype,relowner,relam,relpersistence,relkind,relnatts,relchecks,relhasrules,relhastriggers,relrowsecurity,relforcerowsecurity,relreplident,relispartition,relacl,reloptions) ORDER BY oid) FROM b),\n    (SELECT jsonb_agg(to_jsonb(a) ORDER BY attnum) FROM attrs a),\n    (SELECT jsonb_agg(to_jsonb(t) ORDER BY oid) FROM tr t),\n    (SELECT jsonb_agg(to_jsonb(p) ORDER BY oid) FROM deps_procs p),\n    (SELECT jsonb_agg(to_jsonb(c) ORDER BY oid) FROM cons c),\n    (SELECT jsonb_agg(to_jsonb(i) ORDER BY indexrelid) FROM ix i),\n    (SELECT jsonb_agg(to_jsonb(r) ORDER BY oid) FROM rules r),\n    (SELECT jsonb_agg(to_jsonb(d) ORDER BY classid,objid,objsubid,refclassid,refobjid,refobjsubid,deptype) FROM deps d)\n ) AS doc\n), gate AS (\n SELECT\n    (SELECT count(*)=1 FROM b)\n    AND (SELECT count(*)=14 FROM attrs)\n    AND NOT EXISTS(SELECT 1 FROM expected e LEFT JOIN attrs a ON a.attnum=e.pos\n                   WHERE a.attnum IS NULL OR a.attisdropped OR a.attname::text<>e.n OR format_type(a.atttypid,a.atttypmod)<>e.t\n                      OR a.attnotnull<>e.nn OR a.attidentity<>'' OR a.attgenerated<>''\n                      OR a.expr IS DISTINCT FROM e.expr)\n    AND EXISTS(SELECT 1 FROM cons c,b WHERE c.conrelid=b.oid AND c.contype='p' AND c.conkey=ARRAY[1]::smallint[] AND c.convalidated)\n    AND EXISTS(SELECT 1 FROM ix i,b WHERE i.indrelid=b.oid AND i.indisunique AND i.indisvalid AND i.indisready\n               AND i.indnkeyatts=1 AND i.indkey[0]=2 AND i.indpred IS NULL AND i.indexprs IS NULL)\n    -- Source anchors 0037 and 0068 are before-row INSERT guards, 0079 adds after-row INSERT handling.\n    -- The inventory verifies the complete actual trigger set AND bound routine definitions.\n    AND EXISTS(SELECT 1 FROM tr WHERE NOT tgisinternal AND tgenabled='O' AND (tgtype::int & 7)=7)\n    AND EXISTS(SELECT 1 FROM tr WHERE NOT tgisinternal AND tgenabled='O' AND (tgtype::int & 7)=5 AND (tgtype::int & 64)=0)\n    AND NOT EXISTS(SELECT 1 FROM rules)\n    AND NOT EXISTS(SELECT 1 FROM tr t LEFT JOIN deps_procs p ON p.oid=t.tgfoid WHERE p.oid IS NULL)\n    AND current_database()='postgres' AND session_user='postgres' AND current_user='postgres'\n    AND inet_client_addr() IS NULL AND current_schemas(false)=ARRAY['pg_catalog']::name[]\n    AND current_setting('server_version_num')='170012' AND current_setting('TimeZone')='UTC'\n    AS ok\n)\nSELECT CASE WHEN gate.ok THEN 'stock:'||encode(sha256(convert_to(inventory.doc::text,'UTF8')),'hex') ELSE 'HOLD' END FROM gate CROSS JOIN inventory;\n"
PHASES=('base135','pre136','post136','verify136','pre137','post137','verify137')
_reference=None
_index=0
_failed=False
def _parse(line):
    if type(line) is not bytes or re.fullmatch(b'stock:[0-9a-f]{64}\n',line) is None:raise ValueError('stock_frame')
    return line
def seed(line):
    global _reference,_failed
    if _failed or _reference is not None or _index!=0:
        _failed=True; raise ValueError('stock_seed')
    try:_reference=_parse(line)
    except Exception:
        _failed=True; raise
    return True
def frames(phase):
    if _failed or _reference is None or _index>=len(PHASES) or phase!=PHASES[_index]:
        raise ValueError('stock_phase')
    return ((QUERY,71),)
def accept(phase,lines):
    global _index,_failed
    try:
        frames(phase)
        if type(lines) is not tuple or len(lines)!=1 or _parse(lines[0])!=_reference:raise ValueError('stock_drift')
        _index+=1
        return True
    except Exception:
        _failed=True;raise
