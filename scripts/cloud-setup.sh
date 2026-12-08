#!/usr/bin/env bash
# Prepara um container do Codex Cloud ou do Claude Code na web.
# Espelha a instalação de .github/workflows/verify.yml (Node 22, npm ci).
# Node >=22 <25 (engines; .npmrc tem engine-strict).
# Idempotente. Nunca cria .env nem define credenciais.
set -euo pipefail
cd "$(dirname "$0")/.."

node_ok() { node -e 'const a=+process.versions.node.split(".")[0];process.exit(a>=22&&a<25?0:1)' 2>/dev/null; }
if ! node_ok; then
  if [ -s "${NVM_DIR:-$HOME/.nvm}/nvm.sh" ]; then
    # shellcheck disable=SC1091
    . "${NVM_DIR:-$HOME/.nvm}/nvm.sh"
    nvm install 22 >/dev/null && nvm alias default 22 >/dev/null
  fi
  node_ok || { echo "Node >=22 <25 indisponível neste ambiente" >&2; exit 1; }
fi

npm ci --no-audit --no-fund

echo "CLOUD_SETUP_OK node=$(node --version)"
