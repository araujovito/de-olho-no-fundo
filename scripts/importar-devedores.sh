#!/bin/sh
# Importa o dossiê de devedores (docs/matriz-exposicao.md) do diretório do levantamento: inventario.json,
# documentos.json e o XML de cada Informe Mensal (<id>.xml). O diretório fica fora do repositório e é montado só para
# leitura; o caminho vem da variável FUNDO_DEVEDORES_DADOS. A classificação dos trechos vai junto com o código
# (backend/src/main/resources/devedores/classificacao-trechos.csv).
#
#   FUNDO_DEVEDORES_DADOS=~/Documents/de-olho-no-fundo-dados/devedores-2026-12 ./scripts/importar-devedores.sh
#
# Não vai à rede. Rodar de novo não grava evento em dobro; o retrato de cada devedor (linhas, atributos, divergências)
# passa a ser o do inventário importado por último.
set -eu

cd "$(dirname "$0")/.."
: "${FUNDO_DEVEDORES_DADOS:?defina FUNDO_DEVEDORES_DADOS com o diretório que tem inventario.json e documentos.json}"
for arquivo in inventario.json documentos.json; do
  test -f "$FUNDO_DEVEDORES_DADOS/$arquivo" || { echo "Sem $arquivo em $FUNDO_DEVEDORES_DADOS" >&2; exit 2; }
done
dados=$(cd "$FUNDO_DEVEDORES_DADOS" && pwd)
docker compose up -d --wait postgres
exec docker compose run --rm --no-deps -v "$dados":/dados/devedores:ro \
  backend --spring.main.web-application-type=none --fundo.importar-devedores=true --devedores.dir=/dados/devedores
