#!/usr/bin/env bash
# Inert probe only. No database entrypoint, app source, credentials or provider operation.
set -Eeuo pipefail
umask 077
[[ ${GITHUB_ACTIONS:-} = true && ${RUNNER_ENVIRONMENT:-} = github-hosted && ${RUNNER_OS:-} = Linux && ${RUNNER_ARCH:-} = X64 ]]
[[ ${GITHUB_REPOSITORY:-} = apphypou/hypou && ${GITHUB_REF:-} = refs/heads/kmp-native/j20-apple-qa && ${GITHUB_RUN_ATTEMPT:-} = 1 && ${GITHUB_RUN_ID:-} =~ ^[0-9]{1,18}$ ]]
[[ ! -e supabase && ! -e native-kmp && ! -e .env ]]
r="$RUNNER_TEMP/hypou-j37-receipt"; mkdir -- "$r"
w=$(mktemp -d /tmp/h37.XXXXXXXX)
suffix=${w##*.}; bridge="h37${suffix,,}"; net="hypou37-$suffix"; cname="hypou37-probe-$suffix"; mark="hypou37-$suffix"
pin='supabase/postgres@sha256:b38355ed43f018c7860fb358c76e890692f2421895ab735f3b4538a318f22f16'
stage=prepare; ver_ok=false; network_ok=false; filter_ok=false; config_ok=false; route_ok=false; probe_ok=false; clean=false; v6_disabled=false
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
  if [[ "$w" =~ ^/tmp/h37[.][A-Za-z0-9]{8}$ && -d "$w" && ! -L "$w" ]]; then
    rm -rf --one-file-system -- "$w" || cleanup_ok=false
  else cleanup_ok=false; fi
  if [[ $cleanup_ok = true && ! -e $w ]]; then clean=true; else rc=1; fi
  printf '{"stage":"%s","exitCode":%d,"engineSupported":%s,"isolatedBridge":%s,"ownedBridgeIPv6Disabled":%s,"scopedFilterVerified":%s,"inertConfigVerified":%s,"noDefaultRouteObserved":%s,"inertProbeVerified":%s,"cleanupVerified":%s,"databaseStarted":false,"appMigrationsApplied":false,"providerActions":false}\n' \
    "$stage" "$rc" "$ver_ok" "$network_ok" "$v6_disabled" "$filter_ok" "$config_ok" "$route_ok" "$probe_ok" "$clean" > "$r/status.json"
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
docker image inspect "$pin" | python3 -c 'import json,sys; o=json.load(sys.stdin)[0]; assert (o["Os"],o["Architecture"]) == ("linux","amd64"); assert sys.argv[1] in o["RepoDigests"]; assert set(o["Config"].get("Volumes") or {}) <= {"/var/lib/postgresql/data"}' "$pin"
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
stage=bridge_ownership; ifindex=$(read_bridge_ifindex); [[ $ifindex =~ ^[1-9][0-9]*$ && $bridge =~ ^h37[a-z0-9]{8}$ ]]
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
stage=prepare_inert
# Do not invoke the image entrypoint or PostgreSQL. The only workload is a bounded sleep.
# tmpfs replaces the image's possible declared data volume rather than mounting host data.
cid=$(docker create --pull never --platform linux/amd64 --name "$cname" --label "hypou.probe=$mark" \
  --network "$net" --dns 127.0.0.1 --cap-drop ALL --security-opt no-new-privileges --read-only \
  --user 65534:65534 --ipc private --cgroupns private --pids-limit 16 --memory 64m --no-healthcheck --log-driver none \
  --tmpfs /var/lib/postgresql/data:rw,noexec,nosuid,nodev,size=16m \
  --entrypoint /bin/sh "$pin" -c 'exec sleep 180')
[[ $cid =~ ^[a-f0-9]{64}$ ]]
inspect_config(){
  docker inspect "$cid" | python3 -c 'import json,sys
o=json.load(sys.stdin)[0]; h=o["HostConfig"]; c=o["Config"]
assert o["Image"]==sys.argv[1], "image_id"
assert c["Entrypoint"]==["/bin/sh"] and c["Cmd"]==["-c","exec sleep 180"], "inert_entrypoint"
assert c["User"]=="65534:65534", "nonroot_user"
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
assert all(m["Type"]=="tmpfs" and m["Destination"]=="/var/lib/postgresql/data" for m in o.get("Mounts",[])), "tmpfs_mount_only"
assert set(h.get("Tmpfs") or {})=={"/var/lib/postgresql/data"}, "tmpfs_config_exact"' "$imageid" "$net"
}
stage=pre_container_config; inspect_config
stage=pre_filter; check_filter
inspect_network pre
stage=pre_stopped
[[ $(docker inspect -f '{{.State.Running}}' "$cid") = false ]]
config_ok=true
stage=start_inert
docker start "$cid" >/dev/null
stage=post_container_config; inspect_config
stage=post_filter; check_filter
inspect_network post "$cid"
stage=post_network_inode
pid=$(docker inspect -f '{{.State.Pid}}' "$cid"); [[ $pid =~ ^[1-9][0-9]*$ ]]
running=$(docker inspect -f '{{.State.Running}}' "$cid")
probe_inode=$(sudo -n stat -Lc %i "/proc/$pid/ns/net")
host_inode=$(stat -Lc %i /proc/self/ns/net)
[[ $running = true && $probe_inode =~ ^[0-9]+$ && $host_inode =~ ^[0-9]+$ && $probe_inode != "$host_inode" ]]
stage=post_process
[[ $(sudo -n cat "/proc/$pid/comm") = sleep ]]
for family in -4 -6; do
  if [[ $family = -4 ]]; then stage=post_ipv4_route; else stage=post_ipv6_route; fi
  routes=$(sudo -n nsenter -t "$pid" -n ip "$family" route show default)
  [[ -z $routes ]]
done
route_ok=true
stage=post_interfaces
sudo -n nsenter -t "$pid" -n ip -j link show | python3 -c 'import json,sys; assert {i["ifname"] for i in json.load(sys.stdin)}=={"lo","eth0"}, "interfaces_exact"'
probe_ok=true; stage=passed
