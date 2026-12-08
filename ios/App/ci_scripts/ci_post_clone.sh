#!/bin/bash
# Xcode Cloud: prepara node_modules (pacotes SPM locais) e o bundle web.
set -euo pipefail

cd "${CI_PRIMARY_REPOSITORY_PATH:-$(cd "$(dirname "$0")/../../.." && pwd)}"

node_ok() {
  command -v node >/dev/null 2>&1 || return 1
  major=$(node -p 'process.versions.node.split(".")[0]')
  [ "$major" -ge 22 ] && [ "$major" -lt 25 ]
}

if ! node_ok; then
  export HOMEBREW_NO_INSTALL_CLEANUP=1 HOMEBREW_NO_AUTO_UPDATE=1
  brew install node@22
  export PATH="$(brew --prefix node@22)/bin:$PATH"
fi
node -v

npm ci
npm run build:mobile
# Nao usar `npx cap sync ios`: regenera CapApp-SPM/Package.swift (remove
# GoogleSignIn-iOS) e o packageClassList dos plugins nativos customizados.
# Exige VITE_GOOGLE_* nas variaveis de ambiente do workflow do Xcode Cloud.
npm run mobile:sync-ios
