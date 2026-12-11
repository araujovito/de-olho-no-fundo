#!/bin/sh
set -eu

# Importa a cadeia societária do Formulário de Referência (FRE) da CVM: participações em sociedades, posição
# acionária (pessoa física só somada, sem nome nem CPF), capital social e distribuição do capital, de 2023 a 2026, para
# as companhias do universo e para a camada funda Itaúsa (docs/itausa-fre.md).
#
#   ./scripts/importar-itausa-fre.sh                 # baixa da CVM os ZIPs de 2023 a 2026
#   ./scripts/importar-itausa-fre.sh 2026            # só 2026
#   FUNDO_CVM_CIA_DADOS=~/Documents/de-olho-no-fundo-dados/cvm-cia ./scripts/importar-itausa-fre.sh
#                                                    # lê fre_cia_aberta_AAAA.zip do diretório, sem ir à rede
#
# O universo de bolsa vem do cadastro já importado (./scripts/importar-companhias.sh); sem ele, só a camada funda
# Itaúsa entra. Rodar de novo não grava nada em dobro; um documento já gravado com conteúdo diferente faz a
# importação falhar, sem sobrescrever.
cd "$(dirname "$0")/.."
argumentos=""
for arg in "$@"; do
  case "$arg" in
    [0-9][0-9][0-9][0-9]) argumentos="$argumentos --fre.ano=$arg" ;;
    *) echo "Uso: $0 [AAAA ...]" >&2; exit 2 ;;
  esac
done
# A lista contém apenas opções construídas de anos já validados.
# shellcheck disable=SC2086
set -- backend --spring.main.web-application-type=none --fundo.importar-fre=true $argumentos
if [ -n "${FUNDO_CVM_CIA_DADOS:-}" ]; then
  dados=$(cd "$FUNDO_CVM_CIA_DADOS" && pwd)
  set -- -v "$dados:/dados/cvm-cia:ro" "$@" --fre.dir=/dados/cvm-cia
fi
docker compose up -d --wait postgres
exec docker compose run --rm --no-deps "$@"
