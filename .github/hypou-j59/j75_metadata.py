"""Held #187 avatar restrictive policy and video_viewers catalog receipt.
Source-only, no SQL on import or run, no provider/worker/application routine.
Requires actual186 receipt, exact full #187 controller review, isolated replay.
"""
import re
from dataclasses import dataclass
import j61_control as old
import j61_shape as shape
import j63_meta as prior
import j62_policy as p
import j62_rte_evolution as evo
import j68_raw as raw
import j68_predicates as pred
import j74_meta as previous
ck=prior.ck
BOOL=16;TEXT=25;UUID=2950;TIME=1184;FLOAT=701;COLL=100
STAGES=(186,187)
AVATAR_KEYS=(("storage","objects","Avatar writers must have an active identity"),("storage","objects","Avatar updates require active identity"))
VIEW_KEY=("public","video_viewers","Service manages view deduplication")
PROFILE=(("id",UUID),("user_id",UUID),("display_name",TEXT),("avatar_url",TEXT),("bio",TEXT),("location",TEXT),("created_at",TIME),("updated_at",TIME),("subscription_tier",TEXT),("subscription_expires_at",TIME),("onboarding_completed",BOOL),("phone",TEXT),("chat_terms_accepted_at",TIME),("latitude",FLOAT),("longitude",FLOAT),("terms_accepted_at",TIME),("product_tour_completed_at",TIME))
TYPES={UUID:"uuid",TEXT:"text",TIME:"timestamp with time zone",BOOL:"boolean",FLOAT:"double precision"}
def stage_ok(stage):ck(type(stage)is int and stage in STAGES)
def labels(stage):stage_ok(stage);return ("j75_policy_context","j75_viewer_safety","j75_avatar_policy_trees","j75_viewer_catalog","j75_viewer_acl","j75_viewer_fk_triggers")
CONTEXT_CAP=16384
CONTEXT_SQL=b"""WITH roles AS (SELECT 'authenticated'::regrole::oid::bigint a,'service_role'::regrole::oid::bigint s,'postgres'::regrole::oid::bigint o),
pr AS (SELECT c.* FROM pg_class c WHERE c.oid='public.profiles'::regclass),
ob AS (SELECT c.* FROM pg_class c WHERE c.oid='storage.objects'::regclass),
parents(i,rid) AS (VALUES (0,'public.item_videos'::regclass::oid),(1,'auth.users'::regclass::oid)),
parent_rows AS (SELECT w.i,r.*,a.attnum id_pos,a.attnotnull id_notnull,a.atttypid id_type,a.atttypmod id_typmod,a.attcollation id_collation,a.attisdropped id_dropped
 FROM parents w JOIN pg_class r ON r.oid=w.rid JOIN pg_attribute a ON a.attrelid=r.oid AND a.attname='id' AND a.attnum>0),
opc AS (SELECT c.oid::bigint o FROM pg_opclass c JOIN pg_am am ON am.oid=c.opcmethod JOIN pg_namespace n ON n.oid=c.opcnamespace WHERE n.nspname='pg_catalog' AND c.opcname='uuid_ops' AND c.opcintype=2950 AND c.opcdefault AND c.opckeytype=0 AND am.oid=403 AND am.amname='btree')
SELECT json_build_array(roles.a,roles.s,roles.o,'public'::regnamespace::oid::bigint,(SELECT o FROM opc),
(SELECT json_build_array(f.oid::bigint,f.prorettype::bigint,f.pronargs,f.provolatile::text,f.proretset,f.prokind::text) FROM pg_proc f WHERE f.oid='auth.uid()'::regprocedure),
(SELECT json_agg(json_build_array(o.oid::bigint,o.oprcode::bigint,o.oprleft::bigint,o.oprright::bigint,o.oprresult::bigint) ORDER BY o.oid) FROM pg_operator o WHERE o.oid IN (531,2972)),
(SELECT json_build_array(pr.oid::bigint,pr.relowner::bigint,pr.relkind::text,pr.relrowsecurity,pr.relforcerowsecurity,(SELECT json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,format_type(a.atttypid,a.atttypmod),a.atttypmod,a.attcollation::bigint,a.attisdropped) ORDER BY a.attnum) FROM pg_attribute a WHERE a.attrelid=pr.oid AND a.attnum>0)) FROM pr),
(SELECT json_build_array(ob.oid::bigint,ob.relkind::text,ob.relrowsecurity,ob.relforcerowsecurity,(SELECT json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,format_type(a.atttypid,a.atttypmod),a.atttypmod,a.attcollation::bigint,a.attisdropped) FROM pg_attribute a WHERE a.attrelid=ob.oid AND a.attname='bucket_id' AND a.attnum>0 AND NOT a.attisdropped)) FROM ob),
(SELECT json_agg(json_build_array(r.i,r.oid::bigint,r.relname::text,pg_get_userbyid(r.relowner)::text,r.relkind::text,r.relispartition,r.id_pos,r.id_notnull,r.id_type::bigint,r.id_typmod,r.id_collation::bigint,r.id_dropped,
 (SELECT json_agg(json_build_array(c.conname::text,c.oid::bigint,i.indexrelid::bigint,k.relname::text,k.relam::bigint,i.indisprimary,i.indisunique,i.indisvalid,i.indisready,i.indislive,i.indnkeyatts,i.indnatts,i.indkey::smallint[],i.indoption::smallint[],i.indcollation::oid[]::bigint[],i.indclass::oid[]::bigint[],i.indexprs IS NULL,i.indpred IS NULL,c.convalidated,c.condeferrable,c.condeferred,encode(sha256(convert_to(jsonb_build_array(to_jsonb(c),to_jsonb(i),to_jsonb(k))::text,'UTF8')),'hex')) ORDER BY c.oid)
 FROM pg_constraint c JOIN pg_index i ON i.indexrelid=c.conindid JOIN pg_class k ON k.oid=i.indexrelid
 WHERE c.conrelid=r.oid AND c.contype='p' AND c.conkey=ARRAY[r.id_pos]::smallint[]))
 ORDER BY r.i) FROM parent_rows r))::text FROM roles;
"""
@dataclass(frozen=True)
class Context:
    auth:int
    service:int
    owner:int
    public_schema:int
    uuid_opclass:int
    uid:int
    profiles:evo.Rel
    objects:int
    bucket:evo.Col
    parents:tuple
def parse_context(frame,auth,uid,storage,profiles,video,owner):
    ck(all(prior.oid(n)for n in (auth,uid,storage,profiles,video,owner))and len({storage,profiles,video})==3)
    a=p.frame(frame,CONTEXT_CAP);ck(type(a)is list and len(a)==10 and all(prior.oid(n)for n in a[:5])and a[0]==auth and a[2]==owner and len(set(a[:3]))==3)
    ck(a[5]==[uid,UUID,0,"s",False,"f"]and type(a[5][4])is bool)
    ck(a[6]==[[531,157,TEXT,TEXT,BOOL],[2972,2956,UUID,UUID,BOOL]])
    q=a[7];ck(type(q)is list and len(q)==6 and q[:5]==[profiles,owner,"r",True,False]and all(type(q[i])is bool for i in(3,4)))
    ck(type(q[5])is list and len(q[5])==len(PROFILE));cols=[]
    for i,(row,(n,t))in enumerate(zip(q[5],PROFILE),1):
        want=[i,n,t,TYPES[t],-1,COLL if t==TEXT else 0,False]
        ck(type(row)is list and row==want and all(type(row[j])is int for j in(0,2,4,5))and row[6]is False)
        cols.append(evo.Col(*row[:6]))
    z=a[8];ck(type(z)is list and len(z)==5 and z[:4]==[storage,"r",True,False]and all(type(z[i])is bool for i in(2,3))and z[4]==[2,"bucket_id",TEXT,"text",-1,COLL,False]and z[4][6]is False)
    ck(type(a[9])is list and len(a[9])==2);parents=[]
    for i,(x,name,own)in enumerate(zip(a[9],("item_videos","users"),("postgres","supabase_auth_admin"))):
        ck(type(x)is list and len(x)==13 and x[0]==i and type(x[0])is int and prior.oid(x[1])and x[2:5]==[name,own,"r"]and x[5]is False and type(x[6])is int and 1<=x[6]<=32767 and x[7]is True and x[8:12]==[UUID,-1,0,False]and x[11]is False)
        if i==0:ck(x[1]==video and x[6]==1)
        ck(type(x[12])is list and len(x[12])==1)
        k=x[12][0];ck(type(k)is list and len(k)==22 and k[0]==k[3]==name+"_pkey"and prior.oid(k[1])and prior.oid(k[2])and k[4]==403 and all(v is True for v in k[5:10])and k[10:16]==[1,1,[x[6]],[0],[0],[a[4]]]and all(k[j]is True for j in(16,17,18))and k[19]is False and k[20]is False and prior.digest(k[21]))
        parents.append((x[1],x[6],k[2],k[21]))
    ck(len({profiles,storage,parents[0][0],parents[1][0]})==4 and len({v[2]for v in parents})==2)
    return Context(auth,a[1],owner,a[3],a[4],uid,evo.Rel(profiles,"profiles",tuple(cols)),storage,evo.Col(*z[4][:6]),tuple(parents))
SCOPE=(
 "current_user='postgres' AND session_user='postgres' AND current_setting('session_replication_role')='origin' AND current_setting('standard_conforming_strings')='on'",
 "EXISTS(SELECT 1 FROM pg_roles WHERE rolname='postgres' AND NOT rolsuper AND rolbypassrls)",
 "NOT EXISTS(SELECT 1 FROM public.profiles) AND NOT EXISTS(SELECT 1 FROM public.item_videos) AND NOT EXISTS(SELECT 1 FROM auth.users) AND NOT EXISTS(SELECT 1 FROM storage.objects) AND NOT EXISTS(SELECT 1 FROM public.background_jobs)",
 "has_schema_privilege('postgres','public','CREATE') AND has_column_privilege('postgres','public.item_videos','id','REFERENCES') AND has_column_privilege('postgres','auth.users','id','REFERENCES')",
 "EXISTS(SELECT 1 FROM pg_operator o JOIN pg_namespace n ON n.oid=o.oprnamespace WHERE n.nspname='pg_catalog' AND o.oid=531 AND o.oprcode=157 AND o.oprleft=25 AND o.oprright=25 AND o.oprresult=16)",
 "EXISTS(SELECT 1 FROM pg_operator o JOIN pg_namespace n ON n.oid=o.oprnamespace WHERE n.nspname='pg_catalog' AND o.oid=2972 AND o.oprcode=2956 AND o.oprleft=2950 AND o.oprright=2950 AND o.oprresult=16)",
)
ABSENT=("to_regclass('public.video_viewers') IS NULL AND to_regtype('public.video_viewers') IS NULL AND to_regclass('public.video_viewers_pkey') IS NULL",)
PRESENT=("to_regclass('public.video_viewers') IS NOT NULL AND NOT EXISTS(SELECT 1 FROM public.video_viewers) AND NOT EXISTS(SELECT 1 FROM pg_rewrite WHERE ev_class='public.video_viewers'::regclass) AND NOT EXISTS(SELECT 1 FROM pg_inherits WHERE inhrelid='public.video_viewers'::regclass OR inhparent='public.video_viewers'::regclass)",)
def avatar_const(n):
    ck(isinstance(n,p.Node)and n.tag=="CONST"and p.fieldset(n)=={"consttype","consttypmod","constcollid","constlen","constbyval","constisnull","location","constvalue"})
    d={k:p.field(n,k)for k in p.fieldset(n)-{"constvalue"}}
    ck(d=={"consttype":"25","consttypmod":"-1","constcollid":"100","constlen":"-1","constbyval":"false","constisnull":"false","location":"@source-offset"})
    a=tuple(v for k,v in n.fields if k==":constvalue");b=(11<<2).to_bytes(4,"little")+b"avatars"
    ck(a==(("11",p.Group("[",tuple(str(x if x<128 else x-256)for x in b))),))
def binary(n,op,fn,coll):
    d=raw.start_fields(n,"OPEXPR","opno opfuncid opresulttype opretset opcollid inputcollid args location")
    ck({k:v for k,v in d.items()if k!="args"}=={"opno":str(op),"opfuncid":str(fn),"opresulttype":"16","opretset":"false","opcollid":"0","inputcollid":str(coll),"location":"@source-offset"})
    return evo.listof(d["args"])
def profile_exists(n,ctx):
    d=raw.start_fields(n,"SUBLINK","subLinkType subLinkId testexpr operName subselect location")
    ck({k:v for k,v in d.items()if k!="subselect"}=={"subLinkType":"0","subLinkId":"0","testexpr":"<>","operName":"<>","location":"@source-offset"})
    z=evo.fields(d["subselect"],"QUERY")
    ck(set(z)==set(raw.QUERY_FLAGS)|set(raw.QUERY_EMPTIES)|set(raw.QUERY_FIXED)|{"jointree","rtable","rteperminfos","targetList","stmt_location","stmt_len"})
    ck(all(z[k]==v for k,v in raw.QUERY_FIXED.items())and all(z[k]=="<>"for k in raw.QUERY_EMPTIES)and all(z[k]=="false"for k in raw.QUERY_FLAGS)and z["stmt_location"]==z["stmt_len"]=="@source-offset")
    evo.relation(p.one_list(z["rtable"]),ctx.profiles,1,"profiles",17,False);evo.permission(p.one_list(z["rteperminfos"]),ctx.profiles,(2,))
    j=raw.start_fields(z["jointree"],"FROMEXPR","fromlist quals");evo.ref(p.one_list(j["fromlist"]),1)
    t=raw.start_fields(p.one_list(z["targetList"]),"TARGETENTRY","expr resno resname ressortgroupref resorigtbl resorigcol resjunk")
    ck({k:v for k,v in t.items()if k!="expr"}=={"resno":"1","resname":"?column?","ressortgroupref":"0","resorigtbl":"0","resorigcol":"0","resjunk":"false"}and raw.const(t["expr"])==(pred.num(1),23))
    x,y=binary(j["quals"],2972,2956,0);evo.var(x,1,ctx.profiles.cols[1]);p.uid_node(y,ctx.uid,UUID)
    return True
def avatar_tree(n,ctx):
    ck(isinstance(ctx,Context));d=raw.start_fields(n,"BOOLEXPR","boolop args location");ck(d["boolop"]=="or"and d["location"]=="@source-offset")
    a,b=evo.listof(d["args"]);x,y=binary(a,531,157,COLL);evo.var(x,1,ctx.bucket);avatar_const(y);ck(profile_exists(b,ctx)is True);return True
def tokens(s):
    ck(type(s)is str and 0<len(s)<=2048)
    z=re.findall(r"'avatars'|[A-Za-z_][A-Za-z_0-9]*|[0-9]+|<>|::|[().=]|\s+",s)
    ck("".join(z)==s)
    return tuple(v if v=="'avatars'"else v.lower()for v in z if not v.isspace())
AVATAR_DEPARSE="((bucket_id <> 'avatars'::text) OR (EXISTS ( SELECT 1 FROM profiles WHERE (profiles.user_id = auth.uid()))))"
def avatar_scope(pol,stage,ctx):
    stage_ok(stage);ck(type(pol)is dict and isinstance(ctx,Context))
    if stage==186:ck(not(set(AVATAR_KEYS)&set(pol)));return ()
    ck(set(AVATAR_KEYS)<=set(pol))
    a,b=(pol[k]for k in AVATAR_KEYS)
    for row,cmd in ((a,"a"),(b,"w")):
        ck(type(row)is tuple and len(row)==9 and prior.oid(row[0])and row[1]==ctx.objects and row[2]==cmd and row[3]is False and row[4]==[ctx.auth])
        if cmd=="a":ck(row[5]is None and row[7]is None)
        else:ck(tokens(row[5])==tokens(AVATAR_DEPARSE)and avatar_tree(row[7],ctx)is True)
        ck(tokens(row[6])==tokens(AVATAR_DEPARSE)and avatar_tree(row[8],ctx)is True)
    ck(a[0]!=b[0]and a[6]==b[5]==b[6]and a[8]==b[7]==b[8])
    return (a,b)
VIEW_CAP=32768
VIEW_SQL=b"""WITH r AS (SELECT c.* FROM pg_class c WHERE c.oid='public.video_viewers'::regclass)
SELECT json_build_array(r.oid::bigint,r.relowner::bigint,r.relnamespace::bigint,r.relkind::text,r.relrowsecurity,r.relforcerowsecurity,r.relispartition,r.relpersistence::text,r.reloptions,r.relhasrules,
 (SELECT am.amname::text FROM pg_am am WHERE am.oid=r.relam),
 encode(sha256(convert_to(to_jsonb(r)::text,'UTF8')),'hex'),
 (SELECT json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attisdropped,a.attnotnull,a.atthasdef,a.attidentity::text,a.attgenerated::text,a.attacl IS NULL,encode(sha256(convert_to(to_jsonb(a)::text,'UTF8')),'hex')) ORDER BY a.attnum) FROM pg_attribute a WHERE a.attrelid=r.oid AND a.attnum>0),
 (SELECT json_agg(json_build_array(c.conname::text,c.oid::bigint,c.contype::text,c.conrelid::bigint,c.connamespace::bigint,c.conindid::bigint,c.confrelid::bigint,c.conparentid::bigint,c.contypid::bigint,c.convalidated,c.condeferrable,c.condeferred,c.conislocal,c.coninhcount,c.connoinherit,c.conkey,c.confkey,c.confupdtype::text,c.confdeltype::text,c.confmatchtype::text,c.conpfeqop::bigint[],c.conppeqop::bigint[],c.conffeqop::bigint[],c.confdelsetcols IS NULL,c.conexclop IS NULL,c.conbin IS NULL,encode(sha256(convert_to(to_jsonb(c)::text,'UTF8')),'hex')) ORDER BY c.conname::text COLLATE "C") FROM pg_constraint c WHERE c.conrelid=r.oid),
 (SELECT json_agg(json_build_array(k.relname::text,k.oid::bigint,k.relowner::bigint,k.relnamespace::bigint,k.relam::bigint,i.indrelid::bigint,i.indisprimary,i.indisunique,i.indisvalid,i.indisready,i.indislive,i.indimmediate,i.indnullsnotdistinct,i.indnkeyatts,i.indnatts,i.indkey::smallint[],i.indoption::smallint[],i.indcollation::oid[]::bigint[],i.indclass::oid[]::bigint[],i.indexprs IS NULL,i.indpred IS NULL,encode(sha256(convert_to(jsonb_build_array(to_jsonb(k),to_jsonb(i))::text,'UTF8')),'hex')) ORDER BY k.oid) FROM pg_index i JOIN pg_class k ON k.oid=i.indexrelid WHERE i.indrelid=r.oid),
 r.relacl::text,(SELECT json_agg(json_build_array(CASE WHEN a.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee)::text END,pg_get_userbyid(a.grantor)::text,a.privilege_type,a.is_grantable) ORDER BY (CASE WHEN a.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee)::text END) COLLATE "C",a.privilege_type COLLATE "C") FROM aclexplode(r.relacl)a)
 )::text FROM r;
"""
@dataclass(frozen=True)
class Viewer:
    oid:int
    pk:int
    row:tuple
    fks:tuple
def parse_viewer(frame,ctx):
    ck(isinstance(ctx,Context));a=p.frame(frame,VIEW_CAP)
    ck(type(a)is list and len(a)==17 and prior.oid(a[0])and a[1:11]==[ctx.owner,ctx.public_schema,"r",True,False,False,"p",None,False,"heap"]and all(type(a[i])is bool for i in(4,5,6,9))and prior.digest(a[11]))
    ck(a[0]not in {ctx.objects,ctx.profiles.oid}|{x[0]for x in ctx.parents})
    ck(type(a[12])is list and len(a[12])==2)
    for i,(r,n)in enumerate(zip(a[12],("video_id","user_id")),1):
        ck(type(r)is list and len(r)==12 and r[:11]==[i,n,UUID,-1,0,False,True,False,"","",True]and all(type(r[j])is bool for j in(5,6,7,10))and prior.digest(r[11]))
    ck(type(a[14])is list and len(a[14])==1)
    k=a[14][0]
    ck(type(k)is list and len(k)==22 and k[0]=="video_viewers_pkey"and prior.oid(k[1])and k[2:6]==[ctx.owner,ctx.public_schema,403,a[0]]and all(x is True for x in k[6:12])and k[12]is False and k[13:19]==[2,2,[1,2],[0,0],[0,0],[ctx.uuid_opclass,ctx.uuid_opclass]]and k[19]is True and k[20]is True and prior.digest(k[21]))
    ck(k[1]not in {v[2]for v in ctx.parents})
    ck(type(a[13])is list and len(a[13])==3);fks=[];ids=[]
    for r,n in zip(a[13],("video_viewers_pkey","video_viewers_user_id_fkey","video_viewers_video_id_fkey")):
        ck(type(r)is list and len(r)==27 and r[0]==n and prior.oid(r[1])and r[3:5]==[a[0],ctx.public_schema]and r[7:9]==[0,0]and r[9]is True and r[10]is False and r[11]is False and r[12]is True and type(r[13])is int and r[13]==0 and r[14]is True and all(v is True for v in r[23:26])and prior.digest(r[26]))
        ids.append(r[1])
        if n=="video_viewers_pkey":
            ck(r[2]=="p"and r[5:7]==[k[1],0]and r[15:23]==[[1,2],None," "," "," ",None,None,None])
        else:
            j=1 if n.endswith("user_id_fkey")else 0;parent=ctx.parents[j]
            ck(r[2]=="f"and r[5:7]==[parent[2],parent[0]]and r[15:23]==[[j+1],[parent[1]],"a","c","s",[2972],[2972],[2972]])
            fks.append((r[1],parent[0],parent[2],j+1))
    ck(len(set(ids))==3)
    ck(type(a[15])is str and bool(a[15])and len(a[15])<=8192)
    expected=[[role,"postgres",priv,False]for role in sorted(shape.OWNER_ROLES)for priv in sorted(shape.OWNER_ROLES[role])]
    ck(type(a[16])is list and a[16]==expected and all(type(q)is list and len(q)==4 and q[3]is False for q in a[16]))
    return Viewer(a[0],k[1],tuple(a),tuple(fks))
def viewer_policy(pol,stage,ctx,view):
    stage_ok(stage)
    if stage==186:ck(VIEW_KEY not in pol and view is None);return None
    ck(isinstance(view,Viewer)and VIEW_KEY in pol);r=pol[VIEW_KEY]
    ck(type(r)is tuple and len(r)==9 and prior.oid(r[0])and r[1]==view.oid and r[2]=="*"and r[3]is True and r[4]==[ctx.service]and r[5]==r[6]=="true"and r[7]==r[8])
    previous.bool_true(r[7]);return r
def viewer_acl_gates():
    out=[shape.exact_table_acl("video_viewers",shape.OWNER_ROLES)]
    obj="'public.video_viewers'::regclass::oid"
    for role in ("public","anon","authenticated","service_role","postgres"):
        want=str(role in ("postgres","service_role")).lower()
        for priv in shape.ALL_PRIVS:
            out.append("has_table_privilege("+shape.lit(role)+"::name,"+obj+","+shape.lit(priv)+") IS "+want)
            if role!="postgres":out.append("has_table_privilege("+shape.lit(role)+"::name,"+obj+","+shape.lit(priv+" WITH GRANT OPTION")+") IS false")
        if role in ("anon","authenticated"):
            out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r CROSS JOIN (VALUES "+','.join("("+shape.lit(v)+")"for v in shape.ALL_PRIVS)+") p(v) WHERE c.rolname="+shape.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_table_privilege(r.oid,"+obj+",p.v) IS DISTINCT FROM false OR has_table_privilege(r.oid,"+obj+",p.v||' WITH GRANT OPTION') IS DISTINCT FROM false))")
    out.append("NOT EXISTS(SELECT 1 FROM pg_attribute a CROSS JOIN (VALUES ('public'::name),('anon'::name),('authenticated'::name)) c(r) CROSS JOIN (VALUES ('SELECT'),('INSERT'),('UPDATE'),('REFERENCES')) p(v) WHERE a.attrelid="+obj+" AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege(c.r,"+obj+",a.attnum,p.v) IS DISTINCT FROM false OR has_column_privilege(c.r,"+obj+",a.attnum,p.v||' WITH GRANT OPTION') IS DISTINCT FROM false))")
    return tuple(out)
TRIGGER_CAP=16384
TRIGGER_SQL=b"""WITH fk AS (SELECT c.oid FROM pg_constraint c WHERE c.conrelid='public.video_viewers'::regclass AND c.contype='f')
SELECT json_agg(json_build_array(t.oid::bigint,t.tgrelid::bigint,t.tgname::text,t.tgfoid::bigint,n.nspname::text,f.proname::text,f.prosrc,f.pronargs,f.prorettype::bigint,t.tgtype,t.tgenabled::text,t.tgisinternal,t.tgattr::smallint[],t.tgparentid::bigint,t.tgconstrrelid::bigint,t.tgconstrindid::bigint,t.tgconstraint::bigint,t.tgdeferrable,t.tginitdeferred,t.tgnargs,encode(t.tgargs,'hex'),t.tgqual IS NULL,t.tgoldtable IS NULL,t.tgnewtable IS NULL,encode(sha256(convert_to(to_jsonb(t)::text,'UTF8')),'hex')) ORDER BY t.oid)::text FROM pg_trigger t JOIN pg_proc f ON f.oid=t.tgfoid JOIN pg_namespace n ON n.oid=f.pronamespace
 WHERE t.tgrelid='public.video_viewers'::regclass OR t.tgconstraint IN (SELECT oid FROM fk);
"""
FUNCS={1644:("RI_FKey_check_ins",5,False),1645:("RI_FKey_check_upd",17,False),1646:("RI_FKey_cascade_del",9,True),1655:("RI_FKey_noaction_upd",17,True)}
def parse_triggers(frame,view):
    ck(isinstance(view,Viewer));rows=p.frame(frame,TRIGGER_CAP);ck(type(rows)is list and len(rows)==8)
    fks={r[0]:r for r in view.fks};out={};pairs=set();last=0
    for x in rows:
        ck(type(x)is list and len(x)==25 and prior.oid(x[0])and x[0]>last and type(x[3])is int and x[3]in FUNCS and x[16]in fks)
        fn,bits,parent=FUNCS[x[3]];fk=fks[x[16]];rel,other=(fk[1],view.oid)if parent else(view.oid,fk[1])
        ck(x[1]==rel and x[2]==("RI_ConstraintTrigger_a_"if parent else"RI_ConstraintTrigger_c_")+str(x[0])and x[4:10]==["pg_catalog",fn,fn,0,2279,bits]and x[10]=="O"and x[11]is True and x[12:17]==[[],0,other,fk[2],fk[0]]and x[17]is False and x[18]is False and type(x[19])is int and x[19]==0 and x[20]==""and all(x[j]is True for j in(21,22,23))and prior.digest(x[24]))
        pair=(fk[0],x[3]);ck(pair not in pairs);pairs.add(pair);out[x[0]]=tuple(x);last=x[0]
    ck(pairs=={(i,j)for i in fks for j in FUNCS});return out
@dataclass(frozen=True)
class Receipt:
    stage:int
    context:Context
    avatar:tuple
    viewer:object
    policy:object
    triggers:dict
def capture(s,stage,full_policy,authenticated_oid,uid_oid,storage_rel_oid,profiles_oid,video_oid,owner_oid,emit):
    stage_ok(stage);s.write(old.SCOPE);emit("j75_policy_context");s.write(CONTEXT_SQL);ctx=parse_context(s.line(CONTEXT_CAP),authenticated_oid,uid_oid,storage_rel_oid,profiles_oid,video_oid,owner_oid)
    emit("j75_viewer_safety");old.scalar(s,prior.bool_sql(SCOPE+(ABSENT if stage==186 else PRESENT)))
    emit("j75_avatar_policy_trees");avatar=avatar_scope(full_policy,stage,ctx)
    emit("j75_viewer_catalog")
    if stage==186:view=None
    else:s.write(VIEW_SQL);view=parse_viewer(s.line(VIEW_CAP),ctx)
    emit("j75_viewer_acl");policy=viewer_policy(full_policy,stage,ctx,view)
    if stage==187:old.scalar(s,prior.bool_sql(viewer_acl_gates()))
    emit("j75_viewer_fk_triggers")
    if stage==186:triggers={}
    else:s.write(TRIGGER_SQL);triggers=parse_triggers(s.line(TRIGGER_CAP),view)
    s.write(old.RESTORE);return Receipt(stage,ctx,avatar,view,policy,triggers)
def avatar_ids(receipt):
    ck(isinstance(receipt,Receipt));stage_ok(receipt.stage)
    ck(len(receipt.avatar)==(2 if receipt.stage==187 else 0));return tuple(x[0]for x in receipt.avatar)
def item_video_fk_additions(receipt):
    ck(isinstance(receipt,Receipt));return {k:(x[1],x[2],x[10],x[3],x[24])for k,x in receipt.triggers.items()if x[1]==receipt.context.parents[0][0]}
def catalog_additions():
    return {("policy",)+k for k in AVATAR_KEYS+(VIEW_KEY,)}|{prior.pub("relation","video_viewers"),prior.pub("column","video_viewers","video_id"),prior.pub("column","video_viewers","user_id"),prior.pub("index","video_viewers","video_viewers_pkey")}|{prior.pub("constraint","video_viewers",n)for n in("video_viewers_pkey","video_viewers_user_id_fkey","video_viewers_video_id_fkey")}
def delta(before,after,all_prior_policy_oids,all_prior_trigger_oids,all_prior_relation_oids):
    ck(isinstance(before,Receipt)and isinstance(after,Receipt)and(before.stage,after.stage)==STAGES and before.context==after.context and before.avatar==()and before.viewer is None and before.policy is None and before.triggers=={})
    ck(all(type(v)is frozenset and all(prior.oid(x)for x in v)for v in(all_prior_policy_oids,all_prior_trigger_oids,all_prior_relation_oids)))
    ids=avatar_ids(after);ck(isinstance(after.viewer,Viewer)and type(after.policy)is tuple and prior.oid(after.policy[0])and len(set(ids+(after.policy[0],)))==3 and not(set(ids+(after.policy[0],))&all_prior_policy_oids))
    ck(after.viewer.oid not in all_prior_relation_oids and len(after.triggers)==8 and not(set(after.triggers)&all_prior_trigger_oids)and len(item_video_fk_additions(after))==2)
    ck(len(catalog_additions())==10);return True
def run(*_args,**_kwargs):
    raise old.HOLD("J75 avatar/viewer metadata held: exact actual186 and full independent #187 scope required")
