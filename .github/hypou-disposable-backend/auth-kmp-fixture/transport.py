"""Source-only, fixture-only transport for pinned Auth/Mailpit local QA.
Never call from host default namespace or with an externally supplied target.
The runner must first independently prove isolation; this module has no CLI.
"""
from dataclasses import dataclass, field
import http.client
import ipaddress
import json
import re
import time
from auth_scenario import Fixture, Hold, require

MAX_RESPONSE=256*1024
MAX_REQUEST=2048
AUTH_PATHS={
    ('POST','/signup'):({'email','password','data'},False),
    ('POST','/verify'):({'email','type','token'},False),
    ('POST','/token?grant_type=password'):({'email','password'},False),
    ('POST','/recover'):({'email'},False),
    ('GET','/user'):(None,True),
    ('POST','/logout?scope=global'):(None,True),
    ('PUT','/user'):({'password'},True),
}

@dataclass(frozen=True, repr=False)
class Peers:
    net:str
    auth:str
    mail:str
    client:str
    def validate(self):
        n=ipaddress.IPv4Network(self.net,strict=True)
        permitted=tuple(map(ipaddress.IPv4Network,('10.203.0.0/16','172.29.0.0/16','192.168.240.0/20')))
        require(n.prefixlen==29 and any(n.subnet_of(p) for p in permitted),'peer_subnet')
        require((self.client,self.mail,self.auth)==tuple(str(n.network_address+i) for i in (2,3,4)),'peer_addresses')

def wire(host,port,method,path,headers,body):
    """Numeric direct TCP connection as already confined by verified runner."""
    require(str(ipaddress.IPv4Address(host))==host and port in (9999,8025),'peer_numeric')
    c=http.client.HTTPConnection(host,port,timeout=4)
    try:
        c.request(method,path,body=body,headers=headers)
        require(c.sock is not None and c.sock.getpeername()[:2]==(host,port),'peer_mismatch')
        r=c.getresponse()
        require(not 300<=r.status<400,'redirect')
        ct=r.getheader('Content-Type','').split(';')[0].strip().lower()
        data=r.read(MAX_RESPONSE+1)
        require(len(data)<=MAX_RESPONSE,'response_bound')
        if not data:return r.status,None
        require(ct=='application/json','response_type')
        return r.status,json.loads(data)
    except Hold:
        raise
    except Exception:
        raise Hold('local_transport') from None
    finally:
        c.close()

@dataclass(repr=False)
class Transport:
    peers:Peers
    fixtures:tuple
    # Dependency injection exists solely so offline tests never open sockets.
    request:object=wire
    _tokens:set=field(default_factory=set,init=False,repr=False)
    _message_ids:set=field(default_factory=set,init=False,repr=False)
    _successful_signups:set=field(default_factory=set,init=False,repr=False)
    def __post_init__(self):
        self.peers.validate()
        require(len(self.fixtures)==2,'fixture_count')
        for f in self.fixtures:f.check()
        require(len({f.address for f in self.fixtures})==2,'fixture_distinct')
        self._passwords={p for f in self.fixtures for p in (f.password,f.replacement)}
        require(len(self._passwords)==4,'password_distinct')
    def auth(self,method,path,body=None,bearer=None):
        require((method,path) in AUTH_PATHS,'auth_path')
        fields,needs_token=AUTH_PATHS[method,path]
        require((body is None if fields is None else isinstance(body,dict) and set(body)==fields),'auth_body')
        require(bool(bearer)==needs_token,'auth_bearer_shape')
        if needs_token:
            require(isinstance(bearer,str) and bearer in self._tokens and len(bearer)<=16384 and re.fullmatch(r'[A-Za-z0-9_.-]+',bearer),'auth_bearer_lineage')
        if path=='/signup':
            m=body['data']
            require(type(m) is dict and set(m)=={'display_name','terms_accepted'} and m['display_name']=='' and m['terms_accepted'] is True,'auth_signup_metadata')
        if body is not None:
            if 'email' in body:require(body['email'] in {f.address for f in self.fixtures},'auth_email')
            if 'password' in body:require(body['password'] in self._passwords,'auth_password')
            if 'type' in body:require(body['type'] in ('signup','recovery'),'auth_otp_purpose')
            if 'token' in body:require(isinstance(body['token'],str) and re.fullmatch('[0-9]{6}',body['token']),'auth_otp')
        headers={'Accept':'application/json','Connection':'close','Cache-Control':'no-store'}
        data=None
        if body is not None:
            headers['Content-Type']='application/json'
            data=json.dumps(body,separators=(',',':')).encode()
            require(len(data)<=MAX_REQUEST,'request_bound')
        if bearer:headers['Authorization']='Bearer '+bearer
        if path=='/recover':
            # This is the first recovery send, not a resend. No rate override or retry.
            require(body['email'] in self._successful_signups,'recover_signup_lineage')
        status,j=self.request(self.peers.auth,9999,method,path,headers,data)
        if status==200 and path=='/signup':self._successful_signups.add(body['email'])
        if status==200 and isinstance(j,dict) and 'access_token' in j:
            token=j['access_token']
            require(isinstance(token,str) and 0<len(token)<=16384 and re.fullmatch(r'[A-Za-z0-9_.-]+',token),'auth_token_shape')
            self._tokens.add(token)
        if status==204 and path=='/logout?scope=global':
            self._tokens.discard(bearer)
        return status,j
    def mail(self):
        s,j=self.request(self.peers.mail,8025,'GET','/api/v1/messages?start=0&limit=5',{'Accept':'application/json','Connection':'close'},None)
        require(s==200 and isinstance(j,dict) and type(j.get('total')) is int and type(j.get('count')) is int and j.get('start')==0,'mail_list')
        rows=j.get('messages')
        require(isinstance(rows,list) and len(rows)==j['total']==j['count']<=4,'mail_all')
        summaries=[]
        for m in rows:
            require(isinstance(m,dict),'mail_row')
            value=m.get('ID')
            require(isinstance(value,str) and re.fullmatch(r'[A-Za-z0-9_-]{1,128}',value),'mail_id')
            self._message_ids.add(value)
            summaries.append({k:m.get(k) for k in ('ID','Subject','To')})
        return summaries
    def detail(self,message_id):
        require(message_id in self._message_ids and re.fullmatch(r'[A-Za-z0-9_-]{1,128}',message_id),'mail_detail_lineage')
        status,j=self.request(self.peers.mail,8025,'GET','/api/v1/message/'+message_id,{'Accept':'application/json','Connection':'close'},None)
        require(status==200 and isinstance(j,dict) and j.get('ID')==message_id,'mail_detail')
        return {k:j.get(k) for k in ('ID','Subject','To')}
    def pause(self):time.sleep(1)
