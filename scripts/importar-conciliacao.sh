#!/bin/sh
# Extrai a tabela de devedores dos Relatórios Gerenciais do RURA11 já guardados (por importar-carteira.sh) e concilia
# cada trimestre com CDA, com o histórico dos trimestres anteriores. Não vai ao Fundos.NET.
# Rodar de novo não grava nada em dobro; extrator ou regra novos substituem a extração e viram versão nova da
# conciliação, sem apagar a anterior.
set -eu

cd "$(dirname "$0")/.."
test "$#" -eq 0 || { echo "Uso: $0" >&2; exit 2; }
docker compose up -d --wait postgres
exec docker compose run --rm --no-deps backend \
  --spring.main.web-application-type=none --fundo.importar-conciliacao=true
