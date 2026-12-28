#!/bin/sh
# Pilotos KNCR11/KNSC11/KNUQ11, apenas datas trimestrais explícitas; por padrão, guarda o PDF sem conciliar.
# Executar em ambiente local/de teste com a imagem backend atualizada e dados CVM já importados, se conciliar.
set -eu

cd "$(dirname "$0")/.."
conciliar=false
ticker=KNCR11
case "${1:-}" in
  --ticker=KNCR11|--ticker=KNSC11|--ticker=KNUQ11) ticker="${1#--ticker=}"; shift ;;
esac
if [ "${1:-}" = "--conciliar" ]; then
  conciliar=true
  shift
fi

uso() { echo "Uso: $0 [--ticker=KNCR11|KNSC11|KNUQ11] [--conciliar] AAAA-MM-DD [AAAA-MM-DD ...]" >&2; exit 2; }
test "$#" -ge 1 && test "$#" -le 12 || uso
n=$#
for data in "$@"; do
  case "$data" in
    [0-9][0-9][0-9][0-9]-03-31|[0-9][0-9][0-9][0-9]-06-30|[0-9][0-9][0-9][0-9]-09-30|[0-9][0-9][0-9][0-9]-12-31)
      set -- "$@" "--fundo.data-referencia=$data" ;;
    *) uso ;;
  esac
done
shift "$n"

docker compose up -d --wait postgres
exec docker compose run --rm --no-deps backend \
  --spring.main.web-application-type=none \
  --fundo.importar-relatorios-fii-papel=true "--fundo.ticker=$ticker" \
  "--fundo.conciliar-fii-papel=$conciliar" "$@"
