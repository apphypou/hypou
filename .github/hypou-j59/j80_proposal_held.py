"""Held exact #206–207 proposal receipt physical contract.
No SQL executed here, no receipt/user/offer data, no application procedure
invocation. Independent predecessor raw205 and full catalog gates mandatory.
"""
import hashlib
from dataclasses import dataclass
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j77_dependency_held as dep
import j78_200_201_held as j78
import j79_avatar_tables_held as oldtable
ck=m.ck
PIN=[[206,"supabase/migrations/20261107230000_proposal_submission_receipts.sql",[2430,"56a9b09b10c422c38d9d5ad36f7971157f9080448cb347ca4ffb351dc214b756","82ee3476f6701eb1caa90480bd3b8329271653f7"],[2415,"7bd5372f3f3cf2ba41e71a6f27f04caa415a95d96627fc34f9cffec4d5fdb616","4772b7b228b61d491594733444957b22ca299f98"],[[997,"23781462c4b2ec6bcd3127d9e1a81219941040b74057802e19a04c787902c30d","6ccda8bfe4cbd8d17f6a1f8865882f9683587721"],[123,"9bb9bb43d89a81401b4d1927afade875cc4ff0968f2c75747458effd732b28d1","b7f5913cad80ee7a73e1a29c760488d7d88bb19e"]]],[207,"supabase/migrations/20261107231000_canonical_proposal_receipt_items.sql",[2224,"52474abc8e16003e3f2a50348addea0ddfbff12d28792bf8e0619e508f87ee87","28ce17f929a8590c3987594596a4f3c8861b8513"],[2209,"4e578c8a7c90730b7a0b1257c8620c01fa334c9b6c4bebbc059d60d060ddddae","a2a9b6e7e06a3ac52b31d0a7dbc4bd6d28cc1999"],[[611,"ac1517ee2cf803c9ccb95050ce47023a52d9d3479baf42558f6a89df08396139","56056570d3f92a688ecd4693c7b16c0253e71e4d"],[1075,"dc03e97f245d04079245be8e204966672eb3a09cdedc24f752158250346c334b","4ad107b1dc016d5f20d219c8a16dc4a9fe307aa0"]]]]
STAGES=(205,206,207);ORDINALS=(206,207)
NAME="proposal_submission_receipts";TBL="private."+NAME
FN1="public.create_proposal_with_receipt(uuid,uuid[],uuid,integer,integer[])"
FN2="public.get_proposal_submission_receipt(uuid)"
FN3="private.canonical_proposal_offer(jsonb)"
RI={1644:("RI_FKey_check_ins",5,"c"),1645:("RI_FKey_check_upd",17,"c"),1646:("RI_FKey_cascade_del",9,"a"),1655:("RI_FKey_noaction_upd",17,"a")}
def stage_ok(s):ck(type(s)is int and s in STAGES)
def pin(i):ck(type(i)is int and i in ORDINALS);return PIN[i-206]
def hashes(v):return [len(v),hashlib.sha256(v).hexdigest(),hashlib.sha1(b"blob "+str(len(v)).encode()+b"\0"+v).hexdigest()]
def admit(i,v):
    q=pin(i);ck(type(v)is bytes and hashes(v)==q[2]and v.startswith(b"BEGIN;\n")and v.endswith(b"COMMIT;\n"))
    body=v[7:-8];ck(hashes(body)==q[3])
    parts=body.split(b"$$");ck(len(parts)==2*len(q[4])+1 and [hashes(v)for v in parts[1::2]]==q[4])
    return body
def sql(s):return ph.enc(s)
def stock_sql():
    ref=lambda n:("(SELECT json_build_array(c.oid::bigint,c.relkind::text,a.attnum,a.atttypid::bigint,a.attnotnull,k.oid::bigint,k.conindid::bigint,k.conkey::smallint[],i.indisunique,i.indisvalid,i.indisready,i.indislive,i.indisprimary,i.indkey::smallint[],i.indclass::oid[]::bigint[]) FROM pg_class c JOIN pg_attribute a ON a.attrelid=c.oid AND a.attname='id' JOIN pg_constraint k ON k.conrelid=c.oid AND k.contype='p' JOIN pg_index i ON i.indexrelid=k.conindid WHERE c.oid="+ph.lit(n)+"::regclass)")
    return sql("SELECT json_build_array('public'::regnamespace::oid::bigint,'private'::regnamespace::oid::bigint,'postgres'::regrole::oid::bigint,(SELECT oid::bigint FROM pg_language WHERE lanname='plpgsql'),(SELECT oid::bigint FROM pg_language WHERE lanname='sql'),(SELECT oid::bigint FROM pg_database WHERE datname=current_database()),"+ref("auth.users")+","+ref("public.matches")+","
      "(SELECT json_build_array(o.oid::bigint,o.opcname::text,o.opcintype::bigint,o.opcdefault,o.opckeytype::bigint,a.oid::bigint) FROM pg_opclass o JOIN pg_am a ON a.oid=o.opcmethod JOIN pg_namespace n ON n.oid=o.opcnamespace WHERE n.nspname='pg_catalog' AND a.amname='btree' AND o.opcname='uuid_ops'),"
      "(SELECT json_agg(json_build_array(p.oid::bigint,p.proname::text,p.prorettype::bigint,p.pronargs,p.prokind::text,p.provolatile::text,p.prosrc) ORDER BY p.oid) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='pg_catalog' AND p.oid IN(1644,1645,1646,1655)),"
      "(SELECT json_agg(json_build_array(rolname::text,oid::bigint) ORDER BY rolname::text COLLATE \"C\") FROM pg_roles WHERE rolname IN('anon','authenticated','postgres','service_role')),current_setting('default_tablespace'))::text")
@dataclass(frozen=True)
class Stock:
    public:int;private:int;owner:int;plpgsql:int;langsql:int;db:int;refs:tuple;uuidclass:int;roles:tuple
def parse_stock(b):
    x=ph.frame(b,32768);ck(type(x)is list and len(x)==12 and all(m.oid(v)for v in x[:6])and x[0]==2200 and x[1]>=12000 and x[3]>=12000 and x[4]==14 and x[11]=="")
    u=x[8];ck(type(u)is list and len(u)==6 and m.oid(u[0])and u[0]<12000 and ph.equal(u[1:],["uuid_ops",2950,True,0,403]))
    refs=[]
    for q in x[6:8]:
        ck(type(q)is list and len(q)==15 and m.oid(q[0])and q[1]=="r"and type(q[2])is int and 1<=q[2]<=128 and ph.equal(q[3:5],[2950,True])and m.oid(q[5])and m.oid(q[6])and ph.equal(q[7:],[ [q[2]],True,True,True,True,True,[q[2]],[u[0]] ]))
        refs.append((q[0],q[2],q[5],q[6]))
    ck(len({z for q in refs for z in(q[0],q[2],q[3])})==6)
    ck(ph.equal(x[9],[[i,RI[i][0],2279,0,"f","v",RI[i][0]]for i in sorted(RI)]))
    r=x[10];ck(type(r)is list and len(r)==4 and tuple(q[0]for q in r)==("anon","authenticated","postgres","service_role")and all(type(q)is list and len(q)==2 and m.oid(q[1])for q in r)and len({q[1]for q in r})==4 and dict(r)["postgres"]==x[2])
    return Stock(*x[:6],tuple(refs),u[0],ph.freeze(r))
def table_meta_sql():
    return sql("WITH t AS (SELECT c.* FROM pg_class c WHERE c.oid=to_regclass('private.proposal_submission_receipts')), ty AS (SELECT p.* FROM pg_type p JOIN t ON p.oid=t.reltype), tz AS (SELECT c.* FROM pg_class c JOIN t ON c.oid=t.reltoastrelid) SELECT json_build_array("
      "(SELECT json_build_array(t.oid::bigint,t.relnamespace::bigint,t.relowner::bigint,t.reltype::bigint,t.reltoastrelid::bigint,t.relkind::text,t.relpersistence::text,t.relnatts,t.relrowsecurity,t.relforcerowsecurity,t.relispartition,t.relacl IS NULL,"+ph.acl_sql("t.relacl")+",t.reloptions,t.relam::bigint,t.reltablespace::bigint,t.relreplident::text,"+ph.digest_sql("to_jsonb(t)")+") FROM t),"
      "(SELECT COALESCE(json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attnotnull,a.attlen,a.attbyval,a.attalign::text,a.attstorage::text,a.attcompression::text,a.attidentity::text,a.attgenerated::text,a.attisdropped,a.atthasdef,a.atthasmissing,a.attislocal,a.attinhcount,a.attstattarget,a.attndims,a.attacl IS NULL,a.attoptions IS NULL,a.attfdwoptions IS NULL,a.attmissingval IS NULL,"+ph.digest_sql("to_jsonb(a)")+",a.attoptions) ORDER BY a.attnum),'[]'::json) FROM pg_attribute a JOIN t ON a.attrelid=t.oid WHERE a.attnum>0),"
      "(SELECT COALESCE(json_agg(json_build_array(c.oid::bigint,c.conname::text,c.connamespace::bigint,c.contype::text,c.condeferrable,c.condeferred,c.convalidated,c.conparentid::bigint,c.conrelid::bigint,c.contypid::bigint,c.conindid::bigint,c.confrelid::bigint,c.confupdtype::text,c.confdeltype::text,c.confmatchtype::text,c.conislocal,c.coninhcount,c.connoinherit,c.conkey::smallint[],c.confkey::smallint[],c.conpfeqop::bigint[],c.conppeqop::bigint[],c.conffeqop::bigint[],c.confdelsetcols IS NULL,c.conexclop IS NULL,c.conbin IS NULL,"+ph.digest_sql("to_jsonb(c)")+") ORDER BY c.conname::text COLLATE \"C\"),'[]'::json) FROM pg_constraint c JOIN t ON c.conrelid=t.oid),"
      "(SELECT COALESCE(json_agg(json_build_array(c.oid::bigint,c.relname::text,c.relnamespace::bigint,c.relowner::bigint,c.relkind::text,c.relam::bigint,c.reltype::bigint,c.reltablespace::bigint,c.relacl IS NULL,c.reloptions,i.indrelid::bigint,i.indnatts,i.indnkeyatts,i.indisunique,i.indnullsnotdistinct,i.indisprimary,i.indisexclusion,i.indimmediate,i.indisclustered,i.indisvalid,i.indcheckxmin,i.indisready,i.indislive,i.indisreplident,i.indkey::smallint[],i.indclass::oid[]::bigint[],i.indcollation::oid[]::bigint[],i.indoption::smallint[],i.indexprs IS NULL,i.indpred IS NULL,"+ph.digest_sql("to_jsonb(c)")+","+ph.digest_sql("to_jsonb(i)")+") ORDER BY c.oid),'[]'::json) FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid WHERE i.indrelid IN((SELECT oid FROM t),(SELECT oid FROM tz))),"
      "(SELECT COALESCE(json_agg(json_build_array(p.oid::bigint,p.typname::text,p.typnamespace::bigint,p.typowner::bigint,p.typtype::text,p.typrelid::bigint,p.typelem::bigint,p.typarray::bigint,p.typinput::oid::bigint,p.typoutput::oid::bigint,p.typreceive::oid::bigint,p.typsend::oid::bigint,p.typmodin::oid::bigint,p.typmodout::oid::bigint,p.typanalyze::oid::bigint,p.typsubscript::oid::bigint,p.typbasetype::bigint,p.typcollation::bigint,p.typacl IS NULL,"+ph.digest_sql("to_jsonb(p)")+") ORDER BY p.oid),'[]'::json) FROM pg_type p WHERE p.oid IN((SELECT oid FROM ty),(SELECT typarray FROM ty))),"
      "(SELECT json_build_array(tz.oid::bigint,n.nspname::text,tz.relname::text,tz.relkind::text,tz.relowner::bigint,tz.reltype::bigint,tz.reltablespace::bigint,"+ph.digest_sql("to_jsonb(tz)")+") FROM tz JOIN pg_namespace n ON n.oid=tz.relnamespace),"
      "(SELECT COALESCE(json_agg(json_build_array(g.oid::bigint,g.tgrelid::bigint,g.tgname::text,g.tgfoid::bigint,g.tgtype,g.tgenabled::text,g.tgisinternal,g.tgconstrrelid::bigint,g.tgconstrindid::bigint,g.tgconstraint::bigint,g.tgdeferrable,g.tginitdeferred,g.tgnargs,g.tgattr::smallint[],encode(g.tgargs,'hex'),g.tgqual IS NULL,g.tgoldtable IS NULL,g.tgnewtable IS NULL,g.tgparentid::bigint,"+ph.digest_sql("to_jsonb(g)")+") ORDER BY g.oid),'[]'::json) FROM pg_trigger g WHERE g.tgconstraint IN(SELECT c.oid FROM pg_constraint c JOIN t ON c.conrelid=t.oid) OR g.tgrelid IN(SELECT oid FROM t)),"
      "json_build_array((SELECT count(*) FROM pg_policy WHERE polrelid IN(SELECT oid FROM t)),(SELECT count(*) FROM pg_publication_rel WHERE prrelid IN(SELECT oid FROM t)),(SELECT count(*) FROM pg_rewrite WHERE ev_class IN(SELECT oid FROM t)),(SELECT count(*) FROM pg_attrdef WHERE adrelid IN(SELECT oid FROM t))))::text")
def zero_sql(stage):
    stage_ok(stage)
    out=["NOT EXISTS(SELECT 1 FROM auth.users)","NOT EXISTS(SELECT 1 FROM public.matches)"]
    if stage>=206:
        out.append("NOT EXISTS(SELECT 1 FROM private.proposal_submission_receipts)")
        t="'private.proposal_submission_receipts'::regclass::oid"
        for role in("public","anon","authenticated","service_role"):
            for p in m.ALL:
                for right in(p,p+" WITH GRANT OPTION"):out.append("has_table_privilege("+ph.lit(role)+"::name,"+t+","+ph.lit(right)+") IS false")
            for p in("INSERT","UPDATE","SELECT","REFERENCES"):
                out.append("NOT EXISTS(SELECT 1 FROM pg_attribute a WHERE a.attrelid="+t+" AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege("+ph.lit(role)+"::name,a.attrelid,a.attnum,"+ph.lit(p)+") IS DISTINCT FROM false OR has_column_privilege("+ph.lit(role)+"::name,a.attrelid,a.attnum,"+ph.lit(p+" WITH GRANT OPTION")+") IS DISTINCT FROM false))")
        for role in("anon","authenticated","service_role"):
            for right in m.ALL:out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_table_privilege(r.oid,"+t+","+ph.lit(right)+") IS DISTINCT FROM false OR has_table_privilege(r.oid,"+t+","+ph.lit(right+" WITH GRANT OPTION")+") IS DISTINCT FROM false))")
    else:out.append("to_regclass('private.proposal_submission_receipts') IS NULL")
    return tuple(out)
@dataclass(frozen=True)
class Table:
    table:int;typ:int;array:int;toast:int;pkidx:int;toastidx:int;pk:int;fks:tuple;triggers:tuple;raw:tuple
def parse_table(b,stage,st):
    stage_ok(stage);ck(type(st)is Stock)
    x=ph.frame(b,131072);ck(type(x)is list and len(x)==8 and ph.equal(x[7],[0,0,0,0]))
    if stage==205:ck(ph.equal(x[:7],[None,[],[],[],[],None,[]]));return None
    q=x[0];ck(type(q)is list and len(q)==18 and m.oid(q[0])and m.oid(q[3])and m.oid(q[4])and ph.equal(q[1:3],[st.private,st.owner])and ph.equal(q[5:12],["r","p",4,True,False,False,False])and ph.acl(q[12],"t")==m.grants(("postgres",),m.ALL)and ph.equal(q[13:17],[None,2,0,"d"])and m.sha(q[17]))
    tab,typ,toast=q[0],q[3],q[4];ck(len({tab,typ,toast})==3)
    a=x[1];names=("sender_id","request_id","match_id","offer");ck(type(a)is list and len(a)==4)
    versions=[]
    for i,r in enumerate(a,1):
        uuid=i<4
        want=[i,names[i-1],2950 if uuid else 3802,-1,0,True,16 if uuid else -1,False,"c"if uuid else"i","p"if uuid else"x","","","",False,False,False,True,0,None,0,True,False,True,True]
        ck(type(r)is list and len(r)==26 and ph.equal(r[:24],want)and m.sha(r[24]));versions.append(j78.attribute_version(r[25],True))
    ck(len(set(versions))==1)
    cons=x[2];ck(type(cons)is list and len(cons)==3)
    by={r[1]:r for r in cons};ck(set(by)=={NAME+"_pkey",NAME+"_sender_id_fkey",NAME+"_match_id_fkey"}and cons==sorted(cons,key=lambda r:r[1]))
    fks=[]
    pk=by[NAME+"_pkey"];ck(type(pk)is list and len(pk)==27 and m.oid(pk[0])and m.oid(pk[10])and ph.equal(pk[2:10],[st.private,"p",False,False,True,0,tab,0])and ph.equal(pk[11:26],[0," "," "," ",True,0,True,[1,2],None,None,None,None,True,True,True])and m.sha(pk[26]))
    for name,att,ref in(("sender_id",1,st.refs[0]),("match_id",3,st.refs[1])):
        r=by[NAME+"_"+name+"_fkey"];ck(type(r)is list and len(r)==27 and m.oid(r[0])and ph.equal(r[2:26],[st.private,"f",False,False,True,0,tab,0,ref[3],ref[0],"a","c","s",True,0,True,[att],[ref[1]],[2972],[2972],[2972],True,True,True])and m.sha(r[26]));fks.append((r[0],att,ref))
    ck(len({pk[0],*(r[0]for r in fks)})==3)
    z=x[3];ck(type(z)is list and len(z)==2 and z==sorted(z,key=lambda r:r[0]))
    idx={r[10]:r for r in z};ck(set(idx)=={tab,toast});ti=idx[toast];pi=idx[tab]
    for r,n,ns,rel,primary,opclasses in((pi,NAME+"_pkey",st.private,tab,True,[st.uuidclass]*2),(ti,"pg_toast_"+str(tab)+"_index",99,toast,True,[1981,1978])):
        ck(type(r)is list and len(r)==32 and m.oid(r[0])and ph.equal(r[1:30],[n,ns,st.owner,"i",403,0,0,True,None,rel,2,2,True,False,primary,False,True,False,True,False,True,True,False,[1,2],opclasses,[0,0],[0,0],True,True])and m.sha(r[30])and m.sha(r[31]))
    ck(pi[0]==pk[10])
    types=x[4];ck(type(types)is list and len(types)==2 and len({r[0]for r in types})==2);bytype={r[0]:r for r in types};ck(typ in bytype)
    comp=bytype[typ];arrid=comp[7];ck(m.oid(arrid)and arrid in bytype);arr=bytype[arrid]
    ck(type(comp)is list and len(comp)==20 and ph.equal(comp[1:18],[NAME,st.private,st.owner,"c",tab,0,arrid,2290,2291,2402,2403,0,0,0,0,0,0])and comp[18] is True and m.sha(comp[19]))
    ck(type(arr)is list and len(arr)==20 and ph.equal(arr[1:18],["_"+NAME,st.private,st.owner,"b",0,typ,0,750,751,2400,2401,0,0,3816,6179,0,0])and arr[18] is True and m.sha(arr[19]))
    tz=x[5];ck(type(tz)is list and len(tz)==8 and ph.equal(tz[:7],[toast,"pg_toast","pg_toast_"+str(tab),"t",st.owner,0,0])and m.sha(tz[7]))
    tr=x[6];ck(type(tr)is list and len(tr)==8 and tr==sorted(tr,key=lambda r:r[0]))
    fkm={r[0]:r for r in fks};seen=set()
    for r in tr:
        ck(type(r)is list and len(r)==20 and m.oid(r[0])and r[9]in fkm and r[3]in RI)
        oid,_,ref=fkm[r[9]];func=RI[r[3]];key=(oid,r[3]);ck(key not in seen);seen.add(key)
        check=func[2]=="c";rel=tab if check else ref[0];other=ref[0]if check else tab
        ck(ph.equal(r[1:19],[rel,"RI_ConstraintTrigger_"+func[2]+"_"+str(r[0]),r[3],func[1],"O",True,other,ref[3],oid,False,False,0,[],"",True,True,True,0])and m.sha(r[19]))
    ck(seen=={(q[0],i)for q in fks for i in RI})
    ids=[tab,typ,arrid,toast,pi[0],ti[0],pk[0],*(q[0]for q in fks),*(r[0]for r in tr)];ck(len(set(ids))==len(ids))
    return Table(tab,typ,arrid,toast,pi[0],ti[0],pk[0],tuple(fks),tuple((r[0],r[9],r[3])for r in tr),ph.freeze(x))
def extra_sql(t):
 ck(type(t)is Table);ids=(t.table,t.pkidx,t.toast,t.toastidx)
 ck(len(set(ids))==len(ids)and all(m.oid(i)for i in ids))
 return sql("SELECT COALESCE(json_agg(json_build_array(a.attrelid::bigint,a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attnotnull,a.attlen,a.attbyval,a.attalign::text,a.attstorage::text,a.attcompression::text,a.attidentity::text,a.attgenerated::text,a.attisdropped,a.atthasdef,a.atthasmissing,a.attislocal,a.attinhcount,a.attstattarget,a.attndims,a.attacl IS NULL,a.attoptions,a.attfdwoptions IS NULL,a.attmissingval IS NULL,"+ph.digest_sql("to_jsonb(a)")+") ORDER BY a.attrelid,a.attnum),'[]'::json)::text FROM pg_attribute a WHERE a.attrelid IN("+",".join(str(i)+"::oid"for i in ids)+")")
def extra_parse(b,t):
    ck(type(t)is Table);x=ph.frame(b,65536);ck(type(x)is list and all(type(r)is list and len(r)==26 and m.sha(r[-1])for r in x))
    want=[]
    for a in t.raw[1]:
        n,name,typ,l,by,align,storage=a[0],a[1],a[2],a[6],a[7],a[8],a[9]
        want.append(oldtable.extra_shape(t.table,n,name,typ,l,by,align,storage,True,list(a[25])))
        if n<=2:want.append(oldtable.extra_shape(t.pkidx,n,name,typ,l,by,align,storage,False,None))
    for rel in (t.table,t.toast):
        for n,name,dt,size,bv,al in oldtable.SYSTEM:want.append(oldtable.extra_shape(rel,n,name,dt,size,bv,al,"p",True,None))
    for rel,cols in ((t.toast,((1,"chunk_id",26,4,True,"i"),(2,"chunk_seq",23,4,True,"i"),(3,"chunk_data",17,-1,False,"i"))),(t.toastidx,((1,"chunk_id",26,4,True,"i"),(2,"chunk_seq",23,4,True,"i")))):
        for n,name,dt,size,bv,al in cols:want.append(oldtable.extra_shape(rel,n,name,dt,size,bv,al,"p",False,None))
    want.sort(key=lambda r:(r[0],r[1]))
    ck(ph.equal([r[:-1]for r in x],want))
    for a in t.raw[1]:ck(next(r[-1]for r in x if r[:2]==[t.table,a[0]])==a[24])
    return ph.freeze(x)
def specs(stage):
    stage_ok(stage)
    if stage==205:return ()
    q=pin(206)[4];r=pin(207)[4];a=q[0]if stage==206 else r[1]
    v=[(FN1,["p_request_id","p_my_item_ids","p_their_item_id","p_cash_amount_cents","p_quantities"],[2950,2951,2950,23,1007],2950,"plpgsql","v",True,False,a,m.AUTH),
       (FN2,["p_request_id"],[2950],2950,"sql","s",True,False,q[1],m.AUTH)]
    if stage==207:v.append((FN3,["offer"],[3802],3802,"plpgsql","i",False,True,r[0],m.grants(("postgres",),("EXECUTE",))))
    return tuple(v)
def fn_sql(stage):
    z=specs(stage);want=",".join("("+str(i)+","+ph.lit(v[0])+")"for i,v in enumerate(z))if z else "(0,'public.create_proposal_with_receipt(uuid,uuid[],uuid,integer,integer[])')"
    return sql("WITH w(i,sig) AS (VALUES "+want+"), f AS(SELECT w.i,p.* FROM w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) SELECT json_build_array("
      "(SELECT COALESCE(json_agg(json_build_array(f.i,f.oid::bigint,f.pronamespace::bigint,f.proowner::bigint,f.proname::text,f.prorettype::bigint,f.proargtypes::oid[]::bigint[],f.proargnames,f.pronargs,f.pronargdefaults,f.proallargtypes IS NULL,f.proargmodes IS NULL,f.proretset,f.prolang::bigint,f.provolatile::text,f.prosecdef,f.proisstrict,f.proconfig,f.prokind::text,f.proparallel::text,f.proleakproof,f.procost::text,f.prorows::text,f.provariadic::bigint,f.prosupport::oid::bigint,f.protrftypes IS NULL,f.probin IS NULL,f.prosqlbody IS NULL,f.proargdefaults IS NULL,octet_length(convert_to(f.prosrc,'UTF8')),"+ph.digest_sql("f.prosrc")+",f.proacl IS NULL,"+ph.acl_sql("f.proacl")+","+ph.digest_sql("to_jsonb(f)-'i'-'prosrc'")+") ORDER BY f.i),'[]'::json) FROM f),"
      "(SELECT count(*) FROM pg_proc p WHERE p.pronamespace='public'::regnamespace AND p.proname='create_proposal_with_receipt'),(SELECT count(*) FROM pg_proc p WHERE p.pronamespace='public'::regnamespace AND p.proname='get_proposal_submission_receipt'),(SELECT count(*) FROM pg_proc p WHERE p.pronamespace='private'::regnamespace AND p.proname='canonical_proposal_offer'))::text")
def parse_fns(b,stage,st):
    z=specs(stage);x=ph.frame(b,65536);ck(type(x)is list and len(x)==4 and ph.equal(x[1:],[int(stage>=206),int(stage>=206),int(stage>=207)]))
    f=x[0];ck(type(f)is list and len(f)==len(z))
    for i,(r,v)in enumerate(zip(f,z)):
        sig,names,types,res,lang,vol,definer,strict,body,acl=v;schema,name=sig.split("(",1)[0].split(".",1)
        ns=st.public if schema=="public"else st.private;lid=st.plpgsql if lang=="plpgsql"else st.langsql
        ck(type(r)is list and len(r)==34 and type(r[0])is int and r[0]==i and m.oid(r[1])and ph.equal(r[2:29],[ns,st.owner,name,res,types,names,len(types),0,True,True,False,lid,vol,definer,strict,["search_path=\"\""],"f","u",False,"100","0",0,0,True,True,True,True])and ph.equal(r[29:31],body[:2])and r[31]is False and ph.acl(r[32],"f")==acl and m.sha(r[33]))
    ck(len({r[1]for r in f})==len(f));return ph.freeze(f)
def effective(stage):
    out=list(zero_sql(stage))
    for sig,_,_,_,_,_,_,_,_,acl in specs(stage):
        oid=ph.lit(sig)+"::regprocedure::oid";allowed={r[0]for r in acl}
        for role in("public","anon","authenticated","service_role"):
            q=ph.lit(role)+"::name,"+oid+","
            out.extend(("has_function_privilege("+q+"'EXECUTE') IS "+str(role in allowed).lower(),"has_function_privilege("+q+"'EXECUTE WITH GRANT OPTION') IS false"))
        for role in("anon","authenticated","service_role"):
            extra=" OR has_function_privilege(r.oid,"+oid+",'EXECUTE') IS DISTINCT FROM false"if role not in allowed else""
            out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+oid+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+extra+"))")
    return tuple(out)
def expected_deps(stage,st,t,fn):
    stage_ok(stage);ck(type(st)is Stock)
    if stage==205:ck(t is None and fn==());return frozenset(),(),()
    ck(type(t)is Table and type(fn)is tuple and len(fn)==len(specs(stage)))
    keys=set();normal=[];shared=[];roles=dict(st.roles)
    def target(c,o):k=(c,o,0);ck(k not in keys);keys.add(k);return k
    def add(k,c,o,sub=0,kind="n"):
        if not dep.pinned(c,o):normal.append((*k,c,o,sub,kind))
    def acl(k,rights):
        if not dep.pinned(1260,st.owner):shared.append((st.db,*k,1260,st.owner,"o"))
        for role in{r[0]for r in rights}-{"PUBLIC","postgres"}:
            o=roles[role]
            if not dep.pinned(1260,o):shared.append((st.db,*k,1260,o,"a"))
    a=target(1259,t.table);add(a,2615,st.private);acl(a,m.grants(("postgres",),m.ALL))
    b=target(1247,t.typ);add(b,1259,t.table,kind="i")
    a=target(1247,t.array);add(a,1247,t.typ,kind="i")
    a=target(1259,t.toast);add(a,1259,t.table,kind="i")
    a=target(1259,t.toastidx);add(a,1259,t.toast,1,"a");add(a,1259,t.toast,2,"a")
    a=target(1259,t.pkidx);add(a,2606,t.pk,kind="i")
    a=target(2606,t.pk);add(a,1259,t.table,1,"a");add(a,1259,t.table,2,"a")
    for oid,att,ref in t.fks:
        a=target(2606,oid);add(a,1259,t.table,att,"a");add(a,1259,ref[0],ref[1],"n");add(a,1259,ref[3])
    for oid,con,proc in t.triggers:
        a=target(2620,oid);add(a,1255,proc);add(a,2606,con,kind="i")
    for r,v in zip(fn,specs(stage)):
        a=target(1255,r[1]);add(a,2615,r[2]);add(a,2612,r[13]);acl(a,v[-1])
    return frozenset(keys),tuple(sorted(normal)),tuple(sorted(shared))
def parse_deps(b,stage,st,t,fn):
    k,n,s=expected_deps(stage,st,t,fn);x=ph.frame(b,131072)
    # Includes all target outgoing edges, local-db shared ACL/owner edges,
    # and non-target incoming edges (none expected for quoted bodies/owned objects).
    ck(type(x)is list and len(x)==3 and ph.equal(x[0],[list(v)for v in n])and ph.equal(x[1],[list(v)for v in s])and x[2]==[])
    return k,n,s

def directory_sql():
    return sql("WITH n AS (SELECT oid FROM pg_namespace WHERE nspname IN('public','private','auth','storage')), d AS (SELECT 1259 AS c,t.oid FROM pg_class t JOIN n ON t.relnamespace=n.oid UNION ALL SELECT 1255,p.oid FROM pg_proc p JOIN n ON p.pronamespace=n.oid) SELECT json_agg(json_build_array(c,oid::bigint) ORDER BY c,oid)::text FROM d")
def parse_directory(b):
    x=ph.frame(b,262144);ck(type(x)is list and 1<=len(x)<=4096 and all(type(v)is list and len(v)==2 and type(v[0])is int and v[0]in(1255,1259)and m.oid(v[1])for v in x))
    ck(x==sorted(x)and len({tuple(v)for v in x})==len(x));return frozenset(tuple(v)for v in x)
def trigger_directory_sql():
    return sql("SELECT COALESCE(json_agg(json_build_array(g.oid::bigint,g.tgrelid::bigint,g.tgfoid::bigint,g.tgconstraint::bigint,"+ph.digest_sql("to_jsonb(g)")+") ORDER BY g.oid),'[]'::json)::text FROM pg_trigger g WHERE g.tgrelid IN('auth.users'::regclass,'public.matches'::regclass,to_regclass('private.proposal_submission_receipts'))")
def parse_trigger_directory(b,stage,st,t):
    stage_ok(stage);ck(type(st)is Stock)
    x=ph.frame(b,131072);ck(type(x)is list and 1<=len(x)<=2048)
    allowed={q[0]for q in st.refs}|({t.table}if t is not None else set())
    ck(all(type(r)is list and len(r)==5 and all(m.oid(v)for v in r[:3])and r[1]in allowed and type(r[3])is int and 0<=r[3]<=4294967295 and m.sha(r[4])for r in x))
    ck(x==sorted(x,key=lambda r:r[0])and len({r[0]for r in x})==len(x));z=ph.freeze(x)
    if stage>=206:
        ck(type(t)is Table);target=tuple((r[0],r[1],r[3],r[9],r[19])for r in t.raw[6]);ck(len(target)==8 and all(v in z for v in target))
        ck(tuple(r for r in z if r[1]==t.table)==tuple(r for r in target if r[1]==t.table))
    else:ck(t is None)
    return z

@dataclass(frozen=True)
class Receipt:
    stage:int;stock:Stock;table:Table|None;functions:tuple;dependencies:tuple;directory:frozenset;trigger_directory:tuple;attributes:tuple
def transition(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i)and b.stock==a.stock)
    if i==206:
        ck(b.table is None and b.functions==()and b.dependencies==(frozenset(),(),())and a.table is not None and len(a.functions)==2)
        add={(1259,a.table.table),(1259,a.table.pkidx)}|{(1255,r[1])for r in a.functions}
        ck(len(add)==4 and not(b.directory&add)and a.directory==b.directory|add)
        targets={(r[0],r[1],r[3],r[9],r[19])for r in a.table.raw[6]};ck(len(targets)==8 and not(set(b.trigger_directory)&targets)and set(a.trigger_directory)==set(b.trigger_directory)|targets)
    else:
        ck(a.table==b.table and a.attributes==b.attributes and len(b.functions)==2 and len(a.functions)==3 and a.functions[1]==b.functions[1])
        newoid=(1255,a.functions[2][1]);ck(newoid not in b.directory and a.directory==b.directory|{newoid}and a.trigger_directory==b.trigger_directory)
        x,y=b.functions[0],a.functions[0];ck(x[:29]==y[:29]and x[29:31]!=y[29:31]and x[31:]==y[31:])
        k,n,s=b.dependencies;K,N,S=a.dependencies;new=(1255,a.functions[2][1],0)
        ck(K==k|{new}and new not in k and tuple(q for q in N if q[:3]!=new)==n and tuple(q for q in S if q[1:4]!=new)==s)
    return True
def logical_delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is dict and type(a)is dict)
    key=lambda kind,fn: (kind,"public",fn.split("(",1)[0].split(".",1)[1],fn.split("(",1)[1][:-1])
    if i==206:add={key(k,f)for k in("function","function_acl")for f in(FN1,FN2)};change=set()
    else:add=set();change={key("function",FN1)}
    ck(set(a)-set(b)==add and not(set(b)-set(a))and{k for k in set(b)&set(a)if b[k]!=a[k]}==change)
    return True
def labels(stage):stage_ok(stage);return ("stock","table","routines")+(("dependency","attributes")if stage>=206 else())+("directory","trigger_directory","effective",)
def capture(s,stage,emit):
    import j61_control as old
    import j63_meta as prior
    stage_ok(stage);s.write(old.SCOPE)
    emit("stock");s.write(stock_sql());st=parse_stock(s.line(32768))
    emit("table");s.write(table_meta_sql());t=parse_table(s.line(131072),stage,st)
    emit("routines");s.write(fn_sql(stage));fn=parse_fns(s.line(65536),stage,st)
    if stage>=206:
        emit("dependency");keys,_,_=expected_deps(stage,st,t,fn);s.write(dep.edge_sql(keys,st.db));d=parse_deps(s.line(131072),stage,st,t,fn)
        emit("attributes");s.write(extra_sql(t));attrs=extra_parse(s.line(65536),t)
    else:d=(frozenset(),(),());attrs=()
    emit("directory");s.write(directory_sql());directory=parse_directory(s.line(262144))
    emit("trigger_directory");s.write(trigger_directory_sql());td=parse_trigger_directory(s.line(131072),stage,st,t)
    emit("effective");old.scalar(s,prior.bool_sql(effective(stage)));s.write(old.RESTORE)
    return Receipt(stage,st,t,fn,d,directory,td,attrs)
def run(*_):raise ValueError("HELD: requires raw205 and exact complete inherited closure, no SQL")
