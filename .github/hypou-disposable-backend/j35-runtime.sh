#!/usr/bin/env bash
# No service stack/images/migrations; only reads from explicitly addressed private UNIX APIs.
set -Eeuo pipefail
umask 077
classify(){
  # Only constant enums leave this function; require a relevant fatal/error, not a benign plugin warning.
  local f=$1
  if [[ ! -s "$f" ]]; then echo no_private_log; return; fi
  python3 - "$f" <<'PY'
import re,sys
with open(sys.argv[1],'rb') as f:
    f.seek(0,2); f.seek(max(f.tell()-65536,0))
    lines=f.read().decode('utf-8','replace').lower().splitlines()
rules=[
 ('unknown_option',r'unknown (flag|option)|flag provided but not defined|unknown shorthand flag'),
 ('configuration',r'config(uration)? (file|directive)|invalid toml|failed to .*config|invalid.*argument|not supported.*config|specified both as a flag'),
 ('address_in_use',r'address already in use|pid file found|another instance|already running'),
 ('filesystem_full',r'no space left on device|disk quota exceeded'),
 ('storage_driver',r'graphdriver|graph driver|snapshotter.*(invalid|failed|not supported)|overlay2|overlayfs'),
 ('netfilter',r'iptables|nftables|ip6tables|failed to create .*nat chain'),
 ('network_controller',r'network controller|address pool|default bridge'),
 ('cgroup',r'cgroup'),
 ('containerd_unreachable',r'(failed to|cannot|unable to|timeout.*).*containerd|context deadline exceeded'),
 ('permission',r'permission denied|operation not permitted'),
 ('missing_executable',r'no such file or directory.*(dockerd|containerd)|env:.*(dockerd|containerd).*no such file'),
]
for line in reversed(lines):
    if 'level=warning' in line or 'level=info' in line: continue
    for token,regex in rules:
        if re.search(regex,line):
            print(token); sys.exit(0)
print('unclassified')
PY
}
# Unit mode only touches a supplied local test file, never starts any system process.
if [[ ${1:-} = --classify ]]; then classify "$2"; exit; fi
[[ ${GITHUB_ACTIONS:-} = true && ${RUNNER_ENVIRONMENT:-} = github-hosted && ${RUNNER_OS:-} = Linux && ${RUNNER_ARCH:-} = X64 ]]
[[ ${GITHUB_REPOSITORY:-} = apphypou/hypou && ${GITHUB_REF:-} = refs/heads/kmp-native/j20-apple-qa && ${GITHUB_RUN_ATTEMPT:-} = 1 && ${GITHUB_RUN_ID:-} =~ ^[0-9]{1,18}$ ]]
[[ ! -e supabase && ! -e native-kmp && ! -e .env ]]
r="$RUNNER_TEMP/hypou-j35-receipt"; mkdir -- "$r"
w=$(mktemp -d /tmp/h35.XXXXXXXX); ns="h35-${GITHUB_RUN_ID}"
stage=prepare; diagnostic=none; owns=0; clean=false; inode=''
c_ready=false; d_ready=false; provenance=false; no_uplink=false; cproc=''; dproc=''
c_socket=false; d_socket=false; c_out=not_started; d_out=not_started
cleanup(){
  local rc=$? p empty=false ns_removed=false
  trap - EXIT; set +e
  if [[ -S "$w/c.sock" ]]; then c_socket=true; fi
  if [[ -S "$w/d.sock" ]]; then d_socket=true; fi
  if [[ $rc != 0 && $diagnostic = none ]]; then
    case "$stage" in
      containerd*) diagnostic=$(classify "$w/c.log");;
      dockerd*) diagnostic=$(classify "$w/d.log");;
      *) diagnostic=assertion_failed;;
    esac
  fi
  if [[ "$owns" = 1 && -n "$inode" && "$(sudo stat -Lc %i -- "/run/netns/$ns" 2>/dev/null)" = "$inode" ]]; then
    for sig in TERM KILL; do
      procs=$(sudo ip netns pids "$ns") || { rc=1; break; }
      for p in $procs; do
        [[ $p =~ ^[0-9]+$ && "$(sudo stat -Lc %i "/proc/$p/ns/net" 2>/dev/null)" = "$inode" ]] && sudo kill "-$sig" "$p" 2>/dev/null
      done
      sleep 1
    done
    procs=$(sudo ip netns pids "$ns") && [[ -z $procs ]] && empty=true
    if [[ $empty = true ]]; then sudo ip netns del "$ns" || rc=1; else rc=1; fi
  fi
  if [[ ! -e "/run/netns/$ns" ]]; then ns_removed=true; fi
  if [[ "$ns_removed" = true && "$w" =~ ^/tmp/h35[.][A-Za-z0-9]{8}$ && -d "$w" && ! -L "$w" ]]; then
    timeout 25s sudo rm -rf --one-file-system -- "$w" || rc=1
  fi
  if [[ ! -e "$w" && $ns_removed = true ]]; then clean=true; else rc=1; fi
  printf '{"stage":"%s","exitCode":%d,"diagnostic":"%s","noUplinkObserved":%s,"containerdStartup":"%s","dockerdStartup":"%s","containerdSocketSeen":%s,"dockerSocketSeen":%s,"containerdAPI":%s,"dockerAPI":%s,"privateRuntimeVerified":%s,"namespaceAbsent":%s,"privateDirRemoved":%s,"appMigrationsApplied":false,"providerActions":false,"containersStarted":false}\n' \
    "$stage" "$rc" "$diagnostic" "$no_uplink" "$c_out" "$d_out" "$c_socket" "$d_socket" "$c_ready" "$d_ready" "$provenance" "$ns_removed" "$clean" > "$r/status.json"
  exit "$rc"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
cleanpath=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
for bin in ip docker dockerd containerd ctr ss; do
  if ! PATH="$cleanpath" command -v "$bin" >/dev/null; then diagnostic=missing_executable; exit 1; fi
done
mkdir "$w/home"
stage=namespace_create
[[ ! -e "/run/netns/$ns" ]]
sudo ip netns add "$ns"; owns=1
inode=$(sudo stat -Lc %i "/run/netns/$ns"); [[ $inode =~ ^[0-9]+$ ]]
sudo ip -n "$ns" link set lo up
inside(){ sudo -n ip netns exec "$ns" env -i PATH="$cleanpath" HOME="$w/home" "$@"; }
looponly(){
  local link rt4 rt6
  link=$(sudo ip -n "$ns" -j link show) || return 1
  rt4=$(sudo ip -n "$ns" route show default) || return 1
  rt6=$(sudo ip -n "$ns" -6 route show default) || return 1
  python3 -c 'import json,sys;a=json.load(sys.stdin);sys.exit(not (len(a)==1 and a[0]["ifname"]=="lo" and "UP" in a[0]["flags"]))' <<<"$link" &&
  [[ -z "$rt4" && -z "$rt6" ]]
}
stage=namespace_isolation; looponly; no_uplink=true
cat > "$w/ctd.toml" <<TOML
version = 2
root = "$w/cr"
state = "$w/cs"
disabled_plugins = ["io.containerd.grpc.v1.cri","io.containerd.cri.v1.runtime","io.containerd.cri.v1.images","io.containerd.nri.v1.nri"]
[grpc]
  address = "$w/c.sock"
[ttrpc]
  address = "$w/ct.sock"
[debug]
  address = "$w/cdebug.sock"
[metrics]
  address = ""
TOML
# No runner credentials, host Docker socket, workloads, app binaries, images, or production configuration.
stage=containerd_start; c_out=timeout
inside containerd --config "$w/ctd.toml" >"$w/c.log" 2>&1 & cproc=$!
for _ in {1..18}; do
  if [[ -S "$w/c.sock" ]] && inside timeout 2s ctr --address "$w/c.sock" version >/dev/null 2>&1; then c_ready=true; c_out=ready; break; fi
  kill -0 "$cproc" 2>/dev/null || { c_out=exited; break; }; sleep 1
done
[[ $c_ready = true ]]
# Both actual daemon PIDs (not sudo wrapper PIDs) must have this namespace at the kernel level.
owned_pid(){
  local name=$1 ids p comm found=0
  ids=$(sudo ip netns pids "$ns") || return 1
  for p in $ids; do
    [[ $p =~ ^[0-9]+$ ]] || return 1
    comm=$(sudo cat "/proc/$p/comm" 2>/dev/null) || continue
    if [[ "$comm" = "$name" && "$(sudo stat -Lc %i "/proc/$p/ns/net" 2>/dev/null)" = "$inode" ]]; then ((found+=1)); fi
  done
  [[ $found = 1 ]]
}
stage=containerd_provenance; owned_pid containerd
printf '{}\n' >"$w/daemon.json"
stage=dockerd_start; d_out=timeout
inside dockerd --config-file "$w/daemon.json" --host "unix://$w/d.sock" --pidfile "$w/d.pid" \
  --data-root "$w/state" --exec-root "$w/exec" --storage-driver overlay2 \
  --bridge none --ip 127.0.0.1 --containerd "$w/c.sock" --containerd-namespace hypou35 --containerd-plugins-namespace hypou35plugins \
  >"$w/d.log" 2>&1 & dproc=$!
for _ in {1..25}; do
  if [[ -S "$w/d.sock" ]] && inside timeout 2s docker --host "unix://$w/d.sock" version --format '{{.Server.Version}}' >/dev/null 2>&1; then d_ready=true; d_out=ready; break; fi
  kill -0 "$dproc" 2>/dev/null || { d_out=exited; break; }; sleep 1
done
[[ $d_ready = true ]]
stage=dockerd_provenance; owned_pid dockerd; owned_pid containerd
[[ "$(inside timeout 4s docker --host "unix://$w/d.sock" info -f '{{.DockerRootDir}}')" = "$w/state" ]]
stage=postconditions; looponly
tcp=$(inside ss -H -lnt)
[[ -z "$tcp" ]]
provenance=true; stage=passed
