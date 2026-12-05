#!/bin/sh
set -eu

# Importa os informes mensal e trimestral do período FII do RURA11 (CVM, um ZIP anual por vez).
# Sem argumento: 2022 a 2025. Com argumento: só os anos dados (AAAA ...).
cd "$(dirname "$0")/.."
argumentos=""
for ano in "$@"; do
  case "$ano" in
    [0-9][0-9][0-9][0-9]) argumentos="$argumentos --fundo.ano=$ano" ;;
    *) echo "Uso: $0 [AAAA ...]" >&2; exit 2 ;;
  esac
done
docker compose up -d --wait postgres
# shellcheck disable=SC2086
exec docker compose run --rm --no-deps backend \
  --spring.main.web-application-type=none --fundo.importar-serie-fii=true $argumentos
