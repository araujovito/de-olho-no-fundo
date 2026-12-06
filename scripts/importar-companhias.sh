#!/bin/sh
set -eu

# Importa o universo de companhias abertas (cadastro da CVM) e, para ele, a camada larga da DFP e do ITR e os fatos
# relevantes e comunicados do IPE (ZIPs anuais da CVM).
#
#   ./scripts/importar-companhias.sh                 # tudo: DFP 2023-2025, ITR 2023-2026, IPE 2024-2026
#   ./scripts/importar-companhias.sh itr             # só o ITR, nos anos padrão
#   ./scripts/importar-companhias.sh itr ipe 2026    # ITR e IPE de 2026
#   ./scripts/importar-companhias.sh 2025            # os três conjuntos, só 2025
#
# Rodar de novo não grava nada em dobro.
cd "$(dirname "$0")/.."
argumentos=""
conjuntos=""
for arg in "$@"; do
  case "$arg" in
    [0-9][0-9][0-9][0-9]) argumentos="$argumentos --companhias.ano=$arg" ;;
    dfp | itr | ipe) conjuntos="${conjuntos:+$conjuntos,}$arg" ;;
    *) echo "Uso: $0 [dfp|itr|ipe ...] [AAAA ...]" >&2; exit 2 ;;
  esac
done
if [ -n "$conjuntos" ]; then argumentos="$argumentos --companhias.conjuntos=$conjuntos"; fi
docker compose up -d --wait postgres
# shellcheck disable=SC2086
exec docker compose run --rm --no-deps backend \
  --spring.main.web-application-type=none --fundo.importar-companhias=true $argumentos
