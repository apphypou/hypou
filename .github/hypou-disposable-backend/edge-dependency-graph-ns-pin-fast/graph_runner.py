"""Standalone Deno graph acquisition: exact official resolver, no handler execution."""
import ast,base64,hashlib,importlib.util,ipaddress,json,os,re,select,shutil,signal,stat,subprocess as sp,sys,tempfile,threading,time,urllib.request,urllib.parse,zipfile
from pathlib import Path
BASE=Path(__file__).resolve().parent
PROOF=json.loads((BASE/'provenance.json').read_bytes())
HOST_ENV={'PATH':'/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin','LC_ALL':'C'}
URL=PROOF['roots']['url']
ROOT_HASH=PROOF['roots']['originalSha256']
ROOT_NPM_A='npm:@supabase/supabase-js@2';ROOT_NPM_B='npm:zod@4.6.7'
DIST_HOSTS={'github.com','release-assets.githubusercontent.com','objects.githubusercontent.com'}
NETWORK_HOSTS={'esm.sh','registry.npmjs.org'}
MAX_JSON=2*1024*1024
stage='init';out_created=False;receipt={'scope':'dependency-graph-only','appHandlerExecuted':False,'moduleExecuted':False,'lifecycleScripts':False,'appData':False,'providers':False,'deployedParity':False,'passed':False,'cleanup':False}
def require(ok):
    if not ok:raise RuntimeError('precondition')
def digest(b):return hashlib.sha256(b).hexdigest()
def hashfile(p):
    h=hashlib.sha256()
    with p.open('rb') as f:
        for b in iter(lambda:f.read(65536),b''):h.update(b)
    return h.hexdigest()
def gitblob(p):
    b=p.read_bytes();return hashlib.sha1(b'blob '+str(len(b)).encode()+b'\0'+b).hexdigest()
def call(args,*,env=HOST_ENV,cwd=None,timeout=20,maxout=MAX_JSON):
    r=sp.run(args,env=env,cwd=cwd,capture_output=True,timeout=timeout)
    require(r.returncode==0 and len(r.stdout)<=maxout)
    return r.stdout
def load_proxy():
    spec=importlib.util.spec_from_file_location('fixture_proxy',BASE/'proxy.py');module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
    return module
def allow_https(url,hosts):
    p=urllib.parse.urlsplit(url)
    require(p.scheme=='https' and p.hostname in hosts and p.username is None and p.password is None and p.port in (None,443) and not p.fragment)
    return p
class ReleaseRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,req,fp,code,msg,headers,newurl):
        allow_https(newurl,DIST_HOSTS)
        return super().redirect_request(req,fp,code,msg,headers,newurl)
def download(url,p,cap):
    allow_https(url,DIST_HOSTS)
    opener=urllib.request.build_opener(urllib.request.ProxyHandler({}),ReleaseRedirect())
    req=urllib.request.Request(url,headers={'User-Agent':'Hypou-QA-pinned-public-resolver'})
    h=hashlib.sha256();n=0
    with opener.open(req,timeout=30) as r,p.open('xb') as f:
        allow_https(r.geturl(),DIST_HOSTS);require(r.status==200)
        while True:
            b=r.read(65536)
            if not b:break
            n+=len(b);require(n<=cap);h.update(b);f.write(b)
    return n,h.hexdigest()
def source_check(root):
    refs=PROOF['sources']
    for x in refs:
        p=root/x['path'];require(p.is_file() and not p.is_symlink() and p.resolve()==p and gitblob(p)==x['gitBlob'])
        if x.get('lines'):
            ls=p.read_text().splitlines()
            for k,v in x['lines'].items():require(ls[int(k)-1]==v)
    old=json.loads((root/'deno.lock').read_bytes());require(old['version']=='5' and old['remote'][URL]==ROOT_HASH)
    require((BASE/'roots.ts').read_text()==''.join(k+'\n' for k in PROOF['roots']['statements']))
def binary(w):
    b=PROOF['resolver'];checksum=w/'resolver.sha256sum';archive=w/'resolver.zip';exe=w/'deno'
    n,_=download(b['checksumUrl'],checksum,512)
    require(0<n<=512 and checksum.read_text().strip()==b['sha256']+'  '+b['archiveName'])
    n,h=download(b['archiveUrl'],archive,b['archiveSize']);require(n==b['archiveSize'] and h==b['sha256'])
    with zipfile.ZipFile(archive) as z:
        members=z.infolist();require(len(members)==1)
        m=members[0];require(m.filename=='deno' and not m.is_dir() and not stat.S_ISLNK(m.external_attr>>16) and 0<m.file_size<=256*1024*1024)
        with z.open(m) as src,exe.open('xb') as out:shutil.copyfileobj(src,out,65536)
    exe.chmod(0o700);archive.unlink();checksum.unlink()
    return exe
def network_state(host_ns):
    current=os.readlink('/proc/self/ns/net')
    require(current!=host_ns and re.fullmatch(r'net:\[[0-9]+\]',current))
    links=json.loads(call(['/usr/sbin/ip','-j','link']))
    require([x['ifname'] for x in links]==['lo'] and 'UP' in links[0]['flags'])
    for af in ('-4','-6'):
        for row in json.loads(call(['/usr/sbin/ip','-j',af,'route','show','table','all'])):
            require(row.get('dev')=='lo' and row.get('dst') not in ('default','0.0.0.0/0','::/0'))
    status=dict((line.split(':',1)[0],line.split(':',1)[1].strip()) for line in Path('/proc/self/status').read_text().splitlines() if ':' in line)
    require(os.getuid()!=0 and all(int(status[k],16)==0 for k in ('CapEff','CapPrm','CapBnd','CapAmb')) and status['NoNewPrivs']=='1')
    return current
def sockets():
    return [r.split()[3] for r in call(['/usr/bin/ss','-H','-lnt']).decode().splitlines()]
def deno_env(w,online):
    e={'PATH':'/usr/bin:/bin','HOME':str(w/'home'),'DENO_DIR':str(w/'cache'),'DENO_NO_UPDATE_CHECK':'1','NPM_CONFIG_REGISTRY':'https://registry.npmjs.org/','LANG':'C.UTF-8','NO_COLOR':'1'}
    if online:
        e.update(HTTPS_PROXY='http://127.0.0.1:18731',HTTP_PROXY='http://127.0.0.1:18731',https_proxy='http://127.0.0.1:18731',http_proxy='http://127.0.0.1:18731',NO_PROXY='',no_proxy='')
    return e
def worker_mark(mode,current):
    print(json.dumps({'mode':mode,'netns':current,'pid':os.getpid(),'onlyLoopback':True,'nonrootNoCaps':True}),flush=True)
def worker_ack(expected):
    require(bool(select.select([sys.stdin],[],[],15)[0]))
    require(sys.stdin.readline(128)==expected+'\n')
def worker(mode,w,host_ns):
    require(mode in ('acquire','offline') and w.is_dir() and not w.is_symlink())
    current=network_state(host_ns);require(not sockets())
    e=deno_env(w,mode=='acquire');project=w/'project';exe=w/'deno';roots=project/'roots.ts'
    require(exe.is_file() and roots.is_file() and (project/'deno.json').is_file())
    args=[str(exe),'install','--entrypoint','--config','deno.json','--node-modules-dir=none','--lock','graph-v4.lock']
    if mode=='acquire':
        require(not (project/'graph-v4.lock').exists() and (w/'relay.sock').is_socket())
        ver=call([str(exe),'--version'],cwd=project,env=e,timeout=10,maxout=4096).decode().splitlines()
        require(len(ver)==3 and ver[0]=='deno 2.1.4 (stable, release, x86_64-unknown-linux-gnu)' and ver[1].startswith('v8 ') and ver[2].startswith('typescript '))
        proxy=load_proxy()
        with proxy.RelayServer(str(w/'relay.sock')) as relay:
            th=threading.Thread(target=relay.serve_forever,daemon=True);th.start()
            try:
                require(sockets()==['127.0.0.1:18731'])
                call(args+['--frozen=false','roots.ts'],cwd=project,env=e,timeout=180)
                lock=project/'graph-v4.lock';require(lock.is_file() and 0<lock.stat().st_size<=MAX_JSON)
                before=lock.read_bytes()
                info=call([str(exe),'info','--json','--config','deno.json','--lock','graph-v4.lock','roots.ts'],cwd=project,env=e,timeout=120)
                require(lock.read_bytes()==before and 0<len(info)<=MAX_JSON)
                (w/'graph-info.json').write_bytes(info)
            finally:relay.shutdown();th.join(timeout=5)
        require(not relay.failed and not sockets())
        require(network_state(host_ns)==current)
        worker_mark('acquire-ready',current)
        worker_ack('namespace-pinned')
    else:
        require(not (w/'relay.sock').exists() and (project/'graph-v4.lock').is_file())
        require(not any(k.lower().endswith('_proxy') for k in e))
        worker_mark('offline-ready',current)
        worker_ack('offline-isolated')
        require(network_state(host_ns)==current and not sockets())
        call(args+['--cached-only','--frozen=true','roots.ts'],cwd=project,env=e,timeout=120)
        worker_mark('offline-installed',current)
    require(network_state(host_ns)==current and not sockets())
    worker_mark(mode+'-done',current)
class NamespacePin:
    """Keep only a read-only namespace identity reference live across fresh unshare.
    Never call setns, never pass this FD to a worker, never reconnect its network.
    """
    def __init__(self):self.fd=None;self.netns=None
    def open_worker(self,pid,netns):
        require(self.fd is None and isinstance(pid,int) and pid>1 and re.fullmatch(r'net:\[[0-9]+\]',netns))
        status=dict((line.split(':',1)[0],line.split(':',1)[1].strip()) for line in Path('/proc/'+str(pid)+'/status').read_text().splitlines() if ':' in line)
        require(status['Uid'].split()==[str(os.getuid())]*4 and status['NoNewPrivs']=='1' and all(int(status[k],16)==0 for k in ('CapEff','CapPrm','CapBnd','CapAmb')))
        path='/proc/'+str(pid)+'/ns/net';require(os.readlink(path)==netns)
        fd=os.open(path,os.O_RDONLY|os.O_CLOEXEC)
        try:
            require(os.readlink('/proc/self/fd/'+str(fd))==netns and os.fstat(fd).st_ino==int(netns[5:-1]) and not os.get_inheritable(fd))
        except BaseException:
            os.close(fd);raise
        self.fd=fd;self.netns=netns
    def verify_and_release(self,offline_ns,host_ns):
        require(self.fd is not None and self.netns is not None)
        require(os.readlink('/proc/self/fd/'+str(self.fd))==self.netns and os.fstat(self.fd).st_ino==int(self.netns[5:-1]))
        require(offline_ns!=self.netns and offline_ns!=host_ns)
        self.close()
    def close(self):
        if self.fd is not None:
            fd=self.fd;self.fd=None;os.close(fd)
def read_mark(child,expected,host_ns,limit_seconds):
    deadline=time.monotonic()+limit_seconds;b=bytearray()
    while len(b)<4096:
        remaining=deadline-time.monotonic()
        require(remaining>0 and bool(select.select([child.stdout],[],[],remaining)[0]))
        part=os.read(child.stdout.fileno(),1);require(bool(part));b.extend(part)
        if part==b'\n':break
    require(b.endswith(b'\n'))
    val=json.loads(b)
    require(set(val)=={'mode','netns','pid','onlyLoopback','nonrootNoCaps'} and val['mode']==expected and val['onlyLoopback'] is True and val['nonrootNoCaps'] is True and isinstance(val['pid'],int) and val['pid']>1 and re.fullmatch(r'net:\[[0-9]+\]',val['netns']) and val['netns']!=host_ns)
    return val
def launch(mode,w,host_ns,pin):
    global stage
    uid=os.getuid();gid=os.getgid();require(uid>0 and gid>0)
    script='set -eu; /usr/sbin/ip link set lo up; exec /usr/bin/setpriv --reuid="$1" --regid="$2" --clear-groups --no-new-privs --inh-caps=-all --ambient-caps=-all --bounding-set=-all /usr/bin/env -i PATH=/usr/bin:/bin LC_ALL=C /usr/bin/python3 -I -B "$3" --worker "$4" "$5" "$6"'
    # Same owned timeout/unshare/capability dropping, with an exact short handshake.
    seconds='345s' if mode=='acquire' else '140s'
    args=['/usr/bin/timeout','-k','10s',seconds,'/usr/bin/sudo','-n','/usr/bin/unshare','--net','--fork','--kill-child=KILL','--','/bin/sh','-ec',script,'sh',str(uid),str(gid),str(Path(__file__).resolve()),mode,str(w),host_ns]
    child=sp.Popen(args,env=HOST_ENV,stdin=sp.PIPE,stdout=sp.PIPE,stderr=sp.DEVNULL,close_fds=True)
    try:
        stage=mode+'-worker-ready'
        ready=read_mark(child,mode+'-ready',host_ns,330 if mode=='acquire' else 12)
        if mode=='acquire':
            stage='acquire-namespace-identity-pin'
            pin.open_worker(ready['pid'],ready['netns']);ack=b'namespace-pinned\n'
        else:
            stage='offline-new-namespace-distinct'
            pin.verify_and_release(ready['netns'],host_ns);ack=b'offline-isolated\n'
            receipt['distinctLiveNamespaceVerified']=True
        child.stdin.write(ack);child.stdin.flush();child.stdin.close()
        if mode=='offline':
            stage='offline-cached-frozen-command'
            installed=read_mark(child,'offline-installed',host_ns,125);require(installed['pid']==ready['pid'] and installed['netns']==ready['netns'])
        stage=mode+'-post-namespace'
        done=read_mark(child,mode+'-done',host_ns,12);require(done['pid']==ready['pid'] and done['netns']==ready['netns'])
        require(child.wait(timeout=12)==0 and bool(select.select([child.stdout],[],[],3)[0]) and os.read(child.stdout.fileno(),1)==b'')
        return ready['netns']
    finally:
        if not child.stdin.closed:child.stdin.close()
        if child.poll() is None:
            child.terminate()
            try:child.wait(timeout=15)
            except sp.TimeoutExpired:child.kill();child.wait(timeout=5)
        child.stdout.close()
def spec_ok(s,root):
    require(isinstance(s,str) and len(s)<=2048)
    if s==root:return True
    if s.startswith('https://'):allow_https(s,NETWORK_HOSTS);return True
    if s.startswith('npm:'):return bool(re.fullmatch(r'npm:[@A-Za-z0-9_./+~:%=^*<>|-]+',s))
    if s.startswith('node:'):return bool(re.fullmatch(r'node:[A-Za-z0-9_./-]+',s))
    return False
def sri_ok(v):
    if not isinstance(v,str):return False
    m=re.fullmatch(r'(sha256|sha384|sha512)-([A-Za-z0-9+/]+={0,2})',v)
    if not m:return False
    try:b=base64.b64decode(m[2],validate=True)
    except ValueError:return False
    return len(b)=={'sha256':32,'sha384':48,'sha512':64}[m[1]]
def read_graph(w):
    global stage
    stage='graph-input-bounds'
    root=(w/'project/roots.ts').as_uri();l=(w/'project/graph-v4.lock').read_bytes();g=(w/'graph-info.json').read_bytes()
    require(0<len(l)<=MAX_JSON and 0<len(g)<=MAX_JSON)
    stage='graph-json-decode'
    lock=json.loads(l);info=json.loads(g)
    stage='graph-schema-and-roots'
    require(lock['version']=='4' and info['version']==1 and info['roots']==[root])
    stage='graph-original-root-entry'
    rem=lock['remote'];actual_root_hash=rem[URL]
    stage='graph-original-root-digest'
    require(actual_root_hash==ROOT_HASH)
    stage='graph-remote-count'
    require(0<len(rem)<=500)
    stage='graph-remote-url-and-integrity'
    for u,h in rem.items():require(spec_ok(u,root) and u.startswith('https://') and re.fullmatch('[a-f0-9]{64}',h))
    stage='graph-lock-redirects'
    redirects=lock.get('redirects',{})
    for a,b in redirects.items():require(a.startswith('https://') and b.startswith('https://') and spec_ok(a,root) and spec_ok(b,root))
    stage='graph-npm-root-pins'
    require(ROOT_NPM_A in lock['specifiers'] and ROOT_NPM_B in lock['specifiers'] and lock['specifiers'][ROOT_NPM_B]=='4.6.7')
    stage='graph-npm-package-closure'
    np=lock['npm'];pkgs=info['npmPackages'];require(0<len(np)<=250 and set(np)==set(pkgs))
    cleanpkgs={}
    for k,v in np.items():
        stage='graph-npm-package-integrity'
        x=pkgs[k];require(sri_ok(v['integrity']))
        stage='graph-npm-package-registry-name-version'
        require(x['registryUrl']=='https://registry.npmjs.org/' and re.fullmatch(r'(@[a-z0-9_.-]+/)?[a-z0-9_.-]+',x['name']) and re.fullmatch(r'\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?(?:\+[0-9A-Za-z.-]+)?',x['version']))
        stage='graph-npm-dependency-edges'
        require(isinstance(x['dependencies'],list) and all(dep in pkgs for dep in x['dependencies']))
        cleanpkgs[k]={'name':x['name'],'version':x['version'],'integrity':v['integrity'],'dependencies':sorted(x['dependencies'])}
    stage='graph-npm-resolved-root-identities'
    require(any(v['name']=='zod' and v['version']=='4.6.7' for v in cleanpkgs.values()) and any(v['name']=='@supabase/supabase-js' and v['version'].startswith('2.') for v in cleanpkgs.values()))
    stage='graph-module-count'
    mods=info['modules'];require(isinstance(mods,list) and 0<len(mods)<=1000)
    clean=[];seen=set()
    for m in mods:
        stage='graph-module-specifier'
        s=m['specifier'];require(spec_ok(s,root) and s not in seen and 'error' not in m);seen.add(s)
        edges=[]
        for d in m.get('dependencies',[]):
            stage='graph-module-resolved-edges'
            for kind in ('code','types'):
                if kind in d and d[kind] is not None:
                    item=d[kind];require(isinstance(item,dict) and 'error' not in item and spec_ok(item['specifier'],root))
                    edges.append({'kind':kind,'specifier':'roots.ts' if item['specifier']==root else item['specifier']})
            stage='graph-module-npm-edge'
            if 'npmPackage' in d:require(d['npmPackage'] in pkgs)
        stage='graph-module-npm-identity'
        if 'npmPackage' in m:require(m['npmPackage'] in pkgs)
        clean.append({'specifier':'roots.ts' if s==root else s,'kind':m.get('kind'),'edges':sorted(edges,key=lambda x:(x['kind'],x['specifier']))})
    stage='graph-module-root-presence'
    require(root in seen and (URL in seen or URL in redirects))
    stage='graph-info-redirects'
    npm_aliases={}
    npm_roots={ROOT_NPM_A:'@supabase/supabase-js',ROOT_NPM_B:'zod'}
    for a,b in info.get('redirects',{}).items():
        if a.startswith('https://'):
            # Original external-redirect guard, unchanged; no additional acquisition hosts.
            require(spec_ok(a,root) and spec_ok(b,root) and a.startswith('https://') and b.startswith('https://'))
        else:
            # deno_graph 0.86.3 records both named npm import roots as internal canonical aliases.
            # Exact roots have no subpaths; reject other sources, mixed schemes, or unknown nodes.
            stage='graph-info-npm-root-alias'
            require(a in npm_roots and spec_ok(a,root) and spec_ok(b,root) and b.startswith('npm:/'))
            name=npm_roots[a];selected=lock['specifiers'][a]
            require(isinstance(selected,str))
            package_id=name+'@'+selected
            stage='graph-info-npm-alias-lock-identity'
            require(package_id in pkgs and package_id in cleanpkgs and pkgs[package_id]['name']==name)
            require(b=='npm:/'+name+'@'+pkgs[package_id]['version'])
            stage='graph-info-npm-alias-node'
            targets=[m for m in mods if m['specifier']==b]
            require(len(targets)==1 and targets[0].get('kind')=='npm' and targets[0].get('npmPackage')==package_id and b in seen)
            npm_aliases[a]=b
        stage='graph-info-redirects'
    stage='graph-info-npm-root-alias-complete'
    require(set(npm_aliases)==set(npm_roots))
    stage='graph-proof-construction'
    return l,{'lockVersion':'4','infoVersion':1,'roots':PROOF['roots']['statements'],'originalLockRootSha256':ROOT_HASH,'lockSha256':digest(l),'rawInfoSha256':digest(g),'modules':sorted(clean,key=lambda x:x['specifier']),'remote':rem,'redirects':redirects,'npmInfoAliases':npm_aliases,'npm':cleanpkgs}
def cache_manifest(w):
    cache=w/'cache';rows=[];size=0
    require(cache.is_dir() and not cache.is_symlink())
    # Pinned DenoDir source identifies remote and npm as actual downloaded-payload roots.
    # Do not label unrelated mutable SQLite/V8/typecheck metadata as dependency payloads.
    for part in ('remote','npm'):
        folder=cache/part;require(folder.is_dir() and not folder.is_symlink())
        for p in sorted(folder.rglob('*')):
            require(not p.is_symlink())
            if p.is_dir():continue
            require(p.is_file())
            n=p.stat().st_size;size+=n;require(n<=128*1024*1024 and size<=1024*1024*1024 and len(rows)<30000)
            rows.append((str(p.relative_to(cache)),n,hashfile(p)))
    require(rows)
    return digest(json.dumps(rows,separators=(',',':')).encode()),len(rows),size
def run(w,root,out):
    pin=NamespacePin()
    try:run_inner(w,root,out,pin)
    finally:pin.close()
def run_inner(w,root,out,pin):
    global stage,out_created
    stage='original-source-root-integrity';source_check(root);receipt['sourceOriginalVerified']=True
    stage='official-deno-release-checksum';exe=binary(w);receipt['resolverArchiveVerified']=True
    for k in ('project','home','cache'):(w/k).mkdir(mode=0o700)
    (w/'project/roots.ts').write_bytes((BASE/'roots.ts').read_bytes())
    (w/'project/deno.json').write_text('{}\n')
    host_ns=os.readlink('/proc/self/ns/net')
    stage='isolated-allowlisted-dependency-acquisition'
    proxy=load_proxy()
    with proxy.HostServer(str(w/'relay.sock')) as server:
        (w/'relay.sock').chmod(0o600)
        th=threading.Thread(target=server.serve_forever,daemon=True);th.start()
        try:online_ns=launch('acquire',w,host_ns,pin)
        finally:server.shutdown();th.join(timeout=5)
    stats=server.stats.snapshot();(w/'relay.sock').unlink()
    require(stats['denied']==0 and stats['failed']==0 and all(stats['hosts'][n]>0 for n in NETWORK_HOSTS) and stats['bytes']>0)
    receipt.update(allowlistedAcquisition=True,relayClosed=True,dependencyHosts=2,officialResolverVersion='2.1.4')
    stage='graph-lock-source-integrity'
    lock,graph=read_graph(w);receipt.update(originalEsmRootShaVerified=True,graphV4=True,remoteModules=len(graph['remote']),npmPackages=len(graph['npm']),npmInternalAliasesVerified=len(graph['npmInfoAliases']))
    stage='cache-payload-manifest-before'
    before,n,size=cache_manifest(w)
    stage='new-isolated-offline-frozen-graph'
    require(not (w/'relay.sock').exists());offline_ns=launch('offline',w,host_ns,pin)
    stage='offline-frozen-lock-bytes'
    require(offline_ns!=online_ns and pin.fd is None and (w/'project/graph-v4.lock').read_bytes()==lock)
    stage='cache-payload-manifest-after'
    require(cache_manifest(w)==(before,n,size))
    source_check(root)
    receipt.update(offlineCachedFrozenVerified=True,cacheManifestUnchanged=True,sourceOriginalUnchanged=True,cacheFiles=n,cacheBytes=size,cacheManifestSha256=before,cachePayloadRoots=['remote','npm'],lockSha256=digest(lock),rawGraphSha256=graph['rawInfoSha256'])
    graph['cacheManifestSha256']=before;graph['cacheFiles']=n;graph['cacheBytes']=size;graph['cachePayloadRoots']=['remote','npm']
    stage='bounded-proof-artifact'
    proof=(json.dumps(graph,sort_keys=True,indent=2)+'\n').encode()
    require(len(lock)<=MAX_JSON and len(proof)<=MAX_JSON and not out.exists())
    out.mkdir(mode=0o700);out_created=True;(out/'graph-v4.lock').write_bytes(lock);(out/'graph-proof.json').write_bytes(proof)
    receipt['graphProofSha256']=digest(proof);receipt['passed']=True
def interrupted(*_):raise RuntimeError('interrupted')
if __name__=='__main__':
    os.umask(0o077)
    if len(sys.argv)==5 and sys.argv[1]=='--worker':
        worker(sys.argv[2],Path(sys.argv[3]),sys.argv[4]);sys.exit(0)
    signal.signal(signal.SIGTERM,interrupted);signal.signal(signal.SIGINT,interrupted)
    wd=None;out=None
    try:
        require(len(sys.argv)==1 and os.environ.get('GITHUB_ACTIONS')=='true' and os.environ.get('RUNNER_ENVIRONMENT')=='github-hosted' and os.environ.get('GITHUB_REPOSITORY')=='apphypou/hypou' and os.environ.get('GITHUB_REF')=='refs/heads/kmp-native/j20-apple-qa' and os.environ.get('RUNNER_OS')=='Linux' and os.environ.get('RUNNER_ARCH')=='X64' and os.environ.get('GITHUB_RUN_ATTEMPT')=='1')
        repo=BASE.parents[2];require((repo/'.git').is_dir())
        out=Path(os.environ['RUNNER_TEMP'])/'hypou-dependency-graph-proof'
        require(not out.exists() and not (Path(os.environ['RUNNER_TEMP'])/'hypou-dependency-graph-receipt.json').exists())
        with tempfile.TemporaryDirectory(prefix='hypou-deno-deps-') as wd:run(Path(wd),repo,out)
        require(not Path(wd).exists())
    except Exception as exc:
        receipt['passed']=False;receipt['failureClass']=type(exc).__name__ if type(exc).__name__ in ('RuntimeError','TimeoutExpired','OSError','KeyError','ValueError','JSONDecodeError') else 'OtherError'
    finally:
        good=wd is None or not Path(wd).exists()
        if not receipt['passed'] and out_created and out is not None and out.exists():
            try:shutil.rmtree(out)
            except OSError:good=False
        receipt['cleanup']=good;receipt['stage']=stage
        print(json.dumps(receipt,sort_keys=True))
        result=Path(os.environ['RUNNER_TEMP'])/'hypou-dependency-graph-receipt.json'
        with result.open('x') as f:json.dump(receipt,f)
        sys.exit(0 if receipt['passed'] and good else 1)
