#!/usr/bin/env bash
# Invoked only inside a fresh netns by preflight.sh with an empty environment, fresh HOME/data-root.
set -Eeuo pipefail
umask 077
work=$1 ns=$2
[[ "$work" == /tmp/h34.* && "$EUID" = 0 && "$DOCKER_HOST" = "unix://$work/docker.sock" ]]
[[ "$(stat -Lc %i /proc/self/ns/net)" = "$(stat -Lc %i "/run/netns/$ns")" ]]
[[ "$(docker info -f '{{.DockerRootDir}}')" = "$work/state" ]]
[[ -z "$(docker ps -aq)" && -z "$(ip route show default)" && -z "$(ip -6 route show default)" ]]
while read -r tag sha id; do
  [[ "$(docker image inspect -f '{{.Id}}' "$tag")" = "$id" ]]
done < "$work/images.lock"
cd "$work/project"
[[ "$(find . -type f | sort)" = './supabase/config.toml' ]]
net=hypouqa34
docker network create --internal --ipv6=false --driver bridge \
  --opt com.docker.network.bridge.name=hypoubr34 \
  --opt com.docker.network.bridge.host_binding_ipv4=127.0.0.1 "$net" >/dev/null
[[ "$(docker network inspect -f '{{.Internal}}' "$net")" = true ]]
export HYPOU_LOCAL_JWT="$(openssl rand -hex 32)"
# No identity/provider credentials or delivery destinations. Never print Supabase start/status text:
# it includes local service tokens. This stage contains no app migrations, functions or seeds.
stage=stack-start
trap 'printf "Blank stack step failed: %s (status %s).\n" "$stage" "$?" >&2' ERR
supabase start --network-id "$net" --exclude 'studio,postgres-meta,edge-runtime,logflare,vector,supavisor,realtime,imgproxy' > "$work/start.log" 2>&1
stage=inspection
[[ -z "$(ip route show default)" && -z "$(ip -6 route show default)" ]]
docker ps -aq | sort | xargs -r docker inspect > "$work/inspect.json"
supabase status --output json > "$work/status.json" 2> "$work/status.err"
# Minimal local read, nothing external; test the actual blank database rather than just live containers.
[[ "$(docker exec supabase_db_hypoublank psql -XAt -U postgres -d postgres -v ON_ERROR_STOP=1 -c "select (not exists(select 1 from auth.users)) and to_regclass('public.items') is null and to_regclass('storage.objects') is not null;")" = t ]]
python3 - "$work" "$net" <<'PY'
import json, pathlib, subprocess, sys, urllib.request
w,net=pathlib.Path(sys.argv[1]),sys.argv[2]
inspect=json.loads((w/'inspect.json').read_text())
pins={l.split()[2]:l.split()[:2] for l in (w/'images.lock').read_text().splitlines()}
names={x['Name'].lstrip('/'):x for x in inspect}
assert set(names)=={'supabase_'+s+'_hypoublank' for s in ('db','kong','auth','inbucket','rest','storage')},'Unexpected services'
by_service={'db':'supabase/postgres:17.12.0.012','kong':'library/kong:2.8.1','auth':'supabase/gotrue:v2.200.0','inbucket':'axllent/mailpit:v1.31.3','rest':'postgrest/postgrest:v16.8','storage':'supabase/storage-api:v1.112.34'}
products={}
for name,c in names.items():
    assert c['State']['Running'] and c['Image'] in pins, name
    assert pins[c['Image']][0]==by_service[name.split('_')[1]],name
    health=c['State'].get('Health',{}).get('Status','not-configured')
    assert health in ('healthy','not-configured'),name
    assert set(c['NetworkSettings']['Networks'])=={net} and c['HostConfig']['NetworkMode']==net, name
    assert not c['HostConfig']['Privileged'], name
    for endpoints in c['NetworkSettings']['Ports'].values():
        for ep in endpoints or []: assert ep['HostIp']=='127.0.0.1',name
    assert not any('docker.sock' in str(m.get('Source','')) for m in c.get('Mounts',[])),name
    products[name]={"image":pins[c['Image']][0],"manifest":pins[c['Image']][1],"id":c['Image'],"dockerHealth":health}
    pid=str(c['State']['Pid'])
    for family in ('-4','-6'):
        assert not subprocess.check_output(['nsenter','-t',pid,'-n','ip',family,'route','show','default']).strip(),name
# The health requests are loopback-only, do not follow redirects; never print fixture credentials.
state=json.loads((w/'status.json').read_text())
key=next((state.get(k) for k in ('ANON_KEY','anon_key','PUBLISHABLE_KEY','publishable_key') if isinstance(state.get(k),str) and state[k]),None)
assert key, 'No local public test key'
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*a,**kw):return None
http=urllib.request.build_opener(urllib.request.ProxyHandler({}),NoRedirect())
checks={}
for label,url in (('auth','http://127.0.0.1:54321/auth/v1/health'),('rest','http://127.0.0.1:54321/rest/v1/'),('mailSink','http://127.0.0.1:54324/api/v1/messages')):
    req=urllib.request.Request(url,headers={'apikey':key} if label!='mailSink' else {})
    with http.open(req,timeout=10) as resp:
        assert resp.status==200
        if label=='mailSink':
            mail=json.load(resp); assert mail.get('messages')==[] and mail.get('total')==0
        checks[label]=resp.status
(w/'receipt.json').write_text(json.dumps({'phase':'blank-infrastructure-only','supabaseCLI':'3.8.0','dockerServer':subprocess.check_output(['docker','version','-f','{{.Server.Version}}'],text=True).strip(),'linuxArch':'amd64','services':products,'namespaceHasUplink':False,'internalBridge':True,'defaultRoutesInContainerNamespaces':0,'hostPublicListenersAdded':0,'blankAuthUsers':0,'appSchemaLoaded':False,'storageBaseSchema':True,'storageScope':'container-running-and-base-schema-only; no storage HTTP or uploads tested','httpChecks':checks,'providerCallsExecuted':False},indent=2)+'\n')
PY
