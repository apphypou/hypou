"""No DB, app handler, credentials/provider, or host-published ports. Synthetic local TLS only."""
import hashlib,json,os,re,secrets,signal,subprocess as sp,sys,tempfile,time
from pathlib import Path
base=Path(__file__).resolve().parent
env={'PATH':'/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin','LC_ALL':'C'}
proof=json.loads((base/'provenance.json').read_bytes())
image=proof['image']['index']
# Pull the exact architecture-specific manifest, not a mutable tag.
pin='ghcr.io/supabase/cli/edge-runtime@'+proof['image']['linuxAmd64']
name='hp-edge-tls-'+secrets.token_hex(8)
stage='init'; owned=False
receipt={'scope':'synthetic-edge-tls-no-app','appHandler':False,'appleTransport':False,'db':False,'provider':False,'globalTrustChanged':False,'passed':False,'cleanup':False}
def require(ok):
    if not ok:raise RuntimeError('precondition')
def call(args,*,data=None,timeout=20):
    r=sp.run(args,input=data,env=env,capture_output=True,timeout=timeout)
    require(r.returncode==0)
    return r.stdout
def dock(*args,**kw):
    return call(['docker','--host','unix:///var/run/docker.sock',*args],**kw)
def text(*args,**kw):return dock(*args,**kw).decode().strip()
def namespace(pid):
    net=['sudo','-n','nsenter','-t',str(pid),'-n','--']
    links=json.loads(call(net+['ip','-j','link']))
    require([r['ifname'] for r in links]==['lo'] and 'UP' in links[0]['flags'])
    for af in ('-4','-6'):
        for row in json.loads(call(net+['ip','-j',af,'route','show','table','all'])):
            require(row.get('dev')=='lo' and row.get('dst') not in ('default','0.0.0.0/0','::/0'))
    require(call(['sudo','-n','readlink','/proc/'+str(pid)+'/ns/net']).decode().strip()!=os.readlink('/proc/self/ns/net'))
    return net
def sockets(net):
    rows=call(net+['ss','-H','-lnt']).decode().splitlines()
    return [r.split()[3] for r in rows]
def pki(w):
    # The CA private key stays in this private temporary directory and is never copied into the container.
    ca=w/'ca.pem';cakey=w/'ca.key';leaf=w/'leaf.pem';leafkey=w/'leaf.key';req=w/'leaf.csr';ext=w/'leaf-ext.cnf'
    openssl='/usr/bin/openssl'
    cmd=[openssl,'req','-x509','-newkey','rsa:2048','-nodes','-sha256','-days','1','-subj','/CN=Hypou isolated synthetic fixture CA','-addext','basicConstraints=critical,CA:TRUE,pathlen:0','-addext','keyUsage=critical,keyCertSign,cRLSign','-keyout',str(cakey),'-out',str(ca)]
    call(cmd,timeout=15)
    call([openssl,'req','-new','-newkey','rsa:2048','-nodes','-sha256','-subj','/CN=hypou-stage.test','-keyout',str(leafkey),'-out',str(req)],timeout=15)
    ext.write_text('[leaf]\nbasicConstraints=critical,CA:FALSE\nkeyUsage=critical,digitalSignature,keyEncipherment\nextendedKeyUsage=serverAuth\nsubjectAltName=DNS:hypou-stage.test\n')
    call([openssl,'x509','-req','-in',str(req),'-CA',str(ca),'-CAkey',str(cakey),'-set_serial','0x'+secrets.token_hex(16),'-out',str(leaf),'-days','1','-sha256','-extfile',str(ext),'-extensions','leaf'])
    require(call([openssl,'verify','-purpose','sslserver','-verify_hostname','hypou-stage.test','-CAfile',str(ca),str(leaf)]).decode().endswith(': OK\n'))
    require(all(f.is_file() and not f.is_symlink() and 0<f.stat().st_size<8192 for f in (ca,leaf,leafkey,cakey)))
    require((cakey.stat().st_mode&0o077)==0 and (leafkey.stat().st_mode&0o077)==0)
    cakey.unlink();req.unlink();ext.unlink()
    return ca,leaf,leafkey
def run(w):
    global stage,owned
    stage='pinned-linux-amd64-image-pull'
    dock('pull','--platform','linux/amd64',pin,timeout=150)
    stage='pinned-image-config'
    im=json.loads(dock('image','inspect',pin))[0]; c=im['Config']
    require(pin in im['RepoDigests'] and im['Os']=='linux' and im['Architecture']=='amd64' and im['Id']==proof['image']['config'])
    require(c['Entrypoint']==proof['image']['entrypoint'] and c.get('Cmd') is None and c.get('User','')=='' and c.get('WorkingDir','')=='' and not c.get('Volumes') and c['Env']==proof['image']['env'])
    receipt.update(imageDigestVerified=True,imageReleaseVersion='1.83.0')
    stage='ephemeral-local-ca'
    ca,leaf,leafkey=pki(w)
    receipt['leafVerifiedForLocalHost']=True
    # The declared entrypoint is the exact registry-pinned official runtime; wrapper shell
    # only holds the already read-only/nonroot isolated container until files are staged.
    ep=c['Entrypoint'][0];require(ep=='/bin/.edge-runtime-wrapped')
    process_env={'HOME':'/work','DENO_DIR':'/work/deno','DENO_TLS_CA_STORE':'system','SSL_CERT_FILE':'/work/ca.pem','OTEL_SDK_DISABLED':'true'}
    ef=w/'runtime.env';ef.write_text(''.join(k+'='+v+'\n' for k,v in process_env.items()))
    wrapper='''set -eu
umask 077
apps=$(/bin/busybox --list)
for wanted in mkdir sha256sum sleep; do
  found=false
  for app in $apps; do
    if [ "$app" = "$wanted" ]; then found=true; fi
  done
  [ "$found" = true ] || exit 42
done
n=0
while [ ! -f /work/ready ]; do
  n=$((n+1))
  [ "$n" -lt 90 ] || exit 41
  /bin/busybox sleep 1
done
exec /bin/.edge-runtime-wrapped start --ip 127.0.0.1 --port 9000 --tls=8443 --key /work/leaf.key --cert /work/leaf.pem --main-service=/work/main
'''
    tmpfs='rw,noexec,nosuid,nodev,size=64m,uid=65534,gid=65534,mode=0700'
    stage='isolated-container-create'
    owned=True
    cid=text('create','--pull=never','--platform','linux/amd64','--name',name,'--label','hypou.qa='+name,
      '--network','none','--dns','127.0.0.1','--add-host','hypou-stage.test:127.0.0.1','--user','65534:65534',
      '--log-driver','none','--cap-drop','ALL','--security-opt','no-new-privileges','--read-only','--ipc','private','--cgroupns','private',
      '--init=false','--no-healthcheck','--pids-limit','64','--memory','1g','--memory-swap','1g','--env-file',str(ef),
      '--tmpfs','/work:'+tmpfs,'--tmpfs','/tmp:'+tmpfs,'--entrypoint','/bin/sh',pin,'-ec',wrapper)
    ef.unlink(); require(re.fullmatch('[a-f0-9]{64}',cid))
    stage='isolated-container-config'
    d=json.loads(dock('inspect',cid))[0];h=d['HostConfig'];c=d['Config']
    require(d['Image']==im['Id'] and d['Name']=='/'+name and c['Labels']['hypou.qa']==name and c['User']=='65534:65534' and c['Entrypoint']==['/bin/sh'] and c['Cmd']==['-ec',wrapper])
    require(h['NetworkMode']=='none' and h['ReadonlyRootfs'] and h['CapDrop']==['ALL'] and not h.get('CapAdd') and h['SecurityOpt'] in (['no-new-privileges'],['no-new-privileges=true']) and not h.get('Privileged') and not h.get('Devices') and not h.get('DeviceRequests') and not h.get('VolumesFrom') and not h.get('PortBindings') and not h.get('PublishAllPorts') and not h.get('Binds'))
    require(h['Memory']==1073741824 and h['MemorySwap']==1073741824 and h['PidsLimit']==64 and h['IpcMode']=='private' and h['CgroupnsMode']=='private' and not h.get('PidMode') and h.get('Init') is False and h['LogConfig']['Type']=='none' and c['Healthcheck']['Test']==['NONE'])
    require(h['ExtraHosts']==['hypou-stage.test:127.0.0.1'] and h['Dns']==['127.0.0.1'])
    require(set(h['Tmpfs'])=={'/work','/tmp'} and all(set(v.split(','))==set(tmpfs.split(',')) for v in h['Tmpfs'].values()) and all(m['Type']=='tmpfs' for m in d.get('Mounts',[])))
    pairs=[v.split('=',1) for v in c['Env']];sourceenv=dict(v.split('=',1) for v in proof['image']['env'])
    require(len(dict(pairs))==len(pairs) and dict(pairs)==sourceenv|process_env)
    stage='isolated-container-start'
    dock('start',cid)
    pid=int(text('inspect','-f','{{.State.Pid}}',cid));require(pid>1)
    net=namespace(pid);require(not sockets(net))
    receipt['loopbackOnly']=True
    stage='required-local-busybox-applets'
    require({'mkdir','sha256sum','sleep'}<=set(text('exec',cid,'/bin/busybox','--list').splitlines()))
    stage='official-entrypoint-version-call'
    ver=dock('exec',cid,ep,'--version',timeout=10)
    stage='official-entrypoint-version-contract'
    # Release version belongs to the exact pinned image. The upstream CLI embeds
    # its own Cargo crate version and Deno build version, not the release tag.
    require(ver==b'edge-runtime 0.1.0\ndeno 2.1.4 (release, x86_64-unknown-linux-gnu)\n')
    receipt.update(runtimeVersionVerified=True,cliCrateVersion='0.1.0',denoVersion='2.1.4',cliBuildProfile='release',cliBuildTarget='x86_64-unknown-linux-gnu')
    stage='stage-local-files'
    # Existing nonroot shell is a local fixture bootstrap, not a different runtime.
    text('exec',cid,'/bin/sh','-ec','umask 077; /bin/busybox mkdir /work/main')
    payloads={'/work/ca.pem':ca.read_bytes(),'/work/leaf.pem':leaf.read_bytes(),'/work/leaf.key':leafkey.read_bytes(),'/work/main/index.ts':(base/'index.ts').read_bytes()}
    for target,b in payloads.items():
        require(len(b)<=8192)
        dock('exec','-i',cid,'/bin/sh','-ec','umask 077; cat > "$1"','sh',target,data=b)
        got=text('exec',cid,'/bin/busybox','sha256sum',target).split()
        require(got==[hashlib.sha256(b).hexdigest(),target])
    # No root CA signing key or app credential inside the container.
    require(text('exec',cid,'/bin/sh','-ec','test ! -e /work/ca.key; test -r /work/main/index.ts; printf staged')=='staged')
    leafkey.unlink();leaf.unlink()
    stage='start-official-runtime'
    require(namespace(pid)==net and not sockets(net))
    text('exec',cid,'/bin/sh','-ec','umask 077; : > /work/ready')
    expected=['127.0.0.1:8443','127.0.0.1:9000']
    deadline=time.monotonic()+60
    while time.monotonic()<deadline:
        require(text('inspect','-f','{{.State.Running}}',cid)=='true')
        observed=sockets(net);require(set(observed)<=set(expected) and len(observed)==len(set(observed)))
        if sorted(observed)==expected:break
        time.sleep(1)
    else:raise RuntimeError('listeners-timeout')
    stage='loopback-tls-inbound-and-outbound'
    require(namespace(pid)==net and sorted(sockets(net))==expected)
    result=call(net+['env','-i','PATH=/usr/bin:/bin','curl','-q','--noproxy','*','--proto','=https','--cacert',str(ca),'--resolve','hypou-stage.test:8443:127.0.0.1','--max-time','10','--connect-timeout','3','--max-filesize','4096','--silent','--show-error','--fail','--request','POST','--write-out','\n%{http_code}\n','https://hypou-stage.test:8443/probe'],timeout=12)
    require(result==b'hypou-edge-tls-local-probe-v1\n200\n')
    require(namespace(pid)==net and sorted(sockets(net))==expected)
    receipt.update(inboundTlsVerified=True,outboundProcessCaVerified=True,localOnlyRoundTrip=True,passed=True)
def interrupted(*_):
    raise RuntimeError('interrupted')
if __name__=='__main__':
    signal.signal(signal.SIGTERM,interrupted)
    signal.signal(signal.SIGINT,interrupted)
    os.umask(0o077)
    wd=None
    try:
        require(len(sys.argv)==1 and os.environ.get('GITHUB_ACTIONS')=='true' and os.environ.get('RUNNER_ENVIRONMENT')=='github-hosted' and os.environ.get('GITHUB_REPOSITORY')=='apphypou/hypou' and os.environ.get('GITHUB_REF')=='refs/heads/kmp-native/j20-apple-qa' and os.environ.get('RUNNER_OS')=='Linux' and os.environ.get('RUNNER_ARCH')=='X64' and os.environ.get('GITHUB_RUN_ATTEMPT')=='1')
        with tempfile.TemporaryDirectory(prefix='hypou-edge-tls-') as wd:
            run(Path(wd))
        require(not Path(wd).exists())
    except Exception as exc:
        receipt['passed']=False
        receipt['failureClass']=type(exc).__name__ if type(exc).__name__ in ('RuntimeError','TimeoutExpired','OSError','KeyError','ValueError','JSONDecodeError','IndexError') else 'OtherError'
    finally:
        good=wd is None or not Path(wd).exists()
        if owned:
            try:
                ids=text('ps','-aq','--filter','name=^/'+name+'$','--filter','label=hypou.qa='+name).splitlines()
                if len(ids)==1:
                    dock('rm','-fv',ids[0])
                elif ids:raise RuntimeError('cleanup')
                require(not text('ps','-aq','--filter','name=^/'+name+'$'))
            except Exception:good=False
        receipt['cleanup']=good;receipt['stage']=stage
        print(json.dumps(receipt,sort_keys=True))
        out=Path(os.environ['RUNNER_TEMP'])/'hypou-edge-tls-local.json'
        with out.open('x') as f:json.dump(receipt,f)
        sys.exit(0 if receipt['passed'] and good else 1)
