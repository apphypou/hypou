"""J59 source-only draft metadata verifier for canonical catalog observations (no database/SQL).
Caller supplies bounded JSON from its independently reviewed read-only catalog query.
No app-client checks, source mutation, SQL composition, or execution.
"""
from pathlib import Path
import hashlib,importlib.util,json,re,sys
EXPECTED_SHA='19a9159fff43afafc1262cb9312127b87c6c8a50d11314e8801749f11af4b25a'
J59_HELPER_SHA='97e58f14e53f88e4bf03e39aa0f3c5c2999da936df1430980610c7bdbe43058a'
STAGES={'metadata_buckets','metadata_columns','metadata_constraints','metadata_enums','metadata_exact','metadata_exact_buckets','metadata_exact_enums','metadata_exact_function_acl','metadata_exact_function_arguments','metadata_exact_function_body','metadata_exact_function_defaults','metadata_exact_function_fields','metadata_exact_function_other','metadata_exact_function_returns','metadata_exact_function_set','metadata_exact_function_settings','metadata_exact_keys','metadata_exact_owner','metadata_exact_publication','metadata_exact_sequences','metadata_exact_storage_policies','metadata_exact_table_acl','metadata_exact_table_columns','metadata_exact_table_constraints','metadata_exact_table_fields','metadata_exact_table_indexes','metadata_exact_table_other','metadata_exact_table_policies','metadata_exact_table_set','metadata_exact_triggers','metadata_exact_views','metadata_functions','metadata_functions_acl','metadata_functions_defaults','metadata_functions_signature','metadata_global_constraints','metadata_indexes','metadata_load','metadata_policies','metadata_policies_directory','metadata_policies_storage','metadata_publication','metadata_site_settings','metadata_tables','metadata_triggers','metadata_views','metadata_views_acl','metadata_views_definition','metadata_views_options','metadata_views_shape'}
stage='metadata_load'
DEPARSE_SHA='9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc'
CORRELATED_SHA='00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f'
def need(cond):
    if cond is not True:raise ValueError('metadata mismatch')
def same(a,b):
    # Python equality alone accepts bool==int. Compare type-aware canonical JSON.
    return json.dumps(a,sort_keys=True,separators=(',',':'))==json.dumps(b,sort_keys=True,separators=(',',':'))
def digest(data):return hashlib.sha256(data).hexdigest()
def norm(x):
    if x is None:return None
    need(type(x) is str)
    x=re.sub(r'\bpublic\.(is_item_owner|is_match_participant|is_conversation_participant|has_role)\b',r'\1',x)
    x=re.sub(r'::public\.app_role\b','::app_role',x)
    return re.sub(r'[\s()]','',x)
def deparse_module():
    path=Path(__file__).with_name('exact_deparse.py')
    need(digest(path.read_bytes())==DEPARSE_SHA)
    spec=importlib.util.spec_from_file_location('exact_source_deparse',path)
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
    return module
def correlated_module():
    path=Path(__file__).with_name('correlated_deparse.py')
    need(digest(path.read_bytes())==CORRELATED_SHA)
    # Validate the exact previous helper even before the sibling imports it.
    need(digest(Path(__file__).with_name('exact_deparse.py').read_bytes())==DEPARSE_SHA)
    spec=importlib.util.spec_from_file_location('correlated_source_deparse',path)
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
    return module
ARRAY_SHA='bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47'
def array_module():
    path=Path(__file__).with_name('array_deparse.py')
    need(digest(path.read_bytes())==ARRAY_SHA)
    spec=importlib.util.spec_from_file_location('array_source_deparse',path)
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
    return module
J51_DEPARSE_SHA='952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7'
def j51_deparse_module():
    path=Path(__file__).with_name('j51_exact_deparse.py')
    need(digest(path.read_bytes())==J51_DEPARSE_SHA)
    need(digest(Path(__file__).with_name('exact_deparse.py').read_bytes())==DEPARSE_SHA)
    spec=importlib.util.spec_from_file_location('j51_source_deparse',path)
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
    return module

J53_DEPARSE_SHA='8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b'
def j53_deparse_module():
    path=Path(__file__).with_name('j53_exact_deparse.py')
    need(digest(path.read_bytes())==J53_DEPARSE_SHA)
    need(digest(Path(__file__).with_name('exact_deparse.py').read_bytes())==DEPARSE_SHA)
    spec=importlib.util.spec_from_file_location('j53_source_deparse',path)
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
    return module

J54_DEPARSE_SHA='eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22'
def j54_deparse_module():
    path=Path(__file__).with_name('j54_exact_deparse.py')
    need(digest(path.read_bytes())==J54_DEPARSE_SHA)
    need(digest(Path(__file__).with_name('j51_exact_deparse.py').read_bytes())==J51_DEPARSE_SHA)
    need(digest(Path(__file__).with_name('j53_exact_deparse.py').read_bytes())==J53_DEPARSE_SHA)
    need(digest(Path(__file__).with_name('exact_deparse.py').read_bytes())==DEPARSE_SHA)
    spec=importlib.util.spec_from_file_location('j54_source_deparse',path)
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
    return module

J55_DEPARSE_SHA='67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a'
def j55_deparse_module():
    path=Path(__file__).with_name('j55_exact_deparse.py')
    need(digest(path.read_bytes())==J55_DEPARSE_SHA)
    need(digest(Path(__file__).with_name('array_deparse.py').read_bytes())==ARRAY_SHA)
    need(digest(Path(__file__).with_name('exact_deparse.py').read_bytes())==DEPARSE_SHA)
    spec=importlib.util.spec_from_file_location('j55_source_deparse',path)
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
    return module
def j55_policy(raw,e):
    if e is None:need(raw is None);return None
    need(type(e) is dict and e.get('kind') in ('EXACT_ADMIN_ROLE','EXACT_UID_OWNER','EXACT_CLIENT_DIAGNOSTIC_OWNER'))
    need(j55_deparse_module().policy_exact(raw,e));return e
def j55_sequence_metadata(raw,want):
    need(type(raw) is list)
    expected=want.get('identitySequences',{})
    need(len(raw)==len(expected));out={}
    for r in raw:
        need(type(r) is dict and set(r)=={'name','kind','schema','owner','dataType','start','increment','minimum','maximum','cache','cycle','dependency','aclRows'})
        need(r['kind']=='S')
        e=expected[r['name']]
        v={k:r[k] for k in ('schema','owner','dataType','start','increment','minimum','maximum','cache','cycle','dependency')}
        v['explicitAclRows']=table_acl(r['aclRows'],e['explicitAclRows'])
        need(same(v,e));unique_insert(out,r['name'],v)
    need(same(out,expected));return out

J56_DEPARSE_SHA='6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58'
def j56_deparse_module():
    path=Path(__file__).with_name('j56_exact_deparse.py')
    need(digest(path.read_bytes())==J56_DEPARSE_SHA)
    need(digest(Path(__file__).with_name('j55_exact_deparse.py').read_bytes())==J55_DEPARSE_SHA)
    need(digest(Path(__file__).with_name('array_deparse.py').read_bytes())==ARRAY_SHA)
    need(digest(Path(__file__).with_name('exact_deparse.py').read_bytes())==DEPARSE_SHA)
    spec=importlib.util.spec_from_file_location('j56_source_deparse',path)
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
    return module
def j56_staff(raw,e):
    if e is None:need(raw is None);return None
    need(same(e,{'kind':'EXACT_STAFF_ROLE','function':'is_staff','uid':'auth.uid'}))
    need(j56_deparse_module().staff_exact(raw));return e

def typed_numeric_default(raw,value,datatype):
    need(j51_deparse_module().numeric_literal_exact(raw,value,datatype))
    return str(value)

def exact_check(raw,e):
    k=e.get('kind')
    if k=='EXACT_TRIMMED_CHAR_LENGTH_RANGE':
        need(same(e,{'kind':k,'column':'reason','lower':3,'upper':500}))
        need(j56_deparse_module().trimmed_reason_exact(raw));return e
    if k=='EXACT_NULLNESS_EQUAL':
        need(same(e,{'kind':k,'columns':['lifted_at','lifted_by']}))
        need(j56_deparse_module().nullness_equal_exact(raw));return e
    if k in ('EXACT_CHAR_LENGTH_RANGE','EXACT_NULLABLE_NONNEGATIVE','EXACT_NULLABLE_NUMERIC_RANGE','EXACT_JSONB_OBJECT','EXACT_JSONB_TEXT_OCTET_LIMIT','EXACT_EITHER_NOT_NULL','EXACT_COLUMN_GTE') or (k=='EXACT_NONNEGATIVE' and e.get('column')=='amount_cents') or (k=='EXACT_NUMERIC_RANGE' and e.get('column')=='score'):
        need(j55_deparse_module().check_exact(raw,e));return e
    if e.get('kind')=='EXACT_NONNEGATIVE':
        need(same(e,{'kind':'EXACT_NONNEGATIVE','column':'cash_amount_cents','lower':0,'type':'integer'}))
        need(j51_deparse_module().numeric_constraint_exact(raw,'cash_amount_cents','integer'))
        return e
    if e.get('kind')=='EXACT_NUMERIC_RANGE':
        col=e.get('column')
        if col=='focal_scale':
            need(same(e,{'kind':'EXACT_NUMERIC_RANGE','column':col,'lower':1,'upper':4,'type':'numeric'}))
            need(j54_deparse_module().scale_constraint_exact(raw));return e
        need(col in ('focal_x','focal_y') and same(e,{'kind':'EXACT_NUMERIC_RANGE','column':col,'lower':0,'upper':100,'type':'numeric'}))
        need(j51_deparse_module().numeric_constraint_exact(raw,col,'numeric',100))
        return e
    return array_exact(raw,e)

def archive_pred(raw,model):
    if model is None:
        need(raw is None);return None
    need(type(model) is dict and model.get('kind')=='EXACT_ARCHIVE_PARTICIPANT')
    need(j51_deparse_module().archive_exact(raw));return model

J58_DEPARSE_SHA='98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8'
def j58_deparse_module():
    path=Path(__file__).with_name('j58_exact_deparse.py')
    need(digest(path.read_bytes())==J58_DEPARSE_SHA)
    need(digest(Path(__file__).with_name('j56_exact_deparse.py').read_bytes())==J56_DEPARSE_SHA)
    need(digest(Path(__file__).with_name('array_deparse.py').read_bytes())==ARRAY_SHA)
    spec=importlib.util.spec_from_file_location('j58_source_deparse',path)
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
    return module

def array_exact(raw,model):
    need(type(model) is dict and set(model)=={'kind','column','labels'})
    need(model['kind']=='EXACT_TEXT_IN_ARRAY')
    if model['column']=='event_name' and len(model['labels'])==21:
        need(j58_deparse_module().event_exact(raw,model['labels']))
    elif model['column']=='platform' and model['labels']==['ios','android']:
        need(j58_deparse_module().beta_platform_exact(raw,model['labels']))
    elif model['column']=='event_name' and len(model['labels'])==17:
        need(j56_deparse_module().event_labels_exact(raw,model['labels']))
    elif model['column'] in ('source','level','event_name'):
        need(j55_deparse_module().text_array_exact(raw,model['column'],model['labels']))
    else:
        need(array_module().exact(raw,model['column'],model['labels']))
    return model
def partial_exact(raw,model,table,name):
    if (table,name)==('waitlist','waitlist_converted_at_idx'):
        need(same(model,{'kind':'EXACT_NOT_NULL','column':'converted_at'}))
        helper=j55_deparse_module()
        need(helper.parse(raw,['converted_at'])==('nonnull',helper.C('converted_at')));return model
    if model.get('kind')=='EXACT_IS_NULL':
        need(same(model,{'kind':'EXACT_IS_NULL','column':'lifted_at'}))
        need(j56_deparse_module().lifted_null_exact(raw));return model
    if model.get('kind')=='EXACT_NOT_NULL':
        need(same(model,{'kind':'EXACT_NOT_NULL','column':'user_id'}))
        need(j55_deparse_module().not_null_exact(raw,'user_id'));return model
    if model.get('kind')=='EXACT_TEXT_IN_ARRAY':
        return array_exact(raw,model)
    # Source-specific reports pending predicate only. Never collapse literal
    # spaces or arbitrary syntax to compare an expression.
    need(same(model,{'kind':'EXACT_TEXT_EQUAL','column':'status','label':'pending'}))
    need(type(raw) is str and len(raw)<=256)
    literal=r"'pending'(?:\s*::\s*(?:pg_catalog\s*\.\s*)?text)?"
    e=rf"status\s*=\s*{literal}"
    need(re.fullmatch(rf"\s*(?:{e}|\(\s*{e}\s*\))\s*",raw) is not None)
    return model

def table_acl(raw,expected):
    # Source GRANTs do not imply exclusive effective rights. The exact stock
    # explicit table ACL rows + source grants must agree with observations.
    need(type(raw) is list and len(raw)==len(expected))
    for r in raw:
        need(type(r) is dict and set(r)=={'grantee','grantor','privilege','isGrantable'})
        need(type(r['grantee']) is str and type(r['privilege']) is str and r['grantor']=='postgres' and r['isGrantable'] is False)
    actual=sorted(raw,key=lambda r:(r['grantee'],r['privilege'],r['grantor'],r['isGrantable']))
    need(same(actual,expected))
    return actual

def global_named_constraints(raw,want):
    # These two source DO guards consult global conname, not just public.
    # Actual query must include all schemas and domain constraints (null table).
    # Scoped exact table constraint validation independently proves kind/keys.
    names={'conversations_match_id_key','ratings_unique_per_rater_match'}
    expected=sorted([{'schema':'public','table':table,'name':name}
                     for table,t in want['tables'].items() for name in t['constraints'] if name in names], key=lambda r:(r['schema'],r['table'],r['name']))
    need(type(raw) is list and len(raw)==len(expected))
    for r in raw:
        need(type(r) is dict and set(r)=={'schema','table','name'})
        need(all(type(r[k]) is str for k in ('schema','table','name')))
    actual=sorted(raw,key=lambda r:(r['schema'],r['table'],r['name']))
    need(same(actual,expected))

def room_default(raw):
    # Exact UUID generator and text cast only; do not strip arbitrary
    # whitespace/parentheses within identifiers or evaluate expressions.
    need(type(raw) is str and len(raw)<=256)
    f=r"(?:pg_catalog\s*\.\s*)?gen_random_uuid\s*\(\s*\)"
    cast=r"\s*::\s*(?:pg_catalog\s*\.\s*)?text"
    e=rf"(?:{f}|\(\s*{f}\s*\)){cast}"
    need(re.fullmatch(rf"\s*(?:{e}|\(\s*{e}\s*\))\s*",raw) is not None)
    return 'gen_random_uuid()::text'
def function_acl(raw,expected):
    # Targeted raw explicit catalog ACL only. No acldefault fallback,
    # role-membership expansion, or effective privilege assertion.
    need(type(raw) is list and len(raw)==len(expected))
    for r in raw:
        need(type(r) is dict and set(r)=={'grantee','grantor','privilege','isGrantable'})
        need(type(r['grantee']) is str and r['grantor']=='postgres' and r['privilege']=='EXECUTE' and r['isGrantable'] is False)
    actual=sorted(raw,key=lambda r:r['grantee'])
    need(same(actual,expected))
    return actual
def unique_insert(d,k,v):
    need(k not in d);d[k]=v
def expected(path,ordinal):
    raw=Path(path).read_bytes(); need(digest(raw)==EXPECTED_SHA)
    m=json.loads(raw)
    need(type(ordinal) is int and ordinal in (136,137))
    need(all(m[k] is False for k in ('executionApproved','sqlGenerated','sqlExecuted','backendValidated','originRuntimeVerified')))
    return m['checkpoints'][str(ordinal)]
def null_default(value):
    # Semantic explicit NULL is only permitted at the one source-verified
    # nullable #26 field; don't silently normalize defaults elsewhere.
    return value is None or (type(value) is str and norm(value).lower() in ('null','null::timestampwithtimezone','null::timestamptz'))
def j59_helper():
    p=Path(__file__).with_name('j59_exact_deparse.py');need(digest(p.read_bytes())==J59_HELPER_SHA)
    spec=importlib.util.spec_from_file_location('j59_source_deparse',p);m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m);return m

def default_literals(raw,count,expected):
    need(type(count) is int and count==len(expected))
    if not expected:
        need(raw is None or raw=='');return []
    if any(a['name'] in ('p_message_type','p_referred_by','p_require_owner') for a in expected):
        return j59_helper().default_exact(raw,expected)
    if same(expected,[{'name':'p_cash_amount_cents','type':'integer','literal':0}]):
        need(j51_deparse_module().numeric_literal_exact(raw,0,'integer'))
        return [{'name':'p_cash_amount_cents','type':'integer','literal':0}]
    if same(expected,[{'name':'p_data','type':'jsonb','literal':{}}]):
        # Exact typed empty JSONB object only. Never parse/evaluate an arbitrary
        # expression or normalize whitespace inside its JSON text literal.
        need(type(raw) is str and len(raw)<=128)
        literal=r"'\{\}'\s*::\s*(?:pg_catalog\s*\.\s*)?jsonb"
        need(re.fullmatch(rf"\s*(?:{literal}|\(\s*{literal}\s*\))\s*",raw) is not None)
        return [{'name':'p_data','type':'jsonb','literal':{}}]
    if same(expected,[{'name':'p_limit','type':'integer','literal':50}]):
        need(type(raw) is str and norm(raw).lower() in {'50','50::integer','50::pg_catalog.int4'})
        return [{'name':'p_limit','type':'integer','literal':50}]
    need(same(expected,[{'name':'p_radius_km','type':'double precision','literal':50},{'name':'p_user_id','type':'uuid','literal':None},{'name':'p_limit','type':'integer','literal':50}]))
    # Only nearby_items' three source-pinned defaults; no expression evaluation.
    need(type(raw) is str)
    parts=[norm(p).lower() for p in raw.split(',')]
    need(len(parts)==3)
    need(parts[0] in {'50','50.0','50::doubleprecision','50.0::doubleprecision',"'50'::doubleprecision","'50.0'::doubleprecision"})
    need(parts[1] in {'null','null::uuid'})
    need(parts[2] in {'50','50::integer'})
    return [{'name':'p_radius_km','type':'double precision','literal':50},{'name':'p_user_id','type':'uuid','literal':None},{'name':'p_limit','type':'integer','literal':50}]

def enum_type(t):
    # Exact public enum identity is separately verified from pg_type/pg_enum.
    return 'app_role' if t=='public.app_role' else t
def referral_default(raw):
    # Only source-pinned encode(gen_random_bytes(6),'hex') with its stock
    # implicit text cast/optional exact namespace rendering. Do not evaluate.
    need(type(raw) is str)
    need(re.fullmatch(r"\s*(?:pg_catalog\.)?encode\(\s*(?:extensions\.)?gen_random_bytes\(\s*6\s*\)\s*,\s*'hex'\s*(?:::text)?\s*\)\s*",raw) is not None)
    return "encode(gen_random_bytes(6), 'hex'::text)"


def exact_diff_family(out,want):
    """Only a fixed family enum; both values remain in the local comparator."""
    if type(out) is not dict or type(want) is not dict or set(out)!=set(want):
        return 'metadata_exact_keys'
    def map_family(k,groups,prefix):
        a,b=out[k],want[k]
        if type(a) is not dict or type(b) is not dict or set(a)!=set(b):return prefix+'_set'
        for name in sorted(b):
            x,y=a[name],b[name]
            if same(x,y):continue
            if type(x) is not dict or type(y) is not dict or set(x)!=set(y):return prefix+'_fields'
            for cat,fields in groups:
                if any(field in x and not same(x[field],y[field]) for field in fields):
                    return prefix+'_'+cat
            return prefix+'_other'
        return 'metadata_exact'
    if not same(out['tables'],want['tables']):
        return map_family('tables',(
            ('columns',('columns',)),('policies',('policies',)),('constraints',('constraints',)),('indexes',('indexes',)),('acl',('explicitAclRows','explicitColumnAclRows'))),'metadata_exact_table')
    if not same(out['functions'],want['functions']):
        return map_family('functions',(
            ('body',('bodySHA256','sourceOrdinal')),('arguments',('inputArguments','tableOutput')),('defaults',('defaultArguments',)),('returns',('returnsSet','returnType')),('settings',('settings','securityDefiner','volatility','language')),('acl',('explicitAclRows',))),'metadata_exact_function')
    for k,cat in (('storagePolicies','storage_policies'),('triggers','triggers'),('buckets','buckets'),('publicationMembers','publication'),('views','views'),('enumTypes','enums'),('identitySequences','sequences'),('owner','owner')):
        if k in out and not same(out[k],want[k]):return 'metadata_exact_'+cat
    return 'metadata_exact'

def canonical(raw,want):
    global stage
    stage='metadata_tables'
    out={'owner':raw['owner'],'tables':{},'functions':{},'triggers':{},'storagePolicies':{},'buckets':{},'publicationMembers':[],'views':[],'enumTypes':{}}
    need(out['owner']=='postgres')
    for r in raw['tables']:
        t=r['table']; need(r['replica_identity'] in ('d','f'))
        v=dict(kind=r['kind'],owner=r['owner'],rls=r['rls'],forceRls=r['force'],replicaIdentity=r['replica_identity'],columns={},policies={},constraints={},indexes={})
        e=want['tables'][t]
        if 'explicitAclRows' in e:v['explicitAclRows']=table_acl(r['aclRows'],e['explicitAclRows'])
        if 'comment' in e:
            need(t=='observability_events' and type(r['comment']) is str and r['comment']==e['comment']);v['comment']=r['comment']
        unique_insert(out['tables'],t,v)
    need(set(out['tables'])==set(want['tables']))
    sequences=j55_sequence_metadata(raw['identitySequences'],want)
    if 'identitySequences' in want:out['identitySequences']=sequences
    # #60 original config seed is deliberately omitted. Expect the actual
    # site_settings table empty after the approved exact derivative, not a
    # synthetic link value or a source historical URL.
    stage='metadata_site_settings'
    if 'site_settings' in want['tables']:
        need(raw['siteSettingsEmpty'] is True)
    else:
        need('siteSettingsEmpty' not in raw or raw['siteSettingsEmpty'] is None)
    stage='metadata_enums'
    for r in raw['enumTypes']:
        need(type(r['labels']) is list and all(type(x) is str for x in r['labels']))
        unique_insert(out['enumTypes'],r['name'],dict(schema=r['schema'],owner=r['owner'],labels=r['labels']))
    need(same(out['enumTypes'],want['enumTypes']))
    stage='metadata_columns'
    for r in raw['columns']:
        t,n=r['table'],r['column']
        v=dict(type=enum_type(r['type']),notNull=r['notnull'],default=r['default'])
        e=want['tables'][t]['columns'][n]
        need(type(r['identity']) is str and r['identity']==e.get('identity',''))
        if 'identity' in e:
            need(t=='observability_events' and n=='id' and e['identity']=='a' and r['default'] is None)
            v['identity']=r['identity']
        if t=='profiles' and n=='chat_terms_accepted_at':
            need(null_default(v['default']));v['default']=None;v['defaultSemantic']='NULL'
        if t=='waitlist' and n=='referral_code':v['default']=referral_default(v['default'])
        if t=='call_sessions' and n=='room_name':v['default']=room_default(v['default'])
        if t=='matches' and n=='cash_amount_cents':
            v['default']=typed_numeric_default(v['default'],0,'integer')
        if t=='item_images' and n in ('focal_x','focal_y'):
            v['default']=typed_numeric_default(v['default'],50,'numeric')
        if t=='item_images' and n=='focal_scale':
            need(j54_deparse_module().scale_default_exact(v['default']));v['default']='1'
        unique_insert(out['tables'][t]['columns'],n,v)
    # Nonempty app-table column ACL rows only, exact authorized columns.
    ca=raw['columnACLs'];need(type(ca) is list);by={}
    for row in ca:
        need(type(row) is dict and set(row)=={'table','column','aclRows'})
        need(row['table']=='messages' and row['column'] in want['tables']['messages']['explicitColumnAclRows'])
        unique_insert(by,row['column'],table_acl(row['aclRows'],want['tables']['messages']['explicitColumnAclRows'][row['column']]))
    need(same(by,want['tables']['messages']['explicitColumnAclRows']))
    out['tables']['messages']['explicitColumnAclRows']=by
    stage='metadata_policies'
    def pol(r):
        global stage
        stage='metadata_policies'
        roles=r['roles'];need(type(roles) is list and all(type(x) is str for x in roles))
        need(len(roles)==len(set(roles)))
        if r['table']=='profile_directory':
            stage='metadata_policies_directory'
            need(r['name']=='Anyone can read profile directory' and j59_helper().is_true(r['using']) and r['check'] is None)
            return dict(cmd=r['cmd'],roles=sorted(roles),permissive=r['permissive'],using='true',withCheck=None)
        if r['table']=='objects' and r['name'] in ('Participants can read private chat media','Participants can upload own private chat media','Owners can delete private chat media'):
            stage='metadata_policies_storage'
            e=want['storagePolicies'][r['name']]
            for col,key in (('using','using'),('check','withCheck')):
                if e[key] is None:need(r[col] is None)
                else:need(j59_helper().storage_access(r[col],e[key]['requireOwner']))
            return dict(cmd=r['cmd'],roles=sorted(roles),permissive=r['permissive'],using=e['using'],withCheck=e['withCheck'])
        if r['name'].startswith('Staff can '):
            e=want['tables'][r['table']]['policies'][r['name']]
            need(type(e['using']) is dict and e['using'].get('kind')=='EXACT_STAFF_ROLE')
            using=j56_staff(r['using'],e['using']);check=j56_staff(r['check'],e['withCheck'])
            return dict(cmd=r['cmd'],using=using,withCheck=check,roles=sorted(roles),permissive=r['permissive'])
        if r['table'] in ('beta_testers','observability_events','product_events','acquisition_attribution','marketing_spend','nps_responses','admin_audit_logs') or (r['table']=='waitlist' and r['name']=='Admins can view waitlist'):
            e=want['tables'][r['table']]['policies'][r['name']]
            using=j55_policy(r['using'],e['using']);check=j55_policy(r['check'],e['withCheck'])
            return dict(cmd=r['cmd'],using=using,withCheck=check,roles=sorted(roles),permissive=r['permissive'])
        if r['table']=='conversation_hype_states':
            e=want['tables']['conversation_hype_states']['policies'][r['name']]
            need(e['using']['kind']=='EXACT_HYPE_PARTICIPANT' and same(e['using'],e['withCheck']))
            d=j53_deparse_module();need(d.hype_exact(r['using']) and d.hype_exact(r['check']))
            return dict(cmd=r['cmd'],using=e['using'],withCheck=e['withCheck'],roles=sorted(roles),permissive=r['permissive'])
        if r['table']=='call_sessions' and r['name']=='Caller can insert calls':
            e=want['tables']['call_sessions']['policies'][r['name']]
            if type(e['withCheck']) is dict:
                need(same(e['withCheck'],{'kind':'EXACT_CALL_UNBLOCKED_PARTICIPANT','participantFunction':'is_conversation_participant','blockedFunction':'is_conversation_blocked','correlatedColumn':'conversation_id','callerColumn':'caller_id','sourceOrdinal':118}) and r['using'] is None)
                need(j54_deparse_module().caller_exact(r['check']))
                return dict(cmd=r['cmd'],using=None,withCheck=e['withCheck'],roles=sorted(roles),permissive=r['permissive'])
        if r['table']=='messages' and r['name']=='Participants can send messages':
            e=want['tables']['messages']['policies'][r['name']]
            if type(e['withCheck']) is dict:
                need(e['withCheck']['kind']=='EXACT_MESSAGE_UNBLOCKED_PARTICIPANT' and r['using'] is None)
                d=j53_deparse_module(); ordinal=e['withCheck']['sourceOrdinal']
                if ordinal==136:
                    # #136 recreates this same three-condition policy in a
                    # distinct source order. Admit only its exact ordered AST.
                    p=d.Blocked(r['check']); actual=p.expr('outer');p.end()
                    need(actual==('and',('and',('eq',('auth_uid',),('column','sender_id')),('is_conversation_participant',('column','conversation_id'))),('not',('is_conversation_blocked',('column','conversation_id')))))
                else:
                    need(ordinal==117 and d.blocked_exact(r['check']))
                return dict(cmd=r['cmd'],using=None,withCheck=e['withCheck'],roles=sorted(roles),permissive=r['permissive'])
        if r['table']=='conversation_archives':
            e=want['tables']['conversation_archives']['policies'][r['name']]
            using=archive_pred(r['using'],e['using'])
            check=archive_pred(r['check'],e['withCheck'])
            return dict(cmd=r['cmd'],using=using,withCheck=check,roles=sorted(roles),permissive=r['permissive'])
        if r['table']=='waitlist' and r['name']=='Users can view own waitlist entry by email':
            # Expected source anchor validated by exact bounded AST comparator.
            e=want['tables']['waitlist']['policies'][r['name']]['using']
            need(deparse_module().waitlist_exact(r['using']))
            using=e
        elif r['table']=='items' and r['name']=='Match participants can view traded items':
            # Exact correlated relation and parenthesized boolean grouping,
            # never flatten the OR/AND structure of the source predicate.
            e=want['tables']['items']['policies'][r['name']]['using']
            need(correlated_module().exact(r['using']))
            using=e
        else:using=norm(r['using'])
        return dict(cmd=r['cmd'],using=using,withCheck=norm(r['check']),roles=sorted(roles),permissive=r['permissive'])
    for r in raw['policies']:unique_insert(out['tables'][r['table']]['policies'],r['name'],pol(r))
    for r in raw['storage_policies']:
        need(r['table']=='objects');unique_insert(out['storagePolicies'],r['name'],pol(r))
    stage='metadata_constraints'
    for r in raw['constraints']:
        t=r['table'];v=dict(kind=r['kind'],keys=r['keys'],valid=r['valid'],deferrable=r['deferrable'],deferred=r['deferred'])
        kind=v['kind']
        if kind=='f':v.update(targetSchema=r['target_schema'],targetTable=r['target_table'],targetKeys=r['target_keys'],delete=r['delete'],update=r['update'],match=r['match'])
        elif kind=='c':
            e=want['tables'][t]['constraints'][r['name']]['expression']
            v['expression']=exact_check(r['expression'],e) if type(e) is dict else norm(r['expression'])
        else:need(kind in ('p','u'))
        if kind!='f':
            need(r['target_schema'] is None and r['target_table'] is None and r['target_keys']==[] and r['delete'] is None and r['update'] is None and r['match'] is None)
        if kind!='c':need(r['expression'] is None)
        unique_insert(out['tables'][t]['constraints'],r['name'],v)
    stage='metadata_global_constraints'
    global_named_constraints(raw['globalNamedConstraints'],want)
    stage='metadata_indexes'
    for r in raw['indexes']:
        v=dict(method=r['method'],keys=r['keys'],unique=r['unique'],valid=r['valid'],ready=r['ready'],plain=r['simple'])
        e=want['tables'][r['table']]['indexes'][r['name']]
        n=len(r['keys'])
        need(type(r['keyCount']) is int and type(r['attributeCount']) is int and r['keyCount']==n and r['attributeCount']==n)
        need(type(r['keyOptions']) is list and len(r['keyOptions'])==n and all(type(x) is int for x in r['keyOptions']))
        need(same(r['keyOptions'],e.get('keyOptions',[0]*n)))
        if 'keyOptions' in e:v['keyOptions']=r['keyOptions']
        if 'expressions' in e:
            need((r['table'],r['name'])==('beta_testers','beta_testers_email_unique'))
            need(same(e['expressions'],{'kind':'EXACT_LOWER_EMAIL','column':'email'}) and same(r['keys'],[None]) and r['simple'] is False and r['unique'] is True and r['predicate'] is None)
            need(j55_deparse_module().lower_email_exact(r['expressions']));v['expressions']=e['expressions']
        else:
            need(r['expressions'] is None)
            if 'predicate' in e:
                need(r['simple'] is False)
                if (r['table'],r['name']) in (('observability_events','observability_events_error_idx'),('product_events','product_events_user_occurred_at_idx'),('product_events','product_events_event_user_occurred_at_idx'),('user_suspensions','user_suspensions_active_idx'),('waitlist','waitlist_converted_at_idx')):
                    need(r['unique'] is False)
                else:
                    need(r['unique'] is True)
                v['predicate']=partial_exact(r['predicate'],e['predicate'],r['table'],r['name'])
            else:
                need(r['predicate'] is None and r['simple'] is True)
        unique_insert(out['tables'][r['table']]['indexes'],r['name'],v)
    stage='metadata_functions'
    overload_mode='create_proposal(uuid[],uuid,integer)' in want['functions']
    signatures={}
    if overload_mode:
        # Match exact ordered input signature, not just overload name.
        # Earlier model keys are intentionally preserved.
        for key,e in want['functions'].items():
            name=key.split('(',1)[0];types=tuple(a['type'] for a in e['inputArguments'])
            if key!=name:
                need(key=='create_proposal(uuid[],uuid,integer)' and key==name+'('+','.join(types)+')')
            unique_insert(signatures,(name,types),key)
    for r in raw['functions']:
        stage='metadata_functions_signature'
        name=r['name']
        args=[];outputs=[]
        for a in r['inputArguments']:
            mode=a['mode']; val=dict(name=a['name'],type=enum_type(a['type']))
            if mode=='i':
                if overload_mode:need(not outputs)
                args.append(val)
            elif mode=='t':outputs.append(val)
            else:raise ValueError('unexpected argument mode')
        if overload_mode:name=signatures[(name,tuple(a['type'] for a in args))]
        e=want['functions'][name]
        need(type(r['body']) is str)
        # sourceOrdinal is resolved by expected checkpoint; body hash must
        # independently match observed prosrc.
        stage='metadata_functions_defaults'
        v=dict(sourceOrdinal=e['sourceOrdinal'],bodySHA256=digest(r['body'].encode('utf-8')),language=r['language'],returnType=r['returns'],returnsSet=r['proretset'],inputArguments=args,tableOutput=outputs,defaultArguments=default_literals(r['defaults'],r['defaultCount'],e['defaultArguments']),securityDefiner=r['security'],volatility=r['volatility'],owner=r['owner'],settings=r['settings'])
        if name in ('send_message','join_waitlist') and v['returnType']=='public.'+e['returnType']:v['returnType']=e['returnType']
        stage='metadata_functions_acl'
        if 'explicitAclRows' in e:v['explicitAclRows']=function_acl(r['aclRows'],e['explicitAclRows'])
        unique_insert(out['functions'],name,v)
    stage='metadata_triggers'
    for r in raw['triggers']:
        v=dict(schema=r['schema'],table=r['table'],type=r['type'],functionSchema=r['function_schema'],function=r['function'],enabled=r['enabled'],ordinary=r['ordinary'])
        unique_insert(out['triggers'],r['name'],v)
    stage='metadata_buckets'
    for r in raw['buckets']:unique_insert(out['buckets'],r['id'],r)
    stage='metadata_views'
    need(type(raw['views']) is list and len(raw['views'])==len(want['views']))
    if want['views']:
        need(len(want['views'])==1 and len(raw['views'])==1)
        stage='metadata_views_shape'
        v=raw['views'][0];e=want['views'][0];need(type(v) is dict)
        need(same({k:v[k] for k in ('schema','name','owner','kind','columns')},{k:e[k] for k in ('schema','name','owner','kind','columns')}))
        # Exact source had no reloptions, hence catalog NULL/empty only (no
        # security_invoker nor security_barrier overrides, nor unknown options).
        stage='metadata_views_options'
        need(type(v['reloptions']) is list and len(v['reloptions'])==2 and sorted(v['reloptions'])==['security_barrier=true','security_invoker=true'])
        need(v['columnACLsEmpty'] is True)
        stage='metadata_views_definition'
        need(j59_helper().view_exact(v['definition']))
        stage='metadata_views_acl'
        table_acl(v['aclRows'],e['explicitAclRows'])
        # Source anchor/status copied only after independent actual structure,
        # stock ACL, ownership and exact projection checks pass.
        out['views']=[e]
    stage='metadata_publication'
    need(type(raw['publication']) is list and len(raw['publication'])==len(set(raw['publication'])))
    out['publicationMembers']=sorted(raw['publication'])
    stage='metadata_exact'
    if not same(out,want):stage=exact_diff_family(out,want)
    need(same(out,want))
    return out

def verify(raw,path,ordinal):
    global stage
    stage='metadata_load'
    want=expected(path,ordinal)
    if ordinal>=128:
        # Metadata-only envelope; reject unmodeled worker/data/runtime receipts.
        need(type(raw) is dict and set(raw)=={'owner','tables','columns','policies','storage_policies','constraints','indexes','functions','triggers','buckets','publication','views','enumTypes','globalNamedConstraints','siteSettingsEmpty','identitySequences','columnACLs'})
    canonical(raw,want)
    return True

if __name__=='__main__':
    try:
        if len(sys.argv)!=3:raise ValueError('expected model and ordinal required')
        payload=sys.stdin.read(1048577);need(len(payload)<=1048576)
        verify(json.loads(payload),sys.argv[1],int(sys.argv[2]))
        sys.stdout.write('metadata_exact\n')
    except Exception:
        # Fixed enum only, never raw metadata/error/source. Caller must stop.
        sys.stdout.write((stage if stage in STAGES else 'metadata_load')+'\n')
        raise SystemExit(1)
