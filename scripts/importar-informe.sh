#!/bin/sh
set -eu

cd "$(dirname "$0")/.."
case "${1:-}" in
  --janela) argumento=--fundo.janela ;;
  [0-9][0-9][0-9][0-9]-[0-9][0-9]) argumento="--fundo.competencia=$1" ;;
  *) echo "Uso: $0 AAAA-MM | --janela" >&2; exit 2 ;;
esac
test "$#" -eq 1 || exit 2
docker compose up -d --wait postgres
exec docker compose run --rm --no-deps backend \
  --spring.main.web-application-type=none --fundo.importar-informe=true "$argumento"
