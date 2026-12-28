"""Disposable dependency-fetch relay. Only the two fixed public HTTPS hostnames are admitted."""
import re,socket,socketserver,select,threading,time
HOSTS=frozenset(('esm.sh','registry.npmjs.org'))
MAX_HEADER=8192
MAX_TUNNEL=96*1024*1024
MAX_ALL=512*1024*1024
def connect_host(raw):
    if len(raw)>MAX_HEADER or not raw.endswith(b'\r\n\r\n'):raise ValueError('invalid-connect')
    lines=raw[:-4].decode('ascii',errors='strict').split('\r\n')
    m=re.fullmatch(r'CONNECT (esm\.sh|registry\.npmjs\.org):443 HTTP/1\.[01]',lines[0])
    if not m or m.group(1) not in HOSTS:raise ValueError('unadmitted-connect')
    for line in lines[1:]:
        if not re.fullmatch(r'[A-Za-z0-9-]+:[\t -~]*',line):raise ValueError('invalid-header')
        if line.split(':',1)[0].lower() in ('proxy-authorization','authorization'):raise ValueError('credential-header')
    return m.group(1)
def pipe(a,b,count=None):
    deadline=time.monotonic()+120; total=0
    active=[a,b]
    while active and time.monotonic()<deadline:
        readable,_,_=select.select(active,[],[],3)
        for src in readable:
            dst=b if src is a else a
            data=src.recv(65536)
            if not data:
                active.remove(src)
                try:dst.shutdown(socket.SHUT_WR)
                except OSError:pass
                continue
            total+=len(data)
            if total>MAX_TUNNEL:raise ValueError('connection-budget')
            if count:count(len(data))
            dst.sendall(data)
    if active:raise TimeoutError('tunnel-deadline')
class Stats:
    def __init__(self):
        self.mu=threading.Lock();self.allowed=0;self.denied=0;self.failed=0;self.bytes=0;self.by_host={n:0 for n in HOSTS}
    def add(self,k,n=1):
        with self.mu:
            setattr(self,k,getattr(self,k)+n)
            if self.bytes>MAX_ALL:raise ValueError('aggregate-budget')
    def admit(self,host):
        with self.mu:self.allowed+=1;self.by_host[host]+=1
    def snapshot(self):
        with self.mu:return dict(allowed=self.allowed,denied=self.denied,failed=self.failed,bytes=self.bytes,hosts=dict(self.by_host))
class HostHandler(socketserver.BaseRequestHandler):
    def handle(self):
        with self.server.slots:
            src=self.request;src.settimeout(10);h=b''
            try:
                while not h.endswith(b'\r\n\r\n'):
                    if len(h)>=MAX_HEADER:raise ValueError('header-budget')
                    more=src.recv(1)
                    if not more:raise ValueError('closed-connect')
                    h+=more
                name=connect_host(h)
            except (ValueError,UnicodeDecodeError,OSError):
                self.server.stats.add('denied')
                try:src.sendall(b'HTTP/1.1 403 Forbidden\r\nConnection: close\r\n\r\n')
                except OSError:pass
                return
            try:
                with socket.create_connection((name,443),timeout=10) as dst:
                    dst.settimeout(10);self.server.stats.admit(name)
                    src.sendall(b'HTTP/1.1 200 Connection Established\r\n\r\n')
                    pipe(src,dst,lambda n:self.server.stats.add('bytes',n))
            except (OSError,ValueError,TimeoutError):
                self.server.stats.add('failed')
class HostServer(socketserver.ThreadingMixIn,socketserver.UnixStreamServer):
    daemon_threads=False;block_on_close=True
    def __init__(self,path):
        self.stats=Stats();self.slots=threading.BoundedSemaphore(12)
        super().__init__(path,HostHandler)
    def handle_error(self,request,client_address):
        self.stats.add('failed') # no raw exception details or request data
class RelayHandler(socketserver.BaseRequestHandler):
    def handle(self):
        with self.server.slots:
            self.request.settimeout(10)
            try:
                with socket.socket(socket.AF_UNIX,socket.SOCK_STREAM) as s:
                    s.settimeout(10);s.connect(self.server.path)
                    pipe(self.request,s)
            except (OSError,ValueError,TimeoutError):
                self.server.failed=True
class RelayServer(socketserver.ThreadingMixIn,socketserver.TCPServer):
    daemon_threads=False;block_on_close=True;allow_reuse_address=False
    def __init__(self,path):
        self.path=path;self.slots=threading.BoundedSemaphore(12);self.failed=False
        super().__init__(('127.0.0.1',18731),RelayHandler)
    def handle_error(self,request,client_address):self.failed=True
