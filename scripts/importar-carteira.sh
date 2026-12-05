#!/bin/sh
# Coleta no Fundos.NET as CDAs e os relatórios gerenciais do RURA11 que ainda não estão no banco,
# guarda o arquivo original e importa as CDAs. Rodar de novo não baixa nem grava nada em dobro.
set -eu

cd "$(dirname "$0")/.."
test "$#" -eq 0 || { echo "Uso: $0" >&2; exit 2; }
docker compose up -d --wait postgres
exec docker compose run --rm --no-deps backend \
  --spring.main.web-application-type=none --fundo.importar-carteira=true
