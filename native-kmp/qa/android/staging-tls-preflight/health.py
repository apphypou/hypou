"""One inert loopback TLS endpoint; no app handler, credentials or network client."""
import http.server
import json
import os
import pathlib
import re
import ssl
import sys

work = pathlib.Path(sys.argv[1])
nonce = sys.argv[2]
assert re.fullmatch(r"[a-f0-9]{32}", nonce)
def mark(name,once=False):
    p=work/name
    try:
        fd=os.open(p,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
    except FileExistsError:
        return not once
    with os.fdopen(fd,"wb") as f: f.write(b"1\n")
    return True
class Health(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.0"
    def log_message(self, *_):
        pass
    def parse_request(self):
        if not mark("http-seen",once=True):
            mark("unexpected-http");self.close_connection=True;return False
        ok=super().parse_request()
        if not ok or self.command!="GET":
            mark("unexpected-http");self.close_connection=True;return False
        return True
    def send_error(self,*args,**kwargs):
        mark("unexpected-http")
        return super().send_error(*args,**kwargs)
    def reject(self):
        mark("unexpected-http")
        self.send_error(400)
    do_POST=do_HEAD=do_PUT=do_PATCH=do_DELETE=do_OPTIONS=do_CONNECT=do_TRACE=reject
    def do_GET(self):
        if (self.path != "/qa-health/" + nonce
            or self.headers.get_all("Host") != ["localhost:8443"]
            or self.headers.get_all("Accept") != ["application/json"]
            or any(self.headers.get(k) is not None for k in ("Authorization","Cookie","apikey","Content-Length","Transfer-Encoding"))):
            self.reject()
            return
        body = json.dumps({"scope":"hypou-android-tls-preflight","nonce":nonce}, separators=(",",":")).encode()
        # Only one legitimate GET is expected after both TLS rejection tests.
        try:
            fd = os.open(work/"health-received", os.O_WRONLY|os.O_CREAT|os.O_EXCL, 0o600)
        except FileExistsError:
            self.reject()
            return
        os.write(fd, b"1\n"); os.close(fd)
        self.send_response(200)
        self.send_header("Content-Type","application/json")
        self.send_header("Content-Length",str(len(body)))
        self.send_header("Cache-Control","no-store")
        self.end_headers()
        self.wfile.write(body)

class Server(http.server.HTTPServer):
    allow_reuse_address = False
    def get_request(self):
        raw,addr=super().get_request()
        raw.settimeout(6)
        count=work/"tcp-count"
        prior=count.read_bytes() if count.exists() else b""
        if prior not in (b"",b"1\n",b"1\n"*2):
            mark("server-error");raw.close();raise OSError("unexpected TLS connection")
        with count.open("ab") as f: f.write(b"1\n")
        try: return config.wrap_socket(raw,server_side=True),addr
        except OSError: raw.close();raise
    def handle_error(self,*_): mark("server-error")

assert len(sys.argv)==3
config=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
config.minimum_version=ssl.TLSVersion.TLSv1_2
config.load_cert_chain(work/"leaf.pem",work/"leaf.key")
with Server(("127.0.0.1",8443), Health) as server:
    (work/"health-ready").touch()
    server.timeout=.25
    while not (work/"health-stop").exists(): server.handle_request()
