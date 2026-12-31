"""Held exact #170 wrapper-only security remediation, requires actual169.
No production, provider, user rows, routine invocation or 171+.
"""
import hashlib,os,re,stat
from pathlib import Path
import control as j59
import j61_control as old
import j63_meta as prior
import j64_ext as ext
import j66_receipts as r66
import j69_control as j69
import j69_acl as acl
import j61_shape as shape
ORDINALS=(170,)
STAGES=(169,170)
PIN=("supabase/migrations/20261006120000_security_remediation.sql",2921,"4503bcf7df6e2b92bf621c283a270e641ee81e172efab64e286ecbe9b5abe4aa","406f7afb8aa5eb57ede89bd8b2b221b169fb1fd9")
DERIVED=(2906,"12764843bcd72423ba6aeb35c3bd85f3e66a6470ad44805a9c457aea0360cd8f")
WRAPPERS=((1,b"BEGIN;\n","b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"),(74,b"COMMIT;\n","e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"))
check=old.check
def stage_ok(stage):check(type(stage)is int and stage in STAGES)
def derive(raw):
    check(type(raw)is bytes and len(raw)==PIN[1] and raw.endswith(b"\n")and hashlib.sha256(raw).hexdigest()==PIN[2]and hashlib.sha1(b"blob "+str(len(raw)).encode()+b"\0"+raw).hexdigest()==PIN[3])
    lines=raw.splitlines(keepends=True);check(len(lines)==74 and tuple((i,l)for i,l in enumerate(lines,1)if l in(b"BEGIN;\n",b"COMMIT;\n"))==tuple((i,v)for i,v,h in WRAPPERS))
    for i,v,h in WRAPPERS:check(lines[i-1]==v and hashlib.sha256(v).hexdigest()==h)
    d=b"".join(l for i,l in enumerate(lines,1)if i not in {v[0]for v in WRAPPERS});check(d!=raw and len(d)==DERIVED[0]and hashlib.sha256(d).hexdigest()==DERIVED[1]);return d
def read_source(root):
    f=root/PIN[0];check(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode)and f.stat().st_nlink==1 and f.stat().st_size==PIN[1]);raw=f.read_bytes();derive(raw);return raw
def labels(stage):
    stage_ok(stage)
    return j69.labels(169)+("j70_owner","j70_default_acl","j70_scope","j70_effective")
def trace_plan():
    p="J70:170:"
    return tuple(["J70:169:package_before","J70:169:base_seed"]+["J70:169:base:"+v for v in labels(169)]+["J70:169:base_projection","J70:169:base_verified",p+"package_pre"]+[p+"pre:"+v for v in labels(169)]+[p+"pre_equal",p+"pre_projection",p+"source_possible",p+"source_ack"]+[p+"post:"+v for v in labels(170)]+[p+v for v in ("catalog_delta","acl_delta","all_prior_metadata_equal","post_projection","package_checked","post_verified","commit_possible","commit_ack","package_post")]+[p+"readback:"+v for v in labels(170)]+[p+"readback_projection",p+"fresh_verified",p+"done"])
TRACE=frozenset(trace_plan());check(len(TRACE)==len(trace_plan()))
def note(label):
    check(label in TRACE);b=(label+"\n").encode("ascii");check(os.write(3,b)==len(b))
def marker(s,label):
    check(label in ("source","commit"));b=("J70:170:"+label).encode("ascii");s.write(b"SELECT '"+b+b"';\n");check(s.line(len(b)+1)==b+b"\n")
OWNER_SQL=b"SELECT 'postgres'::regrole::oid::bigint;\n"
OWNER_GATES=("current_user='postgres' AND current_setting('session_replication_role')='origin' AND current_setting('standard_conforming_strings')='on'","EXISTS(SELECT 1 FROM pg_roles WHERE rolname='postgres' AND NOT rolsuper AND rolbypassrls)","NOT EXISTS(SELECT 1 FROM public.messages) AND NOT EXISTS(SELECT 1 FROM public.waitlist) AND NOT EXISTS(SELECT 1 FROM public.uptime_checks)")
def effective_routines(stage):
    stage_ok(stage);out=[]
    for sig in acl.FUNS:
        obj=shape.lit("public."+sig)+"::regprocedure::oid"
        rights={v[0]for v in acl.routine_rights(sig,stage)}
        for role in ("public","anon","authenticated","service_role"):
            expect=str((role.upper()if role=="public"else role)in rights).lower()
            out.append("has_function_privilege("+shape.lit(role)+"::name,"+obj+",'EXECUTE') IS "+expect)
            out.append("has_function_privilege("+shape.lit(role)+"::name,"+obj+",'EXECUTE WITH GRANT OPTION') IS false")
        for role in ("anon","authenticated"):
            more=" OR has_function_privilege(r.oid,"+obj+",'EXECUTE') IS DISTINCT FROM false" if role not in rights else ""
            out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+shape.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+obj+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+more+"))")
        out.append("has_function_privilege('postgres'::name,"+obj+",'EXECUTE') IS true")
    return tuple(out)
def effective_pre():
    obj="'public.messages'::regclass::oid"
    return (
      "NOT EXISTS(SELECT 1 FROM (VALUES ('public'::name),('anon'::name),('authenticated'::name)) c(r) WHERE has_table_privilege(c.r,"+obj+",'UPDATE') IS DISTINCT FROM (c.r<>'public') OR has_table_privilege(c.r,"+obj+",'UPDATE WITH GRANT OPTION') IS DISTINCT FROM false)",
      "NOT EXISTS(SELECT 1 FROM pg_attribute a CROSS JOIN (VALUES ('public'::name),('anon'::name),('authenticated'::name)) c(r) WHERE a.attrelid="+obj+" AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege(c.r,"+obj+",a.attnum,'UPDATE') IS DISTINCT FROM (c.r<>'public') OR has_column_privilege(c.r,"+obj+",a.attnum,'UPDATE WITH GRANT OPTION') IS DISTINCT FROM false))",
      "NOT EXISTS(SELECT 1 FROM pg_attribute a WHERE a.attrelid="+obj+" AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege('authenticated'::name,"+obj+",a.attnum,'INSERT') IS DISTINCT FROM (a.attname IN ("+",".join(shape.lit(n)for n in sorted(acl.INSERT_COLS))+")) OR has_column_privilege('authenticated'::name,"+obj+",a.attnum,'INSERT WITH GRANT OPTION') IS DISTINCT FROM false))",
      "has_table_privilege('postgres'::name,"+obj+",'UPDATE') IS true AND has_table_privilege('service_role'::name,"+obj+",'UPDATE') IS true AND has_table_privilege('service_role'::name,"+obj+",'UPDATE WITH GRANT OPTION') IS false",
    )
def effective(stage):
    stage_ok(stage)
    return effective_routines(stage)+(effective_pre()if stage==169 else acl.effective_post()+acl.effective_routine_post())
def seed(s,prior_bucket_sha):return j69.seed(s,prior_bucket_sha)
def capture(s,root,stage,readonly,inv,emit):
    stage_ok(stage)
    inherited=j69.capture(s,root,169,readonly,inv,emit)
    s.write(old.SCOPE);emit("j70_owner");old.scalar(s,prior.bool_sql(OWNER_GATES));s.write(OWNER_SQL);owner=r66.parse_event(s.line(16))
    emit("j70_default_acl");s.write(acl.DEFAULT_SQL);defaults=acl.parse_defaults(s.line(acl.DEFAULT_CAP),owner)
    emit("j70_scope");s.write(acl.SCOPE_SQL);scope=acl.parse(s.line(acl.CAP),stage,owner)
    emit("j70_effective");old.scalar(s,prior.bool_sql(effective(stage)))
    s.write(old.RESTORE)
    return (stage,inherited,owner,defaults,scope)
def projection(s,frame,md5,prior_pair,media_pair,inv,prior166_sha,prior167_sha):
    check(type(frame)is tuple and len(frame)==5);stage_ok(frame[0])
    j69.projection(s,frame[1],md5,prior_pair,media_pair,inv,prior166_sha,prior167_sha)
CAT_CHANGES={prior.pub("relation","messages"),prior.pub("column","messages","read_at"),prior.fn("enforce_messages_update_guard",""),prior.fn("join_waitlist","text,text"),prior.fn("record_database_uptime_check",""),prior.fn("record_database_uptime_check","",True)}
def catalog_delta(b,a):
    check(type(b)is dict and type(a)is dict and set(b)==set(a)and {k for k in b if b[k]!=a[k]}==CAT_CHANGES);return True
def transition(b,a):
    check(type(b)is tuple and type(a)is tuple and len(b)==len(a)==5 and (b[0],a[0])==STAGES and b[2:4]==a[2:4])
    j,k=b[1],a[1];x,y=j[1],k[1];xb,yb=x[0],y[0];xx,yy=xb[1],yb[1];xc,yc=xx[1],yy[1]
    ((xs,xp),xi),xe,xl,xsid=xc;((ys,yp),yi),ye,yl,ysid=yc
    note("J70:170:catalog_delta");check(catalog_delta(xs,ys)is True)
    note("J70:170:acl_delta");check(acl.transition(b[4],a[4])is True)
    old_oids={v[0]for v in j[5].values()}|{v[0]for v in xb[6].values()}|{v[1]for v in xx[5]}|{v[0]for v in x[3].values()}|{v[0]for v in b[4][5].values()}
    check(a[4][5]["join_waitlist(text,text)"][0]not in old_oids)
    note("J70:170:all_prior_metadata_equal")
    check(j[0]==k[0]==169 and j[2:]==k[2:] and x[1:]==y[1:]and xb[0]==yb[0]and xb[2:]==yb[2:]and xx[0]==yy[0]and xx[2:]==yy[2:]and xp==yp and xi==yi and xe==ye and xl==yl and xsid==ysid)
    return True
def sequence(root,original,connect,probe,legacy_stock_md5,prior_pair,media_pair,prior_bucket_sha):
    check(type(legacy_stock_md5)is str and re.fullmatch("[0-9a-f]{32}",legacy_stock_md5)is not None)
    check(type(prior_pair)is tuple and len(prior_pair)==2 and type(media_pair)is tuple and len(media_pair)==2 and all(prior.oid(x)for x in prior_pair+media_pair)and len(set(prior_pair+media_pair))==4 and prior.digest(prior_bucket_sha))
    source=derive(original);check(source!=original)
    note("J70:169:package_before");pkg=probe()
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);note("J70:169:base_seed");inv,prior166_sha=seed(s,prior_bucket_sha)
        baseline=capture(s,root,169,True,inv,lambda v:note("J70:169:base:"+v));note("J70:169:base_projection");projection(s,baseline,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha);s.write(b"ROLLBACK;\n");s.finish()
    note("J70:169:base_verified");p="J70:170:";note(p+"package_pre");check(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
        before=capture(s,root,169,False,inv,lambda v:note(p+"pre:"+v));note(p+"pre_equal");check(before==baseline)
        note(p+"pre_projection");projection(s,before,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
        note(p+"source_possible");s.write(source);marker(s,"source");note(p+"source_ack")
        after=capture(s,root,170,False,inv,lambda v:note(p+"post:"+v));check(transition(before,after)is True)
        note(p+"post_projection");projection(s,after,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
        note(p+"package_checked");check(probe()==pkg);note(p+"post_verified");note(p+"commit_possible");s.write(b"COMMIT;\n");marker(s,"commit");note(p+"commit_ack");s.finish()
    note(p+"package_post");check(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);fresh=capture(s,root,170,True,inv,lambda v:note(p+"readback:"+v));check(fresh==after)
        note(p+"readback_projection");projection(s,fresh,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha);s.write(b"ROLLBACK;\n");s.finish()
    note(p+"fresh_verified");note(p+"done");return ORDINALS,prior_pair,media_pair,prior_bucket_sha
def run(root,cid,work,legacy_stock_md5,prior_pair,media_pair,prior_bucket_sha):
    root=Path(root).resolve(strict=True)
    try:return sequence(root,read_source(root),lambda:j59.Session(cid,work),lambda:ext.package(cid,work),legacy_stock_md5,prior_pair,media_pair,prior_bucket_sha)
    except Exception:raise old.HOLD("J70 not verified; dispose without retry")from None
