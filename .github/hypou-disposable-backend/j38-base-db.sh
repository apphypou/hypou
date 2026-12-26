#!/usr/bin/env bash
# Official blank Supabase PostgreSQL base only. No application source, credentials or provider operation.
set -Eeuo pipefail
umask 077
[[ ${GITHUB_ACTIONS:-} = true && ${RUNNER_ENVIRONMENT:-} = github-hosted && ${RUNNER_OS:-} = Linux && ${RUNNER_ARCH:-} = X64 ]]
[[ ${GITHUB_REPOSITORY:-} = apphypou/hypou && ${GITHUB_REF:-} = refs/heads/kmp-native/j20-apple-qa && ${GITHUB_RUN_ATTEMPT:-} = 1 && ${GITHUB_RUN_ID:-} =~ ^[0-9]{1,18}$ ]]
[[ ! -e supabase && ! -e native-kmp && ! -e .env ]]
r="$RUNNER_TEMP/hypou-j38-receipt"; mkdir -- "$r"
w=$(mktemp -d /tmp/h38.XXXXXXXX)
suffix=${w##*.}; bridge="h38${suffix,,}"; net="hypou38-$suffix"; cname="hypou38-probe-$suffix"; mark="hypou38-$suffix"
pin='supabase/postgres@sha256:b38355ed43f018c7860fb358c76e890692f2421895ab735f3b4538a318f22f16'
stage=prepare; ver_ok=false; network_ok=false; filter_ok=false; config_ok=false; route_ok=false; probe_ok=false; clean=false; v6_disabled=false
db_started=false; db_ready=false; workers_off=false; no_tcp=false; base_roles=false; auth_schema=false; storage_schema=false; auth_table=false; storage_table=false; auth_count=null; pg_major=0; pg_version_num=0; extension_packages=false
netid=''; cid=''; ifindex=''; owned_rules=()
docker(){ env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" docker --host unix:///var/run/docker.sock "$@"; }
rule(){ local bin=$1 op=$2 chain=$3; shift 3; sudo -n "$bin" -w 4 "$op" "$chain" "$@" -m comment --comment "$mark" -j DROP; }
absent_bridge(){ ip -j link show | python3 -c 'import json,sys; assert sys.argv[1] not in {i["ifname"] for i in json.load(sys.stdin)}' "$bridge"; }
cleanup(){
  local rc=$? i rec bin chain spec cleanup_ok=true
  trap - EXIT; set +e
  # Keep blocking rules installed until the owned probe and bridge are gone.
  if [[ $cid =~ ^[a-f0-9]{64}$ && "$(docker inspect -f '{{index .Config.Labels "hypou.probe"}}' "$cid" 2>/dev/null)" = "$mark" ]]; then
    docker rm -fv "$cid" >/dev/null 2>&1 || cleanup_ok=false
  elif [[ -n $cid ]]; then cleanup_ok=false; fi
  if [[ $netid =~ ^[a-f0-9]{64}$ && "$(docker network inspect -f '{{index .Labels "hypou.probe"}}' "$netid" 2>/dev/null)" = "$mark" ]]; then
    docker network rm "$netid" >/dev/null 2>&1 || cleanup_ok=false
  elif [[ -n $netid ]]; then cleanup_ok=false; fi
  if [[ $cleanup_ok = true ]] && absent_bridge >/dev/null 2>&1; then
    for ((i=${#owned_rules[@]}-1;i>=0;i--)); do
      read -ra rec <<<"${owned_rules[i]}"; bin=${rec[0]}; chain=${rec[1]}; spec=("${rec[@]:2}")
      rule "$bin" -D "$chain" "${spec[@]}" >/dev/null 2>&1 || cleanup_ok=false
      if rule "$bin" -C "$chain" "${spec[@]}" >/dev/null 2>&1; then cleanup_ok=false; fi
    done
  else cleanup_ok=false; fi
  if [[ "$w" =~ ^/tmp/h38[.][A-Za-z0-9]{8}$ && -d "$w" && ! -L "$w" ]]; then
    rm -rf --one-file-system -- "$w" || cleanup_ok=false
  else cleanup_ok=false; fi
  if [[ $cleanup_ok = true && ! -e $w ]]; then clean=true; else rc=1; fi
  printf '{"stage":"%s","exitCode":%d,"engineSupported":%s,"isolatedBridge":%s,"ownedBridgeIPv6Disabled":%s,"scopedFilterVerified":%s,"databaseConfigVerified":%s,"noDefaultRouteObserved":%s,"isolationVerified":%s,"cleanupVerified":%s,"databaseStarted":%s,"databaseReady":%s,"postgresMajor":%d,"postgresVersionNum":%d,"networkWorkersDisabled":%s,"noTcpListener":%s,"baseRolesAndExtensionsSchema":%s,"authSchema":%s,"storageSchema":%s,"authUsersTable":%s,"storageObjectsTable":%s,"authUsersCount":%s,"selectedExtensionPackagesAvailable":%s,"appMigrationsApplied":false,"providerActions":false}\n' \
    "$stage" "$rc" "$ver_ok" "$network_ok" "$v6_disabled" "$filter_ok" "$config_ok" "$route_ok" "$probe_ok" "$clean" "$db_started" "$db_ready" "$pg_major" "$pg_version_num" "$workers_off" "$no_tcp" "$base_roles" "$auth_schema" "$storage_schema" "$auth_table" "$storage_table" "$auth_count" "$extension_packages" > "$r/status.json"
  exit "$rc"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
stage=engine_version
version=$(docker version --format '{{.Server.Version}}' 2>/dev/null)
# Engine 28+ has isolated gateway mode, and is newer than the CVE-2024-29018 DNS fix in 26.0.0.
# Reject prerelease/non-numeric versions, rather than treating them as automatically patched.
[[ $version =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)$ && ${BASH_REMATCH[1]} -ge 28 ]]
ver_ok=true
stage=image_pull
# This official image is preloaded by the trusted host only, before the private network exists.
docker pull --platform linux/amd64 "$pin" >"$w/pull.log" 2>&1
imageid=$(docker image inspect -f '{{.Id}}' "$pin")
[[ $imageid =~ ^sha256:[a-f0-9]{64}$ ]]
docker image inspect "$pin" | python3 -c 'import json,sys; o=json.load(sys.stdin)[0]; assert (o["Os"],o["Architecture"]) == ("linux","amd64"); assert sys.argv[1] in o["RepoDigests"]; assert set(o["Config"].get("Volumes") or {}) <= {"/var/lib/postgresql/data"}; assert o["Config"]["Entrypoint"]==["docker-entrypoint.sh"], "official_entrypoint"' "$pin"
stage=network_create
absent_bridge
existing_network=$(docker network ls --filter "name=^${net}$" -q)
[[ -z $existing_network ]]
netid=$(docker network create --driver bridge --internal --ipv6=false --label "hypou.probe=$mark" \
  --opt "com.docker.network.bridge.name=$bridge" \
  --opt com.docker.network.bridge.gateway_mode_ipv4=isolated \
  --opt com.docker.network.bridge.gateway_mode_ipv6=isolated "$net")
[[ $netid =~ ^[a-f0-9]{64}$ ]]
inspect_network_meta(){
  docker network inspect "$netid" | python3 -c 'import json,sys; o=json.load(sys.stdin)[0]; assert o["Internal"] and not o["EnableIPv6"] and o["Driver"]=="bridge", "network_internal_ipv4_only"; assert o["Options"]["com.docker.network.bridge.name"]==sys.argv[1], "network_bridge_name"; assert o["Options"]["com.docker.network.bridge.gateway_mode_ipv4"]=="isolated" and o["Options"]["com.docker.network.bridge.gateway_mode_ipv6"]=="isolated", "network_gateway_modes"; assert o["Labels"]["hypou.probe"]==sys.argv[2] and o["Id"]==sys.argv[3], "network_ownership"; assert set((o.get("Containers") or {}).keys())==set(sys.argv[4:]), "network_members_exact"' "$bridge" "$mark" "$netid" "$@"
}
read_bridge_ifindex(){
  ip -j -d link show dev "$bridge" | python3 -c 'import json,sys; o=json.load(sys.stdin); assert len(o)==1 and o[0]["ifname"]==sys.argv[1] and o[0]["linkinfo"]["info_kind"]=="bridge", "bridge_device_kind"; print(o[0]["ifindex"])' "$bridge"
}
stage=network_meta_initial; inspect_network_meta
stage=bridge_ownership; ifindex=$(read_bridge_ifindex); [[ $ifindex =~ ^[1-9][0-9]*$ && $bridge =~ ^h38[a-z0-9]{8}$ ]]
# Docker's IPv6 gateway isolation setup is conditional on IPv6 IPAM in v28.
# The just-created owned bridge may otherwise acquire a kernel link-local address on carrier-up.
# Disable IPv6 on this interface only, before the inert container is created or started.
stage=bridge_ipv6_disable
key="net.ipv6.conf.$bridge.disable_ipv6"
value=$(sudo -n sysctl -n "$key"); [[ $value = 0 || $value = 1 ]]
if [[ $value = 0 ]]; then
  inspect_network_meta; actual_ifindex=$(read_bridge_ifindex); [[ $actual_ifindex = "$ifindex" ]]
  sudo -n sysctl -q -w "$key=1" >/dev/null
fi
value=$(sudo -n sysctl -n "$key"); [[ $value = 1 ]]; v6_disabled=true
inspect_network(){
  local phase=$1 actual; shift
  stage="${phase}_network_meta"; inspect_network_meta "$@"
  stage="${phase}_bridge_ifindex"; actual=$(read_bridge_ifindex); [[ $actual = "$ifindex" ]]
  stage="${phase}_bridge_ipv6"; value=$(sudo -n sysctl -n "$key"); [[ $value = 1 ]]
  stage="${phase}_bridge_addr"
  ip -j addr show dev "$bridge" | python3 -c 'import json,sys; o=json.load(sys.stdin); assert len(o)==1 and o[0]["ifindex"]==int(sys.argv[1]), "bridge_addr_identity"; a=o[0].get("addr_info",[]); assert not any(i.get("family")=="inet" for i in a), "bridge_ipv4_present"; assert not any(i.get("family")=="inet6" for i in a), "bridge_ipv6_present"; assert not a,"bridge_address_present"' "$ifindex"
}
inspect_network initial; network_ok=true
stage=install_scoped_filter
# Restrict only this random bridge. Do not flush/change policy or touch other daemon rules.
for bin in iptables ip6tables; do
  for chain in INPUT OUTPUT FORWARD FORWARD; do
    case "$chain" in
      INPUT) spec=(-i "$bridge");;
      OUTPUT) spec=(-o "$bridge");;
      FORWARD) if [[ ${fwd:-0} = 0 ]]; then spec=(-i "$bridge" '!' -o "$bridge"); fwd=1; else spec=(-o "$bridge" '!' -i "$bridge"); fwd=0; fi;;
    esac
    # Append only after successful insertion; verify exact rule again before start.
    sudo -n "$bin" -w 4 -I "$chain" 1 "${spec[@]}" -m comment --comment "$mark" -j DROP
    owned_rules+=("$bin $chain ${spec[*]}")
  done
done
check_filter(){
  local entry bin chain spec first expected count
  for entry in "${owned_rules[@]}"; do
    read -ra fields <<<"$entry"; bin=${fields[0]}; chain=${fields[1]}; spec=("${fields[@]:2}")
    rule "$bin" -C "$chain" "${spec[@]}" >/dev/null 2>&1
  done
  [[ ${#owned_rules[@]} = 8 ]]
  for bin in iptables ip6tables; do
    for chain in INPUT OUTPUT FORWARD; do
      count=1; [[ $chain = FORWARD ]] && count=2
      first=$(sudo -n "$bin" -w 4 -S "$chain" | awk -v n="$count" '/^-A /{if (++seen <= n) print}')
      [[ $(printf '%s\n' "$first" | grep -F -c -- "$mark") = "$count" ]]
    done
  done
}
check_filter; filter_ok=true
stage=prepare_blank_db
# Official release 17.12.0.012 source 29a3c686fa87d94292a93b904f14b79e301bcf51, Dockerfile-17.
# The official key helper writes under /etc/postgresql-custom. Preserve immutable image config:
# use the same local urandom mechanism in a private tmpfs, set both key-script GUCs, then exec
# the official entrypoint with its bundled base migrations. No host files are mounted.
password=$(openssl rand -hex 32); [[ $password =~ ^[a-f0-9]{64}$ ]]
printf 'POSTGRES_PASSWORD=%s\nPGPASSWORD=%s\nPOSTGRES_USER=supabase_admin\nPOSTGRES_DB=postgres\nPOSTGRES_HOST=/var/run/postgresql\n' "$password" "$password" >"$w/db.env"
unset password
wrapper=$(cat <<'SH'
umask 077
head -c 32 /dev/urandom | od -A n -t x1 | tr -d ' \n' > /tmp/j38-vault-key
test "$(wc -c </tmp/j38-vault-key)" = 64
printf '#!/bin/sh\nexec cat /tmp/j38-vault-key\n' >/tmp/j38-getkey
chmod 700 /tmp/j38-getkey
exec docker-entrypoint.sh "$@"
SH
)
preloads='pg_stat_statements,pgaudit,plpgsql,plpgsql_check,pgsodium,auto_explain,pg_tle,plan_filter,supabase_vault'
dbargs=(postgres -c config_file=/etc/postgresql/postgresql.conf -c listen_addresses= -c unix_socket_directories=/var/run/postgresql \
  -c "shared_preload_libraries=$preloads" -c cron.launch_active_jobs=off -c archive_mode=off \
  -c pgsodium.getkey_script=/tmp/j38-getkey -c vault.getkey_script=/tmp/j38-getkey -c log_min_error_statement=panic)
dbcmd=(-ec "$wrapper" -- "${dbargs[@]}")
cid=$(docker create --pull never --platform linux/amd64 --name "$cname" --label "hypou.probe=$mark" \
  --network "$net" --dns 127.0.0.1 --cap-drop ALL --security-opt no-new-privileges --read-only \
  --user 100:101 --ipc private --cgroupns private --pids-limit 128 --memory 2g --no-healthcheck --log-driver none \
  --tmpfs /var/lib/postgresql/data:rw,noexec,nosuid,nodev,size=1024m,uid=100,gid=101,mode=0700 \
  --tmpfs /var/run/postgresql:rw,noexec,nosuid,nodev,size=16m,uid=100,gid=101,mode=0770 \
  --tmpfs /tmp:rw,exec,nosuid,nodev,size=32m,uid=100,gid=101,mode=0700 \
  --env-file "$w/db.env" --entrypoint /bin/sh "$pin" "${dbcmd[@]}")
[[ $cid =~ ^[a-f0-9]{64}$ ]]
rm -- "$w/db.env"
inspect_config(){
  docker inspect "$cid" | python3 -c 'import json,sys
o=json.load(sys.stdin)[0]; h=o["HostConfig"]; c=o["Config"]
assert o["Image"]==sys.argv[1], "image_id"
assert c["Entrypoint"]==["/bin/sh"] and c["Cmd"]==sys.argv[3:], "blank_db_entrypoint_exact"
assert c["User"]=="100:101", "nonroot_postgres_user"
assert c["Healthcheck"]["Test"]==["NONE"] and h["LogConfig"]["Type"]=="none", "no_health_or_logging"
assert h["NetworkMode"]==sys.argv[2], "network_mode"
assert set(o["NetworkSettings"]["Networks"])=={sys.argv[2]}, "container_network_exact"
assert not h["Privileged"] and not h.get("CapAdd") and h["CapDrop"]==["ALL"], "no_capabilities"
assert h["ReadonlyRootfs"], "rootfs_readonly"
assert h["IpcMode"]=="private" and h["CgroupnsMode"]=="private" and not h["PidMode"], "private_namespaces"
assert not h.get("Devices") and not h.get("DeviceRequests"), "no_devices"
assert not h.get("Binds") and not h.get("VolumesFrom"), "no_host_binds"
assert not h.get("PortBindings") and not h.get("PublishAllPorts") and not h.get("ExtraHosts"), "no_port_or_host_overrides"
assert h["Dns"]==["127.0.0.1"], "dns_loopback"
assert h["SecurityOpt"] in (["no-new-privileges"],["no-new-privileges=true"]), "no_new_privileges"
assert all(not v for v in (o["NetworkSettings"].get("Ports") or {}).values()), "no_published_ports"
allowed={"/var/lib/postgresql/data","/var/run/postgresql","/tmp"}
assert all(m["Type"]=="tmpfs" and m["Destination"] in allowed for m in o.get("Mounts",[])), "tmpfs_mount_only"
assert set(h.get("Tmpfs") or {})==allowed, "tmpfs_config_exact"
assert all("nosuid" in opts.split(",") and "nodev" in opts.split(",") for opts in h["Tmpfs"].values()), "tmpfs_restricted"
env=dict(v.split("=",1) for v in c["Env"]); import re
assert re.fullmatch("[a-f0-9]{64}",env.get("POSTGRES_PASSWORD","")) and env["POSTGRES_PASSWORD"]==env.get("PGPASSWORD"), "fixture_secret"
assert env.get("POSTGRES_USER")=="supabase_admin" and env.get("POSTGRES_DB")=="postgres" and env.get("POSTGRES_HOST")=="/var/run/postgresql", "local_db_settings"' "$imageid" "$net" "${dbcmd[@]}"
}
stage=pre_container_config; inspect_config
stage=pre_filter; check_filter
inspect_network pre
stage=pre_stopped
[[ $(docker inspect -f '{{.State.Running}}' "$cid") = false ]]
config_ok=true
stage=start_blank_db
docker start "$cid" >/dev/null 2>&1; db_started=true
stage=post_container_config; inspect_config
stage=post_filter; check_filter
inspect_network post "$cid"
stage=post_network_inode
pid=$(docker inspect -f '{{.State.Pid}}' "$cid"); [[ $pid =~ ^[1-9][0-9]*$ ]]
running=$(docker inspect -f '{{.State.Running}}' "$cid")
probe_inode=$(sudo -n stat -Lc %i "/proc/$pid/ns/net")
host_inode=$(stat -Lc %i /proc/self/ns/net)
[[ $running = true && $probe_inode =~ ^[0-9]+$ && $host_inode =~ ^[0-9]+$ && $probe_inode != "$host_inode" ]]
for family in -4 -6; do
  if [[ $family = -4 ]]; then stage=post_ipv4_route; else stage=post_ipv6_route; fi
  routes=$(sudo -n nsenter -t "$pid" -n ip "$family" route show default)
  [[ -z $routes ]]
done
route_ok=true
stage=post_interfaces
sudo -n nsenter -t "$pid" -n ip -j link show | python3 -c 'import json,sys; assert {i["ifname"] for i in json.load(sys.stdin)}=={"lo","eth0"}, "interfaces_exact"'
stage=ready_wait
# The upstream entrypoint temporarily starts Postgres for initialization; only query once
# PID1 is the final postgres executable, proving bundled initialization has completed.
for _ in {1..120}; do
  running=$(docker inspect -f '{{.State.Running}}' "$cid")
  [[ $running = true ]]
  comm=$(sudo -n cat "/proc/$pid/comm")
  if [[ $comm = postgres ]] && docker exec "$cid" pg_isready -q -h /var/run/postgresql -U supabase_admin -d postgres >/dev/null 2>&1; then db_ready=true; break; fi
  sleep 1
done
[[ $db_ready = true ]]
stage=ready_container_config; inspect_config
stage=ready_filter; check_filter
inspect_network ready "$cid"
stage=ready_network_inode
actual_pid=$(docker inspect -f '{{.State.Pid}}' "$cid"); [[ $actual_pid = "$pid" ]]
actual_inode=$(sudo -n stat -Lc %i "/proc/$pid/ns/net"); [[ $actual_inode = "$probe_inode" ]]
for family in -4 -6; do
  if [[ $family = -4 ]]; then stage=ready_ipv4_route; else stage=ready_ipv6_route; fi
  routes=$(sudo -n nsenter -t "$pid" -n ip "$family" route show default); [[ -z $routes ]]
done
stage=ready_no_tcp
listeners=$(sudo -n nsenter -t "$pid" -n ss -H -lnt); [[ -z $listeners ]]; no_tcp=true
probe_ok=true
dbread(){ timeout 12s docker exec "$cid" psql -XAt -w -h /var/run/postgresql -U supabase_admin -d postgres -v ON_ERROR_STOP=1 -c "$1" 2>/dev/null; }
stage=postgres_version
v=$(dbread 'select current_setting($$server_version_num$$)::int'); [[ $v = 170012 ]]; pg_major=17; pg_version_num=170012
stage=worker_off
v=$(dbread "select current_setting('listen_addresses')='' and current_setting('shared_preload_libraries') !~ 'pg_net|pg_cron' and current_setting('cron.launch_active_jobs',true)='off' and current_setting('archive_mode')='off' and not exists(select 1 from pg_stat_activity where backend_type ~* 'pg_net|pg_cron')"); [[ $v = t ]]; workers_off=true
stage=base_schema
v=$(dbread "select count(*)=3 and to_regnamespace('extensions') is not null and to_regclass('public.items') is null from pg_roles where rolname in ('anon','authenticated','service_role')"); [[ $v = t ]]; base_roles=true
stage=base_extensions
v=$(dbread "select count(*)=4 from pg_available_extensions where name in ('pgcrypto','vector','pg_cron','pg_net')"); [[ $v = t ]]; extension_packages=true
stage=optional_base_tables
v=$(dbread "select to_regnamespace('auth') is not null, to_regnamespace('storage') is not null, to_regclass('auth.users') is not null, to_regclass('storage.objects') is not null")
[[ $v =~ ^[tf]\|[tf]\|[tf]\|[tf]$ ]]
IFS='|' read -r a s at st <<<"$v"
[[ $a = t ]] && auth_schema=true
[[ $s = t ]] && storage_schema=true
[[ $at = t ]] && auth_table=true
[[ $st = t ]] && storage_table=true
if [[ $auth_table = true ]]; then
  stage=blank_auth_users
  v=$(dbread 'select count(*) from auth.users'); [[ $v = 0 ]]; auth_count=0
fi
stage=final_filter; check_filter
inspect_network final "$cid"
stage=passed
