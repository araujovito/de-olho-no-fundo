#!/bin/sh
set -eu

# Importa o universo de companhias abertas (cadastro da CVM) e a camada larga da DFP (ZIPs anuais da CVM).
# Sem argumento: DFP de 2023 a 2025. Com argumento: só os anos dados (AAAA ...). Rodar de novo não grava nada em dobro.
cd "$(dirname "$0")/.."
argumentos=""
for ano in "$@"; do
  case "$ano" in
    [0-9][0-9][0-9][0-9]) argumentos="$argumentos --companhias.ano=$ano" ;;
    *) echo "Uso: $0 [AAAA ...]" >&2; exit 2 ;;
  esac
done
docker compose up -d --wait postgres
# shellcheck disable=SC2086
exec docker compose run --rm --no-deps backend \
  --spring.main.web-application-type=none --fundo.importar-companhias=true $argumentos
