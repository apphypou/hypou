#!/usr/bin/env bash
set -Eeuo pipefail
umask 077
[[ $# = 2 && ${GITHUB_ACTIONS:-} = true && ${RUNNER_ENVIRONMENT:-} = github-hosted && ${GITHUB_REPOSITORY:-} = apphypou/hypou && ${GITHUB_REF:-} = refs/heads/kmp-native/j20-apple-qa && ${GITHUB_RUN_ATTEMPT:-} = 1 ]]
[[ $1 = /*/bin/java && -x $1 && ! -L $1 && $2 =~ ^/tmp/hypou-kmp-build[.][A-Za-z0-9]{8}/lib$ && -d $2 && ! -L $2 ]]
exec python3 -I -B "$(dirname "$0")/local_stack.py" "$1" "$2"
