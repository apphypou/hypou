"""Held J77 exact prior catalog and physical directory projection.
No active capture/controller. Uses the complete predecessor catalog frames,
not a narrowed count or self-calibrated expected fingerprint. Private scope
has separate source-pinned frames; new private identities must be disjoint
from every existing public/auth/storage identity in same catalog.
"""
import j77_typed_held as m
import j75_capture as previous
import j77_items_policy_held as raw_items
import j77_deparse_held as deparse
ck=m.ck
def fn(n,s,acl=False):
    schema,name=n.split(".",1);return ("function_acl"if acl else"function",schema,name,s["signature"])
def pub(k,n,x=""):return(k,"public",n,x)
def sets(i):
    ck(type(i)is int and i in m.ORDINALS)
    d=m.STAGES[i];a=set();c=set()
    for n in d["add"]:
        if n.startswith("public."):a|={fn(n,d["spec"][n],q)for q in(False,True)}
    for n in d["replace"]:
        if n.startswith("public."):c.add(fn(n,d["spec"][n]))
    if i==189:c|={pub("relation","public_profiles"),pub("policy","items","Anyone can view active items")}
    if i==190:c.add(fn("public.handle_new_user",d["spec"]["public.handle_new_user"],True))
    if i==192:a|={pub("trigger",n,"guard_reserved_item_media")for n in("item_images","item_videos")}
    if i==199:c|={pub("relation","public_profiles"),pub("relation","profile_directory")}
    counts={189:(0,7),190:(0,2),191:(0,3),192:(4,0),193:(0,1),194:(0,4),195:(0,1),196:(0,1),197:(0,0),198:(2,0),199:(2,2)}
    ck((len(a),len(c))==counts[i]);return a,frozenset(),c
def catalog_ok(k):
    ck(type(k)is tuple and len(k)==4 and all(type(x)is str and len(x)<=512 for x in k))
def catalog_delta(i,b,a):
    ck(type(b)is dict and type(a)is dict and 20<=len(b)<=2048 and 20<=len(a)<=2048)
    for d in(b,a):
        for k,v in d.items():catalog_ok(k);ck(m.sha(v))
    x,y,z=sets(i)
    ck((set(a)-set(b),set(b)-set(a),{k for k in b.keys()&a.keys()if b[k]!=a[k]})==(x,y,z));return True
def directory(i,b,a,bt,at):
    ck(type(i)is int and i in m.ORDINALS and isinstance(b,previous.Directory)and isinstance(a,previous.Directory))
    ck(type(bt)is m.Frame and type(at)is m.Frame and bt.stage==i-1 and at.stage==i)
    ck(b.rels==a.rels)
    ck(bt.items.relation_oid==at.items.relation_oid and all(type(z)is tuple and len(z)==4 and z[:3]==("public",n,k)for z,n,k in ((b.rels[bt.items.relation_oid],"items","r"),(b.rels[bt.view.oid],"public_profiles","v"),(b.rels[bt.view.directory_oid],"profile_directory","r"))))
    spec=m.STAGES[i];br=dict(bt.routines);ar=dict(at.routines)
    prior_public={b.oid for n,b in br.items()if n.startswith("public.")};after_public={a.oid for n,a in ar.items()if n.startswith("public.")}
    ck(prior_public<=set(b.funcs)and after_public<=set(a.funcs))
    add={ar[n].oid for n in spec["add"]if n.startswith("public.")};chg={ar[n].oid for n in spec["replace"]if n.startswith("public.")}
    ck(set(a.funcs)-set(b.funcs)==add and not(set(b.funcs)-set(a.funcs))and {k for k in set(b.funcs)&set(a.funcs)if b.funcs[k]!=a.funcs[k]}==chg)
    for n,r in ar.items():
        if not n.startswith("public."):continue
        f=a.funcs[r.oid];name=n.split(".",1)[1]
        ck(type(f)is tuple and len(f)==4 and f[:3]==("public",name,r.signature)and m.sha(f[3]))
        if n in br:
            old=b.funcs[br[n].oid];ck(br[n].oid==r.oid and old[:3]==f[:3]and ((old[3]!=f[3])is(n in spec["replace"])))
    # Every new private physical ID is verified against the complete previous
    # public/auth/storage directory, never just the targeted function subset.
    for n,r in ar.items():
        if n.startswith("private."):ck(r.oid not in a.funcs and r.oid not in b.funcs)
    if at.private is not None:ck(at.private.table not in a.rels and at.private.index_oid not in a.rels and at.private.table not in b.rels and at.private.index_oid not in b.rels)
    adds={g.oid for g in at.media_guards}if i==192 else set()
    ck(set(a.triggers)-set(b.triggers)==adds and not(set(b.triggers)-set(a.triggers))and all(b.triggers[k]==a.triggers[k]for k in b.triggers))
    if i==192:
        ck(len(adds)==2 and all(g.table_oid in a.rels and a.rels[g.table_oid][:3]==("public",g.table.split(".")[1],"r")for g in at.media_guards))
        for g in at.media_guards:
            rec=a.triggers[g.oid];ck(type(rec)is tuple and len(rec)==5 and rec[:4]==(g.table_oid,"guard_reserved_item_media",g.function_oid,False)and m.sha(rec[4]))
    return True
def policy_delta(i,b,a,bt,at,items,uid,blocked):
    ck(type(i)is int and i in m.ORDINALS and type(b)is dict and type(a)is dict and set(b)==set(a)and raw_items.KEY in b)
    ck(type(bt)is m.Frame and type(at)is m.Frame and bt.stage==i-1 and at.stage==i)
    for rows in(b,a):
        ck(all(type(row)is tuple and len(row)==9 and m.oid(row[0])for row in rows.values())and len({row[0]for row in rows.values()})==len(rows))
    ck(m.oid(blocked)and dict(at.routines)["private.users_blocked"].oid==blocked and (i==189 or dict(bt.routines)["private.users_blocked"].oid==blocked))
    x=b[raw_items.KEY];y=a[raw_items.KEY]
    pre=raw_items.parse(i-1,x,items,uid,None if i==189 else blocked);post=raw_items.parse(i,y,items,uid,blocked)
    ck(pre==(bt.items.oid,bt.items.relation_oid,bt.items.expression)and post==(at.items.oid,at.items.relation_oid,at.items.expression))
    ck(deparse.policy(i-1,x[5])and deparse.policy(i,y[5]))
    if i==189:ck(x[0]!=y[0]and y[0]not in {r[0]for r in b.values()}and all(b[k]==a[k]for k in b if k!=raw_items.KEY))
    else:ck(b==a)
    return True
def run(*args):raise ValueError("HELD J77 catalog dependency projection; actual188 and separately reviewed capture required")
