"""Held J77 new-scope physical capture adapter. A future independent runtime
activation must bind the historical stage-aware full catalog projection,
session/packet transport, immutable package and source admissions first.
Do not execute against a DB before verified actual188 and complete peer gate.
run() remains disabled. Only source and pure mock fixtures allowed here.
"""
from dataclasses import dataclass
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j77_items_policy_held as items
import j77_profile_view_held as view
import j77_deparse_held as dp
import j61_control as old
import j63_meta as prior
ck=m.ck
# Exact old physical trigger names remain in inherited projection; query only
# new names additionally after validating every retained trigger identity.
GUARD_SQL=ph.enc("SELECT COALESCE(json_agg(json_build_array(t.oid::bigint,t.tgrelid::bigint,c.relname::text,t.tgfoid::bigint,t.tgtype,t.tgenabled::text,t.tgattr::smallint[],t.tgqual IS NULL,t.tgisinternal,t.tgdeferrable,t.tginitdeferred,t.tgnargs,t.tgargs=decode('','hex'),t.tgoldtable IS NULL,t.tgnewtable IS NULL,t.tgparentid::bigint,t.tgconstrrelid::bigint,t.tgconstrindid::bigint,t.tgconstraint::bigint,"+ph.digest_sql("to_jsonb(t)")+") ORDER BY c.relname::text COLLATE \"C\",t.oid),'[]'::json)::text FROM pg_trigger t JOIN pg_class c ON c.oid=t.tgrelid JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND t.tgname='guard_reserved_item_media'")
def guards(b,stage,routines,rels):
    ph.stage_ok(stage);ck(type(rels)is dict and all(n in rels for n in ("item_images","item_videos")))
    x=ph.frame(b,16384);ck(type(x)is list)
    if stage<192:ck(x==[]);return (),()
    ck(len(x)==2);func=dict(routines)["public.guard_reserved_item_media"].oid;out=[]
    for row,n in zip(x,("item_images","item_videos")):
        r=rels[n]
        ck(type(row)is list and len(row)==20 and m.oid(row[0])and type(row[1])is int and row[1]==r.oid and r.name==n and row[2]==n and type(row[3])is int and row[3]==func)
        ck(type(row[4])is int and row[4]==31 and row[5]=="O"and row[6]==[]and row[7]is True and row[8]is False and row[9]is False and row[10]is False)
        ck(type(row[11])is int and row[11]==0 and row[12]is True and row[13]is True and row[14]is True and ph.equal(row[15:19],[0,0,0,0])and m.sha(row[19]))
        out.append(m.MediaGuard(row[0],row[1],"public."+n,func,31,"O",(),None,False,False,False,(),()))
    ck(len({v.oid for v in out})==2 and len({v.table_oid for v in out})==2)
    return tuple(out),ph.freeze(x)
@dataclass(frozen=True)
class Receipt:
    stage:int
    identities:tuple
    defaults:tuple
    routines:tuple
    private:m.PrivateScope|None
    private_raw:tuple|None
    view:m.View
    view_raw:tuple
    policy:m.ItemPolicy
    media_guards:tuple
    media_raw:tuple
SCOPE=("current_user='postgres' AND session_user='postgres' AND current_database()='postgres' AND inet_client_addr() IS NULL AND current_schemas(false)=array['pg_catalog']::name[]",
 "current_setting('session_replication_role')='origin' AND current_setting('standard_conforming_strings')='on'",
 "EXISTS(SELECT 1 FROM pg_roles WHERE rolname='postgres' AND NOT rolsuper AND rolbypassrls)",
 "NOT EXISTS(SELECT 1 FROM auth.users) AND NOT EXISTS(SELECT 1 FROM storage.objects) AND NOT EXISTS(SELECT 1 FROM public.background_jobs)",
 "NOT EXISTS(SELECT 1 FROM public.profile_directory) AND NOT EXISTS(SELECT 1 FROM public.items) AND NOT EXISTS(SELECT 1 FROM public.messages) AND NOT EXISTS(SELECT 1 FROM public.matches)")
def labels(stage):
    ph.stage_ok(stage)
    q=("j77_sterile","j77_identity","j77_default_acl","j77_routines","j77_routine_effective","j77_private_scope")
    if stage>=189:q+=("j77_private_physical",)
    if stage==199:q+=("j77_final_directory_denied",)
    return q+("j77_view_raw_deparse","j77_items_policy_raw_deparse","j77_media_guard_raw")
def capture(s,stage,rels,policies,emit):
    ph.stage_ok(stage);ck(type(rels)is dict and {"items","item_images","item_videos"}<=set(rels)and type(policies)is dict)
    s.write(old.SCOPE);emit("j77_sterile");old.scalar(s,prior.bool_sql(SCOPE))
    emit("j77_identity");s.write(ph.identity_sql(stage));o,identity=ph.parse_identity(s.line(8192),stage)
    emit("j77_default_acl");s.write(ph.DEFAULT_SQL);defaults=ph.parse_defaults(s.line(8192),stage,o)
    emit("j77_routines");s.write(ph.routine_sql(stage));r=ph.parse_routines(s.line(ph.CAP),stage,o)
    emit("j77_routine_effective");old.scalar(s,prior.bool_sql(ph.effective_routines(stage)))
    emit("j77_private_scope");old.scalar(s,prior.bool_sql(ph.schema_scope(stage)))
    pr=prraw=None
    if stage>=189:
        emit("j77_private_physical");s.write(ph.PRIVATE_SQL);pr,prraw=ph.parse_private(s.line(ph.CAP),stage,o,r)
    if stage==199:
        emit("j77_final_directory_denied");old.scalar(s,prior.bool_sql(ph.directory_denial()))
    emit("j77_view_raw_deparse");s.write(ph.VIEW_SQL);v,vraw=ph.parse_view(s.line(ph.CAP),stage,o,view,dp.view,stage==199)
    emit("j77_items_policy_raw_deparse");row=policies[items.KEY];pi=items.parse(stage,row,rels["items"],o["auth_uid"],o["blocked"]);ck(dp.policy(stage,row[5]))
    ip=m.ItemPolicy(pi[0],pi[1],(0,),"r",True,pi[2],None)
    emit("j77_media_guard_raw");s.write(GUARD_SQL);g,graw=guards(s.line(16384),stage,r,rels)
    s.write(old.RESTORE)
    return Receipt(stage,identity,defaults,r,pr,prraw,v,vraw,ip,g,graw)
def raw_delta(i,b,a):
    ck(type(i)is int and i in m.ORDINALS and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i))
    ck(b.defaults==a.defaults)
    # Seven bound OIDs: only private namespace/helper absent→present #189.
    if i==189:
        ck(b.identities[:2]==a.identities[:2]and b.identities[3:6]==a.identities[3:6]and b.identities[7:]==a.identities[7:]and b.identities[2]is None and b.identities[6]is None and m.oid(a.identities[2])and m.oid(a.identities[6])and b.private is None and a.private is not None)
    else:ck(b.identities==a.identities and b.private==a.private and b.private_raw==a.private_raw)
    ck(ph.view_raw_delta(i,b.view_raw,a.view_raw))
    if i==192:ck(b.media_guards==b.media_raw==()and len(a.media_guards)==2 and len(a.media_raw)==2)
    else:ck(b.media_guards==a.media_guards and b.media_raw==a.media_raw)
    return True
def run(*args):raise ValueError("HELD J77 new metadata capture; no actual188/full approved isolation")
