"""HELD J65 158-160 source/metadata verifier proposal.
Pure source admission and exact strict policy/catalogue comparison helpers.
No DB connection, SQL dispatch, migration controller, worker or app invocation.
"""
import hashlib,stat,re
import j62_policy as policy
import j63_meta as prior
import j61_shape as shape
ck=prior.ck
PINS={
158:("supabase/migrations/20260927133000_atomic_staff_roles.sql",1896,"1bf66850c9cd52cc419fc95b07f258c209eb6b92119d582a3b464c3d2b6842b8","efb99da211c2e8d0db0a40f0f8ccc5f2bebc8083"),
159:("supabase/migrations/20260927134000_indexed_recommendation_candidates.sql",3698,"8a418fa054a80c4c8fd0c2574edf209e134fca74ee0d109b3d5979d2f8882b22","1b8f9813ec1b445d5c616708512705903282e706"),
160:("supabase/migrations/20260927135000_bound_background_concurrency.sql",2480,"978c02677f2a70a29da9534886699cc1737d6936fbc139a546870c6adab000bd","0a400c98f85d8a8fb598faa406dbe6943a97371f")
}
D=prior.D
def admit(i,raw):
    ck(type(i)is int and i in PINS and type(raw)is bytes)
    _,n,h,g=PINS[i]
    ck(len(raw)==n and raw.endswith(b"\n") and D(raw)==h and hashlib.sha1(b"blob "+str(n).encode()+b"\0"+raw).hexdigest()==g)
    return raw
def read_source(root,i):
    ck(type(i)is int and i in PINS)
    p,n,_,_=PINS[i];f=root/p
    ck(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode)and f.stat().st_nlink==1 and f.stat().st_size==n)
    return admit(i,f.read_bytes())
pub=prior.pub
fn=prior.fn
NEW_STORAGE=(
 ("storage","objects","Suspended users cannot upload storage"),
 ("storage","objects","Suspended users cannot update storage"),
)
STAFF="set_staff_role(uuid,uuid,public.app_role)"
SUSPENSION="is_user_suspended(uuid)"
ADD={
158:{fn("set_staff_role","uuid,uuid,public.app_role"),fn("set_staff_role","uuid,uuid,public.app_role",True),*(("policy",)+k for k in NEW_STORAGE)},
159:{pub("index","items","items_active_recent_cursor_idx"),pub("index","items","items_active_category_cursor_idx")},
160:set(),
}
CHANGE={
158:set(),
159:{fn("recommended_items","uuid,integer")},
160:{fn("claim_background_jobs","integer"),fn("finish_background_job","uuid,uuid,boolean,text")},
}
def delta(i,b,a):
    ck(type(i)is int and i in PINS and type(b)is dict and type(a)is dict)
    ck(all(type(k)is tuple and len(k)==4 and all(type(v)is str for v in k) and prior.digest(d)for snap in (b,a)for k,d in snap.items()))
    ck((set(a)-set(b),set(b)-set(a),{k for k in set(b)&set(a)if b[k]!=a[k]})==(ADD[i],set(),CHANGE[i]))
    return True
# Bound exact source function identities, not execution. is_user_suspended
# preexists, and its original ACL deliberately includes PUBLIC/anon/auth:
# that is prior source metadata, not new rights in this tranche.
def security_shape():
    exact=prior.effective("notify_push(uuid,text,text,jsonb)",True)
    ck("'public.notify_push(uuid,text,text,jsonb)'" in exact and "set_staff_role" not in exact)
    return (
      shape.exact_function_acl(STAFF,shape.OWN),
      exact.replace("'public.notify_push(uuid,text,text,jsonb)'","'public.set_staff_role(uuid,uuid,public.app_role)'"),
      shape.exact_function_acl(SUSPENSION,shape.FALL),
      "(SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname='set_staff_role')=1",
      "(SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname='is_user_suspended')=1"
    )
def oid_sql():
    # Exact physical suspension predicate/role/storage rel and builtin types.
    return b"""SELECT json_build_array(
      'public.is_user_suspended(uuid)'::regprocedure::oid::bigint,
      'storage.objects'::regclass::oid::bigint,
      'authenticated'::regrole::oid::bigint,
      'pg_catalog.bool'::regtype::oid::bigint,
      'pg_catalog.uuid'::regtype::oid::bigint
      )::text;
"""
def parse_context(raw):
    import json
    ck(type(raw)is bytes and 0<len(raw)<256 and raw.endswith(b"\n")and raw.count(b"\n")==1)
    a=json.loads(raw)
    ck(type(a)is list and len(a)==5 and all(prior.oid(n)for n in a)and a[3]==16 and a[4]==2950 )
    return tuple(a)
TEMPLATE=("public","ai_consent_receipts","Users read their AI consent receipts")
def expected_ast(before,uid_context,ctx):
    # Exact same-run prior #147 template validated by unchanged J62 parser.
    suspension,rel,role,boolean,uuid=ctx
    ck(type(uid_context)is tuple and len(uid_context)==2 and prior.oid(uid_context[0])and uid_context[1]==uuid and uid_context[0]!=suspension)
    t=before[TEMPLATE];ck(len(t)==9 and t[2]=="r" and t[3]is True and t[6]is None and t[8]is None)
    sub,uid=policy.scalar_template(t[7],*uid_context)
    # PG17 parse_expr transformBoolExpr and outfuncs _outBoolExpr: unary
    # NOT with one exact function argument, whose one argument is scalar uid.
    fields=[]
    for k,v in uid.fields:
        if k==":funcid":v=(str(suspension),)
        elif k==":funcresulttype":v=(str(boolean),)
        elif k==":args":v=(policy.Group("(",(sub,)),)
        fields.append((k,v))
    call=policy.Node("FUNCEXPR",tuple(fields))
    return policy.Node("BOOLEXPR",(
       (":boolop",("not",)),(":args",(policy.Group("(",(call,)),)),(":location",("@source-offset",))))
def storage_delta(i,b,a,uid_context,ctx):
    ck(type(i)is int and i in PINS and type(b)is dict and type(a)is dict)
    if i!=158:ck(b==a);return True
    ck(set(a)-set(b)==set(NEW_STORAGE)and set(b)<=set(a)and all(b[k]==a[k]for k in b))
    expected=expected_ast(b,uid_context,ctx);_,rel,role,_,_=ctx
    old_oids={r[0]for r in b.values()}
    u,v=(a[k]for k in NEW_STORAGE)
    ck(len(u)==len(v)==9 and all(prior.oid(r[0])and r[0]not in old_oids and r[1]==rel and r[3]is False and r[4]==[role]for r in (u,v))and u[0]!=v[0])
    ck(u[2]=="a"and u[5]is None and u[7]is None and type(u[6])is str and u[8]==expected)
    ck(v[2]=="w"and type(v[5])is str and type(v[6])is str and v[7]==v[8]==expected)
    # Same exact expression canonical deparse, independently same-run raw
    # equality on unmodified policies and post/fresh readback. Never evaluate.
    ck(u[6]==v[5]==v[6])
    return True
def cursor_shape():
    checks=[]
    for name,cols,entries in (
      ("items_active_recent_cursor_idx",("created_at","id"),("created_at DESC","id DESC")),
      ("items_active_category_cursor_idx",("category","created_at","id"),("category","created_at DESC","id DESC"))):
        checks.extend((shape.idx(name,"items",False,cols,True),shape.exact_index_predicate(name,"status = 'active'::text"),
          shape.exact_indexdef(name,"items",entries,"status = 'active'::text")))
    return tuple(checks)
# Full exact source body boundaries, metadata retained as same-run raw
# pg_proc fields and normalized location-bearing defaults. No actual invocation.
WORKERS=(
 ("claim_background_jobs","integer",("p_limit",),("integer",),"public.background_jobs",True,"3",
  "a304582588ed7e4e9c54e30e96a6113f5ab4e4c5f2845a92874afb6b7ae51482","cd851b673420ae0d9fe09cc043a57fbac0a8830694238829763e0d2e3587aaac"),
 ("finish_background_job","uuid,uuid,boolean,text",("p_id","p_token","p_success","p_error"),("uuid","uuid","boolean","text"),"boolean",False,"NULL::text",
  "42b2eea9717446fda78fddb9eb0c778dc62a8be2c951f492cb8638694e7aa23b","614f0693f6c78491d9f2e5d5ae09acd33196cec0baae1ef9416ca5ad83f9945e"),
)
REC156="f9c9208ce1319cfabd4c26ce460c8a0b214fcab7ca6d6fe47c1b8c989ceb7ed6"
REC159="b2eaf577d58c6bfba16554e24e28d9c69c3a4d7b4908928034aee6242074837a"
STAFF158="f66bfa533ba6dcf7ea8dbe2c7bb77d5181fe2c2642b30a82e75e20a340a447ee"
SUSPENSION126="5fd2c23b7aedf9ffd76155ab150897f6cf755267024fe490bf2ac0fcaeb4a0d0"
def worker_shape(completed):
    ck(type(completed)is int and completed in (157,158,159,160))
    checks=[]
    for name,args,argnames,types,ret,setret,default,before,after in WORKERS:
        sig=name+"("+args+")";obj=shape.lit("public."+sig)+"::regprocedure"
        typ="ARRAY["+",".join(shape.lit(t)+"::regtype::oid"for t in types)+"]::oid[]"
        names="ARRAY["+",".join(map(shape.lit,argnames))+"]::text[]"
        checks.extend((shape.exact_function_acl(sig,shape.OWN),prior.effective(sig,True),
          "EXISTS(SELECT 1 FROM pg_proc p JOIN pg_language l ON l.oid=p.prolang WHERE p.oid="+obj+" AND p.proowner='postgres'::regrole AND p.prokind='f' AND l.lanname='plpgsql'"+
          " AND p.prosecdef AND NOT p.proisstrict AND NOT p.proleakproof AND p.provolatile='v' AND p.proparallel='u'"+
          " AND p.proretset="+str(setret).lower()+" AND p.prorettype="+shape.lit(ret)+"::regtype AND p.pronargs="+str(len(types))+" AND p.pronargdefaults=1"+
          " AND p.proargnames="+names+" AND ARRAY(SELECT t FROM unnest(p.proargtypes::oid[])t)="+typ+" AND p.proallargtypes IS NULL AND p.proargmodes IS NULL"+
          " AND p.provariadic=0 AND p.prosupport=0 AND p.proconfig=ARRAY['search_path=public']::text[] AND p.procost=100 AND p.prorows="+("1000"if setret else"0")+
          " AND "+shape.exact_expr("pg_get_expr(p.proargdefaults,0,true)",default)+" AND encode(sha256(convert_to(p.prosrc,'UTF8')),'hex')="+shape.lit(after if completed==160 else before)+")"))
    return tuple(checks)
def staff_shape():
    # Existing generic exact-void function validator with new exact signature
    # would require deliberate allowlist extension; keep direct source shape.
    sig=shape.lit("public."+STAFF)+"::regprocedure"
    return security_shape()+(
     "EXISTS(SELECT 1 FROM pg_proc p JOIN pg_language l ON l.oid=p.prolang WHERE p.oid="+sig+" AND p.proowner='postgres'::regrole AND p.prokind='f' AND l.lanname='plpgsql'"+
     " AND p.prosecdef AND NOT p.proisstrict AND NOT p.proleakproof AND NOT p.proretset AND p.prorettype='void'::regtype AND p.provolatile='v' AND p.proparallel='u'"+
     " AND p.pronargs=3 AND p.pronargdefaults=0 AND p.proargdefaults IS NULL AND p.proargnames=ARRAY['p_actor','p_user','p_role']::text[]"+
     " AND ARRAY(SELECT t FROM unnest(p.proargtypes::oid[])t)=ARRAY['uuid'::regtype::oid,'uuid'::regtype::oid,'public.app_role'::regtype::oid]"+
     " AND p.proallargtypes IS NULL AND p.proargmodes IS NULL AND p.provariadic=0 AND p.prosupport=0 AND p.procost=100 AND p.prorows=0 AND p.proconfig=ARRAY['search_path=public']::text[]"+
     " AND encode(sha256(convert_to(p.prosrc,'UTF8')),'hex')="+shape.lit(STAFF158)+")",
     "EXISTS(SELECT 1 FROM pg_proc p JOIN pg_language l ON l.oid=p.prolang WHERE p.oid='public.is_user_suspended(uuid)'::regprocedure AND p.proowner='postgres'::regrole AND l.lanname='sql' AND p.prokind='f' AND p.prosecdef AND NOT p.proisstrict AND NOT p.proleakproof AND NOT p.proretset AND p.prorettype='boolean'::regtype AND p.provolatile='s' AND p.proparallel='u' AND p.pronargs=1 AND p.pronargdefaults=0 AND p.proargdefaults IS NULL AND p.proargnames=ARRAY['_user_id']::text[] AND p.proallargtypes IS NULL AND p.proargmodes IS NULL AND p.provariadic=0 AND p.prosupport=0 AND p.procost=100 AND p.prorows=0 AND p.proconfig=ARRAY['search_path=public']::text[] AND encode(sha256(convert_to(p.prosrc,'UTF8')),'hex')="+shape.lit(SUSPENSION126)+")"
    )
