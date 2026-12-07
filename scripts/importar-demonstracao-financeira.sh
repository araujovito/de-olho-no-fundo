#!/bin/sh
# Guarda as Demonstrações Financeiras do RURA11 que estão no diretório da coleta e lê de cada uma os títulos de crédito
# (CRA, CRI, CPR), as notas e as provisões (docs/evidencias-credito.md). Não vai ao Fundos.NET.
# O diretório é o mesmo da coleta do look-through (manifesto.tsv e 42479593000160/<id>.pdf), montado só para leitura;
# o caminho vem de FUNDO_DF_DADOS. Sem a variável, relê só as DFs já guardadas no banco.
# Rodar de novo não grava nada em dobro; leitura diferente (extrator corrigido) substitui a anterior.
set -eu

cd "$(dirname "$0")/.."
test "$#" -eq 0 || { echo "Uso: [FUNDO_DF_DADOS=/caminho] $0" >&2; exit 2; }
docker compose up -d --wait postgres
if [ -z "${FUNDO_DF_DADOS:-}" ]; then
  exec docker compose run --rm --no-deps backend \
    --spring.main.web-application-type=none --fundo.importar-df=true
fi
test -f "$FUNDO_DF_DADOS/manifesto.tsv" || { echo "Sem manifesto.tsv em $FUNDO_DF_DADOS" >&2; exit 2; }
dados=$(cd "$FUNDO_DF_DADOS" && pwd)
exec docker compose run --rm --no-deps \
  -v "$dados":/dados/df:ro -e FUNDO_DF_DADOS=/dados/df \
  backend --spring.main.web-application-type=none --fundo.importar-df=true
