"""Held #171 routine/trigger/ACL metadata guards; never invoke app routines.
Admission strictly requires same-run durable170, no 172+.
"""
import j63_meta as prior
import j61_shape as shape
import j66_capture as c66
from j62_policy import frame
ck=prior.ck
USER=("postgres","anon","authenticated","service_role")
FALL=shape.FALL
AUTH=shape.AUTH
# name,sig,argnames,input,return,vol,definer,default-count,deparsed-defaults,pre-body,post-body,ACL
FUNS=(
 ("guard_item_inventory","",(),(),"trigger","v",True,0,None,None,"8663e477c63330a8db91827be053f23011c7310dabe896f45b99207fd8dd4805",USER),
 ("create_quantity_proposal","uuid[],uuid,integer,integer[]",("p_my_item_ids","p_their_item_id","p_cash_amount_cents","p_quantities"),("uuid[]","uuid","integer","integer[]"),"uuid","v",True,2,"0, NULL::integer[]",None,"9453fa35450e480a50f40eb7c94bff6f25d9e28263ac2c8daa153cd11ee637bf",AUTH),
 ("create_proposal","uuid[],uuid,integer",("p_my_item_ids","p_their_item_id","p_cash_amount_cents"),("uuid[]","uuid","integer"),"uuid","v",True,1,"0","f708e812abbb2b00bfd78f44e5199f45131bbf9a88d46e857271d49485b84c32","8578155551c25107178ac618ba823b0cb6c4c7798dcfbc690d40d56a33e959f3",AUTH),
 ("reserve_trade_items","",(),(),"trigger","v",True,0,None,"2e2cd20099207ceec59767a66ac6305d50f0c6aa23e69aa335d1a4dd7bfa8b4f","6581d80695b2d86101c438220ad303a25df69a386d245bb0d0bb1ba1777bb988",USER),
 ("deactivate_items_on_trade_completion","",(),(),"trigger","v",True,0,None,"02f701338e221f492e1f3562c4b6b05653b2a226c1862f62161cd9963192a9ea","291061c76afe6b95e8c5cfbe19f3e2190f3cdc95dba70ff7a6f6a644a84cc9cc",FALL),
 ("handle_trade_completion","",(),(),"trigger","v",True,0,None,"9ddf69fa82d5bb17b527e1232bf054e10faec1e01243a7bbbd86c9795339b46d","cf2be3f0d621af9843e3bf44f6f3d9424e299dffb9593426c1cf81688b3e3f6f",FALL),
 ("adaptive_feed","uuid,jsonb,integer,uuid[]",("p_user_id","p_filters","p_limit","p_excluded"),("uuid","jsonb","integer","uuid[]"),"jsonb","s",True,3,"'{}'::jsonb, 30, ARRAY[]::uuid[]","e75eaa777eb87b1a2efeefded0f0c10128f01bc8c38da5c7be8d4eb7a01573e1","7f2bb3fe929e979a10b8ec470803a3b93139215e5e608902c1eaf1379dcf1eaf2",AUTH),
 ("enforce_item_moderation_status","",(),(),"trigger","v",False,0,None,"e36b4f9c3c44760005852d7029f3d75193405c7ecdb680514fddd41df9cc1834","5a2f60692cff52964d835b5ebc312330e328e293aaaa52a97e2798122e7d1457",USER),
)
def stage_ok(stage):
    ck(type(stage)is int and stage in (170,171))
def wanted(stage):
    stage_ok(stage);return tuple(v for v in FUNS if stage==171 or v[9] is not None)
def lang(n,stage):
    stage_ok(stage);return "sql" if n=="create_proposal" and stage==171 else "plpgsql"
def sig(v):return v[0]+"("+v[1]+")"
def exact_one(s,old,new):
    ck(s.count(old)==1);return s.replace(old,new)
def rpc_effective(v):
    obj=shape.lit("public."+sig(v))+"::regprocedure::oid"
    rights=frozenset(v[11]);rows=[]
    for role in ("public","anon","authenticated","service_role"):
        expect=str(role in rights or(role=="public"and"PUBLIC"in rights)).lower()
        rows.append("has_function_privilege("+shape.lit(role)+"::name,"+obj+",'EXECUTE') IS "+expect)
        rows.append("has_function_privilege("+shape.lit(role)+"::name,"+obj+",'EXECUTE WITH GRANT OPTION') IS false")
    for role in ("anon","authenticated"):
        deny=" OR has_function_privilege(r.oid,"+obj+",'EXECUTE') IS DISTINCT FROM false" if role not in rights else ""
        rows.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+shape.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+obj+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+deny+"))")
    return tuple(rows)
def shape_sql(v,stage):
    n,_,names,ins,ret,vol,sec,defaults,*_=v
    s=c66.function_shape(sig(v),names,ins,ret,False,lang(n,stage),vol,defaults)
    if not sec:s=exact_one(s," AND p.prosecdef AND "," AND NOT p.prosecdef AND ")
    if not ins:
        s=exact_one(s,"p.proargnames=ARRAY[]::text[]","p.proargnames IS NULL")
        s=exact_one(s,"ARRAY(SELECT x FROM unnest(p.proargtypes::oid[])x)=ARRAY[]::oid[]","p.proargtypes=''::oidvector")
    return s
def function_gates(stage):
    stage_ok(stage);out=[]
    for v in FUNS:
        n=v[0];exists=stage==171 or v[9] is not None
        out.append("(SELECT count(*) FROM pg_proc p JOIN pg_namespace ns ON ns.oid=p.pronamespace WHERE ns.nspname='public' AND p.proname="+shape.lit(n)+")="+str(int(exists)))
        if not exists:
            out.append("to_regprocedure("+shape.lit("public."+sig(v))+") IS NULL")
        else:
            out.extend((shape_sql(v,stage),shape.exact_function_acl(sig(v),v[11]),*rpc_effective(v)))
    # #145 already revoked INSERT,UPDATE,DELETE; #171 UPDATE/DELETE revoke is exact no-op.
    out.append(shape.existing_acl("match_items",("MAINTAIN","REFERENCES","SELECT","TRIGGER","TRUNCATE")))
    return tuple(out)
def inherited_function_gates(stage):
    """Do not relax prior J66 checks. Stage171 changes exactly create_proposal language."""
    stage_ok(stage);old=c66.function_gates(165)
    if stage==170:return old
    v=FUNS[2];a=shape_sql(v,170);b=shape_sql(v,171);ck(old.count(a)==1)
    return tuple(b if x==a else x for x in old)
TARGET_CAP=16384
def targets_sql(stage):
    vals=",".join("("+str(i)+","+shape.lit("public."+sig(v))+")"for i,v in enumerate(wanted(stage)))
    return ("WITH want(i,sig) AS (VALUES "+vals+"), f AS (SELECT w.i,p.*,l.lanname::text AS language FROM want w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig) JOIN pg_language l ON l.oid=p.prolang) "
      "SELECT json_agg(json_build_array(f.i,f.oid::bigint,f.language,f.prosecdef,encode(sha256(convert_to(f.prosrc,'UTF8')),'hex'),"
      "encode(sha256(convert_to((to_jsonb(f)-'i'-'oid'-'language'-'prolang'-'prosrc'-'proargdefaults')::text,'UTF8')),'hex'),pg_get_expr(f.proargdefaults,0,true)) ORDER BY f.i)::text FROM f;\n").encode()
def parse_targets(raw,stage):
    want=wanted(stage);rows=frame(raw,TARGET_CAP);ck(type(rows)is list and len(rows)==len(want));out={}
    for i,(x,v)in enumerate(zip(rows,want)):
        ck(type(x)is list and len(x)==7 and type(x[0])is int and x[0]==i and prior.oid(x[1]) and x[2]==lang(v[0],stage) and type(x[3])is bool and x[3] is v[6] and x[4]==v[9 if stage==170 else 10]and prior.digest(x[5])and x[6]==v[8])
        out[v[0]]=tuple(x[1:])
    ck(len({v[0]for v in out.values()})==len(out));return out
def target_delta(b,a,prior_oids):
    ck(type(b)is dict and type(a)is dict and type(prior_oids)is frozenset and all(prior.oid(x)for x in prior_oids))
    ck(set(b)=={v[0]for v in wanted(170)} and set(a)=={v[0]for v in wanted(171)} and set(a)-set(b)=={"guard_item_inventory","create_quantity_proposal"})
    for stage,values in ((170,b),(171,a)):
        for v in wanted(stage):
            x=values[v[0]];ck(type(x)is tuple and len(x)==6 and prior.oid(x[0])and x[1]==lang(v[0],stage)and type(x[2])is bool and x[2]is v[6]and x[3]==v[9 if stage==170 else 10]and prior.digest(x[4])and x[5]==v[8])
        ck(len({v[0]for v in values.values()})==len(values))
    for n,x in b.items():
        y=a[n];ck(x[0]==y[0] and x[2]==y[2] and x[4:]==y[4:] and x[3]!=y[3] and ((x[1]!=y[1])is(n=="create_proposal")))
    ck(not ({a[k][0]for k in set(a)-set(b)}&({v[0]for v in b.values()}|prior_oids)))
    return True
TRIGGERS=(
 ("items","enforce_item_moderation_status","enforce_item_moderation_status",23,(),(170,171)),
 ("items","guard_item_inventory","guard_item_inventory",23,(),(171,)),
 ("matches","on_trade_completed_deactivate_items","deactivate_items_on_trade_completion",17,(),(170,171)),
 ("matches","reserve_trade_items","reserve_trade_items",19,("status",),(170,)),
 ("matches","trg_handle_trade_completion","handle_trade_completion",17,(),(170,171)),
 ("matches","zz_reserve_trade_items","reserve_trade_items",19,(),(171,)),
)
def trigger_wanted(stage):
    stage_ok(stage);return tuple(row for row in TRIGGERS if stage in row[5])
def trigger_gates(stage):
    stage_ok(stage);out=[]
    for tab,n,fn,bits,cols,stages in TRIGGERS:
        if stage in stages:
            out.append(shape.trigger(tab,n,fn,bits,cols))
        else:out.append("NOT EXISTS(SELECT 1 FROM pg_trigger WHERE tgrelid="+shape.lit("public."+tab)+"::regclass AND tgname="+shape.lit(n)+")")
    return tuple(out)
def groups(stage):return (("j71_routine_gates",function_gates(stage)),("j71_trigger_gates",trigger_gates(stage)))
TRIGGER_CAP=16384
TRIGGER_SQL=("WITH want(tab,n) AS (VALUES "+",".join("("+shape.lit(tab)+","+shape.lit(n)+")"for tab,n,*_ in TRIGGERS)+"), rows AS (SELECT w.tab,t.* FROM want w JOIN pg_trigger t ON t.tgrelid=to_regclass('public.'||w.tab) AND t.tgname=w.n) "
 "SELECT json_agg(json_build_array(tab,tgname::text,oid::bigint,tgrelid::bigint,tgfoid::bigint,tgtype,tgenabled::text,tgisinternal,"
 "ARRAY(SELECT a.attname::text FROM unnest(tgattr::smallint[]) WITH ORDINALITY u(n,i) JOIN pg_attribute a ON a.attrelid=tgrelid AND a.attnum=u.n ORDER BY u.i),"
 "tgqual IS NULL,tgparentid::bigint,tgconstrrelid::bigint,tgconstrindid::bigint,tgconstraint::bigint,tgdeferrable,tginitdeferred,tgnargs,tgargs=decode('','hex'),tgoldtable IS NULL,tgnewtable IS NULL,"
 "encode(sha256(convert_to((to_jsonb(rows)-'tab')::text,'UTF8')),'hex')) ORDER BY tab COLLATE \"C\",tgname::text COLLATE \"C\")::text FROM rows;\n").encode()
def parse_triggers(raw,stage,rels,targets):
    want=trigger_wanted(stage);rows=frame(raw,TRIGGER_CAP)
    ck(type(rows)is list and len(rows)==len(want)and type(rels)is dict and set(rels)=={"items","matches"}and all(prior.oid(v)for v in rels.values())and len(set(rels.values()))==2)
    ck(type(targets)is dict and set(targets)=={v[0]for v in wanted(stage)})
    out={}
    for x,(tab,n,fn,bits,cols,_)in zip(rows,want):
        ck(type(x)is list and len(x)==21 and x[:2]==[tab,n]and prior.oid(x[2])and type(x[3])is int and x[3]==rels[tab]and type(x[4])is int and x[4]==targets[fn][0]and type(x[5])is int and x[5]==bits and x[6]=="O"and x[7]is False and x[8]==list(cols)and x[9]is True)
        ck(all(type(v)is int and v==0 for v in x[10:14])and x[14]is False and x[15]is False and type(x[16])is int and x[16]==0 and all(v is True for v in x[17:20])and prior.digest(x[20]))
        out[n]=(x[2],x[3],x[4],x[5],tuple(x[8]),x[20])
    ck(len({v[0]for v in out.values()})==len(out));return out
def trigger_delta(b,a,prior_oids):
    ck(type(b)is dict and type(a)is dict and type(prior_oids)is frozenset and all(prior.oid(x)for x in prior_oids))
    ck(set(b)=={v[1]for v in trigger_wanted(170)} and set(a)=={v[1]for v in trigger_wanted(171)} and set(b)-set(a)=={"reserve_trade_items"} and set(a)-set(b)=={"guard_item_inventory","zz_reserve_trade_items"})
    ck(all(b[n]==a[n]for n in set(b)&set(a)))
    x,y=b["reserve_trade_items"],a["zz_reserve_trade_items"]
    ck(x[1:4]==y[1:4] and x[4]==("status",) and y[4]==() and x[0]!=y[0] and x[5]!=y[5])
    ck(not ({a[k][0]for k in set(a)-set(b)}&({v[0]for v in b.values()}|prior_oids)))
    return True
def catalog_sets():
    add={prior.fn(v[0],v[1],acl)for v in FUNS[:2]for acl in(False,True)}
    add|={prior.pub("trigger","items","guard_item_inventory"),prior.pub("trigger","matches","zz_reserve_trade_items")}
    drop={prior.pub("trigger","matches","reserve_trade_items")}
    changes={prior.fn(v[0],v[1])for v in FUNS[2:]}
    return add,drop,changes
