"""Fixture-only local broker. Imported by a reviewed isolated runner; no CLI."""
import json, os, re, select, stat, signal, subprocess, time
from pathlib import Path
from auth_scenario import require, exact_mail, owner, session
from transport import Transport

def unique(pairs):
    d=dict(pairs)
    require(len(d)==len(pairs),'duplicate_key')
    return d

def exchange(p, deadline):
    fd=p.stdout.fileno()
    b=bytearray()
    while True:
        require(select.select([fd],[],[],max(0,min(deadline-time.monotonic(),20)))[0], 'pipe_timeout')
        block=os.read(fd,32769-len(b))
        require(block and len(b)+len(block)<=32769,'pipe_bound')
        b.extend(block)
        if b.find(b'\n')>=0:
            require(b.endswith(b'\n') and b.count(b'\n')==1 and b'\r' not in b,'pipe_frame')
            q=json.loads(b[:-1].decode('utf-8'),object_pairs_hook=unique)
            require(type(q) is dict,'pipe_object')
            return q
        require(len(b)<=32768,'pipe_bound')

def send(p,j,deadline):
    data=json.dumps(j,allow_nan=False,separators=(',',':')).encode()+b'\n'
    require(len(data)<=262145,'reply_bound')
    while data:
        require(select.select([],[p.stdin.fileno()],[],max(0,min(deadline-time.monotonic(),20)))[1],'reply_timeout')
        try: n=os.write(p.stdin.fileno(),data[:4096])
        except BlockingIOError: continue
        require(n>0,'reply_short')
        data=data[n:]

def serve(p,t,fixtures):
    limit=time.monotonic()+150; seen=set(); prior=set(); count=0
    require(t.mail()==[], 'mail_not_blank')
    def frame(expected):
        nonlocal count
        count+=1
        require(count<=64 and time.monotonic()<limit,'budget')
        q=exchange(p,limit)
        # Serialized type comparison distinguishes booleans from numbers.
        require(json.dumps(q,sort_keys=True,allow_nan=False)==json.dumps(expected,sort_keys=True,allow_nan=False),'order')
        return q
    for i,f in enumerate(fixtures):
        frame({'op':'fixture','i':i})
        send(p,{'email':f.address,'password':f.password,'replacement':f.replacement},limit)
        def auth(method,path,body=None,bearer=None,query=None):
            q=frame(dict(op='auth',method=method,path='auth/v1'+path,payload=body,bearer=bearer,query=query or {}))
            dest=path+({'/token':'?grant_type=password','/logout':'?scope=global'}.get(path,''))
            status,j=t.auth(method,dest,q['payload'],q['bearer'])
            require(status==(204 if path=='/logout' else 200),'auth_result')
            send(p,{'status':status,'body':j},limit)
            return j
        def otp(purpose):
            frame(dict(op='otp',i=i,purpose=purpose))
            code=exact_mail(t,f,purpose,prior)
            send(p,{'code':code},limit)
            return auth('POST','/verify',dict(email=f.address,type=purpose,token=code))
        def login(password):
            return auth('POST','/token',dict(email=f.address,password=password),query={'grant_type':'password'})
        def logout(tok):
            auth('POST','/logout',bearer=tok,query={'scope':'global'})
        first=auth('POST','/signup',dict(email=f.address,password=f.password,data=dict(display_name='',terms_accepted=True)))
        uid=owner(first,f);require(uid not in seen and first.get('identities') and not first.get('access_token') and not first.get('refresh_token'),'signup')
        seen.add(uid)
        # Parent checks committed profile through its local admin socket, never through app transport.
        # No owner/OTP/session leaves this broker. The child is blocked awaiting its OTP.
        barrier=Path(os.environ['PROFILE_BARRIER'])
        require(barrier.is_dir() and not barrier.is_symlink(),'barrier_dir')
        print('before-otp-'+str(i+1),flush=True)
        for _ in range(200):
            ack=barrier/('ack-'+str(i+1))
            if ack.is_file() and not ack.is_symlink() and ack.read_bytes()==b'ok':
                break
            time.sleep(.1)
        else: require(False,'profile_readback_timeout')
        logout(session(otp('signup'),f,uid))
        logout(session(login(f.password),f,uid))
        auth('POST','/recover',dict(email=f.address))
        tok=session(otp('recovery'),f,uid)
        owner(auth('PUT','/user',{'password':f.replacement},tok),f,uid)
        logout(tok);logout(session(login(f.replacement),f,uid))
    frame(dict(op='done',owners=2)); rows=t.mail()
    require(len(seen)==2 and len(rows)==len(prior)==4 and {m['ID'] for m in rows}==prior,'complete')
    send(p,{'ok':True},limit);p.stdin.close()
    require(p.wait(timeout=5)==0 and p.stdout.read(1)==b'','exit')
    return 'two-owners-four-local-messages'

def exercise(peers,fixtures,expected_private,java,classpath):
    """Caller verifies asset digest+ownership and exact DB peer policy immediately before call."""
    private=os.stat('/proc/self/ns/net').st_ino; host=os.stat('/proc/1/ns/net').st_ino
    require(os.geteuid()==0 and private==int(expected_private) and private!=host,'namespace')
    require(os.path.isabs(java) and os.path.isabs(classpath) and ':' not in classpath and '*' not in classpath,'paths')
    t=Transport(peers,fixtures)
    argv=['/usr/bin/setpriv','--reuid=65534','--regid=65534','--clear-groups','--no-new-privs','--inh-caps=-all','--ambient-caps=-all','--bounding-set=-all',
        java,'-Xmx96m','-XX:-CreateCoredumpOnCrash','-XX:ErrorFile=/dev/null','-XX:-HeapDumpOnOutOfMemoryError','-XX:-UsePerfData','-Djava.io.tmpdir=/nonexistent',
        '-cp',classpath+'/*','app.hypou.fixture.FixtureMainKt']
    # Remain in the bounded outer timeout process group. The launcher has no
    # worker subprocesses; both it and broker are terminated on deadline. Do
    # not create a detached Java session that could keep the owned netns alive.
    p=None
    def interrupted(*_):
        raise TimeoutError('fixture_interrupted')
    previous=signal.signal(signal.SIGTERM,interrupted)
    try:
        p=subprocess.Popen(argv,cwd='/',stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,close_fds=True,bufsize=0,
            env={'LANG':'C','HYPOU_FIXTURE_NETNS':str(private),'HYPOU_FIXTURE_HOST_NETNS':str(host)})
        os.set_blocking(p.stdin.fileno(),False)
        return serve(p,t,fixtures)
    finally:
        try:
            if p is not None:
                if p.poll() is None:
                    p.kill();p.wait(timeout=2)
                p.stdout.close()
                if not p.stdin.closed:p.stdin.close()
        finally:
            signal.signal(signal.SIGTERM,previous)
