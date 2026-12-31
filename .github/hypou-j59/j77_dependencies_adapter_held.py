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
def capture(s,stage,ob,anchor,emit):
    labels(stage)
    ck(type(ob)is assembly.Observation and ob.typed.stage==ob.new.stage==ob.legacy.stage==stage and type(anchor)is assembly.Anchor)
    s.write(old.SCOPE);emit("j77_dependency_identity");s.write(d.identity_sql(stage))
    ids=d.parse_ids(s.line(32768),stage,ob.new)
    ck(type(ids)is d.IDs and m.oid(ids.database))
    keys,_,_=d.expected(stage,ob.new,ids)
    emit("j77_dependency_edges");s.write(d.edge_sql(keys,ids.database))
    edges=d.parse_edges(s.line(131072),stage,ob.new,ids)
    ck(type(edges)is d.Edges and edges.stage==stage and edges.keys==keys)
    s.write(old.RESTORE);return Bound(stage,ids,edges)
def transition(i,b,a,before,after,anchor):
    ck(type(anchor)is assembly.Anchor and type(b)is Bound and type(a)is Bound and type(before)is assembly.Observation and type(after)is assembly.Observation)
    ck(type(i)is int and i in m.ORDINALS and (b.stage,a.stage,before.new.stage,after.new.stage)==(i-1,i,i-1,i))
    ck(d.delta(i,b.edges,a.edges,b.ids,a.ids));return True
def run(*a,**kw):
    raise old.HOLD("J77 dependency transport held; actual188 and independently reviewed outer required")
