"""Held source-only avatar cleanup reservation and tombstone table contract, #201–205.
No live/direct user records, provider, SQL submission or mutation. All metadata scopes
are hardcoded; old row type/index/constraint/trigger identities must retire at 204.
"""
import j77_pg_metadata_held as ph
import j77_typed_held as m
import j78_200_201_held as j78
from dataclasses import dataclass
ck=m.ck;sql=ph.enc
RI={1644:("RI_FKey_check_ins",5,"c"),1645:("RI_FKey_check_upd",17,"c"),1646:("RI_FKey_cascade_del",9,"a"),1655:("RI_FKey_noaction_upd",17,"a")}
NAMES=("avatar_cleanup_reservations","retired_avatar_paths")
@dataclass(frozen=True)
class Stock:
    namespace:int;owner:int;uuidclass:int;byteaclass:int;ref:tuple
@dataclass(frozen=True)
class Table:
    name:str;tab:int;typ:int;array:int;pki:int;pk:int;toast:int;toastidx:int;fk:int;triggers:tuple;raw:tuple
def table_meta_sql(name):
    ck(name in NAMES);
    return sql("WITH t AS (SELECT c.* FROM pg_class c WHERE c.oid=to_regclass('private."+name+"')), ty AS (SELECT p.* FROM pg_type p JOIN t ON p.oid=t.reltype), tz AS (SELECT c.* FROM pg_class c JOIN t ON c.oid=t.reltoastrelid) SELECT json_build_array("
      "(SELECT json_build_array(t.oid::bigint,t.relnamespace::bigint,t.relowner::bigint,t.reltype::bigint,t.reltoastrelid::bigint,t.relkind::text,t.relpersistence::text,t.relnatts,t.relrowsecurity,t.relforcerowsecurity,t.relispartition,t.relacl IS NULL,"+ph.acl_sql("t.relacl")+",t.reloptions,t.relam::bigint,t.reltablespace::bigint,t.relreplident::text,"+ph.digest_sql("to_jsonb(t)")+") FROM t),"
      "(SELECT COALESCE(json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attnotnull,a.attlen,a.attbyval,a.attalign::text,a.attstorage::text,a.attcompression::text,a.attidentity::text,a.attgenerated::text,a.attisdropped,a.atthasdef,a.atthasmissing,a.attislocal,a.attinhcount,a.attstattarget,a.attndims,a.attacl IS NULL,a.attoptions IS NULL,a.attfdwoptions IS NULL,a.attmissingval IS NULL,"+ph.digest_sql("to_jsonb(a)")+",a.attoptions) ORDER BY a.attnum),'[]'::json) FROM pg_attribute a JOIN t ON a.attrelid=t.oid WHERE a.attnum>0),"
      "(SELECT COALESCE(json_agg(json_build_array(c.oid::bigint,c.conname::text,c.connamespace::bigint,c.contype::text,c.condeferrable,c.condeferred,c.convalidated,c.conparentid::bigint,c.conrelid::bigint,c.contypid::bigint,c.conindid::bigint,c.confrelid::bigint,c.confupdtype::text,c.confdeltype::text,c.confmatchtype::text,c.conislocal,c.coninhcount,c.connoinherit,c.conkey::smallint[],c.confkey::smallint[],c.conpfeqop::bigint[],c.conppeqop::bigint[],c.conffeqop::bigint[],c.confdelsetcols IS NULL,c.conexclop IS NULL,c.conbin IS NULL,"+ph.digest_sql("to_jsonb(c)")+") ORDER BY c.conname::text COLLATE \"C\"),'[]'::json) FROM pg_constraint c JOIN t ON c.conrelid=t.oid),"
      "(SELECT COALESCE(json_agg(json_build_array(c.oid::bigint,c.relname::text,c.relnamespace::bigint,c.relowner::bigint,c.relkind::text,c.relam::bigint,c.reltype::bigint,c.reltablespace::bigint,c.relacl IS NULL,c.reloptions,i.indrelid::bigint,i.indnatts,i.indnkeyatts,i.indisunique,i.indnullsnotdistinct,i.indisprimary,i.indisexclusion,i.indimmediate,i.indisclustered,i.indisvalid,i.indcheckxmin,i.indisready,i.indislive,i.indisreplident,i.indkey::smallint[],i.indclass::oid[]::bigint[],i.indcollation::oid[]::bigint[],i.indoption::smallint[],i.indexprs IS NULL,i.indpred IS NULL,"+ph.digest_sql("to_jsonb(c)")+","+ph.digest_sql("to_jsonb(i)")+") ORDER BY c.oid),'[]'::json) FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid WHERE i.indrelid IN((SELECT oid FROM t),(SELECT oid FROM tz))),"
      "(SELECT COALESCE(json_agg(json_build_array(p.oid::bigint,p.typname::text,p.typnamespace::bigint,p.typowner::bigint,p.typtype::text,p.typrelid::bigint,p.typelem::bigint,p.typarray::bigint,p.typinput::oid::bigint,p.typoutput::oid::bigint,p.typreceive::oid::bigint,p.typsend::oid::bigint,p.typmodin::oid::bigint,p.typmodout::oid::bigint,p.typanalyze::oid::bigint,p.typsubscript::oid::bigint,p.typbasetype::bigint,p.typcollation::bigint,p.typacl IS NULL,"+ph.digest_sql("to_jsonb(p)")+") ORDER BY p.oid),'[]'::json) FROM pg_type p WHERE p.oid IN((SELECT oid FROM ty),(SELECT typarray FROM ty))),"
      "(SELECT json_build_array(tz.oid::bigint,n.nspname::text,tz.relname::text,tz.relkind::text,tz.relowner::bigint,tz.reltype::bigint,tz.reltablespace::bigint,"+ph.digest_sql("to_jsonb(tz)")+") FROM tz JOIN pg_namespace n ON n.oid=tz.relnamespace),"
      "(SELECT COALESCE(json_agg(json_build_array(g.oid::bigint,g.tgrelid::bigint,g.tgname::text,g.tgfoid::bigint,g.tgtype,g.tgenabled::text,g.tgisinternal,g.tgconstrrelid::bigint,g.tgconstrindid::bigint,g.tgconstraint::bigint,g.tgdeferrable,g.tginitdeferred,g.tgnargs,g.tgattr::smallint[],encode(g.tgargs,'hex'),g.tgqual IS NULL,g.tgoldtable IS NULL,g.tgnewtable IS NULL,g.tgparentid::bigint,"+ph.digest_sql("to_jsonb(g)")+") ORDER BY g.oid),'[]'::json) FROM pg_trigger g WHERE g.tgconstraint IN(SELECT c.oid FROM pg_constraint c JOIN t ON c.conrelid=t.oid) OR g.tgrelid IN(SELECT oid FROM t)),"
      "json_build_array((SELECT count(*) FROM pg_policy WHERE polrelid IN(SELECT oid FROM t)),(SELECT count(*) FROM pg_publication_rel WHERE prrelid IN(SELECT oid FROM t)),(SELECT count(*) FROM pg_rewrite WHERE ev_class IN(SELECT oid FROM t)),(SELECT count(*) FROM pg_attrdef WHERE adrelid IN(SELECT oid FROM t))))::text")

def ordinal(i):ck(type(i)is int and i in (201,202,203,204,205))
def present(i,name):
 ordinal(i);ck(name in NAMES)
 return (i==203 if name==NAMES[0]else i>=204)
def parse_table(b,i,name,st):
 ordinal(i);ck(type(st)is Stock and name in NAMES and all(m.oid(x)for x in (st.namespace,st.owner,st.uuidclass,st.byteaclass)) and st.uuidclass!=st.byteaclass)
 ck(type(st.ref)is tuple and len(st.ref)==4 and m.oid(st.ref[0])and type(st.ref[1])is int and 0<st.ref[1]<=1600 and all(m.oid(x)for x in st.ref[2:]))
 x=ph.frame(b,131072);ck(type(x)is list and len(x)==8 and ph.equal(x[7],[0,0,0,0]))
 if not present(i,name):ck(ph.equal(x[:7],[None,[],[],[],[],None,[]]));return None
 uuid=name==NAMES[0];q=x[0]
 ck(type(q)is list and len(q)==18 and m.oid(q[0])and m.oid(q[3])and (q[4]==0 if uuid else m.oid(q[4]))and ph.equal(q[1:3],[st.namespace,st.owner])and ph.equal(q[5:12],["r","p",1,True,False,False,False])and ph.acl(q[12],"t")==m.grants(("postgres",),m.ALL)and ph.equal(q[13:17],[None,2,0,"d"])and m.sha(q[17]))
 tab,typ,toast=q[0],q[3],q[4];col="object_id"if uuid else"path_hash";a=x[1];ck(type(a)is list and len(a)==1)
 r=a[0];want=[1,col,2950 if uuid else 17,-1,0,True,16 if uuid else -1,False,"c"if uuid else"i","p"if uuid else"x","","","",False,False,False,True,0,None,0,True,False,True,True]
 ck(type(r)is list and len(r)==26 and ph.equal(r[:24],want)and m.sha(r[24]));j78.attribute_version(r[25],True)
 cs=x[2];ck(type(cs)is list and len(cs)==(2 if uuid else 1)and all(type(r)is list and len(r)==27 and type(r[1])is str for r in cs)and cs==sorted(cs,key=lambda y:y[1]))
 by={r[1]:r for r in cs};ns={name+"_pkey"}|({name+"_object_id_fkey"}if uuid else set());ck(set(by)==ns)
 pk=by[name+"_pkey"];ck(m.oid(pk[0])and m.oid(pk[10])and ph.equal(pk[2:10],[st.namespace,"p",False,False,True,0,tab,0])and ph.equal(pk[11:26],[0," "," "," ",True,0,True,[1],None,None,None,None,True,True,True])and m.sha(pk[26]))
 fk=0
 if uuid:
  r=by[name+"_object_id_fkey"];fk=r[0];t,at,_,ix=st.ref
  ck(m.oid(fk)and ph.equal(r[2:26],[st.namespace,"f",False,False,True,0,tab,0,ix,t,"a","c","s",True,0,True,[1],[at],[2972],[2972],[2972],True,True,True])and m.sha(r[26]))
 ix=x[3];ck(type(ix)is list and len(ix)==(1 if uuid else 2)and all(type(r)is list and len(r)==32 and m.oid(r[0])for r in ix)and ix==sorted(ix,key=lambda y:y[0]))
 ixm={r[10]:r for r in ix};ck(set(ixm)==({tab}if uuid else{tab,toast}))
 for t,r in ixm.items():
  ispk=t==tab;keys=[1]if ispk else[1,2];ops=([st.uuidclass if uuid else st.byteaclass]if ispk else[1981,1978]);l=len(keys)
  ck(ph.equal(r[1:30],[(name+"_pkey"if ispk else"pg_toast_"+str(tab)+"_index"),(st.namespace if ispk else 99),st.owner,"i",403,0,0,True,None,t,l,l,True,False,True,False,True,False,True,False,True,True,False,keys,ops,[0]*l,[0]*l,True,True])and m.sha(r[30])and m.sha(r[31]))
 ck(ixm[tab][0]==pk[10])
 ty=x[4];ck(type(ty)is list and len(ty)==2 and all(type(r)is list and len(r)==20 and m.oid(r[0])and r[18]is True and m.sha(r[-1])for r in ty));tm={r[0]:r for r in ty};ck(typ in tm);co=tm[typ];aid=co[7];ck(m.oid(aid)and set(tm)=={typ,aid}and typ!=aid)
 ck(ph.equal(co[1:18],[name,st.namespace,st.owner,"c",tab,0,aid,2290,2291,2402,2403,0,0,0,0,0,0])and ph.equal(tm[aid][1:18],["_"+name,st.namespace,st.owner,"b",0,typ,0,750,751,2400,2401,0,0,3816,6179,0,0]))
 tz=x[5];ck(tz is None if uuid else type(tz)is list and len(tz)==8 and ph.equal(tz[:7],[toast,"pg_toast","pg_toast_"+str(tab),"t",st.owner,0,0])and m.sha(tz[7]))
 tr=x[6];ck(type(tr)is list and len(tr)==(4 if uuid else 0)and all(type(r)is list and len(r)==20 and m.oid(r[0])for r in tr)and tr==sorted(tr,key=lambda y:y[0]));seen=set();want=set(RI)if uuid else set()
 for r in tr:
  checkside=r[3]in RI and RI[r[3]][2]=="c";ck(r[3]in RI and r[3]not in seen);seen.add(r[3]);f=RI[r[3]]
  ck(ph.equal(r[1:19],[tab if checkside else st.ref[0],"RI_ConstraintTrigger_"+f[2]+"_"+str(r[0]),r[3],f[1],"O",True,st.ref[0]if checkside else tab,st.ref[3],fk,False,False,0,[],"",True,True,True,0])and m.sha(r[19]))
 ck(seen==want);ids=[tab,typ,aid,pk[0],ixm[tab][0]]+([fk]+[r[0]for r in tr] if uuid else[toast,ixm[toast][0]]);ck(len(set(ids))==len(ids))
 return Table(name,tab,typ,aid,ixm[tab][0],pk[0],toast,0 if uuid else ixm[toast][0],fk,tuple((r[0],r[3])for r in tr),ph.freeze(x))
def run(*_):raise ValueError("Held; typed stock identity, complete dependencies, isolated sources and actual predecessor required")

import j77_dependency_held as dep
def stock_sql():
 def op(t):return "(SELECT json_build_array(o.oid::bigint,o.opcname::text,o.opcintype::bigint,o.opcdefault,o.opckeytype::bigint,a.oid::bigint) FROM pg_opclass o JOIN pg_am a ON a.oid=o.opcmethod JOIN pg_namespace n ON n.oid=o.opcnamespace WHERE n.nspname='pg_catalog' AND a.amname='btree' AND o.opcname='"+t+"_ops')"
 return sql("SELECT json_build_array('private'::regnamespace::oid::bigint,'postgres'::regrole::oid::bigint,"+op("uuid")+","+op("bytea")+","
  "(SELECT json_build_array(c.oid::bigint,c.relkind::text,a.attnum,a.atttypid::bigint,a.attnotnull,k.oid::bigint,k.conindid::bigint,k.conkey::smallint[],i.indisunique,i.indisvalid,i.indisready,i.indislive,i.indisprimary,i.indkey::smallint[],i.indclass::oid[]::bigint[]) FROM pg_class c JOIN pg_attribute a ON a.attrelid=c.oid AND a.attname='id' JOIN pg_constraint k ON k.conrelid=c.oid AND k.contype='p' JOIN pg_index i ON i.indexrelid=k.conindid WHERE c.oid='storage.objects'::regclass),"
  "(SELECT json_agg(json_build_array(p.oid::bigint,p.proname::text,p.prorettype::bigint,p.pronargs,p.prokind::text,p.provolatile::text,p.prosrc) ORDER BY p.oid) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='pg_catalog' AND p.oid IN(1644,1645,1646,1655)),current_setting('default_tablespace'),(SELECT oid::bigint FROM pg_database WHERE datname=current_database()))::text")
def parse_stock(b):
 x=ph.frame(b,16384);ck(type(x)is list and len(x)==8 and m.oid(x[0])and x[0]>=12000 and m.oid(x[1])and x[6]==""and m.oid(x[7]))
 ops=[]
 for r,name,typ in ((x[2],"uuid_ops",2950),(x[3],"bytea_ops",17)):
  ck(type(r)is list and len(r)==6 and m.oid(r[0])and r[0]<12000 and ph.equal(r[1:],[name,typ,True,0,403]));ops.append(r[0])
 ck(ops[0]!=ops[1])
 q=x[4];ck(type(q)is list and len(q)==15 and m.oid(q[0])and q[1]=="r"and type(q[2])is int and 1<=q[2]<=128 and ph.equal(q[3:5],[2950,True])and m.oid(q[5])and m.oid(q[6])and len({q[0],q[5],q[6]})==3 and ph.equal(q[7:],[[q[2]],True,True,True,True,True,[q[2]],[ops[0]]]))
 ck(ph.equal(x[5],[[i,RI[i][0],2279,0,"f","v",RI[i][0]]for i in sorted(RI)]))
 return Stock(x[0],x[1],*ops,(q[0],q[2],q[5],q[6])),x[7]
def edges(st,db,t):
 ck(type(st)is Stock and m.oid(db)and type(t)is Table);keys=set();norm=[];shared=[]
 def target(c,o):k=(c,o,0);ck(m.oid(o)and k not in keys);keys.add(k);return k
 def add(k,c,o,n=0,mode="n"):
  if not dep.pinned(c,o):norm.append((*k,c,o,n,mode))
 a=target(1259,t.tab);add(a,2615,st.namespace)
 if not dep.pinned(1260,st.owner):shared.append((db,*a,1260,st.owner,"o"))
 a=target(1247,t.typ);add(a,1259,t.tab,0,"i")
 a=target(1247,t.array);add(a,1247,t.typ,0,"i")
 a=target(1259,t.pki);add(a,2606,t.pk,0,"i")
 a=target(2606,t.pk);add(a,1259,t.tab,1,"a")
 if t.toast:
  a=target(1259,t.toast);add(a,1259,t.tab,0,"i")
  a=target(1259,t.toastidx);add(a,1259,t.toast,1,"a");add(a,1259,t.toast,2,"a")
 if t.fk:
  a=target(2606,t.fk);add(a,1259,t.tab,1,"a");add(a,1259,st.ref[0],st.ref[1]);add(a,1259,st.ref[3])
  for oid,f in t.triggers:
   a=target(2620,oid);add(a,1255,f);add(a,2606,t.fk,0,"i")
 return frozenset(keys),tuple(sorted(norm)),tuple(sorted(shared))
def parse_edges(raw,st,db,t):
 k,n,s=edges(st,db,t);v=ph.frame(raw,65536);ck(ph.equal(v,[[list(r)for r in n],[list(r)for r in s],[]]));return k,n,s


# Exact additional physical rows projected by the full complement: six
# system attrs on heap/TOAST, simple positive index attrs, and TOAST columns.
# PG17 heap.c SystemAttributeDefinition/AddNewAttributeTuples, index.c
# ConstructTupleDescriptor and toasting.c exact three columns.
SYSTEM=((-6,"tableoid",26,4,True,"i"),(-5,"cmax",29,4,True,"i"),(-4,"xmax",28,4,True,"i"),(-3,"cmin",29,4,True,"i"),(-2,"xmin",28,4,True,"i"),(-1,"ctid",27,6,False,"s"))
def extra_sql(t):
 ck(type(t)is Table);ids=(t.tab,t.pki)+((t.toast,t.toastidx)if t.toast else())
 ck(len(set(ids))==len(ids)and all(m.oid(i)for i in ids))
 return sql("SELECT COALESCE(json_agg(json_build_array(a.attrelid::bigint,a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attnotnull,a.attlen,a.attbyval,a.attalign::text,a.attstorage::text,a.attcompression::text,a.attidentity::text,a.attgenerated::text,a.attisdropped,a.atthasdef,a.atthasmissing,a.attislocal,a.attinhcount,a.attstattarget,a.attndims,a.attacl IS NULL,a.attoptions,a.attfdwoptions IS NULL,a.attmissingval IS NULL,"+ph.digest_sql("to_jsonb(a)")+") ORDER BY a.attrelid,a.attnum),'[]'::json)::text FROM pg_attribute a WHERE a.attrelid IN("+",".join(str(i)+"::oid"for i in ids)+")")
def extra_shape(rel,n,name,typ,l,by,align,storage,notnull,opts):
 return [rel,n,name,typ,-1,0,notnull,l,by,align,storage,"","","",False,False,False,True,0,None,0,True,opts,True,True]
def extra_parse(b,t):
 ck(type(t)is Table);x=ph.frame(b,65536);ck(type(x)is list and all(type(r)is list and len(r)==26 and m.sha(r[-1])for r in x))
 uuid=t.name==NAMES[0];col="object_id"if uuid else"path_hash";typ,l,by,align,storage=(2950,16,False,"c","p")if uuid else(17,-1,False,"i","x")
 a=t.raw[1][0];want=[extra_shape(t.tab,1,col,typ,l,by,align,storage,True,list(a[25])),extra_shape(t.pki,1,col,typ,l,by,align,storage,False,None)]
 for rel in ((t.tab,t.toast)if t.toast else(t.tab,)):
  for n,name,dt,size,bv,al in SYSTEM:want.append(extra_shape(rel,n,name,dt,size,bv,al,"p",True,None))
 if t.toast:
  for rel,cols in ((t.toast,((1,"chunk_id",26,4,True,"i"),(2,"chunk_seq",23,4,True,"i"),(3,"chunk_data",17,-1,False,"i"))),(t.toastidx,((1,"chunk_id",26,4,True,"i"),(2,"chunk_seq",23,4,True,"i")))):
   for n,name,dt,size,bv,al in cols:want.append(extra_shape(rel,n,name,dt,size,bv,al,"p",False,None))
 want.sort(key=lambda r:(r[0],r[1]))
 ck(ph.equal([r[:-1]for r in x],want));ck(next(r[-1]for r in x if r[:2]==[t.tab,1])==a[24])
 return ph.freeze(x)

def zero_effective(i):
 ordinal(i);z=["NOT EXISTS(SELECT 1 FROM auth.users)","NOT EXISTS(SELECT 1 FROM storage.objects)","NOT EXISTS(SELECT 1 FROM public.background_jobs)","NOT EXISTS(SELECT 1 FROM private.signup_limits)"]
 for name in NAMES:
  if not present(i,name):continue
  t="private."+name;k=ph.lit(t)+"::regclass::oid";z.append("NOT EXISTS(SELECT 1 FROM "+t+")")
  for role in ("public","anon","authenticated","service_role"):
   for right in m.ALL:z.append("has_table_privilege("+ph.lit(role)+"::name,"+k+","+ph.lit(right)+") IS false")
   for right in ("INSERT","SELECT","UPDATE","REFERENCES"):z.append("has_any_column_privilege("+ph.lit(role)+"::name,"+k+","+ph.lit(right)+") IS false")
  for role in ("anon","authenticated"):
   z.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND ("+" OR ".join("has_table_privilege(r.oid,"+k+","+ph.lit(right)+") IS DISTINCT FROM false"for right in m.ALL)+"))")
 return tuple(z)
def gone_sql(st,db,old):
 ck(type(old)is Table and old.name==NAMES[0]and m.oid(db));ks,_,_=edges(st,db,old)
 cs={1259:"pg_class",1247:"pg_type",2606:"pg_constraint",2620:"pg_trigger"};ck(all(k in cs and m.oid(o)and v==0 for k,o,v in ks))
 vals=",".join("("+str(k)+"::oid,"+str(o)+"::oid)"for k,o,_ in sorted(ks))
 cond=["NOT EXISTS(SELECT FROM "+table+" a JOIN w ON w.c="+str(k)+" AND w.o=a.oid)"for k,table in cs.items()]+["NOT EXISTS(SELECT FROM pg_depend d JOIN w ON (d.classid=w.c AND d.objid=w.o) OR (d.refclassid=w.c AND d.refobjid=w.o))","NOT EXISTS(SELECT FROM pg_shdepend d JOIN w ON (d.classid=w.c AND d.objid=w.o) OR (d.refclassid=w.c AND d.refobjid=w.o) WHERE d.dbid="+str(db)+"::oid)"]
 return ("WITH w(c,o)AS(VALUES "+vals+") SELECT ("+" AND ".join(cond)+") IS TRUE;\n").encode("ascii")
@dataclass(frozen=True)
class Receipt:
 stage:int;stock:Stock;db:int;tables:tuple;proof:tuple
def labels(i):
 ordinal(i);return ("stock","empty_effective")+tuple(a for n in NAMES for a in ((n,n+"_deps",n+"_attrs")if present(i,n)else(n,)))
def capture(s,i,emit):
 import j61_control as old
 import j63_meta as prior
 ordinal(i);s.write(old.SCOPE);emit("stock");s.write(stock_sql());st,db=parse_stock(s.line(16384))
 emit("empty_effective");old.scalar(s,prior.bool_sql(zero_effective(i)));ts=[];ds=[]
 for name in NAMES:
  emit(name);s.write(table_meta_sql(name));t=parse_table(s.line(131072),i,name,st);ts.append(t)
  if t is None:ds.append(None);continue
  emit(name+"_deps");keys,_,_=edges(st,db,t);s.write(dep.edge_sql(keys,db));proof=parse_edges(s.line(65536),st,db,t)
  emit(name+"_attrs");s.write(extra_sql(t));ds.append(proof+(extra_parse(s.line(65536),t),))
 s.write(old.RESTORE);return Receipt(i,st,db,tuple(ts),tuple(ds))
def transition(i,b,a):
 ck(type(i)is int and i in (202,203,204,205) and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i)and b.stock==a.stock and b.db==a.db)
 ck(all((t is not None)==present(f.stage,n)and (d is None)is(t is None) for f in (b,a)for n,t,d in zip(NAMES,f.tables,f.proof))and len(b.tables)==len(a.tables)==len(b.proof)==len(a.proof)==2)
 if i in (202,205):ck(b.tables==a.tables and b.proof==a.proof)
 if i==204:ck(not(b.proof[0][0]&a.proof[1][0]))
 return True
