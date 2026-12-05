#!/usr/bin/env bash
# Confere (check) ou aplica (apply) o palantir-java-format só nos arquivos Java alterados desde o ponto em que o
# branch saiu de <base> (padrão: origin/main), incluindo mudanças ainda não commitadas e arquivos novos.
# O código que ninguém tocou não é reformatado: uma reformatação geral conflitaria com todos os branches abertos.
# Por que assim, e não o ratchetFrom do Spotless: docs/decisoes.md.
#
#   ./ferramentas/formatacao.sh check            # o CI roda isto
#   ./ferramentas/formatacao.sh apply            # formata o que você alterou
#   ./ferramentas/formatacao.sh check <commit>   # outra base (o CI usa o commit anterior ao push no main)
#
# Usa o mvn local se houver; senão, o Maven em contêiner de ferramentas/testar.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
acao="${1:-}"
base="${2:-origin/main}"
case "$acao" in
  check | apply) ;;
  *) echo "Uso: $0 check|apply [base]" >&2; exit 2 ;;
esac
if ! git rev-parse --verify -q "$base^{commit}" >/dev/null; then
  echo "Base '$base' não encontrada (no CI, o checkout precisa de fetch-depth: 0)." >&2
  exit 2
fi
desde="$(git merge-base "$base" HEAD)"

mapfile -t arquivos < <(
  {
    git diff --name-only --diff-filter=ACMR "$desde" -- 'backend/src/*.java'
    git ls-files --others --exclude-standard -- 'backend/src/*.java'
  } | sort -u
)
if [ "${#arquivos[@]}" -eq 0 ]; then
  echo "Nenhum arquivo Java alterado desde $base."
  exit 0
fi
printf 'Formatação (%s) de %d arquivo(s) alterado(s) desde %s:\n' "$acao" "${#arquivos[@]}" "$base"
printf '  %s\n' "${arquivos[@]}"

# -DspotlessFiles recebe expressões regulares separadas por vírgula, comparadas com o caminho absoluto
padroes=""
for f in "${arquivos[@]}"; do
  padroes="${padroes:+$padroes,}.*/${f//./\\.}"
done

if command -v mvn >/dev/null; then
  mvn -B -ntp -f backend/pom.xml "spotless:$acao" "-DspotlessFiles=$padroes"
else
  ./ferramentas/testar.sh "spotless:$acao" "-DspotlessFiles=$padroes"
fi
