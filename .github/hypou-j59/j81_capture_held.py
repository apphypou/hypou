"""Held J81 full isolated #210–212 capture; all SQL read-only metadata.
Use only after exact actual209 and same-run reattested full J80 baseline.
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
import j81_complement_held as comp
import j80_capture_held as prior80
import j81_publication_chat_held as stage81
import j79_capture_held as prior79
import j80_proposal_held as proposal
import j80_chat_table_held as cht
import j80_chat_routines_held as chf
import j80_chat_index_trigger_policy_held as chm
from dataclasses import replace
from collections import Counter
import j79_avatar_tables_held as tab
import j79_avatar_routines_held as fun
import j79_avatar_trigger_policy_held as trig
import stock
ck=comp.ck
STAGES=(209,210,211,212)
def stage_ok(i):ck(type(i)is int and i in STAGES)
def labels(i):
    stage_ok(i)
    return stage81.labels(i)+prior80.labels(209)+("ratings_independent_identity",)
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
def combined(oldframe,extra):
    ck(type(oldframe)is tuple and len(oldframe)==12 and oldframe[0]==209)
    old=prior80.combined(*oldframe[2:5],*oldframe[7:11]);ck(old==oldframe[5])
    key,norm,shared=stage81.edges(extra)
    k,n,s=old;ck(not(k&key)and len(set(norm))==len(norm)and len(set(shared))==len(shared))
    ck(not(set(n)&set(norm))and not(set(s)&set(shared)))
    return comp.keys_ok(k|key),tuple(sorted(n+norm)),tuple(sorted(s+shared))
def existing_chat_function_sql():
    return ph.enc("SELECT json_build_array(p.oid::bigint,p.proname::text,p.pronamespace::bigint,p.proowner::bigint,p.proargtypes::oid[]::bigint[],p.prorettype::bigint,p.provolatile::text,p.prosecdef,p.proconfig) ::text FROM pg_proc p WHERE p.oid='public.can_access_private_chat_media(text,boolean)'::regprocedure")
def existing_chat_function(b,owner):
    x=ph.frame(b,16384);ck(type(x)is list and len(x)==9 and m.oid(x[0])and ph.equal(x[1:],["can_access_private_chat_media",2200,owner,[25,16],16,"s",True,["search_path=public, storage"]]));return x[0]
def capture(s,i,readonly,md5,pair,media,cleanup,avatar,bucket,pkg,emit):
    stage_ok(i);ck(type(readonly)is bool and type(pkg)is tuple and len(pkg)==2 and type(pkg[0])is int and 0<pkg[0]<=67108864 and cap78.valid_pin(pkg[1],64))
    bind,_,_=cap78.seal_args(md5,pair,media,cleanup,avatar,bucket)
    z=stage81.capture(s,i,emit);ck(z.stage==i)
    t=tab.capture(s,205,lambda v:emit("table_"+v));f=fun.capture(s,205,lambda v:emit("routine_"+v));g=trig.capture(s,205,emit)
    pp=proposal.capture(s,207,lambda v:emit("proposal_"+v));ct=cht.capture(s,209,lambda v:emit("chat_table_"+v));cf=chf.capture(s,209,lambda v:emit("chat_routine_"+v));cm=chm.capture(s,209,emit)
    ck(t.stage==f.stage==g.stage==205 and t.db==f.stock.db==g.stock.db and t.stock.namespace==f.stock.private and t.stock.owner==f.stock.owner==g.stock.owner)
    ck(pp.stage==207 and ct.stage==cf.stage==cm.stage==209 and pp.stock.owner==ct.stock.owner==cf.stock.owner==cm.stock.owner==t.stock.owner and pp.stock.private==ct.stock.namespace==cf.stock.private==t.stock.namespace and pp.stock.db==ct.db==cf.stock.db==cm.stock.db==t.db and ct.stock.ref==t.stock.ref and pp.stock.uuidclass==ct.stock.uuidclass==t.stock.uuidclass and ct.stock.byteaclass==t.stock.byteaclass)
    emit("combined_edges");oldkeys,oldnorm,oldshared=prior80.combined(t,f,g,pp,ct,cf,cm)
    nk,nn,ns=stage81.edges(z);ck(not(oldkeys&nk)and len(set(nn))==len(nn)and len(set(ns))==len(ns)and not(set(oldnorm)&set(nn))and not(set(oldshared)&set(ns)))
    keys,norm,shared=comp.keys_ok(oldkeys|nk),tuple(sorted(oldnorm+nn)),tuple(sorted(oldshared+ns))
    s.write(old.SCOPE)
    if keys:
        s.write(dep.edge_sql(keys,t.db));raw=ph.frame(s.line(131072),131072);ck(ph.equal(raw,[[list(v)for v in norm],[list(v)for v in shared],[]]))
    else:old.scalar(s,b"SELECT true;\n")
    emit("legacy_identity");s.write(independent_sql());ident=identity_parse(s.line(16384))
    ck(ident[0]==g.stock.rels and ident[1]==g.stock.attrs and ident[2]==t.db and ident[0][0][1]==t.stock.ref[0])
    emit("legacy_chat_function");s.write(existing_chat_function_sql());oldchat=existing_chat_function(s.line(16384),t.stock.owner)
    emit("sterile");inc.sterile187(s,readonly);old.scalar(s,inc.j62.ABSENCE);old.scalar(s,b"SELECT NOT EXISTS(SELECT 1 FROM private.signup_limits);\n")
    emit("logical");q,limit=comp.logical_sql(i);s.write(q);logical=cat.parse((s.line(limit),))
    emit("complement");s.write(comp.stmt(keys));complement=comp78.parse(s.line(comp78.CAP))
    emit("storage_identity");extra=()if g.policy is None else((trig.PKEY,g.policy[0]),)
    ck(len(extra)==1);extra+=((chm.NEW,cm.policy[0]),);s.write(cap78.binding_sql(bind+extra));sr=ph.frame(s.line(256),256);ck(ph.equal(sr,[8+len(extra),md5]))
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
    # All raw directory entries come from independent captures; only exact
    # typed new identities may be removed from old equality.
    ck(pp.directory==d and pp.stock.roles==pr.stock.roles and pp.stock.plpgsql==pr.stock.plpgsql and pp.stock.langsql==pr.stock.langsql and pp.stock.public==pr.stock.namespace)
    ck(all((1259,q[0])in d and (1259,q[3])in d for q in pp.stock.refs))
    chatf={chf.NAME[v[0]]:v[1]for v in cf.functions}
    chatf={k:v for k,v in chatf.items()if k in chm.FNS};chatf[chm.FNS[0]]=oldchat
    ck((1255,oldchat)in d and cf.stock.auth==roles["authenticated"] and cf.stock.svc==roles["service_role"])
    chatrels={"public.messages":ids[0],"storage.objects":ident[0][0][1]}
    chatattrs={(v[0],v[1]):(v[3],v[4],v[5],v[6])for v in ident[1]if (v[0],v[1])in chm.ATTRS}
    for row in pr.table.columns:
        if ("public.messages",row[1])in chm.ATTRS:
            ck(row[15]is False);chatattrs[("public.messages",row[1])]=(row[0],row[2],row[3],row[4])
    ck(chm.bind(cm,chatrels,chatattrs,chatf,roles["authenticated"],t.db,pr.table.indexes))
    chatdir={(1255,v[1])for v in cf.functions}
    for v in ct.tables:
        if v is not None:chatdir.update(((1259,v.tab),(1259,v.pki)))
    if cm.index is not None:
        chatdir.add((1259,cm.index[0][0]))
        pr=replace(pr,table=replace(pr.table,indexes=tuple(v for v in pr.table.indexes if v[0]!=chm.INDEX)))
    extra_dir=set()if z.function is None else{(1255,z.function[0])}
    ck(not(chatdir&extra_dir)and chatdir|extra_dir<=d)
    pp=replace(pp,directory=pp.directory-frozenset(chatdir|extra_dir))
    propdir={(1255,v[1])for v in pp.functions}
    if pp.table is not None:propdir.update(((1259,pp.table.table),(1259,pp.table.pkidx)))
    newdir={(1255,v[1])for v in f.functions}
    for v in t.tables:
        if v is not None:newdir.update(((1259,v.tab),(1259,v.pki)))
    ck(not(newdir&propdir)and not((newdir|propdir)&(chatdir|extra_dir)));newdir|=propdir|chatdir|extra_dir
    ck(newdir<=d and all((1259,v[1])in d-newdir for v in ident[0]))
    legacy=(201,pr,d-frozenset(newdir),complement,logical,(bind,md5,tuple(vals)),(st,ex,tuple(ids)),pkg)
    emit("ratings_independent_identity");s.write(old.SCOPE);s.write(ph.enc("SELECT json_build_array(c.oid::bigint,c.reltype::bigint,c.relowner::bigint,c.relkind::text)::text FROM pg_class c WHERE c.oid='public.ratings'::regclass"));rid=ph.frame(s.line(256),256);s.write(old.RESTORE)
    ck(type(rid)is list and len(rid)==4 and all(m.oid(v)for v in rid[:3])and rid[2:]==[t.stock.owner,"r"])
    rstorage=ident[0][0];ck(z.stock.relation==(rstorage[1],rstorage[2],rstorage[4],rstorage[3]))
    zattrs={v[1]:(v[3],v[4],v[5],v[6])for v in ident[1]if v[0]=="storage.objects"}
    ck(stage81.bind(z,rstorage[1],zattrs,t.stock.owner,t.db,t.stock.namespace,f.stock.plpgsql,rid[0],d))
    oldframe=(209,legacy,t,f,g,(oldkeys,oldnorm,oldshared),ident,pp,ct,cf,cm,oldchat)
    ck(combined(oldframe,z)==(keys,norm,shared))
    return (i,oldframe,z,(keys,norm,shared),ph.freeze(rid))
def predecessor(base,prior):
    ck(type(base)is tuple and len(base)==5 and base[0]==209 and base[1]==prior and stage81.edges(base[2])==(frozenset(),(),()) and combined(base[1],base[2])==base[3]);return True
def delta(i,b,a):
    ck(type(i)is int and i in STAGES[1:]and type(b)is tuple and type(a)is tuple and len(b)==len(a)==5 and (b[0],a[0])==(i-1,i))
    ck(b[1]==a[1]and b[4]==a[4]and stage81.transition(i,b[2],a[2])and combined(b[1],b[2])==b[3]and combined(a[1],a[2])==a[3])
    if i!=211:ck(b[3]==a[3])
    else:
        k,n,s=b[3];K,N,S=a[3];nk,nn,ns=stage81.edges(a[2]);ck(K==k|nk and not(k&nk)and N==tuple(sorted(n+nn))and S==tuple(sorted(s+ns)))
    return True
def run(*_):raise ValueError("Held; raw209 and full independently reviewed controller required")
