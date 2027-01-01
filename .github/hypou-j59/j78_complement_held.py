"""Held, metadata-only immutable complement for #200–201. This module has no database connector.
Even a passing frame is NOT a complete ordinal receipt; compare with the absolute #199
in-process baseline and the independently typed same-transaction J78 witnesses.
Only the three exact source-bound object identities below can be projected.
"""
import hashlib,json
from dataclasses import dataclass
from j61_control import HOLD
def ck(v):
 if v is not True:raise HOLD("J78 complement not verified")
# Never use role secrets, RLS/user rows, pg_stat_activity or config/session secrets.
HEAD="""WITH ns AS (SELECT oid FROM pg_catalog.pg_namespace WHERE nspname IN ('public','private','auth','storage')),
 r AS (SELECT oid FROM pg_catalog.pg_class WHERE relnamespace IN (SELECT oid FROM ns)),
 t AS (SELECT oid FROM pg_catalog.pg_type WHERE typnamespace IN (SELECT oid FROM ns)),
 z AS (SELECT 'public.messages'::regclass::oid m,to_regclass('public.messages_sender_request_idx')::oid ix,
 to_regprocedure('public.send_message(uuid,text,text,text)')::oid so,
 to_regprocedure('public.send_message(uuid,text,text,text,uuid)')::oid sn,
 'public.media_is_referenced(text,text)'::regprocedure::oid me),
 msgcol AS (SELECT attnum FROM pg_catalog.pg_attribute WHERE attrelid=(SELECT m FROM z) AND attname='request_id' AND NOT attisdropped)
"""
# 'IS DISTINCT FROM' handles NULL for OLD/NEW absent identities without
# hiding anything else. No name-based wildcard or broad procedure exclusions.
def targeted(classid,oid,sub):
 return ("(("+classid+"=1255 AND ("+oid+" IS NOT DISTINCT FROM z.so OR "+oid+" IS NOT DISTINCT FROM z.sn)) OR ("+classid+"=1259 AND ("+oid+" IS NOT DISTINCT FROM z.ix OR ("+oid+"=z.m AND "+sub+" IN (SELECT attnum FROM msgcol)))))")
BASE=(
 ("attribute","SELECT to_jsonb(a) FROM pg_catalog.pg_attribute a,z WHERE a.attrelid IN (SELECT oid FROM r) AND (a.attrelid IS DISTINCT FROM z.ix OR a.attnum NOT BETWEEN 1 AND 3) AND NOT(a.attrelid=z.m AND a.attnum IN(SELECT attnum FROM msgcol))"),
 ("class","SELECT CASE WHEN c.oid=z.m THEN to_jsonb(c)-'relnatts' ELSE to_jsonb(c) END FROM pg_catalog.pg_class c,z WHERE c.oid IN(SELECT oid FROM r) AND c.oid IS DISTINCT FROM z.ix"),
 ("function","SELECT CASE WHEN p.oid=z.me THEN to_jsonb(p)-'prosrc' ELSE to_jsonb(p) END FROM pg_catalog.pg_proc p,z WHERE p.pronamespace IN(SELECT oid FROM ns) AND p.oid IS DISTINCT FROM z.so AND p.oid IS DISTINCT FROM z.sn"),
 ("index","SELECT to_jsonb(i) FROM pg_catalog.pg_index i,z WHERE i.indrelid IN (SELECT oid FROM r) AND i.indexrelid IS DISTINCT FROM z.ix"),
 ("dependency","SELECT to_jsonb(d) FROM pg_catalog.pg_depend d,z WHERE NOT "+targeted("d.classid","d.objid","d.objsubid")+" AND NOT "+targeted("d.refclassid","d.refobjid","d.refobjsubid")),
 ("shared_dependency","SELECT to_jsonb(d) FROM pg_catalog.pg_shdepend d,z WHERE d.dbid=(SELECT oid FROM pg_catalog.pg_database WHERE datname=current_database()) AND NOT "+targeted("d.classid","d.objid","d.objsubid")),
 ("attribute_default","SELECT to_jsonb(a) FROM pg_catalog.pg_attrdef a WHERE a.adrelid IN(SELECT oid FROM r)"),
 ("constraint","SELECT to_jsonb(a) FROM pg_catalog.pg_constraint a WHERE a.connamespace IN(SELECT oid FROM ns) OR a.conrelid IN(SELECT oid FROM r) OR a.contypid IN(SELECT oid FROM t)"),
 ("type","SELECT to_jsonb(a) FROM pg_catalog.pg_type a WHERE a.oid IN(SELECT oid FROM t)"),
 ("enum","SELECT to_jsonb(a) FROM pg_catalog.pg_enum a WHERE a.enumtypid IN(SELECT oid FROM t)"),
 ("range","SELECT to_jsonb(a) FROM pg_catalog.pg_range a WHERE a.rngtypid IN(SELECT oid FROM t)"),
 ("sequence","SELECT to_jsonb(a) FROM pg_catalog.pg_sequence a WHERE a.seqrelid IN(SELECT oid FROM r)"),
 ("rewrite","SELECT to_jsonb(a) FROM pg_catalog.pg_rewrite a WHERE a.ev_class IN(SELECT oid FROM r)"),
 ("policy","SELECT to_jsonb(a) FROM pg_catalog.pg_policy a WHERE a.polrelid IN(SELECT oid FROM r)"),
 ("trigger","SELECT to_jsonb(a) FROM pg_catalog.pg_trigger a WHERE a.tgrelid IN(SELECT oid FROM r)"),
 ("inheritance","SELECT to_jsonb(a) FROM pg_catalog.pg_inherits a WHERE a.inhrelid IN(SELECT oid FROM r) OR a.inhparent IN(SELECT oid FROM r)"),
 ("partition","SELECT to_jsonb(a) FROM pg_catalog.pg_partitioned_table a WHERE a.partrelid IN(SELECT oid FROM r)"),
 ("namespace","SELECT to_jsonb(n) FROM pg_catalog.pg_namespace n"),
 ("default_acl","SELECT to_jsonb(a) FROM pg_catalog.pg_default_acl a"),
 ("role_members","SELECT to_jsonb(a) FROM pg_catalog.pg_auth_members a"),
 ("role_flags","SELECT jsonb_build_array(oid,rolname,rolsuper,rolinherit,rolcreaterole,rolcreatedb,rolcanlogin,rolreplication,rolconnlimit,rolbypassrls) FROM pg_catalog.pg_roles"),
 ("extension","SELECT to_jsonb(a) FROM pg_catalog.pg_extension a"),
 ("event_trigger","SELECT to_jsonb(a) FROM pg_catalog.pg_event_trigger a"),
 ("publication","SELECT to_jsonb(a) FROM pg_catalog.pg_publication a"),
 ("publication_rel","SELECT to_jsonb(a) FROM pg_catalog.pg_publication_rel a"),
 ("publication_namespace","SELECT to_jsonb(a) FROM pg_catalog.pg_publication_namespace a"))
KEYS=tuple(sorted(k for k,_ in BASE))
EMPTY=hashlib.sha256(b"").hexdigest()
def stmt():
 def arm(k,q):
  return ("SELECT '"+k+"'::text k,count(*)::bigint n,encode(sha256(convert_to(COALESCE(string_agg(x.h,'' ORDER BY x.h COLLATE \"C\"),''),'UTF8')),'hex') h FROM (SELECT encode(sha256(convert_to(v.a::text,'UTF8')),'hex') AS h FROM ("+q+")v(a)) x")
 return (HEAD+" SELECT json_agg(json_build_array(k,n,h) ORDER BY k COLLATE \"C\")::text FROM ("+" UNION ALL ".join(arm(k,q) for k,q in BASE)+") u;\n").encode("ascii")
QUERY=stmt();CAP=8192
def parse(raw):
 ck(type(raw)is bytes and 2<len(raw)<CAP and raw.count(b"\n")==1 and raw.endswith(b"\n"))
 x=json.loads(raw);ck(type(x)is list and len(x)==len(KEYS));out=[]
 for row,k in zip(x,KEYS):
  ck(type(row)is list and len(row)==3 and row[0]==k and type(row[1])is int and 0<=row[1]<=1000000 and type(row[2])is str and len(row[2])==64 and all(c in "0123456789abcdef" for c in row[2]))
  ck((row[2]==EMPTY) is (row[1]==0))
  if k in ("attribute","attribute_default","class","constraint","dependency","extension","function","index","namespace","policy","publication","rewrite","role_flags","shared_dependency","trigger","type"):ck(row[1]>0)
  out.append(tuple(row))
 return tuple(out)
def same(b,a):
 ck(type(b)is tuple and type(a)is tuple and len(b)==len(KEYS)and all(type(r)is tuple and len(r)==3 for r in b)and tuple(r[0]for r in b)==KEYS and a==b)
 return True
def run(*args,**kwargs):raise HOLD("J78 held; actual 199 and entire typed/complement verification required")
