"""Launch a synthetic local-only stack in exactly one new netns with only lo; no exposed ports, external accounts or host mounts."""
import os,json,re,ipaddress,subprocess as sp,sys,time,secrets,tempfile,collections,hashlib,select,base64,hmac
from pathlib import Path
base=Path(__file__).resolve().parent
pg='supabase/postgres@sha256:b38355ed43f018c7860fb358c76e890692f2421895ab735f3b4538a318f22f16'
auth='supabase/gotrue@sha256:b782026e322b3a6926c36cf2037b3d68e2a821f76e0c3fc5548d9cef47f395dd'
rest='postgrest/postgrest@sha256:5098cf05ce4a0fbbccff855f8d3c05238187db1698267e5d8af0281e24533337'
mail='axllent/mailpit@sha256:13de4ffbd28f3089be6dff32afbc8210edb5a593d738fa877ae7272cc73aeb67'
storage='supabase/storage-api@sha256:7659147e35bbfd8391272395dc49e5a2d30b03c8a513c1dad114f5f2bace200e'
mark='hp-prvimg-'+secrets.token_hex(8)
env={'PATH':'/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin','LC_ALL':'C'}
owned=[]; stage='init'; receipt={'scope':'private-chat-audio-component-jvm','appleTransport':False,'fullSchema':False,'credentials':'synthetic-local-only','passed':False,'cleanup':False}
def call(cmd,*,data=None,timeout=40,check=True):
    r=sp.run(cmd,input=data,env=env,capture_output=True,timeout=timeout)
    if check and r.returncode:raise RuntimeError('step-failed')
    return r.stdout.decode().strip()
def dock(*args,**kw):return call(['docker','--host','unix:///var/run/docker.sock',*args],**kw)
def require(ok):
    if not ok:raise RuntimeError('fixture-condition')
def retry(f,n=40):
    for _ in range(n):
        try:
            if f():return
        except (RuntimeError,OSError):pass
        time.sleep(1)
    raise RuntimeError('not-ready')
def start(tag,image,net,e,opts,cmd):
    global stage
    stage=tag+'-create'
    fp=w/(tag+'.env'); fp.write_text(''.join(k+'='+v+'\n' for k,v in e.items()));fp.chmod(0o600)
    name=mark+'-'+tag
    # Reclaim resources even if docker creates a container but fails before reporting its ID.
    owned.append(name)
    cid=dock('create','--pull=never','--platform','linux/amd64','--label','hypou.qa='+mark,'--name',name,
       '--network',net,'--log-driver','none','--cap-drop','ALL','--security-opt','no-new-privileges',
       '--read-only','--ipc','private','--cgroupns','private','--init=false','--no-healthcheck','--pids-limit',('64' if tag in ('storage','storageapi') else '128'),'--memory',('2g' if tag=='pg' else '512m' if tag in ('storage','storageapi') else '384m'),'--env-file',str(fp),*opts,image,*cmd)
    fp.unlink();require(re.fullmatch('[a-f0-9]{64}',cid))
    stage=tag+'-inspect'
    d=json.loads(dock('inspect',cid))[0]
    require(d['HostConfig']['NetworkMode']==net and not d['HostConfig']['PortBindings'] and not d['HostConfig']['Binds'] and not d['HostConfig']['Privileged'])
    require(not d['Mounts'] or all(x['Type']=='tmpfs' for x in d['Mounts']))
    stage=tag+'-start'
    dock('start',cid);return cid
def namespace(pid):
    global stage
    stage='namespace-links'
    ns=['sudo','-n','nsenter','-t',str(pid),'-n','--']
    links=json.loads(call(ns+['ip','-j','link']))
    require([x['ifname'] for x in links]==['lo'] and 'UP' in links[0]['flags'])
    for family in ['-4','-6']:
        stage='namespace-routes-ip'+family[1:]
        routes=json.loads(call(ns+['ip','-j',family,'route','show','table','all']))
        for row in routes:
            require(row.get('dev')=='lo' and row.get('dst') not in ['default','0.0.0.0/0','::/0'])
    return ns
def sql(body):
    return dock('exec','-i',db,'psql','-XqAt','-v','ON_ERROR_STOP=1','-w','-h','/var/run/postgresql','-U','supabase_admin','-d','postgres',data=body.encode())
def getstatus(port,path):
    return call(ns+['env','-i','PATH=/usr/bin:/bin','curl','-q','--noproxy','*','--max-time','3','-s','-o','/dev/null','-w','%{http_code}','http://127.0.0.1:'+str(port)+path],timeout=5)
def migrate_storage(pid,mailid,authid,jwt,storage_image):
    """Only the official one-shot migration inside the DB-only isolated loopback namespace."""
    global stage
    stage='storage-stock-role-prerequisite'
    require(sql("""select count(*)=1 and bool_and(rolcanlogin and not rolinherit and not rolsuper and not rolreplication and not rolcreatedb and rolcreaterole and not rolbypassrls) from pg_roles where rolname='supabase_storage_admin';""")=='t')
    require(sql("""select count(*)=1 and coalesce(bool_and(r.rolname='authenticator' and not m.admin_option and m.set_option and not m.inherit_option),false) from pg_auth_members m join pg_roles r on r.oid=m.roleid where m.member=(select oid from pg_roles where rolname='supabase_storage_admin');""")=='t')
    require(sql("""select not pg_has_role('supabase_storage_admin','supabase_admin','MEMBER') and not pg_has_role('supabase_storage_admin','supabase_admin','USAGE') and not pg_has_role('supabase_storage_admin','postgres','MEMBER') and to_regclass('storage.objects') is null and to_regclass('storage.buckets') is null and to_regclass('storage.migrations') is null and to_regclass('public.items') is null and (select count(*) from auth.users)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.refresh_tokens)=0;""")=='t')
    # Role attributes/memberships must not change. Password-only change on ephemeral stock service role.
    def fingerprint():
        return sql("""select md5(coalesce((select jsonb_agg(to_jsonb(r)-'rolpassword' order by rolname)::text from pg_authid r),'[]') || coalesce((select jsonb_agg(to_jsonb(m) order by roleid,member,grantor)::text from pg_auth_members m),'[]'));""")
    def auth_history():
        return sql("select md5(coalesce(jsonb_agg(to_jsonb(m) order by version)::text, '[]')) from auth.schema_migrations m;")
    roles_before=fingerprint();auth_before=auth_history()
    require(all(re.fullmatch(r'[a-f0-9]{32}',d) for d in (roles_before,auth_before)))
    stage='storage-role-password'
    spw=secrets.token_hex(32)
    sql("ALTER ROLE supabase_storage_admin PASSWORD '"+spw+"';")
    require(sql("""select count(*)=1 and bool_and(coalesce(left(rolpassword,14)=('SCRAM-SHA-256'||chr(36)),false)) from pg_authid where rolname='supabase_storage_admin';""")=='t' and fingerprint()==roles_before)
    # Mailpit and Auth migrated successfully, but no account was created. Do not allow the
    # Storage migrator to reach either local service while the DB-only phase runs.
    stage='storage-db-only-phase'
    for cid in [authid,mailid]:
        d=json.loads(dock('inspect',cid))[0]
        require(d['Config']['Labels']['hypou.qa']==mark and d['State']['Running'])
        dock('stop','--time','8',cid,timeout=15)
        require(dock('inspect','-f','{{.State.Running}}',cid)=='false')
    def db_only():
        namespace(pid)
        lines=call(ns+['ss','-H','-lnt']).splitlines()
        require(len(lines)==1 and lines[0].split()[3]=='127.0.0.1:5432')
        require(not call(ns+['ss','-H','-lnu']))
        require(sql("select current_setting('listen_addresses')='127.0.0.1' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_net|pg_cron');")=='t')
    db_only()
    require(sql("""select count(*)=6 and bool_and(error is null) and count(*) filter(where type='host' and database=array['postgres'] and user_name=array['supabase_storage_admin'] and address='127.0.0.1' and netmask='255.255.255.255' and auth_method='scram-sha-256')=1 from pg_hba_file_rules;""")=='t')
    # Exact official J43B1B local fixture config. HS256 keys exist only inside this inert
    # migrator. They are neither real credentials nor used to make HTTP requests.
    def fixture_key(role):
        def enc(b):return base64.urlsafe_b64encode(b).rstrip(b'=').decode()
        now=int(time.time());h=enc(json.dumps({'alg':'HS256','typ':'JWT'},separators=(',',':')).encode())
        p=enc(json.dumps({'role':role,'aud':'authenticated','iss':'http://127.0.0.1:9999','iat':now,'exp':now+900},separators=(',',':')).encode())
        return h+'.'+p+'.'+enc(hmac.new(jwt.encode(),(h+'.'+p).encode(),hashlib.sha256).digest())
    se=dict(DATABASE_URL='postgres://supabase_storage_admin:'+spw+'@127.0.0.1:5432/postgres?sslmode=disable',
      AUTH_JWT_SECRET=jwt,ANON_KEY=fixture_key('anon'),SERVICE_KEY=fixture_key('service_role'),
      DB_INSTALL_ROLES='false',DB_MIGRATIONS_FREEZE_AT='',DB_ALLOW_MIGRATION_REFRESH='false',VECTOR_STORE_MIGRATIONS_ENABLED='false',VECTOR_ENABLED='false',
      MULTI_TENANT='false',TENANT_ID='stub',STORAGE_BACKEND='file',STORAGE_FILE_BACKEND_PATH='/mnt',STORAGE_S3_REGION='local',STORAGE_S3_BUCKET='stub',
      FILE_SIZE_LIMIT='1048576',UPLOAD_FILE_SIZE_LIMIT='1048576',UPLOAD_FILE_SIZE_LIMIT_STANDARD='1048576',
      WEBHOOKS_ENABLED='false',PG_QUEUE_ENABLE='false',PG_QUEUE_WORKERS_ENABLE='false',QUEUE_ADAPTER='pgboss',S3_PROTOCOL_ENABLED='false',IMAGE_TRANSFORMATION_ENABLED='false',STORAGE_LIFECYCLE_PAUSED='true',
      TRACING_ENABLED='false',OTEL_METRICS_ENABLED='false',PROMETHEUS_METRICS_ENABLED='false',PROFILING_AUTOMATIC_ENABLED='false',EXPOSE_DOCS='false',WORKERS_NUM='1')
    image_env=dict(v.split('=',1) for v in storage_image['Config']['Env']);require(not image_env.keys()&se.keys())
    sid=start('storage',storage,'container:'+db,se,
     ['--user','1000:1000','--workdir','/app','--tmpfs','/tmp:rw,noexec,nosuid,nodev,size=32m,uid=1000,gid=1000,mode=0700','--tmpfs','/mnt:rw,noexec,nosuid,nodev,size=32m,uid=1000,gid=1000,mode=0700','--entrypoint','/bin/sleep'],['600'])
    stage='storage-migrator-exact-config'
    d=json.loads(dock('inspect',sid))[0];h=d['HostConfig'];c=d['Config']
    require(d['Image']==storage_image['Id'] and d['Name']=='/'+mark+'-storage' and c['Labels']['hypou.qa']==mark and c['WorkingDir']=='/app' and c['User']=='1000:1000' and c['Entrypoint']==['/bin/sleep'] and c['Cmd']==['600'])
    require(h['ReadonlyRootfs'] and h['CapDrop']==['ALL'] and not h.get('CapAdd') and h['SecurityOpt'] in (['no-new-privileges'],['no-new-privileges=true']) and not h.get('Privileged') and not h.get('Devices') and not h.get('DeviceRequests') and not h.get('VolumesFrom') and not h.get('PortBindings') and not h.get('PublishAllPorts') and not h.get('ExtraHosts') and not h.get('Binds'))
    require(h['Memory']==536870912 and h['PidsLimit']==64 and h['NetworkMode']=='container:'+db and h['IpcMode']=='private' and h['CgroupnsMode']=='private' and not h.get('PidMode') and h.get('Init') is False and h['LogConfig']['Type']=='none' and c['Healthcheck']['Test']==['NONE'])
    require(set(h['Tmpfs'])=={'/tmp','/mnt'} and all(set(v.split(','))=={'rw','noexec','nosuid','nodev','size=32m','uid=1000','gid=1000','mode=0700'} for v in h['Tmpfs'].values()))
    pairs=[v.split('=',1) for v in c['Env']];require(len(dict(pairs))==len(pairs) and dict(pairs)==image_env|se)
    spid=int(d['State']['Pid']);require(spid>1 and call(['sudo','-n','readlink','/proc/'+str(spid)+'/ns/net'])==call(['sudo','-n','readlink','/proc/'+str(pid)+'/ns/net']))
    db_only()
    # On a DB-only lo namespace, externally routable addresses/DNS are unreachable; the sole
    # TCP listener belongs to the database. Recheck after migration.
    stage='storage-migrator-83-official-blobs'
    manifest=(base/'storage-tenant-gitblobs.tsv').read_bytes()
    require(hashlib.sha256(manifest).hexdigest()=='720b83a7924924f035f212876090eca6df4ed8a2a975c30cb99892eb12f83f84')
    entries=manifest.decode().splitlines();require(len(entries)==83 and len({e.split(' ',1)[1] for e in entries})==83 and all(re.fullmatch(r'[a-f0-9]{40} [0-9]+-[a-zA-Z0-9_.-]+\.sql',e) for e in entries))
    proof="""set -eu
test "$(pwd)" = /app
test -x /usr/local/bin/node
test -f /app/dist/scripts/migrate-call.js && test -r /app/dist/scripts/migrate-call.js
test ! -e /app/.env && test ! -L /app/.env
set -- /app/migrations/tenant/*.sql
test "$#" = 83
n=0
while read -r expected name; do
 f="/app/migrations/tenant/$name"
 test -f "$f" && test -r "$f" && test ! -L "$f"
 size=$(wc -c < "$f" | tr -d " ")
 actual=$({ printf 'blob %s\\000' "$size"; cat "$f"; } | sha1sum)
 test "${actual%% *}" = "$expected"
 n=$((n+1))
done
test "$n" = 83
test -f /app/migrations/tenant/0082-inline-path-helper-functions.sql
test -f /app/migrations/tenant/0083-restore-storage-rls.sql
test "$(stat -c '%a:%u:%g' /mnt)" = 700:1000:1000
test -z "$(ls -A /mnt)"
"""
    dock('exec','-i','--workdir','/app',sid,'/bin/sh','-ec',proof,data=manifest,timeout=30)
    stage='storage-official-one-shot-migrate'
    dock('exec','--workdir','/app',sid,'/usr/local/bin/node','/app/dist/scripts/migrate-call.js',timeout=120)
    stage='storage-official-catalog-history'
    require(sql("""select count(*)=84 and count(distinct id)=84 and min(id)=0 and max(id)=83 and count(*) filter(where id=0 and name='create-migrations-table')=1 and count(*) filter(where id=82 and name='inline-path-helper-functions')=1 and count(*) filter(where id=83 and name='restore-storage-rls')=1 and count(distinct name)=84 and coalesce(bool_and(hash ~ '^[0-9a-f]{40}$'),false) from storage.migrations;""")=='t')
    require(sql("""select (select count(*) from storage.buckets)=0 and (select count(*) from storage.objects)=0 and (select count(*) from auth.users)=0 and (select count(*) from auth.identities)=0 and (select count(*) from auth.sessions)=0 and (select count(*) from auth.refresh_tokens)=0 and to_regclass('public.items') is null;""")=='t')
    require(fingerprint()==roles_before and auth_history()==auth_before)
    require(dock('exec',sid,'/bin/sh','-ec','test "$(stat -c "%a:%u:%g" /mnt)" = 700:1000:1000 && test -z "$(ls -A /mnt)"')=='')
    db_only()
    stage='storage-migrator-remove'
    require(dock('inspect','-f','{{index .Config.Labels "hypou.qa"}}',sid)==mark)
    dock('rm','-fv',sid);require(not dock('ps','-aq','--filter','name=^/'+mark+'-storage$'))
    db_only()
    # Restore the original proven HBA exactly; the Storage role may not connect from TCP again.
    stage='storage-remove-temporary-hba'
    previous_hba=sql("select pg_conf_load_time()::text;")
    restore_hba="""set -eu; umask 077
printf '%s\\n' 'local all supabase_admin,postgres scram-sha-256' 'local all all reject' 'host postgres supabase_auth_admin,authenticator 127.0.0.1/32 scram-sha-256' 'host all all 0.0.0.0/0 reject' 'host all all ::/0 reject' > /tmp/local.hba.next
mv /tmp/local.hba.next /tmp/local.hba"""
    dock('exec',db,'/bin/sh','-ec',restore_hba)
    require(sql("select pg_reload_conf();")=='t')
    retry(lambda:sql("select pg_conf_load_time()::text;")!=previous_hba,10)
    require(sql("""select count(*)=5 and bool_and(error is null) and not bool_or('supabase_storage_admin'=any(user_name)) from pg_hba_file_rules;""")=='t')
    stage='storage-restart-auth-mail'
    dock('start',mailid);retry(lambda:getstatus(8025,'/api/v1/messages')=='200')
    dock('start',authid);retry(lambda:getstatus(9999,'/health')=='200',70)
    require(auth_history()==auth_before and fingerprint()==roles_before)
    namespace(pid)
    receipt.update(storageOfficialMigration=True,storageMigrationHistoryEntries=84,storageOfficialTenantFiles=83,storageMigratorRemoved=True,storageApiStarted=False)
    return se

def api_roles():
    return sql("""select md5(coalesce((select jsonb_agg(to_jsonb(r)-'rolpassword' order by rolname)::text from pg_authid r),'[]') || coalesce((select jsonb_agg(to_jsonb(m) order by roleid,member,grantor)::text from pg_auth_members m),'[]'));""")
def api_history():
    return sql("select md5(coalesce(jsonb_agg(to_jsonb(m) order by m.id)::text, '[]')) from storage.migrations AS m;")
def api_hba_lines(enabled):
    lines=['local all supabase_admin,postgres scram-sha-256','local all all reject','host postgres supabase_auth_admin,authenticator 127.0.0.1/32 scram-sha-256']
    if enabled:lines.append('host postgres supabase_storage_admin 127.0.0.1/32 scram-sha-256')
    lines.extend(['host all all 0.0.0.0/0 reject','host all all ::/0 reject'])
    return lines
def api_hba_file_exact(enabled):
    # Read exact approved fixture bytes without logging them or any configuration/environment.
    r=sp.run(['docker','--host','unix:///var/run/docker.sock','exec',db,'/bin/cat','/tmp/local.hba'],env=env,capture_output=True,timeout=10)
    return r.returncode==0 and r.stdout==('\n'.join(api_hba_lines(enabled))+'\n').encode('ascii')
def api_hba_catalog_exact(enabled):
    # Same row-by-row parsed source-hba contract as the previously proven official migrator.
    local="type='local' and database=array['all'] and address is null and netmask is null"
    host="type='host' and address='127.0.0.1' and netmask='255.255.255.255' and database=array['postgres'] and auth_method='scram-sha-256'"
    conditions=[
      local+" and user_name=array['supabase_admin','postgres'] and auth_method='scram-sha-256'",
      local+" and user_name=array['all'] and auth_method='reject'",
      host+" and user_name=array['supabase_auth_admin','authenticator']"
    ]
    if enabled:conditions.append(host+" and user_name=array['supabase_storage_admin']")
    conditions.extend([
      "type='host' and database=array['all'] and user_name=array['all'] and address='0.0.0.0' and netmask='0.0.0.0' and auth_method='reject'",
      "type='host' and database=array['all'] and user_name=array['all'] and address='::' and netmask='::' and auth_method='reject'"
    ])
    q="select count(*)="+str(len(conditions))+" and bool_and(error is null and file_name='/tmp/local.hba' and line_number=rule_number and coalesce(cardinality(options),0)=0)"
    q+="".join(" and count(*) filter(where rule_number="+str(i)+" and "+condition+")=1" for i,condition in enumerate(conditions,1))
    return sql(q+" from pg_hba_file_rules;")=='t'
def api_hba(enabled):
    # Diagnostic refinement ONLY. Exact same fixed approved local stock rule, write, reload,
    # timeout, and original final predicate; more precise stage and exact read-only guards.
    global stage
    prefix='storage-api-hba-open' if enabled else 'storage-api-hba-close'
    stage=prefix+'-before-file'
    require(api_hba_file_exact(not enabled))
    stage=prefix+'-before-catalog'
    require(api_hba_catalog_exact(not enabled))
    stage=prefix+'-before-load-clock'
    previous=sql("select pg_conf_load_time()::text;")
    require(bool(previous))
    lines=api_hba_lines(enabled)
    cmd="set -eu; umask 077; printf '%s\\n' "+" ".join("'"+v+"'" for v in lines)+" > /tmp/local.hba.next; mv /tmp/local.hba.next /tmp/local.hba"
    stage=prefix+'-write'
    dock('exec',db,'/bin/sh','-ec',cmd)
    stage=prefix+'-written-file'
    require(api_hba_file_exact(enabled))
    stage=prefix+'-written-catalog'
    require(api_hba_catalog_exact(enabled))
    stage=prefix+'-reload-call'
    require(sql("select pg_reload_conf();")=='t')
    stage=prefix+'-reload-observed'
    retry(lambda:sql("select pg_conf_load_time()::text;")!=previous,10)
    stage=prefix+'-post-reload-original-check'
    require(sql("select count(*)="+str(len(lines))+" and bool_and(error is null) and count(*) filter(where 'supabase_storage_admin'=any(user_name))="+str(int(enabled))+" from pg_hba_file_rules;")=='t')
    stage=prefix+'-post-reload-exact-catalog'
    require(api_hba_file_exact(enabled) and api_hba_catalog_exact(enabled))
def api_sockets(pid,enabled):
    namespace(pid)
    expected={'127.0.0.1:'+str(p) for p in (5432,9999,3000,8025,1025)}
    if enabled:expected.add('127.0.0.1:5000')
    observed=[r.split()[3] for r in call(ns+['ss','-H','-lnt']).splitlines()]
    require(len(observed)==len(expected) and set(observed)==expected)
    require(not call(ns+['ss','-H','-lnu']))
    require(sql("select current_setting('listen_addresses')='127.0.0.1' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_net|pg_cron');")=='t')
def storage_api_start(pid,se,storage_image):
    global stage
    stage='storage-api-role-fingerprint'
    roles=api_roles();require(re.fullmatch(r'[a-f0-9]{32}',roles))
    stage='storage-api-history-fingerprint'
    history=api_history();require(re.fullmatch(r'[a-f0-9]{32}',history))
    api_hba(True)
    # Prior official J43B2 runtime flags; same local-only keys, not actor credentials.
    e=se|dict(SERVER_HOST='127.0.0.1',SERVER_PORT='5000',AUTH_JWT_ALGORITHM='HS256',DATABASE_MAX_CONNECTIONS='2',
      TUS_LOCK_TYPE='postgres',ICEBERG_ENABLED='false',STORAGE_VERSIONING_ENABLED='false',CDN_ACTIVE_PURGE_ENABLED='false',LOGFLARE_ENABLED='false')
    stage='storage-api-official-start'
    sid=start('storageapi',storage,'container:'+db,e,
      ['--user','1000:1000','--workdir','/app','--tmpfs','/tmp:rw,noexec,nosuid,nodev,size=32m,uid=1000,gid=1000,mode=0700','--tmpfs','/mnt:rw,noexec,nosuid,nodev,size=32m,uid=1000,gid=1000,mode=0700','--entrypoint','/usr/local/bin/node'],['/app/dist/start/server.js'])
    receipt.update(storageApiStarted=True,storageApiRemoved=False)
    d=json.loads(dock('inspect',sid))[0];h=d['HostConfig'];c=d['Config']
    require(d['Image']==storage_image['Id'] and d['Name']=='/'+mark+'-storageapi' and c['Labels']['hypou.qa']==mark and c['WorkingDir']=='/app' and c['User']=='1000:1000' and c['Entrypoint']==['/usr/local/bin/node'] and c['Cmd']==['/app/dist/start/server.js'])
    require(h['ReadonlyRootfs'] and h['CapDrop']==['ALL'] and not h.get('CapAdd') and h['SecurityOpt'] in (['no-new-privileges'],['no-new-privileges=true']) and not h.get('Privileged') and not h.get('Devices') and not h.get('DeviceRequests') and not h.get('VolumesFrom') and not h.get('PortBindings') and not h.get('PublishAllPorts') and not h.get('ExtraHosts') and not h.get('Binds'))
    require(h['Memory']==536870912 and h['PidsLimit']==64 and h['NetworkMode']=='container:'+db and h['IpcMode']=='private' and h['CgroupnsMode']=='private' and not h.get('PidMode') and h.get('Init') is False and h['LogConfig']['Type']=='none' and c['Healthcheck']['Test']==['NONE'])
    require(set(h['Tmpfs'])=={'/tmp','/mnt'} and all(set(v.split(','))=={'rw','noexec','nosuid','nodev','size=32m','uid=1000','gid=1000','mode=0700'} for v in h['Tmpfs'].values()))
    pairs=[v.split('=',1) for v in c['Env']];image_env=dict(v.split('=',1) for v in storage_image['Config']['Env']);require(len(dict(pairs))==len(pairs) and dict(pairs)==image_env|e)
    # Pinned official J43B2 health contract: public /status readiness, then the
    # existing synthetic internal service JWT exclusively for authenticated /health.
    # Do not route it through the actor, argv, env, logs or any object operations.
    stage='storage-api-process-status-wait'
    status_cmd="""import http.client
c=http.client.HTTPConnection('127.0.0.1',5000,timeout=3)
try:
 c.request('GET','/status',headers={'Connection':'close'})
 r=c.getresponse();assert r.status==200 and r.read(1)==b''
finally:c.close()
"""
    for _ in range(45):
        if dock('inspect','-f','{{.State.Running}}',sid)!='true':
            stage='storage-api-process-exited-before-status';require(False)
        try:
            call(ns+['env','-i','PATH=/usr/bin:/bin','python3','-c',status_cmd],timeout=5)
            break
        except (RuntimeError,OSError):
            time.sleep(1)
    else:require(False)
    receipt.update(storageApiStatusReady=True)
    stage='storage-api-health-isolation-preflight'
    d=json.loads(dock('inspect',sid))[0];spid=int(d['State']['Pid'])
    require(spid>1 and call(['sudo','-n','readlink','/proc/'+str(spid)+'/ns/net'])==call(['sudo','-n','readlink','/proc/'+str(pid)+'/ns/net']))
    api_sockets(pid,True)
    stage='storage-api-health-key-validate'
    t=se['SERVICE_KEY'];secret=se['AUTH_JWT_SECRET']
    require(re.fullmatch(r'[a-f0-9]{64}',secret) and len(t)<=4096 and re.fullmatch(r'[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+',t))
    h,p,sig=t.split('.')
    def dec(v):return base64.urlsafe_b64decode(v+'='*((4-len(v)%4)%4))
    payload=json.loads(dec(p))
    require(json.loads(dec(h))=={'alg':'HS256','typ':'JWT'} and payload['role']=='service_role' and payload['aud']=='authenticated' and payload['exp']>int(time.time()))
    require(hmac.compare_digest(dec(sig),hmac.new(secret.encode(),(h+'.'+p).encode(),hashlib.sha256).digest()))
    stage='storage-api-authenticated-health-json'
    health_cmd="""import http.client,json,re,sys
t=sys.stdin.read(4097).strip()
assert len(t)<=4096 and re.fullmatch(r'[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+',t)
c=http.client.HTTPConnection('127.0.0.1',5000,timeout=3)
try:
 c.request('GET','/health',headers={'Authorization':'Bearer '+t,'Accept':'application/json','Connection':'close'})
 r=c.getresponse()
 assert r.status==200
 data=r.read(4097)
 assert len(data)<=4096
 j=json.loads(data)
 assert isinstance(j,dict) and j=={'healthy':True} and j['healthy'] is True
finally:c.close()
"""
    call(ns+['env','-i','PATH=/usr/bin:/bin','python3','-c',health_cmd],data=t.encode('ascii'),timeout=6)
    receipt.update(storageApiAuthenticatedHealth=True)
    stage='storage-api-isolation-history'
    d=json.loads(dock('inspect',sid))[0];spid=int(d['State']['Pid'])
    require(spid>1 and call(['sudo','-n','readlink','/proc/'+str(spid)+'/ns/net'])==call(['sudo','-n','readlink','/proc/'+str(pid)+'/ns/net']))
    api_sockets(pid,True)
    require(api_roles()==roles and api_history()==history and sql("select count(*)=84 from storage.migrations;")=='t')
    require(sql("select (select count(*) from storage.objects)=0 and (select count(*) from storage.buckets)=1 and (select count(*) from public.background_jobs)=0 and not exists(select from auth.users);")=='t')
    return sid,roles,history
def storage_api_remove(pid,sid,roles,history):
    global stage
    stage='storage-api-final-history'
    api_sockets(pid,True)
    require(api_roles()==roles and api_history()==history)
    stage='storage-api-remove'
    require(dock('inspect','-f','{{index .Config.Labels "hypou.qa"}}',sid)==mark)
    dock('rm','-fv',sid);require(not dock('ps','-aq','--filter','name=^/'+mark+'-storageapi$'))
    api_hba(False);api_sockets(pid,False)
    require(api_roles()==roles and api_history()==history)
    receipt.update(storageApiStarted=True,storageApiRemoved=True,storageHistoryUnchanged=True)

def run():
    global stage,w,db,ns
    java,lib=sys.argv[1:]
    for image in [pg,auth,rest,mail,storage]:
        stage='pull-'+image.split('/')[1].split('@')[0];dock('pull','--platform','linux/amd64',image,timeout=150)
        info=json.loads(dock('image','inspect',image))[0]
        require(image in info['RepoDigests'] and (info['Os'],info['Architecture'])==('linux','amd64'))
        if image==storage:
            storage_image=info;c=info['Config']
            require(info['Id']=='sha256:723d961bce7d84a6383fa8c597bce246159e3c6af790007997887de15dc7c7b6' and not c.get('User') and c['Entrypoint']==['docker-entrypoint.sh'] and c['Cmd']==['node','dist/start/server.js'] and not c.get('Volumes') and c['WorkingDir']=='/app')
            pairs=[x.split('=',1) for x in c['Env']];require(len(dict(pairs))==len(pairs) and set(dict(pairs))=={'PATH','NODE_VERSION','VERSION'})
    stage='database'
    pw,authpw,restpw,jwt=[secrets.token_hex(32) for _ in range(4)]
    wrapper="""set -eu; umask 077
printf '%s\\n' 'local all supabase_admin,postgres scram-sha-256' 'local all all reject' 'host postgres supabase_auth_admin,authenticator 127.0.0.1/32 scram-sha-256' 'host postgres supabase_storage_admin 127.0.0.1/32 scram-sha-256' 'host all all 0.0.0.0/0 reject' 'host all all ::/0 reject' > /tmp/local.hba
head -c 32 /dev/urandom | od -An -tx1 | tr -d ' \\n' >/tmp/vaultkey
test "$(wc -c </tmp/vaultkey)" = 64
printf '#!/bin/sh\\nexec cat /tmp/vaultkey\\n' >/tmp/getkey; chmod 700 /tmp/getkey
exec docker-entrypoint.sh postgres -c config_file=/etc/postgresql/postgresql.conf -c listen_addresses=127.0.0.1 -c hba_file=/tmp/local.hba -c password_encryption=scram-sha-256 -c port=5432 -c unix_socket_directories=/var/run/postgresql -c shared_preload_libraries=pg_stat_statements,pgaudit,plpgsql,plpgsql_check,pgsodium,auto_explain,pg_tle,plan_filter,supabase_vault -c cron.launch_active_jobs=off -c archive_mode=off -c pgsodium.getkey_script=/tmp/getkey -c vault.getkey_script=/tmp/getkey -c log_min_error_statement=panic"""
    db=start('pg',pg,'none',dict(POSTGRES_USER='supabase_admin',POSTGRES_PASSWORD=pw,PGPASSWORD=pw,POSTGRES_DB='postgres',POSTGRES_HOST='/var/run/postgresql'),
      ['--user','100:101','--dns','127.0.0.1','--tmpfs','/var/lib/postgresql/data:rw,noexec,nosuid,nodev,size=1024m,uid=100,gid=101,mode=0700','--tmpfs','/var/run/postgresql:rw,noexec,nosuid,nodev,size=16m,uid=100,gid=101,mode=0770','--tmpfs','/tmp:rw,exec,nosuid,nodev,size=32m,uid=100,gid=101,mode=0700','--entrypoint','/bin/sh'],['-ec',wrapper])
    stage='database-pid'
    pid=int(dock('inspect','-f','{{.State.Pid}}',db));require(pid>1)
    ns=namespace(pid); net='container:'+db
    stage='database-namespace-identity'
    nsid=call(['sudo','-n','readlink','/proc/'+str(pid)+'/ns/net']);require(nsid!=os.readlink('/proc/self/ns/net'))
    stage='database-ready'
    deadline=time.monotonic()+120
    while time.monotonic()<deadline:
        if dock('inspect','-f','{{.State.Running}}',db)!='true':
            stage='database-entrypoint-exited';raise RuntimeError('not-running')
        observed=dock('exec',db,'/bin/sh','-c','f=/var/lib/postgresql/data/postmaster.pid; if [ -r "$f" ] && IFS= read -r p < "$f"; then if [ "$p" = 1 ]; then printf final; else printf waiting; fi; else printf waiting; fi',timeout=5)
        require(observed in ('final','waiting'))
        if observed=='final':
            stage='database-socket-ready'
            probe=sp.run(['docker','--host','unix:///var/run/docker.sock','exec',db,'pg_isready','-t','2','-q','-h','/var/run/postgresql','-U','supabase_admin','-d','postgres'],env=env,capture_output=True,timeout=5)
            if probe.returncode==0:break
        time.sleep(1)
    else:raise RuntimeError('not-ready')
    stage='database-config'
    require(sql("select current_setting('server_version_num')='170012' and current_setting('listen_addresses')='127.0.0.1' and current_setting('port')='5432' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off';")=='t')
    stage='database-role-passwords'
    for role,p in [('supabase_auth_admin',authpw),('authenticator',restpw)]:
        # Ephemeral secret via stdin, no SQL text in process arguments or diagnostic output.
        sql("ALTER ROLE "+role+" PASSWORD '"+p+"';")
    stage='mail-and-auth'
    mailid=start('mail',mail,net,dict(MP_DATABASE='/tmp/mailpit.db',MP_UI_BIND_ADDR='127.0.0.1:8025',MP_SMTP_BIND_ADDR='127.0.0.1:1025',MP_DISABLE_VERSION_CHECK='true',MP_SMTP_DISABLE_RDNS='true',MP_SMTP_ALLOWED_RECIPIENTS=r'^(hypou-qa-a@example\.com|hypou-qa-b@example\.com)$',MP_SMTP_RELAY_ALL='false',MP_MAX_MESSAGES='8',MP_QUIET='true'),['--tmpfs','/tmp:rw,noexec,nosuid,nodev,size=32m,mode=1777','--entrypoint','/mailpit'],[])
    retry(lambda:getstatus(8025,'/api/v1/messages')=='200')
    e=dict(GOTRUE_API_HOST='127.0.0.1',GOTRUE_API_PORT='9999',API_EXTERNAL_URL='http://127.0.0.1:9999',GOTRUE_SITE_URL='http://127.0.0.1:9999',
           GOTRUE_DB_DRIVER='postgres',GOTRUE_DB_DATABASE_URL='postgres://supabase_auth_admin:'+authpw+'@127.0.0.1:5432/postgres?sslmode=disable',GOTRUE_JWT_SECRET=jwt,GOTRUE_JWT_AUD='authenticated',GOTRUE_JWT_DEFAULT_GROUP_NAME='authenticated',GOTRUE_JWT_EXP='600',GOTRUE_DISABLE_SIGNUP='false',GOTRUE_EXTERNAL_EMAIL_ENABLED='true',GOTRUE_EXTERNAL_PHONE_ENABLED='false',GOTRUE_EXTERNAL_ANONYMOUS_USERS_ENABLED='false',GOTRUE_MAILER_AUTOCONFIRM='false',GOTRUE_SMTP_HOST='127.0.0.1',GOTRUE_SMTP_PORT='1025',GOTRUE_SMTP_ADMIN_EMAIL='qa@example.com',GOTRUE_SMTP_SENDER_NAME='Hypou QA',GOTRUE_MAILER_OTP_LENGTH='6',GOTRUE_MAILER_SUBJECTS_CONFIRMATION='HYPOU QA signup {{ .Token }}',GOTRUE_SMTP_LOGGING_ENABLED='false')
    authid=start('auth',auth,net,e,['--tmpfs','/tmp:rw,noexec,nosuid,nodev,size=16m,mode=1777','--entrypoint','/bin/sh'],['-ec','/usr/local/bin/auth migrate && exec /usr/local/bin/auth serve'])
    retry(lambda:getstatus(9999,'/health')=='200',70)
    storage_env=migrate_storage(pid,mailid,authid,jwt,storage_image)
    stage='owner-profile-DDL-and-stock-grants'
    require(sql("select to_regclass('public.profiles') is null and to_regclass('public.user_categories') is null and not exists(select from auth.users);")=='t')
    body=(base/'profile-component.sql').read_bytes()
    require(hashlib.sha256(body).hexdigest()==json.loads((base/'profile-provenance.json').read_bytes())['sha256'])
    sql('BEGIN; SET LOCAL ROLE postgres; SET LOCAL search_path=public,pg_catalog;\n'+body.decode()+'\nCOMMIT;')
    for tbl,privs in [('profiles',['SELECT','INSERT','UPDATE']),('user_categories',['SELECT','INSERT','DELETE'])]:
        for privilege in privs:
            require(sql("select has_table_privilege('authenticated','public."+tbl+"','"+privilege+"');")=='t')
    require(sql("""select (select not rolbypassrls and not rolsuper from pg_roles where rolname='authenticated')
      and (select not rolbypassrls and not rolsuper from pg_roles where rolname='authenticator')
      and pg_has_role('authenticator','authenticated','MEMBER')
      and (select count(*)=2 and bool_and(relrowsecurity and relowner='postgres'::regrole) from pg_class where oid in ('public.profiles'::regclass,'public.user_categories'::regclass))
      and has_function_privilege('authenticated','public.replace_user_categories(uuid,text[])','EXECUTE');""")=='t')
    stage='proposal-projection-DDL'
    require(sql("select to_regclass('public.items') is null and to_regclass('public.matches') is null and to_regclass('public.match_items') is null and to_regclass('private.proposal_submission_receipts') is null;")=='t')
    body=(base/'proposal-component.sql').read_bytes()
    require(hashlib.sha256(body).hexdigest()==json.loads((base/'proposal-provenance.json').read_bytes())['sha256'])
    sql('BEGIN; SET LOCAL ROLE postgres; SET LOCAL search_path=public,pg_catalog;\n'+body.decode()+'\nCOMMIT;')
    stage='proposal-catalog-contract'
    require(sql("""select
       (select count(*)=6 and bool_and(relrowsecurity and relowner='postgres'::regrole) from pg_class where oid in ('public.items'::regclass,'public.matches'::regclass,'public.match_items'::regclass,'public.blocked_users'::regclass,'public.user_suspensions'::regclass,'private.proposal_submission_receipts'::regclass))
       and has_table_privilege('authenticated','public.items','SELECT')
       and has_table_privilege('authenticated','public.matches','SELECT')
       and has_table_privilege('authenticated','public.match_items','SELECT')
       and not has_table_privilege('authenticated','public.matches','INSERT')
       and not has_table_privilege('authenticated','public.matches','UPDATE')
       and not has_table_privilege('authenticated','public.matches','DELETE')
       and not has_table_privilege('authenticated','public.match_items','INSERT')
       and not has_table_privilege('authenticated','private.proposal_submission_receipts','SELECT')
       and has_function_privilege('authenticated','public.create_proposal_with_receipt(uuid,uuid[],uuid,integer,integer[])','EXECUTE')
       and has_function_privilege('authenticated','public.get_proposal_submission_receipt(uuid)','EXECUTE')
       and (select count(*)=0 from public.items)
       and (select count(*)=0 from public.matches)
       and (select count(*)=0 from public.match_items)
       and (select count(*)=0 from private.proposal_submission_receipts);""")=='t')
    stage='trade-projection-DDL'
    require(sql("select to_regclass('public.trade_item_reservations') is null and to_regclass('public.user_roles') is null and to_regtype('public.app_role') is null and not exists(select from public.matches) and not exists(select from public.items);")=='t')
    body=(base/'trade-component.sql').read_bytes()
    require(hashlib.sha256(body).hexdigest()==json.loads((base/'trade-provenance.json').read_bytes())['sha256'])
    sql('BEGIN; SET LOCAL ROLE postgres; SET LOCAL search_path=public,pg_catalog;\n'+body.decode()+'\nCOMMIT;')
    stage='trade-catalog-contract'
    require(sql("""select
      (select count(*)=2 and bool_and(relrowsecurity and relowner='postgres'::regrole) from pg_class where oid in ('public.trade_item_reservations'::regclass,'public.user_roles'::regclass))
      and (select count(*)=3 and bool_and(tgenabled='O') from pg_trigger where tgrelid='public.matches'::regclass and tgname in ('trg_matches_auto_complete','trg_matches_update_guard','zz_reserve_trade_items'))
      and (select count(*)=2 from pg_attribute where attrelid='public.matches'::regclass and attname in ('confirmed_by_a','confirmed_by_b') and atttypid='boolean'::regtype and not attisdropped)
      and has_table_privilege('authenticated','public.trade_item_reservations','SELECT')
      and not has_table_privilege('authenticated','public.trade_item_reservations','INSERT')
      and not has_table_privilege('authenticated','public.trade_item_reservations','UPDATE')
      and not has_table_privilege('authenticated','public.trade_item_reservations','DELETE')
      and not has_table_privilege('authenticated','public.match_items','INSERT')
      and not has_table_privilege('authenticated','public.match_items','UPDATE')
      and not has_table_privilege('authenticated','public.match_items','DELETE')
      and not has_table_privilege('authenticated','public.matches','INSERT')
      and not has_table_privilege('authenticated','public.matches','UPDATE')
      and not has_table_privilege('authenticated','public.matches','DELETE')
      and not has_table_privilege('authenticated','public.user_roles','INSERT')
      and not has_table_privilege('authenticated','public.user_roles','UPDATE')
      and not has_table_privilege('authenticated','public.user_roles','DELETE')
      and has_function_privilege('authenticated','public.accept_match(uuid)','EXECUTE')
      and has_function_privilege('authenticated','public.confirm_trade_delivery(uuid)','EXECUTE')
      and not exists(select from public.trade_item_reservations)
      and not exists(select from public.user_roles);""")=='t')
    stage='text-storage-stock-prerequisite'
    # The exact shared text/audio RPC keeps its media lookup intact. No fabricated storage schema.
    require(sql("""select to_regclass('storage.objects') is not null and
      (select count(*)=3 from pg_attribute where attrelid=to_regclass('storage.objects') and not attisdropped and
      (attname in ('bucket_id','name') and atttypid='text'::regtype or attname='metadata' and atttypid='jsonb'::regtype));""")=='t')
    stage='chat-text-projection-DDL'
    require(sql("select to_regclass('public.conversations') is null and to_regclass('public.messages') is null and not exists(select from public.matches) and not exists(select from auth.users);")=='t')
    body=(base/'chat-component.sql').read_bytes()
    require(hashlib.sha256(body).hexdigest()==json.loads((base/'chat-provenance.json').read_bytes())['sha256'])
    sql('BEGIN; SET LOCAL ROLE postgres; SET LOCAL search_path=public,pg_catalog;\n'+body.decode()+'\nCOMMIT;')
    stage='chat-text-catalog-contract'
    require(sql("""select
      (select count(*)=2 and bool_and(relrowsecurity and relowner='postgres'::regrole) from pg_class where oid in ('public.conversations'::regclass,'public.messages'::regclass))
      and (select count(*)=1 and bool_and(tgenabled='O') from pg_trigger where tgrelid='public.matches'::regclass and tgname='trg_create_conversation_on_accept')
      and has_table_privilege('authenticated','public.conversations','SELECT')
      and has_table_privilege('authenticated','public.messages','SELECT')
      and has_column_privilege('authenticated','public.profiles','chat_terms_accepted_at','UPDATE')
      and has_column_privilege('authenticated','public.messages','read_at','UPDATE')
      and not has_column_privilege('authenticated','public.messages','content','UPDATE')
      and not has_table_privilege('authenticated','public.messages','UPDATE')
      and has_function_privilege('authenticated','public.send_message(uuid,text,text,text,uuid)','EXECUTE')
      and not exists(select from public.conversations)
      and not exists(select from public.messages);""")=='t')
    stage='private-media-original-projection'
    require(sql("select (select count(*) from storage.objects)=0 and (select count(*) from storage.buckets)=0 and to_regclass('public.background_jobs') is null and to_regclass('private.retired_chat_media_paths') is null and not exists(select from auth.users);")=='t')
    body=(base/'private-media-component.sql').read_bytes()
    require(hashlib.sha256(body).hexdigest()==json.loads((base/'private-media-provenance.json').read_bytes())['sha256'])
    sql('BEGIN; SET LOCAL ROLE postgres; SET LOCAL search_path=public,pg_catalog;\n'+body.decode()+'\nCOMMIT;')
    stage='private-media-catalog-contract'
    require(sql("""select count(*)=1 and bool_and(id='chat-media-private' and name=id and public is false and file_size_limit=52428800 and allowed_mime_types=ARRAY['image/jpeg','image/png','image/webp','image/heic','image/heif','video/mp4','video/webm','video/quicktime','video/x-m4v','audio/webm','audio/ogg','audio/mp4','audio/aac','audio/mpeg','audio/mp3','audio/x-m4a','audio/m4a'])
      and (select count(*)=2 and bool_and(tgenabled='O') from pg_trigger where tgrelid='storage.objects'::regclass and tgname in ('guard_chat_media_upload','queue_staged_chat_media_cleanup'))
      and (select count(*)=1 and bool_and(tgenabled='O') from pg_trigger where tgrelid='public.messages'::regclass and tgname='guard_chat_media_reference')
      and (select relrowsecurity from pg_class where oid='storage.objects'::regclass)
      and not exists(select from storage.objects) and not exists(select from public.background_jobs) and not exists(select from private.retired_chat_media_paths) from storage.buckets;""")=='t')
    stage='inbox-source-projection-empty'
    require(sql("select to_regclass('public.profile_directory') is null and to_regclass('public.public_profiles') is null and to_regclass('public.runtime_settings') is null and to_regclass('public.item_images') is null and to_regclass('public.conversation_archives') is null and to_regclass('public.conversation_hype_states') is null and not exists(select from public.profiles) and not exists(select from auth.users) and not exists(select from public.messages) and not exists(select from public.items);")=='t')
    body=(base/'inbox-component.sql').read_bytes()
    require(hashlib.sha256(body).hexdigest()==json.loads((base/'inbox-provenance.json').read_bytes())['sha256'])
    sql('BEGIN; SET LOCAL ROLE postgres; SET LOCAL search_path=public,pg_catalog;\n'+body.decode()+'\nCOMMIT;')
    stage='inbox-source-catalog-contract'
    require(sql("""select
      (select count(*)=5 and bool_and(relrowsecurity and relowner='postgres'::regrole) from pg_class where oid in ('public.profile_directory'::regclass,'public.runtime_settings'::regclass,'public.item_images'::regclass,'public.conversation_archives'::regclass,'public.conversation_hype_states'::regclass))
      and (select count(*)=1 and bool_and(tgenabled='O') from pg_trigger where tgrelid='public.profiles'::regclass and tgname='sync_profile_directory_from_profiles')
      and (select relkind='v' and relowner='postgres'::regrole and reloptions @> ARRAY['security_invoker=false','security_barrier=true'] from pg_class where oid='public.public_profiles'::regclass)
      and (select prosecdef from pg_proc where oid='public.conversation_page(text,integer,timestamptz,uuid)'::regprocedure)
      and has_function_privilege('authenticated','public.conversation_page(text,integer,timestamptz,uuid)','EXECUTE')
      and has_table_privilege('authenticated','public.public_profiles','SELECT')
      and not has_table_privilege('authenticated','public.profile_directory','SELECT')
      and not has_table_privilege('authenticated','public.profile_directory','INSERT')
      and not has_table_privilege('authenticated','public.profile_directory','UPDATE')
      and not has_table_privilege('authenticated','public.profile_directory','DELETE')
      and not exists(select from public.profile_directory) and not exists(select from public.public_profiles) and not exists(select from public.runtime_settings) and not exists(select from public.item_images) and not exists(select from public.conversation_archives) and not exists(select from public.conversation_hype_states) and not exists(select from auth.users);""")=='t')
    stage='normal-role-rest'
    start('rest',rest,net,dict(PGRST_DB_URI='postgres://authenticator:'+restpw+'@127.0.0.1:5432/postgres?sslmode=disable',PGRST_DB_SCHEMAS='public',PGRST_DB_ANON_ROLE='anon',PGRST_JWT_SECRET=jwt,PGRST_SERVER_HOST='127.0.0.1',PGRST_SERVER_PORT='3000',PGRST_LOG_LEVEL='crit',PGRST_DB_POOL='2'),[],[])
    retry(lambda:getstatus(3000,'/')=='200')
    namespace(pid)
    storage_sid,storage_roles,storage_history=storage_api_start(pid,storage_env,storage_image)
    stage='native-account-flow'
    child=sp.Popen(ns+['timeout','-k','3s','125s','setpriv','--reuid=65534','--regid=65534','--clear-groups','--no-new-privs','--inh-caps=-all','--ambient-caps=-all','--bounding-set=-all','env','-i','PATH=/usr/bin:/bin','LANG=C.UTF-8','HYPOU_FIXTURE_NETNS='+nsid,'HYPOU_HOST_NETNS='+os.readlink('/proc/self/ns/net'),java,'-Xmx96m','-Djava.awt.headless=true','-XX:-CreateCoredumpOnCrash','-XX:ErrorFile=/dev/null','-XX:-UsePerfData','-cp',lib+'/*','app.hypou.fixture.FixtureMainKt'],env=env,stdin=sp.PIPE,stdout=sp.PIPE,stderr=sp.DEVNULL)
    try:
        deadline=time.monotonic()+120
        def expect(marker):
            wanted=(marker+'\n').encode()
            got=bytearray()
            while len(got)<len(wanted):
                remaining=deadline-time.monotonic()
                require(remaining>0 and bool(select.select([child.stdout],[],[],remaining)[0]))
                b=os.read(child.stdout.fileno(),1)
                require(b and b==wanted[len(got):len(got)+1]);got.extend(b)
        expect('seed-catalog-ready')
        stage='synthetic-fixture-catalog'
        # Initial catalog fixture only. No listing creation/moderation proof.
        require(sql("""select count(*)=2 and count(distinct p.user_id)=2 and bool_and(
          p.onboarding_completed and p.terms_accepted_at=u.created_at and u.email_confirmed_at is not null and
          u.email in ('hypou-qa-a@example.com','hypou-qa-b@example.com'))
          and (select count(*)=2 from auth.users)
          and (select count(*)=4 from public.user_categories)
          and not exists(select from public.items)
          and not exists(select from public.matches)
          and not exists(select from public.match_items)
          and not exists(select from private.proposal_submission_receipts)
          from public.profiles p join auth.users u on u.id=p.user_id;""")=='t')
        sql("""BEGIN; SET LOCAL ROLE postgres; SET LOCAL search_path=public,pg_catalog;
        INSERT INTO public.items(user_id,name,category,condition,market_value,location,status,stock_quantity)
        SELECT id,CASE email WHEN 'hypou-qa-a@example.com' THEN 'Livro A' ELSE 'Livro B' END,'Livros','used',2000,'Cidade teste','active',2
          FROM auth.users WHERE email in ('hypou-qa-a@example.com','hypou-qa-b@example.com');
        COMMIT;""")
        require(sql("""select count(*)=2 and count(distinct i.user_id)=2 and bool_and(
          i.name=case u.email when 'hypou-qa-a@example.com' then 'Livro A' else 'Livro B' end and
          i.category='Livros' and i.status='active' and i.condition='used' and i.market_value=2000 and
          i.stock_quantity=2 and i.reserved_quantity=0 and i.available_quantity=2 and i.deleted_at is null)
          from public.items i join auth.users u on u.id=i.user_id;""")=='t')
        namespace(pid)
        child.stdin.write(b'catalog-seeded\n');child.stdin.flush();child.stdin.close()
        stage='native-proposal-flow'
        expect('proposal-submitted-receipt-and-lines-read')
        stage='native-trade-proposal-list-detail'
        expect('native-trade-proposal-list-detail-both')
        stage='native-trade-accepted-list-detail'
        expect('native-trade-accepted-list-detail-both')
        stage='accepted-chat-text-flow'
        expect('accepted-conversation-text-two-way-read-receipts')
        stage='private-storage-owner-upload-sign-get'
        expect('private-storage-owner-upload-sign-byte-match')
        stage='inbox-accepted-unread'
        expect('inbox-accepted-sender-zero-recipient-one')
        stage='private-chat-image-publication'
        expect('private-chat-image-published-recipient-byte-match-read')
        stage='inbox-accepted-read'
        expect('inbox-accepted-both-read')
        stage='private-chat-audio-publication-readback'
        expect('private-chat-audio-published-recipient-byte-match-read')
        stage='native-trade-one-confirmation-list-detail'
        expect('native-trade-one-confirmation-list-detail-both')
        stage='native-trade-completed-list-detail'
        expect('native-trade-completed-list-detail-both')
        stage='inbox-completed-read'
        expect('inbox-completed-both-read')
        stage='native-trade-confirmation-flow'
        expect('trade-accepted-stock-reserved-both-confirmed-stock-consumed')
        expect('two-profiles-edited-onboarded-reopened')
        remaining=deadline-time.monotonic()
        require(remaining>0 and bool(select.select([child.stdout],[],[],remaining)[0]))
        require(os.read(child.stdout.fileno(),1)==b'')
        require(child.wait(timeout=max(1,deadline-time.monotonic()))==0)
    finally:
        if not child.stdin.closed:child.stdin.close()
        child.stdout.close()
        # Root-owned timeout inside the verified netns bounds its own child even on a failed marker.
        # Wait for that process to exit before tearing down the shared fixture namespace.
        if child.poll() is None:child.wait(timeout=135)
    stage='persistent-completed-trade-receipt'
    require(sql("""select count(*)=1 and bool_and(m.status='completed' and m.confirmed_by_a is true and m.confirmed_by_b is true and m.cash_amount_cents=0 and m.cash_payer_user_id is null
      and a.email='hypou-qa-a@example.com' and b.email='hypou-qa-b@example.com' and m.item_a_id<>m.item_b_id
      and ia.user_id=a.id and ib.user_id=b.id
      and (select count(*) from public.match_items x where x.match_id=m.id)=2
      and (select count(*) from public.match_items x where x.match_id=m.id and x.side='a' and x.quantity=1 and x.item_id=m.item_a_id and x.user_id=m.user_a_id)=1
      and (select count(*) from public.match_items x where x.match_id=m.id and x.side='b' and x.quantity=1 and x.item_id=m.item_b_id and x.user_id=m.user_b_id)=1
      and (select count(*) from private.proposal_submission_receipts r where r.sender_id=m.user_a_id and r.match_id=m.id)=1)
      and (select count(*) from public.match_items)=2
      and (select count(*) from private.proposal_submission_receipts)=1
      and (select count(*)=2 and bool_and(stock_quantity=1 and reserved_quantity=0 and available_quantity=1 and status='active') from public.items)
      and not exists(select from public.trade_item_reservations)
      and not exists(select from public.user_roles)
      from public.matches m join auth.users a on a.id=m.user_a_id join auth.users b on b.id=m.user_b_id
      join public.items ia on ia.id=m.item_a_id join public.items ib on ib.id=m.item_b_id;""")=='t')
    require(sql("""select count(*)=2 and count(distinct p.user_id)=2 and bool_and(p.onboarding_completed and p.terms_accepted_at=u.created_at and u.email_confirmed_at is not null) and (select count(*)=4 from public.user_categories) from public.profiles p join auth.users u on u.id=p.user_id;""")=='t')
    stage='private-media-persistent-image-readback'
    require(sql("""select count(*)=1 and bool_and(o.bucket_id='chat-media-private' and o.owner_id=m.user_a_id::text and split_part(o.name,'/',1)=c.id::text and split_part(o.name,'/',2)=m.user_a_id::text and array_length(string_to_array(o.name,'/'),1)=3 and split_part(o.name,'/',3) ~ '^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}[.]jpg$' and o.metadata->>'mimetype'='image/jpeg' and (o.metadata->>'size')::bigint between 4 and 4096
      and j.kind='chat_media_cleanup' and j.dedupe_key='staged-chat-media:'||o.id::text and j.payload=jsonb_build_object('media_path',o.name,'conversation_id',c.id::text,'user_id',m.user_a_id::text) and j.status='queued' and j.attempts=0 and j.available_at-j.created_at=interval '24 hours' and j.locked_until is null and j.lock_token is null and j.finished_at is null
      and (select count(*) from public.messages x where x.conversation_id=c.id and x.sender_id=m.user_a_id and x.recipient_id=m.user_b_id and x.content='📷 Imagem' and x.message_type='image' and x.media_url='chat-media-private:'||o.name and x.request_id is null and x.read_at is not null and x.deleted_at is null and x.deleted_by is null)=1)
      and (select count(*) from storage.objects)=2 and (select count(*) from storage.buckets)=1 and (select count(*) from public.background_jobs)=2 and (select count(*) from storage.migrations)=84 and not exists(select from private.retired_chat_media_paths)
      and (select count(*) from public.messages)=4
      and (select count(*)=2 and bool_and(media_url is null) from public.messages where message_type='text')
      from storage.objects o join public.conversations c on c.id::text=split_part(o.name,'/',1) join public.matches m on m.id=c.match_id join public.background_jobs j on j.dedupe_key='staged-chat-media:'||o.id::text
      where o.bucket_id='chat-media-private' and o.name ~ '[.]jpg$';""")=='t')
    stage='private-media-persistent-audio-readback'
    require(sql("""select count(*)=1 and bool_and(o.bucket_id='chat-media-private' and o.owner_id=m.user_a_id::text and split_part(o.name,'/',1)=c.id::text and split_part(o.name,'/',2)=m.user_a_id::text and array_length(string_to_array(o.name,'/'),1)=3 and split_part(o.name,'/',3) ~ '^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}[.]m4a$' and o.metadata->>'mimetype'='audio/mp4' and (o.metadata->>'size')::bigint=9392
      and j.kind='chat_media_cleanup' and j.dedupe_key='staged-chat-media:'||o.id::text and j.payload=jsonb_build_object('media_path',o.name,'conversation_id',c.id::text,'user_id',m.user_a_id::text) and j.status='queued' and j.attempts=0 and j.available_at-j.created_at=interval '24 hours' and j.locked_until is null and j.lock_token is null and j.finished_at is null
      and (select count(*) from public.messages x where x.conversation_id=c.id and x.sender_id=m.user_a_id and x.recipient_id=m.user_b_id and x.content='🎤 Áudio' and x.message_type='audio' and x.media_url='chat-media-private:'||o.name and x.request_id::text=split_part(split_part(o.name,'/',3),'.',1) and x.read_at is not null and x.deleted_at is null and x.deleted_by is null)=1)
      and (select count(*) from storage.objects)=2 and (select count(*) from storage.buckets)=1 and (select count(*) from public.background_jobs)=2 and (select count(*) from storage.migrations)=84 and not exists(select from private.retired_chat_media_paths)
      and (select count(*)=4 and count(distinct request_id)=3 and bool_and(read_at is not null and deleted_at is null and deleted_by is null) from public.messages)
      from storage.objects o join public.conversations c on c.id::text=split_part(o.name,'/',1) join public.matches m on m.id=c.match_id join public.background_jobs j on j.dedupe_key='staged-chat-media:'||o.id::text
      where o.bucket_id='chat-media-private' and o.name ~ '[.]m4a$';""")=='t')
    storage_api_remove(pid,storage_sid,storage_roles,storage_history)
    stage='persistent-chat-text-component'
    require(sql("""select count(*)=1 and bool_and(m.status='completed'
      and (select count(*) from public.messages x where x.conversation_id=c.id and x.sender_id=m.user_a_id and x.recipient_id=m.user_b_id and x.content='Oi, podemos combinar a entrega?')=1
      and (select count(*) from public.messages x where x.conversation_id=c.id and x.sender_id=m.user_b_id and x.recipient_id=m.user_a_id and x.content='Sim, combinado!')=1)
      and (select count(*) from public.conversations)=1
      and (select count(*) from public.messages)=4
      and (select count(*)=2 and count(distinct request_id)=2 and bool_and(read_at is not null and request_id is not null and media_url is null and deleted_at is null and deleted_by is null) from public.messages where message_type='text')
      and (select count(*)=2 and bool_and(chat_terms_accepted_at is not null) from public.profiles)
      from public.conversations c join public.matches m on m.id=c.match_id;""")=='t')
    stage='persistent-synced-directory-and-unread'
    require(sql("""select count(*)=2 and count(distinct d.user_id)=2 and bool_and(
      d.id=p.id and d.user_id=p.user_id and d.display_name=p.display_name and d.bio=p.bio and d.location=p.location and d.created_at=p.created_at and d.updated_at=p.updated_at and d.onboarding_completed=p.onboarding_completed and d.avatar_url is null and p.avatar_url is null
      and d.onboarding_completed is true and d.display_name=case u.email when 'hypou-qa-a@example.com' then 'QA 0' when 'hypou-qa-b@example.com' then 'QA 1' else null end)
      and (select count(*) from public.profile_directory)=2 and (select count(*) from public.profiles)=2 and (select count(*) from auth.users)=2
      and not exists(select from public.runtime_settings) and not exists(select from public.item_images) and not exists(select from public.conversation_archives) and not exists(select from public.conversation_hype_states)
      and (select count(*)=4 and bool_and(read_at is not null) from public.messages)
      from public.profile_directory d join public.profiles p on p.id=d.id join auth.users u on u.id=d.user_id;""")=='t')
    receipt.update(passed=True,owners=2,reopened=2,categoryRows=4,catalogFixtureRows=2,proposals=1,participantReaders=2,proposalLines=2,senderReceipts=1,stockReservedAndConsumed=True,acceptance=True,bilateralConfirmation=True,completedTrades=1,reservationsRemaining=0,nativeListingCreation=False,nativeTradeList=True,nativeTradeDetail=True,tradeListReads=8,tradeDetailReads=8,tradeListLineReads=8,tradeDetailLineReads=8,tradePeerNameReads=8,tradeStateSnapshots=4,nativeTradeActionModels=True,moderation=False,notifications=False,chatText=True,fullChat=False,conversationCreatedByAcceptance=1,messages=4,readReceipts=4,termsAccepted=2,push=False,voice=False,media=False,privateStorageOwnerUpload=True,privateStorageSignedByteMatch=True,storageObjects=2,stagedCleanupRows=2,mediaMessageSent=True,privateChatImage=True,privateChatImageRecipientByteMatch=True,privateChatAudio=True,privateChatAudioRecipientByteMatch=True,audioFixtureBytes=9392,audioRequestReceipt=True,inboxLatestAudio=True,publicMedia=False,listingCreated=False,inboxNormalPage=True,inboxParticipants=2,inboxReads=6,inboxAcceptedUnreadRecipient=1,inboxAcceptedRead=True,inboxCompletedRead=True,inboxAutoSyncedProfiles=2,catalogImages=0)
if __name__=='__main__':
    try:
        with tempfile.TemporaryDirectory(prefix='hypou-prvimg-') as wd:
            w=Path(wd);run()
    except Exception as exc:
        receipt['passed']=False
        receipt['failureClass']=type(exc).__name__ if type(exc).__name__ in ('RuntimeError','TimeoutExpired','ValueError','KeyError','OSError','FileNotFoundError','PermissionError','JSONDecodeError') else 'OtherError'
    finally:
        good=True
        for name in reversed(owned):
            try:
                ids=dock('ps','-aq','--filter','name=^/'+name+'$','--filter','label=hypou.qa='+mark).splitlines()
                if len(ids)==1:dock('rm','-fv',ids[0])
                elif ids:raise RuntimeError()
                require(not dock('ps','-aq','--filter','name=^/'+name+'$'))
            except Exception:good=False
        receipt['cleanup']=good;receipt['stage']=stage
        print(json.dumps(receipt,sort_keys=True))
        out=Path(os.environ['RUNNER_TEMP'])/'hypou-private-chat-audio-fast.json'
        with out.open('x') as f:json.dump(receipt,f)
        sys.exit(0 if receipt['passed'] and good else 1)
