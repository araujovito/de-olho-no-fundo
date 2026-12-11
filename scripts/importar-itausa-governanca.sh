#!/bin/sh
set -eu

# Importa a governança da camada funda da Itaúsa (fase I5, docs/itausa-governanca.md): FRE (partes relacionadas,
# remuneração por órgão, auditor), FCA (valores mobiliários), CGVN e VLMO dos anos pedidos, e o arquivo de recompras
# da CVM. A lista de companhias está em backend/src/main/resources/itausa/escopo-governanca.csv.
#
#   ./scripts/importar-itausa-governanca.sh              # 2023 a 2026
#   ./scripts/importar-itausa-governanca.sh 2026         # só 2026 (o arquivo de recompras é lido sempre)
#
# Rodar de novo não grava nada em dobro. CPF não é lido; nome de pessoa física não é gravado.
cd "$(dirname "$0")/.."
argumentos=""
for arg in "$@"; do
  case "$arg" in
    [0-9][0-9][0-9][0-9]) argumentos="$argumentos --governanca.ano=$arg" ;;
    *) echo "Uso: $0 [AAAA ...]" >&2; exit 2 ;;
  esac
done
docker compose up -d --wait postgres
# shellcheck disable=SC2086
exec docker compose run --rm --no-deps backend \
  --spring.main.web-application-type=none --fundo.importar-itausa-governanca=true $argumentos
