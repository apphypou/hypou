"""J59 two-source socket-only transaction controller, to be embedded in verified J58b."""
import hashlib
import os
from pathlib import Path
import re
import select
import signal
import subprocess
import time

class Hold(Exception): pass
def check(ok):
    if not ok: raise Hold('J59 closed')


_PHASES=('setup', 'base135', 'pre136', 'early', 'post136', 'verify136', 'pre137', 'post137', 'verify137')
_STEPS=('stock_seed', 'connect', 'scope', 'sterile', 'frames', 'frame1', 'frame2', 'frame3', 'physical', 'logical', 'stock', 'bucket', 'restore', 'fresh_ok', 'handshake', 'identity', 'transaction_mode', 'datetime', 'version', 'shape', 'public_rows', 'auth_rows', 'storage_rows', 'workers', 'vault_presence', 'vault_empty', 'sterile_full', 'value_hold', 'transport_unconfirmed', 'closed_base', 'closed_extended', 'closed_done', 'startup_nonzero', 'startup_exit127', 'read_eof', 'frame_invalid', 'deadline', 'pipe_closed', 'source_possible', 'commit_possible', 'commit_ack', 'logical_frame', 'logical_oversize', 'logical_decode', 'logical_adapter_pin', 'logical_adapter_import', 'logical_model_result', 'logical_metadata_unknown', 'logical_verified', 'logical_metadata_buckets', 'logical_metadata_columns', 'logical_metadata_constraints', 'logical_metadata_enums', 'logical_metadata_exact', 'logical_metadata_exact_buckets', 'logical_metadata_exact_enums', 'logical_metadata_exact_function_acl', 'logical_metadata_exact_function_arguments', 'logical_metadata_exact_function_body', 'logical_metadata_exact_function_defaults', 'logical_metadata_exact_function_fields', 'logical_metadata_exact_function_other', 'logical_metadata_exact_function_returns', 'logical_metadata_exact_function_set', 'logical_metadata_exact_function_settings', 'logical_metadata_exact_keys', 'logical_metadata_exact_owner', 'logical_metadata_exact_publication', 'logical_metadata_exact_sequences', 'logical_metadata_exact_storage_policies', 'logical_metadata_exact_table_acl', 'logical_metadata_exact_table_columns', 'logical_metadata_exact_table_constraints', 'logical_metadata_exact_table_fields', 'logical_metadata_exact_table_indexes', 'logical_metadata_exact_table_other', 'logical_metadata_exact_table_policies', 'logical_metadata_exact_table_set', 'logical_metadata_exact_triggers', 'logical_metadata_exact_views', 'logical_metadata_functions', 'logical_metadata_functions_acl', 'logical_metadata_functions_defaults', 'logical_metadata_functions_signature', 'logical_metadata_global_constraints', 'logical_metadata_indexes', 'logical_metadata_load', 'logical_metadata_policies', 'logical_metadata_policies_directory', 'logical_metadata_policies_storage', 'logical_metadata_publication', 'logical_metadata_site_settings', 'logical_metadata_tables', 'logical_metadata_triggers', 'logical_metadata_views', 'logical_metadata_views_acl', 'logical_metadata_views_definition', 'logical_metadata_views_options', 'logical_metadata_views_shape')
def note(phase,step):
    if phase not in _PHASES or step not in _STEPS: raise Hold('diagnostic')
    data=(phase+':'+step+'\n').encode('ascii')
    check(os.write(3,data)==len(data))

DIG=lambda x:hashlib.sha256(x).hexdigest()
SPECS={
136:('20260905120000_security_hardening.sql',24040,'67829a09b26798ce0e96995e0eb510e68d306c1d60f03ffc4f61eb9d9e3c9809','52d4fed901e158fea720a29c135f281a14ca0fd497f80d122d0e9dcdd3173ce2',82,24016),
137:('20260905130000_fix_send_message_media_validation.sql',1672,'33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60','33b368d003e36aea405c07f83c470c3805f1f818830829b19930ddd9d3612d60',7,1664),
}
def parts(root,i):
    name,size,orig,local,end,start=SPECS[i]
    root=Path(root).resolve(strict=True); p=root/'supabase'/'migrations'/name
    check(p.resolve(strict=True)==p and p.is_file() and p.stat().st_size==size)
    b=p.read_bytes();check(DIG(b)==orig)
    if i==136:
        lines=b.splitlines(True)
        urls=re.findall(rb"https://[^'\s]+",lines[248]); check(len(urls)==1)
        u=urls[0]; h,sep,tail=u[8:].partition(b'/');check(h and sep and tail)
        lines[248]=lines[248].replace(u,b'https://hypou-stage.test/'+tail)
        b=b''.join(lines)
    check(DIG(b)==local and b[:end].endswith(b'BEGIN;\n') and b[start:]==b'COMMIT;\n')
    return b[:end],b[end:start],b[start:]


class TransportFault(Hold):
    def __init__(self,category):
        check(category in ('startup_nonzero','startup_exit127','read_eof','frame_invalid','deadline','pipe_closed'))
        self.category=category
        super().__init__('transport not confirmed')

BASE_OPTS='-c search_path=public,extensions'
SESSION_OPTS=BASE_OPTS+' -c statement_timeout=12000 -c lock_timeout=2000 -c timezone=UTC -c idle_in_transaction_session_timeout=30000'
def argv(cid,opts):
    check(isinstance(cid,str) and re.fullmatch('[a-f0-9]{64}',cid) and opts in (BASE_OPTS,SESSION_OPTS))
    return ['docker','--host','unix:///var/run/docker.sock','exec','-i','--env','PGOPTIONS='+opts,cid,'psql','-X','-w','-h','/var/run/postgresql','-U','postgres','-d','postgres','-v','ON_ERROR_STOP=1','-qAt','-f','-']
def hostenv(work):
    work=str(work);check(re.fullmatch(r'/tmp/h42a\.[A-Za-z0-9]{8}',work) and Path(work).resolve(strict=True)==Path(work))
    return {'PATH':'/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin','HOME':work}
def exit_category(rc):
    return 'startup_exit127' if rc==127 else 'startup_nonzero' if rc is not None and rc!=0 else 'read_eof'
def closed_handshake(cid,work,opts,tag):
    note('early',tag)
    try:
        proc=subprocess.run(argv(cid,opts),input=b"SELECT 'OK';\n",stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,env=hostenv(work),timeout=12,check=False)
    except subprocess.TimeoutExpired:
        note('early','deadline');raise Hold('closed handshake timeout') from None
    except OSError:
        note('early','startup_nonzero');raise Hold('closed handshake start') from None
    if proc.returncode!=0:
        note('early',exit_category(proc.returncode));raise Hold('closed handshake nonzero')
    if proc.stdout!=b'OK\n':
        note('early','read_eof' if not proc.stdout else 'frame_invalid');raise Hold('closed handshake frame')
    note('early','closed_done')

class Session:
    """A single non-TTY docker exec. No process-visible password, SQL or external URL."""
    def __init__(self,cid,work):
        check(isinstance(cid,str) and re.fullmatch('[a-f0-9]{64}',cid))
        work=str(work);check(re.fullmatch(r'/tmp/h42a\.[A-Za-z0-9]{8}',work) and Path(work).resolve(strict=True)==Path(work))
        self.deadline=time.monotonic()+100;self.buf=bytearray()
        self.proc=subprocess.Popen(argv(cid,SESSION_OPTS),env=hostenv(work),
            stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,bufsize=0,start_new_session=True)
        self.i=self.proc.stdin.fileno();self.o=self.proc.stdout.fileno()
        os.set_blocking(self.i,False);os.set_blocking(self.o,False)
    def remain(self):
        t=self.deadline-time.monotonic()
        if t<=0:raise TransportFault("deadline")
        return t
    def write(self,data):
        check(type(data) is bytes and len(data)<=1048576 and data.endswith(b'\n')); view=memoryview(data)
        while view:
            _,w,_=select.select([], [self.i], [], self.remain())
            if not w:raise TransportFault('deadline')
            try:n=os.write(self.i,view[:65536])
            except BrokenPipeError:raise TransportFault(self.ended('pipe_closed')) from None
            if n<=0:raise TransportFault(self.ended('pipe_closed'))
            view=view[n:]
    def ended(self,fallback):
        rc=self.proc.poll()
        if rc is None:
            try:rc=self.proc.wait(timeout=min(0.25,max(0.01,self.deadline-time.monotonic())))
            except subprocess.TimeoutExpired:return fallback
        return exit_category(rc) if rc else fallback
    def line(self,limit):
        check(type(limit) is int and 1<=limit<=1048576)
        while True:
            k=self.buf.find(10)
            if k>=0:
                if k+1>limit:raise TransportFault("frame_invalid")
                out=bytes(self.buf[:k+1]);del self.buf[:k+1];return out
            if len(self.buf)>=limit:raise TransportFault('frame_invalid')
            r,_,_=select.select([self.o],[],[],self.remain())
            if not r:raise TransportFault('deadline')
            x=os.read(self.o,min(32768,limit-len(self.buf)))
            if not x:raise TransportFault(self.ended('read_eof'))
            self.buf.extend(x)
    def marker(self,i,phase):
        label=f'J59:{i}:{phase}'.encode()
        self.write(b"SELECT '"+label+b"';\n");check(self.line(len(label)+1)==label+b'\n')
    def finish(self):
        self.proc.stdin.close();check(not self.buf)
        r,_,_=select.select([self.o],[],[],self.remain());check(r and os.read(self.o,1)==b'')
        check(self.proc.wait(timeout=self.remain())==0)
    def __enter__(self):return self
    def __exit__(self,exc,_,tb):
        try:
            self.proc.stdin.close()
            if self.proc.poll() is None:
                try: os.killpg(self.proc.pid,signal.SIGKILL)
                except ProcessLookupError: pass
                self.proc.wait(timeout=3)
        finally:self.proc.stdout.close()

SCOPE=b'SET LOCAL search_path=pg_catalog;\n'
RESTORE=b'SET LOCAL search_path=public,extensions;\n'
READONLY=b'BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;\n'
EMPTY_NAMES=('public.acquisition_attribution', 'public.admin_audit_logs', 'public.ai_validation_throttle', 'public.beta_testers', 'public.blocked_users', 'public.call_sessions', 'public.conversation_archives', 'public.conversation_hype_states', 'public.conversations', 'public.device_tokens', 'public.favorites', 'public.incident_updates', 'public.item_images', 'public.item_videos', 'public.items', 'public.marketing_spend', 'public.match_items', 'public.matches', 'public.messages', 'public.notifications', 'public.nps_responses', 'public.observability_events', 'public.product_events', 'public.profiles', 'public.ratings', 'public.reports', 'public.site_settings', 'public.swipes', 'public.system_incidents', 'public.uptime_checks', 'public.user_app_presence', 'public.user_categories', 'public.user_roles', 'public.user_suspensions', 'public.video_likes', 'public.waitlist', 'auth.audit_log_entries', 'auth.flow_state', 'auth.identities', 'auth.instances', 'auth.mfa_amr_claims', 'auth.mfa_challenges', 'auth.mfa_factors', 'auth.oauth_clients', 'auth.one_time_tokens', 'auth.refresh_tokens', 'auth.saml_providers', 'auth.saml_relay_states', 'auth.sessions', 'auth.sso_domains', 'auth.sso_providers', 'auth.users', 'storage.buckets_analytics', 'storage.objects', 'storage.s3_multipart_uploads', 'storage.s3_multipart_uploads_parts')
WORKER="current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where pid<>pg_backend_pid() and (backend_type='client backend' or client_addr is not null or backend_type ~* 'pg_net|pg_cron|logical replication worker')) and not exists(select 1 from pg_listening_channels()) and not exists(select 1 from pg_stat_replication) and not exists(select 1 from pg_stat_subscription where pid is not null) and not exists(select 1 from pg_extension where extname in ('pg_net','pg_cron')) and to_regclass('net.http_request_queue') is null and to_regclass('net._http_response') is null and to_regclass('cron.job') is null and to_regclass('cron.job_run_details') is null"

def confirm(s,phase,category,expr):
    note(phase,category)
    try:
        s.write(("select case when "+expr+" then 'OK' else 'HOLD' end;\n").encode())
        reply=s.line(5)
    except TransportFault as e:
        note(phase,e.category);raise
    except Exception:
        note(phase,'transport_unconfirmed');raise
    if reply!=b'OK\n':
        if reply==b'HOLD\n':note(phase,'value_hold')
        else:note(phase,'frame_invalid')
        raise Hold('group not confirmed')

def handshake(s,phase):
    confirm(s,phase,'handshake','true')

def vacuity(s,phase,include_public):
    confirm(s,phase,'identity',"current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['pg_catalog']::name[]")
    confirm(s,phase,'transaction_mode',"current_setting('transaction_read_only')="+("'off'" if phase=='pre136' else "'on'"))
    confirm(s,phase,'datetime',"current_setting('TimeZone')='UTC' and current_setting('DateStyle') like 'ISO,%'")
    confirm(s,phase,'version',"current_setting('server_version_num')='170012'")
    if include_public:
        confirm(s,phase,'shape',"to_regclass('storage.prefixes') is null and to_regclass('public.profile_directory') is null")
    for kind,code in (('public','public_rows'),('auth','auth_rows'),('storage','storage_rows')):
        if kind=='public' and not include_public:continue
        confirm(s,phase,code,' AND '.join('not exists(select 1 from '+n+')' for n in EMPTY_NAMES if n.startswith(kind+'.')))
    confirm(s,phase,'workers',WORKER)
    note(phase,'vault_presence')
    s.write(b"select case when to_regclass('vault.secrets') is null then 'ABSENT' else 'PRESENT' end;\n")
    v=s.line(8);check(v in (b'ABSENT\n',b'PRESENT\n'))
    if v==b'PRESENT\n':confirm(s,phase,'vault_empty','not exists(select 1 from vault.secrets)')

def sterile(s,phase):
    if phase in ("base135","pre136"):vacuity(s,phase,True)
    note(phase,"sterile_full")
    newer=phase not in ('base135','pre136')
    names=EMPTY_NAMES+(('public.profile_directory',) if newer else ())
    conds=['not exists(select 1 from '+n+')' for n in names]
    conds.extend(["to_regclass('storage.prefixes') is null",
     "(to_regclass('public.profile_directory') is not null)="+('true' if newer else 'false'),
     "current_user='postgres' and session_user='postgres' and current_database()='postgres' and inet_client_addr() is null and current_schemas(false)=array['pg_catalog']::name[]",
     "current_setting('transaction_read_only')="+("'on'" if phase in ('base135','verify136','verify137') else "'off'"),
     "current_setting('TimeZone')='UTC' and current_setting('DateStyle') like 'ISO,%' and current_setting('server_version_num')='170012'", WORKER])
    s.write(("select case when "+' and '.join(conds)+" then 'STERILE' else 'HOLD' end;\n").encode())
    check(s.line(8)==b'STERILE\n')
    s.write(b"select case when to_regclass('vault.secrets') is null then 'ABSENT' else 'PRESENT' end;\n")
    vault=s.line(8);check(vault in (b'ABSENT\n',b'PRESENT\n'))
    if vault==b'PRESENT\n':
        s.write(b"select case when not exists(select 1 from vault.secrets) then 'EMPTY' else 'HOLD' end;\n")
        check(s.line(6)==b'EMPTY\n')
def assess(s,phase,contract,buckets,physical_buckets):
    note(phase,"scope");s.write(SCOPE)
    note(phase,"sterile");sterile(s,phase)
    note(phase,"frames");frames=contract.frames(phase);check(isinstance(frames,tuple) and 0<len(frames)<=32)
    lines=[]
    for idx,(sql,cap) in enumerate(frames):
        note(phase,("frame1","frame2","frame3")[min(idx,2)])
        check(type(cap) is int and 1<=cap<=1048576)
        s.write(sql); lines.append(s.line(cap))
    # Do not return normally unless the contract explicitly attests all observations.
    check(contract.accept(phase,tuple(lines)) is True)
    note(phase,"bucket");s.write(physical_buckets.SQL[phase]);buckets.accept(phase,s.line(152))
    note(phase,"restore");s.write(RESTORE)

def sequence(sources,connect,contract,physical_buckets):
    buckets=physical_buckets.BucketDelta()
    def independent(label):
        note(label,'connect')
        with connect() as s:
            handshake(s,label)
            s.write(READONLY); assess(s,label,contract,buckets,physical_buckets)
            s.write(b'ROLLBACK;\n');s.finish()
        note(label,'fresh_ok')
    independent('base135')
    for i in (136,137):
        begin,body,commit=sources[i]
        note('pre'+str(i),'connect')
        with connect() as s:
            handshake(s,'pre'+str(i))
            s.write(begin); assess(s,'pre'+str(i),contract,buckets,physical_buckets);s.marker(i,'pre')
            note('pre'+str(i),'source_possible');s.write(body);s.marker(i,'source');assess(s,'post'+str(i),contract,buckets,physical_buckets)
            s.marker(i,'post');note('post'+str(i),'commit_possible');s.write(commit);s.marker(i,'commit');note('post'+str(i),'commit_ack');s.finish()
        independent('verify'+str(i))
    check(buckets.complete is True)
    return (136,137)

def run(root,cid,work,contract,buckets,mode):
    check(getattr(contract,'components',None)==('physical','logical','stock'))
    sources={i:parts(root,i) for i in (136,137)}
    if mode=='early':
        closed_handshake(cid,work,BASE_OPTS,'closed_base')
        closed_handshake(cid,work,SESSION_OPTS,'closed_extended')
        note('early','connect')
        with Session(cid,work) as s:
            handshake(s,'early')
            s.write(READONLY);s.write(SCOPE)
            vacuity(s,'early',False)
            s.write(b'ROLLBACK;\n');s.finish()
        note('early','fresh_ok')
        return ('early',)
    check(mode=='late')
    try:return sequence(sources,lambda:Session(cid,work),contract,buckets)
    except Exception:raise Hold('J59 not verified; dispose without replay') from None
