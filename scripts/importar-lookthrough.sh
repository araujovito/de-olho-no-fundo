#!/bin/sh
# Calcula o look-through do RURA11 a partir do diretório da coleta (docs/lookthrough.md) e grava uma versão por
# competência. O diretório fica fora do repositório e é montado só para leitura; o caminho vem da variável
# FUNDO_LOOKTHROUGH_DADOS. Sem argumento: todas as competências com CDA do RURA11 no manifesto.
# Rodar de novo não grava nada em dobro; resultado diferente vira versão nova, sem apagar a anterior.
set -eu

cd "$(dirname "$0")/.."
: "${FUNDO_LOOKTHROUGH_DADOS:?defina FUNDO_LOOKTHROUGH_DADOS com o diretório da coleta (o que tem manifesto.tsv)}"
test -f "$FUNDO_LOOKTHROUGH_DADOS/manifesto.tsv" || {
  echo "Sem manifesto.tsv em $FUNDO_LOOKTHROUGH_DADOS" >&2; exit 2; }
argumentos=""
for competencia in "$@"; do
  case "$competencia" in
    [0-9][0-9][0-9][0-9]-[0-9][0-9]) argumentos="$argumentos --fundo.competencia=$competencia" ;;
    *) echo "Uso: FUNDO_LOOKTHROUGH_DADOS=/caminho $0 [AAAA-MM ...]" >&2; exit 2 ;;
  esac
done
dados=$(cd "$FUNDO_LOOKTHROUGH_DADOS" && pwd)
docker compose up -d --wait postgres
# shellcheck disable=SC2086
exec docker compose run --rm --no-deps \
  -v "$dados":/dados/lookthrough:ro -e FUNDO_LOOKTHROUGH_DADOS=/dados/lookthrough \
  backend --spring.main.web-application-type=none --fundo.importar-lookthrough=true $argumentos
