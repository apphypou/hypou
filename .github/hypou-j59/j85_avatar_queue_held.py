"""Held #224 queue trigger replacement. Read-only catalog metadata.
Never emulates an old row or SQL execution: only a raw old J79 receipt sealed in
the same run may be used for exact projected comparison after DROP/CREATE.
No historical backfill, provider, client, worker, function call or DML.
"""
import json
from dataclasses import dataclass
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j79_avatar_trigger_policy_held as prior
import j62_policy as p
ck=m.ck;STAGES=(223,224,225,226)
NAME=prior.NAMES[0];TR=2620;PROC=1255;CL=1259
DEF="CREATE TRIGGER "+NAME+" AFTER INSERT ON storage.objects FOR EACH ROW WHEN ((new.bucket_id = 'avatars'::text)) EXECUTE FUNCTION public."+NAME+"()"
def stage_ok(i):ck(type(i)is int and i in STAGES)
def current(r):stage_ok(r.stage);return r.trigger
def get_old(g):
    ck(type(g)is prior.Receipt and g.stage==205 and type(g.triggers)is tuple and len(g.triggers)==3)
    rows=[x for x in g.triggers if x[1]==NAME];ck(len(rows)==1 and type(rows[0])is tuple and len(rows[0])==21)
    return rows[0]
def new_condition(s,st):
    ck(type(s)is str and 0<len(s)<=8192 and type(st)is prior.Stock)
    prior.comparison(p.parse_node(s),98,67,2,prior.cols(st)[prior.ATTRS[0]],"avatars")
def frame(v):
    return (json.dumps(v,ensure_ascii=True,separators=(",",":"))+"\n").encode("ascii")
@dataclass(frozen=True)
class Receipt:
    stage:int;old:prior.Receipt;trigger:tuple
def parse_rows(b,i,stock,anchor=None):
    stage_ok(i);ck(type(stock)is prior.Stock)
    if i==223:
        old=prior.parse_rows(b,205,stock)
        if anchor is not None:ck(type(anchor)is prior.Receipt and old==anchor)
        return Receipt(i,old,get_old(old))
    ck(type(anchor)is prior.Receipt and stock==anchor.stock);oldrow=get_old(anchor)
    x=ph.frame(b,65536);ck(type(x)is list and len(x)==5 and ph.equal(x[3],[]))
    tt,pp,dd,inc,sd=x
    ck(type(tt)is list and len(tt)==3 and all(type(r)is list and len(r)==21 and m.oid(r[0])for r in tt))
    ck(tuple(r[1]for r in tt)==tuple(sorted(prior.NAMES)))
    index=tuple(r[1]for r in tt).index(NAME);t=tt[index]
    ck(t[0]!=oldrow[0]and t[0]not in{a[0]for a in anchor.triggers}and t[0]!=anchor.policy[0])
    ck(ph.equal(t[1:16],list(oldrow[1:14])+[list(oldrow[14]),oldrow[15]]))
    new_condition(t[16],stock)
    ck(t[17]is t[18] is None and t[19]==DEF and m.sha(t[20])and t[20]!=oldrow[20])
    # New trigger depends on same routine, relation (auto), bucket_id (normal),
    # not name. All other rows/edges must be byte-equal to exact prior parser.
    st=stock;rid=t[2];fid=t[3];bucket=prior.cols(st)[prior.ATTRS[0]].attnum
    want=sorted([[TR,t[0],0,PROC,fid,0,"n"],[TR,t[0],0,CL,rid,0,"a"],[TR,t[0],0,CL,rid,bucket,"n"]])
    ck(type(dd)is list and all(type(v)is list and len(v)==7 for v in dd)and dd==sorted(dd)and len({tuple(v)for v in dd})==len(dd))
    got=[v for v in dd if v[:2]==[TR,t[0]]];ck(ph.equal(got,want))
    ck(not any(v[:2]==[TR,oldrow[0]]for v in dd))
    olddeps=[v for v in anchor.outgoing if v[:2]==(TR,oldrow[0])];ck(len(olddeps)==4)
    # Project exact current raw capture back onto previously independently sealed
    # anchor; no synthesized SHA, no normalization of unrelated addresses.
    tt2=list(tt);tt2[index]=oldrow
    dd2=sorted([v for v in dd if v[:2]!=[TR,t[0]]]+[list(v)for v in olddeps])
    projected=prior.parse_rows(frame([tt2,pp,dd2,inc,sd]),205,stock)
    ck(projected==anchor)
    return Receipt(i,projected,ph.freeze(t))
def edges(r):
    ck(type(r)is Receipt);stage_ok(r.stage);g=r.old;t=r.trigger;oldrow=get_old(g)
    k,n,s=prior.edges(g)
    if r.stage==223:ck(t==oldrow);return k,n,s
    oldkey=(TR,oldrow[0],0);key=(TR,t[0],0)
    ck(oldkey in k and key not in k and len(k)==4)
    ck(type(t)is tuple and len(t)==21 and (t[2],t[3])==(oldrow[2],oldrow[3])and t[0]!=oldrow[0])
    nn=tuple(sorted(v for v in n if v[:3]!=oldkey))
    ck(len(n)-len(nn)==4)
    bucket=prior.cols(g.stock)[prior.ATTRS[0]].attnum
    more=((*key,PROC,t[3],0,"n"),(*key,CL,t[2],0,"a"),(*key,CL,t[2],bucket,"n"))
    ck(not(set(nn)&set(more))and all(v[1:4]!=oldkey for v in s))
    return (k-{oldkey})|{key},tuple(sorted(nn+more)),s
def directory(r):
    ck(type(r)is Receipt);return frozenset()
def project_storage_trigger_dir(r,d):
    ck(type(r)is Receipt and type(d)is tuple and len(d)>=1 and all(type(v)is tuple and len(v)==4 and all(m.oid(v[j])for j in(0,1,2))and v[1]==r.trigger[2]and m.sha(v[3])for v in d))
    ck(tuple(sorted(d,key=lambda v:v[0]))==d and len({v[0]for v in d})==len(d))
    t=r.trigger;o=get_old(r.old);want=(t[0],t[2],t[3],t[20]);previous=(o[0],o[2],o[3],o[20])
    ck(want in d)
    if r.stage==223:ck(want==previous);return d
    ck(previous not in d and not any(v[0]==o[0]for v in d));return tuple(sorted((previous if v==want else v for v in d),key=lambda v:v[0]))
def gone_sql(r):
    ck(type(r)is Receipt and r.stage>=224 and type(r.stage)is int);old=get_old(r.old);new=r.trigger
    ck(m.oid(old[0])and m.oid(new[0])and old[0]!=new[0]);o=str(old[0])+"::oid";n=str(new[0])+"::oid"
    return ph.enc("SELECT (NOT EXISTS(SELECT 1 FROM pg_trigger WHERE oid="+o+") AND NOT EXISTS(SELECT 1 FROM pg_depend WHERE (classid=2620 AND objid="+o+") OR (refclassid=2620 AND refobjid="+o+")) AND NOT EXISTS(SELECT 1 FROM pg_shdepend WHERE classid=2620 AND objid="+o+") AND (SELECT count(*) FROM pg_trigger WHERE oid="+n+" AND tgname="+ph.lit(NAME)+")=1) IS TRUE")
def transition(i,b,a):
    ck(type(i)is int and i in STAGES[1:]and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i)and b.old==a.old)
    if i==224:
        x,y=b.trigger,a.trigger;ck(x==get_old(b.old)and y[0]!=x[0]and x[1:16]==y[1:16]and x[17:19]==y[17:19]and x[16]!=y[16]and x[19]!=y[19]and x[20]!=y[20])
        k,n,s=edges(b);K,N,S=edges(a);ck(len(k-K)==len(K-k)==1 and len(N)==len(n)-1 and s==S)
    else:ck(b.trigger==a.trigger and edges(b)==edges(a))
    return True
def labels(i):stage_ok(i);return prior.labels()
def capture(s,i,anchor,emit):
    import j61_control as old
    stage_ok(i);s.write(old.SCOPE)
    emit("avatar_trigger_stock");s.write(prior.stock_sql());st=prior.parse_stock(s.line(8192),205)
    emit("avatar_trigger_policy_rows");s.write(prior.rows_sql());r=parse_rows(s.line(65536),i,st,anchor)
    s.write(old.RESTORE);return r
def run(*_):raise ValueError("Held until exact actual223 and independently reviewed full closure")
