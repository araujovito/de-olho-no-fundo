#!/bin/sh
# Importa o motor da holding da Itaúsa, 30/09/2026 (docs/itausa-motor.md): conciliações de participação, equivalência
# e proventos, e a soma das partes publicada. Lê arquivos já baixados, montados só para leitura:
#
#   HOLDING_DADOS=~/Documents/de-olho-no-fundo-dados ./scripts/importar-holding.sh
#
# A pasta precisa de cvm-cia/itr_cia_aberta_2026.zip, cvm-cia/fre_cia_aberta_2026.zip e
# itausa/itr-2026-09-30-doc162174-v1.zip (pacote do ITR baixado do RAD, com o PDF). Uma regra bloqueante reprovada
# recusa tudo; rodar de novo com os mesmos arquivos não grava nada.
set -eu

cd "$(dirname "$0")/.."
test "$#" -eq 0 || { echo "Uso: HOLDING_DADOS=/caminho $0" >&2; exit 2; }
test -n "${HOLDING_DADOS:-}" || { echo "Defina HOLDING_DADOS" >&2; exit 2; }
dados=$(cd "$HOLDING_DADOS" && pwd)
test -f "$dados/cvm-cia/itr_cia_aberta_2026.zip" || { echo "Sem cvm-cia/itr_cia_aberta_2026.zip em $dados" >&2; exit 2; }
test -f "$dados/cvm-cia/fre_cia_aberta_2026.zip" || { echo "Sem cvm-cia/fre_cia_aberta_2026.zip em $dados" >&2; exit 2; }
test -f "$dados/itausa/itr-2026-09-30-doc162174-v1.zip" || { echo "Sem o pacote do ITR em $dados/itausa" >&2; exit 2; }
docker compose up -d --wait postgres
exec docker compose run --rm --no-deps \
  -v "$dados":/dados/holding:ro \
  backend --spring.main.web-application-type=none --fundo.importar-holding=true \
  --holding.cvm=/dados/holding/cvm-cia --holding.itr=/dados/holding/itausa/itr-2026-09-30-doc162174-v1.zip
