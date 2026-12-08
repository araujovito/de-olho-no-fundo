#!/bin/sh
set -eu

# Importa as séries de fatores externos (docs/fatores-externos.md): ENSO (NOAA/CPC), Pink Sheet (Banco Mundial),
# diesel S10 por UF (ANP) e levantamento de safra (Conab).
#
#   ./scripts/importar-fatores.sh                  # todas as fontes
#   ./scripts/importar-fatores.sh enso anp         # só as fontes pedidas
#   ./scripts/importar-fatores.sh anp 2026         # ANP só com os arquivos mensais de 2026 em diante
#
# Rodar de novo não grava nada em dobro; um valor revisado pela fonte vira a versão seguinte do ponto.
cd "$(dirname "$0")/.."
argumentos=""
fontes=""
for arg in "$@"; do
  case "$arg" in
    [0-9][0-9][0-9][0-9]) argumentos="$argumentos --fatores.anp-desde=$arg" ;;
    enso | pinksheet | anp | conab) fontes="${fontes:+$fontes,}$arg" ;;
    *) echo "Uso: $0 [enso|pinksheet|anp|conab ...] [AAAA]" >&2; exit 2 ;;
  esac
done
if [ -n "$fontes" ]; then argumentos="$argumentos --fatores.fontes=$fontes"; fi
docker compose up -d --wait postgres
# shellcheck disable=SC2086
exec docker compose run --rm --no-deps backend \
  --spring.main.web-application-type=none --fundo.importar-fatores=true $argumentos
