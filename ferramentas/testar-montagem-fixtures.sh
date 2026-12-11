#!/usr/bin/env bash
# Confere o repasse dos acervos oficiais ao Maven sem iniciar Docker ou ler esses acervos.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/bin" "$tmp/acervo CVM" "$tmp/acervo holding"
export REGISTRO="$tmp/log" PATH="$tmp/bin:$PATH"
cat >"$tmp/bin/docker" <<'DOCKER'
#!/bin/sh
printf '<%s>\n' "$@" > "$REGISTRO"
DOCKER
chmod +x "$tmp/bin/docker"
export CVM_CIA_DADOS="$tmp/acervo CVM" HOLDING_DADOS="$tmp/acervo holding"
tem() { grep -Fqx -- "<$1>" "$REGISTRO" || { echo "Argumento ausente ou quebrado: $1" >&2; exit 1; }; }

ferramentas/testar.sh verify -Dit.test=FreDocumentosOficiaisIT
tem "$CVM_CIA_DADOS:/dados/cvm-cia:ro"
tem 'CVM_CIA_DADOS=/dados/cvm-cia'
tem "$HOLDING_DADOS:/dados/holding:ro"
tem 'HOLDING_DADOS=/dados/holding'
tem 'verify'
tem '-Dit.test=FreDocumentosOficiaisIT'

( unset CVM_CIA_DADOS HOLDING_DADOS; ferramentas/testar.sh )
tem 'verify'
if grep -Eq 'CVM_CIA_DADOS|HOLDING_DADOS' "$REGISTRO"; then
  echo 'A execução padrão não deve montar dados externos' >&2
  exit 1
fi
: > "$REGISTRO"
if CVM_CIA_DADOS="$tmp/ausente" ferramentas/testar.sh 2>"$tmp/erro"; then
  echo 'Diretório informado e inválido não deve iniciar Docker' >&2
  exit 1
fi
test ! -s "$REGISTRO"
grep -q CVM_CIA_DADOS "$tmp/erro"
printf '%s\n' 'Montagem para testes oficiais: três cenários passaram.'
