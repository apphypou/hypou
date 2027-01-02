"""Held J85 full isolated #224–226 capture; all SQL read-only metadata.
Use only after exact actual223 and same-run reattested full J84 baseline.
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
import j85_complement_held as comp
import j84_capture_held as prior84
import j85_avatar_queue_held as queue
import j85_avatar_routine_held as avfn
import j85_send_held as send
import j85_discard_audio_held as discard
import j83_capture_held as prior83
import j84_auth_item_held as authitem
import j84_trade_event_held as trade
import j82_capture_held as prior82
import j83_worker_held as worker
import j83_item_staged_held as staged
import j81_capture_held as prior81
import j82_item_media_held as item
import j68_raw as rawctx
import j62_rte_evolution as evo
import j62_policy as policy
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
STAGES=(223,224,225,226)
def stage_ok(i):ck(type(i)is int and i in STAGES)
def labels(i):
    stage_ok(i)
    return tuple("discard_"+v for v in discard.labels(i))+prior84.labels(223)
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
def context_sql():
    return ph.enc("SELECT json_build_array(current_setting('standard_conforming_strings'),'pg_catalog.\"default\"'::regcollation::oid::bigint,(SELECT json_build_array(c.oid::bigint,c.reltype::bigint,c.relowner::bigint,c.relkind::text) FROM pg_class c WHERE c.oid='storage.objects'::regclass),(SELECT json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,format_type(a.atttypid,a.atttypmod),a.atttypmod,a.attcollation::bigint,a.attisdropped,"+ph.digest_sql("to_jsonb(a)")+") ORDER BY a.attnum) FROM pg_attribute a WHERE a.attrelid='storage.objects'::regclass AND a.attnum>0),(SELECT json_build_array(o.oid::bigint,o.oprcode::oid::bigint,o.oprleft::bigint,o.oprright::bigint,o.oprresult::bigint) FROM pg_operator o WHERE o.oid=98))::text")
def parse_context(b,uidraw):
    x=ph.frame(b,65536);uid=ph.frame(uidraw,128)
    ck(type(uid)is list and len(uid)==2 and m.oid(uid[0])and uid[1]==2950 and type(uid[1])is int)
    ck(type(x)is list and len(x)==5 and ph.equal(x[:2],["on",100])and ph.equal(x[4],[98,67,25,25,16]))
    r,a=x[2:4];ck(type(r)is list and len(r)==4 and all(m.oid(v)for v in r[:3])and r[3]=="r")
    ck(type(a)is list and 2<=len(a)<=256 and len({v[1]for v in a})==len(a))
    cols=[]
    for i,v in enumerate(a,1):
        ck(type(v)is list and len(v)==8 and type(v[0])is int and v[0]==i and type(v[1])is str and 1<=len(v[1])<=128 and m.oid(v[2])and type(v[3])is str and 1<=len(v[3])<=128 and type(v[4])is int and type(v[5])is int and 0<=v[5]<=4294967295 and v[6]is False and m.sha(v[7]))
        if v[1]in("bucket_id","name"):ck(ph.equal(v[2:7],[25,"text",-1,100,False]))
        cols.append(evo.Col(*v[:6]))
    ck({v.name for v in cols}>={"bucket_id","name"})
    ctx=rawctx.Context({"objects":evo.Rel(r[0],"objects",tuple(cols))},{},{98:("=",67,25,16)})
    return ctx,tuple(uid),ph.freeze(x)
def merge(a,b):
    k,n,s=a;K,N,S=b
    ck(not(k&K)and len(set(N))==len(N)and len(set(S))==len(S)and not(set(n)&set(N))and not(set(s)&set(S)))
    return comp.keys_ok(k|K),tuple(sorted(n+N)),tuple(sorted(s+S))
def actual_edges(prior,qr,dr):
    k,n,sh=prior;oldk,oldn,olds=trig.edges(qr.old);newk,newn,news=queue.edges(qr)
    ck(oldk<=k and set(oldn)<=set(n)and set(olds)<=set(sh)and not((newk-oldk)&k))
    k2=(k-oldk)|newk;n2=tuple(sorted(tuple(v for v in n if v[:3]not in oldk)+newn));s2=tuple(sorted(tuple(v for v in sh if v[1:4]not in oldk)+news))
    ck(len(k2)==len(k)and len(n2)==len(n)+len(newn)-len(oldn)and len(s2)==len(sh))
    return merge((k2,n2,s2),discard.edges(dr))
def combined(prior_frame,qr,dr):
    ck(type(prior_frame)is tuple and len(prior_frame)==5 and prior_frame[0]==223)
    ck(prior84.combined(prior_frame[1],prior_frame[2],prior_frame[3])==prior_frame[4])
    return actual_edges(prior_frame[4],qr,dr)
def existing_chat_function_sql():
    return ph.enc("SELECT json_build_array(p.oid::bigint,p.proname::text,p.pronamespace::bigint,p.proowner::bigint,p.proargtypes::oid[]::bigint[],p.prorettype::bigint,p.provolatile::text,p.prosecdef,p.proconfig) ::text FROM pg_proc p WHERE p.oid='public.can_access_private_chat_media(text,boolean)'::regprocedure")
def existing_chat_function(b,owner):
    x=ph.frame(b,16384);ck(type(x)is list and len(x)==9 and m.oid(x[0])and ph.equal(x[1:],["can_access_private_chat_media",2200,owner,[25,16],16,"s",True,["search_path=public, storage"]]));return x[0]
def capture(s,i,readonly,md5,pair,media,cleanup,avatar,bucket,pkg,anchor,emit):
    stage_ok(i);ck(type(readonly)is bool and type(pkg)is tuple and len(pkg)==2 and type(pkg[0])is int and 0<pkg[0]<=67108864 and cap78.valid_pin(pkg[1],64))
    bind,_,_=cap78.seal_args(md5,pair,media,cleanup,avatar,bucket)
    ck(type(anchor)is trig.Receipt and anchor.stage==205)
    dr=discard.capture(s,i,lambda v:emit("discard_"+v));ck(dr.stage==i)
    ai=authitem.capture(s,223,lambda v:emit("auth_item_"+v));ck(ai.stage==223)
    tr=trade.capture(s,223,lambda v:emit("trade_"+v));ck(tr.stage==223)
    new217=staged.capture(s,220,lambda v:emit("staged_"+v));ck(new217.stage==220)
    work=worker.capture(s,220,readonly,lambda v:emit("worker_"+v));ck(work.stage==220)
    emit("item_context");s.write(old.SCOPE);s.write(context_sql());ctxraw=s.line(65536);s.write(policy.UID_SQL);uidraw=s.line(128);s.write(old.RESTORE)
    ctx,uid,ctxframe=parse_context(ctxraw,uidraw)
    extra_item=item.capture(s,216,ctx,uid,lambda v:emit("item_"+v));ck(extra_item.stage==216)
    z=stage81.capture(s,212,emit);ck(z.stage==212)
    t=tab.capture(s,205,lambda v:emit("table_"+v));actual_f=avfn.capture(s,i,lambda v:emit("routine_"+v));f=avfn.normalized(actual_f,i)
    qr=queue.capture(s,i,anchor,emit);g=qr.old;ck(g==anchor and qr.stage==i)
    pp=proposal.capture(s,207,lambda v:emit("proposal_"+v));ct=cht.capture(s,209,lambda v:emit("chat_table_"+v));cf=chf.capture(s,209,lambda v:emit("chat_routine_"+v));cm=chm.capture(s,209,emit)
    ck(t.stage==f.stage==g.stage==205 and t.db==f.stock.db==g.stock.db and t.stock.namespace==f.stock.private and t.stock.owner==f.stock.owner==g.stock.owner)
    ck(pp.stage==207 and ct.stage==cf.stage==cm.stage==209 and pp.stock.owner==ct.stock.owner==cf.stock.owner==cm.stock.owner==t.stock.owner and pp.stock.private==ct.stock.namespace==cf.stock.private==t.stock.namespace and pp.stock.db==ct.db==cf.stock.db==cm.stock.db==t.db and ct.stock.ref==t.stock.ref and pp.stock.uuidclass==ct.stock.uuidclass==t.stock.uuidclass and ct.stock.byteaclass==t.stock.byteaclass)
    emit("combined_edges");oldkeys,oldnorm,oldshared=prior80.combined(t,f,g,pp,ct,cf,cm)
    nk,nn,ns=stage81.edges(z);ck(not(oldkeys&nk)and len(set(nn))==len(nn)and len(set(ns))==len(ns)and not(set(oldnorm)&set(nn))and not(set(oldshared)&set(ns)))
    prior_keys,prior_norm,prior_shared=oldkeys|nk,tuple(sorted(oldnorm+nn)),tuple(sorted(oldshared+ns))
    ik,inorm,ishared=extra_item.dependencies
    ck(not(prior_keys&ik)and len(set(inorm))==len(inorm)and len(set(ishared))==len(ishared)and not(set(prior_norm)&set(inorm))and not(set(prior_shared)&set(ishared)))
    itemkeys,itemnorm,itemshared=comp.keys_ok(prior_keys|ik),tuple(sorted(prior_norm+inorm)),tuple(sorted(prior_shared+ishared))
    ck(len(itemkeys)==73)
    prior83keys,prior83norm,prior83shared=merge(merge((itemkeys,itemnorm,itemshared),work.deps),staged.edges(new217))
    ck(len(prior83keys)==77)
    prior84keys,prior84norm,prior84shared=merge(merge((prior83keys,prior83norm,prior83shared),authitem.edges(ai)),trade.edges(tr))
    ck(len(prior84keys)==83)
    keys,norm,shared=actual_edges((prior84keys,prior84norm,prior84shared),qr,dr)
    ck(len(keys)==83+int(i==226))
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
    ck(len(extra)==1);extra+=((chm.NEW,cm.policy[0]),)
    ck(dict(bind)[item.VIDEO]==extra_item.policies[1].oid and extra_item.policies[0].name==item.IMAGE and dict(bind)[item.IMAGE]!=extra_item.policies[0].oid)
    current_bind=tuple((n,extra_item.policies[0].oid if n==item.IMAGE else o)for n,o in bind)
    ck(len({o for _,o in current_bind+extra})==len(current_bind+extra));s.write(cap78.binding_sql(current_bind+extra));sr=ph.frame(s.line(256),256);ck(ph.equal(sr,[8+len(extra),md5]))
    emit("bucket_inverses");vals=[]
    for q in (old.BUCKET_SQL,old75.h68.BUCKET_PRIOR_SQL,old75.h68.BUCKET_LEGACY_SQL):
        s.write(q);out=s.line(72);ck(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",out)is not None);vals.append(out)
    ck(vals[0]==b"BUCKET:"+bucket.encode("ascii")+b"\n" and len(set(vals))==3)
    emit("role_ext");s.write(stock.QUERY);st=s.line(71);ck(re.fullmatch(rb"stock:[0-9a-f]{64}\n",st)is not None)
    s.write(inc.j62.EXTENSIONS);ex=s.line(69);ck(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ex)is not None)
    emit("message_identity");s.write(b"SELECT json_build_array(c.oid::bigint,c.reltype::bigint)::text FROM pg_class c WHERE c.oid='public.messages'::regclass AND c.relkind='r';\n")
    ids=ph.frame(s.line(256),256);ck(type(ids)is list and len(ids)==2 and all(m.oid(v)for v in ids));s.write(old.RESTORE)
    actual_send,d=send.capture(s,i,*ids,lambda v:emit("typed_"+v));pr=send.normalized(actual_send,i)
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
    ck(extra_item.directory==d and len(extra_item.functions)>=3 and all((1255,r[1])in d for r in extra_item.functions))
    itemdir={(1255,r[1])for r in extra_item.functions[3:]}
    if extra_item.table is not None:itemdir|={(1259,extra_item.table.table),(1259,extra_item.table.pkidx)}
    ck(not((chatdir|extra_dir)&itemdir));extra_dir|=itemdir
    staged_dir=staged.directory(new217);ck(type(staged_dir)is frozenset and len(staged_dir)==2 and staged_dir<=d and not(staged_dir&(chatdir|extra_dir)))
    extra_dir|=staged_dir
    auth_dir=authitem.directory(ai);trade_dir=trade.directory(tr);ck(type(auth_dir)is frozenset and type(trade_dir)is frozenset and len(auth_dir)==len(trade_dir)==1 and not(auth_dir&trade_dir)and not((auth_dir|trade_dir)&(chatdir|extra_dir))and auth_dir|trade_dir<=d)
    discard_dir=discard.directory(dr);ck(type(discard_dir)is frozenset and len(discard_dir)==int(i==226)and not(discard_dir&(auth_dir|trade_dir|chatdir|extra_dir))and discard_dir<=d)
    added_dir=auth_dir|trade_dir|discard_dir;extra_dir|=added_dir
    ck(not(chatdir&extra_dir)and chatdir|extra_dir<=d)
    pp=replace(pp,directory=pp.directory-frozenset(chatdir|extra_dir),trigger_directory=trade.project_trigger_dir(tr,pp.trigger_directory))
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
    # New item context independently binds full prior stock and storage metadata.
    est=extra_item.stock;ck(est.owner==t.stock.owner and est.private==t.stock.namespace and est.public==f.stock.pub and est.plpgsql==f.stock.plpgsql and est.langsql==f.stock.sql and est.db==t.db and est.roles==pr.stock.roles and est.byteaclass==t.stock.byteaclass and est.objects==rstorage[1])
    ck(ctxframe[2]==(rstorage[1],rstorage[2],rstorage[4],rstorage[3]) and est.attrs==tuple((v[1],v[3],v[4],v[5],v[6],v[7])for v in ident[1]if v[0]=="storage.objects"))
    # Exact worker and newly staged trigger independently typed against prior identities.
    ws=work.stock;ck(ws.owner==t.stock.owner and ws.public==f.stock.pub and ws.plpgsql==f.stock.plpgsql and ws.db==t.db and ws.roles==pr.stock.roles and (1259,ws.table)in d and (1255,work.fn[0])in d)
    ck(new217.stock.relation==(rstorage[1],rstorage[2],rstorage[4],rstorage[3]))
    ck(staged.bind(new217,t.stock.owner,t.stock.namespace,f.stock.plpgsql,f.stock.sql,t.db,rstorage[1],zattrs,d))
    extra_item=replace(extra_item,directory=extra_item.directory-staged_dir-added_dir,trigger_dir=queue.project_storage_trigger_dir(qr,staged.project_trigger_dir(new217,extra_item.trigger_dir)),all_policies=trade.project_policy(tr,extra_item.all_policies))
    old80frame=(209,legacy,t,f,g,(oldkeys,oldnorm,oldshared),ident,pp,ct,cf,cm,oldchat)
    oldframe=(212,old80frame,z,(prior_keys,prior_norm,prior_shared),ph.freeze(rid))
    prior82frame=(216,oldframe,extra_item,(itemkeys,itemnorm,itemshared),ctxframe,uid,current_bind)
    ck(prior83.combined(prior82frame,new217,work)==(prior83keys,prior83norm,prior83shared))
    prior_frame=(220,prior82frame,new217,work,(prior83keys,prior83norm,prior83shared))
    # Independently bind new stock identities to exact old directories and raw trigger/policy captures.
    emit("new_stock_identity");s.write(old.SCOPE);s.write(new_identity_sql());stockraw=ph.frame(s.line(32768),32768);s.write(old.RESTORE)
    authrow,relations,attrs=identity_new(stockraw)
    ck(authrow[0]==pp.stock.refs[0][0]and relations["public.matches"][0]==pp.stock.refs[1][0])
    ck(authitem.bind(ai,t.stock.owner,f.stock.pub,f.stock.plpgsql,t.db,pr.stock.roles,authrow,d,pp.trigger_directory))
    ck(trade.bind(tr,t.stock.owner,t.stock.namespace,f.stock.plpgsql,t.db,roles["authenticated"],uid,relations,attrs,d))
    ck(discard.bind(dr,t.stock.owner,f.stock.pub,f.stock.plpgsql,t.db,pr.stock.roles,d))
    ck(prior84.combined(prior_frame,ai,tr)==(prior84keys,prior84norm,prior84shared))
    previous=(223,prior_frame,ai,tr,(prior84keys,prior84norm,prior84shared))
    ck(combined(previous,qr,dr)==(keys,norm,shared))
    return (i,previous,qr,actual_f,actual_send,dr,(keys,norm,shared))
def new_identity_sql():
 return ph.enc("SELECT json_build_array((SELECT json_build_array(c.oid::bigint,c.reltype::bigint,c.relowner::bigint,c.relkind::text,c.relnamespace::bigint) FROM pg_class c WHERE c.oid='auth.users'::regclass),(SELECT json_agg(json_build_array(n.nspname::text||'.'||c.relname::text,c.oid::bigint,c.reltype::bigint,c.relowner::bigint,c.relkind::text) ORDER BY c.relname::text COLLATE \"C\") FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE c.oid IN('public.matches'::regclass,'public.product_events'::regclass)),(SELECT json_agg(json_build_array(n.nspname::text||'.'||c.relname::text,a.attname::text,a.attrelid::bigint,a.attnum,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attisdropped) ORDER BY c.relname::text COLLATE \"C\",a.attname::text COLLATE \"C\") FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace JOIN pg_attribute a ON a.attrelid=c.oid WHERE (c.oid='public.matches'::regclass AND a.attname='status') OR (c.oid='public.product_events'::regclass AND a.attname IN('user_id','event_name'))))::text")
def identity_new(raw):
 ck(type(raw)is list and len(raw)==3)
 u,r,a=raw;ck(type(u)is list and len(u)==5 and all(m.oid(v)for v in u[:3])and u[3]=="r"and m.oid(u[4]))
 ck(type(r)is list and len(r)==2 and tuple(v[0]for v in r)==("public.matches","public.product_events")and all(type(v)is list and len(v)==5 and all(m.oid(q)for q in v[1:4])and v[4]=="r"for v in r))
 rels={v[0]:tuple(v[1:])for v in r}
 ck(type(a)is list and len(a)==3 and tuple(tuple(v[:2])for v in a)==(("public.matches","status"),("public.product_events","event_name"),("public.product_events","user_id")))
 expected={("public.matches","status"):(6,25,-1,100,False),("public.product_events","event_name"):(5,25,-1,100,False),("public.product_events","user_id"):(2,2950,-1,0,False)}
 ck(all(type(v)is list and len(v)==8 and v[2]==rels[v[0]][0]and ph.equal(v[3:],list(expected[tuple(v[:2])]))for v in a))
 return tuple(u),rels,{tuple(v[:2]):tuple(v[3:])for v in a}
def prior_anchor(prior):
 ck(type(prior)is tuple and len(prior)==5 and prior[0]==223)
 g=prior[1][1][1][1][4];ck(type(g)is trig.Receipt and g.stage==205)
 return g
def predecessor(base,prior):
 ck(type(base)is tuple and len(base)==7 and base[0]==223 and type(prior)is tuple and len(prior)==5 and prior[0]==223)
 ck(base[1]==prior and base[2].old==prior_anchor(prior)and combined(base[1],base[2],base[5])==base[6])
 return True
def delta(i,b,a):
 ck(type(i)is int and i in STAGES[1:]and type(b)is tuple and type(a)is tuple and len(b)==len(a)==7 and (b[0],a[0])==(i-1,i))
 ck(b[1]==a[1]and queue.transition(i,b[2],a[2])and avfn.transition(i,b[3],a[3])and send.transition(i,b[4],a[4])and discard.transition(i,b[5],a[5])and combined(b[1],b[2],b[5])==b[6]and combined(a[1],a[2],a[5])==a[6])
 oldk,oldn,olds=b[6];newk,newn,news=a[6];keep=oldk&newk
 ck(tuple(v for v in oldn if v[:3]in keep)==tuple(v for v in newn if v[:3]in keep)and tuple(v for v in olds if v[1:4]in keep)==tuple(v for v in news if v[1:4]in keep))
 if i==224:ck(len(oldk-newk)==len(newk-oldk)==1 and all(v[0]==2620 for v in ((oldk-newk)|(newk-oldk))))
 else:ck(oldk<=newk)
 return True
def gone(s,i,a):
 ck(type(i)is int and i in STAGES[1:]and a[0]==i)
 s.write(old.SCOPE);old.scalar(s,queue.gone_sql(a[2]));s.write(old.RESTORE)
def run(*_):raise ValueError("Held until actual223 and full independently reviewed closure")
