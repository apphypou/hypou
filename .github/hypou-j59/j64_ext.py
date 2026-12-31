"""Source-bound local pg_trgm 1.6 pre/post metadata gates for J64.
No package installation/fetch, app routine calls, providers, or SQL execution in this module.
"""
import subprocess,re,json,hashlib
import control as j59
import j63_meta as prior
ck=prior.ck
FILES=[["pg_trgm.control",192,"17c2745da2a706e1443ee363ab7424ced871a9a652e86bf55d25d139f43ee27b"],["pg_trgm--1.0--1.1.sql",536,"a85cff55497081250bef3bb3b7fc8d8beb3b9bab64675501f79f923d7bd0a06c"],["pg_trgm--1.1--1.2.sql",2192,"0ed40419dc9b01417ce058aba210c615bf1ff04daba44e4d23085983a4565f7f"],["pg_trgm--1.2--1.3.sql",3498,"29caec4ef2830920c74c2594c11e0255c3a17102c59d244d9aacb3b1add541ea"],["pg_trgm--1.3.sql",7942,"2d90a742f644ca794f3819bbefac60bddb53fd9e253bfbc68d6ad3b6d1cf45c4"],["pg_trgm--1.3--1.4.sql",2045,"98763d59a6e221dd1bfc43e941024e4ed363fc05c9ce4514bc93554dfd8a8ed5"],["pg_trgm--1.4--1.5.sql",858,"e5de4624f7dcc3954b4c8d84136f9cc6dfc9942545b091180ca18da41f234d18"],["pg_trgm--1.5--1.6.sql",418,"76d02b6ac7c6a5c2eed44d8fa48c8a104b7af98da594969b19e5bdafbb706bb8"]]
FUNCTIONS=[["set_limit","float4","float4","set_limit",True,"v","u"],["show_limit","","float4","show_limit",True,"s","s"],["show_trgm","text","_text","show_trgm",True,"i","s"],["similarity","text,text","float4","similarity",True,"i","s"],["similarity_op","text,text","bool","similarity_op",True,"s","s"],["word_similarity","text,text","float4","word_similarity",True,"i","s"],["word_similarity_op","text,text","bool","word_similarity_op",True,"s","s"],["word_similarity_commutator_op","text,text","bool","word_similarity_commutator_op",True,"s","s"],["similarity_dist","text,text","float4","similarity_dist",True,"i","s"],["word_similarity_dist_op","text,text","float4","word_similarity_dist_op",True,"i","s"],["word_similarity_dist_commutator_op","text,text","float4","word_similarity_dist_commutator_op",True,"i","s"],["gtrgm_in","cstring","extensions.gtrgm","gtrgm_in",True,"i","s"],["gtrgm_out","extensions.gtrgm","cstring","gtrgm_out",True,"i","s"],["gtrgm_consistent","internal,text,smallint,oid,internal","bool","gtrgm_consistent",True,"i","s"],["gtrgm_distance","internal,text,smallint,oid,internal","float8","gtrgm_distance",True,"i","s"],["gtrgm_compress","internal","internal","gtrgm_compress",True,"i","s"],["gtrgm_decompress","internal","internal","gtrgm_decompress",True,"i","s"],["gtrgm_penalty","internal,internal,internal","internal","gtrgm_penalty",True,"i","s"],["gtrgm_picksplit","internal,internal","internal","gtrgm_picksplit",True,"i","s"],["gtrgm_union","internal,internal","extensions.gtrgm","gtrgm_union",True,"i","s"],["gtrgm_same","extensions.gtrgm,extensions.gtrgm,internal","internal","gtrgm_same",True,"i","s"],["gin_extract_value_trgm","text,internal","internal","gin_extract_value_trgm",True,"i","s"],["gin_extract_query_trgm","text,internal,int2,internal,internal,internal,internal","internal","gin_extract_query_trgm",True,"i","s"],["gin_trgm_consistent","internal,int2,text,int4,internal,internal,internal,internal","bool","gin_trgm_consistent",True,"i","s"],["gin_trgm_triconsistent","internal,int2,text,int4,internal,internal,internal","\"char\"","gin_trgm_triconsistent",True,"i","s"],["strict_word_similarity","text,text","float4","strict_word_similarity",True,"i","s"],["strict_word_similarity_op","text,text","bool","strict_word_similarity_op",True,"s","s"],["strict_word_similarity_commutator_op","text,text","bool","strict_word_similarity_commutator_op",True,"s","s"],["strict_word_similarity_dist_op","text,text","float4","strict_word_similarity_dist_op",True,"i","s"],["strict_word_similarity_dist_commutator_op","text,text","float4","strict_word_similarity_dist_commutator_op",True,"i","s"],["gtrgm_options","internal","void","gtrgm_options",False,"i","s"]]
L=prior.literal
def fq(name,args):return "extensions."+name+"("+args+")"
def ref(sig,kind="procedure"):return L(sig)+"::pg_catalog.reg"+kind+"::oid"
PACKAGE_STAGES=("config_alias","config_canonical","server_wrapped","bundle","wrapper_shape","server_argv0","version","share","lib","file_entries","file_contents","module","complete")
PACKAGE_HOLDS=frozenset(PACKAGE_STAGES+("transport","receipt"))
class PackageHold(ValueError):
    def __init__(self,category):
        ck(category in PACKAGE_HOLDS);self.category=category
        super().__init__("J64 package HOLD")
def package_stage(raw):
    # Only an exact finite ordered prefix of private marker lines is admitted.
    if type(raw)is not bytes or not raw or len(raw)>512 or not raw.endswith(b"\n"):return "transport"
    try:labels=tuple(raw[:-1].decode("ascii").split("\n"))
    except UnicodeError:return "transport"
    return labels[-1] if labels and labels==PACKAGE_STAGES[:len(labels)] else "transport"
PACKAGE_SCRIPT=r"""set -eu
export LC_ALL=C
# Only fixed marker words on inherited stderr. Suppress raw tool/shell errors.
exec 3>&2
exec 2>/dev/null
mark(){ printf '%s\n' "$1" >&3; }
valid_path(){
  case "$1" in /nix/store/*|/usr/lib/postgresql/*|/usr/share/postgresql/*) ;; *) return 1;; esac
  case "$1" in *[!A-Za-z0-9_./+:-]*) return 1;; esac
  test -e "$1"
}
canon(){
  case "$1" in /*) ;; *) return 1;; esac
  test -e "$1" || return 1
  local p
  p=$(realpath "$1") || return 1
  valid_path "$p" || return 1
  printf '%s\n' "$p"
}
mark config_alias
cfg_alias=$(command -v pg_config)
launch=$(command -v postgres)
test "$cfg_alias" = /nix/var/nix/profiles/default/bin/pg_config
test "$launch" = /nix/var/nix/profiles/default/bin/postgres
test -e "$cfg_alias";test -e "$launch"
test "${cfg_alias%/*}" = "${launch%/*}"
mark config_canonical
cfg=$(canon "$cfg_alias");valid_path "$cfg";test -f "$cfg";test -x "$cfg"
wrapper=$(canon "$launch");valid_path "$wrapper";test -f "$wrapper";test -x "$wrapper"
test "${cfg##*/}" = pg_config
test "${wrapper##*/}" = postgres
test "${cfg%/*}" = "${wrapper%/*}"
mark server_wrapped
# Pinned Nix buildEnv wraps the copied postgres executable exactly once.
# /proc/1/exe is the hidden ELF, not the launch shell wrapper.
server=$(canon /proc/1/exe);valid_path "$server";test -f "$server";test -x "$server"
test "$server" = "${cfg%/*}/.postgres-wrapped"
test ! -L "$server"
mark bundle
bundle=${cfg%/bin/pg_config}
case "$bundle" in /nix/store/*-postgresql-and-plugins-17.12) ;; *) exit 2;; esac
relative=${bundle#/nix/store/}
case "$relative" in */*) exit 2;; esac
test "$cfg" = "$bundle/bin/pg_config"
test "$wrapper" = "$bundle/bin/postgres"
test "$server" = "$bundle/bin/.postgres-wrapped"
mark wrapper_shape
# Exact generated make-shell-wrapper script: --inherit-argv0 and one
# --set NIX_PGLIBDIR. Never source or execute the wrapper during the probe.
size=$(stat -c %s "$wrapper");test "$size" -gt 0;test "$size" -le 2048
test "$(wc -l < "$wrapper")" -eq 3
first=$(sed -n '1p' "$wrapper")
case "$first" in '#! /nix/store/'*'/bin/bash -e') ;; *) exit 2;; esac
interpreter=${first#\#! };interpreter=${interpreter% -e}
valid_path "$interpreter";test -f "$interpreter";test -x "$interpreter"
test "$(sed -n '2p' "$wrapper")" = "export NIX_PGLIBDIR='$bundle/lib'"
test "$(sed -n '3p' "$wrapper")" = "exec -a \"\$0\" \"$server\"  \"\$@\" "
mark server_argv0
# Read only the first NUL-delimited field, never /proc/1/environ.
# This binds the inherited argv0 to the same profile alias used for pg_config.
IFS= read -r -d '' argv0 < /proc/1/cmdline
test "$argv0" = "$launch"
mark version
test "$("$cfg" --version)" = 'PostgreSQL 17.12'
mark share
# Nix PG17 preserves argv0 symlink path for installation paths.
# Query pg_config through the same launch-alias directory, not the canonical
# executable path, because it reproduces the server's sharedir resolution.
share=$("$cfg_alias" --sharedir)
share=$(canon "$share/extension")
valid_path "$share";test -d "$share"
mark lib
# The official Nix patch resolves $libdir via NIX_PGLIBDIR. Supply the exact
# wrapper-bound value for this read-only pg_config invocation only.
lib=$(NIX_PGLIBDIR="$bundle/lib" "$cfg_alias" --pkglibdir)
lib=$(canon "$lib")
valid_path "$lib";test -d "$lib"
test "$lib" = "$(canon "$bundle/lib")"
mark file_entries
set -- "$share"/pg_trgm*
test "$#" = 8
mark file_contents
for f in "$@"; do
  name=${f##*/}
  case "$name" in pg_trgm.control|pg_trgm--1.0--1.1.sql|pg_trgm--1.1--1.2.sql|pg_trgm--1.2--1.3.sql|pg_trgm--1.3.sql|pg_trgm--1.3--1.4.sql|pg_trgm--1.4--1.5.sql|pg_trgm--1.5--1.6.sql) ;; *) exit 2;; esac
  f=$(canon "$f");valid_path "$f";test -f "$f";test ! -L "$f"
  size=$(stat -c %s "$f");test "$size" -gt 0;test "$size" -le 65536
  hash=$(sha256sum "$f");hash=${hash%% *}
  printf '%s %s %s\n' "$name" "$size" "$hash"
done
mark module
f=$(canon "$lib/pg_trgm.so");valid_path "$f";test -f "$f";test ! -L "$f"
size=$(stat -c %s "$f");test "$size" -gt 0;test "$size" -le 67108864
hash=$(sha256sum "$f");hash=${hash%% *}
printf 'MODULE %s %s\n' "$size" "$hash"
mark complete
"""
def package_parse(raw):
    ck(type(raw)is bytes and 0<len(raw)<2048 and raw.endswith(b"\n"))
    lines=raw.decode("ascii").splitlines();ck(len(lines)==9)
    seen={}
    for line in lines:
        fields=line.split(" ");ck(len(fields)==3)
        name,n,d=fields;ck(name not in seen and re.fullmatch("[1-9][0-9]{0,7}",n)is not None and re.fullmatch("[0-9a-f]{64}",d)is not None)
        seen[name]=(int(n),d)
    mod=seen.pop("MODULE");ck(0<mod[0]<=67108864 and seen=={f:(n,h)for f,n,h in FILES})
    return mod
def package_result(code,markers,stdout):
    stage=package_stage(markers)
    if type(code)is not int or code!=0:raise PackageHold(stage)
    if stage!="complete":raise PackageHold("transport")
    try:return package_parse(stdout)
    except (ValueError,KeyError,TypeError,UnicodeError):raise PackageHold("receipt")from None

def package(cid,work):
    # Only the already owned container, exact pinned-image read-only rootfs
    # verified by outer shell; no network/install, raw outputs stay private.
    ck(type(cid)is str and re.fullmatch("[a-f0-9]{64}",cid)is not None)
    try:
        p=subprocess.run(["docker","--host","unix:///var/run/docker.sock","exec","-i",cid,"/bin/bash","-s"],
           input=PACKAGE_SCRIPT.encode(),env=j59.hostenv(work),stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=20,check=False)
    except (OSError,subprocess.TimeoutExpired):raise PackageHold("transport")from None
    return package_result(p.returncode,p.stderr,p.stdout)

BOOT="10::oid"
HOOKS=(
 ("issue_pg_cron_access","grant_pg_cron_access","ddl_command_end",("CREATE EXTENSION",),"bde8304564677aea0a51947d07855c8a847eec145c5133954789ea46c57903f5",False),
 ("issue_pg_graphql_access","grant_pg_graphql_access","ddl_command_end",("CREATE EXTENSION",),"03de03bb70da1d448f7a674215d1b63a924dc7115db657dae34b1aa8977e030e",True),
 ("issue_pg_net_access","grant_pg_net_access","ddl_command_end",("CREATE EXTENSION","ALTER EXTENSION"),"78f09eea9bb60001e9b7c415d8f5c372779c23571ddfe7b02dc1e1f216f4d62e",False),
 ("issue_graphql_placeholder","set_graphql_placeholder","sql_drop",("DROP EXTENSION",),"80e0c97f0a475697c1b517e0d27887bfa0c2baf138229735a58a345d2168505b",True),
)
def acl(owner,grant):
    return ("p.proacl IS NOT NULL AND (SELECT array_agg((CASE WHEN a.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee)::text END)||':'||a.is_grantable::text ORDER BY (CASE WHEN a.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee)::text END) COLLATE \"C\") FROM aclexplode(p.proacl) a)=ARRAY[" + ("'PUBLIC:false','postgres:true','supabase_admin:false'" if grant else "'PUBLIC:false','dashboard_user:false','supabase_admin:true'") + "]::text[] AND NOT EXISTS(SELECT 1 FROM aclexplode(p.proacl) a WHERE a.grantor<>"+owner+" OR a.privilege_type<>'EXECUTE')")
def hook_sql():
    # Exact all active stock event triggers (two unfiltered local NOTIFY,
    # three guarded extension hooks; placeholder DROP EXTENSION only).
    # Source pinned generated schema-17.sql and prior J63 pgrst validation.
    extras=[]
    for evt,fn,kind,tags,h,grant in HOOKS:
        extras.append("(e.evtname="+L(evt)+" AND p.proname="+L(fn)+" AND e.evtevent="+L(kind)+
         " AND e.evttags=ARRAY["+",".join(map(L,tags))+"]::text[] AND p.proowner="+BOOT+" AND e.evtowner="+BOOT+
         " AND e.evtenabled='O' AND n.nspname='extensions' AND l.lanname='plpgsql' AND p.prokind='f' AND p.pronargs=0 AND p.pronargdefaults=0"+
         " AND p.prorettype='pg_catalog.event_trigger'::regtype AND NOT p.proretset AND NOT p.prosecdef AND NOT p.proleakproof AND NOT p.proisstrict"+
         " AND p.provolatile='v' AND p.proparallel='u' AND p.proconfig=ARRAY['search_path=pg_catalog, pg_temp']::text[] AND "+
         "pg_catalog.encode(pg_catalog.sha256(pg_catalog.convert_to(p.prosrc,'UTF8')),'hex')="+L(h)+" AND "+acl(BOOT,grant)+")")
    known="("+prior.allowed_hook()+" OR "+" OR ".join(extras)+")"
    return ("(NOT EXISTS(SELECT 1 FROM pg_catalog.pg_event_trigger e JOIN pg_catalog.pg_proc p ON p.oid=e.evtfoid"+
      " JOIN pg_catalog.pg_namespace n ON n.oid=p.pronamespace JOIN pg_catalog.pg_language l ON l.oid=p.prolang"+
      " WHERE e.evtenabled IN ('O','A') AND "+known+" IS DISTINCT FROM true)"+
      " AND (SELECT count(*) FROM pg_catalog.pg_event_trigger WHERE evtenabled IN ('O','A'))=6)")
# Failure-only, single bounded scalar. Never admits a hook or changes a role.
HOOK_HOLDS=("directory","prior_pgrst","event","owner","routine","body","grantees","options","provenance","unclassified")
def hook_diag_sql():
    j=(" FROM pg_catalog.pg_event_trigger e JOIN pg_catalog.pg_proc p ON p.oid=e.evtfoid"
       " JOIN pg_catalog.pg_namespace n ON n.oid=p.pronamespace JOIN pg_catalog.pg_language l ON l.oid=p.prolang")
    active="e.evtenabled IN ('O','A')"
    names=sorted([k[0] for k in prior.HOOK_SOURCE]+[r[0] for r in HOOKS])
    def array(values):return "ARRAY["+",".join(map(L,values))+"]::text[]"
    def exists(name,predicate):
        return "EXISTS(SELECT 1"+j+" WHERE "+active+" AND e.evtname="+L(name)+" AND ("+predicate+") IS TRUE)"
    tests={"directory":"(SELECT array_agg(e.evtname::text ORDER BY e.evtname::text COLLATE \"C\") FROM pg_catalog.pg_event_trigger e WHERE "+active+")="+array(names),
           "prior_pgrst":" AND ".join(exists(name,prior.allowed_hook()) for name,event in prior.HOOK_SOURCE)}
    per={}
    who="(CASE WHEN a.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee)::text END)"
    for name,fn,event,tags,h,graphql in HOOKS:
        roles=("PUBLIC","postgres","supabase_admin") if graphql else ("PUBLIC","dashboard_user","supabase_admin")
        q={
          "event":"p.proname="+L(fn)+" AND e.evtevent="+L(event)+" AND e.evttags="+array(tags)+" AND e.evtenabled='O'",
          "owner":"p.proowner="+BOOT+" AND e.evtowner="+BOOT,
          "routine":"n.nspname='extensions' AND l.lanname='plpgsql' AND p.prokind='f' AND p.pronargs=0 AND p.pronargdefaults=0 AND p.prorettype='pg_catalog.event_trigger'::regtype AND NOT p.proretset AND NOT p.prosecdef AND NOT p.proleakproof AND NOT p.proisstrict AND p.provolatile='v' AND p.proparallel='u' AND p.proconfig=ARRAY['search_path=pg_catalog, pg_temp']::text[]",
          "body":"pg_catalog.encode(pg_catalog.sha256(pg_catalog.convert_to(p.prosrc,'UTF8')),'hex')="+L(h),
          "grantees":"p.proacl IS NOT NULL AND (SELECT array_agg("+who+" ORDER BY "+who+" COLLATE \"C\") FROM aclexplode(p.proacl) a)="+array(roles),
          "options":"(SELECT array_agg("+who+"||':'||a.is_grantable::text ORDER BY "+who+" COLLATE \"C\") FROM aclexplode(p.proacl) a)="+array(tuple(r+":"+str(r==("postgres" if graphql else "supabase_admin")).lower() for r in roles)),
          "provenance":"NOT EXISTS(SELECT 1 FROM aclexplode(p.proacl) a WHERE a.grantor<>"+BOOT+" OR a.privilege_type<>'EXECUTE')"}
        for k,v in q.items():per.setdefault(k,[]).append(exists(name,v))
    tests.update({k:" AND ".join(v) for k,v in per.items()})
    ck(set(tests)==set(HOOK_HOLDS[:-1]))
    return ("SELECT CASE "+" ".join("WHEN ("+tests[k]+") IS NOT TRUE THEN "+L(k) for k in HOOK_HOLDS[:-1])+" ELSE 'unclassified' END;\n").encode("ascii")
# The exact trusted extension is admitted only from stock absence. No
# already-installed alternate path, and no extension installation if missing.
OPS=(("%","similarity_op","%",True),("<%","word_similarity_op","%>",True),("%>","word_similarity_commutator_op","<%",True),
 ("<->","similarity_dist","<->",False),("<<->","word_similarity_dist_op","<->>",False),("<->>","word_similarity_dist_commutator_op","<<->",False),
 ("<<%","strict_word_similarity_op","%>>",True),("%>>","strict_word_similarity_commutator_op","<<%",True),
 ("<<<->","strict_word_similarity_dist_op","<->>>",False),("<->>>","strict_word_similarity_dist_commutator_op","<<<->",False))
FAMS=("gin","gist")
STOCK_PRIVILEGED_EXTENSIONS='address_standardizer, address_standardizer_data_us, amcheck, autoinc, bloom, btree_gin, btree_gist, citext, cube, dblink, dict_int, dict_xsyn, earthdistance, fuzzystrmatch, hstore, http, hypopg, index_advisor, insert_username, intarray, isn, ltree, moddatetime, pg_buffercache, pg_cron, pg_graphql, pg_hashids, pg_jsonschema, pg_net, pg_prewarm, pg_repack, pg_stat_monitor, pg_stat_statements, pg_tle, pg_trgm, pg_walinspect, pgaudit, pgcrypto, pgjwt, pgroonga, pgroonga_database, pgrouting, pgrowlocks, pgsodium, pgstattuple, pgtap, plcoffee, pljava, plls, plpgsql_check, plv8, postgis, postgis_raster, postgis_sfcgal, postgis_tiger_geocoder, postgis_topology, postgres_fdw, refint, rum, seg, sslinfo, supabase_vault, supautils, tablefunc, tcn, timescaledb, tsm_system_rows, tsm_system_time, unaccent, uuid-ossp, vector, wrappers'
SCHEMA_DIAG_HOLDS=("schema_role","schema_preload","schema_version","schema_registered","schema_superuser","schema_privileged_list","schema_membership","schema_overrides","schema_scripts","schema_other")
INSTALLED_DIAG_HOLDS=("installed_directory","installed_owner","installed_schema","installed_relocatable","installed_version","installed_config","installed_condition","installed_other")
EXTENSION_HOLD_GROUPS={"extension_schema":SCHEMA_DIAG_HOLDS,"extension_installed":INSTALLED_DIAG_HOLDS}
def delegation_checks():
    names=("supautils.privileged_extensions_superuser","supautils.privileged_extensions","supautils.privileged_role","supautils.extensions_parameter_overrides","supautils.extension_custom_scripts_path")
    return (
      ("schema_role","current_user='postgres' AND session_user='postgres' AND (SELECT NOT rolsuper FROM pg_roles WHERE rolname='postgres') IS TRUE AND EXISTS(SELECT 1 FROM pg_roles WHERE rolname='supabase_privileged_role')"),
      ("schema_preload","current_setting('session_preload_libraries')='supautils'"),
      ("schema_version","EXISTS(SELECT 1 FROM pg_settings WHERE name='supautils.version' AND setting='4.0.1' AND context='internal')"),
      ("schema_registered","(SELECT count(*) FROM pg_settings WHERE name IN ("+",".join(map(L,names))+") AND context='sighup')=5"),
      ("schema_superuser","current_setting('supautils.privileged_extensions_superuser',true)='supabase_admin'"),
      ("schema_privileged_list","current_setting('supautils.privileged_extensions',true)="+L(STOCK_PRIVILEGED_EXTENSIONS)),
      ("schema_membership","current_setting('supautils.privileged_role',true)='supabase_privileged_role' AND pg_has_role('postgres','supabase_privileged_role','USAGE') IS TRUE"),
      ("schema_overrides","current_setting('supautils.extensions_parameter_overrides',true)::jsonb="+L('{"pg_cron":{"schema":"pg_catalog"},"amcheck":{"schema":"pg_catalog"}}')+"::jsonb"),
      ("schema_scripts","current_setting('supautils.extension_custom_scripts_path',true)='/etc/postgresql-custom/extension-custom-scripts'"),
    )
def delegation_sql():
    return "("+" AND ".join("("+predicate+")"for _,predicate in delegation_checks())+")"
def installed_checks():
    tests=(("installed_owner","extowner="+BOOT),("installed_schema","extnamespace='extensions'::regnamespace"),("installed_relocatable","extrelocatable"),("installed_version","extversion='1.6'"),("installed_config","extconfig IS NULL"),("installed_condition","extcondition IS NULL"))
    return (("installed_directory","(SELECT count(*) FROM pg_extension WHERE extname='pg_trgm')=1"),)+tuple((k,"EXISTS(SELECT 1 FROM pg_extension WHERE extname='pg_trgm' AND "+v+")")for k,v in tests)
def extension_diag_sql(group):
    ck(group in EXTENSION_HOLD_GROUPS)
    pairs=delegation_checks() if group=="extension_schema" else installed_checks()
    labels=EXTENSION_HOLD_GROUPS[group]
    ck(tuple(k for k,_ in pairs)==labels[:-1])
    return ("SELECT CASE "+" ".join("WHEN ("+expr+") IS NOT TRUE THEN "+L(k) for k,expr in pairs)+" ELSE "+L(labels[-1])+" END;\n").encode("ascii")
def schema_gate():
    ns=L("extensions")+"::regnamespace::oid"
    # Prevent trusted extension installation into a client-writable schema.
    # Also reject other untrusted LOGIN/CREATE roles via client SET graph.
    return ("((SELECT oid=10 AND rolsuper FROM pg_roles WHERE rolname='supabase_admin') IS TRUE"+
      " AND EXISTS(SELECT 1 FROM pg_namespace WHERE oid="+ns+" AND nspowner IN ('postgres'::regrole,10::oid))"+
      " AND NOT EXISTS(SELECT 1 FROM (VALUES ('public'::name),('anon'::name),('authenticated'::name)) c(r)"+
      " WHERE has_schema_privilege(c.r,"+ns+",'CREATE') IS DISTINCT FROM false)"+
      " AND NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname IN ('anon','authenticated')"+
      " AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND has_schema_privilege(r.oid,"+ns+",'CREATE') IS DISTINCT FROM false)"+
      " AND NOT EXISTS(SELECT 1 FROM pg_extension WHERE extname IN ('pg_net','pg_cron','pg_graphql'))"+
      " AND EXISTS(SELECT 1 FROM pg_available_extensions WHERE name='pg_trgm' AND default_version='1.6')"+
      " AND EXISTS(SELECT 1 FROM pg_available_extension_versions WHERE name='pg_trgm' AND version='1.6' AND superuser AND trusted AND relocatable AND schema IS NULL AND requires IS NULL)"+" AND "+delegation_sql()+")")
def absent_sql():
    names=",".join(L(x[0])for x in FUNCTIONS)
    ops=",".join(L(x[0])for x in OPS)
    return ("(NOT EXISTS(SELECT 1 FROM pg_extension WHERE extname='pg_trgm')"+
      " AND NOT EXISTS(SELECT 1 FROM pg_proc WHERE pronamespace='extensions'::regnamespace AND proname IN ("+names+"))"+
      " AND NOT EXISTS(SELECT 1 FROM pg_operator WHERE oprnamespace='extensions'::regnamespace AND oprname IN ("+ops+"))"+
      " AND NOT EXISTS(SELECT 1 FROM pg_type WHERE typnamespace='extensions'::regnamespace AND typname IN ('gtrgm','_gtrgm'))"+
      " AND NOT EXISTS(SELECT 1 FROM pg_opclass WHERE opcnamespace='extensions'::regnamespace AND opcname IN ('gin_trgm_ops','gist_trgm_ops'))"+
      " AND NOT EXISTS(SELECT 1 FROM pg_opfamily WHERE opfnamespace='extensions'::regnamespace AND opfname IN ('gin_trgm_ops','gist_trgm_ops')))")
def fns_sql():
    checks=[]
    for name,args,result,symbol,strict,vol,par in FUNCTIONS:
        sig=fq(name,args)
        checks.append("EXISTS(SELECT 1 FROM pg_proc p JOIN pg_language l ON l.oid=p.prolang WHERE p.oid="+ref(sig)+
          " AND p.proowner="+BOOT+" AND p.pronamespace='extensions'::regnamespace AND l.lanname='c' AND p.prokind='f'"+
          " AND p.probin='$libdir/pg_trgm' AND p.prosrc="+L(symbol)+" AND p.prorettype="+ref(result,"type")+
          " AND p.pronargs="+str(0 if not args else len(args.split(",")))+" AND p.pronargdefaults=0 AND p.proargnames IS NULL AND p.proallargtypes IS NULL AND p.proargmodes IS NULL"+
          " AND NOT p.proretset AND NOT p.prosecdef AND NOT p.proleakproof AND p.proisstrict="+str(strict).lower()+
          " AND p.provolatile="+L(vol)+" AND p.proparallel="+L(par)+" AND p.provariadic=0 AND p.prosupport=0 AND p.procost=1 AND p.prorows=0 AND p.proconfig IS NULL"+
          " AND "+acl(BOOT,True)+")")
    return tuple(checks)
def opref(name,ns="extensions"):return ref(ns+"."+name+"(text,text)","operator")
def ops_sql():
    checks=[]
    for name,fn,comm,selectivity in OPS:
        rest=ref("pg_catalog.matchingsel(internal,oid,internal,integer)") if selectivity else "0::oid"
        join=ref("pg_catalog.matchingjoinsel(internal,oid,internal,smallint,internal)") if selectivity else "0::oid"
        checks.append("EXISTS(SELECT 1 FROM pg_operator o WHERE o.oid="+opref(name)+" AND o.oprowner="+BOOT+
          " AND o.oprnamespace='extensions'::regnamespace AND o.oprkind='b' AND NOT o.oprcanmerge AND NOT o.oprcanhash"+
          " AND o.oprleft='text'::regtype AND o.oprright='text'::regtype AND o.oprresult="+ref("bool"if selectivity else "float4","type")+
          " AND o.oprcode::oid="+ref(fq(fn,"text,text"))+" AND o.oprcom="+opref(comm)+" AND o.oprnegate=0 AND o.oprrest::oid="+rest+" AND o.oprjoin::oid="+join+")")
    return tuple(checks)
def fam(kind):
    ck(kind in FAMS)
    return "(SELECT f.oid FROM pg_opfamily f JOIN pg_am a ON a.oid=f.opfmethod WHERE f.opfnamespace='extensions'::regnamespace AND f.opfname="+L(kind+"_trgm_ops")+" AND a.amname="+L(kind)+")"
def cls(kind):
    ck(kind in FAMS)
    return "(SELECT c.oid FROM pg_opclass c JOIN pg_am a ON a.oid=c.opcmethod WHERE c.opcnamespace='extensions'::regnamespace AND c.opcname="+L(kind+"_trgm_ops")+" AND a.amname="+L(kind)+")"
def members_sql():
    pairs=[("pg_proc",ref(fq(n,a)))for n,a,*_ in FUNCTIONS]+[("pg_operator",opref(n))for n,*_ in OPS]+[("pg_type",ref("extensions."+n,"type"))for n in ("gtrgm","_gtrgm")]+[("pg_opfamily",fam(k))for k in FAMS]+[("pg_opclass",cls(k))for k in FAMS]
    ck(len(pairs)==47)
    expect="(VALUES "+",".join("("+L(k)+"::regclass::oid,"+v+")"for k,v in pairs)+")"
    actual="SELECT classid,objid FROM pg_depend WHERE refclassid='pg_extension'::regclass AND refobjid=(SELECT oid FROM pg_extension WHERE extname='pg_trgm') AND deptype='e' AND objsubid=0 AND refobjsubid=0"
    return ("((SELECT count(*) FROM ("+actual+") a)=47 AND NOT EXISTS(("+actual+") EXCEPT SELECT * FROM "+expect+" e(c,o)) AND NOT EXISTS(SELECT * FROM "+expect+" e(c,o) EXCEPT ("+actual+"))"+
      " AND NOT EXISTS(SELECT 1 FROM pg_depend WHERE refclassid='pg_extension'::regclass AND refobjid=(SELECT oid FROM pg_extension WHERE extname='pg_trgm') AND deptype='e' AND (objsubid<>0 OR refobjsubid<>0)))")
def type_sql():
    t=ref("extensions.gtrgm","type");a=ref("extensions._gtrgm","type")
    return ("EXISTS(SELECT 1 FROM pg_type p JOIN pg_type q ON q.oid=p.typarray WHERE p.oid="+t+" AND q.oid="+a+
      " AND p.typowner="+BOOT+" AND q.typowner="+BOOT+" AND p.typnamespace='extensions'::regnamespace AND q.typnamespace=p.typnamespace"+
      " AND p.typlen=-1 AND NOT p.typbyval AND p.typtype='b' AND p.typisdefined AND p.typalign='i' AND p.typstorage='p'"+
      " AND p.typinput::oid="+ref("extensions.gtrgm_in(cstring)")+" AND p.typoutput::oid="+ref("extensions.gtrgm_out(extensions.gtrgm)")+
      " AND p.typrelid=0 AND p.typelem=0 AND p.typbasetype=0 AND p.typcollation=0 AND p.typacl IS NULL AND q.typelem=p.oid AND q.typcategory='A' AND q.typacl IS NULL"+
      " AND EXISTS(SELECT 1 FROM pg_depend d WHERE d.classid='pg_type'::regclass AND d.objid=q.oid AND d.refclassid='pg_type'::regclass AND d.refobjid=p.oid AND d.deptype='i'))")
def family_sql():
    checks=[]
    for k in FAMS:
        f=fam(k);c=cls(k)
        checks+=["EXISTS(SELECT 1 FROM pg_opfamily WHERE oid="+f+" AND opfowner="+BOOT+")",
         "EXISTS(SELECT 1 FROM pg_opclass p JOIN pg_opfamily f ON f.oid=p.opcfamily WHERE p.oid="+c+" AND f.oid="+f+" AND p.opcowner="+BOOT+" AND p.opcmethod=f.opfmethod"+
          " AND p.opcintype='text'::regtype AND NOT p.opcdefault AND p.opckeytype="+ref("int4"if k=="gin"else"extensions.gtrgm","type")+")"]
        ops=[(1,"%","extensions",False),(3,"~~","pg_catalog",False),(4,"~~*","pg_catalog",False),(5,"~","pg_catalog",False),(6,"~*","pg_catalog",False),(7,"%>","extensions",False),(9,"%>>","extensions",False),(11,"=","pg_catalog",False)]
        if k=="gist":ops +=[(2,"<->","extensions",True),(8,"<->>","extensions",True),(10,"<->>>","extensions",True)]
        checks.append("(SELECT count(*) FROM pg_amop WHERE amopfamily="+f+")="+str(len(ops)))
        for no,name,ns,order in ops:
            sort="(SELECT f.oid FROM pg_opfamily f JOIN pg_am a ON a.oid=f.opfmethod WHERE f.opfnamespace='pg_catalog'::regnamespace AND f.opfname='float_ops' AND a.amname='btree')" if order else "0::oid"
            checks.append("EXISTS(SELECT 1 FROM pg_amop m JOIN pg_opfamily f ON f.oid=m.amopfamily WHERE f.oid="+f+" AND m.amoplefttype='text'::regtype AND m.amoprighttype='text'::regtype AND m.amopmethod=f.opfmethod AND m.amopstrategy="+str(no)+" AND m.amoppurpose="+L("o"if order else"s")+" AND m.amopopr="+opref(name,ns)+" AND m.amopsortfamily="+sort+")")
        support=[(1,"pg_catalog.btint4cmp(integer,integer)"),(2,"extensions.gin_extract_value_trgm(text,internal)"),(3,"extensions.gin_extract_query_trgm(text,internal,int2,internal,internal,internal,internal)"),(4,"extensions.gin_trgm_consistent(internal,int2,text,int4,internal,internal,internal,internal)"),(6,"extensions.gin_trgm_triconsistent(internal,int2,text,int4,internal,internal,internal)")] if k=="gin"else[(1,"extensions.gtrgm_consistent(internal,text,smallint,oid,internal)"),(2,"extensions.gtrgm_union(internal,internal)"),(3,"extensions.gtrgm_compress(internal)"),(4,"extensions.gtrgm_decompress(internal)"),(5,"extensions.gtrgm_penalty(internal,internal,internal)"),(6,"extensions.gtrgm_picksplit(internal,internal)"),(7,"extensions.gtrgm_same(extensions.gtrgm,extensions.gtrgm,internal)"),(8,"extensions.gtrgm_distance(internal,text,smallint,oid,internal)"),(10,"extensions.gtrgm_options(internal)")]
        checks.append("(SELECT count(*) FROM pg_amproc WHERE amprocfamily="+f+")="+str(len(support)))
        for no,sig in support:
            checks.append("EXISTS(SELECT 1 FROM pg_amproc WHERE amprocfamily="+f+" AND amproclefttype='text'::regtype AND amprocrighttype='text'::regtype AND amprocnum="+str(no)+" AND amproc::oid="+ref(sig)+")")
    return tuple(checks)
def installed_sql():
    return ("EXISTS(SELECT 1 FROM pg_extension WHERE extname='pg_trgm' AND extowner="+BOOT+" AND extnamespace='extensions'::regnamespace AND extrelocatable AND extversion='1.6' AND extconfig IS NULL AND extcondition IS NULL)")
def groups(completed):
    ck(completed in (155,156,157))
    g=[("extension_schema",(schema_gate(),)),("extension_hooks",(hook_sql(),))]
    if completed==155:return tuple(g+[("extension_absent",(absent_sql(),))])
    return tuple(g+[("extension_installed",(installed_sql(),)),("extension_members",(members_sql(),)),("extension_functions",fns_sql()),("extension_operators",ops_sql()),("extension_type",(type_sql(),)),("extension_families",family_sql())])

CAP=524288
# Stable same-run physical identities of every extension and namespace,
# extensions-schema objects and associated catalog/dependency/initial ACL
# metadata. Every old row remains unchanged, and only exact admitted new
# extension members/opfamily support can appear at #156.
SNAP_SQL=b"""WITH ns AS (SELECT 'extensions'::regnamespace::oid AS oid),
 ext AS (SELECT oid FROM pg_extension WHERE extname='pg_trgm'),
 f AS (SELECT p.oid FROM pg_opfamily p,ns WHERE p.opfnamespace=ns.oid),
 rows(k,c,o,v) AS (
 SELECT 'extension','pg_extension'::regclass::oid,e.oid,to_jsonb(e) FROM pg_extension e
 UNION ALL SELECT 'namespace','pg_namespace'::regclass::oid,n.oid,to_jsonb(n) FROM pg_namespace n
 UNION ALL SELECT 'procedure','pg_proc'::regclass::oid,p.oid,to_jsonb(p) FROM pg_proc p,ns WHERE pronamespace=ns.oid
 UNION ALL SELECT 'operator','pg_operator'::regclass::oid,p.oid,to_jsonb(p) FROM pg_operator p,ns WHERE oprnamespace=ns.oid
 UNION ALL SELECT 'type','pg_type'::regclass::oid,p.oid,to_jsonb(p) FROM pg_type p,ns WHERE typnamespace=ns.oid
 UNION ALL SELECT 'opclass','pg_opclass'::regclass::oid,p.oid,to_jsonb(p) FROM pg_opclass p,ns WHERE opcnamespace=ns.oid
 UNION ALL SELECT 'opfamily','pg_opfamily'::regclass::oid,p.oid,to_jsonb(p) FROM pg_opfamily p,ns WHERE opfnamespace=ns.oid
 UNION ALL SELECT 'amop','pg_amop'::regclass::oid,p.oid,to_jsonb(p) FROM pg_amop p JOIN f ON f.oid=p.amopfamily
 UNION ALL SELECT 'amproc','pg_amproc'::regclass::oid,p.oid,to_jsonb(p) FROM pg_amproc p JOIN f ON f.oid=p.amprocfamily
 UNION ALL SELECT 'relation','pg_class'::regclass::oid,p.oid,to_jsonb(p)-'relpages'-'reltuples'-'relallvisible'-'relallfrozen'-'relfrozenxid'-'relminmxid' FROM pg_class p,ns WHERE relnamespace=ns.oid
 UNION ALL SELECT 'default_acl','pg_default_acl'::regclass::oid,p.oid,to_jsonb(p) FROM pg_default_acl p
 ), enriched AS (
 SELECT k,c,o,encode(sha256(convert_to(jsonb_build_array(v,
   (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype) FROM pg_depend d WHERE d.classid=rows.c AND d.objid=rows.o),
   (SELECT jsonb_agg(to_jsonb(p) ORDER BY p.classoid,p.objoid,p.objsubid,p.privtype) FROM pg_init_privs p WHERE p.classoid=rows.c AND p.objoid=rows.o)
 )::text,'UTF8')),'hex') AS h,
 CASE WHEN k='extension' THEN EXISTS(SELECT 1 FROM ext WHERE ext.oid=rows.o)
  WHEN k='amop' THEN EXISTS(SELECT 1 FROM pg_amop m WHERE m.oid=rows.o AND m.amopfamily IN (SELECT d.objid FROM pg_depend d JOIN ext ON ext.oid=d.refobjid WHERE d.refclassid='pg_extension'::regclass AND d.classid='pg_opfamily'::regclass AND d.deptype='e'))
  WHEN k='amproc' THEN EXISTS(SELECT 1 FROM pg_amproc m WHERE m.oid=rows.o AND m.amprocfamily IN (SELECT d.objid FROM pg_depend d JOIN ext ON ext.oid=d.refobjid WHERE d.refclassid='pg_extension'::regclass AND d.classid='pg_opfamily'::regclass AND d.deptype='e'))
  ELSE EXISTS(SELECT 1 FROM pg_depend d JOIN ext ON ext.oid=d.refobjid WHERE d.refclassid='pg_extension'::regclass AND d.classid=rows.c AND d.objid=rows.o AND d.deptype='e') END AS admitted
 FROM rows
 ), output AS (
 SELECT json_agg(json_build_array(k,o::bigint,h,admitted) ORDER BY k COLLATE "C",o)::text AS body FROM enriched
 )
 SELECT CASE WHEN octet_length(body)<524287 THEN body ELSE 'HOLD' END FROM output;
"""
KINDS=frozenset(("extension","namespace","procedure","operator","type","opclass","opfamily","amop","amproc","relation","default_acl"))
COUNTS={"extension":1,"procedure":31,"operator":10,"type":2,"opclass":2,"opfamily":2,"amop":19,"amproc":14}
def parse_snap(raw,completed):
    ck(completed in (155,156,157) and type(raw)is bytes and 0<len(raw)<CAP and raw.endswith(b"\n") and raw.count(b"\n")==1)
    rows=json.loads(raw);ck(type(rows)is list and 1<=len(rows)<=4096)
    out={};counts={}
    for row in rows:
        ck(type(row)is list and len(row)==4 and row[0]in KINDS and prior.oid(row[1])and prior.digest(row[2])and type(row[3])is bool)
        k=tuple(row[:2]);ck(k not in out);out[k]=tuple(row[2:])
        if row[3]:counts[row[0]]=counts.get(row[0],0)+1
    ck(tuple(out)==tuple(sorted(out)))
    ck(counts==({}if completed==155 else COUNTS))
    return out
def delta(before,after):
    ck(set(before)<=set(after) and all(before[k]==after[k]for k in before))
    ck(not any(v[1]for v in before.values()))
    ck(set(after)-set(before)=={k for k,v in after.items()if v[1]})
    return True
