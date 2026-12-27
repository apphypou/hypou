"""Pure platform QA oracle. Inject a reviewed fixture transport; no network or CLI here."""
from dataclasses import dataclass
from typing import Protocol
import re
from uuid import UUID

class Hold(Exception):
    pass

def require(condition, code):
    if not condition:
        raise Hold(code)

def user_id(value):
    try:
        return isinstance(value, str) and str(UUID(value)) == value
    except (ValueError, TypeError, AttributeError):
        return False

@dataclass(frozen=True, repr=False)
class Fixture:
    address: str
    password: str
    replacement: str
    def check(self):
        require(bool(re.fullmatch(r'hypou-qa-[ab]-[0-9a-f]{24}@example\.com',self.address)),'fixture_address')
        require(all(isinstance(x,str) and 16<=len(x)<=128 and x.isascii() and x.isprintable() for x in (self.password,self.replacement)),'fixture_password')
        require(self.password!=self.replacement,'fixture_distinct_password')

class Transport(Protocol):
    def auth(self, method, path, body=None, bearer=None):
        """Return (status, parsed json-or-None); implementation restricted to owned GoTrue peer."""
    def mail(self):
        """Return all exact Mailpit fixture message summaries; no implicit filtering."""
    def detail(self, message_id):
        """Return exact selected message detail from owned local sink."""
    def pause(self):
        """Bounded one-second wait; no retries for auth writes."""

def good(t,method,path,body=None,bearer=None):
    status,j=t.auth(method,path,body,bearer)
    expected={('POST','/signup'):{200},('POST','/verify'):{200},
              ('POST','/token?grant_type=password'):{200},('GET','/user'):{200},
              ('POST','/logout?scope=global'):{204},('POST','/recover'):{200},
              ('PUT','/user'):{200}}[(method,path)]
    require(status in expected,'auth_status')
    return j

def exact_mail(t, fixture, purpose, prior):
    pattern=re.compile(r'HYPOU QA '+re.escape(purpose)+r' ([0-9]{6})')
    for _ in range(20):
        rows=t.mail()
        require(isinstance(rows,list) and len(rows)<=4,'mail_count_bound')
        ids=[m.get('ID') for m in rows]
        require(all(isinstance(i,str) and re.fullmatch(r'[A-Za-z0-9_-]{1,128}',i) for i in ids),'mail_id')
        require(len(set(ids))==len(ids) and prior<=set(ids),'mail_history')
        fresh=[m for m in rows if m['ID'] not in prior]
        require(len(fresh)<=1,'unexpected_delivery')
        if not fresh:
            t.pause()
            continue
        def check(m):
            subject=m.get('Subject')
            code=pattern.fullmatch(subject) if isinstance(subject,str) else None
            require(code is not None and [x.get('Address') for x in m.get('To',[])]==[fixture.address],'mail_envelope')
            return code.group(1)
        m=fresh[0];code=check(m)
        details=t.detail(m['ID'])
        require(details.get('ID')==m['ID'],'mail_identity')
        require(check(details)==code,'mail_otp')
        prior.add(m['ID'])
        return code
    raise Hold('mail_not_received')

def owner(raw,f,expected=None):
    require(isinstance(raw,dict) and raw.get('email')==f.address and user_id(raw.get('id')),'auth_owner')
    if expected is not None:
        require(raw['id']==expected,'auth_owner')
    return raw['id']

def session(raw,f,expected):
    require(isinstance(raw,dict) and isinstance(raw.get('user'),dict),'auth_session')
    owner(raw['user'],f,expected)
    for k in ('access_token','refresh_token'):
        require(isinstance(raw.get(k),str) and 1<=len(raw[k])<=16384,'auth_session')
    require(type(raw.get('expires_in')) is int and 0<raw['expires_in']<=300,'auth_lifetime')
    return raw['access_token']

def confirm(t,f,uid,token):
    owner(good(t,'GET','/user',bearer=token),f,uid)

def logout(t,token):
    good(t,'POST','/logout?scope=global',bearer=token)

def login(t,f,uid,password):
    tok=session(good(t,'POST','/token?grant_type=password',{'email':f.address,'password':password}),f,uid)
    confirm(t,f,uid,tok)
    logout(t,tok)

def run(t, fixtures):
    require(len(fixtures)==2,'fixture_count')
    for f in fixtures: f.check()
    require(len({f.address for f in fixtures})==2,'fixture_distinct_address')
    require(t.mail()==[],'mail_not_blank')
    seen=set();prior=set();results=[]
    for f in fixtures:
        raw=good(t,'POST','/signup',{'email':f.address,'password':f.password})
        uid=owner(raw,f)
        require(uid not in seen and not raw.get('access_token') and not raw.get('refresh_token') and bool(raw.get('identities')),'signup_requires_otp')
        seen.add(uid)
        code=exact_mail(t,f,'signup',prior)
        tok=session(good(t,'POST','/verify',{'email':f.address,'type':'signup','token':code}),f,uid)
        del code
        confirm(t,f,uid,tok)
        logout(t,tok); del tok
        login(t,f,uid,f.password)
        good(t,'POST','/recover',{'email':f.address})
        code=exact_mail(t,f,'recovery',prior)
        tok=session(good(t,'POST','/verify',{'email':f.address,'type':'recovery','token':code}),f,uid)
        del code
        owner(good(t,'PUT','/user',{'password':f.replacement},tok),f,uid)
        logout(t,tok); del tok
        login(t,f,uid,f.replacement)
        results.append({'signupRequiresOTP':True,'signupOTPVerified':True,'originalPasswordLogin':True,'globalLogoutAcknowledged':True,'recoveryOTPVerified':True,'replacementPasswordLogin':True,'ownerReadbackVerified':True})
    rows=t.mail()
    require(isinstance(rows,list) and len(rows)==4 and {x.get('ID') for x in rows}==prior,'final_mail_count')
    return {'gate':'auth-mail-platform-scenario','accounts':results,'distinctOwners':len(seen),'observedLocalMessageCount':len(prior),'hypouAppSchemaTested':False,'iosUiTested':False,'externalProviderTested':False,'networkExecutionAttested':False}
