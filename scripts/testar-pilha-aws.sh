#!/usr/bin/env bash
# Smoke test local das imagens de produção. Não usa AWS nem bases existentes.
set -euo pipefail
cd "$(dirname "$0")/.."

export FUNDO_SENHA_DO_BANCO=smoke-apenas
export FUNDO_BIND_FRONTEND="127.0.0.1:${FUNDO_SMOKE_PORT:-18799}"
export FUNDO_LIMITE_BACKEND=768m
url="http://$FUNDO_BIND_FRONTEND/"
compose=(docker compose --env-file /dev/null -p "fundo-smoke-$$-${RANDOM}" -f compose.aws.yaml)
temporario=$(mktemp -d)
limpar() {
  local rc=$?
  if ((rc)); then "${compose[@]}" logs --no-color || true; fi
  "${compose[@]}" down -v >/dev/null || true
  rm -r -- "$temporario"
}
trap limpar EXIT

"${compose[@]}" config --quiet
"${compose[@]}" up --build --wait --wait-timeout 240
curl -fsS --max-time 15 "$url" -o "$temporario/vazia.html"
grep -Fq 'Ainda não há informes importados' "$temporario/vazia.html"
# A carteira da CDA fica em /carteira desde que a home passou a mostrar só as respostas.
curl -fsS --max-time 15 "${url}carteira" -o "$temporario/carteira-vazia.html"
grep -Fq "Nenhuma CDA vigente e validada disponível" "$temporario/carteira-vazia.html"

"${compose[@]}" exec -T postgres psql -v ON_ERROR_STOP=1 -U fundo -d fundos \
  < scripts/fixtures/pilha-aws.sql
api() {
  "${compose[@]}" exec -T backend wget -qO- "http://127.0.0.1:8080/api/fundos/rura11/$1"
}
api 'carteiras/atual' | jq -e '
  .resumo.documento.id == 999001 and .resumo.temRestricoes == true
  and (.posicoes | length) == 1 and .posicoes[0].emissor.nome == "Emissor Sintetico Smoke"
'
api 'serie-longa' | jq -e '[.serie[].pontos[].regime] | (index("FII") != null and index("FIAGRO") != null)'
curl -fsS --max-time 15 "$url" -o "$temporario/ficha.html"
grep -Fq 'Base importada' "$temporario/ficha.html"
curl -fsS --max-time 15 "${url}carteira" -o "$temporario/carteira.html"
grep -Fq 'CDA importada' "$temporario/carteira.html"
grep -Fq 'Emissor Sintetico Smoke' "$temporario/carteira.html"
for pagina in ficha carteira; do
  if grep -Fq 'Emissor Restrito Smoke' "$temporario/$pagina.html"; then
    echo "A página $pagina expôs uma posição restrita." >&2
    exit 1
  fi
done
printf '%s\n' 'OK: Next.js, API, PostgreSQL, série FII/FIAGRO e exclusão de posição restrita.'
