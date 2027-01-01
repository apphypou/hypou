"""HELD #189–199 assembly. No callable SQL controller; no production, clients or providers."""
from dataclasses import dataclass,replace
import hashlib,json
import j77_typed_held as typed
import j77_legacy_invariant_held as legacy
import j77_new_capture_held as new
import j77_catalog_projection_held as maps
import j77_pg_metadata_held as physical
import j76_capture as c76
import j75_capture as c75
from j61_control import HOLD
ck=typed.ck
def package_value(pkg):
    ck(type(pkg)is tuple and len(pkg)==2 and type(pkg[0])is int and 0<pkg[0]<=67108864 and typed.sha(pkg[1]))
    return hashlib.sha256((str(pkg[0])+" "+pkg[1]).encode("ascii")).hexdigest()
def fixed_values(pr):
    ck(type(pr)is legacy.Receipt and type(pr.physical)is tuple and tuple(v[0]for v in pr.physical)==legacy.KEYS)
    # Count AND hash of every separately-observed stable catalog subset, sorted by key.
    # Remaining field-by-field evidence stays in both receipts; no opaque toy constant.
    return tuple((k,hashlib.sha256((str(n)+":"+h).encode("ascii")).hexdigest())for k,n,h in pr.physical)
@dataclass(frozen=True)
class Anchor:
    full:c76.Frame
    relations:dict
    md5:str
    pair:tuple
    media:tuple
    cleanup:tuple
    avatar:tuple
    inv:tuple
    prior166:str
    bucket:str
    package:tuple
def anchor(f,leg,pair,media,cleanup,avatar,inv,md5,base166,bucket,pkg):
    ck(type(f)is c76.Frame and f.stage==188 and type(leg)is legacy.Receipt and leg.stage==188 and typed.sha(base166)and typed.sha(bucket))
    ck(isinstance(f.inherited,c75.Frame)and f.inherited.stage==187 and leg.directory==f.inherited.directory)
    j,h,b,inner,cat,pol,_=c75.raw_frames(f.inherited)
    ck(leg.catalog==cat and leg.policies==pol and leg.identity==inv[2]and leg.columns==inv[3]and leg.ext_snap==inner[1][1])
    ck(leg.stock==inv[0][0]and leg.extensions==inv[1]and leg.bucket==b"BUCKET:"+bucket.encode("ascii")+b"\n")
    ck(type(md5)is str and len(md5)==32 and all(c in "0123456789abcdef"for c in md5))
    ck(all(type(x)is tuple and len(x)==2 for x in(pair,media,cleanup,avatar))and all(typed.oid(i)for i in pair+media+cleanup+avatar)and len(set(pair+media+cleanup+avatar))==8)
    package_value(pkg)
    item=f.inherited.inherited.new.rels["items"]
    ck(item.name=="items"and len(item.cols)==23)
    by_name={r.name:r for r in h[1].rels.values()};ck({"items","item_images","item_videos"}<=set(by_name)and by_name["items"].oid==item.oid)
    rels={n:by_name[n]for n in("item_images","item_videos")};rels["items"]=item
    for n,r in rels.items():ck(leg.directory.rels.get(r.oid,())[:3]==("public",n,"r"))
    return Anchor(f,rels,md5,pair,media,cleanup,avatar,inv,base166,bucket,pkg)
@dataclass(frozen=True)
class Observation:
    legacy:legacy.Receipt
    new:new.Receipt
    typed:typed.Frame
def labels(stage):return legacy.labels(stage)+new.labels(stage)+("j77_storage_projection","j77_typed_bound")
def combine(s,stage,leg,a,emit):
    ck(type(a)is Anchor and type(leg)is legacy.Receipt and leg.stage==stage)
    for n,r in a.relations.items():ck(leg.directory.rels.get(r.oid,())[:3]==("public",n,"r"))
    z=new.capture(s,stage,a.relations,leg.policies,emit);ck(type(z)is new.Receipt and z.stage==stage)
    # Repeat live eight policy OID/name/digest comparisons, prior bucket, legacy bucket
    # and current metadata hash. A naked comparison of first recorded values is not enough.
    emit("j77_storage_projection")
    c76.projection(s,a.full,a.md5,a.pair,a.media,a.cleanup,a.avatar,a.inv,a.prior166,a.bucket)
    emit("j77_typed_bound")
    # Bind each independently collected name/role/schema address to the same
    # physical directory BEFORE any source is sent, not just after a change.
    owner=z.identities[0];public=z.identities[1];private=z.identities[2]
    ck(typed.oid(owner)and typed.oid(public)and (private is None if stage==188 else typed.oid(private)and private!=public))
    ck(leg.directory.rels.get(z.identities[8][3],())==("public","messages","r",owner))
    ck(leg.directory.rels.get(z.view.oid,())==("public","public_profiles","v",owner)and leg.directory.rels.get(z.view.directory_oid,())==("public","profile_directory","r",owner))
    ck(type(z.view_raw)is tuple and len(z.view_raw)==3)
    runtime=z.view_raw[2];ck(runtime[0]=="runtime_settings"and leg.directory.rels.get(runtime[1],())==("public","runtime_settings","r",owner))
    for n,row in z.routines:
        ns,name=n.split('.',1)
        if ns=="public":
            directory_row=leg.directory.funcs.get(row.oid)
            ck(type(directory_row)is tuple and len(directory_row)==4 and directory_row[:3]==("public",name,row.signature)and typed.sha(directory_row[3]))
        else:ck(ns=="private"and private is not None and row.oid not in leg.directory.funcs)
    for guard in z.media_guards:
        row=leg.directory.triggers.get(guard.oid)
        ck(type(row)is tuple and len(row)==5 and row[:4]==(guard.table_oid,"guard_reserved_item_media",guard.function_oid,False)and typed.sha(row[4]))
    ck(leg.bucket==b"BUCKET:"+a.bucket.encode("ascii")+b"\n" and leg.identity[0]==z.identities[5])
    # Flags follow a successful exact previous sterile/worker block on a sealed
    # local verifier. This never claims provider/APP integration validation.
    d=typed.Frame(stage,z.routines,z.private,z.view,z.policy,z.media_guards,fixed_values(leg),True,True,False,False,package_value(a.package))
    ck(z.defaults[0]==physical.PRIVATE_DEFAULTS and typed.verify(d,physical.PRIVATE_DEFAULTS,physical.PRIVATE_PIN))
    return Observation(leg,z,d)
def capture(s,stage,readonly,a,emit):
    leg=legacy.capture(s,stage,readonly,emit);return combine(s,stage,leg,a,emit)
def legacy_pair(i,b,a):
    # J64 inventories all namespaces (not just the extension schema). Build
    # the exact expected snapshot from the verified predecessor, never by
    # removing rows from the measured successor or trusting its reported hash.
    if i!=189:return legacy.unchanged(b.legacy,a.legacy)
    ck(b.legacy.stage==b.new.stage==188 and a.legacy.stage==a.new.stage==189)
    ck(b.new.private is None and b.new.private_raw is None and b.new.identities[2] is None)
    z=a.new;scope=z.private;ck(type(scope)is typed.PrivateScope and type(z.private_raw)is tuple and len(z.private_raw)==11)
    ns=z.private_raw[0];ck(type(ns)is tuple and len(ns)==6)
    owner,pub,oid=z.identities[:3];ck(typed.oid(owner)and typed.oid(pub)and typed.oid(oid)and pub!=oid)
    rights=typed.grant(physical.N_DEFAULT,typed.grants(("anon","authenticated","service_role"),("USAGE",)))
    ck(typed.oid(ns[0])and ns[0]==oid==scope.schema and typed.oid(ns[1])and ns[1]==owner and ns[2]is False)
    ck(ns[3]==scope.schema_acl==rights and typed.sha(ns[4])and typed.sha(ns[5]))
    k=("namespace",oid);old=b.legacy.ext_snap;ck(type(old)is dict and type(a.legacy.ext_snap)is dict and k not in old)
    # Independent private capture hashes [the verified pg_namespace row,
    # null, null]; an ordinary outgoing dependency or any initial privilege
    # in the actual global snapshot necessarily yields a different digest.
    post=a.legacy.ext_snap.get(k)
    ck(type(post)is tuple and len(post)==2 and post[0]==ns[5]and post[1]is False)
    return legacy.unchanged(replace(b.legacy,ext_snap={**old,k:(ns[5],False)}),a.legacy)
def typed_delta(i,b,a,context):
    ck(type(i)is int and i in typed.ORDINALS and type(a)is Observation and type(b)is Observation and type(context)is Anchor)
    ck(legacy_pair(i,b,a)and new.raw_delta(i,b.new,a.new))
    ck(maps.catalog_delta(i,b.legacy.catalog,a.legacy.catalog)and maps.directory(i,b.legacy.directory,a.legacy.directory,b.typed,a.typed))
    ck(maps.policy_delta(i,b.legacy.policies,a.legacy.policies,b.typed,a.typed,context.relations["items"],a.new.identities[5],a.new.identities[6]))
    ck(typed.transition(i,b.typed,a.typed,physical.PRIVATE_DEFAULTS,physical.PRIVATE_PIN))
    return True
def run(*args,**kwargs):raise HOLD("HELD #189-199: await actual188 plus complete dependency/ordinal/outer checks")
