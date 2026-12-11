#!/bin/sh
# Exercita os argumentos reais dos importadores sem Docker, banco ou acesso à rede.
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export REGISTRO="$tmp/docker.log"
mkdir -p "$tmp/bin" "$tmp/base com espacos/cvm-cia" "$tmp/base com espacos/itausa"
cat > "$tmp/bin/docker" <<'DOCKER'
#!/bin/sh
printf '<%s>\n' "$@" >> "$REGISTRO"
DOCKER
chmod +x "$tmp/bin/docker"
export PATH="$tmp/bin:$PATH"
dados="$tmp/base com espacos"
export FUNDO_CVM_CIA_DADOS="$dados/cvm-cia" CVM_CIA_DADOS="$dados/cvm-cia" HOLDING_DADOS="$dados"
export GOVERNANCA_DADOS="$dados/cvm-cia"
tem() { grep -Fqx -- "<$1>" "$REGISTRO" || { echo "Argumento ausente ou quebrado: $1" >&2; exit 1; }; }

: > "$REGISTRO"
scripts/importar-itausa-fre.sh 2025 2026
tem "$FUNDO_CVM_CIA_DADOS:/dados/cvm-cia:ro"
tem '--fre.dir=/dados/cvm-cia'
tem '--fre.ano=2025'
tem '--fre.ano=2026'

: > "$REGISTRO"
scripts/importar-itausa-demonstracoes.sh dfp itr 2025 2026
tem "$CVM_CIA_DADOS:/dados:ro"
tem '--demonstracoes.dir=/dados'
tem '--demonstracoes.conjuntos=dfp,itr'
tem '--demonstracoes.ano=2025'
tem '--demonstracoes.ano=2026'

: > "$REGISTRO"
scripts/importar-itausa-governanca.sh 2026
tem "$GOVERNANCA_DADOS:/dados/governanca:ro"
tem '--governanca.dir=/dados/governanca'
tem '--governanca.ano=2026'

: > "$REGISTRO"
( unset GOVERNANCA_DADOS; scripts/importar-itausa-governanca.sh )
tem '--fundo.importar-itausa-governanca=true'
if grep -Fq -- 'governanca.dir' "$REGISTRO"; then
  echo 'O modo padrão de governança não deve escolher um diretório local' >&2
  exit 1
fi

: > "$REGISTRO"
touch "$dados/cvm-cia/itr_cia_aberta_2026.zip" "$dados/itausa/itr-2026-09-30-doc162174-v1.zip"
if scripts/importar-holding.sh >"$tmp/erro" 2>&1; then
  echo 'O FRE é pré-requisito do motor da holding' >&2
  exit 1
fi
grep -Fq 'fre_cia_aberta_2026.zip' "$tmp/erro"
test ! -s "$REGISTRO"
touch "$dados/cvm-cia/fre_cia_aberta_2026.zip"
scripts/importar-holding.sh
tem "$dados:/dados/holding:ro"
tem '--holding.cvm=/dados/holding/cvm-cia'
printf '%s\n' 'Importadores Itaúsa: cinco cenários passaram.'
