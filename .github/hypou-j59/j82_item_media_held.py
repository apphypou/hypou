"""Held exact #213–216 item-media serialization/deletion metadata.
No application routine evaluated, no provider/client traffic or SQL execution
outside an independently approved future controller after raw212.
"""
import hashlib
from dataclasses import dataclass
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j77_dependency_held as dep
import j72_meta as c72
import j68_raw as raw
import j62_policy as policy
import j78_200_201_held as j78
import j79_avatar_tables_held as oldtable
ck=m.ck
PIN=[[213,"supabase/migrations/20261108001000_serialize_item_media_cleanup.sql",[4126,"25ce7c752cc0c10c68788d8ff5a01a27ed4411c54b400b68ff9b1726d8e5003d","05b955700a826d2b7c5eb79b3101f232c150f940"],[4111,"207086f6ab98d1703ccf7682788b13d18bd5ac8e5ed60a680fa7c43895bff446","bf9ac0cb228b12a67cd5be62799b85013bd4e5f1"],[[104,"612018ee7f88e467272182ebb07bad80c557fa708b668bd75d0f165bc7ce45f9","50068f276a4f34117f62c51b3bb073fc21e0e992"],[266,"652972586b60651e4bf4715b4e52e55c12a7f5c7e821b31e7ac1a48cd698ae85","539ed5be20698c3ae547382a5fb8f352e4eac539"],[558,"5e7d1953acddf870381da0d075153665b3dfb41a8639c325ccddaed605b97bfa","7922dbff2292c1df5914b3efeee05eacb04da674"],[173,"cb3db5cafa79967c97268f24ddeb13774419e601eb853e6ef92c84a85f99f963","d8504700ef6ed4f07842653863c0f89e8781c1b9"],[1162,"5d0dcde286847964f126bdf81de141ab9c3c235adda8ff26e153d3d0eb9d3b83","80340e8366a6a4dc721c5233bf01c651db4ad529"]]],[214,"supabase/migrations/20261108002000_serialize_direct_item_media_deletion.sql",[1267,"8485cb82480d883b79a805b8967d62d5d72c9bfa0eefb7799f3f1b846b83e132","6783ae1a55458bfda08ce91549699c33a79761be"],[1252,"03e7206f1db70ee5df865197a1f38b099b45e6333257f74534c4129f713eba7c","ede22ff1031e81a8b09e1609fd5dfba2ac961691"],[[547,"253a3be1188c07366c4e73d9b44487c5bfb4dc96ed583f9a23c801b062a5698a","0b56a6f826758c4c7b7b209b89038f461a4638f9"],[62,"e545e49be8115c1377d50fccfd9a319429af3c6ee14ddb07703f52b2eaaec5da","12e11be10f0ef467af118ed9d90b8c5ecce1aa03"],[62,"a51dbbfd0d37ea87f23b216bafdb9731f627ffba992704044c8eb9aeee9ed39c","2ce45a7a785308d5131edda7971805918c180793"]]],[215,"supabase/migrations/20261108003000_enforce_item_upload_cleanup_policies.sql",[655,"e9bbb7b6b9f42fdefb206577d452caec803d96d4d5a2f6f7472c6386945df827","2d2a596e9fe11ad9e2ef0cb696925ad8090c3631"],[640,"ac33ce3f5102abaa90813b6be6b28fe3c7d0333ceea9afc0dc1affc96dfdbc63","07032247dc0639254fd759c38b58561ca1c242c8"],[]],[216,"supabase/migrations/20261108004000_fix_item_media_suffix_check.sql",[761,"f1ff06c76d43b0a18e1c419157d4f6d3d6f3892b059316c0984ad77f29772691","6474087f892dff90c112568e801be4954307dcde"],[746,"2c5fda999f919c85537125a152cc5c3a5602ee735e1aacc0a9fed881fc536758","9e49e88cac013b756a565896acc86159087f7165"],[[579,"b9de560767ed882ce33c280ea15181f34893b2420d911ff7f98a49907a020132","c3e02d4aeeb97d6c4bd079516d0289c348e8a34b"]]]]
STAGES=(212,213,214,215,216);ORDINALS=(213,214,215,216)
TBL="retired_item_media_paths";GUARD="guard_retired_item_media_upload"
NORM="public.normalize_item_media_url(text,text,uuid,uuid)"
IMG="public.can_cleanup_item_image_upload(text)"
VID="public.can_cleanup_item_video_upload(text)"
LOCK="private.lock_item_media_path(text,text)"
REQ="private.require_available_item_media_path(text,text)"
RESERVE="public.reserve_item_media_cleanup(text,text)"
GUARDFN="private.guard_retired_item_media_upload()"
CAN="private.can_delete_item_media(text,text)"
IMAGE="Owners can remove unreferenced item image uploads"
VIDEO="Owners can remove unreferenced item video uploads"
OWN=m.grants(("postgres",),("EXECUTE",));SERVICE=m.grants(("postgres","service_role"),("EXECUTE",))
def stage_ok(st):ck(type(st)is int and st in STAGES)
def pin(i):ck(type(i)is int and i in ORDINALS);return PIN[i-213]
def hashes(v):return [len(v),hashlib.sha256(v).hexdigest(),hashlib.sha1(b"blob "+str(len(v)).encode()+b"\0"+v).hexdigest()]
def admit(i,v):
    q=pin(i);ck(type(v)is bytes and hashes(v)==q[2]and v.startswith(b"BEGIN;\n")and v.endswith(b"COMMIT;\n"))
    d=v[7:-8];ck(hashes(d)==q[3]);parts=d.split(b"$$")
    ck(len(parts)==2*len(q[4])+1 and [hashes(v)for v in parts[1::2]]==q[4]);return d
def sql(s):return ph.enc(s)
def spec(stage):
    stage_ok(stage)
    oldnorm=[1092,"5f6bb2c12dea2d2dd4840069592bcea9ac506aa8c9a9b968ba95bc916b719d75"];oldimg=[494,"071168b398f556ae9ded8fe19f5ce85d97c34eb7dff60ce050d5bf6060aeae32"];oldvid=[368,"61a1e35b6810c45be3c073e2a9ae94fad5baf8134f807970b6a3466eb181cdc7"]
    f=pin(213)[4];g=pin(214)[4];h=pin(216)[4]
    new=stage>=214;conf=["search_path=\"\""]
    v=[(NORM,["p_url","p_bucket","p_owner","p_item"],[25,25,2950,2950],25,"plpgsql","v",["search_path=public, storage"],f[4][:2]if stage>=213 else oldnorm,SERVICE),
       (IMG,["p_path"],[25],16,"sql","v"if new else"s",conf if new else["search_path=public, pg_temp"],g[1][:2]if new else oldimg,m.AUTH),
       (VID,["p_path"],[25],16,"sql","v"if new else"s",conf if new else["search_path=public, pg_temp"],g[2][:2]if new else oldvid,m.AUTH)]
    if stage>=213:
        v.extend([(LOCK,["p_bucket","p_path"],[25,25],2278,"sql","v",conf,f[0][:2],OWN),(REQ,["p_bucket","p_path"],[25,25],2278,"plpgsql","v",conf,f[1][:2],OWN),(RESERVE,["p_bucket","p_path"],[25,25],16,"plpgsql","v",conf,f[2][:2],SERVICE),(GUARDFN,[],[],2279,"plpgsql","v",conf,f[3][:2],OWN)])
    if new:v.append((CAN,["p_bucket","p_path"],[25,25],16,"plpgsql","v",conf,(h[0]if stage==216 else g[0])[:2],OWN))
    return tuple(v)
def stock_sql():
    return sql("SELECT json_build_array('public'::regnamespace::oid::bigint,'private'::regnamespace::oid::bigint,'postgres'::regrole::oid::bigint,(SELECT oid::bigint FROM pg_language WHERE lanname='plpgsql'),(SELECT oid::bigint FROM pg_language WHERE lanname='sql'),(SELECT oid::bigint FROM pg_database WHERE datname=current_database()),'storage.objects'::regclass::oid::bigint,"
      "(SELECT json_agg(json_build_array(attname::text,attnum,atttypid::bigint,atttypmod,attcollation::bigint,attisdropped) ORDER BY attname::text COLLATE \"C\") FROM pg_attribute WHERE attrelid='storage.objects'::regclass AND attname IN('bucket_id','name')),"
      "(SELECT json_build_array(o.oid::bigint,o.opcname::text,o.opcintype::bigint,o.opcdefault,o.opckeytype::bigint,a.oid::bigint) FROM pg_opclass o JOIN pg_am a ON a.oid=o.opcmethod JOIN pg_namespace n ON n.oid=o.opcnamespace WHERE n.nspname='pg_catalog' AND a.amname='btree' AND o.opcname='bytea_ops'),"
      "(SELECT json_build_array(oid::bigint,typname::text,typlen,typbyval,typalign::text,typstorage::text,typcollation::bigint) FROM pg_type WHERE oid=17),"
      "(SELECT json_agg(json_build_array(rolname::text,oid::bigint) ORDER BY rolname::text COLLATE \"C\") FROM pg_roles WHERE rolname IN('anon','authenticated','postgres','service_role')),current_setting('default_tablespace'))::text")
@dataclass(frozen=True)
class Stock:
    public:int;private:int;owner:int;plpgsql:int;langsql:int;db:int;objects:int;attrs:tuple;byteaclass:int;roles:tuple
def parse_stock(b):
    x=ph.frame(b,16384);ck(type(x)is list and len(x)==12 and all(m.oid(v)for v in x[:7])and x[0]==2200 and x[1]>=12000 and x[3]>=12000 and x[4]==14 and x[11]=="")
    a=x[7];ck(type(a)is list and len(a)==2)
    for q,n in zip(a,("bucket_id","name")):ck(type(q)is list and len(q)==6 and q[0]==n and type(q[1])is int and 1<=q[1]<=128 and ph.equal(q[2:],[25,-1,100,False]))
    ck(a[0][1]!=a[1][1]);v=x[8];ck(type(v)is list and len(v)==6 and m.oid(v[0])and v[0]<12000 and ph.equal(v[1:],["bytea_ops",17,True,0,403]))
    ck(ph.equal(x[9],[17,"bytea",-1,False,"i","x",0]))
    r=x[10];ck(type(r)is list and len(r)==4 and tuple(z[0]for z in r)==("anon","authenticated","postgres","service_role")and all(type(z)is list and len(z)==2 and m.oid(z[1])for z in r)and len({z[1]for z in r})==4 and dict(r)["postgres"]==x[2])
    return Stock(*x[:7],ph.freeze(a),v[0],ph.freeze(r))
def table_sql():
    return sql("WITH t AS (SELECT * FROM pg_class WHERE oid=to_regclass('private.retired_item_media_paths')), ty AS(SELECT p.* FROM pg_type p JOIN t ON p.oid=t.reltype),tz AS(SELECT c.* FROM pg_class c JOIN t ON c.oid=t.reltoastrelid) SELECT json_build_array("
      "(SELECT json_build_array(t.oid::bigint,t.relnamespace::bigint,t.relowner::bigint,t.reltype::bigint,t.reltoastrelid::bigint,t.relkind::text,t.relpersistence::text,t.relnatts,t.relrowsecurity,t.relforcerowsecurity,t.relispartition,t.relacl IS NULL,"+ph.acl_sql("t.relacl")+",t.reloptions,t.relam::bigint,t.reltablespace::bigint,t.relreplident::text,"+ph.digest_sql("to_jsonb(t)")+") FROM t),"
      "(SELECT COALESCE(json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attnotnull,a.attlen,a.attbyval,a.attalign::text,a.attstorage::text,a.attcompression::text,a.attidentity::text,a.attgenerated::text,a.attisdropped,a.atthasdef,a.atthasmissing,a.attislocal,a.attinhcount,a.attstattarget,a.attndims,a.attacl IS NULL,a.attoptions IS NULL,a.attfdwoptions IS NULL,a.attmissingval IS NULL,"+ph.digest_sql("to_jsonb(a)")+",a.attoptions) ORDER BY a.attnum),'[]'::json) FROM pg_attribute a JOIN t ON a.attrelid=t.oid WHERE a.attnum>0),"
      "(SELECT COALESCE(json_agg(json_build_array(c.oid::bigint,c.conname::text,c.connamespace::bigint,c.contype::text,c.condeferrable,c.condeferred,c.convalidated,c.conparentid::bigint,c.conrelid::bigint,c.contypid::bigint,c.conindid::bigint,c.confrelid::bigint,c.confupdtype::text,c.confdeltype::text,c.confmatchtype::text,c.conislocal,c.coninhcount,c.connoinherit,c.conkey::smallint[],c.confkey IS NULL,c.conpfeqop IS NULL,c.conppeqop IS NULL,c.conffeqop IS NULL,c.confdelsetcols IS NULL,c.conexclop IS NULL,c.conbin IS NULL,"+ph.digest_sql("to_jsonb(c)")+") ORDER BY c.oid),'[]'::json) FROM pg_constraint c JOIN t ON c.conrelid=t.oid),"
      "(SELECT COALESCE(json_agg(json_build_array(c.oid::bigint,c.relname::text,c.relnamespace::bigint,c.relowner::bigint,c.relkind::text,c.relam::bigint,c.reltype::bigint,c.reltablespace::bigint,c.relacl IS NULL,c.reloptions,i.indrelid::bigint,i.indnatts,i.indnkeyatts,i.indisunique,i.indnullsnotdistinct,i.indisprimary,i.indisexclusion,i.indimmediate,i.indisclustered,i.indisvalid,i.indcheckxmin,i.indisready,i.indislive,i.indisreplident,i.indkey::smallint[],i.indclass::oid[]::bigint[],i.indcollation::oid[]::bigint[],i.indoption::smallint[],i.indexprs IS NULL,i.indpred IS NULL,"+ph.digest_sql("to_jsonb(c)")+","+ph.digest_sql("to_jsonb(i)")+") ORDER BY c.oid),'[]'::json) FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid WHERE i.indrelid IN((SELECT oid FROM t),(SELECT oid FROM tz))),"
      "(SELECT COALESCE(json_agg(json_build_array(p.oid::bigint,p.typname::text,p.typnamespace::bigint,p.typowner::bigint,p.typtype::text,p.typrelid::bigint,p.typelem::bigint,p.typarray::bigint,p.typinput::oid::bigint,p.typoutput::oid::bigint,p.typreceive::oid::bigint,p.typsend::oid::bigint,p.typmodin::oid::bigint,p.typmodout::oid::bigint,p.typanalyze::oid::bigint,p.typsubscript::oid::bigint,p.typbasetype::bigint,p.typcollation::bigint,p.typacl IS NULL,"+ph.digest_sql("to_jsonb(p)")+") ORDER BY p.oid),'[]'::json) FROM pg_type p WHERE p.oid IN((SELECT oid FROM ty),(SELECT typarray FROM ty))),"
      "(SELECT json_build_array(tz.oid::bigint,n.nspname::text,tz.relname::text,tz.relkind::text,tz.relowner::bigint,tz.reltype::bigint,tz.reltablespace::bigint,"+ph.digest_sql("to_jsonb(tz)")+") FROM tz JOIN pg_namespace n ON n.oid=tz.relnamespace),"
      "json_build_array((SELECT count(*) FROM pg_policy WHERE polrelid IN(SELECT oid FROM t)),(SELECT count(*) FROM pg_publication_rel WHERE prrelid IN(SELECT oid FROM t)),(SELECT count(*) FROM pg_rewrite WHERE ev_class IN(SELECT oid FROM t)),(SELECT count(*) FROM pg_attrdef WHERE adrelid IN(SELECT oid FROM t)),(SELECT count(*) FROM pg_trigger WHERE tgrelid IN(SELECT oid FROM t))))::text")
@dataclass(frozen=True)
class Table:
    table:int;typ:int;array:int;toast:int;pkidx:int;toastidx:int;pk:int;raw:tuple
def parse_table(b,stage,st):
    stage_ok(stage);ck(type(st)is Stock);x=ph.frame(b,131072);ck(type(x)is list and len(x)==7 and ph.equal(x[6],[0]*5))
    if stage==212:ck(ph.equal(x[:6],[None,[],[],[],[],None]));return None
    q=x[0];ck(type(q)is list and len(q)==18 and all(m.oid(q[i])for i in(0,3,4))and ph.equal(q[1:3],[st.private,st.owner])and ph.equal(q[5:12],["r","p",1,True,False,False,False])and ph.acl(q[12],"t")==m.grants(("postgres",),m.ALL)and ph.equal(q[13:17],[None,2,0,"d"])and m.sha(q[17]));tb,typ,tz=q[0],q[3],q[4]
    a=x[1];ck(type(a)is list and len(a)==1);r=a[0];ck(type(r)is list and len(r)==26 and ph.equal(r[:24],[1,"path_hash",17,-1,0,True,-1,False,"i","x","","","",False,False,False,True,0,None,0,True,False,True,True])and m.sha(r[24]));j78.attribute_version(r[25],True)
    p=x[2];ck(type(p)is list and len(p)==1);pk=p[0];ck(type(pk)is list and len(pk)==27 and m.oid(pk[0])and m.oid(pk[10])and ph.equal(pk[1:10],[TBL+"_pkey",st.private,"p",False,False,True,0,tb,0])and ph.equal(pk[11:26],[0," "," "," ",True,0,True,[1],True,True,True,True,True,True,True])and m.sha(pk[26]))
    z=x[3];ck(type(z)is list and len(z)==2 and z==sorted(z,key=lambda r:r[0]));rows={v[10]:v for v in z};ck(set(rows)=={tb,tz});pi,ti=rows[tb],rows[tz]
    for r,n,ns,rel,atts,ops in((pi,TBL+"_pkey",st.private,tb,[1],[st.byteaclass]),(ti,"pg_toast_"+str(tb)+"_index",99,tz,[1,2],[1981,1978])):
        count=len(atts);ck(type(r)is list and len(r)==32 and m.oid(r[0])and ph.equal(r[1:30],[n,ns,st.owner,"i",403,0,0,True,None,rel,count,count,True,False,True,False,True,False,True,False,True,True,False,atts,ops,[0]*count,[0]*count,True,True])and m.sha(r[30])and m.sha(r[31]))
    ck(pi[0]==pk[10])
    types=x[4];ck(type(types)is list and len(types)==2 and len({r[0]for r in types})==2);by={r[0]:r for r in types};ck(typ in by);comp=by[typ];ar=comp[7];ck(m.oid(ar)and ar in by)
    ck(type(comp)is list and len(comp)==20 and ph.equal(comp[1:18],[TBL,st.private,st.owner,"c",tb,0,ar,2290,2291,2402,2403,0,0,0,0,0,0])and comp[18] is True and m.sha(comp[19]))
    arr=by[ar];ck(type(arr)is list and len(arr)==20 and ph.equal(arr[1:18],["_"+TBL,st.private,st.owner,"b",0,typ,0,750,751,2400,2401,0,0,3816,6179,0,0])and arr[18] is True and m.sha(arr[19]))
    o=x[5];ck(type(o)is list and len(o)==8 and ph.equal(o[:7],[tz,"pg_toast","pg_toast_"+str(tb),"t",st.owner,0,0])and m.sha(o[7]))
    ids=(tb,typ,ar,tz,pi[0],ti[0],pk[0]);ck(len(set(ids))==len(ids));return Table(*ids,ph.freeze(x))
def extra_sql(t):
 ck(type(t)is Table);ids=(t.table,t.pkidx,t.toast,t.toastidx)
 ck(len(set(ids))==len(ids)and all(m.oid(i)for i in ids))
 return sql("SELECT COALESCE(json_agg(json_build_array(a.attrelid::bigint,a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attnotnull,a.attlen,a.attbyval,a.attalign::text,a.attstorage::text,a.attcompression::text,a.attidentity::text,a.attgenerated::text,a.attisdropped,a.atthasdef,a.atthasmissing,a.attislocal,a.attinhcount,a.attstattarget,a.attndims,a.attacl IS NULL,a.attoptions,a.attfdwoptions IS NULL,a.attmissingval IS NULL,"+ph.digest_sql("to_jsonb(a)")+") ORDER BY a.attrelid,a.attnum),'[]'::json)::text FROM pg_attribute a WHERE a.attrelid IN("+",".join(str(i)+"::oid"for i in ids)+")")
def extra_parse(b,t):
    ck(type(t)is Table);x=ph.frame(b,65536);ck(type(x)is list and all(type(r)is list and len(r)==26 and m.sha(r[-1])for r in x))
    a=t.raw[1][0]
    want=[oldtable.extra_shape(t.table,1,"path_hash",17,-1,False,"i","x",True,list(a[25])),oldtable.extra_shape(t.pkidx,1,"path_hash",17,-1,False,"i","x",False,None)]
    for rel in(t.table,t.toast):
        for n,name,dt,size,bv,al in oldtable.SYSTEM:want.append(oldtable.extra_shape(rel,n,name,dt,size,bv,al,"p",True,None))
    for rel,cols in((t.toast,((1,"chunk_id",26,4,True,"i"),(2,"chunk_seq",23,4,True,"i"),(3,"chunk_data",17,-1,False,"i"))),(t.toastidx,((1,"chunk_id",26,4,True,"i"),(2,"chunk_seq",23,4,True,"i")))):
        for n,name,dt,size,bv,al in cols:want.append(oldtable.extra_shape(rel,n,name,dt,size,bv,al,"p",False,None))
    want.sort(key=lambda r:(r[0],r[1]))
    ck(ph.equal([r[:-1]for r in x],want));ck(next(r[-1]for r in x if r[:2]==[t.table,1])==a[24])
    return ph.freeze(x)
def fn_sql(stage):
    z=spec(stage);want=",".join("("+str(i)+","+ph.lit(v[0])+")"for i,v in enumerate(z))
    names=(NORM,IMG,VID,LOCK,REQ,RESERVE,GUARDFN,CAN)
    absent=[v for v in names if v not in{q[0]for q in z}]
    counts=[]
    for sig in names:
        ns,n=sig.split("(",1)[0].split(".",1)
        counts.append("(SELECT count(*) FROM pg_proc p WHERE p.pronamespace="+ph.lit(ns)+"::regnamespace AND p.proname="+ph.lit(n)+")")
    return sql("WITH w(i,sig) AS(VALUES "+want+"),f AS(SELECT w.i,p.* FROM w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) SELECT json_build_array("
      "(SELECT json_agg(json_build_array(f.i,f.oid::bigint,f.pronamespace::bigint,f.proowner::bigint,f.proname::text,f.prorettype::bigint,f.proargtypes::oid[]::bigint[],f.proargnames,f.pronargs,f.pronargdefaults,f.proallargtypes IS NULL,f.proargmodes IS NULL,f.proretset,f.prolang::bigint,f.provolatile::text,f.prosecdef,f.proisstrict,f.proconfig,f.prokind::text,f.proparallel::text,f.proleakproof,f.procost::text,f.prorows::text,f.provariadic::bigint,f.prosupport::oid::bigint,f.protrftypes IS NULL,f.probin IS NULL,f.prosqlbody IS NULL,f.proargdefaults IS NULL,octet_length(convert_to(f.prosrc,'UTF8')),"+ph.digest_sql("f.prosrc")+",f.proacl IS NULL,"+ph.acl_sql("f.proacl")+","+ph.digest_sql("to_jsonb(f)-'i'-'prosrc'-'provolatile'-'proconfig'")+") ORDER BY f.i) FROM f),json_build_array("+",".join(counts)+"),json_build_array("+(",".join("to_regprocedure("+ph.lit(v)+") IS NULL"for v in absent)if absent else"") +"))::text")
def parse_fns(b,stage,st):
    z=spec(stage);x=ph.frame(b,65536);ck(type(x)is list and len(x)==3 and ph.equal(x[1],[1]*len(z)+[0]*(8-len(z)))and ph.equal(x[2],[True]*(8-len(z))))
    f=x[0];ck(type(f)is list and len(f)==len(z))
    for i,(r,v)in enumerate(zip(f,z)):
        sig,names,types,res,lang,vol,conf,body,acl=v;schema,name=sig.split("(")[0].split(".")
        ck(type(r)is list and len(r)==34 and type(r[0])is int and r[0]==i and m.oid(r[1])and ph.equal(r[2:29],[st.public if schema=="public"else st.private,st.owner,name,res,types,names if names else None,len(types),0,True,True,False,st.plpgsql if lang=="plpgsql"else st.langsql,vol,True,False,conf,"f","u",False,"100","0",0,0,True,True,True,True])and ph.equal(r[29:31],body)and r[31]is False and ph.acl(r[32],"f")==acl and m.sha(r[33]))
    ck(len({r[1]for r in f})==len(f));return ph.freeze(f)
def trigger_sql():
    return sql("SELECT json_build_array((SELECT json_build_array(g.oid::bigint,g.tgrelid::bigint,g.tgname::text,g.tgfoid::bigint,g.tgtype,g.tgenabled::text,g.tgisinternal,g.tgattr::smallint[],g.tgqual IS NULL,g.tgparentid::bigint,g.tgconstrrelid::bigint,g.tgconstrindid::bigint,g.tgconstraint::bigint,g.tgdeferrable,g.tginitdeferred,g.tgnargs,g.tgargs=decode('','hex'),g.tgoldtable IS NULL,g.tgnewtable IS NULL,"+ph.digest_sql("to_jsonb(g)")+") FROM pg_trigger g WHERE g.tgrelid='storage.objects'::regclass AND g.tgname='guard_retired_item_media_upload'),"
      "(SELECT json_agg(json_build_array(g.oid::bigint,g.tgrelid::bigint,g.tgfoid::bigint,"+ph.digest_sql("to_jsonb(g)")+") ORDER BY g.oid) FROM pg_trigger g WHERE g.tgrelid='storage.objects'::regclass))::text")
def parse_trigger(b,stage,st,fn):
    stage_ok(stage);x=ph.frame(b,131072);ck(type(x)is list and len(x)==2)
    d=x[1];ck(type(d)is list and 1<=len(d)<=1024 and all(type(r)is list and len(r)==4 and all(m.oid(q)for q in r[:3])and r[1]==st.objects and m.sha(r[3])for r in d)and d==sorted(d,key=lambda r:r[0])and len({r[0]for r in d})==len(d))
    r=x[0]
    if stage==212:ck(r is None);return None,ph.freeze(d)
    owner=fn[6][1];a=[q[1]for q in st.attrs]
    ck(type(r)is list and len(r)==20 and m.oid(r[0])and ph.equal(r[1:19],[st.objects,GUARD,owner,23,"O",False,a,True,0,0,0,0,False,False,0,True,True,True])and m.sha(r[19]))
    ck([r[0],st.objects,owner,r[19]]in d);return ph.freeze(r),ph.freeze(d)
def policy_sql():
    return sql("SELECT json_agg(json_build_array(p.polname::text,p.oid::bigint,p.polrelid::bigint,p.polcmd::text,p.polpermissive,p.polroles::bigint[],p.polwithcheck IS NULL,pg_get_expr(p.polqual,p.polrelid,true),"+ph.digest_sql("to_jsonb(p)-'oid'-'polqual'")+") ORDER BY p.polname::text COLLATE \"C\")::text FROM pg_policy p WHERE p.polrelid='storage.objects'::regclass AND p.polname IN("+ph.lit(IMAGE)+","+ph.lit(VIDEO)+")")
@dataclass(frozen=True)
class Policy:
    name:str;oid:int;rel:int;role:int;function:int;qual:str;node:object;nonraw:str
def parse_policies(b,pols,ctx,st,fn):
    ck(type(pols)is dict and isinstance(ctx,raw.Context)and ctx.rels["objects"].oid==st.objects)
    obj=ctx.rels["objects"];cols={r.name:r for r in obj.cols}
    for n,att,typ,mod,coll,dr in st.attrs:ck(n in cols and (cols[n].attnum,cols[n].typ,cols[n].typmod,cols[n].coll)==(att,typ,mod,coll))
    role=dict(st.roles)["authenticated"]
    funcs=dict(ctx.functions);specs=((IMAGE,"item-images","can_cleanup_item_image_upload",fn[1][1]),(VIDEO,"item-videos","can_cleanup_item_video_upload",fn[2][1]))
    for _,_,name,oid in specs:
        target=("public."+name,(25,),16)
        ck(oid not in funcs or funcs[oid]==target);funcs[oid]=target
    ex=raw.Context(ctx.rels,funcs,ctx.operators)
    x=ph.frame(b,16384);ck(type(x)is list and len(x)==2)
    out=[]
    for r,(name,bucket,fname,oid)in zip(x,specs):
        k=("storage","objects",name);ck(k in pols);v=pols[k]
        ck(type(r)is list and len(r)==9 and r[0]==name and m.oid(r[1])and ph.equal(r[2:7],[st.objects,"d",True,[role],True])and type(r[7])is str and m.sha(r[8]))
        ck(type(v)is tuple and len(v)==9 and v[:5]==(r[1],st.objects,"d",True,[role])and type(v[5])is str and v[6]is None and v[7]is not None and v[8]is None)
        want=c72.policy_tree(bucket,fname)
        ck(c72.CleanupParser(r[7],fname).parse()==want and raw.project(v[7],ex,("objects",),"read")== (want,16))
        out.append(Policy(name,r[1],st.objects,role,oid,v[5],v[7],r[8]))
    ck(out[0].oid!=out[1].oid);return tuple(out)
def policy_transition(i,b,a,all_before,all_after):
    ck(type(i)is int and i in ORDINALS and type(b)is tuple and type(a)is tuple and len(b)==len(a)==2 and all(type(q)is Policy for q in b+a))
    ck(type(all_before)is dict and type(all_after)is dict and set(all_before)==set(all_after))
    if i!=215:ck(a==b and all_before==all_after);return True
    x,y=b[0],a[0];k=("storage","objects",IMAGE)
    ck(a[1]==b[1]and x.name==y.name==IMAGE and y.oid!=x.oid and y.oid not in{q[0]for q in all_before.values()} and (x.rel,x.role,x.function,x.qual,x.node,x.nonraw)==(y.rel,y.role,y.function,y.qual,y.node,y.nonraw))
    ck(all_before[k][0]==x.oid and all_after[k][0]==y.oid and all_before[k][1:]==all_after[k][1:]and all(all_before[q]==all_after[q]for q in all_before if q!=k))
    return True
def rebind_image(bindings,b,a):
    """Preserve every earlier verified named policy address. Exactly one
    existing image-policy address is replaced by a freshly verified one."""
    ck(type(bindings)is tuple and len(bindings)>=8 and len({n for n,_ in bindings})==len(bindings)and len({o for _,o in bindings})==len(bindings)and all(type(n)is str and m.oid(o)for n,o in bindings))
    ck(type(b)is Policy and type(a)is Policy and b.name==a.name==IMAGE and a.oid!=b.oid and dict(bindings).get(IMAGE)==b.oid and a.oid not in{q[1]for q in bindings})
    ck((a.rel,a.role,a.function,a.qual,a.node,a.nonraw)==(b.rel,b.role,b.function,b.qual,b.node,b.nonraw))
    return tuple((n,a.oid if n==IMAGE else o)for n,o in bindings)
def effective(stage):
    stage_ok(stage);out=["NOT EXISTS(SELECT 1 FROM storage.objects)","NOT EXISTS(SELECT 1 FROM public.item_images)","NOT EXISTS(SELECT 1 FROM public.item_videos)"]
    if stage>=213:
        out.append("NOT EXISTS(SELECT 1 FROM private.retired_item_media_paths)")
        tb="'private.retired_item_media_paths'::regclass::oid"
        for role in("public","anon","authenticated","service_role"):
            for p in m.ALL:out.extend(("has_table_privilege("+ph.lit(role)+"::name,"+tb+","+ph.lit(p)+") IS false","has_table_privilege("+ph.lit(role)+"::name,"+tb+","+ph.lit(p+" WITH GRANT OPTION")+") IS false"))
            for p in("INSERT","UPDATE","SELECT","REFERENCES"):out.extend(("has_column_privilege("+ph.lit(role)+"::name,"+tb+",1::smallint,"+ph.lit(p)+") IS false","has_column_privilege("+ph.lit(role)+"::name,"+tb+",1::smallint,"+ph.lit(p+" WITH GRANT OPTION")+") IS false"))
        for role in("anon","authenticated","service_role"):
            for p in m.ALL:out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_table_privilege(r.oid,"+tb+","+ph.lit(p)+") IS DISTINCT FROM false OR has_table_privilege(r.oid,"+tb+","+ph.lit(p+" WITH GRANT OPTION")+") IS DISTINCT FROM false))")
    else:out.append("to_regclass('private.retired_item_media_paths') IS NULL")
    for sig,_,_,_,_,_,_,_,acl in spec(stage):
        oid=ph.lit(sig)+"::regprocedure::oid";allowed={q[0]for q in acl}
        for role in("public","anon","authenticated","service_role"):
            q=ph.lit(role)+"::name,"+oid+","
            out.extend(("has_function_privilege("+q+"'EXECUTE') IS "+str(role in allowed).lower(),"has_function_privilege("+q+"'EXECUTE WITH GRANT OPTION') IS false"))
        for role in("anon","authenticated","service_role"):
            extra=" OR has_function_privilege(r.oid,"+oid+",'EXECUTE') IS DISTINCT FROM false"if role not in allowed else""
            out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+oid+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+extra+"))")
    return tuple(out)
def expected_deps(stage,st,t,fn,tr,pols):
    stage_ok(stage);keys=set();normal=[];shared=[];roles=dict(st.roles)
    def target(c,o):k=(c,o,0);ck(k not in keys);keys.add(k);return k
    def add(k,c,o,sub=0,kind="n"):
        if not dep.pinned(c,o):normal.append((*k,c,o,sub,kind))
    def acl(k,rights):
        if not dep.pinned(1260,st.owner):shared.append((st.db,*k,1260,st.owner,"o"))
        for role in{q[0]for q in rights}-{"PUBLIC","postgres"}:
            if not dep.pinned(1260,roles[role]):shared.append((st.db,*k,1260,roles[role],"a"))
    for r,v in zip(fn,spec(stage)):
        a=target(1255,r[1]);add(a,2615,r[2]);add(a,2612,r[13]);acl(a,v[-1])
    for p in pols:
        a=target(3256,p.oid);add(a,1259,st.objects,kind="a")
        for q in st.attrs:add(a,1259,st.objects,q[1])
        add(a,1255,p.function)
        if not dep.pinned(1260,p.role):shared.append((st.db,*a,1260,p.role,"r"))
    if stage>=213:
        ck(type(t)is Table and type(tr)is tuple)
        a=target(1259,t.table);add(a,2615,st.private);acl(a,m.grants(("postgres",),m.ALL))
        a=target(1247,t.typ);add(a,1259,t.table,kind="i")
        a=target(1247,t.array);add(a,1247,t.typ,kind="i")
        a=target(1259,t.toast);add(a,1259,t.table,kind="i")
        a=target(1259,t.toastidx);add(a,1259,t.toast,1,"a");add(a,1259,t.toast,2,"a")
        a=target(1259,t.pkidx);add(a,2606,t.pk,kind="i")
        a=target(2606,t.pk);add(a,1259,t.table,1,"a")
        a=target(2620,tr[0]);add(a,1255,tr[3]);add(a,1259,st.objects,kind="a")
        for q in st.attrs:add(a,1259,st.objects,q[1])
    else:ck(t is None and tr is None)
    return frozenset(keys),tuple(sorted(normal)),tuple(sorted(shared))
def parse_deps(b,stage,st,t,fn,tr,pols):
    k,n,s=expected_deps(stage,st,t,fn,tr,pols);x=ph.frame(b,131072)
    ck(type(x)is list and len(x)==3 and ph.equal(x[0],[list(v)for v in n])and ph.equal(x[1],[list(v)for v in s])and x[2]==[])
    return k,n,s
def directory_sql():
    return sql("WITH n AS (SELECT oid FROM pg_namespace WHERE nspname IN('public','private','auth','storage')), d AS(SELECT 1259 AS c,t.oid FROM pg_class t JOIN n ON t.relnamespace=n.oid UNION ALL SELECT 1255,p.oid FROM pg_proc p JOIN n ON p.pronamespace=n.oid) SELECT json_agg(json_build_array(c,oid::bigint) ORDER BY c,oid)::text FROM d")
def parse_directory(b):
    x=ph.frame(b,262144);ck(type(x)is list and 1<=len(x)<=4096 and all(type(r)is list and len(r)==2 and type(r[0])is int and r[0]in(1255,1259)and m.oid(r[1])for r in x)and x==sorted(x)and len({tuple(r)for r in x})==len(x))
    return frozenset(tuple(r)for r in x)
@dataclass(frozen=True)
class Receipt:
    stage:int;stock:Stock;table:Table|None;functions:tuple;trigger:tuple|None;trigger_dir:tuple;policies:tuple;all_policies:dict;dependencies:tuple;directory:frozenset;attributes:tuple
def transition(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i)and b.stock==a.stock)
    ck(policy_transition(i,b.policies,a.policies,b.all_policies,a.all_policies))
    if i==213:
        ck(b.table is None and a.table is not None and b.trigger is None and a.trigger is not None)
        x,y=b.functions[0],a.functions[0];ck(x[:29]==y[:29]and x[29:31]!=y[29:31]and x[31:]==y[31:]and b.functions[1:]==a.functions[1:3])
        adds={(1259,a.table.table),(1259,a.table.pkidx)}|{(1255,r[1])for r in a.functions[3:]}
        ck(len(adds)==6 and not(b.directory&adds)and a.directory==b.directory|adds)
        tr=(a.trigger[0],a.stock.objects,a.trigger[3],a.trigger[19]);ck(tr not in b.trigger_dir and set(a.trigger_dir)==set(b.trigger_dir)|{tr})
    else:
        ck(a.table==b.table and a.attributes==b.attributes and a.trigger==b.trigger and a.trigger_dir==b.trigger_dir)
        if i==214:
            ck(a.functions[0]==b.functions[0]and a.functions[3:7]==b.functions[3:7]and len(a.functions)==8 and len(b.functions)==7)
            for x,y in zip(b.functions[1:3],a.functions[1:3]):
                ck(x[:14]==y[:14]and (x[14],y[14])==("s","v")and x[15:17]==y[15:17]and x[17]!=y[17]and x[18:29]==y[18:29]and x[29:31]!=y[29:31]and x[31:]==y[31:])
            new=(1255,a.functions[7][1]);ck(new not in b.directory and a.directory==b.directory|{new})
        elif i==215:ck(a.functions==b.functions and a.directory==b.directory)
        else:
            ck(a.functions[:7]==b.functions[:7]and a.directory==b.directory)
            x,y=b.functions[7],a.functions[7];ck(x[:29]==y[:29]and x[29:31]!=y[29:31]and x[31:]==y[31:])
    # Every stage's complete dependency rows are independently source-derived
    # and re-read; #215 target policy address uniquely replaced in exact rows.
    ck(b.dependencies==expected_deps(i-1,b.stock,b.table,b.functions,b.trigger,b.policies)and a.dependencies==expected_deps(i,a.stock,a.table,a.functions,a.trigger,a.policies))
    return True
def logical_delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is dict and type(a)is dict)
    key=lambda kind,sig:(kind,"public",sig.split("(")[0].split(".")[1],sig.split("(")[1][:-1])
    add={key(k,RESERVE)for k in("function","function_acl")}if i==213 else set()
    change=({key("function",NORM),("unchanged","storage","trigger","")}if i==213 else {key("function",IMG),key("function",VID)}if i==214 else set())
    ck(set(a)-set(b)==add and not(set(b)-set(a))and{k for k in set(b)&set(a)if b[k]!=a[k]}==change);return True
def labels(stage):stage_ok(stage);return ("stock","table")+(("attributes",)if stage>=213 else())+("routines","storage_trigger","storage_policy_raw","storage_policy_meta","dependency","directory","effective")
def capture(s,stage,ctx,uid,emit):
    import j61_control as old
    import j63_meta as prior
    stage_ok(stage);s.write(old.SCOPE)
    emit("stock");s.write(stock_sql());st=parse_stock(s.line(16384))
    emit("table");s.write(table_sql());t=parse_table(s.line(131072),stage,st)
    if stage>=213:
        emit("attributes");s.write(extra_sql(t));attrs=extra_parse(s.line(65536),t)
    else:attrs=()
    emit("routines");s.write(fn_sql(stage));fn=parse_fns(s.line(65536),stage,st)
    emit("storage_trigger");s.write(trigger_sql());tr,td=parse_trigger(s.line(131072),stage,st,fn)
    s.write(old.RESTORE);emit("storage_policy_raw");identity,allpol=policy.read(s);ck(identity==uid)
    s.write(old.SCOPE);emit("storage_policy_meta");s.write(policy_sql());pols=parse_policies(s.line(16384),allpol,ctx,st,fn)
    emit("dependency");keys,_,_=expected_deps(stage,st,t,fn,tr,pols);s.write(dep.edge_sql(keys,st.db));d=parse_deps(s.line(131072),stage,st,t,fn,tr,pols)
    emit("directory");s.write(directory_sql());di=parse_directory(s.line(262144))
    emit("effective");old.scalar(s,prior.bool_sql(effective(stage)));s.write(old.RESTORE)
    return Receipt(stage,st,t,fn,tr,td,pols,allpol,d,di,attrs)
def gone_sql(before):
    ck(type(before)is Receipt and before.stage==214 and len(before.policies)==2 and before.policies[0].name==IMAGE and m.oid(before.policies[0].oid)and m.oid(before.stock.db))
    oid=str(before.policies[0].oid)+"::oid";db=str(before.stock.db)+"::oid"
    return ("SELECT (NOT EXISTS(SELECT FROM pg_policy p WHERE p.oid="+oid+") AND NOT EXISTS(SELECT FROM pg_depend d WHERE(d.classid=3256 AND d.objid="+oid+") OR(d.refclassid=3256 AND d.refobjid="+oid+")) AND NOT EXISTS(SELECT FROM pg_shdepend d WHERE d.dbid="+db+" AND d.classid=3256 AND d.objid="+oid+")) IS TRUE;\n").encode("ascii")
def run(*_):raise ValueError("HELD: actual212 + full inherited closure required; no SQL")
