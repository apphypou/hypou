"""Launch a synthetic local-only stack in exactly one new netns with only lo; no exposed ports, external accounts or host mounts."""
import os,json,re,ipaddress,subprocess as sp,sys,time,secrets,tempfile,collections,hashlib
from pathlib import Path
base=Path(__file__).resolve().parent
pg='supabase/postgres@sha256:b38355ed43f018c7860fb358c76e890692f2421895ab735f3b4538a318f22f16'
auth='supabase/gotrue@sha256:b782026e322b3a6926c36cf2037b3d68e2a821f76e0c3fc5548d9cef47f395dd'
rest='postgrest/postgrest@sha256:5098cf05ce4a0fbbccff855f8d3c05238187db1698267e5d8af0281e24533337'
mail='axllent/mailpit@sha256:13de4ffbd28f3089be6dff32afbc8210edb5a593d738fa877ae7272cc73aeb67'
mark='hp-profile-'+secrets.token_hex(8)
env={'PATH':'/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin','LC_ALL':'C'}
owned=[]; stage='init'; receipt={'scope':'profile-owner-component-jvm','appleTransport':False,'fullSchema':False,'credentials':'synthetic-local-only','passed':False,'cleanup':False}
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
       '--read-only','--ipc','private','--cgroupns','private','--init=false','--no-healthcheck','--pids-limit','128','--memory',('2g' if tag=='pg' else '384m'),'--env-file',str(fp),*opts,image,*cmd)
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
def run():
    global stage,w,db,ns
    java,lib=sys.argv[1:]
    for image in [pg,auth,rest,mail]:
        stage='pull-'+image.split('/')[1].split('@')[0];dock('pull','--platform','linux/amd64',image,timeout=150)
        info=json.loads(dock('image','inspect',image))[0]
        require(image in info['RepoDigests'] and (info['Os'],info['Architecture'])==('linux','amd64'))
    stage='database'
    pw,authpw,restpw,jwt=[secrets.token_hex(32) for _ in range(4)]
    wrapper="""set -eu; umask 077
printf '%s\\n' 'local all supabase_admin,postgres scram-sha-256' 'local all all reject' 'host postgres supabase_auth_admin,authenticator 127.0.0.1/32 scram-sha-256' 'host all all 0.0.0.0/0 reject' 'host all all ::/0 reject' > /tmp/local.hba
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
    start('mail',mail,net,dict(MP_DATABASE='/tmp/mailpit.db',MP_UI_BIND_ADDR='127.0.0.1:8025',MP_SMTP_BIND_ADDR='127.0.0.1:1025',MP_DISABLE_VERSION_CHECK='true',MP_SMTP_DISABLE_RDNS='true',MP_SMTP_ALLOWED_RECIPIENTS=r'^(hypou-qa-a@example\.com|hypou-qa-b@example\.com)$',MP_SMTP_RELAY_ALL='false',MP_MAX_MESSAGES='8',MP_QUIET='true'),['--tmpfs','/tmp:rw,noexec,nosuid,nodev,size=32m,mode=1777','--entrypoint','/mailpit'],[])
    retry(lambda:getstatus(8025,'/api/v1/messages')=='200')
    e=dict(GOTRUE_API_HOST='127.0.0.1',GOTRUE_API_PORT='9999',API_EXTERNAL_URL='http://127.0.0.1:9999',GOTRUE_SITE_URL='http://127.0.0.1:9999',
           GOTRUE_DB_DRIVER='postgres',GOTRUE_DB_DATABASE_URL='postgres://supabase_auth_admin:'+authpw+'@127.0.0.1:5432/postgres?sslmode=disable',GOTRUE_JWT_SECRET=jwt,GOTRUE_JWT_AUD='authenticated',GOTRUE_JWT_DEFAULT_GROUP_NAME='authenticated',GOTRUE_JWT_EXP='600',GOTRUE_DISABLE_SIGNUP='false',GOTRUE_EXTERNAL_EMAIL_ENABLED='true',GOTRUE_EXTERNAL_PHONE_ENABLED='false',GOTRUE_EXTERNAL_ANONYMOUS_USERS_ENABLED='false',GOTRUE_MAILER_AUTOCONFIRM='false',GOTRUE_SMTP_HOST='127.0.0.1',GOTRUE_SMTP_PORT='1025',GOTRUE_SMTP_ADMIN_EMAIL='qa@example.com',GOTRUE_SMTP_SENDER_NAME='Hypou QA',GOTRUE_MAILER_OTP_LENGTH='6',GOTRUE_MAILER_SUBJECTS_CONFIRMATION='HYPOU QA signup {{ .Token }}',GOTRUE_SMTP_LOGGING_ENABLED='false')
    start('auth',auth,net,e,['--tmpfs','/tmp:rw,noexec,nosuid,nodev,size=16m,mode=1777','--entrypoint','/bin/sh'],['-ec','/usr/local/bin/auth migrate && exec /usr/local/bin/auth serve'])
    retry(lambda:getstatus(9999,'/health')=='200',70)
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
    stage='normal-role-rest'
    start('rest',rest,net,dict(PGRST_DB_URI='postgres://authenticator:'+restpw+'@127.0.0.1:5432/postgres?sslmode=disable',PGRST_DB_SCHEMAS='public',PGRST_DB_ANON_ROLE='anon',PGRST_JWT_SECRET=jwt,PGRST_SERVER_HOST='127.0.0.1',PGRST_SERVER_PORT='3000',PGRST_LOG_LEVEL='crit',PGRST_DB_POOL='2'),[],[])
    retry(lambda:getstatus(3000,'/')=='200')
    namespace(pid)
    stage='native-account-flow'
    actual=call(ns+['setpriv','--reuid=65534','--regid=65534','--clear-groups','--no-new-privs','--inh-caps=-all','--ambient-caps=-all','--bounding-set=-all','env','-i','PATH=/usr/bin:/bin','LANG=C.UTF-8','HYPOU_FIXTURE_NETNS='+nsid,'HYPOU_HOST_NETNS='+os.readlink('/proc/self/ns/net'),java,'-Xmx96m','-XX:-CreateCoredumpOnCrash','-XX:ErrorFile=/dev/null','-XX:-UsePerfData','-cp',lib+'/*','app.hypou.fixture.FixtureMainKt'],timeout=90)
    require(actual=='two-profiles-edited-onboarded-reopened')
    require(sql("""select count(*)=2 and count(distinct p.user_id)=2 and bool_and(p.onboarding_completed and p.terms_accepted_at=u.created_at and u.email_confirmed_at is not null) and (select count(*)=4 from public.user_categories) from public.profiles p join auth.users u on u.id=p.user_id;""")=='t')
    receipt.update(passed=True,owners=2,reopened=2,categoryRows=4)
if __name__=='__main__':
    try:
        with tempfile.TemporaryDirectory(prefix='hypou-profile-') as wd:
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
        out=Path(os.environ['RUNNER_TEMP'])/'hypou-profile-fast.json'
        with out.open('x') as f:json.dump(receipt,f)
        sys.exit(0 if receipt['passed'] and good else 1)
