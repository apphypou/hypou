"""HELD: exact source-bound J77 public/private dependency query adapter, never a session opener."""
from dataclasses import dataclass
import j77_dependency_held as d
import j77_assembly_held as assembly
import j61_control as old
import j77_typed_held as m
ck=m.ck
@dataclass(frozen=True)
class Bound:
    stage:int
    ids:d.IDs
    edges:d.Edges
def labels(stage):
    ck(type(stage)is int and 188<=stage<=199)
    return ("j77_dependency_identity","j77_dependency_edges")
# PostgreSQL 17.12 policy.c registers USING and WITH CHECK in separate
# expression walks. Count precisely two independent records only for these
# eight immutable policies; retain the original rows (and their multiplicity).
import j62_policy as parsed
DUAL_POLICY=(
    ("public","reports","Admins can update reports","public.has_role","w",True),
    ("public","site_settings","Admins can update site settings","public.has_role","w",True),
    ("public","beta_testers","Admins can update beta testers","public.has_role","w",True),
    ("public","marketing_spend","Admins manage marketing spend","public.has_role","*",True),
    ("public","reports","Staff can update reports","public.is_staff","w",True),
    ("public","beta_testers","Staff can update beta testers","public.is_staff","w",True),
    ("public","items","Staff can update items","public.is_staff","w",True),
    ("storage","objects","Suspended users cannot update storage","public.is_user_suspended","w",False),
)
def double_refs(ob,ids):
    r=ob.new;leg=ob.legacy;ck(r.stage==leg.stage and type(ids)is d.IDs)
    rt=dict(r.routines);auth=dict(ids.role_ids)["authenticated"];uid=r.identities[5];out=set()
    for schema,rel,name,target,cmd,permissive in DUAL_POLICY:
        row=leg.policies[(schema,rel,name)];ck(type(row)is tuple and len(row)==9 and m.oid(row[0])and m.oid(row[1]))
        tab=leg.directory.rels.get(row[1]);ck(type(tab)is tuple and len(tab)==4 and tab[:3]==(schema,rel,"r")and m.oid(tab[3]))
        ck(row[2]==cmd and row[3]is permissive and type(row[4])is list and row[4]==[auth])
        ck(type(row[5])is str and row[5] and row[5]==row[6]and type(row[7])is parsed.Node and row[7]==row[8])
        proc=rt[target];fn=proc.oid;ck(m.oid(fn)and fn!=uid and leg.directory.funcs[fn][:3]==("public",target.split(".")[1],proc.signature))
        for expr in row[7:9]:
            f=[parsed.field(n,"funcid")for n in parsed.walk(expr)if n.tag=="FUNCEXPR"]
            ck(sorted(f)==sorted((str(uid),str(fn))))
        edge=(d.POL,row[0],0,d.PROC,fn,0,"n");ck(edge not in out);out.add(edge)
    ck(len(out)==8 and len({q[1]for q in out})==8)
    return frozenset(out)
def capture(s,stage,ob,anchor,emit):
    labels(stage)
    ck(type(ob)is assembly.Observation and ob.typed.stage==ob.new.stage==ob.legacy.stage==stage and type(anchor)is assembly.Anchor)
    s.write(old.SCOPE);emit("j77_dependency_identity");s.write(d.identity_sql(stage))
    ids=d.parse_ids(s.line(32768),stage,ob.new)
    ck(type(ids)is d.IDs and m.oid(ids.database))
    keys,_,_=d.expected(stage,ob.new,ids)
    emit("j77_dependency_edges")
    try:twice=double_refs(ob,ids)
    except Exception:
        d.fail_category(stage,"POLICY_BIND");raise
    try:s.write(d.edge_sql(keys,ids.database));frame=s.line(131072)
    except Exception:
        d.fail_category(stage,"EDGE_IO");raise
    edges=d.parse_edges(frame,stage,ob.new,ids,twice)
    ck(type(edges)is d.Edges and edges.stage==stage and edges.keys==keys)
    s.write(old.RESTORE);return Bound(stage,ids,edges)
def transition(i,b,a,before,after,anchor):
    ck(type(anchor)is assembly.Anchor and type(b)is Bound and type(a)is Bound and type(before)is assembly.Observation and type(after)is assembly.Observation)
    ck(type(i)is int and i in m.ORDINALS and (b.stage,a.stage,before.new.stage,after.new.stage)==(i-1,i,i-1,i))
    ck(d.delta(i,b.edges,a.edges,b.ids,a.ids));return True
def run(*a,**kw):
    raise old.HOLD("J77 dependency transport held; actual188 and independently reviewed outer required")
