"""HELD J76 stage-aware #188 capture and precise metadata delta.
No runtime until official actual187 source rebind and independent full review.
"""
from dataclasses import dataclass
import j75_capture as prev
from j75_capture import (ck,old,prior,r66,c72,previous,new,extra,bucket,policy,m72,DIR_SQL,DIR_CAP,parse_dir)
import j76_meta as meta
import j76_inherited as inc188
def seed_bucket(s,digest):
    ck(prior.digest(digest));s.write(old.SCOPE);s.write(r66.BUCKET_SQL);rows=bucket.parse_buckets(s.line(r66.BUCKET_CAP),digest);s.write(old.RESTORE);return rows
def inherited188(s,root,stage,readonly,inv,bucket_sha,prior_rows,emit):
    ck(stage==187 and type(readonly)is bool and prior.digest(bucket_sha))
    p=inc188.capture188(s,root,readonly,inv,emit)
    ck(isinstance(p,previous.Frame)and p.stage==186 and p.inherited.stage==180 and p.inherited.inherited.stage==175 and p.inherited.inherited.inherited.stage==171)
    j,h,base,inner,snap,pol,raw=c72.raw_frames(p.inherited.inherited)
    ck(base[2]==bucket_sha and r66.bucket_hash(base[3])==bucket_sha)
    ck(type(prior_rows)is tuple and prior_rows==base[3])
    owner=p.inherited.inherited.inherited.owner;uid,role=inv[2][0],inner[3][2]
    items,profiles=base[4][3],base[4][4];video=h[1].rels["v"].oid;obj=inner[3][1]
    ck(all(prior.oid(v)for v in (owner,uid,role,items,profiles,video,obj)))
    s.write(old.SCOPE);emit("j75_physical_directory");s.write(DIR_SQL);directory=parse_dir(s.line(DIR_CAP));s.write(old.RESTORE)
    rr=new.capture(s,stage,pol,uid,role,owner,items,profiles,emit)
    md=extra.capture(s,stage,pol,role,uid,obj,profiles,video,owner,emit)
    bk=bucket.capture(s,bucket_sha,prior_rows,"fresh"if readonly else"post",emit)
    return prev.Frame(stage,p,directory,rr,md,bk)

@dataclass(frozen=True)
class Frame:
    stage:int
    inherited:prev.Frame
    new:meta.Receipt
def labels(stage):meta.stage_ok(stage);return prev.labels(187)+meta.labels(stage)
def capture(s,root,stage,readonly,inv,bucket_sha,prior_rows,emit):
    meta.stage_ok(stage);ck(type(readonly)is bool and type(prior_rows)is tuple)
    f=prev.capture(s,root,187,readonly,inv,bucket_sha,prior_rows,emit)if stage==187 else inherited188(s,root,187,readonly,inv,bucket_sha,prior_rows,emit)
    ck(isinstance(f,prev.Frame)and f.stage==187)
    x=meta.capture(s,stage,f,emit);ck(x.jobs==f.inherited.inherited.inherited.new.jobs)
    return Frame(stage,f,x)
def projection(s,f,md5,pair,media,cleanup,avatar,inv,prior166_sha,bucket_sha):
    ck(isinstance(f,Frame)and f.stage in meta.STAGES and extra.avatar_ids(f.inherited.metadata)==avatar)
    prev.projection(s,f.inherited,md5,pair,media,cleanup,inv,prior166_sha,bucket_sha)
def catalog_delta(b,a):
    add,drop,change=meta.catalog_sets()
    ck(type(b)is dict and type(a)is dict and len(add)==15 and not drop and len(change)==1)
    ck((set(a)-set(b),set(b)-set(a),{k for k in set(a)&set(b)if a[k]!=b[k]})==(add,drop,change));return True
def directory_delta(b,a,m):
    ck(isinstance(b,prev.Directory)and isinstance(a,prev.Directory)and isinstance(m,meta.Receipt)and m.stage==188 and b.rels==a.rels)
    signatures={v[0]:v[1]for v in meta.FUNS};added={x[0]:("public",n,signatures[n],x[4])for n,x in m.targets.items()}
    ck(len(added)==4 and set(a.funcs)-set(b.funcs)==set(added)and set(b.funcs)<=set(a.funcs)and all(b.funcs[k]==a.funcs[k]for k in b.funcs)and all(a.funcs[k]==v for k,v in added.items()))
    tr={x[2]:(x[3],x[1],x[4],False,x[20])for x in m.triggers.values()}
    ck(len(tr)==7 and set(a.triggers)-set(b.triggers)==set(tr)and set(b.triggers)<=set(a.triggers)and all(b.triggers[k]==a.triggers[k]for k in b.triggers)and all(a.triggers[k]==v for k,v in tr.items()))
    return True
def transition(b,a,emit):
    ck(isinstance(b,Frame)and isinstance(a,Frame)and(b.stage,a.stage)==meta.STAGES)
    x,y=b.inherited,a.inherited
    ck(x.stage==y.stage==187 and x.routines==y.routines and x.metadata==y.metadata and x.bucket==y.bucket)
    bj,bh,bb,bi,bs,bp,br=prev.raw_frames(x);aj,ah,ab,ai,acs,ap,ar=prev.raw_frames(y)
    emit("catalog_delta");ck(catalog_delta(bs,acs)is True and bp==ap and br==ar)
    emit("exact_dormant_metadata_delta");ck(meta.delta(b.new,a.new,x)is True)
    emit("all_physical_identity_delta");ck(directory_delta(x.directory,y.directory,a.new)is True)
    emit("prior_jobs_delta")
    p,q=x.inherited,y.inherited
    ck(p.stage==q.stage==186 and p.new==q.new)
    p,q=p.inherited,q.inherited;ck(p.stage==q.stage==180 and p.new==q.new)
    p,q=p.inherited,q.inherited
    ck(p.stage==q.stage==175 and p.new.stage==q.new.stage==175 and p.new.jobs==b.new.jobs and q.new.jobs==a.new.jobs and p.new.targets==q.new.targets and p.new.policies==q.new.policies and p.new.trigger==q.new.trigger)
    p,q=p.inherited,q.inherited;ck(p.stage==q.stage==171 and p.inventory==q.inventory and p.owner==q.owner and p.acl==q.acl and p.defaults==q.defaults and p.targets==q.targets and p.triggers==q.triggers)
    emit("prior_raw_trigger_delta")
    newtr=a.new.triggers;z=newtr["profiles"];add69={(z[3],z[1]):(z[2],z[6],z[4],z[20])}
    ck(len(add69)==1 and set(aj[6])-set(bj[6])==set(add69)and set(bj[6])<=set(aj[6])and all(bj[6][k]==aj[6][k]for k in bj[6])and all(aj[6][k]==v for k,v in add69.items()))
    add68={r[2]:(r[3],r[1],r[6],r[4],r[20])for n,r in newtr.items()if n in("item_images","item_videos")}
    ck(len(add68)==2 and set(ah[4])-set(bh[4])==set(add68)and set(bh[4])<=set(ah[4])and all(bh[4][k]==ah[4][k]for k in bh[4])and all(ah[4][k]==v for k,v in add68.items()))
    emit("all_prior_metadata_equal")
    ck(bj[:1]==aj[:1]and bj[2:6]==aj[2:6]and bj[7:]==aj[7:]and bh[1:4]==ah[1:4]and bb[:1]==ab[:1]and bb[2:]==ab[2:]and bi[:1]==ai[:1]and bi[2:]==ai[2:])
    ck(bi[1][0][1]==ai[1][0][1]and bi[1][1:]==ai[1][1:])
    return True
