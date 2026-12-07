#!/bin/sh
# Procura os códigos da lista de acompanhamento (backend/src/main/resources/alertas/acompanhamento.json) nos
# documentos novos do Fundos.NET e grava um alerta para cada documento que cita um deles (docs/alertas.md).
# Rodar de novo não baixa nem alerta nada em dobro. Sai com erro se alguma listagem ou download falhou.
set -eu

cd "$(dirname "$0")/.."
test "$#" -eq 0 || { echo "Uso: $0" >&2; exit 2; }
docker compose up -d --wait postgres
exec docker compose run --rm --no-deps backend \
  --spring.main.web-application-type=none --fundo.verificar-alertas=true
