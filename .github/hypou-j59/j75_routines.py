"""HELD exact #187 body/ACL/trigger and swipes metadata proof.
No application routine calls, provider, worker, actual SQL or activation.
Requires exact actual186 and separately reviewed one-row bucket + remaining metadata scopes.
"""
from dataclasses import dataclass
import j61_control as old
import j61_shape as shape
import j62_policy as p
import j62_rte_evolution as evo
import j63_meta as prior
import j66_capture as c66
import j69_acl as acl70
import j74_meta as m74
import j68_raw as raw
ck=prior.ck
STAGES=(186,187)
# name, signature, argument names/types, return, definer, defaults count/deparse,
# exact unchanged/new ACL, old body or absent, new body.
FUNS=(("create_quantity_proposal","uuid[],uuid,integer,integer[]",("p_my_item_ids","p_their_item_id","p_cash_amount_cents","p_quantities"),("uuid[]","uuid","integer","integer[]"),"uuid",True,2,"0, NULL::integer[]","AUTH","9453fa35450e480a50f40eb7c94bff6f25d9e28263ac2c8daa153cd11ee637bf","8231211a4e24e752af774dfb90732889ca33be7e89c053dc62869159e2e7428e"),("reserve_trade_items","",(),(),"trigger",True,0,None,"USER","6581d80695b2d86101c438220ad303a25df69a386d245bb0d0bb1ba1777bb988","7086b322f88b6816ff9a5ce1d95010e9f47e5cd2bc9b6a24afd20c9f3352bfc5"),("enforce_item_value_lock","",(),(),"trigger",True,0,None,"FALL","1a1280a228993c5e5c0e62b91a90a94feb1507d9b29b9282846a3cb7d1dbf494","6f975dfbfeebd3817d001b9d11e04dd966b6409b2d6062e100f7bcca3f704cd8"),("soft_delete_item","uuid",("p_item_id",),("uuid",),"void",True,0,None,"AUTH","f02cc23ab1865925ca068367142ac906653ae5a40f5701357ccf4f8bbb3aa388","43efd543044e8cb2f9ce2bb62d3935c322f4f40c8a4beae4b41cc4f8352d277a"),("soft_delete_message","uuid",("p_message_id",),("uuid",),"void",True,0,None,"AUTH","c665c5922950316267a1e3af439c3502c3fb2659f6fcadf2ae87c53131e5e3eb","5f391b67772f9146f564c18cd2f0dfbcbcce3e2ae791cb4ed63249607e1084a0"),("enforce_messages_update_guard","",(),(),"trigger",True,0,None,"FALL","f7e540116335c104f0347e8f046475cc3386c31942da238dddfae555cee6edcd","60e14f86abfbe35f81b5dd9259a8b1a8ba656ab2181c37f07bc702a9517c875a"),("send_message","uuid,text,text,text",("p_conversation_id","p_content","p_message_type","p_media_url"),("uuid","text","text","text"),"public.messages",True,2,"'text'::text, NULL::text","AUTH","737f7cc79f3e43145df8f498e00a00612369c5972ce8a539ee0ef5581e510e86","27a13d993dd30ace43eeb44d0e9dfc53f1cbd061d61a926a589d4e69d7d2206d"),("validate_catalogue_fields","",(),(),"trigger",False,0,None,"USER",None,"423de64ff087ec883c85ddb9803d94c68fda1ecf36f0598f950e04d2b2af7fba"),("validate_profile_fields","",(),(),"trigger",False,0,None,"USER",None,"a0981187f87b6a80868d026be85c06a2858dbc2946e46f8f4ba81b16edd1338f"),("increment_video_view","uuid",("p_video_id",),("uuid",),"void",True,0,None,"AUTH","865a5a84c6a650c637a005f21f02a0bad7254633587e72198b80fa594b4dd474","5d23184e6afb77d8c315bcbab4608da1099b435898e0b44e65368752e0dd6978"),("register_device_token","text,text",("p_token","p_platform"),("text","text"),"void",True,0,None,"AUTH","8bf86b9d13bf694160a8283d02a4e9f8648cba6343b753d3cf9e4b6723133132","823b7f2e8cabad8f31ec3ee0ba3497914467110ffb1c557860b128ec5fa2ac99"),("enqueue_account_deletion","uuid",("p_user_id",),("uuid",),"void",True,0,None,"OWN","04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528","f89e128efd0717b999e7641155cd37fe0767dffd821b88486455b5eba79a00e6"))

def stage_ok(stage):ck(type(stage)is int and stage in STAGES)
def sig(v):return v[0]+"("+v[1]+")"
def wanted(stage):stage_ok(stage);return tuple(v for v in FUNS if stage==187 or v[9]is not None)
def body(v,stage):stage_ok(stage);return v[9 if stage==186 else 10]
def rights(v):return m74.ROLESETS[v[8]]
def function_gate(v):
    n,_,names,ins,ret,sec,df,*_=v
    d=c66.function_shape(sig(v),names,ins,ret,False,"plpgsql","v",df)
    if not sec:d=m74.once(d," AND p.prosecdef AND "," AND NOT p.prosecdef AND ")
    if not ins:
        d=m74.once(d,"p.proargnames=ARRAY[]::text[]","p.proargnames IS NULL")
        d=m74.once(d,"ARRAY(SELECT x FROM unnest(p.proargtypes::oid[])x)=ARRAY[]::oid[]","p.proargtypes=''::oidvector")
    return d
def effective(v):
    roles=rights(v);ref=shape.lit("public."+sig(v))+"::regprocedure::oid";out=[]
    for role in ("public","anon","authenticated","service_role"):
        want=str((role.upper()if role=="public"else role)in roles).lower()
        out.extend(("has_function_privilege("+shape.lit(role)+"::name,"+ref+",'EXECUTE') IS "+want,"has_function_privilege("+shape.lit(role)+"::name,"+ref+",'EXECUTE WITH GRANT OPTION') IS false"))
    for role in ("anon","authenticated"):
        extra=" OR has_function_privilege(r.oid,"+ref+",'EXECUTE') IS DISTINCT FROM false"if role not in roles else ""
        out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+shape.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+ref+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+extra+"))")
    return tuple(out)
def function_gates(stage):
    stage_ok(stage);out=[]
    for v in FUNS:
        exists=v in wanted(stage)
        out.append("(SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname="+shape.lit(v[0])+")="+str(int(exists)))
        if exists:out.extend((function_gate(v),shape.exact_function_acl(sig(v),rights(v)),*effective(v)))
        else:out.append("to_regprocedure("+shape.lit("public."+sig(v))+") IS NULL")
    return tuple(out)
TARGET_CAP=65536
def targets_sql(stage):
    vals=",".join("("+str(i)+","+shape.lit("public."+sig(v))+")"for i,v in enumerate(wanted(stage)))
    return ("WITH want(i,sig) AS (VALUES "+vals+"), rows AS (SELECT w.i,p.* FROM want w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) "
 "SELECT json_agg(json_build_array(r.i,r.oid::bigint,r.proowner::bigint,r.prosecdef,encode(sha256(convert_to(r.prosrc,'UTF8')),'hex'),"
 "encode(sha256(convert_to((to_jsonb(r)-'i'-'oid'-'prosrc'-'proargdefaults')::text,'UTF8')),'hex'),r.proargdefaults::text,pg_get_expr(r.proargdefaults,0,true),r.proacl::text,"
 "(SELECT json_agg(json_build_array(a.name,a.grantor,a.privilege_type,a.is_grantable) ORDER BY a.name COLLATE \"C\",a.grantor COLLATE \"C\",a.privilege_type COLLATE \"C\",a.is_grantable) FROM (SELECT CASE WHEN x.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(x.grantee)::text END name,pg_get_userbyid(x.grantor)::text grantor,x.privilege_type,x.is_grantable FROM aclexplode(r.proacl)x) a)) ORDER BY r.i)::text FROM rows r;\n").encode()
def const(n,t,value):
    ck(isinstance(n,p.Node)and n.tag=="CONST"and p.fieldset(n)=={"consttype","consttypmod","constcollid","constlen","constbyval","constisnull","location","constvalue"})
    d={k:p.field(n,k)for k in p.fieldset(n)-{"constvalue"}}
    ck(d["consttype"]==str(t)and d["consttypmod"]=="-1"and d["location"]=="@source-offset"and d["constcollid"]==("100"if t==25 else"0"))
    if value is None:
        ck(t in(25,1007)and d["constlen"]=="-1"and d["constbyval"]=="false"and d["constisnull"]=="true"and p.field(n,"constvalue")=="<>");return
    ck(d["constisnull"]=="false")
    cv=tuple(v for k,v in n.fields if k==":constvalue");ck(len(cv)==1 and len(cv[0])==2 and isinstance(cv[0][1],p.Group)and cv[0][1].bracket=="[")
    if t==23:
        ck(value==0 and d["constlen"]=="4"and d["constbyval"]=="true"and cv[0][0]=="4"and cv[0][1].values==("0",)*8)
    else:
        ck(t==25 and value=="text"and d["constlen"]=="-1"and d["constbyval"]=="false"and cv[0][0]=="8"and cv[0][1].values==("32","0","0","0","116","101","120","116"))
def defaults(v,rawtext,deparse):
    ck(deparse==v[7])
    if not v[6]:ck(rawtext is None);return None
    ck(type(rawtext)is str and 0<len(rawtext)<=8192 and v[6]==2)
    n=p.parse_node("{DEFAULTLIST :args "+rawtext+"}");ck(p.fieldset(n)=={"args"});a,b=evo.listof(p.field(n,"args"))
    if v[0]=="create_quantity_proposal":const(a,23,0);const(b,1007,None)
    elif v[0]=="send_message":const(a,25,"text");const(b,25,None)
    else:ck(False)
    return n
def parse_targets(frame,stage,owner):
    want=wanted(stage);ck(prior.oid(owner));rows=p.frame(frame,TARGET_CAP);ck(type(rows)is list and len(rows)==len(want));out={}
    for i,(x,v)in enumerate(zip(rows,want)):
        ck(type(x)is list and len(x)==10 and type(x[0])is int and x[0]==i and prior.oid(x[1])and x[2]==owner and x[3]is v[5]and x[4]==body(v,stage)and prior.digest(x[5]))
        df=defaults(v,x[6],x[7]);ck(type(x[8])is str and 0<len(x[8])<=8192)
        rows=[[r,"postgres","EXECUTE",False]for r in sorted(rights(v))]
        ck(type(x[9])is list and all(type(q)is list and len(q)==4 and q[3]is False for q in x[9])and x[9]==rows)
        out[v[0]]=(x[1],x[2],x[3],x[4],x[5],df,x[7],x[8],tuple(tuple(q)for q in x[9]))
    ck(len({x[0]for x in out.values()})==len(out));return out
NEW_FUNS={"validate_catalogue_fields","validate_profile_fields"}
def target_delta(b,a):
    ck(type(b)is dict and type(a)is dict and set(b)=={v[0]for v in wanted(186)}and set(a)=={v[0]for v in FUNS}and set(a)-set(b)==NEW_FUNS)
    for n,x in b.items():
        y=a[n];ck(type(x)is tuple and type(y)is tuple and len(x)==len(y)==9 and x[:3]==y[:3]and x[3]!=y[3]and x[4:]==y[4:])
    ck(not {a[n][0]for n in NEW_FUNS}&{x[0]for x in b.values()})
    return True
TABLES=("matches","messages","ratings","swipes")
def rights_table(t,stage):
    stage_ok(stage);ck(t in TABLES);owners=dict(shape.OWNER_ROLES)
    if t=="matches":
        r=tuple(x for x in shape.ALL_PRIVS if x not in (("INSERT","DELETE")if stage==186 else("INSERT","DELETE","UPDATE")))
        return dict(owners,anon=r,authenticated=r)
    if t=="ratings":
        r=shape.ALL_PRIVS if stage==186 else tuple(x for x in shape.ALL_PRIVS if x not in("UPDATE","DELETE"));return dict(owners,anon=r,authenticated=r)
    if t=="swipes":return dict(owners,anon=shape.ALL_PRIVS,authenticated=shape.ALL_PRIVS)
    old=acl70.table_rights(170);rows=old if stage==186 else old-{acl70.grant("anon","INSERT")}
    return {role:tuple(sorted(p for r,_,p,_ in rows if r==role))for role in acl70.ROLE_ORDER}
def message_col_rights(stage,name):
    stage_ok(stage);ck(type(name)is str and bool(name))
    before=acl70.col_rights(name,170)
    if stage==187 and name in acl70.INSERT_COLS:
        ck(before==frozenset((acl70.grant("authenticated","INSERT"),)))
        return frozenset()
    return before
def effective_messages187():
    # Table-level REVOKE INSERT removes corresponding column grants as well.
    # Both direct identities and every role they can SET must now be denied.
    return (
        "NOT EXISTS(SELECT 1 FROM pg_attribute a CROSS JOIN (VALUES ('anon'::name),('authenticated'::name)) c(r) WHERE a.attrelid='public.messages'::regclass AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege(c.r,a.attrelid,a.attnum,'INSERT') IS DISTINCT FROM false OR has_column_privilege(c.r,a.attrelid,a.attnum,'INSERT WITH GRANT OPTION') IS DISTINCT FROM false))",
        "NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r CROSS JOIN pg_attribute a WHERE c.rolname IN ('anon','authenticated') AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND a.attrelid='public.messages'::regclass AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege(r.oid,a.attrelid,a.attnum,'INSERT') IS DISTINCT FROM false OR has_column_privilege(r.oid,a.attrelid,a.attnum,'INSERT WITH GRANT OPTION') IS DISTINCT FROM false))",
    )
def table_gates(stage):
    out=[]
    for t in TABLES:
        rs=rights_table(t,stage);out.append(shape.exact_table_acl(t,rs));ref=shape.lit("public."+t)+"::regclass::oid"
        for role in ("PUBLIC","anon","authenticated","service_role"):
            for priv in shape.ALL_PRIVS:
                actor=shape.lit(role.lower())+"::name";want=str(priv in rs.get(role,())).lower()
                out.extend(("has_table_privilege("+actor+","+ref+","+shape.lit(priv)+") IS "+want,"has_table_privilege("+actor+","+ref+","+shape.lit(priv+" WITH GRANT OPTION")+") IS false"))
                if role in ("anon","authenticated") and want=="false":
                    out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+shape.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_table_privilege(r.oid,"+ref+","+shape.lit(priv)+") IS DISTINCT FROM false OR has_table_privilege(r.oid,"+ref+","+shape.lit(priv+" WITH GRANT OPTION")+") IS DISTINCT FROM false))")
    if stage==187:out.extend(effective_messages187())
    return tuple(out)
TABLE_CAP=65536
TABLE_SQL=("WITH wanted(n) AS (VALUES "+",".join("("+shape.lit(t)+")"for t in TABLES)+"), rows AS (SELECT c.* FROM wanted w JOIN pg_class c ON c.relname=w.n JOIN pg_namespace n ON n.oid=c.relnamespace AND n.nspname='public') "
 "SELECT json_agg(json_build_array(r.relname::text,r.oid::bigint,r.relowner::bigint,r.relkind::text,r.relrowsecurity,r.relforcerowsecurity,encode(sha256(convert_to((to_jsonb(r)-'relacl')::text,'UTF8')),'hex'),r.relacl::text,"
 "(SELECT json_agg(json_build_array(a.n,a.g,a.privilege_type,a.is_grantable) ORDER BY a.n COLLATE \"C\",a.g COLLATE \"C\",a.privilege_type COLLATE \"C\",a.is_grantable) FROM (SELECT CASE WHEN x.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(x.grantee)::text END n,pg_get_userbyid(x.grantor)::text g,x.privilege_type,x.is_grantable FROM aclexplode(r.relacl)x) a),"
 "(SELECT json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attisdropped,a.attacl::text,encode(sha256(convert_to(to_jsonb(a)::text,'UTF8')),'hex'),COALESCE((SELECT json_agg(json_build_array(z.n,z.g,z.privilege_type,z.is_grantable) ORDER BY z.n COLLATE \"C\",z.g COLLATE \"C\",z.privilege_type COLLATE \"C\",z.is_grantable) FROM (SELECT CASE WHEN x.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(x.grantee)::text END n,pg_get_userbyid(x.grantor)::text g,x.privilege_type,x.is_grantable FROM aclexplode(a.attacl)x) z),'[]'::json),encode(sha256(convert_to((to_jsonb(a)-'attacl')::text,'UTF8')),'hex')) ORDER BY a.attnum) FROM pg_attribute a WHERE a.attrelid=r.oid AND a.attnum>0)) ORDER BY r.relname::text COLLATE \"C\")::text FROM rows r;\n").encode()
def parse_tables(frame,stage,owner):
    stage_ok(stage);ck(prior.oid(owner));rows=p.frame(frame,TABLE_CAP);ck(type(rows)is list and len(rows)==4);out={}
    for x,t in zip(rows,TABLES):
        ck(type(x)is list and len(x)==10 and x[0]==t and prior.oid(x[1])and x[2]==owner and x[3]=="r"and x[4]is True and x[5]is False and prior.digest(x[6])and type(x[7])is str and bool(x[7]))
        rights=rights_table(t,stage);want=[[r,"postgres",v,False]for r in sorted(rights)for v in sorted(rights[r])]
        ck(type(x[8])is list and all(type(q)is list and len(q)==4 and q[3]is False for q in x[8])and x[8]==want)
        cols=[];names=set()
        ck(type(x[9])is list and 1<=len(x[9])<=128)
        for i,q in enumerate(x[9],1):
            ck(type(q)is list and len(q)==10 and prior.digest(q[9]) and type(q[0])is int and q[0]==i and type(q[1])is str and bool(q[1])and q[1]not in names and prior.oid(q[2])and type(q[3])is int and type(q[4])is int and q[5]is False and prior.digest(q[7]))
            expected=message_col_rights(stage,q[1])if t=="messages"else frozenset()
            ck((q[6]is None)is(not expected)and acl70.acl(q[8])==expected)
            names.add(q[1]);cols.append((*q[:8],tuple(tuple(z)for z in q[8]),q[9]))
        if t=="messages":ck(acl70.INSERT_COLS|{"read_at"}<=names)
        if t=="swipes":ck(tuple(q[1:5]for q in cols)==(("id",2950,-1,0),("swiper_id",2950,-1,0),("item_id",2950,-1,0),("direction",25,-1,100),("created_at",1184,-1,0)))
        out[t]=(x[1],x[2],x[6],x[7],tuple(tuple(q)for q in x[8]),tuple(cols))
    ck(len({x[0]for x in out.values()})==4);return out
def table_delta(b,a):
    ck(type(b)is dict and type(a)is dict and set(b)==set(a)==set(TABLES))
    for n,x in b.items():
        y=a[n];ck(type(x)is tuple and type(y)is tuple and len(x)==len(y)==6 and x[:3]==y[:3])
        if n!="messages":ck(x[5]==y[5])
        else:
            bx,ay=x[5],y[5];ck(type(bx)is tuple and type(ay)is tuple and len(bx)==len(ay))
            seen=set()
            for u,v in zip(bx,ay):
                ck(type(u)is tuple and type(v)is tuple and len(u)==len(v)==10 and u[:6]==v[:6]and u[9]==v[9]and prior.digest(u[9]))
                if u[1] in acl70.INSERT_COLS:
                    ck(u[1]not in seen and type(u[6])is str and bool(u[6])and v[6]is None and u[7]!=v[7]and prior.digest(u[7])and prior.digest(v[7]))
                    ck(u[8]==(acl70.grant("authenticated","INSERT"),)and v[8]==());seen.add(u[1])
                else:ck(u==v)
            ck(seen==acl70.INSERT_COLS)
        changed=n!="swipes";ck((x[3]!=y[3])is changed and (x[4]!=y[4])is changed)
    return True

TRIGGER_NAMES={"items":"validate_catalogue_fields","wishlist_items":"validate_catalogue_fields","user_categories":"validate_catalogue_fields","ratings":"validate_catalogue_fields","profiles":"validate_profile_fields"}
TRIGGER_CAP=32768
TRIGGER_RELS_SQL=("SELECT json_agg(json_build_array(c.relname::text,c.oid::bigint,c.relowner::bigint,c.relkind::text,c.relrowsecurity,c.relforcerowsecurity) ORDER BY c.relname::text COLLATE \"C\")::text FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relname IN ("+",".join(shape.lit(t)for t in sorted(TRIGGER_NAMES))+");\n").encode()
TRIGGER_SQL=b"""SELECT COALESCE(json_agg(json_build_array(c.relname::text,t.tgname::text,t.oid::bigint,t.tgrelid::bigint,t.tgfoid::bigint,t.tgtype,t.tgenabled::text,t.tgisinternal,t.tgattr::smallint[],t.tgqual IS NULL,t.tgparentid::bigint,t.tgconstrrelid::bigint,t.tgconstrindid::bigint,t.tgconstraint::bigint,t.tgdeferrable,t.tginitdeferred,t.tgnargs,t.tgargs=decode('','hex'),t.tgoldtable IS NULL,t.tgnewtable IS NULL,encode(sha256(convert_to(to_jsonb(t)::text,'UTF8')),'hex')) ORDER BY c.relname::text COLLATE "C",t.tgname::text COLLATE "C"),'[]'::json)::text FROM pg_trigger t JOIN pg_class c ON c.oid=t.tgrelid JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND t.tgname IN ('validate_catalogue_fields','validate_profile_fields');
"""
def parse_trigger_rels(frame,owner,items,profiles,ratings):
    rows=p.frame(frame,TRIGGER_CAP);ck(type(rows)is list and len(rows)==len(TRIGGER_NAMES));out={}
    for x,n in zip(rows,sorted(TRIGGER_NAMES)):
        ck(type(x)is list and len(x)==6 and x[0]==n and prior.oid(x[1])and x[2]==owner and x[3]=="r"and x[4]is True and x[5]is False);out[n]=x[1]
    ck(len(set(out.values()))==5 and out["items"]==items and out["profiles"]==profiles and out["ratings"]==ratings);return out
def parse_triggers(frame,stage,rels,targets):
    stage_ok(stage);rows=p.frame(frame,TRIGGER_CAP);ck(type(rows)is list and len(rows)==(5 if stage==187 else 0)and set(rels)==set(TRIGGER_NAMES))
    out={}
    if stage==186:return out
    for x,n in zip(rows,sorted(TRIGGER_NAMES)):
        f=TRIGGER_NAMES[n]
        ck(type(x)is list and len(x)==21 and x[:2]==[n,f]and prior.oid(x[2])and x[3]==rels[n]and x[4]==targets[f][0]and type(x[5])is int and x[5]==23 and x[6]=="O"and x[7]is False and x[8]==[]and x[9]is True)
        ck(all(type(y)is int and y==0 for y in x[10:14])and x[14]is False and x[15]is False and type(x[16])is int and x[16]==0 and all(y is True for y in x[17:20])and prior.digest(x[20]))
        out[n]=tuple(x)
    ck(len({v[2]for v in out.values()})==5);return out
SWIPE_KEY=("public","swipes","Users can update own swipes")
def parse_swipe(pol,stage,tables,uid,role):
    stage_ok(stage);ck(type(pol)is dict and prior.oid(uid)and prior.oid(role))
    if stage==186:ck(SWIPE_KEY not in pol);return None
    x=pol[SWIPE_KEY]
    ck(type(x)is tuple and len(x)==9 and prior.oid(x[0])and x[1]==tables["swipes"][0]and x[2]=="w"and x[3]is True and x[4]==[role]and x[5]==x[6]and x[7]==x[8])
    ck(m74.deparse_tokens(x[5])==m74.deparse_tokens("(auth.uid() = swiper_id)"))
    a,b=m74.uuid_eq(x[7]);p.uid_node(a,uid,2950);evo.var(b,1,evo.Col(2,"swiper_id",2950,"uuid",-1,0))
    return x
SCOPE=(
 "current_user='postgres' AND session_user='postgres' AND current_setting('session_replication_role')='origin' AND current_setting('standard_conforming_strings')='on'",
 "NOT EXISTS(SELECT 1 FROM public.items) AND NOT EXISTS(SELECT 1 FROM public.profiles) AND NOT EXISTS(SELECT 1 FROM public.wishlist_items) AND NOT EXISTS(SELECT 1 FROM public.user_categories) AND NOT EXISTS(SELECT 1 FROM public.ratings) AND NOT EXISTS(SELECT 1 FROM public.matches) AND NOT EXISTS(SELECT 1 FROM public.messages) AND NOT EXISTS(SELECT 1 FROM public.swipes)",
 "NOT EXISTS(SELECT 1 FROM auth.users) AND NOT EXISTS(SELECT 1 FROM storage.objects) AND NOT EXISTS(SELECT 1 FROM public.background_jobs)",
)
@dataclass(frozen=True)
class Receipt:
    stage:int
    owner:int
    targets:dict
    tables:dict
    trigger_rels:dict
    triggers:dict
    swipe:object
def labels(stage):stage_ok(stage);return ("j75_routine_scope","j75_routine_gates","j75_routine_rows","j75_table_acl_gates","j75_table_acl_rows","j75_validation_relations","j75_validation_triggers","j75_swipe_policy")
def capture(s,stage,pol,uid,role,owner,items,profiles,emit):
    stage_ok(stage);ck(all(prior.oid(x)for x in(owner,items,profiles,uid,role)))
    s.write(old.SCOPE);emit("j75_routine_scope");old.scalar(s,prior.bool_sql(SCOPE))
    emit("j75_routine_gates");old.scalar(s,prior.bool_sql(function_gates(stage)))
    emit("j75_routine_rows");s.write(targets_sql(stage));targets=parse_targets(s.line(TARGET_CAP),stage,owner)
    emit("j75_table_acl_gates");old.scalar(s,prior.bool_sql(table_gates(stage)))
    emit("j75_table_acl_rows");s.write(TABLE_SQL);tables=parse_tables(s.line(TABLE_CAP),stage,owner)
    emit("j75_validation_relations");s.write(TRIGGER_RELS_SQL);rels=parse_trigger_rels(s.line(TRIGGER_CAP),owner,items,profiles,tables["ratings"][0])
    emit("j75_validation_triggers");s.write(TRIGGER_SQL);triggers=parse_triggers(s.line(TRIGGER_CAP),stage,rels,targets)
    emit("j75_swipe_policy");swipe=parse_swipe(pol,stage,tables,uid,role)
    s.write(old.RESTORE);return Receipt(stage,owner,targets,tables,rels,triggers,swipe)
def delta(b,a,prior_policy_oids,prior_trigger_oids,prior_target_oids):
    ck(isinstance(b,Receipt)and isinstance(a,Receipt)and(b.stage,a.stage)==STAGES and a.owner==b.owner and a.trigger_rels==b.trigger_rels)
    ck(target_delta(b.targets,a.targets)is True and table_delta(b.tables,a.tables)is True and b.triggers=={} and set(a.triggers)==set(TRIGGER_NAMES)and b.swipe is None and type(a.swipe)is tuple and len(a.swipe)==9)
    ck(type(prior_policy_oids)is frozenset and type(prior_trigger_oids)is frozenset and type(prior_target_oids)is frozenset)
    ck(a.swipe[0]not in prior_policy_oids and not {x[2]for x in a.triggers.values()}&prior_trigger_oids and not {a.targets[n][0]for n in NEW_FUNS}&prior_target_oids)
    return True
def catalog_sets():
    add={prior.fn(v[0],v[1],acl)for v in FUNS if v[0]in NEW_FUNS for acl in(False,True)}
    add|={("trigger","public",t,n)for t,n in TRIGGER_NAMES.items()}|{("policy",)+SWIPE_KEY}
    change={prior.fn(v[0],v[1])for v in FUNS if v[0]not in NEW_FUNS}|{("relation","public",t,"")for t in TABLES if t!="swipes"}
    change|={("column","public","messages",name)for name in acl70.INSERT_COLS}
    ck(len(add)==10 and len(change)==18);return add,set(),change
