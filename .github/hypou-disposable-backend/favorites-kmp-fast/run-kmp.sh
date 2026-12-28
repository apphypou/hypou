#!/usr/bin/env bash
# Build only the hash-reviewed JVM input closure before creating any fixture.
set -Eeuo pipefail
umask 077
[[ ${GITHUB_ACTIONS:-} = true && ${RUNNER_ENVIRONMENT:-} = github-hosted && ${RUNNER_OS:-} = Linux && ${RUNNER_ARCH:-} = X64 ]]
[[ ${GITHUB_REPOSITORY:-} = apphypou/hypou && ${GITHUB_REF:-} = refs/heads/kmp-native/j20-apple-qa && ${GITHUB_RUN_ATTEMPT:-} = 1 ]]
assetdir=$(cd -P -- "$(dirname -- "$0")" && pwd -P)
root=$(git rev-parse --show-toplevel)
[[ $assetdir = "$root/.github/hypou-disposable-backend/favorites-kmp-fast" ]]
out="$RUNNER_TEMP/hypou-kmp-build-summary.json"; [[ ! -e $out ]]
wbuild=$(mktemp -d /tmp/hypou-kmp-build.XXXXXXXX)
compiled=false; invoked=false; buildclean=false; stage=java
cleanup_build() {
  local rc=$?
  trap - EXIT
  set +e
  if [[ "$wbuild" =~ ^/tmp/hypou-kmp-build[.][A-Za-z0-9]{8}$ && -d "$wbuild" && ! -L "$wbuild" ]]; then
    # lib is read-only during the child lifetime; owner can reopen for cleanup.
    if [[ -d "$wbuild/lib" && ! -L "$wbuild/lib" ]]; then chmod 700 "$wbuild/lib" || rc=1; fi
    rm -rf --one-file-system -- "$wbuild" && [[ ! -e $wbuild ]] && buildclean=true
  fi
  [[ $buildclean = true ]] || rc=1
  printf '{"nativeKmpCompiled":%s,"fixtureInvoked":%s,"buildCleanupVerified":%s,"buildStage":"%s","exitCode":%d}\n' "$compiled" "$invoked" "$buildclean" "$stage" "$rc" >"$out"
  exit "$rc"
}
trap cleanup_build EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
[[ -d ${JAVA_HOME_17_X64:-} ]]
java=$(realpath -e "$JAVA_HOME_17_X64/bin/java")
java_home=$(dirname "$(dirname "$java")")
[[ $java = /*/bin/java && -x $java && ! -L $java ]]
"$java" -version >"$wbuild/java.log" 2>&1
grep -Eq '^(openjdk|java) version "17\.' "$wbuild/java.log"
stage=inputs
mkdir -m 700 "$wbuild/project" "$wbuild/gradle-cache" "$wbuild/home" "$wbuild/empty"
python3 -I -B - "$root" "$assetdir" "$wbuild/project" <<'PY'
import json,sys,hashlib,re
from pathlib import Path
root,assets,out=map(Path,sys.argv[1:])
rows=json.loads((assets/'kmp-inputs.json').read_bytes())
assert len(rows)==53 and len({r['path'] for r in rows})==len(rows)
for row in rows:
    name=row['path']
    assert re.fullmatch(r'native-kmp/[A-Za-z0-9_./-]+',name) and '..' not in name.split('/')
    src=root/name
    assert src.is_file() and not src.is_symlink() and src.resolve()==src
    b=src.read_bytes()
    assert len(b)==row['size'] and hashlib.sha256(b).hexdigest()==row['sha256']
    target=out/Path(name).relative_to('native-kmp')
    target.parent.mkdir(parents=True,exist_ok=True)
    target.write_bytes(b)
    target.chmod(int(row['mode'],8))
driver=out/'feature-account/src/jvmMain/kotlin/app/hypou/fixture/FixtureMain.kt'
driver.parent.mkdir(parents=True,exist_ok=True)
with driver.open('xb') as f: f.write((assets/'FixtureMain.kt').read_bytes())
build=out/'feature-account/build.jvm.gradle.kts'
with build.open('ab') as f: f.write(b'\n'+(assets/'package.jvm.gradle.kts').read_bytes()+b'\n')
PY
stage=gradle
# Public pinned Gradle/dependency retrieval only, no fixture exists and no key/DB config is in process env.
(
  cd "$wbuild/project"
  timeout -k 10s 900s env -i PATH="$java_home/bin:/usr/bin:/bin" HOME="$wbuild/home" LANG=C.UTF-8 JAVA_HOME="$java_home" GRADLE_USER_HOME="$wbuild/gradle-cache" \
    bash ./gradlew --no-daemon --console=plain -PjvmOnly=true -Pkotlin.compiler.execution.strategy=in-process :feature-account:stageHypouFixtureClasspath
) >"$wbuild/gradle.log" 2>&1
stage=classpath
python3 -I -B - "$wbuild" <<'PY'
from pathlib import Path
import os,re,sys,zipfile,shutil
w=Path(sys.argv[1])
source=w/'project/feature-account/build/hypou-fixture/lib'
files=list(source.iterdir())
assert 2<=len(files)<=64 and sum(p.stat().st_size for p in files)<=250*1024*1024
entry='app/hypou/fixture/FixtureMainKt.class'; core='app/hypou/account/AccountService.class'
hits=[]; required={name:0 for name in ["app/hypou/market/A1MarketTransport.class","app/hypou/market/RemoteMarketplace.class","app/hypou/market/DurableMarketplace.class","app/hypou/comms/CommsSession.class","app/hypou/explore/ExploreReadPort.class"]}
for p in files:
    assert p.is_file() and not p.is_symlink() and re.fullmatch(r'[A-Za-z0-9_.+-]+\.jar',p.name)
    with zipfile.ZipFile(p) as z:
        names=z.namelist()
        for name in required: required[name]+=names.count(name)
        assert names.count(entry)<=1 and names.count(core)<=1
        if entry in names or core in names: hits.append((entry in names, core in names))
assert hits==[(True,True)] and all(v==1 for v in required.values())
lib=w/'lib'; lib.mkdir(mode=0o700)
for p in files:
    dest=lib/p.name
    shutil.copyfile(p,dest);dest.chmod(0o444)
# Nobody can access the private source, build log, or tool cache; only the read-only jar closure.
lib.chmod(0o555);w.chmod(0o755)
PY
compiled=true
stage=fixture
invoked=true
(
  cd "$wbuild/empty"
  timeout -k 10s 900s bash "$assetdir/candidate.sh" "$java" "$wbuild/lib"
)
