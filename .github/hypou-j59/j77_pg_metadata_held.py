"""Held J77 PG17.12 metadata/ACL adapter. No session, execution, network,
provider, app routine or client role invocation. Queries are bounded source
strings for a separately approved disposable metadata runner only.
"""
import json,re,hashlib
import j77_typed_held as m
import j62_policy as p
import j62_rte_evolution as evo
import j68_raw as raw
import j75_routines as prev
ck=m.ck
CAP=262144
F_DEFAULT=m.grants(("PUBLIC","postgres"),("EXECUTE",))
T_DEFAULT=m.grants(("postgres",),m.ALL)
N_DEFAULT=m.grants(("postgres",),("CREATE","USAGE"))
PRIVATE_PIN=m.default_digest(F_DEFAULT,T_DEFAULT)
PRIVATE_DEFAULTS=m.Defaults(F_DEFAULT,T_DEFAULT,PRIVATE_PIN)
PUBROLE=("postgres","anon","authenticated","service_role")
PRIVATE_NAMES=("has_role","is_staff","is_user_suspended","limit_signup","users_blocked")
def equal(a,b):
    if type(a)is not type(b):return False
    if type(a)in(list,tuple):return len(a)==len(b)and all(equal(x,y)for x,y in zip(a,b))
    return a==b
def stage_ok(stage):ck(type(stage)is int and 188<=stage<=199)
def lit(s):
    ck(type(s)is str and "\x00"not in s)
    return "'"+s.replace("'","''")+"'"
def frame(b,cap=CAP):
    ck(type(b)is bytes and 2<=len(b)<=cap and b.endswith(b"\n")and b.count(b"\n")==1)
    return json.loads(b)
def enc(q):return (q+";\n").encode("utf-8")
def acl_sql(expr):
    return ("COALESCE((SELECT json_agg(json_build_array(z.n,z.g,z.privilege_type,z.is_grantable) ORDER BY z.n COLLATE \"C\",z.g COLLATE \"C\",z.privilege_type COLLATE \"C\",z.is_grantable)"
            " FROM (SELECT CASE WHEN x.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(x.grantee)::text END n,pg_get_userbyid(x.grantor)::text g,x.privilege_type,x.is_grantable FROM aclexplode("+expr+") x) z),'[]'::json)")
def digest_sql(expr):return "encode(sha256(convert_to(("+expr+")::text,'UTF8')),'hex')"
def acl(x,kind):
    ck(type(x)is list and all(type(v)is list and len(v)==4 for v in x));a=tuple(tuple(v)for v in x);ck(m.acl_ok(a,kind));return a
def name_oid(x):
    ck(type(x)is dict and set(x)=={"owner","public","private","app_role","messages","auth_uid","blocked"})
    ck(all(m.oid(x[k])for k in ("owner","public","app_role","messages","auth_uid")))
    ck((x["private"]is None)==(x["blocked"]is None))
    if x["private"]is not None:ck(m.oid(x["private"])and x["private"]!=x["public"]and m.oid(x["blocked"])and x["blocked"]!=x["auth_uid"])
    return x
DEFAULT_SQL=enc("WITH k AS (SELECT 'postgres'::regrole::oid owner_oid,to_regnamespace('private')::oid private_oid,'public'::regnamespace::oid public_oid) SELECT json_build_array(k.owner_oid::bigint,k.private_oid::bigint,k.public_oid::bigint,"
    "(SELECT COALESCE(json_agg(json_build_array(CASE WHEN d.defaclnamespace=0 THEN 'global' WHEN d.defaclnamespace=k.public_oid THEN 'public' ELSE 'private' END,d.defaclobjtype::text,d.defaclrole::bigint,"+acl_sql("d.defaclacl")+","+digest_sql("to_jsonb(d)")+") ORDER BY d.defaclnamespace,d.defaclobjtype),'[]'::json) FROM pg_default_acl d WHERE d.defaclrole=k.owner_oid AND d.defaclnamespace IN (0,k.public_oid,k.private_oid) AND d.defaclobjtype IN ('f','r','n')),"
    +acl_sql("acldefault('f',k.owner_oid)")+","+acl_sql("acldefault('r',k.owner_oid)")+","+acl_sql("acldefault('n',k.owner_oid)")+","
    "(SELECT count(*) FROM pg_default_acl d WHERE d.defaclnamespace=k.private_oid))::text FROM k")
def parse_defaults(b,stage,oids):
    stage_ok(stage);o=name_oid(oids);x=frame(b,8192)
    ck(type(x)is list and len(x)==8 and equal(x[:3],[o["owner"],o["private"],o["public"]])and (o["private"]is None)is(stage==188))
    ck(type(x[3])is list and len(x[3])==2)
    grants=[]
    for row,kind in zip(x[3],("f","r")):
        ck(type(row)is list and len(row)==5 and equal(row[:3],["public",kind,o["owner"]])and m.sha(row[4]))
        expect=m.grants(PUBROLE,("EXECUTE",)if kind=="f"else m.ALL)
        ck(acl(row[3],"t"if kind=="r"else kind)==expect);grants.append((row[0],row[1],row[2],expect,row[4]))
    ck(acl(x[4],"f")==F_DEFAULT and acl(x[5],"t")==T_DEFAULT and acl(x[6],"n")==N_DEFAULT)
    ck(type(x[7])is int and x[7]==0)
    m.check_defaults(PRIVATE_DEFAULTS,PRIVATE_PIN)
    return (PRIVATE_DEFAULTS,tuple(grants))
TYPE_BUILTIN={"uuid":2950,"text":25,"integer":23,"boolean":16,"uuid[]":2951,"integer[]":1007,"trigger":2279,"void":2278,"record":2249,"bigint":20,"jsonb":3802,"timestamptz":1184}
def type_oid(n,o):
    if n=="public.app_role":return o["app_role"]
    if n=="public.messages":return o["messages"]
    ck(n in TYPE_BUILTIN);return TYPE_BUILTIN[n]
def signature(n,s):return n+"("+s["signature"]+")"
def routine_sql(stage):
    stage_ok(stage);spec=m.expected(stage);names=sorted(spec)
    wanted=",".join("("+str(i)+","+lit(signature(n,spec[n]))+")"for i,n in enumerate(names))
    return enc("WITH wanted(i,sig) AS (VALUES "+wanted+"), rows AS (SELECT w.i,n.oid nsp,p.* FROM wanted w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig) JOIN pg_namespace n ON n.oid=p.pronamespace) "
        "SELECT json_agg(json_build_array(r.i,r.oid::bigint,r.nsp::bigint,r.proowner::bigint,r.proname::text,r.proretset,r.prorettype::bigint,r.pronargs,r.pronargdefaults,r.proargtypes::oid[]::bigint[],r.proallargtypes::bigint[],CASE WHEN r.proargmodes IS NULL THEN NULL ELSE ARRAY(SELECT x::text FROM unnest(r.proargmodes)x) END,r.proargnames,r.prokind::text,l.lanname::text,r.provolatile::text,r.prosecdef,r.proisstrict,r.proleakproof,r.proparallel::text,r.procost::text,r.prorows::text,r.provariadic::bigint,r.prosupport::oid::bigint,r.protrftypes,r.probin,r.prosqlbody::text,r.proconfig,octet_length(convert_to(r.prosrc,'UTF8')),"+digest_sql("r.prosrc")+",r.proargdefaults::text,pg_get_expr(r.proargdefaults,0,true),r.proacl IS NULL,"+acl_sql("r.proacl")+","+digest_sql("to_jsonb(r)-'i'-'nsp'-'oid'-'prosrc'-'proacl'-'prolang'-'provolatile'-'prosecdef'-'proconfig'")+","
        "(SELECT count(*) FROM pg_proc p WHERE p.pronamespace=r.nsp AND p.proname=r.proname)) ORDER BY r.i)::text FROM rows r JOIN pg_language l ON l.oid=r.prolang")
def parse_defaults_expr(n,rawtext,deparse,s):
    want=tuple(s["defaults"])
    if not want:ck(rawtext is None and deparse is None);return ()
    ck(type(rawtext)is str and 2<=len(rawtext.encode())<=8192)
    if n in ("public.send_message","public.create_quantity_proposal"):
        name=n.split(".",1)[1];v=[v for v in prev.FUNS if v[0]==name];ck(len(v)==1);prev.defaults(v[0],rawtext,deparse);return want
    ck(n=="public.join_waitlist"and want==("NULL::text",)and deparse=="NULL::text")
    node=p.parse_node("{DEFAULTLIST :args "+rawtext+"}")
    ck(p.fieldset(node)=={"args"});v,=evo.listof(p.field(node,"args"));prev.const(v,25,None)
    return want
def parse_routines(b,stage,oids):
    stage_ok(stage);o=name_oid(oids);spec=m.expected(stage);x=frame(b)
    ck(type(x)is list and len(x)==len(spec));out=[]
    for i,(row,n)in enumerate(zip(x,sorted(spec))):
        s=spec[n];nm=n.split(".",1)[1];ns=n.split(".",1)[0];nt=o[ns]
        ck(type(row)is list and len(row)==36 and type(row[0])is int and row[0]==i and m.oid(row[1])and type(row[2])is int and row[2]==nt and type(row[3])is int and row[3]==o["owner"]and row[4]==nm)
        args=s["signature"].split(",")if s["signature"]else[];types=[type_oid(v,o)for v in args];outs=s["out"];outtypes=[type_oid(v,o)for _,v in outs]
        ck(row[5]is bool(outs)and type(row[6])is int and row[6]==type_oid(s["result"],o)and type(row[7])is int and row[7]==len(args) and type(row[8])is int and row[8]==len(s["defaults"]))
        ck(type(row[9])is list and row[9]==types and all(type(t)is int for t in row[9]))
        ck(equal(row[10],types+outtypes if outs else None)and row[11]==(["i"]*len(types)+["t"]*len(outs)if outs else None))
        names=s["argnames"]+[v[0]for v in outs];ck(row[12]==(names if names else None))
        ck(row[13:16]==["f",s["language"],s["volatile"]]and row[16]is s["definer"]and row[17]is False and row[18]is False and row[19:22]==["u","100","1000"if outs else"0"])
        ck(type(row[22])is int and row[22]==0 and type(row[23])is int and row[23]==0 and row[24]is None and row[25]is None and row[26]is None and row[27]==s["configuration"])
        ck(type(row[28])is int and row[28]==s["bodyBytes"]and row[29]==s["bodySHA256"])
        defs=parse_defaults_expr(n,row[30],row[31],s);ck(row[32]is False);rights=acl(row[33],"f")
        ck(rights==(m.prior_acl(n,stage)if n in m.BODY else m.new_acl(n,PRIVATE_DEFAULTS)))
        ck(m.sha(row[34])and type(row[35])is int and row[35]==1)
        r=m.Routine(row[1],n,s["signature"],tuple(s["argnames"]),s["result"],defs,tuple(tuple(v)for v in outs),s["language"],s["volatile"],s["definer"],tuple(s["configuration"]),row[28],row[29],"postgres","f",row[5],row[17],row[18],row[19],100,1000 if outs else 0,row[34],rights)
        m.routine(r);out.append((n,r))
    ck(len({r.oid for _,r in out})==len(out))
    if stage>=189:ck(dict(out)["private.users_blocked"].oid==o["blocked"])
    return tuple(out)
def effective_routines(stage):
    stage_ok(stage);out=[];spec=m.expected(stage)
    for n in sorted(spec):
        ref=lit(signature(n,spec[n]))+"::regprocedure::oid"
        rights=m.prior_acl(n,stage)if n in m.BODY else m.new_acl(n,PRIVATE_DEFAULTS)
        roles={a[0]for a in rights}
        for name in ("public","anon","authenticated","service_role"):
            role=name.upper()if name=="public"else name;v=str(role in roles).lower();q=lit(name)+"::name"
            out.append("has_function_privilege("+q+","+ref+",'EXECUTE') IS "+v)
            out.append("has_function_privilege("+q+","+ref+",'EXECUTE WITH GRANT OPTION') IS false")
        for role in ("anon","authenticated"):
            extra=" OR has_function_privilege(r.oid,"+ref+",'EXECUTE') IS DISTINCT FROM false"if role not in roles else""
            out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+ref+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+extra+"))")
        out.append("has_function_privilege('postgres'::name,"+ref+",'EXECUTE') IS true")
    return tuple(out)
def schema_scope(stage):
    stage_ok(stage)
    if stage==188:return ("to_regnamespace('private') IS NULL",)
    ns="'private'::regnamespace::oid";tab="'private.signup_limits'::regclass::oid"
    out=["NOT EXISTS(SELECT 1 FROM private.signup_limits)"]
    for role in ("public","anon","authenticated","service_role"):
        a=lit(role)+"::name";out.extend(("has_schema_privilege("+a+","+ns+",'USAGE') IS "+str(role!="public").lower(),"has_schema_privilege("+a+","+ns+",'USAGE WITH GRANT OPTION') IS false","has_schema_privilege("+a+","+ns+",'CREATE') IS false","has_schema_privilege("+a+","+ns+",'CREATE WITH GRANT OPTION') IS false"))
        for right in m.ALL:
            out.append("has_table_privilege("+a+","+tab+","+lit(right)+") IS false")
            out.append("has_table_privilege("+a+","+tab+","+lit(right+" WITH GRANT OPTION")+") IS false")
        for right in ("INSERT","UPDATE","REFERENCES","SELECT"):
            out.append("NOT EXISTS(SELECT 1 FROM pg_attribute a WHERE a.attrelid="+tab+" AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege("+lit(role)+"::name,a.attrelid,a.attnum,"+lit(right)+") IS DISTINCT FROM false OR has_column_privilege("+lit(role)+"::name,a.attrelid,a.attnum,"+lit(right+" WITH GRANT OPTION")+") IS DISTINCT FROM false))")
    for role in ("anon","authenticated"):
        for right in m.ALL:
            out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_table_privilege(r.oid,"+tab+","+lit(right)+") IS DISTINCT FROM false OR has_table_privilege(r.oid,"+tab+","+lit(right+" WITH GRANT OPTION")+") IS DISTINCT FROM false))")
        for right in ("INSERT","UPDATE","REFERENCES","SELECT"):
            out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r CROSS JOIN pg_attribute a WHERE c.rolname="+lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND a.attrelid="+tab+" AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege(r.oid,a.attrelid,a.attnum,"+lit(right)+") IS DISTINCT FROM false OR has_column_privilege(r.oid,a.attrelid,a.attnum,"+lit(right+" WITH GRANT OPTION")+") IS DISTINCT FROM false))")
        out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_schema_privilege(r.oid,"+ns+",'CREATE') IS DISTINCT FROM false OR has_schema_privilege(r.oid,"+ns+",'CREATE WITH GRANT OPTION') IS DISTINCT FROM false OR has_schema_privilege(r.oid,"+ns+",'USAGE WITH GRANT OPTION') IS DISTINCT FROM false))")
    return tuple(out)
def directory_denial():
    tab="'public.profile_directory'::regclass::oid";out=[]
    for name in ("public","anon","authenticated"):
        a=lit(name)+"::name"
        for x in m.ALL:
            for right in (x,x+" WITH GRANT OPTION"):out.append("has_table_privilege("+a+","+tab+","+lit(right)+") IS false")
        for x in ("INSERT","UPDATE","REFERENCES","SELECT"):
            out.append("NOT EXISTS(SELECT 1 FROM pg_attribute a WHERE a.attrelid="+tab+" AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege("+lit(name)+"::name,a.attrelid,a.attnum,"+lit(x)+") IS DISTINCT FROM false OR has_column_privilege("+lit(name)+"::name,a.attrelid,a.attnum,"+lit(x+" WITH GRANT OPTION")+") IS DISTINCT FROM false))")
    for role in ("anon","authenticated"):
        for x in m.ALL:out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_table_privilege(r.oid,"+tab+","+lit(x)+") IS DISTINCT FROM false OR has_table_privilege(r.oid,"+tab+","+lit(x+" WITH GRANT OPTION")+") IS DISTINCT FROM false))")
        for x in ("INSERT","UPDATE","REFERENCES","SELECT"):out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r CROSS JOIN pg_attribute a WHERE c.rolname="+lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND a.attrelid="+tab+" AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege(r.oid,a.attrelid,a.attnum,"+lit(x)+") IS DISTINCT FROM false OR has_column_privilege(r.oid,a.attrelid,a.attnum,"+lit(x+" WITH GRANT OPTION")+") IS DISTINCT FROM false))")
    return tuple(out)
def run(*args):raise ValueError("HELD J77 physical ACL adapter; no actual188 or runtime authorization")

# Exact physical scope for private.signup_limits, not a row-content dump.
PRIVATE_SQL=enc("WITH n AS (SELECT * FROM pg_namespace WHERE nspname='private'), t AS (SELECT c.* FROM pg_class c JOIN n ON c.relnamespace=n.oid WHERE c.relname='signup_limits' AND c.relkind='r') "
 "SELECT json_build_array("
 "json_build_array(n.oid::bigint,n.nspowner::bigint,n.nspacl IS NULL,"+acl_sql("n.nspacl")+","+digest_sql("to_jsonb(n)")+","+digest_sql("jsonb_build_array(to_jsonb(n),NULL::jsonb,NULL::jsonb)") +"),"
 "json_build_array(t.oid::bigint,t.relowner::bigint,t.reltype::bigint,t.reltoastrelid::bigint,t.relkind::text,t.relpersistence::text,t.relrowsecurity,t.relforcerowsecurity,t.relispartition,t.relacl IS NULL,"+acl_sql("t.relacl")+",t.reloptions,t.relam::bigint,t.relreplident::text,"+digest_sql("to_jsonb(t)") +"),"
 "(SELECT json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attnotnull,a.attidentity::text,a.attgenerated::text,a.attisdropped,a.attacl IS NULL,a.attlen,a.attbyval,a.attalign::text,a.attstorage::text,a.attcompression::text,a.attndims,pg_get_expr(d.adbin,d.adrelid),d.adbin::text,"+digest_sql("to_jsonb(a)")+") ORDER BY a.attnum) FROM pg_attribute a LEFT JOIN pg_attrdef d ON d.adrelid=a.attrelid AND d.adnum=a.attnum WHERE a.attrelid=t.oid AND a.attnum>0),"
 "(SELECT json_agg(json_build_array(c.oid::bigint,c.conname::text,c.contype::text,c.conrelid::bigint,c.conindid::bigint,c.conkey::smallint[],c.condeferrable,c.condeferred,c.convalidated,c.confrelid::bigint,c.conparentid::bigint,c.conbin::text,c.conislocal,c.coninhcount,"+digest_sql("to_jsonb(c)")+") ORDER BY c.oid) FROM pg_constraint c WHERE c.conrelid=t.oid),"
 "(SELECT json_agg(json_build_array(i.indexrelid::bigint,i.indrelid::bigint,c.relname::text,c.relowner::bigint,c.relkind::text,c.relam::bigint,c.reloptions,i.indnatts,i.indnkeyatts,i.indisunique,i.indisprimary,i.indisexclusion,i.indimmediate,i.indisvalid,i.indisready,i.indislive,i.indisreplident,i.indisclustered,i.indkey::smallint[],i.indcollation::oid[]::bigint[],i.indclass::oid[]::bigint[],i.indoption::smallint[],i.indexprs::text,i.indpred::text,"+digest_sql("to_jsonb(i)")+") ORDER BY i.indexrelid) FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid WHERE i.indrelid=t.oid),"
 "(SELECT json_agg(json_build_array(c.relname::text,c.oid::bigint,c.relkind::text) ORDER BY c.relname::text COLLATE \"C\") FROM pg_class c WHERE c.relnamespace=n.oid),"
 "(SELECT json_agg(json_build_array(p.proname::text,p.oid::bigint) ORDER BY p.proname::text COLLATE \"C\") FROM pg_proc p WHERE p.pronamespace=n.oid),"
 "(SELECT json_agg(json_build_array(y.typname::text,y.oid::bigint,y.typowner::bigint,y.typtype::text,y.typrelid::bigint,y.typelem::bigint,y.typarray::bigint,"+digest_sql("to_jsonb(y)")+") ORDER BY y.typname::text COLLATE \"C\") FROM pg_type y WHERE y.typnamespace=n.oid),"
 "(SELECT json_build_array(q.oid::bigint,pn.nspname::text,q.relname::text,q.relkind::text,q.relowner::bigint,(SELECT count(*) FROM pg_index i WHERE i.indrelid=q.oid AND i.indisunique AND i.indisvalid AND i.indisready AND i.indislive)) FROM pg_class q JOIN pg_namespace pn ON pn.oid=q.relnamespace WHERE q.oid=t.reltoastrelid),"
 "json_build_array((SELECT count(*) FROM pg_trigger g WHERE g.tgrelid=t.oid),(SELECT count(*) FROM pg_policy p WHERE p.polrelid=t.oid),(SELECT count(*) FROM pg_rewrite r WHERE r.ev_class=t.oid),(SELECT count(*) FROM pg_publication_rel p WHERE p.prrelid=t.oid),(SELECT count(*) FROM pg_default_acl d WHERE d.defaclnamespace=n.oid),(SELECT count(*) FROM pg_attrdef d WHERE d.adrelid=t.oid)),"
 "(SELECT count(*) FROM private.signup_limits))::text FROM n JOIN t ON t.relnamespace=n.oid")
def private_default(n,rawtext,deparse):
    if n=="source":ck(rawtext is None and deparse is None);return None
    ck(type(rawtext)is str and 0<len(rawtext.encode())<=2048)
    v=p.parse_node(rawtext)
    if n=="attempts":
        ck(deparse=="0");prev.const(v,23,0);return "0"
    ck(n=="window_start"and deparse=="now()")
    d=raw.start_fields(v,"FUNCEXPR","funcid funcresulttype funcretset funcvariadic funcformat funccollid inputcollid args location")
    ck(d=={"funcid":"1299","funcresulttype":"1184","funcretset":"false","funcvariadic":"false","funcformat":"0","funccollid":"0","inputcollid":"0","args":"<>","location":"@source-offset"});return "now()"
def freeze(x):
    if type(x)is list:return tuple(freeze(v)for v in x)
    ck(type(x)in (str,int,bool,type(None)));return x
def parse_private(b,stage,oids,routines):
    stage_ok(stage);ck(stage>=189);o=name_oid(oids);x=frame(b);ck(type(x)is list and len(x)==11 and o["private"]is not None)
    n,t,columns,cons,index,relations,fns,types,toast,counts,rows=x;owner=o["owner"]
    ck(type(n)is list and len(n)==6 and type(n[0])is int and n[0]==o["private"]and type(n[1])is int and n[1]==owner and n[2]is False and m.sha(n[4])and m.sha(n[5]))
    sn=m.grant(N_DEFAULT,m.grants(("anon","authenticated","service_role"),("USAGE",)));ck(acl(n[3],"n")==sn)
    ck(type(t)is list and len(t)==15 and all(m.oid(t[k])for k in(0,1,2,3))and t[1]==owner and t[4:6]==["r","p"]and t[6]is False and t[7]is False and t[8]is False and t[9]is False and t[11]is None and type(t[12])is int and t[12]==2 and t[13]=="d"and m.sha(t[14]))
    ta=acl(t[10],"t");ck(ta==T_DEFAULT)
    ck(type(columns)is list and len(columns)==3)
    for i,(a,col)in enumerate(zip(columns,m.COL_PRIVATE),1):
        name,typ,_,default=col;tid={"text":25,"timestamptz":1184,"integer":23}[typ]
        ck(type(a)is list and len(a)==19 and type(a[0])is int and a[0]==i and a[1]==name and equal(a[2:5],[tid,-1,100 if tid==25 else 0])and a[5]is True and a[6:8]==["",""]and a[8]is False and a[9]is True)
        ck(type(a[10])is int and a[10]=={25:-1,1184:8,23:4}[tid]and a[11]is(tid!=25)and a[12]==("d"if tid==1184 else"i")and a[13]==("x"if tid==25 else"p")and a[14]==""and type(a[15])is int and a[15]==0)
        ck(private_default(name,a[17],a[16])==default and m.sha(a[18]))
    ck(type(cons)is list and len(cons)==1);c=cons[0]
    ck(type(c)is list and len(c)==15 and m.oid(c[0])and c[1:3]==["signup_limits_pkey","p"]and type(c[3])is int and c[3]==t[0]and m.oid(c[4])and equal(c[5],[1]))
    ck(c[6]is False and c[7]is False and c[8]is True and equal(c[9:11],[0,0])and c[11]is None and c[12]is True and type(c[13])is int and c[13]==0 and m.sha(c[14]))
    ck(type(index)is list and len(index)==1);i=index[0]
    ck(type(i)is list and len(i)==25 and type(i[0])is int and type(i[1])is int and i[0]==c[4]and i[1]==t[0]and equal(i[2:7],["signup_limits_pkey",owner,"i",403,None])and equal(i[7:9],[1,1]))
    ck(i[9]is True and i[10]is True and i[11]is False and all(i[z]is True for z in (12,13,14,15))and i[16]is False and i[17]is False)
    ck(equal(i[18:24],[[1],[100],[3126],[0],None,None])and m.sha(i[24])and t[0]!=i[0])
    ck(equal(relations,[["signup_limits",t[0],"r"],["signup_limits_pkey",i[0],"i"]]))
    rs=dict(routines);expect=[[k,rs["private."+k].oid]for k in PRIVATE_NAMES];ck(equal(fns,expect))
    ck(type(types)is list and len(types)==2);ar,comp=types
    ck(type(ar)is list and type(comp)is list and len(ar)==len(comp)==8 and ar[0]=="_signup_limits"and comp[0]=="signup_limits"and m.oid(ar[1])and m.oid(comp[1])and ar[1]!=comp[1]and comp[1]==t[2])
    ck(equal(ar[2:7],[owner,"b",0,comp[1],0])and equal(comp[2:7],[owner,"c",t[0],0,ar[1]])and m.sha(ar[7])and m.sha(comp[7]))
    ck(equal(toast,[t[3],"pg_toast","pg_toast_"+str(t[0]),"t",owner,1])and equal(counts,[0,0,0,0,0,2])and type(rows)is int and rows==0)
    scope=m.PrivateScope(n[0],sn,t[0],ta,i[0],c[0],m.COL_PRIVATE,0,False,False,())
    m.private_scope(scope,PRIVATE_DEFAULTS)
    return scope,freeze(x)

# Identity/stock binding gates must be executed and retained in the eventual
# exact source-approved capture before any typed/raw model projection.
def identity_sql(stage):
    stage_ok(stage);br="NULL::oid"if stage==188 else "to_regprocedure('private.users_blocked(uuid,uuid)')::oid"
    return enc("SELECT json_build_array('postgres'::regrole::oid::bigint,'public'::regnamespace::oid::bigint,to_regnamespace('private')::oid::bigint,'public.app_role'::regtype::oid::bigint,'public.messages'::regtype::oid::bigint,'auth.uid()'::regprocedure::oid::bigint,("+br+")::bigint,"
     "(SELECT json_build_array(y.typname::text,y.typtype::text,y.typnamespace::bigint) FROM pg_type y WHERE y.oid='public.app_role'::regtype),"
     "(SELECT json_build_array(y.typname::text,y.typtype::text,y.typnamespace::bigint,y.typrelid::bigint,c.oid::bigint,c.relname::text) FROM pg_type y JOIN pg_class c ON c.reltype=y.oid WHERE y.oid='public.messages'::regtype),"
     "(SELECT json_build_array(p.proname::text,n.nspname::text,p.pronargs,p.prorettype::bigint) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE p.oid='auth.uid()'::regprocedure),"
     "(SELECT json_agg(json_build_array(oid::bigint,oprcode::oid::bigint,oprleft::bigint,oprright::bigint,oprresult::bigint) ORDER BY oid) FROM pg_operator WHERE oid IN (98,654,1209,2972)),"
     "(SELECT json_agg(json_build_array(p.oid::bigint,p.proname::text,p.proargtypes::oid[]::bigint[],p.prorettype::bigint) ORDER BY p.oid) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace AND n.nspname='pg_catalog' WHERE p.oid IN (67,850,876,1258,1299,2956)),"
     "(SELECT json_build_array(o.oid::bigint,o.opcname::text,o.opcintype::bigint,a.amname::text,o.opcdefault) FROM pg_opclass o JOIN pg_am a ON a.oid=o.opcmethod WHERE o.oid=3126),"
     "(SELECT json_agg(json_build_array(oid::bigint,amname::text) ORDER BY oid) FROM pg_am WHERE oid IN (2,403)))::text")
def parse_identity(b,stage):
    stage_ok(stage);x=frame(b,8192);ck(type(x)is list and len(x)==14)
    keys=("owner","public","private","app_role","messages","auth_uid","blocked")
    o=dict(zip(keys,x[:7]));name_oid(o);ck((o["private"]is None)is(stage==188))
    ck(equal(x[7],["app_role","e",o["public"]]))
    ck(type(x[8])is list and len(x[8])==6 and equal(x[8][:3],["messages","c",o["public"]])and m.oid(x[8][3])and x[8][3]==x[8][4]and x[8][5]=="messages")
    ck(equal(x[9],["uid","auth",0,2950]))
    ck(equal(x[10],[[98,67,25,25,16],[654,1258,25,25,25],[1209,850,25,25,16],[2972,2956,2950,2950,16]]))
    ck(equal(x[11],[[67,"texteq",[25,25],16],[850,"textlike",[25,25],16],[876,"rtrim",[25,25],25],[1258,"textcat",[25,25],25],[1299,"now",[],1184],[2956,"uuid_eq",[2950,2950],16]]))
    ck(type(x[12])is list and len(x[12])==5 and equal(x[12][:4],[3126,"text_ops",25,"btree"])and x[12][4]is True and equal(x[13],[[2,"heap"],[403,"btree"]]))
    return o,freeze(x)

# Metadata-only view/directory/rewrite capture. Caller must pass exact raw
# semantic parser and separately reviewed canonical deparse grammar; no way to
# use a synthetic AST or caller-supplied label as an actual capture.
VIEW_SQL=enc("WITH want(n) AS (VALUES ('profile_directory'),('public_profiles'),('runtime_settings')), rows AS (SELECT c.* FROM want w JOIN pg_class c ON c.relname=w.n JOIN pg_namespace n ON n.oid=c.relnamespace AND n.nspname='public') "
 "SELECT json_agg(json_build_array(r.relname::text,r.oid::bigint,r.relkind::text,r.relowner::bigint,r.relrowsecurity,r.relforcerowsecurity,r.relacl IS NULL,"+acl_sql("r.relacl")+",r.reloptions,"+digest_sql("to_jsonb(r)-'relacl'-'reloptions'")+","
 "(SELECT json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attisdropped,a.attacl IS NULL,"+acl_sql("a.attacl")+","+digest_sql("to_jsonb(a)-'attacl'")+") ORDER BY a.attnum) FROM pg_attribute a WHERE a.attrelid=r.oid AND a.attnum>0),"
 "CASE WHEN r.relkind='v' THEN (SELECT json_agg(json_build_array(q.oid::bigint,q.rulename::text,q.ev_class::bigint,q.ev_type::text,q.ev_enabled::text,q.is_instead,q.ev_qual::text,q.ev_action::text,"+digest_sql("to_jsonb(q)")+") ORDER BY q.oid) FROM pg_rewrite q WHERE q.ev_class=r.oid) ELSE NULL END,"
 "CASE WHEN r.relkind='v' THEN pg_get_viewdef(r.oid,false) ELSE NULL END) ORDER BY r.relname::text COLLATE \"C\")::text FROM rows r")
VIEW_TAGS=frozenset({"FRAME","RELATION_LAYOUT","RELATION_ACL","RELATION_OPTIONS","COLUMN_LAYOUT","COLUMN_ACL","REWRITE_METADATA","RAW_AST","DEPARSE","RECEIPT"})
def record_view_failure(stage,category):
    import os
    if os.environ.get("HYPOU_J77_VIEW_CATEGORY")=="1" and type(stage)is int and 188<=stage<=199 and category in VIEW_TAGS:
        v=("S"+str(stage)+":"+category+"\n").encode("ascii")
        if os.write(5,v)!=len(v):raise ValueError("J77 category refused")
def parse_view(b,stage,oids,raw_view,deparse_gate,denial_verified):
    ctx=["FRAME"]
    try:return parse_view_parts(b,stage,oids,raw_view,deparse_gate,denial_verified,ctx)
    except Exception:
        record_view_failure(stage,ctx[0]);raise
def parse_view_parts(b,stage,oids,raw_view,deparse_gate,denial_verified,ctx):
    stage_ok(stage);o=name_oid(oids);x=frame(b,CAP);ck(type(x)is list and len(x)==3)
    ck(type(denial_verified)is bool and denial_verified is(stage==199))
    # Full existing private origin relation metadata is retained, never
    # fetched as user-facing view/content; rows remain in local sterile scope.
    cols={};rawrows={}
    for row,n in zip(x,("profile_directory","public_profiles","runtime_settings")):
        ctx[0]="RELATION_LAYOUT"
        ck(type(row)is list and len(row)==13 and row[0]==n and m.oid(row[1])and row[2]==("v"if n=="public_profiles"else"r")and type(row[3])is int and row[3]==o["owner"])
        ck(row[4]is(n!="public_profiles")and row[5]is False and row[6]is False and m.sha(row[9]))
        ctx[0]="RELATION_ACL"
        expected=m.VIEW_ACL
        if n=="profile_directory"and stage==199:expected=m.revoke(expected,("PUBLIC","anon","authenticated"))
        if n=="runtime_settings":expected=m.grants(("postgres","service_role"),m.ALL)
        ck(acl(row[7],"t")==expected)
        ctx[0]="RELATION_OPTIONS"
        opts=("security_barrier=true","security_invoker=true")if stage==188 else (("security_barrier=true","security_invoker=false")if stage==199 else None)
        if n=="public_profiles":
            if opts is None:ck(row[8]is None)
            else:ck(type(row[8])is list and len(row[8])==2 and tuple(sorted(row[8]))==opts)
        else:ck(row[8]is None and row[11]is None and row[12]is None)
        names=("name","value")if n=="runtime_settings"else m.COLS
        tys=(25,25)if n=="runtime_settings"else (2950,2950,25,25,25,25,1184,1184,16)
        ctx[0]="COLUMN_LAYOUT"
        ck(type(row[10])is list and len(row[10])==len(names));cc=[]
        for i,(col,name,typ)in enumerate(zip(row[10],names,tys),1):
            ctx[0]="COLUMN_LAYOUT"
            ck(type(col)is list and len(col)==9 and type(col[0])is int and col[0]==i and col[1]==name and type(col[2])is int and col[2]==typ and type(col[3])is int and col[3]==-1 and type(col[4])is int and col[4]==(100 if typ==25 else 0)and col[5]is False and type(col[6])is bool and m.sha(col[8]))
            ctx[0]="COLUMN_ACL"
            rights=acl(col[7],"t");ck(col[6]is(not rights));ck(all(z[2]in("INSERT","UPDATE","REFERENCES","SELECT")for z in rights))
            # no explicit column privileges created for any these three by
            # historical exact migration sources; fail closed on drift.
            ck(not rights and col[6]is True)
            name_type={25:"text",2950:"uuid",1184:"timestamp with time zone",16:"boolean"}[typ];cc.append(evo.Col(i,name,typ,name_type,-1,col[4]))
        cols[n]=evo.Rel(row[1],n,tuple(cc));rawrows[n]=row
    ctx[0]="REWRITE_METADATA"
    ck(len({v.oid for v in cols.values()})==3)
    v=rawrows["public_profiles"];d=rawrows["profile_directory"];rule=v[11]
    ck(type(rule)is list and len(rule)==1 and type(rule[0])is list and len(rule[0])==9);q=rule[0]
    ck(m.oid(q[0])and equal(q[1:5],["_RETURN",v[1],"1","O"])and q[5]is True and q[6]=="<>"and type(q[7])is str and m.sha(q[8]))
    ctx[0]="RAW_AST"
    semantic=raw_view.parse(stage,q[7],cols["profile_directory"],cols["runtime_settings"],o["auth_uid"],o["blocked"])
    # This is the separately approved parser object/function, not an arbitrary
    # “true” callback from user data. Its exact binding is an outer requirement.
    ctx[0]="DEPARSE"
    ck(type(v[12])is str and 0<len(v[12].encode())<=65536 and deparse_gate(stage,v[12])is True)
    ctx[0]="RECEIPT"
    column_acl=tuple((r[1],acl(r[7],"t"))for r in d[10])
    view=m.View(v[1],q[0],d[1],m.COLS,opts,semantic,q[8],acl(v[7],"t"),acl(d[7],"t"),column_acl,denial_verified)
    return view,freeze(x)
def view_raw_delta(i,b,a):
    # Compare all physical row slices in the canonical query order. Rule and
    # view non-ACL/non-options metadata preserved exactly except the deliberate
    # rewrite payload change at189. No broad omission of flags/columns.
    ck(type(i)is int and i in m.ORDINALS and type(b)is tuple and type(a)is tuple and len(b)==len(a)==3)
    for x,y in zip(b,a):
        ck(type(x)is tuple and type(y)is tuple and len(x)==len(y)==13 and x[:6]==y[:6]and x[9:11]==y[9:11])
        name=x[0]
        if name=="runtime_settings":ck(x==y)
        elif name=="profile_directory":
            ck(x[8:]==y[8:])
            if i==199:
                ck(x[6]is False and y[6]is False and y[7]==m.revoke(x[7],("PUBLIC","anon","authenticated"))and y[7]!=x[7])
            else:ck(x==y)
        elif name=="public_profiles":
            ck(x[6:8]==y[6:8])
            if i==189:
                ck(type(x[8])is tuple and len(x[8])==2 and y[8]is None and x[11][0][:7]==y[11][0][:7]and x[11][0][7:]!=y[11][0][7:]and x[12]!=y[12])
            elif i==199:
                ck(x[8]is None and type(y[8])is tuple and tuple(sorted(y[8]))==("security_barrier=true","security_invoker=false")and x[11:]==y[11:])
            else:ck(x==y)
        else:ck(False)
    return True
