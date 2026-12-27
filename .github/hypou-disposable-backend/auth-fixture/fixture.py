"""Owned runner glue; never accept a general endpoint or a provider credential."""
import json,os,re,secrets,stat,sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parent))
from auth_scenario import Fixture,require,run
from phase_config import allowed_recipients,digest,transition
from transport import Peers,Transport

def envfile(filename):
    rows=[x.split('=',1) for x in Path(filename).read_text().splitlines()]
    require(all(len(row)==2 for row in rows),'settings')
    d=dict(rows);require(len(d)==len(rows),'unique')
    return d

def main(args):
    op,*a=args
    if op=='seed-digest':
        print(digest(envfile(a[0])));return
    if op=='transition':
        settings,expected,image,net,auth,mail,db,target=a
        e=transition(envfile(settings),expected,Peers(net,auth,mail,db))
        env= json.loads(Path(image).read_text())[0]['Config']['Env']
        pairs=[v.split('=',1) for v in env];base=dict(pairs)
        require(len(base)==len(pairs) and set(base)=={'PATH','GOTRUE_DB_MIGRATIONS_PATH'} and not(set(e)&set(base)),'image_settings')
        with open(target,'x') as f:
            for k,v in sorted(e.items()):
                require('\n' not in v and '\r' not in v and '\x00' not in v,'env_field')
                print(k+'='+v,file=f)
        print(digest(base|e));return
    if op=='make':
        fixtures=[Fixture('hypou-qa-'+c+'-'+secrets.token_hex(12)+'@example.com',secrets.token_hex(24)+'Aa0!',secrets.token_hex(24)+'Za9!') for c in 'ab']
        with open(a[0],'x') as f:
            json.dump([vars(x) for x in fixtures],f)
        print(allowed_recipients(fixtures));return
    require(op=='exercise' and len(a)==5,'operation')
    net,auth,mail,db,ino=a
    require(ino.isdecimal() and os.stat('/proc/self/ns/net').st_ino==int(ino) and os.stat('/proc/1/ns/net').st_ino!=int(ino),'private_namespace')
    require(not sys.stdin.isatty(),'private_input')
    raw=sys.stdin.buffer.read(2049);require(len(raw)<=2048,'fixture_input')
    fixtures=tuple(Fixture(**r) for r in json.loads(raw));peers=Peers(net,auth,mail,db)
    out=run(Transport(peers,fixtures),fixtures)
    require(out['distinctOwners']==2 and out['observedLocalMessageCount']==4 and all(all(row.values()) for row in out['accounts']),'scenario')
    print('two-owners-four-local-messages')
if __name__=='__main__':
    os.umask(0o077)
    try: main(sys.argv[1:])
    except Exception:sys.exit('fixture-phase-failed')
