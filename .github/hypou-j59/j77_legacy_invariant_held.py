"""HELD J77: unchanged physical evidence from the actual, fully revalidated J76 baseline.
Collects bounded row counts + irreversible metadata checksums only, never
credentials, user data, raw rows or installable SQL. New PRIVATE objects, the
three deliberately changing fields and procedure/trigger identities get fully
typed separate checks in required sibling adapters, never direct exemptions.
Do not invoke capture in a live environment, or substitute it for the complete
per-ordinal process. run() unconditionally refuses.
"""
import dataclasses,hashlib,json,re
import j61_control as old
import j61_catalog as catalog
import j62_policy as policy
import j62_rte_evolution as evo
import j63_meta as prior
import j75_capture as prev
import j75_inherited as inc
import j64_ext as ext
import stock
ck=prior.ck
STAGES=tuple(range(188,200))
# Stable original 3 namespaces. #189 private schema, all its relations and types
# are separately derived from source and verified with exact identities/empty
# rows/ACLs. Never embed an identifier or arbitrary SQL from input.
CORE="""WITH ns(id,n) AS (
 SELECT oid,nspname::text FROM pg_catalog.pg_namespace WHERE nspname IN ('public','auth','storage')
), rr AS (SELECT c.oid AS id,n.n,c.relname::text AS t FROM pg_catalog.pg_class c JOIN ns n ON n.id=c.relnamespace),
tt AS (SELECT t.oid AS id FROM pg_catalog.pg_type t JOIN ns n ON n.id=t.typnamespace)
"""
GROUPS=(
 ("attributes","SELECT to_jsonb(a) FROM pg_catalog.pg_attribute a JOIN rr ON rr.id=a.attrelid"),
 ("attribute_defaults","SELECT to_jsonb(a) FROM pg_catalog.pg_attrdef a JOIN rr ON rr.id=a.adrelid"),
 ("classes","SELECT CASE WHEN rr.n='public' AND rr.t='public_profiles' THEN to_jsonb(c)-'reloptions' WHEN rr.n='public' AND rr.t='profile_directory' THEN to_jsonb(c)-'relacl' ELSE to_jsonb(c) END FROM pg_catalog.pg_class c JOIN rr ON rr.id=c.oid"),
 ("constraints","SELECT to_jsonb(c) FROM pg_catalog.pg_constraint c WHERE c.connamespace IN (SELECT id FROM ns) OR c.conrelid IN (SELECT id FROM rr) OR c.contypid IN (SELECT id FROM tt)"),
 ("indexes","SELECT to_jsonb(i) FROM pg_catalog.pg_index i JOIN rr ON rr.id=i.indrelid"),
 ("types","SELECT to_jsonb(t) FROM pg_catalog.pg_type t JOIN tt ON tt.id=t.oid"),
 ("enum_labels","SELECT to_jsonb(e) FROM pg_catalog.pg_enum e JOIN tt ON tt.id=e.enumtypid"),
 ("ranges","SELECT to_jsonb(g) FROM pg_catalog.pg_range g JOIN tt ON tt.id=g.rngtypid"),
 ("sequences","SELECT to_jsonb(s) FROM pg_catalog.pg_sequence s JOIN rr ON rr.id=s.seqrelid"),
 ("rewrites","SELECT CASE WHEN rr.n='public' AND rr.t='public_profiles' AND r.rulename='_RETURN' THEN to_jsonb(r)-'ev_action' ELSE to_jsonb(r) END FROM pg_catalog.pg_rewrite r JOIN rr ON rr.id=r.ev_class"),
 ("policies","SELECT CASE WHEN rr.n='public' AND rr.t='items' AND p.polname='Anyone can view active items' THEN to_jsonb(p)-'oid'-'polqual' ELSE to_jsonb(p) END FROM pg_catalog.pg_policy p JOIN rr ON rr.id=p.polrelid"),
 ("inheritance","SELECT to_jsonb(i) FROM pg_catalog.pg_inherits i WHERE i.inhrelid IN (SELECT id FROM rr) OR i.inhparent IN (SELECT id FROM rr)"),
 ("partitions","SELECT to_jsonb(p) FROM pg_catalog.pg_partitioned_table p JOIN rr ON rr.id=p.partrelid"),
 ("namespaces","SELECT to_jsonb(n) FROM pg_catalog.pg_namespace n WHERE n.nspname<>'private'"),
 ("default_acls","SELECT to_jsonb(a) FROM pg_catalog.pg_default_acl a"),
 ("role_memberships","SELECT to_jsonb(m) FROM pg_catalog.pg_auth_members m"),
 # Public, noncredential privilege/identity fields only; never read pg_authid or
 # rolpassword. Session/global settings and ciphertext/secrets are not queried.
 ("roles","SELECT jsonb_build_array(oid,rolname,rolsuper,rolinherit,rolcreaterole,rolcreatedb,rolcanlogin,rolreplication,rolconnlimit,rolbypassrls) FROM pg_catalog.pg_roles"),
 ("extensions","SELECT to_jsonb(e) FROM pg_catalog.pg_extension e"),
 ("event_triggers","SELECT to_jsonb(e) FROM pg_catalog.pg_event_trigger e"),
 ("publications","SELECT to_jsonb(p) FROM pg_catalog.pg_publication p"),
 ("publication_relations","SELECT to_jsonb(p) FROM pg_catalog.pg_publication_rel p"),
 ("publication_schemas","SELECT to_jsonb(p) FROM pg_catalog.pg_publication_namespace p"),
)
KEYS=tuple(sorted(k for k,_ in GROUPS));ck(len(KEYS)==len(set(KEYS))==22)
# Sorting stable digest-per-row: duplicate rows remain distinct multiplicities;
# group names hardcoded; count and SHA of entire group retained, incl empty.
def statement():
    def arm(k,q):
        return ("SELECT '"+k+"'::text AS k,count(*)::bigint AS n,"
          "encode(sha256(convert_to(COALESCE(string_agg(v.hash,'' ORDER BY v.hash COLLATE \"C\"),''),'UTF8')),'hex') AS h FROM "
          "(SELECT encode(sha256(convert_to(x.val::text,'UTF8')),'hex') AS hash FROM ("+q+") AS x(val)) AS v")
    out=CORE+" SELECT json_agg(json_build_array(k,n,h) ORDER BY k COLLATE \"C\")::text FROM ("+" UNION ALL ".join(arm(k,q)for k,q in GROUPS)+") AS total;\n"
    return out.encode()
SQL=statement()
CAP=8192
def parse(frame):
    ck(type(frame)is bytes and 0<len(frame)<CAP and frame.endswith(b'\n')and frame.count(b'\n')==1)
    rows=json.loads(frame);ck(type(rows)is list and len(rows)==len(KEYS))
    out=[]
    for r,k in zip(rows,KEYS):
        ck(type(r)is list and len(r)==3 and r[0]==k and type(r[1])is int and 0<=r[1]<=100000 and prior.digest(r[2]))
        ck((r[2]==hashlib.sha256(b"").hexdigest()) is (r[1]==0))
        if k in("attributes","classes","constraints","extensions","indexes","namespaces","policies","rewrites","roles","types"):ck(r[1]>0)
        out.append((k,r[1],r[2]))
    return tuple(out)
@dataclasses.dataclass(frozen=True)
class Receipt:
    stage:int
    physical:tuple
    catalog:dict
    policies:dict
    directory:prev.Directory
    columns:object
    identity:tuple
    stock:bytes
    bucket:bytes
    extensions:bytes
    ext_snap:object
def labels(stage):
    ck(type(stage)is int and stage in STAGES)
    return ("j77_legacy_sterile","j77_legacy_no_worker_ext","j77_legacy_catalog","j77_legacy_physical",
            "j77_legacy_directory","j77_legacy_policies","j77_legacy_columns","j77_legacy_stock",
            "j77_legacy_bucket","j77_legacy_extensions","j77_legacy_extension_snapshot")
def capture(s,stage,readonly,emit):
    labels(stage);ck(type(readonly)is bool)
    s.write(old.SCOPE);emit("j77_legacy_sterile");inc.sterile187(s,readonly)
    emit("j77_legacy_no_worker_ext");old.scalar(s,inc.j62.ABSENCE)
    emit("j77_legacy_catalog");fs=catalog.frames();ck(type(fs)is tuple and len(fs)==1)
    q,limit=fs[0];ck(type(q)is bytes and type(limit)is int and 1<=limit<=1048576)
    s.write(q);ca=catalog.parse((s.line(limit),))
    emit("j77_legacy_physical");s.write(SQL);ph=parse(s.line(CAP))
    emit("j77_legacy_directory");s.write(prev.DIR_SQL);directory=prev.parse_dir(s.line(prev.DIR_CAP))
    s.write(old.RESTORE);emit("j77_legacy_policies");uid,pol=policy.read(s)
    ck({("policy",)+k for k in pol if k[0]=="public"or k[:2]==("storage","objects")}=={k for k in ca if k[:2]==("policy","public")or k[:3]==("policy","storage","objects")})
    s.write(old.SCOPE)
    emit("j77_legacy_columns");s.write(evo.COL_SQL);cols=evo.parse_catalog(s.line(evo.COL_CAP))
    emit("j77_legacy_stock");s.write(stock.QUERY);st=s.line(71);ck(re.fullmatch(rb"stock:[0-9a-f]{64}\n",st)is not None)
    emit("j77_legacy_bucket");s.write(old.BUCKET_SQL);bu=s.line(72);ck(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None)
    emit("j77_legacy_extensions");s.write(inc.j62.EXTENSIONS);ex=s.line(69);ck(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ex)is not None)
    emit("j77_legacy_extension_snapshot");s.write(ext.SNAP_SQL);es=ext.parse_snap(s.line(ext.CAP),157)
    s.write(old.RESTORE);return Receipt(stage,ph,ca,pol,directory,cols,uid,st,bu,ex,es)
def unchanged(b,a):
    ck(type(b)is Receipt and type(a)is Receipt and b.stage in STAGES and a.stage==b.stage+1 and
       b.physical==a.physical and b.columns==a.columns and b.identity==a.identity and b.stock==a.stock and
       b.bucket==a.bucket and b.extensions==a.extensions and b.ext_snap==a.ext_snap)
    # Deliberately NOT a complete pass: ca,pol,directory are NOT compared by
    # this function. Caller must prove prior absolute #188, exact typed stages,
    # pg_depend/shdepend, per-ordinal changes and actual fresh comparisons.
    return True
def run(*args,**kwargs):
    raise old.HOLD("J77 held; complete verified raw188 and full independent review mandatory")
