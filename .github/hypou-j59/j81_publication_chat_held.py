"""Held J81 #209–212 exact ratings publication membership/no-op, dormant
staged-chat cleanup function and AFTER INSERT trigger metadata. No SQL runner.
Source 212 is digest-only historical DML omission. All statements here are
read-only catalog/effective/emptiness checks, never call app routines."""
from dataclasses import dataclass
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j77_dependency_held as dep
import j79_avatar_trigger_policy_held as oldtrig
import j62_policy as p
ck=m.ck;sql=ph.enc
STAGES=(209,210,211,212);ORDINALS=STAGES[1:]
FQN="private.queue_staged_chat_media_cleanup"
NAME="queue_staged_chat_media_cleanup"
BUCKET="chat-media-private"
REGEX="^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}[.][a-z0-9]+$"
MEMBERS=("blocked_users","call_sessions","conversations","favorites","item_images","item_videos","items","match_items","matches","messages","notifications","profiles","ratings","site_settings","swipes","user_categories","video_likes")
BODY=(414,"090441341a733b163165cfba5e1d64a1f1e072d2fd3dee739af24f22944857a8")
ACL=m.grants(("postgres",),("EXECUTE",))
CL,PROC,TR=1259,1255,2620
def stage_ok(i):ck(type(i)is int and i in STAGES)
def exists(i):stage_ok(i);return i>=211
@dataclass(frozen=True)
class Pub:
    head:tuple;members:tuple
def pub_sql():
    return sql("WITH p AS (SELECT * FROM pg_publication WHERE pubname='supabase_realtime') SELECT json_build_array("
     "(SELECT json_build_array(p.oid::bigint,p.pubname::text,p.pubowner::bigint,p.puballtables,p.pubinsert,p.pubupdate,p.pubdelete,p.pubtruncate,p.pubviaroot,"+ph.digest_sql("to_jsonb(p)")+") FROM p),"
     "(SELECT COALESCE(json_agg(json_build_array(x.oid::bigint,x.prpubid::bigint,x.prrelid::bigint,n.nspname::text,c.relname::text,c.relkind::text,x.prqual IS NULL,x.prattrs IS NULL,"+ph.digest_sql("to_jsonb(x)")+") ORDER BY n.nspname::text COLLATE \"C\",c.relname::text COLLATE \"C\"),'[]'::json) FROM pg_publication_rel x JOIN p ON p.oid=x.prpubid JOIN pg_class c ON c.oid=x.prrelid JOIN pg_namespace n ON n.oid=c.relnamespace),"
     "(SELECT count(*) FROM pg_publication_namespace x JOIN p ON p.oid=x.pnpubid),"
     "(SELECT count(*) FROM pg_publication_tables WHERE pubname='supabase_realtime' AND schemaname='public' AND tablename='ratings'))::text")
def parse_pub(b,owner):
    ck(m.oid(owner));x=ph.frame(b,65536)
    ck(type(x)is list and len(x)==4 and ph.equal(x[2:],[0,1]))
    h,r=x[:2];ck(type(h)is list and len(h)==10 and m.oid(h[0])and ph.equal(h[1:9],["supabase_realtime",owner,False,True,True,True,True,False])and m.sha(h[9]))
    ck(type(r)is list and len(r)==len(MEMBERS)and all(type(v)is list and len(v)==9 and m.oid(v[0])and m.oid(v[2])for v in r))
    ck(tuple(v[4]for v in r)==MEMBERS and len({v[0]for v in r})==len(r)and len({v[2]for v in r})==len(r))
    ck(all(type(v[1])is int and v[1]==h[0]and ph.equal(v[3:8],["public",v[4],"r",True,True])and m.sha(v[8])for v in r))
    return Pub(ph.freeze(h),ph.freeze(r))
def stock_sql():
    return sql("SELECT json_build_array('private'::regnamespace::oid::bigint,'postgres'::regrole::oid::bigint,(SELECT oid::bigint FROM pg_language WHERE lanname='plpgsql'),(SELECT oid::bigint FROM pg_database WHERE datname=current_database()),"
      "(SELECT json_build_array(c.oid::bigint,c.reltype::bigint,c.relowner::bigint,c.relkind::text) FROM pg_class c WHERE c.oid='storage.objects'::regclass),"
      "(SELECT json_agg(json_build_array(a.attname::text,a.attrelid::bigint,a.attnum,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attisdropped) ORDER BY a.attname::text COLLATE \"C\") FROM pg_attribute a WHERE a.attrelid='storage.objects'::regclass AND a.attname IN('bucket_id','name')),"
      "(SELECT json_agg(json_build_array(o.oid::bigint,o.oprcode::oid::bigint,o.oprleft::bigint,o.oprright::bigint,o.oprresult::bigint) ORDER BY o.oid) FROM pg_operator o WHERE o.oid IN(98,1228)))::text")
@dataclass(frozen=True)
class Stock:
    namespace:int;owner:int;plpgsql:int;db:int;relation:tuple;attrs:tuple
def parse_stock(b):
    x=ph.frame(b,16384);ck(type(x)is list and len(x)==7 and all(m.oid(v)for v in x[:4])and x[0]>=12000 and x[2]>=12000)
    r,a,op=x[4:];ck(type(r)is list and len(r)==4 and all(m.oid(v)for v in r[:3])and r[3]=="r")
    ck(type(a)is list and len(a)==2 and all(type(v)is list and len(v)==7 for v in a)and tuple(v[0]for v in a)==("bucket_id","name"))
    ck(all(type(v[1])is int and v[1]==r[0]and type(v[2])is int and 1<=v[2]<=1600 and ph.equal(v[3:],[25,-1,100,False])for v in a)and a[0][2]!=a[1][2])
    ck(ph.equal(op,[[98,67,25,25,16],[1228,1238,25,25,16]]));return Stock(*x[:4],ph.freeze(r),ph.freeze(a))
def rows_sql():
    return sql("WITH f AS (SELECT p.* FROM pg_proc p WHERE p.oid=to_regprocedure('"+FQN+"()')), t AS (SELECT g.* FROM pg_trigger g WHERE g.tgname='"+NAME+"') SELECT json_build_array("
      "(SELECT json_build_array(f.oid::bigint,f.pronamespace::bigint,f.proowner::bigint,f.proname::text,f.prorettype::bigint,f.proargtypes::oid[]::bigint[],f.proargnames,f.pronargs,f.pronargdefaults,f.proallargtypes IS NULL,f.proargmodes IS NULL,f.proretset,f.prolang::bigint,f.provolatile::text,f.prosecdef,f.proisstrict,f.proconfig,f.prokind::text,f.proparallel::text,f.proleakproof,f.procost::text,f.prorows::text,f.provariadic::bigint,f.prosupport::oid::bigint,f.protrftypes IS NULL,f.probin IS NULL,f.prosqlbody IS NULL,f.proargdefaults IS NULL,octet_length(convert_to(f.prosrc,'UTF8')),"+ph.digest_sql("f.prosrc")+",f.proacl IS NULL,"+ph.acl_sql("f.proacl")+","+ph.digest_sql("to_jsonb(f)-'prosrc'")+") FROM f),"
      "(SELECT count(*) FROM pg_proc p WHERE p.pronamespace='private'::regnamespace AND p.proname='"+NAME+"'),"
      "(SELECT COALESCE(json_agg(json_build_array(g.oid::bigint,g.tgname::text,g.tgrelid::bigint,g.tgfoid::bigint,g.tgtype,g.tgenabled::text,g.tgisinternal,g.tgconstrrelid::bigint,g.tgconstrindid::bigint,g.tgconstraint::bigint,g.tgparentid::bigint,g.tgdeferrable,g.tginitdeferred,g.tgnargs,g.tgattr::smallint[],encode(g.tgargs,'hex'),g.tgqual::text,g.tgoldtable::text,g.tgnewtable::text,pg_get_triggerdef(g.oid,false),"+ph.digest_sql("to_jsonb(g)")+") ORDER BY g.oid),'[]'::json) FROM t g))::text")
def condition(s,st):
    ck(type(s)is str and 0<len(s)<=8192 and type(st)is Stock)
    from j62_rte_evolution import Col
    a,b=oldtrig.boolean(p.parse_node(s))
    cols=[Col(v[2],v[0],25,"text",-1,100)for v in st.attrs]
    oldtrig.comparison(a,98,67,2,cols[0],BUCKET);oldtrig.comparison(b,1228,1238,2,cols[1],REGEX)
def defn():
    return "CREATE TRIGGER "+NAME+" AFTER INSERT ON storage.objects FOR EACH ROW WHEN (((new.bucket_id = '"+BUCKET+"'::text) AND (new.name ~* '"+REGEX+"'::text))) EXECUTE FUNCTION "+FQN+"()"
@dataclass(frozen=True)
class Receipt:
    stage:int;stock:Stock;publication:Pub;function:tuple|None;trigger:tuple|None
def parse_rows(b,i,st,pub):
    active=exists(i);ck(type(st)is Stock and type(pub)is Pub)
    x=ph.frame(b,65536);ck(type(x)is list and len(x)==3 and type(x[1])is int and x[1]==int(active))
    if not active:ck(ph.equal(x,[None,0,[]]));return Receipt(i,st,pub,None,None)
    f,t=x[0],x[2];ck(type(f)is list and len(f)==33 and m.oid(f[0]))
    ck(ph.equal(f[1:28],[st.namespace,st.owner,NAME,2279,[],None,0,0,True,True,False,st.plpgsql,"v",True,False,['search_path=""'],"f","u",False,"100","0",0,0,True,True,True,True])and ph.equal(f[28:30],list(BODY))and f[30]is False and ph.acl(f[31],"f")==ACL and m.sha(f[32]))
    ck(type(t)is list and len(t)==1 and type(t[0])is list and len(t[0])==21);t=t[0]
    ck(m.oid(t[0])and ph.equal(t[1:16],[NAME,st.relation[0],f[0],5,"O",False,0,0,0,0,False,False,0,[],""]))
    condition(t[16],st);ck(t[17]is None and t[18]is None and t[19]==defn()and m.sha(t[20]))
    return Receipt(i,st,pub,ph.freeze(f),ph.freeze(t))
def edges(r):
    ck(type(r)is Receipt and type(r.stock)is Stock)
    if not exists(r.stage):ck(r.function is None and r.trigger is None);return frozenset(),(),()
    ck(type(r.function)is tuple and type(r.trigger)is tuple and m.oid(r.function[0])and m.oid(r.trigger[0])and r.function[0]==r.trigger[3])
    st=r.stock;k=(PROC,r.function[0],0);t=(TR,r.trigger[0],0);normal=[];shared=[]
    for cl,oid in ((2615,st.namespace),(2612,st.plpgsql),(1247,2279)):
        if not dep.pinned(cl,oid):normal.append((*k,cl,oid,0,"n"))
    if not dep.pinned(1260,st.owner):shared.append((st.db,*k,1260,st.owner,"o"))
    normal.extend(((*t,PROC,r.function[0],0,"n"),(*t,CL,st.relation[0],0,"a")))
    normal.extend((*t,CL,st.relation[0],v[2],"n")for v in st.attrs)
    return frozenset((k,t)),tuple(sorted(normal)),tuple(sorted(shared))
def parse_edges(b,r):
    k,n,s=edges(r);x=ph.frame(b,65536);ck(ph.equal(x,[[list(v)for v in n],[list(v)for v in s],[]]));return True
def zero_effective(i):
    stage_ok(i)
    out=["NOT EXISTS(SELECT 1 FROM public.background_jobs)","NOT EXISTS(SELECT 1 FROM storage.objects)","NOT EXISTS(SELECT 1 FROM auth.users)","NOT EXISTS(SELECT 1 FROM public.ratings)","NOT EXISTS(SELECT 1 FROM public.messages)","NOT EXISTS(SELECT 1 FROM pg_replication_slots)","NOT EXISTS(SELECT 1 FROM pg_stat_replication)","NOT EXISTS(SELECT 1 FROM pg_stat_subscription WHERE pid IS NOT NULL)"]
    if exists(i):
        ref=ph.lit(FQN+"()")+"::regprocedure::oid"
        for role in ("public","anon","authenticated","service_role"):
            q=ph.lit(role)+"::name";out.extend(("has_function_privilege("+q+","+ref+",'EXECUTE') IS false","has_function_privilege("+q+","+ref+",'EXECUTE WITH GRANT OPTION') IS false"))
        for role in ("anon","authenticated","service_role"):
            out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+ref+",'EXECUTE') IS DISTINCT FROM false OR has_function_privilege(r.oid,"+ref+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false))")
    return tuple(out)
def bind(r,storage,attributes,owner,db,namespace,lang,ratings,directory):
    ck(type(r)is Receipt and type(attributes)is dict and type(directory)is frozenset and all(type(v)is int for v in (storage,owner,db,namespace,lang,ratings)))
    st=r.stock;ck((storage,owner,db,namespace,lang)==(st.relation[0],st.owner,st.db,st.namespace,st.plpgsql))
    ck(attributes=={v[0]:tuple(v[2:6])for v in st.attrs})
    rr=tuple(v for v in r.publication.members if v[4]=="ratings");ck(len(rr)==1 and rr[0][2]==ratings and (1259,ratings)in directory and all((1259,v[2])in directory for v in r.publication.members))
    if r.function is not None:ck((1255,r.function[0])in directory)
    return True
def transition(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i))
    ck(b.stock==a.stock and b.publication==a.publication)
    if i==211:ck(b.function is None and b.trigger is None and a.function is not None and a.trigger is not None)
    else:ck(b.function==a.function and b.trigger==a.trigger and edges(b)==edges(a))
    return True
def labels(i):
    stage_ok(i);return ("ratings_publication","staged_chat_stock","staged_chat_rows")+(("staged_chat_edges",)if exists(i)else())+("staged_chat_effective_empty",)
def capture(s,i,emit):
    import j61_control as old
    import j63_meta as prior
    stage_ok(i);s.write(old.SCOPE)
    # Pub binding owner reattested by independent stock in same transaction;
    # publication raw frame is retained until stock parses.
    emit("ratings_publication");s.write(pub_sql());pr=s.line(65536)
    emit("staged_chat_stock");s.write(stock_sql());st=parse_stock(s.line(16384));pub=parse_pub(pr,st.owner)
    emit("staged_chat_rows");s.write(rows_sql());r=parse_rows(s.line(65536),i,st,pub)
    if exists(i):
        emit("staged_chat_edges");keys,_,_=edges(r);s.write(dep.edge_sql(keys,st.db));parse_edges(s.line(65536),r)
    emit("staged_chat_effective_empty");old.scalar(s,prior.bool_sql(zero_effective(i)));s.write(old.RESTORE);return r
def run(*_):raise ValueError("Held until raw209 terminal and independently reviewed full sterile controller")
