"""HELD source-only J74 metadata proof, #181 through #186.
No SQL execution on import. Requires exact actual180 effective/source rebind,
reviewed controller and strictly isolated future replay. No application routine calls.
"""
from dataclasses import dataclass
import re
import j61_control as old
import j61_shape as shape
import j63_meta as prior
import j66_capture as c66
import j62_policy as p
import j62_rte_evolution as evo
import j68_raw as raw
import j68_predicates as pred
import j71_inventory_meta as inventory
import j73_meta as prev
ck=prior.ck
STAGES=(180,181,182,183,184,185,186)
ORDINALS=STAGES[1:]
ROLESETS={"FALL":shape.FALL,"AUTH":shape.AUTH,"OWN":shape.OWN,"USER":prev.USER}
# ordinal,name,signature args,input names/types,return,table outputs,old language,
# volatility,definer,strict,old/new ACL,old/new exact body.
FUNS=((182,"toggle_video_like","uuid",("p_video_id",),("uuid",),"boolean",(),"plpgsql","v",True,False,"FALL","AUTH","f13f85c233c53b300caca902c62ff647305b2def1a3a91ee41e4c1c0a0464494","a47c085af7441ee15410984ae218fda4dbb6afa5eab364c578435896514168e7"),(184,"normalize_wishlist_text","text",("value",),("text",),"text",(),"sql","i",False,True,"OWN","OWN","49825f6db43a530e0234c9359a0a4e000c49812220ed7559d48d5632c01b7b9d","36301ec0777c0690c90b08264bfe811e1a7741663df99e4fe94b586c410efb72"),(185,"increment_video_view","uuid",("p_video_id",),("uuid",),"void",(),"sql","v",True,False,"FALL","AUTH","747686551fadb2d19b51792d9574a5f7383ff9604db2e8065fcc098c73df514c","865a5a84c6a650c637a005f21f02a0bad7254633587e72198b80fa594b4dd474"),(186,"accept_match","uuid",("p_match_id",),("uuid",),"boolean",(),"plpgsql","v",True,False,"USER","AUTH","f76c2a20b70ceab60b19dd52a7b6bcdbc13a3021dd87e9e4df1f2867d8abea24",None),(186,"admin_set_user_suspension","uuid,text,boolean",("p_user_id","p_reason","p_suspended"),("uuid","text","boolean"),"void",(),"plpgsql","v",True,False,"USER","AUTH","824aa0132e6e8abceaa42c11dc819a68789f03e2544b8c7e31e42c9421b5cade",None),(186,"cancel_match","uuid",("p_match_id",),("uuid",),"boolean",(),"plpgsql","v",True,False,"USER","AUTH","ad873992ac35f87a85e3011170439893a2a4a9a9f00d3ef89f0c78a885b51cd3",None),(186,"confirm_trade_delivery","uuid",("p_match_id",),("uuid",),"boolean",(),"plpgsql","v",True,False,"USER","AUTH","22efbb6370b9fd301a999fe7c5804be1296625e3f73f5123ab6acc64b8a9e4c6",None),(186,"get_my_matches","",(),(),"record",(("id","uuid"),("status","text"),("created_at","timestamptz"),("updated_at","timestamptz"),("user_a_id","uuid"),("user_b_id","uuid"),("confirmed_by_a","boolean"),("confirmed_by_b","boolean"),("cash_amount_cents","integer"),("cash_payer_user_id","uuid"),("item_a","jsonb"),("item_b","jsonb"),("items_a","jsonb"),("items_b","jsonb"),("other_user","jsonb"),("my_item_side","text")),"sql","s",True,False,"USER","AUTH","d47219877f060ecee80883d430dfc6b31c8528a2d27f62757c2cec410e280b4f",None),(186,"is_conversation_blocked","uuid",("p_conversation_id",),("uuid",),"boolean",(),"sql","s",True,False,"USER","AUTH","4a2eaca6c36009c7cb68ca300d8a0cb988e226291099af735b9d945cc013b5fd",None),(186,"is_conversation_participant","uuid",("_conversation_id",),("uuid",),"boolean",(),"sql","s",True,False,"FALL","AUTH","7f67bed693da7f2034de086d5c8ebffe433abc5117884a359f4a5429021a7750",None),(186,"is_item_owner","uuid",("_item_id",),("uuid",),"boolean",(),"sql","s",True,False,"FALL","AUTH","39311aa58f9c474b5728679dbc4312655fb086d365b5b1ba4c428b30df552f0f",None),(186,"is_match_participant","uuid",("_match_id",),("uuid",),"boolean",(),"sql","s",True,False,"FALL","AUTH","714decc7459237c13807d148f1c5c068d5b1b1205a7d98088cb11aa5dbca955a",None),(186,"reject_match","uuid",("p_match_id",),("uuid",),"boolean",(),"plpgsql","v",True,False,"USER","AUTH","8aa3de14c15bee317678076a2c94139ec181a535bbab34907cf79d2be317a977",None),(186,"set_app_presence","boolean",("p_active",),("boolean",),"void",(),"plpgsql","v",True,False,"USER","AUTH","120b4828c674588e32c9c85c9706bd3d619c3868c1a5c6732a0b8e7ac9ecf0a0",None),(186,"soft_delete_item","uuid",("p_item_id",),("uuid",),"void",(),"plpgsql","v",True,False,"FALL","AUTH","f02cc23ab1865925ca068367142ac906653ae5a40f5701357ccf4f8bbb3aa388",None))
def stage_ok(stage):ck(type(stage)is int and stage in STAGES)
def sig(v):return v[1]+"("+v[2]+")"
def roles(v,stage):stage_ok(stage);return ROLESETS[v[12] if stage>=v[0] else v[11]]
def lang(v,stage):stage_ok(stage);return "plpgsql" if stage>=185 and v[1]=="increment_video_view" else v[6+1]
def body(v,stage):stage_ok(stage);return v[14] if stage>=v[0] and v[14] is not None else v[13]
def once(s,a,b):ck(type(s)is str and s.count(a)==1);return s.replace(a,b)
def function_gate(v,stage):
    _,n,args,names,inputs,ret,outputs,_,vol,definer,strict,*_=v
    d=c66.function_shape(sig(v),names+tuple(x[0]for x in outputs),inputs,ret,bool(outputs),lang(v,stage),vol,0,tuple(x[1]for x in outputs))
    if not definer:d=once(d," AND p.prosecdef AND "," AND NOT p.prosecdef AND ")
    if strict:d=once(d,"NOT p.proisstrict","p.proisstrict")
    if not inputs:d=once(d,"ARRAY(SELECT x FROM unnest(p.proargtypes::oid[])x)=ARRAY[]::oid[]","p.proargtypes=''::oidvector")
    return d
def eff(v,stage):
    rights=roles(v,stage);ref=shape.lit("public."+sig(v))+"::regprocedure::oid";out=[]
    for role in ("public","anon","authenticated","service_role"):
        want=str((role.upper()if role=="public"else role)in rights).lower()
        out.extend(("has_function_privilege("+shape.lit(role)+"::name,"+ref+",'EXECUTE') IS "+want,"has_function_privilege("+shape.lit(role)+"::name,"+ref+",'EXECUTE WITH GRANT OPTION') IS false"))
    for role in ("anon","authenticated"):
        extra=" OR has_function_privilege(r.oid,"+ref+",'EXECUTE') IS DISTINCT FROM false"if role not in rights else ""
        out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+shape.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+ref+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+extra+"))")
    out.append("has_function_privilege('postgres'::name,"+ref+",'EXECUTE') IS true");return tuple(out)
def function_gates(stage):
    stage_ok(stage);out=[]
    for v in FUNS:
        out.extend(("(SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname="+shape.lit(v[1])+")=1",function_gate(v,stage),shape.exact_function_acl(sig(v),roles(v,stage)),*eff(v,stage)))
    return tuple(out)
SCOPE=(
 "current_user='postgres' AND session_user='postgres' AND current_setting('session_replication_role')='origin' AND current_setting('standard_conforming_strings')='on'",
 "EXISTS(SELECT 1 FROM pg_roles WHERE rolname='postgres' AND NOT rolsuper AND rolbypassrls)",
 "NOT EXISTS(SELECT 1 FROM public.items) AND NOT EXISTS(SELECT 1 FROM public.item_images) AND NOT EXISTS(SELECT 1 FROM public.item_videos) AND NOT EXISTS(SELECT 1 FROM public.video_likes) AND NOT EXISTS(SELECT 1 FROM public.wishlist_items)",
 "NOT EXISTS(SELECT 1 FROM auth.users) AND NOT EXISTS(SELECT 1 FROM storage.objects) AND NOT EXISTS(SELECT 1 FROM public.background_jobs)",
 "NOT EXISTS(SELECT 1 FROM pg_depend d WHERE d.refclassid='pg_proc'::regclass AND d.refobjid='public.normalize_wishlist_text(text)'::regprocedure::oid)",
 "EXISTS(SELECT 1 FROM pg_operator o WHERE o.oid=2972 AND o.oprcode=2956 AND o.oprleft=2950 AND o.oprright=2950 AND o.oprresult=16)",
)
TARGET_CAP=65536
TARGET_SQL=("WITH want(i,sig) AS (VALUES "+",".join("("+str(i)+","+shape.lit("public."+sig(v))+")"for i,v in enumerate(FUNS))+"), rows AS (SELECT w.i,p.* FROM want w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) "
 "SELECT json_agg(json_build_array(r.i,r.oid::bigint,r.proowner::bigint,r.prosecdef,encode(sha256(convert_to(r.prosrc,'UTF8')),'hex'),"
 "encode(sha256(convert_to((to_jsonb(r)-'i'-'oid'-'prosrc'-'proacl'-'prolang')::text,'UTF8')),'hex'),(SELECT l.lanname::text FROM pg_language l WHERE l.oid=r.prolang),r.proacl::text,"
 "(SELECT json_agg(json_build_array(a.name,a.grantor,a.privilege_type,a.is_grantable) ORDER BY a.name COLLATE \"C\",a.grantor COLLATE \"C\",a.privilege_type COLLATE \"C\",a.is_grantable) FROM (SELECT CASE WHEN x.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(x.grantee)::text END name,pg_get_userbyid(x.grantor)::text grantor,x.privilege_type,x.is_grantable FROM aclexplode(r.proacl)x) a)) ORDER BY r.i)::text FROM rows r;\n").encode()
def acl_rows(v,stage):return [[r,"postgres","EXECUTE",False]for r in sorted(roles(v,stage))]
def parse_targets(frame,stage,owner):
    stage_ok(stage);ck(prior.oid(owner));rows=p.frame(frame,TARGET_CAP)
    ck(type(rows)is list and len(rows)==len(FUNS));out={}
    for i,(x,v)in enumerate(zip(rows,FUNS)):
        ck(type(x)is list and len(x)==9 and type(x[0])is int and x[0]==i and prior.oid(x[1])and type(x[2])is int and x[2]==owner and x[3]is v[9] and x[4]==body(v,stage)and prior.digest(x[5])and x[6]==lang(v,stage))
        ck(type(x[7])is str and bool(x[7])and len(x[7])<=8192)
        ck(type(x[8])is list and len(x[8])==len(roles(v,stage)))
        ck(all(type(z)is list and len(z)==4 and all(type(t)is str for t in z[:3])and z[3]is False for z in x[8])and x[8]==acl_rows(v,stage))
        out[v[1]]=(x[1],x[2],x[3],x[4],x[5],x[6],x[7],tuple(tuple(z)for z in x[8]))
    ck(len({t[0]for t in out.values()})==len(out));return out
def function_delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and set(b)==set(a)=={v[1]for v in FUNS})
    for v in FUNS:
        n=v[1];x=b[n];y=a[n]
        ck(type(x)is tuple and type(y)is tuple and len(x)==len(y)==8 and x[:3]==y[:3]and x[4]==y[4])
        ck(x[3]==body(v,i-1)and y[3]==body(v,i)and x[5]==lang(v,i-1)and y[5]==lang(v,i))
        changed=v[0]==i and v[11]!=v[12]
        ck((x[6]!=y[6])is changed and (x[7]!=y[7])is changed)
        ck(x[7]==tuple(tuple(z)for z in acl_rows(v,i-1))and y[7]==tuple(tuple(z)for z in acl_rows(v,i)))
    return True

UUID=2950;INT=23;TEXT=25;TIME=1184;NUM=1700
MEDIA_COLS={
 "item_images":(("id",UUID),("item_id",UUID),("image_url",TEXT),("position",INT),("created_at",TIME),("focal_x",NUM),("focal_y",NUM),("focal_scale",NUM)),
 "item_videos":(("id",UUID),("item_id",UUID),("user_id",UUID),("video_url",TEXT),("thumbnail_url",TEXT),("duration_seconds",INT),("created_at",TIME),("view_count",INT),("like_count",INT)),
 "video_likes":(("id",UUID),("video_id",UUID),("user_id",UUID),("created_at",TIME)),
}
REL_COLS={"items":inventory.ITEMS+inventory.NEW[0],**MEDIA_COLS}
COL_TYPES={UUID:("uuid",0),INT:("integer",0),TEXT:("text",100),TIME:("timestamp with time zone",0),NUM:("numeric",0),**inventory.TYPES}
REL_CAP=32768
REL_SQL=("WITH wanted(n) AS (VALUES "+",".join("("+shape.lit(n)+")"for n in sorted(REL_COLS))+"), rels AS (SELECT c.* FROM wanted w JOIN pg_class c ON c.relname=w.n JOIN pg_namespace n ON n.oid=c.relnamespace AND n.nspname='public') "
 "SELECT json_agg(json_build_array(r.oid::bigint,r.relname::text,r.relkind::text,r.relowner::bigint,r.relrowsecurity,r.relforcerowsecurity,"
 "(SELECT json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,format_type(a.atttypid,a.atttypmod),a.atttypmod,a.attcollation::bigint,a.attisdropped,a.attacl::text) ORDER BY a.attnum) FROM pg_attribute a WHERE a.attrelid=r.oid AND a.attnum>0)) ORDER BY r.relname::text COLLATE \"C\")::text FROM rels AS r;\n").encode()
def parse_rels(frame,inv):
    ck(isinstance(inv,inventory.Inventory)and inv.stage==171)
    rows=p.frame(frame,REL_CAP);ck(type(rows)is list and len(rows)==len(REL_COLS))
    out={};acls={}
    for r,name in zip(rows,sorted(REL_COLS)):
        spec=REL_COLS[name]
        ck(type(r)is list and len(r)==7 and prior.oid(r[0])and r[1]==name and r[2]=="r"and r[3]==inv.owner and r[4]is True and r[5]is False)
        ck(type(r[6])is list and len(r[6])==len(spec));cols=[];ac=[]
        for i,(c,(n,t))in enumerate(zip(r[6],spec),1):
            tn,co=COL_TYPES[t]
            ck(type(c)is list and len(c)==8 and type(c[0])is int and c[0]==i and c[1]==n and type(c[2])is int and c[2]==t and c[3]==tn and type(c[4])is int and c[4]==-1 and type(c[5])is int and c[5]==co and c[6]is False)
            ck(c[7] is None or type(c[7])is str and 0<len(c[7])<=8192)
            if name=="video_likes":ck(c[7]is None)
            cols.append(evo.Col(*c[:6]));ac.append(c[7])
        out[name]=evo.Rel(r[0],name,tuple(cols));acls[name]=tuple(ac)
    ck(len({r.oid for r in out.values()})==4)
    tab=inv.tables[0];ck(out["items"].oid==tab.header[1]and out["items"].cols==tuple(inventory.col(v)for v in tab.attributes))
    ck(len(out["items"].cols)==23)
    return out,acls
def like_privs(stage):
    stage_ok(stage);return dict(shape.OWNER_ROLES,anon=shape.ALL_PRIVS if stage<183 else (),authenticated=shape.ALL_PRIVS if stage<183 else ("MAINTAIN","REFERENCES","SELECT","TRIGGER","TRUNCATE"))
def table_gates(stage):
    rs=like_privs(stage);out=[shape.exact_table_acl("video_likes",rs)]
    ref="'public.video_likes'::regclass::oid"
    for role in ("PUBLIC","anon","authenticated","service_role"):
        for right in shape.ALL_PRIVS:
            want=str(right in rs.get(role,())).lower()
            actor=shape.lit(role.lower())+"::name"
            out.extend(("has_table_privilege("+actor+","+ref+","+shape.lit(right)+") IS "+want,"has_table_privilege("+actor+","+ref+","+shape.lit(right+" WITH GRANT OPTION")+") IS false"))
            if role in ("anon","authenticated"):
                extra=" OR has_table_privilege(r.oid,"+ref+","+shape.lit(right)+") IS DISTINCT FROM false"if want=="false"else ""
                out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+shape.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_table_privilege(r.oid,"+ref+","+shape.lit(right+" WITH GRANT OPTION")+") IS DISTINCT FROM false"+extra+"))")
    return tuple(out)
TABLE_CAP=8192
TABLE_SQL=("SELECT json_build_array(c.oid::bigint,c.relowner::bigint,c.relacl::text,encode(sha256(convert_to((to_jsonb(c)-'oid'-'relacl')::text,'UTF8')),'hex'),"
 "(SELECT json_agg(json_build_array(a.name,a.grantor,a.privilege_type,a.is_grantable) ORDER BY a.name COLLATE \"C\",a.grantor COLLATE \"C\",a.privilege_type COLLATE \"C\",a.is_grantable) FROM (SELECT CASE WHEN x.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(x.grantee)::text END name,pg_get_userbyid(x.grantor)::text grantor,x.privilege_type,x.is_grantable FROM aclexplode(c.relacl)x) a))::text FROM pg_class c WHERE c.oid='public.video_likes'::regclass;\n").encode()
def parse_table(frame,stage,owner,rels):
    rs=like_privs(stage);x=p.frame(frame,TABLE_CAP)
    ck(type(x)is list and len(x)==5 and x[0]==rels["video_likes"].oid and type(x[1])is int and x[1]==owner and type(x[2])is str and 0<len(x[2])<=8192 and prior.digest(x[3]))
    want=[[n,"postgres",v,False]for n in sorted(rs)for v in sorted(rs[n])]
    ck(type(x[4])is list and all(type(z)is list and len(z)==4 and all(type(t)is str for t in z[:3])and z[3]is False for z in x[4])and x[4]==want)
    return (*x[:4],tuple(tuple(z)for z in x[4]))
def bool_true(n):
    ck(isinstance(n,p.Node)and n.tag=="CONST"and p.fieldset(n)=={"consttype","consttypmod","constcollid","constlen","constbyval","constisnull","location","constvalue"})
    d={k:p.field(n,k)for k in p.fieldset(n)-{"constvalue"}}
    ck(d=={"consttype":"16","consttypmod":"-1","constcollid":"0","constlen":"1","constbyval":"true","constisnull":"false","location":"@source-offset"})
    cv=tuple(v for k,v in n.fields if k==":constvalue")
    ck(len(cv)==1 and len(cv[0])==2 and cv[0][0]=="1"and cv[0][1]==p.Group("[",("1","0","0","0","0","0","0","0")))
def uuid_eq(n):
    d=raw.start_fields(n,"OPEXPR","opno opfuncid opresulttype opretset opcollid inputcollid args location")
    ck({k:v for k,v in d.items()if k!="args"}=={"opno":"2972","opfuncid":"2956","opresulttype":"16","opretset":"false","opcollid":"0","inputcollid":"0","location":"@source-offset"})
    a,b=evo.listof(d["args"]);return a,b
def exists_exact(n,rel,outer):
    d=raw.start_fields(n,"SUBLINK","subLinkType subLinkId testexpr operName subselect location")
    ck({k:v for k,v in d.items()if k!="subselect"}=={"subLinkType":"0","subLinkId":"0","testexpr":"<>","operName":"<>","location":"@source-offset"})
    z=evo.fields(d["subselect"],"QUERY")
    ck(set(z)==set(raw.QUERY_FLAGS)|set(raw.QUERY_EMPTIES)|set(raw.QUERY_FIXED)|{"jointree","rtable","rteperminfos","targetList","stmt_location","stmt_len"})
    ck(all(z[k]==v for k,v in raw.QUERY_FIXED.items())and all(z[k]=="<>"for k in raw.QUERY_EMPTIES)and all(z[k]=="false"for k in raw.QUERY_FLAGS)and z["stmt_location"]==z["stmt_len"]=="@source-offset")
    ck(len(rel.cols)==23 and rel.name=="items"and outer.name in ("item_images","item_videos"))
    evo.relation(p.one_list(z["rtable"]),rel,1,"i",23,True);evo.permission(p.one_list(z["rteperminfos"]),rel,(1,))
    j=raw.start_fields(z["jointree"],"FROMEXPR","fromlist quals");evo.ref(p.one_list(j["fromlist"]),1)
    t=raw.start_fields(p.one_list(z["targetList"]),"TARGETENTRY","expr resno resname ressortgroupref resorigtbl resorigcol resjunk")
    ck({k:v for k,v in t.items()if k!="expr"}=={"resno":"1","resname":"?column?","ressortgroupref":"0","resorigtbl":"0","resorigcol":"0","resjunk":"false"})
    ck(raw.const(t["expr"])==(pred.num(1),INT))
    a,b=uuid_eq(j["quals"]);ck(rel.cols[0].name=="id"and outer.cols[1].name=="item_id")
    evo.var(a,1,rel.cols[0]);evo.var(b,1,outer.cols[1],1);return True
def own_exact(n,rel,uid,scalar):
    a,b=uuid_eq(n);ck(rel.name=="video_likes"and rel.cols[2].name=="user_id")
    if scalar:
        sub,_=p.scalar_template(n,uid,UUID);ck(a==sub)
    else:p.uid_node(a,uid,UUID)
    evo.var(b,1,rel.cols[2]);return True
def key(table,name):return ("public",table,name)
OLD_MEDIA=(key("item_images","Anyone can view item images"),key("item_videos","Anyone can view item videos"))
NEW_MEDIA=(key("item_images","Visible item media references"),key("item_videos","Visible item media references"))
OLD_LIKES=(key("video_likes","Anyone can view video likes"),key("video_likes","Users can insert own likes"),key("video_likes","Users can delete own likes"))
NEW_LIKES=(key("video_likes","Users can view own likes"),)
def policy_keys(stage):
    stage_ok(stage);return set(OLD_MEDIA if stage<181 else NEW_MEDIA)|set(OLD_LIKES if stage<183 else NEW_LIKES)
def deparse_tokens(s):
    ck(type(s)is str and 0<len(s)<=2048)
    # Only ASCII identifiers, SQL punctuation and spaces; no literal, comment,
    # alternate operator, identifier quoting or implicit field elimination.
    z=re.findall(r"[A-Za-z_][A-Za-z_0-9]*|[0-9]+|[().=]|\s+",s)
    ck("".join(z)==s);return tuple(x.lower()for x in z if not x.isspace())
def parse_policy_scope(pol,stage,rels,uid,auth_role):
    stage_ok(stage);ck(type(pol)is dict and prior.oid(uid)and prior.oid(auth_role))
    names=policy_keys(stage);allnames=set(OLD_MEDIA+NEW_MEDIA+OLD_LIKES+NEW_LIKES)
    ck(set(pol)&allnames==names)
    out={}
    for k in sorted(names):
        row=pol[k];rel=rels[k[1]]
        ck(type(row)is tuple and len(row)==9 and prior.oid(row[0])and row[1]==rel.oid and row[3]is True)
        cmd="a"if k==OLD_LIKES[1]else"d"if k==OLD_LIKES[2]else"r"
        role=[auth_role]if k in OLD_LIKES[1:]or k in NEW_LIKES else[0]
        ck(row[2]==cmd and row[4]==role)
        a,b=(6,8)if cmd=="a"else(5,7);ck(row[11-a]is None and row[15-b]is None)
        txt=deparse_tokens(row[a]);tree=row[b]
        if k in OLD_MEDIA or k==OLD_LIKES[0]:
            ck(txt==("true",));bool_true(tree)
        elif k in NEW_MEDIA:
            ck(txt==deparse_tokens("(EXISTS ( SELECT 1 FROM items i WHERE (i.id = "+k[1]+".item_id)))"))
            ck(exists_exact(tree,rels["items"],rel)is True)
        elif k in OLD_LIKES[1:]:
            ck(txt==deparse_tokens("(( SELECT auth.uid() AS uid) = user_id)"))
            ck(own_exact(tree,rel,uid,True)is True)
        elif k in NEW_LIKES:
            ck(txt==deparse_tokens("(auth.uid() = user_id)"))
            ck(own_exact(tree,rel,uid,False)is True)
        else:ck(False)
        out[k]=row
    ck(len({r[0]for r in out.values()})==len(out))
    return out
def policy_delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and set(b)==policy_keys(i-1)and set(a)==policy_keys(i))
    removed=set(b)-set(a);added=set(a)-set(b);ck((removed,added)==(set(OLD_MEDIA),set(NEW_MEDIA))if i==181 else (removed,added)==(set(OLD_LIKES),set(NEW_LIKES))if i==183 else not removed and not added)
    ck(all(a[k]==b[k]for k in set(a)&set(b)))
    ck(not({a[k][0]for k in added}&{v[0]for v in b.values()}));return True
@dataclass(frozen=True)
class Receipt:
    stage:int
    owner:int
    rels:dict
    colacls:dict
    targets:dict
    table:tuple
    policies:dict
def labels(stage):stage_ok(stage);return ("j74_scope","j74_relations","j74_function_gates","j74_function_rows","j74_table_acl","j74_policy_trees")
def capture(s,stage,inv,pol,uid,auth_role,emit):
    stage_ok(stage);ck(isinstance(inv,inventory.Inventory)and inv.stage==171)
    owner=inv.owner
    s.write(old.SCOPE);emit("j74_scope");old.scalar(s,prior.bool_sql(SCOPE))
    emit("j74_relations");s.write(REL_SQL);rels,colacls=parse_rels(s.line(REL_CAP),inv)
    emit("j74_function_gates");old.scalar(s,prior.bool_sql(function_gates(stage)))
    emit("j74_function_rows");s.write(TARGET_SQL);targets=parse_targets(s.line(TARGET_CAP),stage,owner)
    emit("j74_table_acl");old.scalar(s,prior.bool_sql(table_gates(stage)));s.write(TABLE_SQL);table=parse_table(s.line(TABLE_CAP),stage,owner,rels)
    emit("j74_policy_trees");policies=parse_policy_scope(pol,stage,rels,uid,auth_role)
    s.write(old.RESTORE);return Receipt(stage,owner,rels,colacls,targets,table,policies)
def catalog_sets(i):
    ck(type(i)is int and i in ORDINALS);add=set();drop=set();change=set()
    if i==181:add={("policy",)+k for k in NEW_MEDIA};drop={("policy",)+k for k in OLD_MEDIA}
    elif i==183:add={("policy",)+k for k in NEW_LIKES};drop={("policy",)+k for k in OLD_LIKES};change={("relation","public","video_likes","")}
    else:
        for v in FUNS:
            if v[0]==i:
                change.add(prior.fn(v[1],v[2],False))
                if v[11]!=v[12]:change.add(prior.fn(v[1],v[2],True))
        ck(len(change)==(24 if i==186 else 1 if i==184 else 2))
    return add,drop,change
def delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and isinstance(b,Receipt)and isinstance(a,Receipt)and(b.stage,a.stage)==(i-1,i)and b.owner==a.owner and b.rels==a.rels and b.colacls==a.colacls)
    ck(function_delta(i,b.targets,a.targets)is True and policy_delta(i,b.policies,a.policies)is True)
    ck(type(b.table)is tuple and type(a.table)is tuple and len(b.table)==len(a.table)==5 and b.table[:2]==a.table[:2] and b.table[3]==a.table[3]and ((b.table[2]!=a.table[2])is(i==183))and((b.table[4]!=a.table[4])is(i==183)))
    return True
