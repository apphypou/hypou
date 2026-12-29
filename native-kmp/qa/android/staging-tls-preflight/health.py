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
class Health(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.0"
    def log_message(self, *_):
        pass
    def reject(self):
        (work/"unexpected-http").touch()
        self.send_error(400)
    do_POST=do_HEAD=do_PUT=do_PATCH=do_DELETE=do_OPTIONS=do_CONNECT=do_TRACE=reject
    def do_GET(self):
        if (self.path != "/qa-health/" + nonce
            or self.headers.get_all("Host") != ["localhost"]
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
        s, addr = super().get_request()
        s.settimeout(6)
        return s, addr

assert len(sys.argv)==3
with Server(("127.0.0.1",8443), Health) as server:
    config=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    config.minimum_version=ssl.TLSVersion.TLSv1_2
    config.load_cert_chain(work/"leaf.pem",work/"leaf.key")
    server.socket=config.wrap_socket(server.socket, server_side=True)
    (work/"health-ready").touch()
    server.serve_forever(poll_interval=0.2)
