#!/usr/bin/env bash
# One GitHub-hosted ephemeral VM; never run on user computer or a shared runner.
set -Eeuo pipefail
umask 077
[[ ${GITHUB_ACTIONS:-} = true && ${RUNNER_ENVIRONMENT:-} = github-hosted && ${RUNNER_OS:-} = Linux && ${RUNNER_ARCH:-} = X64 ]]
[[ ${GITHUB_REPOSITORY:-} = apphypou/hypou && ${GITHUB_REF:-} = refs/heads/kmp-native/j20-apple-qa && ${GITHUB_RUN_ATTEMPT:-} = 1 ]]
test ! -e supabase && test ! -e native-kmp && test ! -e .env
helper=$(realpath "$(dirname "$0")")
receipt="$RUNNER_TEMP/hypou-j34-receipt"
mkdir "$receipt"
# Short paths keep the child daemon's Unix sockets below sockaddr_un.sun_path.
work=$(mktemp -d /tmp/h34.XXXXXXXX)
ns="h34-${GITHUB_RUN_ID}"
sock="$work/docker.sock"
stage=preparation
daemon_pid=''
net_created=0
cleanup(){
  rc=$?
  trap - EXIT
  set +e
  # Clean up only this owned namespace/daemon. The hosted VM itself is destroyed after the job.
  if [[ -n "$daemon_pid" && -S "$sock" ]]; then
    timeout 8s sudo docker -H "unix://$sock" ps -aq | xargs -r timeout 30s sudo docker -H "unix://$sock" rm -fv >/dev/null 2>&1
    [[ ${PIPESTATUS[*]} = "0 0" ]] || rc=1
  fi
  if [[ $net_created = 1 ]]; then
    timeout 8s sudo ip netns pids "$ns" | xargs -r timeout 5s sudo kill -TERM >/dev/null 2>&1
    sleep 1
    timeout 8s sudo ip netns pids "$ns" | xargs -r timeout 5s sudo kill -KILL >/dev/null 2>&1
    timeout 8s sudo ip netns del "$ns" || rc=1
  fi
  if [[ -e "/run/netns/$ns" ]]; then rc=1; fi
  # Remove only this job's private randomly-created directory, never the mounted runner workspace.
  if [[ "$work" =~ ^/tmp/h34[.][a-zA-Z0-9]{8}$ && ! -e /run/netns/"$ns" && -d "$work" && ! -L "$work" ]]; then
    timeout 45s sudo rm -rf --one-file-system -- "$work" || rc=1
  fi
  [[ ! -e "$work" ]] || rc=1
  printf '{"lastStage":"%s","exitCode":%d,"namespaceRemoved":%s,"appMigrationsApplied":false,"providerActions":false}\n' "$stage" "$rc" "$([[ ! -e /run/netns/$ns ]] && echo true || echo false)" > "$receipt/status.json"
  exit "$rc"
}
trap cleanup EXIT
[[ $(uname -m) = x86_64 ]]
test ! -e "/run/netns/$ns"
test "$(df -Pk /tmp | awk 'END{print ($4>=11000000) ? "ok" : "insufficient"}')" = ok
mkdir "$work/bin" "$work/project" "$work/home"
cli_sha=2400039a779e802bd6b347e153162b6bc22e9961d160e3fabe14d032a9dffc96
curl -fsSL --proto '=https' --proto-redir '=https' --connect-timeout 15 --max-time 120 --retry 1 'https://github.com/supabase/cli/releases/download/v3.8.0/supabase_3.8.0_linux_amd64.tar.gz' -o "$work/cli.tgz"
echo "$cli_sha  $work/cli.tgz" | sha256sum -c -
tar -xzf "$work/cli.tgz" -C "$work/bin" supabase
test "$(env -i PATH=/usr/bin:/bin HOME="$work/home" SUPABASE_TELEMETRY_DISABLED=1 DO_NOT_TRACK=1 "$work/bin/supabase" --version)" = 3.8.0
# Assert this stage never exposes the four reserved QA ports on the runner's actual host.
host_clean() {
  local listeners
  listeners=$(ss -Hlt '( sport = :54321 or sport = :54322 or sport = :54323 or sport = :54324 )' 2>&1) || return 1
  [[ -z "$listeners" ]]
}
command -v ss >/dev/null
host_clean
stage=prefetch
images=()
while read -r tag digest; do
  [[ "$tag" =~ ^[a-z0-9/-]+:[a-zA-Z0-9._-]+$ && "$digest" =~ ^sha256:[0-9a-f]{64}$ ]]
  src="${tag%:*}@$digest"
  docker pull --platform linux/amd64 "$src" >/dev/null
  docker tag "$src" "$tag"
  id="$(docker image inspect --format '{{.Id}}' "$src")"
  printf '%s %s %s\n' "$tag" "$digest" "$id" >> "$work/images.lock"
  images+=("$tag")
done < "$helper/images.tsv"
test "${#images[@]}" = 6
stage=namespace
sudo ip netns add "$ns"; net_created=1
sudo ip -n "$ns" link set lo up
[[ "$(sudo ip -n "$ns" -o link show | wc -l)" -eq 1 && -z "$(sudo ip -n "$ns" route show default)" && -z "$(sudo ip -n "$ns" -6 route show default)" ]]
# Fresh standalone daemon inside a network namespace with NO hardware / uplink or veth peer to the host.
# Do not use the host containerd (it would create workloads from the wrong network namespace).
printf '{}\n' > "$work/daemon.json"
sudo ip netns exec "$ns" env -i HOME="$work/home" PATH=/usr/sbin:/usr/bin:/sbin:/bin \
  dockerd --config-file "$work/daemon.json" --host "unix://$sock" --pidfile "$work/d.pid" \
  --data-root "$work/state" --exec-root "$work/exec" --storage-driver overlay2 \
  --bridge none --ip 127.0.0.1 --containerd-namespace hypou34 --containerd-plugins-namespace hypou34plugins \
  >"$work/daemon.log" 2>&1 &
daemon_pid=$!
ready=0
for _ in {1..45}; do
  if sudo docker -H "unix://$sock" info > /dev/null 2>&1; then ready=1; break; fi
  sleep 1
done
[[ "$ready" = 1 ]]
[[ "$(sudo docker -H "unix://$sock" info -f '{{.DockerRootDir}}')" = "$work/state" ]]
[[ "$(sudo stat -Lc %i "/proc/$(sudo cat "$work/d.pid")/ns/net")" = "$(sudo stat -Lc %i "/run/netns/$ns")" ]]
stage=import
# Transfer only content-addressed pinned images; the detached daemon has no route to any registry.
docker image save "${images[@]}" | sudo docker -H "unix://$sock" load > /dev/null
mkdir "$work/project/supabase"
cp "$helper/config.toml" "$work/project/supabase/config.toml"
cp "$helper/inside.sh" "$work/inside.sh"
stage=blank-start
sudo ip netns exec "$ns" env -i PATH="$work/bin:/usr/sbin:/usr/bin:/sbin:/bin" HOME="$work/home" \
  DOCKER_HOST="unix://$sock" DO_NOT_TRACK=1 SUPABASE_TELEMETRY_DISABLED=1 \
  SUPABASE_EXPERIMENTAL_STACK_ENABLED=0 SUPABASE_USE_SLIM_IMAGES=false SUPABASE_INTERNAL_IMAGE_REGISTRY=docker.io \
  bash "$work/inside.sh" "$work" "$ns"
stage=receipt
host_clean
sudo cat "$work/receipt.json" > "$receipt/blank.json"
git rev-parse HEAD | python3 -c 'import sys,json; print(json.dumps({"qaCommit":sys.stdin.read().strip(),"backendReferenceOnly":"d0c18bde135f7a9eb674ad1a1eaec3567e40676b","backendSourceLoaded":False}))' > "$receipt/source.json"
stage=complete
