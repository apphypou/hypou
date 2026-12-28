"""Launch a synthetic local-only stack in exactly one new netns with only lo; no exposed ports, external accounts or host mounts."""
import os,json,re,ipaddress,subprocess as sp,sys,time,secrets,tempfile,collections,hashlib,select
from pathlib import Path
base=Path(__file__).resolve().parent
pg='supabase/postgres@sha256:b38355ed43f018c7860fb358c76e890692f2421895ab735f3b4538a318f22f16'
auth='supabase/gotrue@sha256:b782026e322b3a6926c36cf2037b3d68e2a821f76e0c3fc5548d9cef47f395dd'
rest='postgrest/postgrest@sha256:5098cf05ce4a0fbbccff855f8d3c05238187db1698267e5d8af0281e24533337'
mail='axllent/mailpit@sha256:13de4ffbd28f3089be6dff32afbc8210edb5a593d738fa877ae7272cc73aeb67'
mark='hp-chattext-'+secrets.token_hex(8)
env={'PATH':'/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin','LC_ALL':'C'}
owned=[]; stage='init'; receipt={'scope':'chat-text-component-jvm','appleTransport':False,'fullSchema':False,'credentials':'synthetic-local-only','passed':False,'cleanup':False}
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
    stage='normal-role-rest'
    start('rest',rest,net,dict(PGRST_DB_URI='postgres://authenticator:'+restpw+'@127.0.0.1:5432/postgres?sslmode=disable',PGRST_DB_SCHEMAS='public',PGRST_DB_ANON_ROLE='anon',PGRST_JWT_SECRET=jwt,PGRST_SERVER_HOST='127.0.0.1',PGRST_SERVER_PORT='3000',PGRST_LOG_LEVEL='crit',PGRST_DB_POOL='2'),[],[])
    retry(lambda:getstatus(3000,'/')=='200')
    namespace(pid)
    stage='native-account-flow'
    child=sp.Popen(ns+['timeout','-k','3s','125s','setpriv','--reuid=65534','--regid=65534','--clear-groups','--no-new-privs','--inh-caps=-all','--ambient-caps=-all','--bounding-set=-all','env','-i','PATH=/usr/bin:/bin','LANG=C.UTF-8','HYPOU_FIXTURE_NETNS='+nsid,'HYPOU_HOST_NETNS='+os.readlink('/proc/self/ns/net'),java,'-Xmx96m','-XX:-CreateCoredumpOnCrash','-XX:ErrorFile=/dev/null','-XX:-UsePerfData','-cp',lib+'/*','app.hypou.fixture.FixtureMainKt'],env=env,stdin=sp.PIPE,stdout=sp.PIPE,stderr=sp.DEVNULL)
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
        stage='accepted-chat-text-flow'
        expect('accepted-conversation-text-two-way-read-receipts')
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
    stage='persistent-chat-text-component'
    require(sql("""select count(*)=1 and bool_and(m.status='completed'
      and (select count(*) from public.messages x where x.conversation_id=c.id and x.sender_id=m.user_a_id and x.recipient_id=m.user_b_id and x.content='Oi, podemos combinar a entrega?')=1
      and (select count(*) from public.messages x where x.conversation_id=c.id and x.sender_id=m.user_b_id and x.recipient_id=m.user_a_id and x.content='Sim, combinado!')=1)
      and (select count(*) from public.conversations)=1
      and (select count(*) from public.messages)=2
      and (select count(distinct request_id)=2 and bool_and(message_type='text' and read_at is not null and request_id is not null and media_url is null and deleted_at is null and deleted_by is null) from public.messages)
      and (select count(*)=2 and bool_and(chat_terms_accepted_at is not null) from public.profiles)
      from public.conversations c join public.matches m on m.id=c.match_id;""")=='t')
    receipt.update(passed=True,owners=2,reopened=2,categoryRows=4,catalogFixtureRows=2,proposals=1,participantReaders=2,proposalLines=2,senderReceipts=1,stockReservedAndConsumed=True,acceptance=True,bilateralConfirmation=True,completedTrades=1,reservationsRemaining=0,nativeListingCreation=False,nativeTradeList=False,moderation=False,notifications=False,chatText=True,fullChat=False,conversationCreatedByAcceptance=1,messages=2,readReceipts=2,termsAccepted=2,push=False,voice=False,media=False)
if __name__=='__main__':
    try:
        with tempfile.TemporaryDirectory(prefix='hypou-chattext-') as wd:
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
        out=Path(os.environ['RUNNER_TEMP'])/'hypou-chat-text-fast.json'
        with out.open('x') as f:json.dump(receipt,f)
        sys.exit(0 if receipt['passed'] and good else 1)
