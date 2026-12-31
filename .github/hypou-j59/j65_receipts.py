"""J65 source-bound pure target and policy receipts; no DB dispatch."""
from hashlib import md5
import json,re
import j65_meta as m

ORDINALS=(158,159,160)
ck=m.ck
STAGES=(157,)+ORDINALS
FIXED=('recommended_items','conversation_page','my_unread_count','validate_item_media_url',
       'claim_background_jobs','finish_background_job','is_user_suspended','set_staff_role')
BODIES={
  'recommended_items':(m.REC156,m.REC159,159),
  'conversation_page':('6f1d86adb13e0ba9fa22ee860c5cff649370dd23bd99f4f64b177dffd7e620ae',)*2+(159,),
  'my_unread_count':('2267196e106c003a8a00ad9ae826fc992ffcc5a7b9d88b9b73db0c324ba3d1c3',)*2+(159,),
  'validate_item_media_url':('4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15',)*2+(159,),
  'claim_background_jobs':(m.WORKERS[0][-2],m.WORKERS[0][-1],160),
  'finish_background_job':(m.WORKERS[1][-2],m.WORKERS[1][-1],160),
  'is_user_suspended':(m.SUSPENSION126,m.SUSPENSION126,158),
  'set_staff_role':(m.STAFF158,m.STAFF158,158),
}
DEFAULTS=('50',"'main'::text, 30, NULL::timestamp with time zone, NULL::uuid",None,None,'3','NULL::text',None,None)
LEGACY_EXCLUDES=frozenset(('Participants can read private chat media', 'Participants can upload own private chat media', 'Owners can delete private chat media', 'Anyone can view item videos storage', 'Authenticated users can upload chat media', 'Authenticated users can upload item videos', 'Avatar images are publicly accessible', 'Item images are publicly accessible', 'Public can view chat media', 'Users can delete item images', 'Users can delete own avatar', 'Users can delete own chat media', 'Users can delete own item videos', 'Users can update item images', 'Users can update own avatar', 'Users can update own chat media', 'Users can update own item videos', 'Users can upload item images', 'Users can upload own avatar', 'Users can upload own chat media', 'Users can upload own item videos'))

def target_rows(stage,rows):
    ck(type(stage)is int and stage in STAGES and type(rows)is tuple)
    names=FIXED[:-1] if stage==157 else FIXED
    ck(len(rows)==len(names))
    by={}
    for n,row in zip(names,rows):
        ck(type(row)is tuple and len(row)==6)
        name,oid,sec,body,other,default=row
        ck(name==n and m.prior.oid(oid) and sec is True and m.prior.digest(other))
        before,after,change=BODIES[n]
        ck(body==(after if stage>=change else before) and default==DEFAULTS[FIXED.index(n)])
        by[n]=row
    ck(len({r[1]for r in rows})==len(rows))
    return by

# Raw stock row receipts are full exact PG jsonb text per physical policy;
# their canonical byte strings are supplied verbatim by future readback.
# Do not re-encode with Python JSON: PostgreSQL JSONB key ordering and
# spacing need not match. Recover the old jsonb_agg text with raw members.
# PostgreSQL 17.12 json_categorize_type routes OIDOID to OTHER; jsonb
# encodes oidout's unsigned decimal text as a JSON string, including oid[]
# elements. Decode only that exact representation for comparison; the raw
# jsonb member bytes themselves remain untouched for the aggregate MD5.
def raw_oid(value,allow_public=False):
    ck(type(value)is str and re.fullmatch(r"0|[1-9][0-9]{0,9}",value)is not None)
    n=int(value)
    ck(m.prior.oid(n)or(allow_public and n==0))
    return n
def parse_raw_stock(rows,pol,rel):
    ck(type(rows)is tuple and len(rows)<=512 and m.prior.oid(rel))
    result={}
    last=0
    names={k[2]:r for k,r in pol.items() if k[:2]==('storage','objects')}
    ck(len(names)==len(rows))
    for raw in rows:
        ck(type(raw)is bytes and 1<len(raw)<1048576 and b'\n'not in raw)
        def pairs(ps):
            d=dict(ps);ck(len(d)==len(ps));return d
        d=json.loads(raw,object_pairs_hook=pairs)
        ck(type(d)is dict and set(d)=={'oid','polname','polrelid','polcmd','polpermissive','polroles','polqual','polwithcheck'})
        name=d['polname'];ck(type(name)is str and name in names and name not in result)
        p=names[name];oid=raw_oid(d['oid']);row_rel=raw_oid(d['polrelid'])
        ck(oid>last and oid==p[0] and row_rel==p[1]==rel)
        ck(type(d['polroles'])is list)
        roles=[raw_oid(v,allow_public=True)for v in d['polroles']]
        ck(d['polcmd']==p[2] and type(d['polpermissive'])is bool and d['polpermissive'] is p[3] and roles==p[4])
        for key,index in (('polqual',7),('polwithcheck',8)):
            ck((d[key] is None)==(p[index] is None))
            if d[key] is not None:ck(type(d[key])is str and m.policy.parse_node(d[key])==p[index])
        result[name]=(oid,raw)
        last=oid
    return result

def projected_stock(stage,raw_by_name,accepted,legacy_excludes):
    # Legacy set is immutable, exact from pinned shell wrapper. Its names
    # plus the two verified physical keys only, not a generic new-key filter.
    ck(stage in STAGES and type(legacy_excludes)is frozenset and legacy_excludes==LEGACY_EXCLUDES and not set(legacy_excludes)&{k[2] for k in m.NEW_STORAGE})
    needed={k[2]for k in m.NEW_STORAGE} if stage>=158 else set()
    ck(set(accepted)==needed)
    for n,oid in accepted.items():ck(n in raw_by_name and raw_by_name[n][0]==oid)
    ck(set(raw_by_name)>=set(accepted))
    excluded=set(legacy_excludes)|set(accepted)
    members=[raw for _,raw in sorted((v for n,v in raw_by_name.items() if n not in excluded))]
    return md5(b'['+b', '.join(members)+b']').hexdigest()

