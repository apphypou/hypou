#!/usr/bin/env bash
# Official blank Supabase PostgreSQL base only. No application source, credentials or provider operation.
set -Eeuo pipefail
umask 077
[[ ${GITHUB_ACTIONS:-} = true && ${RUNNER_ENVIRONMENT:-} = github-hosted && ${RUNNER_OS:-} = Linux && ${RUNNER_ARCH:-} = X64 ]]
[[ ${GITHUB_REPOSITORY:-} = apphypou/hypou && ${GITHUB_REF:-} = refs/heads/kmp-native/j20-apple-qa && ${GITHUB_RUN_ATTEMPT:-} = 1 && ${GITHUB_RUN_ID:-} =~ ^[0-9]{1,18}$ ]]
[[ ! -e supabase && ! -e native-kmp && ! -e .env ]]
r="$RUNNER_TEMP/hypou-j40-receipt"; mkdir -- "$r"
w=$(mktemp -d /tmp/h40.XXXXXXXX)
suffix=${w##*.}; bridge="h40${suffix,,}"; net="hypou40-$suffix"; cname="hypou40-probe-$suffix"; mark="hypou40-$suffix"
pin='supabase/postgres@sha256:b38355ed43f018c7860fb358c76e890692f2421895ab735f3b4538a318f22f16'
stage=prepare; ver_ok=false; network_ok=false; filter_ok=false; config_ok=false; route_ok=false; probe_ok=false; clean=false; v6_disabled=false
container_started=false; db_started=false; db_ready=false; workers_off=false; no_tcp=false; base_roles=false; auth_schema=false; storage_schema=false; auth_table=false; storage_table=false; auth_count=null; pg_major=0; pg_version_num=0; extension_packages=false
tcp_listener_class=not_observed; no_app_tcp=false; dns_only=false; dns_owner_verified=false; dns_nat_verified=false; listener_signature=''; initial_listener_signature=''
startup_observation=not_started; temporary_pid_seen=false; final_pid1_seen=false; final_comm=not_observed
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
  if [[ "$w" =~ ^/tmp/h40[.][A-Za-z0-9]{8}$ && -d "$w" && ! -L "$w" ]]; then
    rm -rf --one-file-system -- "$w" || cleanup_ok=false
  else cleanup_ok=false; fi
  if [[ $cleanup_ok = true && ! -e $w ]]; then clean=true; else rc=1; fi
  printf '{"stage":"%s","exitCode":%d,"engineSupported":%s,"isolatedBridge":%s,"ownedBridgeIPv6Disabled":%s,"scopedFilterVerified":%s,"databaseConfigVerified":%s,"noDefaultRouteObserved":%s,"isolationVerified":%s,"cleanupVerified":%s,"databaseContainerStarted":%s,"databaseStarted":%s,"databaseReady":%s,"startupObservation":"%s","temporaryPidSeen":%s,"finalPid1Seen":%s,"finalProcessNameCategory":"%s","postgresMajor":%d,"postgresVersionNum":%d,"networkWorkersDisabled":%s,"noTcpListener":%s,"tcpListenerClass":"%s","noApplicationTcpListener":%s,"dockerEmbeddedDnsOnly":%s,"dockerDnsSocketOwnerVerified":%s,"dockerDnsNatVerified":%s,"baseRolesAndExtensionsSchema":%s,"authSchema":%s,"storageSchema":%s,"authUsersTable":%s,"storageObjectsTable":%s,"authUsersCount":%s,"selectedExtensionPackagesAvailable":%s,"appMigrationsApplied":false,"providerActions":false}\n' \
    "$stage" "$rc" "$ver_ok" "$network_ok" "$v6_disabled" "$filter_ok" "$config_ok" "$route_ok" "$probe_ok" "$clean" "$container_started" "$db_started" "$db_ready" "$startup_observation" "$temporary_pid_seen" "$final_pid1_seen" "$final_comm" "$pg_major" "$pg_version_num" "$workers_off" "$no_tcp" "$tcp_listener_class" "$no_app_tcp" "$dns_only" "$dns_owner_verified" "$dns_nat_verified" "$base_roles" "$auth_schema" "$storage_schema" "$auth_table" "$storage_table" "$auth_count" "$extension_packages" > "$r/status.json"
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
stage=bridge_ownership; ifindex=$(read_bridge_ifindex); [[ $ifindex =~ ^[1-9][0-9]*$ && $bridge =~ ^h40[a-z0-9]{8}$ ]]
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
head -c 32 /dev/urandom | od -A n -t x1 | tr -d ' \n' > /tmp/j40-vault-key
test "$(wc -c </tmp/j40-vault-key)" = 64
printf '#!/bin/sh\nexec cat /tmp/j40-vault-key\n' >/tmp/j40-getkey
chmod 700 /tmp/j40-getkey
exec docker-entrypoint.sh "$@"
SH
)
preloads='pg_stat_statements,pgaudit,plpgsql,plpgsql_check,pgsodium,auto_explain,pg_tle,plan_filter,supabase_vault'
dbargs=(postgres -c config_file=/etc/postgresql/postgresql.conf -c listen_addresses= -c unix_socket_directories=/var/run/postgresql \
  -c "shared_preload_libraries=$preloads" -c cron.launch_active_jobs=off -c archive_mode=off \
  -c pgsodium.getkey_script=/tmp/j40-getkey -c vault.getkey_script=/tmp/j40-getkey -c log_min_error_statement=panic)
dbcmd=(-ec "$wrapper" -- "${dbargs[@]}")
cid=$(docker create --pull never --platform linux/amd64 --name "$cname" --label "hypou.probe=$mark" \
  --network "$net" --dns 127.0.0.1 --cap-drop ALL --security-opt no-new-privileges --read-only \
  --user 100:101 --ipc private --cgroupns private --init=false --pids-limit 128 --memory 2g --no-healthcheck --log-driver none \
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
assert h.get("Init") is False, "no_pid1_init_shim"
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
docker start "$cid" >/dev/null 2>&1; container_started=true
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
# Official upstream entrypoint 6edb0a8c starts a temporary server, runs bundled init,
# stops it, then execs the final server. PostgreSQL's lock file identifies the actual
# server PID; require PID 1 inside this private PID namespace, not a /proc/comm spelling
# (Nix-wrapped executables can produce different process names).
# Only fixed enums are returned from the container, never PID file or command details.
bounded_exec(){
  local limit=$1; shift
  env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin HOME="$w" timeout "$limit" docker --host unix:///var/run/docker.sock exec "$@"
}
docker_exec_state(){
  bounded_exec 5s "$1" /bin/sh -c '
    f=/var/lib/postgresql/data/postmaster.pid
    if [ ! -e "$f" ]; then printf absent; exit 0; fi
    if ! IFS= read -r p < "$f"; then printf unreadable; exit 0; fi
    case "$p" in
      1) if c=$(cat /proc/1/comm 2>/dev/null); then
           if [ "$c" = postgres ]; then printf final_named; else printf final_other; fi
         else printf final_comm_unreadable; fi ;;
      ""|*[!0-9]*) printf invalid ;;
      *) if [ "$p" -gt 1 ] 2>/dev/null; then printf temporary; else printf invalid; fi ;;
    esac' 2>/dev/null
}
deadline=$((SECONDS+120))
for _ in {1..120}; do
  (( SECONDS < deadline )) || break
  running=$(docker inspect -f '{{.State.Running}}' "$cid")
  if [[ $running != true ]]; then stage=entrypoint_exited; exit 1; fi
  if ! observed=$(docker_exec_state "$cid"); then stage=readiness_probe_failed; exit 1; fi
  case "$observed" in
    absent|unreadable|invalid) startup_observation=$observed ;;
    temporary) startup_observation=temporary; temporary_pid_seen=true ;;
    final_named|final_other|final_comm_unreadable)
      startup_observation=final_pid1; final_pid1_seen=true; db_started=true
      case "$observed" in final_named) final_comm=postgres;; final_other) final_comm=other;; final_comm_unreadable) final_comm=unreadable;; esac
      if bounded_exec 5s "$cid" pg_isready -t 2 -q -h /var/run/postgresql -U supabase_admin -d postgres >/dev/null 2>&1; then
        startup_observation=socket_ready; db_ready=true; break
      fi ;;
    *) stage=readiness_enum_invalid; exit 1 ;;
  esac
  sleep 1
done
if [[ $db_ready != true ]]; then stage=entrypoint_timeout; exit 1; fi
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
# User-defined Docker networks include a daemon-owned TCP DNS socket on exact
# 127.0.0.11 and a dynamically assigned port. Do not treat this as a database
# socket, but do not allow it without exact owner, fd inode and NAT evidence.
# Moby v28.5.2 libnetwork/{sandbox_dns_unix.go,resolver.go,resolver_unix.go,sandbox.go}.
# All socket/process inspection is local to the verified namespace; no packet
# or DNS query is sent. Raw addresses, PIDs, inodes, and stderr stay private.
inspect_tcp_listeners(){
  local raw state owner_pid fd ino port main_pid daemon_exe trusted_exe fd_target result
  tcp_listener_class=inspection_failed; no_tcp=false; no_app_tcp=false
  dns_only=false; dns_owner_verified=false; dns_nat_verified=false; listener_signature=''
  raw=$(sudo -n nsenter -t "$pid" -n ss -H -lntpe 2>/dev/null) || return 1
  if [[ -z $raw ]]; then
    tcp_listener_class=none; no_tcp=true; no_app_tcp=true; listener_signature=none; return 0
  fi
  tcp_listener_class=unexpected
  # Parse the complete single row, not a substring. Require numeric exact
  # localhost, a wildcard peer, unique dockerd owner, and one inode.
  result=$(printf '%s\n' "$raw" | python3 -c '
import re,sys
rows=sys.stdin.read().splitlines()
if len(rows)!=1: sys.exit(1)
m=re.fullmatch(r"LISTEN\s+[0-9]+\s+[0-9]+\s+127[.]0[.]0[.]11:([1-9][0-9]{0,4})\s+0[.]0[.]0[.]0:\*\s+users:\(\(\"dockerd\",pid=([1-9][0-9]*),fd=([0-9]+)\)\)\s+(.+)",rows[0].strip())
if not m or not 1 <= int(m[1]) <= 65535: sys.exit(1)
# Extended ss output contains optional uid, ino, sk and cgroup fields.
# Reject duplicate inode or any extra users tuple regardless of its placement.
tail=m[4]
inos=re.findall(r"(?:^|\s)ino:([1-9][0-9]*)(?=\s|$)",tail)
if len(inos)!=1 or len(re.findall(r"(?:^|\s)ino:",tail))!=1 or "users:" in tail: sys.exit(1)
print(m[1],m[2],m[3],inos[0])' 2>/dev/null) || return 1
  read -r port owner_pid fd ino <<<"$result"
  [[ $port =~ ^[1-9][0-9]{0,4}$ && $owner_pid =~ ^[1-9][0-9]*$ && $fd =~ ^[0-9]+$ && $ino =~ ^[1-9][0-9]*$ ]] || return 1
  tcp_listener_class=resolver_unverified
  main_pid=$(systemctl show docker.service --property=MainPID --value 2>/dev/null) || return 1
  [[ $main_pid =~ ^[1-9][0-9]*$ && $owner_pid = "$main_pid" ]] || return 1
  trusted_exe=$(command -v dockerd) || return 1
  trusted_exe=$(readlink -f -- "$trusted_exe" 2>/dev/null) || return 1
  daemon_exe=$(sudo -n readlink -- "/proc/$main_pid/exe" 2>/dev/null) || return 1
  [[ $trusted_exe = /*/dockerd && $daemon_exe = "$trusted_exe" ]] || return 1
  fd_target=$(sudo -n readlink -- "/proc/$main_pid/fd/$fd" 2>/dev/null) || return 1
  [[ $fd_target = "socket:[$ino]" ]] || return 1
  dns_owner_verified=true
  # Read-only checks for the exact native iptables mapping of the TCP resolver
  # as in Moby; unsupported backends or any absent rule remain blocked.
  sudo -n nsenter -t "$pid" -n iptables -w 4 -t nat -C OUTPUT -d 127.0.0.11 -j DOCKER_OUTPUT >/dev/null 2>&1 || return 1
  sudo -n nsenter -t "$pid" -n iptables -w 4 -t nat -C POSTROUTING -d 127.0.0.11 -j DOCKER_POSTROUTING >/dev/null 2>&1 || return 1
  sudo -n nsenter -t "$pid" -n iptables -w 4 -t nat -C DOCKER_OUTPUT -d 127.0.0.11 -p tcp --dport 53 -j DNAT --to-destination "127.0.0.11:$port" >/dev/null 2>&1 || return 1
  sudo -n nsenter -t "$pid" -n iptables -w 4 -t nat -C DOCKER_POSTROUTING -s 127.0.0.11 -p tcp --sport "$port" -j SNAT --to-source :53 >/dev/null 2>&1 || return 1
  dns_nat_verified=true
  tcp_listener_class=docker_embedded_dns
  dns_only=true; no_app_tcp=true; listener_signature="$port $owner_pid $fd $ino"
}
stage=ready_no_application_tcp
inspect_tcp_listeners
initial_listener_signature=$listener_signature
stage=ready_pidfile_recheck
observed=$(docker_exec_state "$cid"); case "$observed" in final_named|final_other|final_comm_unreadable) ;; *) exit 1;; esac
bounded_exec 5s "$cid" pg_isready -t 2 -q -h /var/run/postgresql -U supabase_admin -d postgres >/dev/null 2>&1
dbread(){ bounded_exec 12s "$cid" psql -XAt -w -h /var/run/postgresql -U supabase_admin -d postgres -v ON_ERROR_STOP=1 -c "$1" 2>/dev/null; }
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
stage=final_network_inode
actual_pid=$(docker inspect -f '{{.State.Pid}}' "$cid"); [[ $actual_pid = "$pid" ]]
actual_inode=$(sudo -n stat -Lc %i "/proc/$pid/ns/net"); [[ $actual_inode = "$probe_inode" ]]
for family in -4 -6; do
  if [[ $family = -4 ]]; then stage=final_ipv4_route; else stage=final_ipv6_route; fi
  routes=$(sudo -n nsenter -t "$pid" -n ip "$family" route show default); [[ -z $routes ]]
done
stage=final_no_application_tcp
inspect_tcp_listeners
[[ $listener_signature = "$initial_listener_signature" ]]
probe_ok=true
stage=passed
