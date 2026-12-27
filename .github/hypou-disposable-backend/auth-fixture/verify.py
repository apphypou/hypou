"""Run from digest-pinned J42 fixture only. Never use host netns; refuse ambiguous namespace identity."""
import contextlib, ipaddress as ip, os, re, shlex, subprocess, sys

NAMES = ('db','mail','auth')
EDGES = (('db','auth',9999),('db','mail',8025),('auth','db',5432),('auth','mail',1025))
CHAINS = ('INPUT','OUTPUT','FORWARD')
BINS = ('/usr/sbin/iptables','/usr/sbin/ip6tables')
def require(condition):
    if not condition: raise ValueError('fixture policy mismatch')
def rows(peer, chain, v4, ips, mark):
    permit=[]
    if v4:
        for src,dst,port in EDGES:
            for s,d,portflag,state in [(src,dst,'--dport','NEW,ESTABLISHED'),(dst,src,'--sport','ESTABLISHED')]:
                if not ((chain=='INPUT' and d==peer) or (chain=='OUTPUT' and s==peer)): continue
                iface='-i' if chain=='INPUT' else '-o'
                permit.append([iface,'eth0','-s',ips[s]+'/32','-d',ips[d]+'/32','-p','tcp','-m','tcp',portflag,str(port),'-m','conntrack','--ctstate',state,'-m','comment','--comment',mark,'-j','ACCEPT'])
    return permit+[['-m','comment','--comment',mark,'-j','DROP']]
def canonical(lst):
    require(len(lst)%2==0)
    pairs=list(zip(lst[::2],lst[1::2]))
    return sorted((k,','.join(sorted(v.split(','))) if k=='--ctstate' else v) for k,v in pairs)
def verify(listing,chain,expected,mark):
    obs=[shlex.split(x) for x in listing.splitlines() if x.startswith('-A ')]
    require(len(obs)>=len(expected))
    for got,want in zip(obs,expected):
        require(got[:2]==['-A',chain] and canonical(got[2:])==canonical(want))
    require(all(mark not in r for r in obs[len(expected):]))
def command(fd,bin,args):
    result=subprocess.run(['/usr/bin/nsenter','--net=/proc/self/fd/'+str(fd),'--',bin,'-w','4',*args],pass_fds=(fd,),capture_output=True,timeout=8,check=True,env={'PATH':'/usr/sbin:/usr/bin:/sbin:/bin','LC_ALL':'C'})
    return result.stdout.decode('ascii')
def run(args):
    require(len(args)==12 and args[0] in ('install','verify') and os.geteuid()==0)
    action,mark,subnet=args[:3]; require(re.fullmatch(r'hypou42a-[A-Za-z0-9]{8}',mark))
    net=ip.ip_network(subnet,strict=True)
    require(net.version==4 and net.prefixlen==29 and any(net.subnet_of(ip.ip_network(x)) for x in ('10.203.0.0/16','172.29.0.0/16','192.168.240.0/20')))
    ips={}; fds={}; seen=set()
    host=os.stat('/proc/self/ns/net')
    with contextlib.ExitStack() as stack:
        for i,peer in enumerate(NAMES):
            pid,ino,addr=args[3+i*3:6+i*3]
            require(re.fullmatch('[1-9][0-9]*',pid) and re.fullmatch('[1-9][0-9]*',ino) and addr==str(net.network_address+2+i))
            fd=os.open('/proc/'+pid+'/ns/net',os.O_RDONLY|os.O_CLOEXEC); stack.callback(os.close,fd)
            st=os.fstat(fd); identity=(st.st_dev,st.st_ino)
            require(st.st_ino==int(ino) and identity!=(host.st_dev,host.st_ino) and identity not in seen)
            seen.add(identity); fds[peer]=fd; ips[peer]=addr
        for peer in NAMES:
            for bin in BINS:
                for chain in CHAINS:
                    expected=rows(peer,chain,bin==BINS[0],ips,mark)
                    if action=='install':
                        existing=command(fds[peer],bin,['-S',chain])
                        require(mark not in existing)
                        for row in reversed(expected): command(fds[peer],bin,['-I',chain,'1',*row])
                    verify(command(fds[peer],bin,['-S',chain]),chain,expected,mark)
if __name__=='__main__':
    try: run(sys.argv[1:])
    except Exception: sys.exit('fixture namespace policy rejected')
