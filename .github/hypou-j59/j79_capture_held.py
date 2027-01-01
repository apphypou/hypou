"""Held J79 full isolated #202–205 capture; all SQL read-only metadata.
Use only after exact actual201 and same-run reattested full J78 baseline.
"""
import re
import j61_control as old
import j61_catalog as cat
import j75_capture as old75
import j75_inherited as inc
import j77_pg_metadata_held as ph
import j77_typed_held as m
import j77_dependency_held as dep
import j78_200_201_held as j78
import j78_capture_held as cap78
import j78_complement_held as comp78
import j79_complement_held as comp
import j79_avatar_tables_held as tab
import j79_avatar_routines_held as fun
import j79_avatar_trigger_policy_held as trig
import stock
ck=comp.ck
STAGES=(201,202,203,204,205)
def stage_ok(i):ck(type(i)is int and i in STAGES)
def labels(i):
    stage_ok(i)
    return tuple("table_"+v for v in tab.labels(i))+tuple("routine_"+v for v in fun.labels())+trig.labels()+("combined_edges","legacy_identity","sterile","logical","complement","storage_identity","bucket_inverses","role_ext","message_identity")+tuple("typed_"+v for v in j78.labels())
def independent_sql():
    return ph.enc("SELECT json_build_array("
      "(SELECT json_agg(json_build_array(n.nspname::text||'.'||c.relname::text,c.oid::bigint,c.reltype::bigint,c.relkind::text,c.relowner::bigint) ORDER BY n.nspname::text DESC) FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE c.oid IN('storage.objects'::regclass,'public.profiles'::regclass)),"
      "(SELECT json_agg(json_build_array(n.nspname::text||'.'||c.relname::text,a.attname::text,c.oid::bigint,a.attnum,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attisdropped) ORDER BY n.nspname::text DESC,a.attname::text COLLATE \"C\") FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace JOIN pg_attribute a ON a.attrelid=c.oid WHERE (c.oid='storage.objects'::regclass AND a.attname IN('bucket_id','name')) OR (c.oid='public.profiles'::regclass AND a.attname='avatar_url')),(SELECT oid::bigint FROM pg_database WHERE datname=current_database()))::text")
def identity_parse(b):
    x=ph.frame(b,16384);ck(type(x)is list and len(x)==3 and m.oid(x[2]))
    r,a,db=x;ck(type(r)is list and len(r)==2 and tuple(v[0]for v in r)==trig.RELS and all(type(v)is list and len(v)==5 and v[3]=="r"and all(m.oid(v[k])for k in(1,2,4))for v in r))
    ck(type(a)is list and len(a)==3 and tuple(tuple(v[:2])for v in a)==trig.ATTRS)
    ids={v[0]:v[1]for v in r};ck(all(type(v)is list and len(v)==8 and v[2]==ids[v[0]]and type(v[3])is int and 1<=v[3]<=1600 and ph.equal(v[4:],[25,-1,100,False])for v in a))
    return ph.freeze(x)
def combined(t,f,g):
    ds=[fun.edges(f),trig.edges(g)]+[q[:3]for q in t.proof if q is not None]
    keys=frozenset();normal=[];shared=[]
    for k,n,s in ds:
        ck(type(k)is frozenset and not(keys&k));keys=keys|k;normal.extend(n);shared.extend(s)
    comp.keys_ok(keys);normal=tuple(sorted(normal));shared=tuple(sorted(shared))
    ck(len(set(normal))==len(normal)and len(set(shared))==len(shared))
    return keys,normal,shared
def capture(s,i,readonly,md5,pair,media,cleanup,avatar,bucket,pkg,emit):
    stage_ok(i);ck(type(readonly)is bool and type(pkg)is tuple and len(pkg)==2 and type(pkg[0])is int and 0<pkg[0]<=67108864 and cap78.valid_pin(pkg[1],64))
    bind,_,_=cap78.seal_args(md5,pair,media,cleanup,avatar,bucket)
    t=tab.capture(s,i,lambda v:emit("table_"+v));f=fun.capture(s,i,lambda v:emit("routine_"+v));g=trig.capture(s,i,emit)
    ck(t.stage==f.stage==g.stage==i and t.db==f.stock.db==g.stock.db and t.stock.namespace==f.stock.private and t.stock.owner==f.stock.owner==g.stock.owner)
    emit("combined_edges");keys,norm,shared=combined(t,f,g)
    s.write(old.SCOPE)
    if keys:
        s.write(dep.edge_sql(keys,t.db));raw=ph.frame(s.line(131072),131072);ck(ph.equal(raw,[[list(v)for v in norm],[list(v)for v in shared],[]]))
    else:old.scalar(s,b"SELECT true;\n")
    emit("legacy_identity");s.write(independent_sql());ident=identity_parse(s.line(16384))
    ck(ident[0]==g.stock.rels and ident[1]==g.stock.attrs and ident[2]==t.db and ident[0][0][1]==t.stock.ref[0])
    emit("sterile");inc.sterile187(s,readonly);old.scalar(s,inc.j62.ABSENCE);old.scalar(s,b"SELECT NOT EXISTS(SELECT 1 FROM private.signup_limits);\n")
    emit("logical");q,limit=comp.logical_sql(i);s.write(q);logical=cat.parse((s.line(limit),))
    emit("complement");s.write(comp.stmt(keys));complement=comp78.parse(s.line(comp78.CAP))
    emit("storage_identity");extra=()if g.policy is None else((trig.PKEY,g.policy[0]),)
    ck(len(extra)==int(i==205));s.write(cap78.binding_sql(bind+extra));sr=ph.frame(s.line(256),256);ck(ph.equal(sr,[8+len(extra),md5]))
    emit("bucket_inverses");vals=[]
    for q in (old.BUCKET_SQL,old75.h68.BUCKET_PRIOR_SQL,old75.h68.BUCKET_LEGACY_SQL):
        s.write(q);out=s.line(72);ck(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",out)is not None);vals.append(out)
    ck(vals[0]==b"BUCKET:"+bucket.encode("ascii")+b"\n" and len(set(vals))==3)
    emit("role_ext");s.write(stock.QUERY);st=s.line(71);ck(re.fullmatch(rb"stock:[0-9a-f]{64}\n",st)is not None)
    s.write(inc.j62.EXTENSIONS);ex=s.line(69);ck(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ex)is not None)
    emit("message_identity");s.write(b"SELECT json_build_array(c.oid::bigint,c.reltype::bigint)::text FROM pg_class c WHERE c.oid='public.messages'::regclass AND c.relkind='r';\n")
    ids=ph.frame(s.line(256),256);ck(type(ids)is list and len(ids)==2 and all(m.oid(v)for v in ids));s.write(old.RESTORE)
    pr,d=j78.capture(s,201,*ids,lambda v:emit("typed_"+v))
    ck(type(pr)is j78.Receipt and pr.stage==201 and type(d)is frozenset and len(d)>0)
    roles=dict(pr.stock.roles);ck(roles["authenticated"]==g.stock.role and roles["service_role"]==f.stock.svc and roles["postgres"]==f.stock.owner and f.stock.pub==pr.stock.namespace and f.stock.plpgsql==pr.stock.plpgsql and f.stock.sql==pr.stock.langsql)
    fmap={fun.NAME[v[0]]:v[1]for v in f.functions};ck(trig.bind(g,{v[0]:v[1]for v in ident[0]},{(v[0],v[1]):(v[3],v[4],v[5],v[6])for v in ident[1]},{k:v for k,v in fmap.items()if k in trig.FNS},roles["authenticated"],t.db))
    newdir={(1255,v[1])for v in f.functions}
    for v in t.tables:
        if v is not None:newdir.update(((1259,v.tab),(1259,v.pki)))
    ck(newdir<=d and all((1259,v[1])in d-newdir for v in ident[0]))
    legacy=(201,pr,d-frozenset(newdir),complement,logical,(bind,md5,tuple(vals)),(st,ex,tuple(ids)),pkg)
    return (i,legacy,t,f,g,(keys,norm,shared),ident)
def delta(i,b,a):
    ck(type(i)is int and i in STAGES[1:] and type(b)is tuple and type(a)is tuple and len(b)==len(a)==7 and (b[0],a[0])==(i-1,i))
    ck(b[1]==a[1]and b[6]==a[6]);ck(tab.transition(i,b[2],a[2])and fun.delta(i,b[3],a[3])and trig.transition(i,b[4],a[4]))
    ck(combined(b[2],b[3],b[4])==b[5]and combined(a[2],a[3],a[4])==a[5])
    oldk,oldn,olds=b[5];newk,newn,news=a[5];keep=oldk&newk
    ck(tuple(v for v in oldn if v[:3]in keep)==tuple(v for v in newn if v[:3]in keep)and tuple(v for v in olds if v[1:4]in keep)==tuple(v for v in news if v[1:4]in keep))
    if i!=204:ck(oldk<=newk)
    else:ck(oldk-newk==b[2].proof[0][0] and a[2].proof[1][0]<=newk-oldk)
    return True
def gone(s,i,b):
    ck(type(i)is int and i in STAGES[1:]and b[0]==i-1)
    if i==204:
        s.write(old.SCOPE);old.scalar(s,tab.gone_sql(b[2].stock,b[2].db,b[2].tables[0]));s.write(old.RESTORE)
    else:old.scalar(s,b"SELECT true;\n")
def run(*_):raise ValueError("Held; complete actual predecessor and strict controller required")
