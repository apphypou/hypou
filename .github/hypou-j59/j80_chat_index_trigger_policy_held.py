"""Held exact sterile #205–209 chat-media index, triggers and policy metadata.
No SQL runner, app-row access, function invocation or provider; use only in the
reviewed same-run raw205 predecessor, typed table/routine and full complement."""
from dataclasses import dataclass
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j62_policy as p
import j62_rte_evolution as evo
import j68_raw as raw
import j79_avatar_trigger_policy_held as a
ck=m.ck;sql=ph.enc
STAGES=(205,206,207,208,209)
CL,TR,POL,PROC,ROLE=1259,2620,3256,1255,1260
RELS=("public.messages","storage.objects")
ATTRS=(("public.messages","media_url"),("public.messages","deleted_at"),("storage.objects","bucket_id"),("storage.objects","name"))
TYPES=((25,"text",-1,100),(1184,"timestamptz",-1,0),(25,"text",-1,100),(25,"text",-1,100))
FNS=("public.can_access_private_chat_media","private.guard_chat_media_reference","private.guard_chat_media_upload","public.can_delete_private_chat_media")
SIGS=(FNS[0]+"(text,boolean)",FNS[1]+"()",FNS[2]+"()",FNS[3]+"(text)")
TRIGGERS=("guard_chat_media_reference","guard_chat_media_upload")
OLD="Owners can delete private chat media"
NEW="Owners can delete unreferenced private chat media"
INDEX="messages_active_media_url_idx"
BUCKET="chat-media-private"
def stage_ok(i):ck(type(i)is int and i in STAGES)
def which(i):stage_ok(i);return (0,)if i<208 else (0,1,2)if i==208 else (0,1,2,3)
def stock_sql():
    rv=",".join("("+str(i)+","+ph.lit(n)+")"for i,n in enumerate(RELS))
    av=",".join("("+str(i)+","+ph.lit(r)+","+ph.lit(n)+")"for i,(r,n)in enumerate(ATTRS))
    fv=",".join("("+str(i)+","+ph.lit(s)+")"for i,s in enumerate(SIGS))
    return sql("WITH rw(i,n) AS(VALUES "+rv+"), aw(i,rel,n) AS(VALUES "+av+"), fw(i,sig) AS(VALUES "+fv+") SELECT json_build_array("
      "(SELECT json_agg(json_build_array(w.n,c.oid::bigint,c.reltype::bigint,c.relkind::text,c.relowner::bigint) ORDER BY w.i) FROM rw w JOIN pg_class c ON c.oid=to_regclass(w.n)),"
      "(SELECT json_agg(json_build_array(w.rel,w.n,a.attrelid::bigint,a.attnum,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attisdropped) ORDER BY w.i) FROM aw w JOIN pg_attribute a ON a.attrelid=to_regclass(w.rel) AND a.attname=w.n),"
      "(SELECT json_agg(json_build_array(w.i,p.oid::bigint,n.nspname::text,p.proname::text,p.prorettype::bigint,p.proargtypes::oid[]::bigint[],p.pronargs,p.prokind::text,p.provolatile::text,p.prosecdef,p.proconfig,l.lanname::text,p.proowner::bigint) ORDER BY w.i) FROM fw w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig) JOIN pg_namespace n ON n.oid=p.pronamespace JOIN pg_language l ON l.oid=p.prolang),"
      "'authenticated'::regrole::oid::bigint,(SELECT oid::bigint FROM pg_database WHERE datname=current_database()),'postgres'::regrole::oid::bigint,'public'::regnamespace::oid::bigint,"
      "(SELECT json_build_array(o.oid::bigint,o.opcname::text,o.opcintype::bigint,o.opcdefault,o.opckeytype::bigint,o.opcmethod::bigint) FROM pg_opclass o JOIN pg_namespace n ON n.oid=o.opcnamespace WHERE n.nspname='pg_catalog' AND o.opcname='text_ops' AND o.opcmethod=403),"
      "(SELECT json_build_array(o.oid::bigint,o.oprcode::oid::bigint,o.oprleft::bigint,o.oprright::bigint,o.oprresult::bigint) FROM pg_operator o WHERE o.oid=98))::text")
@dataclass(frozen=True)
class Stock:
    rels:tuple;attrs:tuple;funcs:tuple;role:int;db:int;owner:int;pub:int;textclass:int
def parse_stock(b,i):
    ids=which(i);x=ph.frame(b,16384);ck(type(x)is list and len(x)==9 and all(m.oid(v)for v in x[3:7])and x[3]>=12000 and x[3]!=x[5]and x[6]==2200)
    rr,aa,ff,role,db,owner,pub,opc,op=x
    ck(type(rr)is list and len(rr)==2 and all(type(r)is list and len(r)==5 for r in rr)and tuple(r[0]for r in rr)==RELS)
    ck(all(r[3]=="r"and all(m.oid(r[k])for k in(1,2,4))for r in rr)and rr[0][4]==owner and len({r[k]for r in rr for k in(1,2)})==4)
    rel={r[0]:r[1]for r in rr}
    ck(type(aa)is list and len(aa)==4 and all(type(r)is list and len(r)==8 for r in aa)and tuple(tuple(r[:2])for r in aa)==ATTRS)
    for r,(typ,_,tm,cl)in zip(aa,TYPES):
        ck(type(r[2])is int and r[2]==rel[r[0]]and type(r[3])is int and 1<=r[3]<=1600 and ph.equal(r[4:],[typ,tm,cl,False]))
    ck(len({(r[2],r[3])for r in aa})==4)
    ck(type(ff)is list and len(ff)==len(ids))
    out=[]
    for k,r in zip(ids,ff):
        ns,name=FNS[k].split(".");ty=2279 if k in(1,2)else 16;args=[25,16]if k==0 else [25]if k==3 else []
        cfg=["search_path=public, storage"]if k==0 else ['search_path=""']
        ck(type(r)is list and len(r)==13 and type(r[0])is int and r[0]==k and m.oid(r[1])and ph.equal(r[2:],[ns,name,ty,args,len(args),"f","s"if k==0 else"v",True,cfg,"plpgsql",owner]))
        out.append((FNS[k],r[1]))
    ck(len({v[1]for v in out})==len(out)and ph.equal(opc,[3126,"text_ops",25,True,0,403])and ph.equal(op,[98,67,25,25,16]))
    return Stock(ph.freeze(rr),ph.freeze(aa),tuple(out),role,db,owner,pub,3126)
def cols(st):
    ck(type(st)is Stock)
    return {(r,n):evo.Col(at,n,t,ty[1],tm,c)for (r,n,oid,at,t,tm,c,d),ty in zip(st.attrs,TYPES)}
def predicate(s,st):
    ck(type(s)is str and 0<len(s)<=8192 and type(st)is Stock)
    x,y=a.boolean(p.parse_node(s));cc=cols(st)
    for node,k,col in ((x,"1",ATTRS[0]),(y,"0",ATTRS[1])):
        d=raw.start_fields(node,"NULLTEST","arg nulltesttype argisrow location")
        ck({k:v for k,v in d.items()if k!="arg"}=={"nulltesttype":k,"argisrow":"false","location":"@source-offset"})
        evo.var(d["arg"],1,cc[col])
def bool_true(n):
    keys={"consttype":"16","consttypmod":"-1","constcollid":"0","constlen":"1","constbyval":"true","constisnull":"false","location":"@source-offset"}
    ck(type(n)is p.Node and n.tag=="CONST"and p.fieldset(n)==set(keys)|{"constvalue"}and all(p.field(n,k)==v for k,v in keys.items()))
    ck(tuple(v for k,v in n.fields if k==":constvalue")==(("1",p.Group("[",("1","0","0","0","0","0","0","0"))),))
def policy_expr(s,st,i):
    stage_ok(i);ck(type(s)is str and 0<len(s)<=8192)
    x,y=a.boolean(p.parse_node(s));cc=cols(st);a.comparison(x,98,67,1,cc[ATTRS[2]],BUCKET)
    fun=dict(st.funcs)[FNS[3 if i==209 else 0]]
    d=raw.start_fields(y,"FUNCEXPR","funcid funcresulttype funcretset funcvariadic funcformat funccollid inputcollid args location")
    ck({k:v for k,v in d.items()if k!="args"}=={"funcid":str(fun),"funcresulttype":"16","funcretset":"false","funcvariadic":"false","funcformat":"0","funccollid":"0","inputcollid":"100","location":"@source-offset"})
    args=evo.listof(d["args"]);ck(len(args)==(1 if i==209 else 2));evo.var(args[0],1,cc[ATTRS[3]])
    if i<209:bool_true(args[1])
def index_sql():
    return sql("WITH z AS (SELECT to_regclass('public."+INDEX+"') AS oid) SELECT json_build_array("
     "(SELECT json_build_array(c.oid::bigint,c.relname::text,c.relnamespace::bigint,c.relowner::bigint,c.relkind::text,c.relam::bigint,c.reloptions,c.relnatts,c.reltype::bigint,c.reltablespace::bigint,c.relacl IS NULL,c.relrowsecurity,c.relforcerowsecurity,c.relispartition,i.indrelid::bigint,i.indnatts,i.indnkeyatts,i.indisunique,i.indnullsnotdistinct,i.indisprimary,i.indisexclusion,i.indimmediate,i.indisclustered,i.indisvalid,i.indcheckxmin,i.indisready,i.indislive,i.indisreplident,i.indkey::smallint[],i.indcollation::oid[]::bigint[],i.indclass::oid[]::bigint[],i.indoption::smallint[],i.indexprs::text,i.indpred::text,pg_get_expr(i.indpred,i.indrelid,false),pg_get_indexdef(c.oid),"+ph.digest_sql("to_jsonb(c)")+","+ph.digest_sql("to_jsonb(i)")+") FROM pg_class c JOIN pg_index i ON c.oid=i.indexrelid JOIN z ON c.oid=z.oid),"
     "(SELECT COALESCE(json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attnotnull,a.attlen,a.attbyval,a.attalign::text,a.attstorage::text,a.attcompression::text,a.attidentity::text,a.attgenerated::text,a.attisdropped,a.atthasdef,a.atthasmissing,a.attislocal,a.attinhcount,a.attstattarget,a.attndims,a.attacl IS NULL,a.attoptions IS NULL,a.attfdwoptions IS NULL,a.attmissingval IS NULL,"+ph.digest_sql("to_jsonb(a)")+") ORDER BY a.attnum),'[]'::json) FROM pg_attribute a JOIN z ON z.oid=a.attrelid),"
     "(SELECT COALESCE(json_agg(json_build_array(d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.refobjsubid,d.deptype::text) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype),'[]'::json) FROM pg_depend d JOIN z ON z.oid=d.objid WHERE d.classid=1259),"
     "(SELECT count(*) FROM pg_constraint c JOIN z ON z.oid=c.conindid),(SELECT count(*) FROM pg_shdepend d JOIN z ON z.oid=d.objid WHERE d.classid=1259 AND d.dbid=(SELECT oid FROM pg_database WHERE datname=current_database())),(SELECT count(*) FROM pg_depend d JOIN z ON z.oid=d.refobjid WHERE d.refclassid=1259))::text")
def parse_index(b,i,st):
    stage_ok(i);ck(type(st)is Stock);x=ph.frame(b,65536);ck(type(x)is list and len(x)==6 and ph.equal(x[3:],[0,0,0]))
    if i<208:ck(ph.equal(x[:3],[None,[],[]]));return None
    q=x[0];msg=st.rels[0][1];cc=cols(st);media=cc[ATTRS[0]].attnum;deleted=cc[ATTRS[1]].attnum
    ck(type(q)is list and len(q)==38 and m.oid(q[0])and ph.equal(q[1:15],[INDEX,st.pub,st.owner,"i",403,None,1,0,0,True,False,False,False,msg]))
    ck(ph.equal(q[15:28],[1,1,False,False,False,False,True,False,True,False,True,True,False])and ph.equal(q[28:33],[[media],[100],[st.textclass],[0],None]))
    predicate(q[33],st)
    exp="((media_url IS NOT NULL) AND (deleted_at IS NULL))"
    ck(q[34]==exp and q[35]=="CREATE INDEX "+INDEX+" ON public.messages USING btree (media_url) WHERE "+exp and all(m.sha(v)for v in q[36:]))
    z=x[1];ck(type(z)is list and len(z)==1 and type(z[0])is list and len(z[0])==25)
    ck(ph.equal(z[0][:24],[1,"media_url",25,-1,100,False,-1,False,"i","x","","","",False,False,False,True,0,None,0,True,True,True,True])and m.sha(z[0][24]))
    want=sorted([[CL,q[0],0,CL,msg,n,"a"]for n in (media,media,deleted)])
    ck(ph.equal(x[2],want));return ph.freeze(x)
def rows_sql():
    names=",".join(ph.lit(v)for v in TRIGGERS);pols=",".join(ph.lit(v)for v in (OLD,NEW))
    z="WITH t AS(SELECT g.* FROM pg_trigger g WHERE g.tgname IN("+names+")),p AS(SELECT q.* FROM pg_policy q WHERE q.polname IN("+pols+")),z AS(SELECT 2620 AS c,t.oid FROM t UNION ALL SELECT 3256,p.oid FROM p)"
    return sql(z+" SELECT json_build_array("
      "(SELECT COALESCE(json_agg(json_build_array(g.oid::bigint,g.tgname::text,g.tgrelid::bigint,g.tgfoid::bigint,g.tgtype,g.tgenabled::text,g.tgisinternal,g.tgconstrrelid::bigint,g.tgconstrindid::bigint,g.tgconstraint::bigint,g.tgparentid::bigint,g.tgdeferrable,g.tginitdeferred,g.tgnargs,g.tgattr::smallint[],encode(g.tgargs,'hex'),g.tgqual::text,g.tgoldtable::text,g.tgnewtable::text,pg_get_triggerdef(g.oid,false),"+ph.digest_sql("to_jsonb(g)")+") ORDER BY g.tgname::text COLLATE \"C\"),'[]'::json) FROM t g),"
      "(SELECT COALESCE(json_agg(json_build_array(q.oid::bigint,q.polname::text,q.polrelid::bigint,q.polcmd::text,q.polpermissive,q.polroles::bigint[],q.polqual::text,q.polwithcheck::text,pg_get_expr(q.polqual,q.polrelid,false),pg_get_expr(q.polwithcheck,q.polrelid,false),"+ph.digest_sql("to_jsonb(q)")+") ORDER BY q.oid),'[]'::json) FROM p q),"
      "(SELECT COALESCE(json_agg(json_build_array(d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.refobjsubid,d.deptype::text) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype),'[]'::json) FROM pg_depend d JOIN z ON d.classid=z.c AND d.objid=z.oid),"
      "(SELECT COALESCE(json_agg(json_build_array(d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.refobjsubid,d.deptype::text) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype),'[]'::json) FROM pg_depend d JOIN z ON d.refclassid=z.c AND d.refobjid=z.oid),"
      "(SELECT COALESCE(json_agg(json_build_array(d.dbid::bigint,d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.deptype::text) ORDER BY d.dbid,d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.deptype),'[]'::json) FROM pg_shdepend d JOIN z ON d.classid=z.c AND d.objid=z.oid WHERE d.dbid=(SELECT oid FROM pg_database WHERE datname=current_database())))::text")
@dataclass(frozen=True)
class Receipt:
    stage:int;stock:Stock;index:tuple|None;triggers:tuple;policy:tuple;outgoing:tuple;shared:tuple
def parse_rows(b,i,st,ix):
    stage_ok(i);ck(type(st)is Stock and (ix is None)is(i<208));x=ph.frame(b,65536);ck(type(x)is list and len(x)==5 and x[3]==[])
    tt,pp,dd,_,sd=x;cc=cols(st);fn=dict(st.funcs);msg,storage=(v[1]for v in st.rels)
    ck(type(tt)is list and len(tt)==(2 if i>=208 else 0)and all(type(r)is list and len(r)==21 and m.oid(r[0])for r in tt))
    ck(tuple(r[1]for r in tt)==(TRIGGERS if i>=208 else ()));expected=[]
    def dep(c,o,rc,ro,sub,kind):return [c,o,0,rc,ro,sub,kind]
    for k,r in enumerate(tt):
        rid=msg if k==0 else storage;fid=fn[FNS[k+1]];ids=[cc[v].attnum for v in ((ATTRS[0],)if k==0 else ATTRS[2:])]
        deparse=("CREATE TRIGGER "+TRIGGERS[k]+" BEFORE INSERT OR UPDATE OF "+("media_url ON public.messages"if k==0 else"bucket_id, name ON storage.objects")+" FOR EACH ROW EXECUTE FUNCTION "+FNS[k+1]+"()")
        ck(ph.equal(r[2:19],[rid,fid,23,"O",False,0,0,0,0,False,False,0,ids,"",None,None,None])and r[19]==deparse and m.sha(r[20]))
        expected.extend((dep(TR,r[0],PROC,fid,0,"n"),dep(TR,r[0],CL,rid,0,"a")))
        expected.extend(dep(TR,r[0],CL,rid,n,"n")for n in ids)
    ck(type(pp)is list and len(pp)==1 and type(pp[0])is list and len(pp[0])==11)
    q=pp[0];f=fn[FNS[3 if i==209 else 0]]
    ck(m.oid(q[0])and ph.equal(q[1:6],[NEW if i==209 else OLD,storage,"d",True,[st.role]]))
    policy_expr(q[6],st,i)
    deparse="((bucket_id = 'chat-media-private'::text) AND "+(FNS[3]+"(name)"if i==209 else FNS[0]+"(name, true)")+")"
    ck(q[7]is None and q[8]==deparse and q[9]is None and m.sha(q[10]))
    expected.extend((dep(POL,q[0],PROC,f,0,"n"),dep(POL,q[0],CL,storage,0,"a")))
    expected.extend(dep(POL,q[0],CL,storage,cc[v].attnum,"n")for v in ATTRS[2:])
    ck(ph.equal(dd,sorted(expected))and ph.equal(sd,[[st.db,POL,q[0],0,ROLE,st.role,"r"]]))
    ck(len({r[0]for r in tt}|{q[0]})==len(tt)+1)
    out=sorted(ph.freeze(dd)+(ix[2]if ix is not None else()))
    return Receipt(i,st,ix,ph.freeze(tt),ph.freeze(q),tuple(out),ph.freeze(sd))
def edges(r):
    ck(type(r)is Receipt and type(r.stock)is Stock)
    keys=frozenset([(POL,r.policy[0],0)]+[(TR,v[0],0)for v in r.triggers]+([]if r.index is None else [(CL,r.index[0][0],0)]))
    ck(len(keys)==1+len(r.triggers)+int(r.index is not None)and all(x[:3]in keys for x in r.outgoing)and all(x[1:4]in keys for x in r.shared))
    # Preserve exact duplicate media_url key+predicate AUTO edges, no broad deduplication.
    from collections import Counter
    ct=Counter(r.outgoing);want={}if r.index is None else{(CL,r.index[0][0],0,CL,r.stock.rels[0][1],cols(r.stock)[ATTRS[0]].attnum,"a"):2}
    ck(all(ct[k]==v for k,v in want.items())and all(v==want.get(k,1)for k,v in ct.items()))
    ck(r.outgoing==tuple(sorted(r.outgoing))and r.shared==tuple(sorted(r.shared)))
    return keys,r.outgoing,r.shared
def transition(i,b,a):
    ck(type(i)is int and i in STAGES[1:] and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i));x,y=b.stock,a.stock
    ck((x.rels,x.attrs,x.role,x.db,x.owner,x.pub,x.textclass)==(y.rels,y.attrs,y.role,y.db,y.owner,y.pub,y.textclass)and y.funcs[:len(x.funcs)]==x.funcs)
    if i<208:ck(b.index==a.index==None and b.triggers==a.triggers==()and a.policy==b.policy and a.outgoing==b.outgoing and a.shared==b.shared and x==y)
    elif i==208:ck(b.index is None and a.index is not None and b.triggers==() and len(a.triggers)==2 and b.policy==a.policy)
    else:ck(a.index==b.index and a.triggers==b.triggers and len(a.triggers)==2 and b.policy[1]==OLD and a.policy[1]==NEW and a.policy[0]!=b.policy[0])
    bk,bn,bs=edges(b);ak,an,aps=edges(a);keep=bk&ak
    ck(tuple(v for v in bn if v[:3]in keep)==tuple(v for v in an if v[:3]in keep)and tuple(v for v in bs if v[1:4]in keep)==tuple(v for v in aps if v[1:4]in keep))
    ck(bk<=ak if i<209 else bk-ak=={(POL,b.policy[0],0)}and ak-bk=={(POL,a.policy[0],0)})
    return True
def bind(r,relations,attributes,functions,role,db,indexdir):
    ck(type(r)is Receipt and type(relations)is dict and type(attributes)is dict and type(functions)is dict and type(indexdir)is tuple)
    st=r.stock;ck(relations=={v[0]:v[1]for v in st.rels}and attributes=={(v[0],v[1]):tuple(v[3:7])for v in st.attrs}and functions==dict(st.funcs))
    ck(type(role)is int and type(db)is int and role==st.role and db==st.db)
    exact=tuple(v for v in indexdir if v[0]==INDEX)
    if r.index is None:ck(exact==())
    else:ck(exact==((INDEX,r.index[0][0],*r.index[0][36:]),))
    return True
def gone_sql(r):
    ck(type(r)is Receipt and r.stage==208 and r.policy[1]==OLD and m.oid(r.policy[0])and m.oid(r.stock.db))
    o=str(r.policy[0])+"::oid";db=str(r.stock.db)+"::oid"
    return sql("SELECT (NOT EXISTS(SELECT 1 FROM pg_policy WHERE oid="+o+") AND NOT EXISTS(SELECT 1 FROM pg_depend WHERE (classid=3256 AND objid="+o+") OR (refclassid=3256 AND refobjid="+o+")) AND NOT EXISTS(SELECT 1 FROM pg_shdepend WHERE dbid="+db+" AND ((classid=3256 AND objid="+o+") OR (refclassid=3256 AND refobjid="+o+")))) IS TRUE")
def labels():return ("chat_media_stock","chat_media_index","chat_media_trigger_policy")
def capture(s,i,emit):
    import j61_control as old
    stage_ok(i);s.write(old.SCOPE)
    emit(labels()[0]);s.write(stock_sql());st=parse_stock(s.line(16384),i)
    emit(labels()[1]);s.write(index_sql());ix=parse_index(s.line(65536),i,st)
    emit(labels()[2]);s.write(rows_sql());r=parse_rows(s.line(65536),i,st,ix);edges(r)
    s.write(old.RESTORE);return r
def run(*_):raise ValueError("Held until complete same-run actual205 typed/physical complement and controller")
