BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
SET LOCAL search_path=pg_catalog;
SET LOCAL statement_timeout='12s';
SET LOCAL lock_timeout='2s';
SET LOCAL timezone='UTC';
WITH b AS (
  SELECT c.* FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
  WHERE n.nspname='storage' AND c.relname='buckets' AND c.relkind='r'
), attrs AS (
  SELECT a.*,d.oid AS default_oid,pg_get_expr(d.adbin,d.adrelid,false) AS expr
  FROM b JOIN pg_attribute a ON a.attrelid=b.oid AND a.attnum>0
  LEFT JOIN pg_attrdef d ON d.adrelid=a.attrelid AND d.adnum=a.attnum
), expected(pos,n,t,nn,expr) AS (VALUES
 (1,'id','text',true,NULL::text),(2,'name','text',true,NULL),(3,'owner','uuid',false,NULL),
 (4,'created_at','timestamp with time zone',false,'now()'),(5,'updated_at','timestamp with time zone',false,'now()'),
 (6,'public','boolean',false,'false'),(7,'avif_autodetection','boolean',false,'false'),
 (8,'file_size_limit','bigint',false,NULL),(9,'allowed_mime_types','text[]',false,NULL),(10,'owner_id','text',false,NULL),
 (11,'type','storage.buckettype',true,'''STANDARD''::storage.buckettype'),
 (12,'versioning_status','text',true,'''DISABLED''::text'),(13,'lifecycle_configuration','jsonb',false,NULL),
 (14,'lifecycle_configuration_generation','uuid',false,NULL)
), tr AS (
 SELECT t.* FROM b JOIN pg_trigger t ON t.tgrelid=b.oid
), deps_procs AS (
 SELECT p.* FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
 WHERE n.nspname='storage' OR p.oid IN (SELECT tgfoid FROM tr)
), cons AS (
 SELECT c.* FROM pg_constraint c JOIN b ON b.oid=c.conrelid OR b.oid=c.confrelid
), ix AS (
 SELECT i.* FROM pg_index i JOIN b ON b.oid=i.indrelid
), rules AS (
 SELECT r.* FROM pg_rewrite r JOIN b ON b.oid=r.ev_class
), roots(cl,id) AS (
 SELECT 'pg_class'::regclass,b.oid FROM b
 UNION SELECT 'pg_attrdef'::regclass,default_oid FROM attrs WHERE default_oid IS NOT NULL
 UNION SELECT 'pg_trigger'::regclass,oid FROM tr
 UNION SELECT 'pg_constraint'::regclass,oid FROM cons
 UNION SELECT 'pg_class'::regclass,indexrelid FROM ix
 UNION SELECT 'pg_proc'::regclass,oid FROM deps_procs
 UNION SELECT 'pg_rewrite'::regclass,oid FROM rules
), deps AS (
 SELECT d.* FROM pg_depend d WHERE EXISTS(SELECT 1 FROM roots r WHERE r.cl=d.classid AND r.id=d.objid)
), inventory AS (
 SELECT jsonb_build_array(
    -- same disposable cluster only, OID identities intentionally retained
    (SELECT jsonb_agg(jsonb_build_array(oid,relname,relnamespace,reltype,reloftype,relowner,relam,relpersistence,relkind,relnatts,relchecks,relhasrules,relhastriggers,relrowsecurity,relforcerowsecurity,relreplident,relispartition,relacl,reloptions) ORDER BY oid) FROM b),
    (SELECT jsonb_agg(to_jsonb(a) ORDER BY attnum) FROM attrs a),
    (SELECT jsonb_agg(to_jsonb(t) ORDER BY oid) FROM tr t),
    (SELECT jsonb_agg(to_jsonb(p) ORDER BY oid) FROM deps_procs p),
    (SELECT jsonb_agg(to_jsonb(c) ORDER BY oid) FROM cons c),
    (SELECT jsonb_agg(to_jsonb(i) ORDER BY indexrelid) FROM ix i),
    (SELECT jsonb_agg(to_jsonb(r) ORDER BY oid) FROM rules r),
    (SELECT jsonb_agg(to_jsonb(d) ORDER BY classid,objid,objsubid,refclassid,refobjid,refobjsubid,deptype) FROM deps d)
 ) AS doc
), gate AS (
 SELECT
    (SELECT count(*)=1 FROM b)
    AND (SELECT count(*)=14 FROM attrs)
    AND NOT EXISTS(SELECT 1 FROM expected e LEFT JOIN attrs a ON a.attnum=e.pos
                   WHERE a.attnum IS NULL OR a.attisdropped OR a.attname::text<>e.n OR format_type(a.atttypid,a.atttypmod)<>e.t
                      OR a.attnotnull<>e.nn OR a.attidentity<>'' OR a.attgenerated<>''
                      OR a.expr IS DISTINCT FROM e.expr)
    AND EXISTS(SELECT 1 FROM cons c,b WHERE c.conrelid=b.oid AND c.contype='p' AND c.conkey=ARRAY[1]::smallint[] AND c.convalidated)
    AND EXISTS(SELECT 1 FROM ix i,b WHERE i.indrelid=b.oid AND i.indisunique AND i.indisvalid AND i.indisready
               AND i.indnkeyatts=1 AND i.indkey[0]=2 AND i.indpred IS NULL AND i.indexprs IS NULL)
    -- Source anchors 0037 and 0068 are before-row INSERT guards, 0079 adds after-row INSERT handling.
    -- The inventory verifies the complete actual trigger set AND bound routine definitions.
    AND EXISTS(SELECT 1 FROM tr WHERE NOT tgisinternal AND tgenabled='O' AND (tgtype::int & 7)=7)
    AND EXISTS(SELECT 1 FROM tr WHERE NOT tgisinternal AND tgenabled='O' AND (tgtype::int & 7)=5 AND (tgtype::int & 64)=0)
    AND NOT EXISTS(SELECT 1 FROM rules)
    AND NOT EXISTS(SELECT 1 FROM tr t LEFT JOIN deps_procs p ON p.oid=t.tgfoid WHERE p.oid IS NULL)
    AND current_database()='postgres' AND session_user='postgres' AND current_user='postgres'
    AND inet_client_addr() IS NULL AND current_schemas(false)=ARRAY['pg_catalog']::name[]
    AND current_setting('server_version_num')='170012' AND current_setting('TimeZone')='UTC'
    AS ok
)
SELECT CASE WHEN gate.ok THEN 'stock:'||encode(sha256(convert_to(inventory.doc::text,'UTF8')),'hex') ELSE 'HOLD' END FROM gate CROSS JOIN inventory;
ROLLBACK;
