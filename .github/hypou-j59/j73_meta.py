"""HELD exact 176–180 function metadata / ACL / body helper.
No provider, worker, routine invocation, SQL execution or production.
Requires actual175 same-run predecessor and independently reviewed rebind.
"""
from dataclasses import dataclass
import j61_control as old
import j61_shape as shape
import j63_meta as prior
import j66_capture as c66
import j62_policy as p
import j62_rte_evolution as evo
import j68_raw as raw
ck=prior.ck
STAGES=(175,176,177,178,179,180)
ORDINALS=STAGES[1:]
USER=("anon","authenticated","postgres","service_role")
RATINGS_OUT=(("id","uuid"),("match_id","uuid"),("rater_id","uuid"),("rated_id","uuid"),("score","integer"),("comment","text"),("created_at","timestamptz"),("rater_display_name","text"),("rater_avatar_url","text"),("rater_item_id","uuid"),("rater_item_name","text"),("rater_item_image","text"),("rated_item_id","uuid"),("rated_item_name","text"),("rated_item_image","text"))
NEARBY_OUT=(("id","uuid"),("user_id","uuid"),("name","text"),("description","text"),("category","text"),("condition","text"),("market_value","integer"),("margin_up","integer"),("margin_down","integer"),("location","text"),("status","text"),("created_at","timestamptz"),("updated_at","timestamptz"),("distance_km","float8"))
# onset of intended change, name, exact signature, input names/types,
# return, output names/types, lang, volatility, number of defaults,
# old/new stored body hash, exact old/new explicit ACL role sets.
FUNS=(
(176,"expire_ringing_calls","",(),(),"integer",(),"plpgsql","v",0,"2c775248f7625c2226176e3d566b51740243539d1b87d6f27acec4f52db5c79e",None,USER,shape.OWN),
(177,"has_role","uuid,public.app_role",("_user_id","_role"),("uuid","public.app_role"),"boolean",(),"sql","s",0,"f4f0710443a3b3d33b629efb37ac943b729625459fd727e2ffccb754f5da9a9b",None,shape.FALL,shape.AUTH),
(177,"is_staff","uuid",("_user_id",),("uuid",),"boolean",(),"sql","s",0,"58a48d4e6d352c5ecf64c2617b080f9052cd7f9afa8832a08d36af6c1dfaf9f7",None,shape.FALL,shape.AUTH),
(177,"is_user_suspended","uuid",("_user_id",),("uuid",),"boolean",(),"sql","s",0,"5fd2c23b7aedf9ffd76155ab150897f6cf755267024fe490bf2ac0fcaeb4a0d0",None,shape.FALL,shape.AUTH),
(178,"get_waitlist_position","",(),(),"integer",(),"sql","s",0,"8bad15d18ccfa3023fc7e23e2a4570ab4a15d168197d9b548594a4c2d525c818",None,shape.FALL,shape.OWN),
(179,"get_user_ratings_with_items","uuid",("_user_id",),("uuid",),"record",RATINGS_OUT,"sql","s",0,"f057cf6f2b5d12079fc51ef2c1a3797005d868bd250a38bd269dd7a843e06f66","44da98d9a95ea0f2cd13c4d53e8a81a33154f0ba9162ab3f37670b2706e3da88",shape.FALL,shape.FALL),
(180,"nearby_items","double precision,double precision,double precision,uuid,integer",("p_lat","p_lng","p_radius_km","p_user_id","p_limit"),("float8","float8","float8","uuid","integer"),"record",NEARBY_OUT,"plpgsql","s",3,"78de16c4a62c9ad1a774abd47f0a9ca353e9d66f37908b6ab20f0d0599bbf6a8",None,shape.AUTH,shape.OWN),
)
def stage_ok(stage):ck(type(stage)is int and stage in STAGES)
def signature(v):return v[1]+"("+v[2]+")"
def body(v,stage):stage_ok(stage);return v[11]if stage>=v[0]and v[11]is not None else v[10]
def roles(v,stage):stage_ok(stage);return v[13]if stage>=v[0]else v[12]
def once(s,a,b):ck(type(s)is str and s.count(a)==1);return s.replace(a,b)
def function_gate(v):
    _,n,args,names,inputs,ret,outputs,lang,vol,defaults,*_=v
    s=c66.function_shape(signature(v),names+tuple(x[0]for x in outputs),inputs,ret,bool(outputs),lang,vol,defaults,tuple(x[1]for x in outputs))
    if not inputs:
        s=once(s,"p.proargnames=ARRAY[]::text[]","p.proargnames IS NULL")
        s=once(s,"ARRAY(SELECT x FROM unnest(p.proargtypes::oid[])x)=ARRAY[]::oid[]","p.proargtypes=''::oidvector")
    return s
def effective(v,stage):
    rights=roles(v,stage);ref=shape.lit("public."+signature(v))+"::regprocedure::oid";out=[]
    for role in ("public","anon","authenticated","service_role"):
        expect=str((role.upper()if role=="public"else role)in rights).lower()
        out.append("has_function_privilege("+shape.lit(role)+"::name,"+ref+",'EXECUTE') IS "+expect)
        out.append("has_function_privilege("+shape.lit(role)+"::name,"+ref+",'EXECUTE WITH GRANT OPTION') IS false")
    for role in ("anon","authenticated"):
        more=" OR has_function_privilege(r.oid,"+ref+",'EXECUTE') IS DISTINCT FROM false"if role not in rights else ""
        out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+shape.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+ref+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+more+"))")
    out.append("has_function_privilege('postgres'::name,"+ref+",'EXECUTE') IS true")
    return tuple(out)
def function_gates(stage):
    stage_ok(stage);out=[]
    for v in FUNS:
        out.extend(("(SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname="+shape.lit(v[1])+")=1",function_gate(v),shape.exact_function_acl(signature(v),roles(v,stage)),*effective(v,stage)))
    return tuple(out)
SCOPE=(
 "current_user='postgres' AND session_user='postgres' AND current_setting('session_replication_role')='origin' AND current_setting('standard_conforming_strings')='on'",
 "EXISTS(SELECT 1 FROM pg_roles WHERE rolname='postgres' AND NOT rolsuper AND rolbypassrls)",
 "NOT EXISTS(SELECT 1 FROM public.call_sessions) AND NOT EXISTS(SELECT 1 FROM public.waitlist) AND NOT EXISTS(SELECT 1 FROM public.ratings) AND NOT EXISTS(SELECT 1 FROM public.items) AND NOT EXISTS(SELECT 1 FROM public.profiles) AND NOT EXISTS(SELECT 1 FROM public.user_roles) AND NOT EXISTS(SELECT 1 FROM public.user_suspensions)",
 "NOT EXISTS(SELECT 1 FROM public.background_jobs) AND NOT EXISTS(SELECT 1 FROM public.messages) AND NOT EXISTS(SELECT 1 FROM storage.objects) AND NOT EXISTS(SELECT 1 FROM auth.users)",
 "'pg_catalog.float8(integer)'::regprocedure::oid=316 AND 'pg_catalog.float8'::regtype::oid=701 AND 'pg_catalog.int4'::regtype::oid=23 AND 'pg_catalog.uuid'::regtype::oid=2950",
 "EXISTS(SELECT 1 FROM pg_cast c WHERE c.castsource=23 AND c.casttarget=701 AND c.castfunc=316 AND c.castcontext='i' AND c.castmethod='f')",
)
# Exact PG17 parser defaults in nearby_items from #102 source. The radius
# default's int4 constant is coerced via catalog float8(int4) oid316 with
# COERCE_IMPLICIT_CAST; no optimizer or application function invocation.
def intval(n,want):
    ck(isinstance(n,p.Node)and n.tag=="CONST"and p.fieldset(n)=={"consttype","consttypmod","constcollid","constlen","constbyval","constisnull","location","constvalue"})
    d={k:p.field(n,k)for k in p.fieldset(n)-{"constvalue"}}
    ck(d=={"consttype":"23","consttypmod":"-1","constcollid":"0","constlen":"4","constbyval":"true","constisnull":"false","location":"@source-offset"})
    cv=tuple(v for k,v in n.fields if k==":constvalue")
    ck(len(cv)==1 and len(cv[0])==2 and cv[0][0]=="4"and isinstance(cv[0][1],p.Group)and cv[0][1].bracket=="[")
    ck(cv[0][1].values==tuple(str(x if x<128 else x-256)for x in want.to_bytes(8,"little",signed=True)))
def uuidnull(n):
    d=raw.start_fields(n,"CONST","consttype consttypmod constcollid constlen constbyval constisnull location constvalue")
    ck(d=={"consttype":"2950","consttypmod":"-1","constcollid":"0","constlen":"16","constbyval":"false","constisnull":"true","location":"@source-offset","constvalue":"<>"})
def defaults(rawtext,v):
    if v[9]==0:ck(rawtext is None);return True
    ck(v[1]=="nearby_items" and v[9]==3 and type(rawtext)is str and 1<len(rawtext)<=8192)
    # pg_node_tree defaults is an ordered List, not a root Node. Wrap it
    # into a synthetic purely local Node for the exact existing AST parser.
    n=p.parse_node("{DEFAULTLIST :args "+rawtext+"}")
    ck(p.fieldset(n)=={"args"});a,b,c=evo.listof(p.field(n,"args"))
    f=raw.start_fields(a,"FUNCEXPR","funcid funcresulttype funcretset funcvariadic funcformat funccollid inputcollid args location")
    ck({k:v for k,v in f.items()if k!="args"}=={"funcid":"316","funcresulttype":"701","funcretset":"false","funcvariadic":"false","funcformat":"2","funccollid":"0","inputcollid":"0","location":"@source-offset"})
    intval(p.one_list(f["args"]),50);uuidnull(b);intval(c,50);return True
TARGET_CAP=32768
TARGET_SQL=("WITH want(i,sig) AS (VALUES "+",".join("("+str(i)+","+shape.lit("public."+signature(v))+")"for i,v in enumerate(FUNS))+"), rows AS (SELECT w.i,p.* FROM want w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) "
  "SELECT json_agg(json_build_array(r.i,r.oid::bigint,r.proowner::bigint,r.prosecdef,encode(sha256(convert_to(r.prosrc,'UTF8')),'hex'),"
  "encode(sha256(convert_to((to_jsonb(r)-'i'-'oid'-'prosrc'-'proacl'-'proargdefaults')::text,'UTF8')),'hex'),r.proargdefaults::text,r.proacl::text,"
  "(SELECT json_agg(json_build_array(a.name,a.grantor,a.privilege_type,a.is_grantable) ORDER BY a.name COLLATE \"C\",a.grantor COLLATE \"C\",a.privilege_type COLLATE \"C\",a.is_grantable) FROM (SELECT CASE WHEN x.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(x.grantee)::text END name,pg_get_userbyid(x.grantor)::text grantor,x.privilege_type,x.is_grantable FROM aclexplode(r.proacl)x) a)) ORDER BY r.i)::text FROM rows r;\n").encode()
def acl_rows(v,stage):return [[r,"postgres","EXECUTE",False]for r in sorted(roles(v,stage))]
def parse_targets(frame,stage,owner):
    stage_ok(stage);ck(prior.oid(owner));rows=p.frame(frame,TARGET_CAP)
    ck(type(rows)is list and len(rows)==len(FUNS));out={}
    for i,(x,v)in enumerate(zip(rows,FUNS)):
        ck(type(x)is list and len(x)==9 and type(x[0])is int and x[0]==i and prior.oid(x[1])and type(x[2])is int and x[2]==owner and x[3]is True and x[4]==body(v,stage)and prior.digest(x[5]))
        ck(defaults(x[6],v)is True and type(x[7])is str and bool(x[7])and len(x[7])<=8192)
        ck(type(x[8])is list and len(x[8])==len(roles(v,stage)))
        ck(all(type(z)is list and len(z)==4 and all(type(t)is str for t in z[:3])and z[3]is False for z in x[8])and x[8]==acl_rows(v,stage))
        out[v[1]]=(x[1],x[2],x[3],x[4],x[5],x[6],x[7],tuple(tuple(z)for z in x[8]))
    ck(len({t[0]for t in out.values()})==len(out));return out
@dataclass(frozen=True)
class Receipt:
    stage:int
    owner:int
    targets:dict
def labels(stage):stage_ok(stage);return ("j73_scope","j73_functions","j73_targets")
def capture(s,stage,prior72Frame,emit):
    stage_ok(stage);owner=prior72Frame.inherited.owner;ck(prior.oid(owner))
    s.write(old.SCOPE);emit("j73_scope");old.scalar(s,prior.bool_sql(SCOPE))
    emit("j73_functions");old.scalar(s,prior.bool_sql(function_gates(stage)))
    emit("j73_targets");s.write(TARGET_SQL);targets=parse_targets(s.line(TARGET_CAP),stage,owner)
    s.write(old.RESTORE);return Receipt(stage,owner,targets)
def catalog_sets(i):
    ck(type(i)is int and i in ORDINALS)
    change={prior.fn(v[1],v[2],False)for v in FUNS if v[0]==i}
    change|={prior.fn(v[1],v[2],True)for v in FUNS if v[0]==i and v[12]!=v[13]}
    ck(len(change)==(6 if i==177 else 1 if i==179 else 2))
    return set(),set(),change
def delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and isinstance(b,Receipt)and isinstance(a,Receipt)and (b.stage,a.stage)==(i-1,i)and b.owner==a.owner)
    ck(set(b.targets)==set(a.targets)=={v[1]for v in FUNS})
    for v in FUNS:
        n=v[1];x=b.targets[n];y=a.targets[n]
        ck(type(x)is tuple and type(y)is tuple and len(x)==len(y)==8 and x[:3]==y[:3]and x[4:6]==y[4:6])
        ck(x[3]==body(v,i-1)and y[3]==body(v,i))
        changed=v[0]==i and v[12]!=v[13]
        ck((x[6]!=y[6])is changed and (x[7]!=y[7])is changed)
        ck(x[7]==tuple(tuple(z)for z in acl_rows(v,i-1))and y[7]==tuple(tuple(z)for z in acl_rows(v,i)))
    return True
