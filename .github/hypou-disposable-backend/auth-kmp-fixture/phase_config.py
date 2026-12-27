"""Pure exact config transition for one independent Auth synthetic phase.
Does not read/write env files, start services, open sockets or emit credentials.
"""
import hashlib,json,re
from auth_scenario import require

# Every key is carried from the previously proven disabled Auth runtime.
FIXED={
 'GOTRUE_API_PORT':'9999','GOTRUE_DB_DRIVER':'postgres','GOTRUE_DB_MAX_POOL_SIZE':'2',
 'GOTRUE_DB_MAX_IDLE_POOL_SIZE':'1','GOTRUE_JWT_ADMIN_ROLES':'service_role',
 'GOTRUE_JWT_AUD':'authenticated','GOTRUE_JWT_DEFAULT_GROUP_NAME':'authenticated','GOTRUE_JWT_EXP':'300',
 'GOTRUE_DISABLE_SIGNUP':'true','GOTRUE_CUSTOM_OAUTH_ENABLED':'false','GOTRUE_OAUTH_SERVER_ENABLED':'false',
 'GOTRUE_EXTERNAL_EMAIL_ENABLED':'false','GOTRUE_EXTERNAL_PHONE_ENABLED':'false',
 'GOTRUE_EXTERNAL_ANONYMOUS_USERS_ENABLED':'false','GOTRUE_MAILER_AUTOCONFIRM':'false',
 'GOTRUE_SMS_AUTOCONFIRM':'false','GOTRUE_MAILER_TEMPLATE_RELOADING_ENABLED':'false',
 'GOTRUE_MAILER_ALLOW_UNVERIFIED_EMAIL_SIGN_INS':'false','GOTRUE_MAILER_EMAIL_BACKGROUND_SENDING':'false',
 'GOTRUE_MAILER_EMAIL_VALIDATION_EXTENDED':'false','GOTRUE_METRICS_ENABLED':'false',
 'GOTRUE_TRACING_ENABLED':'false','GOTRUE_PROFILER_ENABLED':'false','GOTRUE_DB_CLEANUP_ENABLED':'false',
}
DYNAMIC={'GOTRUE_API_HOST','API_EXTERNAL_URL','GOTRUE_SITE_URL','GOTRUE_JWT_ISSUER','GOTRUE_DB_DATABASE_URL','GOTRUE_JWT_SECRET'}

def digest(env):
    return hashlib.sha256(json.dumps(env,sort_keys=True,separators=(',',':')).encode()).hexdigest()

def transition(base,expected_phase_seed_digest,peers):
    peers.validate()
    require(isinstance(base,dict) and set(base)==set(FIXED)|DYNAMIC and all(isinstance(v,str) for v in base.values()),'seed_keys')
    require(digest(base)==expected_phase_seed_digest,'seed_digest')
    require(all(base[k]==v for k,v in FIXED.items()),'seed_config')
    local='http://'+peers.auth+':9999'
    require(base['GOTRUE_API_HOST']==peers.auth and all(base[k]==local for k in ('API_EXTERNAL_URL','GOTRUE_SITE_URL','GOTRUE_JWT_ISSUER')),'seed_origin')
    db=re.fullmatch(r'postgres://supabase_auth_admin:([a-f0-9]{64})@'+re.escape(peers.client)+r':5432/postgres\?sslmode=disable',base['GOTRUE_DB_DATABASE_URL'])
    require(db is not None and re.fullmatch(r'[a-f0-9]{64}',base['GOTRUE_JWT_SECRET']) and db.group(1)!=base['GOTRUE_JWT_SECRET'],'seed_local_material')
    changes={
      'GOTRUE_DISABLE_SIGNUP':'false','GOTRUE_EXTERNAL_EMAIL_ENABLED':'true',
      'GOTRUE_SMTP_HOST':peers.mail,'GOTRUE_SMTP_PORT':'1025',
      'GOTRUE_SMTP_ADMIN_EMAIL':'hypou-qa-sender@example.com','GOTRUE_SMTP_SENDER_NAME':'Hypou QA',
      'GOTRUE_SMTP_LOGGING_ENABLED':'false',
      'GOTRUE_MAILER_OTP_LENGTH':'6','GOTRUE_MAILER_SUBJECTS_CONFIRMATION':'HYPOU QA signup {{ .Token }}',
      'GOTRUE_MAILER_SUBJECTS_RECOVERY':'HYPOU QA recovery {{ .Token }}',
      'GOTRUE_MAILER_NOTIFICATIONS_PASSWORD_CHANGED_ENABLED':'false',
    }
    return base|changes

def allowed_recipients(fixtures):
    require(len(fixtures)==2,'fixture_count')
    for f in fixtures:f.check()
    require(len({x.address for x in fixtures})==2,'fixture_distinct')
    return '^('+ '|'.join(re.escape(f.address) for f in fixtures)+')$'
