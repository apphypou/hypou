"""J69 conditional 168–169 exact metadata-only controller.
Requires same-run independently verified167, original168 wrapper never sent,
original169 exact, no 170+, provider/network/client or production.
"""
import os,re
from pathlib import Path
import control as j59
import stock
import j61_control as old
import j62_control as j62
import j62_policy as policy
import j62_rte_evolution as evo
import j63_meta as prior
import j64_ext as ext
import j66_control as j66
import j66_receipts as r66
import j68_control as j68
import j68_meta as h68
import j69_meta as m
ORDINALS=m.ORDINALS
check=old.check
def labels(stage):
    check(type(stage)is int and stage in m.STAGES)
    return j68.labels()+tuple(k for k,_ in m.groups(stage))+("j69_targets","j69_trigger_rows","j69_index_rows")
def trace_plan():
    rows=["J69:167:package_before","J69:167:base_seed"]+["J69:167:base:"+v for v in labels(167)]+["J69:167:base_projection","J69:167:base_verified"]
    for i in ORDINALS:
        p="J69:%d:"%i
        rows+=[p+"package_pre"]+[p+"pre:"+v for v in labels(i-1)]+[p+"pre_equal",p+"pre_projection",p+"source_possible",p+"source_ack"]
        rows+=[p+"post:"+v for v in labels(i)]+[p+v for v in ("catalog_delta","target_delta","trigger_delta","index_delta","all_prior_metadata_equal","post_projection","package_checked","post_verified","commit_possible","commit_ack","package_post")]
        rows+=[p+"readback:"+v for v in labels(i)]+[p+"readback_projection",p+"fresh_verified"]
    return tuple(rows+["J69:169:done"])
TRACE=frozenset(trace_plan());check(len(TRACE)==len(trace_plan()))
def note(label):
    check(label in TRACE);b=(label+"\n").encode("ascii");check(os.write(3,b)==len(b))
def marker(s,i,label):
    check(i in ORDINALS and label in ("source","commit"));b=("J69:%d:%s"%(i,label)).encode("ascii");s.write(b"SELECT '"+b+b"';\n");check(s.line(len(b)+1)==b+b"\n")
def seed(s,prior_bucket_sha):
    # Same exact J68/J67 actual stock baseline. Bind current raw bucket digest
    # to preceding same-run167, compute only the two already verified inverse
    # projections (item public to166; item+chat public to the historical scope).
    s.write(old.SCOPE);j66.sterile(s,165,True)
    s.write(stock.QUERY);st=s.line(71);check(re.fullmatch(rb"stock:[0-9a-f]{64}\n",st)is not None)
    s.write(old.BUCKET_SQL);current=s.line(72);check(current==b"BUCKET:"+prior_bucket_sha.encode("ascii")+b"\n")
    s.write(h68.BUCKET_PRIOR_SQL);prev=s.line(72);check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",prev)is not None and prev!=current)
    s.write(h68.BUCKET_LEGACY_SQL);bu=s.line(72);check(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",bu)is not None and len({bu,prev,current})==3)
    s.write(j62.EXTENSIONS);ex=s.line(69);check(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ex)is not None)
    s.write(old.RESTORE);uid,_=policy.read(s)
    s.write(old.SCOPE);s.write(evo.COL_SQL);cols=evo.parse_catalog(s.line(evo.COL_CAP));s.write(old.RESTORE)
    return ((st,bu),ex,uid,cols),prev[7:-1].decode("ascii")
def capture(s,root,stage,readonly,inv,emit):
    check(type(stage)is int and stage in m.STAGES)
    # All exact J68 guards (roles/stock/buckets/policies/validator/new service
    # routines/raw context) remain unchanged. No stage reinterpretation:
    # the reused prefix frame is always physically verified metadata167.
    inherited=j68.capture(s,root,167,readonly,inv,emit)
    profile_oid=inherited[0][4][4];item_oid=inherited[0][4][3];match_oid=inv[3].matches.oid
    check(all(prior.oid(v)for v in (profile_oid,item_oid,match_oid))and len({profile_oid,item_oid,match_oid})==3)
    s.write(old.SCOPE)
    for label,items in m.groups(stage):emit(label);old.scalar(s,prior.bool_sql(items))
    emit("j69_targets");s.write(m.targets_sql(stage));targets=m.parse_targets(s.line(m.TARGET_CAP),stage)
    f=targets[m.FUNS[0][1]][0]if stage>=168 else 0
    emit("j69_trigger_rows");s.write(m.TRIGGER_SQL);triggers=m.parse_triggers(s.line(m.TRIGGER_CAP),stage,profile_oid,item_oid,f)
    emit("j69_index_rows");s.write(m.INDEX_SQL);indexes=m.parse_indexes(s.line(m.INDEX_CAP),stage,match_oid)
    s.write(old.RESTORE)
    return (stage,inherited,profile_oid,item_oid,match_oid,targets,triggers,indexes)
def projection(s,frame,md5,pair,media_pair,inv,prior166_sha,prior167_sha):
    inherited=frame[1];check(inherited[2]==media_pair and inherited[0][2]==prior167_sha)
    j68.projection(s,inherited,md5,pair,inv,prior166_sha)
def transition(i,b,a):
    check(type(i)is int and i in ORDINALS and (b[0],a[0])==(i-1,i))
    # Existing J68 snapshot complete invariance, except exact new public
    # catalog additions. The prior frame carries every raw/protected value.
    x,y=b[1],a[1];xb,yb=x[0],y[0];xx,yy=xb[1],yb[1];xc,yc=xx[1],yy[1]
    ((xs,xp),xi),xe,xl,xsid=xc;((ys,yp),yi),ye,yl,ysid=yc
    emit=lambda step:note("J69:%d:%s"%(i,step))
    emit("catalog_delta");check(m.catalog_delta(i,xs,ys)is True)
    emit("target_delta");check(m.target_delta(i,b[5],a[5])is True)
    old_oids={v[0]for v in b[5].values()}|{v[0]for v in xb[6].values()}|{v[1]for v in xx[5]}|{v[0]for v in x[3].values()}
    check(all(v[0]not in old_oids for k,v in a[5].items()if k not in b[5]))
    check(b[2:5]==a[2:5])
    emit("trigger_delta");check(m.trigger_delta(i,b[6],a[6],a[2],a[3])is True)
    emit("index_delta")
    if i==168:check(b[7]==a[7]=={})
    else:check(b[7]=={}and set(a[7])=={n for n,_ in m.INDEXES}and len({v[0]for v in a[7].values()})==2)
    emit("all_prior_metadata_equal");check(x[1:]==y[1:]and xb[0]==yb[0]and xb[2:]==yb[2:]and xx[0]==yy[0]and xx[2:]==yy[2:]and xp==yp and xi==yi and xe==ye and xl==yl and xsid==ysid)
    return True
def sequence(root,originals,connect,probe,legacy_stock_md5,prior_pair,media_pair,prior_bucket_sha):
    check(type(originals)is dict and set(originals)==set(ORDINALS)and type(legacy_stock_md5)is str and re.fullmatch("[0-9a-f]{32}",legacy_stock_md5)is not None)
    check(type(prior_pair)is tuple and len(prior_pair)==2 and type(media_pair)is tuple and len(media_pair)==2 and all(prior.oid(x)for x in prior_pair+media_pair)and len(set(prior_pair+media_pair))==4 and prior.digest(prior_bucket_sha))
    sources={i:m.admit(i,originals[i])for i in ORDINALS}
    check(sources[168]!=originals[168]and sources[169]==originals[169])
    note("J69:167:package_before");pkg=probe()
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);note("J69:167:base_seed");inv,prior166_sha=seed(s,prior_bucket_sha)
        current=capture(s,root,167,True,inv,lambda v:note("J69:167:base:"+v));note("J69:167:base_projection");projection(s,current,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
        s.write(b"ROLLBACK;\n");s.finish()
    note("J69:167:base_verified")
    for i in ORDINALS:
        p="J69:%d:"%i;note(p+"package_pre");check(probe()==pkg)
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN);before=capture(s,root,i-1,False,inv,lambda v:note(p+"pre:"+v))
            note(p+"pre_equal");check(before==current);note(p+"pre_projection");projection(s,before,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
            note(p+"source_possible");s.write(sources[i]);marker(s,i,"source");note(p+"source_ack")
            after=capture(s,root,i,False,inv,lambda v:note(p+"post:"+v));check(transition(i,before,after)is True)
            note(p+"post_projection");projection(s,after,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha)
            note(p+"package_checked");check(probe()==pkg);note(p+"post_verified");note(p+"commit_possible");s.write(b"COMMIT;\n");marker(s,i,"commit");note(p+"commit_ack");s.finish()
        note(p+"package_post");check(probe()==pkg)
        with connect()as s:
            old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);fresh=capture(s,root,i,True,inv,lambda v:note(p+"readback:"+v))
            check(fresh==after);note(p+"readback_projection");projection(s,fresh,legacy_stock_md5,prior_pair,media_pair,inv,prior166_sha,prior_bucket_sha);s.write(b"ROLLBACK;\n");s.finish()
        current=fresh;note(p+"fresh_verified")
    note("J69:169:done");return ORDINALS,prior_pair,media_pair,prior_bucket_sha
def run(root,cid,work,legacy_stock_md5,prior_pair,media_pair,prior_bucket_sha):
    root=Path(root).resolve(strict=True)
    try:return sequence(root,{i:m.read_source(root,i)for i in ORDINALS},lambda:j59.Session(cid,work),lambda:ext.package(cid,work),legacy_stock_md5,prior_pair,media_pair,prior_bucket_sha)
    except Exception:raise old.HOLD("J69 not verified; dispose without retry")from None
