#!/bin/sh
set -eu

# Importa todas as contas da DFP e do ITR (BPA, BPP, DRE, DRA, DFC, DMPL e DVA; individual e consolidado; todas as
# versões que os arquivos trazem) das companhias da camada funda Itaúsa (backend/src/main/resources/itausa/
# camada-funda.json). Ver docs/itausa-demonstracoes.md.
#
#   ./scripts/importar-itausa-demonstracoes.sh               # DFP 2021-2025 e ITR 2021-2026, baixados da CVM
#   ./scripts/importar-itausa-demonstracoes.sh itr 2026      # só o ITR de 2026
#   CVM_CIA_DADOS=~/Documents/de-olho-no-fundo-dados/cvm-cia ./scripts/importar-itausa-demonstracoes.sh
#                                                            # lê os ZIPs já baixados, com os nomes da CVM
#
# Rodar de novo não grava nada em dobro.
cd "$(dirname "$0")/.."
argumentos=""
conjuntos=""
for arg in "$@"; do
  case "$arg" in
    [0-9][0-9][0-9][0-9]) argumentos="$argumentos --demonstracoes.ano=$arg" ;;
    dfp | itr) conjuntos="${conjuntos:+$conjuntos,}$arg" ;;
    *) echo "Uso: $0 [dfp|itr ...] [AAAA ...]" >&2; exit 2 ;;
  esac
done
if [ -n "$conjuntos" ]; then argumentos="$argumentos --demonstracoes.conjuntos=$conjuntos"; fi
# A lista contém apenas opções construídas de anos e conjuntos já validados.
# shellcheck disable=SC2086
set -- backend --spring.main.web-application-type=none --fundo.importar-itausa-demonstracoes=true $argumentos
if [ -n "${CVM_CIA_DADOS:-}" ]; then
  dados=$(cd "$CVM_CIA_DADOS" && pwd)
  set -- -v "$dados:/dados:ro" "$@" --demonstracoes.dir=/dados
fi
docker compose up -d --wait postgres
exec docker compose run --rm --no-deps "$@"
