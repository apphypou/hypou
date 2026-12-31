"""HELD source-only J74 #181–186 exact inherited capture and transition.
No execution or activation until official actual180 and exact same-run rebind.
No changes to prior six physical storage OIDs or bucket projections.
"""
from dataclasses import dataclass
import j63_meta as prior
import j66_receipts as r66
import j72_capture as c72
import j73_capture as previous
import j74_meta as meta
ck=prior.ck
STAGES=meta.STAGES;ORDINALS=meta.ORDINALS
def stage_ok(stage):meta.stage_ok(stage)
@dataclass(frozen=True)
class Frame:
    stage:int
    inherited:previous.Frame
    new:meta.Receipt
def labels(stage):
    stage_ok(stage);return previous.labels(180)+meta.labels(stage)
def capture(s,root,stage,readonly,inv,emit):
    stage_ok(stage)
    inherited=previous.capture(s,root,180,readonly,inv,emit)
    ck(isinstance(inherited,previous.Frame)and inherited.stage==180 and inherited.inherited.stage==175 and inherited.inherited.inherited.stage==171)
    j,h,b,inner,snap,pol,raw=c72.raw_frames(inherited.inherited)
    ck(type(inv[2])is tuple and len(inv[2])==2 and inv[2][1]==2950 and prior.oid(inv[2][0])and prior.oid(inner[3][2]))
    new=meta.capture(s,stage,inherited.inherited.inherited.inventory,pol,inv[2][0],inner[3][2],emit)
    return Frame(stage,inherited,new)
def projection(s,f,md5,pair,media_pair,cleanup_pair,inv,prior166_sha,prior167_sha):
    ck(isinstance(f,Frame)and f.stage in STAGES and f.inherited.stage==180 and f.new.stage==f.stage)
    previous.projection(s,f.inherited,md5,pair,media_pair,cleanup_pair,inv,prior166_sha,prior167_sha)
def catalog_delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is dict and type(a)is dict)
    add,drop,change=meta.catalog_sets(i)
    ck((set(a)-set(b),set(b)-set(a),{k for k in set(a)&set(b)if b[k]!=a[k]})==(add,drop,change));return True
def public_policy_delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is dict and type(a)is dict)
    add,drop,_=meta.catalog_sets(i)
    want_add={k[1:]for k in add if k[0]=="policy"};want_drop={k[1:]for k in drop if k[0]=="policy"}
    ck(set(a)-set(b)==want_add and set(b)-set(a)==want_drop)
    ck(all(b[k]==a[k]for k in set(b)&set(a)))
    ck(all(type(r)is tuple and len(r)==9 and prior.oid(r[0])for r in (*b.values(),*a.values())))
    ck(len({r[0]for r in b.values()})==len(b)and len({r[0]for r in a.values()})==len(a))
    ck(not{a[k][0]for k in want_add}&{v[0]for v in b.values()})
    return True
def inherited_target_delta(i,b,a,bt,at):
    ck(type(i)is int and i in ORDINALS and set(b)==set(a)=={v[0]for v in r66.TARGETS})
    for n,x in b.items():
        y=a[n]
        ck(type(x)is tuple and type(y)is tuple and len(x)==len(y)==5 and x[:3]==y[:3]and x[4:]==y[4:]and((x[3]!=y[3])is(i==186 and n=="is_match_participant")))
        if n=="is_match_participant":
            ck(x[0]==bt[n][0]and y[0]==at[n][0]and x[1]is True and y[1]is True and x[2]==bt[n][3]and y[2]==at[n][3])
    return True
def transition(i,b,a,emit):
    ck(type(i)is int and i in ORDINALS and isinstance(b,Frame)and isinstance(a,Frame)and(b.stage,a.stage)==(i-1,i))
    bj,bh,bb,bi,bs,bp,br=c72.raw_frames(b.inherited.inherited);aj,ah,ab,ai,acs,ap,ar=c72.raw_frames(a.inherited.inherited)
    emit("catalog_delta");ck(catalog_delta(i,bs,acs)is True)
    emit("exact_routine_policy_acl_delta");ck(meta.delta(i,b.new,a.new)is True)
    emit("all_policy_identity_delta");ck(public_policy_delta(i,bp,ap)is True)
    emit("inherited_target_acl_delta");ck(inherited_target_delta(i,bb[6],ab[6],b.new.targets,a.new.targets)is True)
    emit("all_prior_metadata_equal")
    x,y=b.inherited,a.inherited
    ck(x.stage==y.stage==180 and x.new==y.new and x.inherited.stage==y.inherited.stage==175 and x.inherited.new==y.inherited.new and br==ar)
    x,y=x.inherited.inherited,y.inherited.inherited
    ck(x.stage==y.stage==171 and x.inventory==y.inventory and x.owner==y.owner and x.acl==y.acl and x.defaults==y.defaults and x.targets==y.targets and x.triggers==y.triggers)
    ck(bj[:1]==aj[:1]and bj[2:]==aj[2:]and bh[1:]==ah[1:]and bb[:1]==ab[:1]and bb[2:6]==ab[2:6]and bb[7:]==ab[7:]and bi[:1]==ai[:1]and bi[2:]==ai[2:])
    ck(bi[1][0][1]==ai[1][0][1]and bi[1][1:]==ai[1][1:])
    return True
