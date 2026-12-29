"""Fixed synthetic AccountHttp TLS fixture. Source-only; no backend or credentials."""
from __future__ import annotations
import hashlib, http.server, json, os, pathlib, re, ssl, subprocess, sys

CASES=("trusted","wrong-dns","foreign-ca","non-localhost")
KEY="sb_publishable_hypou_isolated_transport_v1"
EMAIL="hypou-qa-inert@example.com"
PASSWORD="NonCredentialFixtureOnly123"
FILES={"ca-b.pem","ca-c.pem","ca-b.der"}|{case+suffix for case in CASES for suffix in (".pem",".key")}
ENV={"PATH":"/usr/sbin:/usr/bin:/sbin:/bin","LC_ALL":"C"}
def require(ok):
    if not ok: raise RuntimeError("synthetic-account-tls")
def openssl(*args):
    p=subprocess.run(["/usr/bin/openssl",*map(str,args)],env=ENV,stdin=subprocess.DEVNULL,
                     stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=20,check=False)
    require(p.returncode==0)
    return p.stdout
def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()
def bundle_check(w):
    require(w.is_dir() and not w.is_symlink() and w.stat().st_uid==os.getuid()
            and w.stat().st_mode&0o077==0 and {p.name for p in w.iterdir()}==FILES)
    for p in w.iterdir():
        require(p.is_file() and not p.is_symlink() and p.stat().st_uid==os.getuid()
                and p.stat().st_mode&0o077==0 and 100<p.stat().st_size<8192)
    require(openssl("x509","-in",w/"ca-b.pem","-outform","DER")== (w/"ca-b.der").read_bytes())
    require(openssl("x509","-in",w/"ca-c.pem","-outform","DER")!=(w/"ca-b.der").read_bytes())
    for case,ca,san,option,value in definitions():
        openssl("verify","-purpose","sslserver",option,value,"-CAfile",w/(ca+".pem"),w/(case+".pem"))
    return digest(w/"ca-b.der")
def definitions():
    return (
        ("trusted","ca-b","DNS:localhost","-verify_hostname","localhost"),
        ("wrong-dns","ca-b","DNS:wrong.invalid","-verify_hostname","wrong.invalid"),
        ("foreign-ca","ca-c","DNS:localhost","-verify_hostname","localhost"),
        ("non-localhost","ca-b","IP:127.0.0.1","-verify_ip","127.0.0.1"),
    )
def generate(w):
    os.umask(0o077)
    require(w.is_dir() and not w.is_symlink() and w.stat().st_uid==os.getuid()
            and w.stat().st_mode&0o077==0 and not list(w.iterdir()))
    for ca,label in (("ca-b","Account TLS isolated QA B"),("ca-c","Account TLS isolated foreign C")):
        openssl("req","-x509","-newkey","rsa:2048","-nodes","-sha256","-days","1",
                "-subj","/CN="+label,"-addext","basicConstraints=critical,CA:TRUE,pathlen:0",
                "-addext","keyUsage=critical,keyCertSign,cRLSign","-keyout",w/(ca+".key"),"-out",w/(ca+".pem"))
    openssl("x509","-in",w/"ca-b.pem","-outform","DER","-out",w/"ca-b.der")
    for idx,(case,ca,san,option,value) in enumerate(definitions(),1):
        leaf=w/(case+".pem"); key=w/(case+".key"); csr=w/"leaf.csr"; ext=w/"leaf-ext.cnf"
        openssl("req","-new","-newkey","rsa:2048","-nodes","-sha256","-subj","/CN="+value,"-keyout",key,"-out",csr)
        ext.write_text("[leaf]\nbasicConstraints=critical,CA:FALSE\nkeyUsage=critical,digitalSignature,keyEncipherment\nextendedKeyUsage=serverAuth\nsubjectAltName="+san+"\n")
        openssl("x509","-req","-in",csr,"-CA",w/(ca+".pem"),"-CAkey",w/(ca+".key"),
                "-set_serial",str(idx),"-out",leaf,"-days","1","-sha256","-extfile",ext,"-extensions","leaf")
        csr.unlink(); ext.unlink()
    (w/"ca-b.key").unlink();(w/"ca-c.key").unlink()
    bundle_check(w)
def unique_object(pairs):
    result={}
    for k,v in pairs:
        if k in result: raise ValueError("duplicate")
        result[k]=v
    return result
def accept_request(path,headers,body):
    # Only this never-seeded synthetic request. No bearer, cookie, redirect or auth success.
    if (path!="/auth/v1/token?grant_type=password"
        or headers.get_all("Host")!=["localhost:8443"]
        or headers.get_all("apikey")!=[KEY]
        or headers.get_all("Cache-Control")!=["no-store"]
        or headers.get_all("Content-Type") not in (["application/json"],["application/json; charset=UTF-8"])
        or any(headers.get(k) is not None for k in ("Authorization","Cookie","Prefer","Transfer-Encoding"))):
        return False
    try:
        data=json.loads(body.decode("utf-8"),object_pairs_hook=unique_object)
        return data=={"email":EMAIL,"password":PASSWORD}
    except (ValueError,UnicodeError):
        return False
def serve(case,w,out):
    os.umask(0o077)
    require(case in CASES and out.is_dir() and not out.is_symlink() and not list(out.iterdir()))
    bundle_check(w)
    def mark(name,once=False):
        p=out/name
        try:
            fd=os.open(p,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
        except FileExistsError:
            if once: return False
            return True
        with os.fdopen(fd,"wb") as f: f.write(b"1\n")
        return True
    class Handler(http.server.BaseHTTPRequestHandler):
        protocol_version="HTTP/1.0"
        def log_message(self,*_): pass
        def parse_request(self):
            if not mark("http-seen",once=True):
                mark("unexpected-http");self.close_connection=True;return False
            ok=super().parse_request()
            if not ok or self.command!="POST":
                mark("unexpected-http");self.close_connection=True;return False
            return True
        def send_error(self,*args,**kwargs):
            mark("unexpected-http")
            return super().send_error(*args,**kwargs)
        def reject(self):
            mark("unexpected-http")
            self.send_error(400)
        do_GET=do_HEAD=do_PUT=do_PATCH=do_DELETE=do_OPTIONS=do_CONNECT=do_TRACE=reject
        def do_POST(self):
            if case!="trusted": self.reject();return
            lengths=self.headers.get_all("Content-Length")
            if not lengths or len(lengths)!=1 or not re.fullmatch(r"[1-9][0-9]{0,2}",lengths[0]) or int(lengths[0])>512:
                self.reject();return
            body=self.rfile.read(int(lengths[0]))
            if not accept_request(self.path,self.headers,body) or not mark("accepted",once=True):
                self.reject();return
            data=b'{"error_code":"invalid_credentials"}'
            self.send_response(401)
            self.send_header("Content-Type","application/json")
            self.send_header("Content-Length",str(len(data)))
            self.send_header("Cache-Control","no-store")
            self.end_headers();self.wfile.write(data)
    context=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.minimum_version=ssl.TLSVersion.TLSv1_2
    context.load_cert_chain(w/(case+".pem"),w/(case+".key"))
    class Server(http.server.HTTPServer):
        allow_reuse_address=False
        def get_request(self):
            raw,addr=super().get_request()
            raw.settimeout(6)
            mark("tcp-seen")
            try: return context.wrap_socket(raw,server_side=True),addr
            except OSError: raw.close();raise
        def handle_error(self,*_): mark("server-error")
    with Server(("127.0.0.1",8443),Handler) as server:
        server.timeout=.25
        mark("ready")
        while not (out/"stop").exists(): server.handle_request()
if __name__=="__main__":
    if len(sys.argv)==3 and sys.argv[1]=="generate": generate(pathlib.Path(sys.argv[2]))
    elif len(sys.argv)==5 and sys.argv[1]=="serve": serve(sys.argv[2],pathlib.Path(sys.argv[3]),pathlib.Path(sys.argv[4]))
    else: raise RuntimeError("synthetic-account-tls")
