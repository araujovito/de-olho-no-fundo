#!/usr/bin/env bash
# Teste do scripts/deploy-ssm.sh sem AWS: "aws" e "curl" falsos no PATH. Confere o caminho feliz, o rollback
# automático quando o teste de fumaça falha, a recusa de rollback depois de migração, o "nada a fazer" e o tempo
# esgotado com o comando ainda rodando. O relógio é falso: o "sleep" falso avança o arquivo $tmp/relogio.
set -euo pipefail

raiz="$(cd "$(dirname "$0")/.." && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"' EXIT
mkdir -p "$tmp/bin"
export PATH="$tmp/bin:$PATH" GITHUB_STEP_SUMMARY="" DEPLOY_RELOGIO_TESTE="$tmp/relogio"
sha_novo=1111111111111111111111111111111111111111
sha_velho=2222222222222222222222222222222222222222

# aws falso: registra a chamada; a saída do comando remoto vem de $tmp/saida-<modo>; "sleep" não espera.
cat >"$tmp/bin/aws" <<EOF
#!/usr/bin/env bash
echo "aws \$*" >>"$tmp/chamadas"
case "\$*" in
  *send-command*)
    modo=\$(grep -o 'set -- [a-z]*' "\$(sed -n 's#.*file://\([^ ]*\).*#\1#p' <<<"\$*")" | cut -d' ' -f3)
    echo "\$modo" >"$tmp/ultimo-modo"; echo "cmd-\$modo" ;;
  *"--query Status"*)
    # consulta lenta: avança o relógio pelo que estiver em $tmp/demora-consulta
    if [[ -f "$tmp/demora-consulta" ]]; then
      echo \$((\$(cat "$tmp/relogio") + \$(cat "$tmp/demora-consulta"))) >"$tmp/relogio.novo"
      mv "$tmp/relogio.novo" "$tmp/relogio"
    fi
    if [[ -f "$tmp/erro-aws" ]]; then cat "$tmp/erro-aws" >&2; exit 254; fi
    cat "$tmp/status-\$(cat "$tmp/ultimo-modo")" 2>/dev/null || echo Success ;;
  *StandardOutputContent*) cat "$tmp/saida-\$(cat "$tmp/ultimo-modo")" ;;
  *StandardErrorContent*) echo ;;
  *create-invalidation*) echo I123 ;;
  # invalidação lenta: avança o relógio pelo que estiver em $tmp/demora-invalidacao
  *invalidation-completed*) echo \$((\$(cat "$tmp/relogio") + \$(cat "$tmp/demora-invalidacao" 2>/dev/null || echo 0))) >"$tmp/relogio.novo"
    mv "$tmp/relogio.novo" "$tmp/relogio" ;;
esac
EOF
# curl falso: registra o endereço; responde o código de $tmp/codigo-http ou, sem ele, como um site recém-publicado sem a
# DF importada: 200 nas páginas e 404 em qualquer ficha /credito/<código>.
cat >"$tmp/bin/curl" <<EOF
#!/usr/bin/env bash
url="\${*: -1}"
echo "\$url" >>"$tmp/urls"
if [[ -f "$tmp/codigo-http" ]]; then cat "$tmp/codigo-http"
elif [[ "\$url" == */credito/* ]]; then echo 404
elif [[ "\$url" == */api/saude && -f "$tmp/api-fora" ]]; then echo 503
else echo 200; fi
EOF
# sleep falso: não espera, só avança o relógio
cat >"$tmp/bin/sleep" <<EOF
#!/usr/bin/env bash
echo \$((\$(cat "$tmp/relogio") + \$1)) >"$tmp/relogio.novo"
mv "$tmp/relogio.novo" "$tmp/relogio"
EOF
chmod +x "$tmp/bin/"*

falhas=0
caso() { # caso <descrição> <rc esperado> <grep na saída> [grep nas chamadas]
  local rc=0
  : >"$tmp/chamadas"
  echo 0 >"$tmp/relogio"
  bash "$raiz/scripts/deploy-ssm.sh" --profile teste deploy "$sha_novo" >"$tmp/saida" 2>&1 || rc=$?
  if [[ "$rc" == "$2" ]] && grep -qF -- "$3" "$tmp/saida" && { [[ -z "${4:-}" ]] || grep -qF -- "$4" "$tmp/chamadas"; }; then
    echo "ok   $1"
  else
    echo "FALHA: $1 (rc=$rc)"
    sed 's/^/     | /' "$tmp/saida" "$tmp/chamadas"
    falhas=$((falhas + 1))
  fi
}

printf 'DEPLOY_ANTERIOR=%s\nDEPLOY_SERVICOS=frontend\nDEPLOY_MIGRACAO=nao\nDEPLOY_RESULTADO=ok\n' "$sha_velho" >"$tmp/saida-deploy"
printf 'DEPLOY_ANTERIOR=%s\nDEPLOY_RESULTADO=ok\n' "$sha_novo" >"$tmp/saida-rollback"

caso "no ar: invalida e passa" 0 "respondendo 200" "create-invalidation --distribution-id E1BG1J8WVBPAPY --paths /*"
# a fumaça não depende de dado carregado: passou sem a DF importada, testou /credito (a lista) e nenhuma ficha
if grep -q '/credito/' "$tmp/urls" || ! grep -qx 'https://dtzljvdhpfcyx.cloudfront.net/credito' "$tmp/urls" \
  || ! grep -qx 'https://dtzljvdhpfcyx.cloudfront.net/api/saude' "$tmp/urls"; then
  echo "FALHA: a fumaça deve testar /credito e /api/saude, e nenhuma ficha"
  sed 's/^/     | /' "$tmp/urls"
  falhas=$((falhas + 1))
else
  echo "ok   fumaça só em páginas que não dependem da carga"
fi

# API quebrada com as páginas respondendo 200 (elas mostram o aviso): a fumaça pega pela /api/saude e reverte
touch "$tmp/api-fora"
caso "API fora com páginas em 200: rollback" 1 "voltando para \`$sha_velho\`" "--comment rollback ${sha_velho:0:12}"
rm "$tmp/api-fora"

echo 500 >"$tmp/codigo-http"
caso "fumaça falha: rollback para o anterior" 1 "voltando para \`$sha_velho\`" "--comment rollback ${sha_velho:0:12}"

# invalidação lenta (2400 s): o rollback não cabe mais nos 55 min e não é enviado
echo 2400 >"$tmp/demora-invalidacao"
caso "fumaça falha sem tempo: não reverte" 1 "tempo insuficiente para rollback"
if grep -q -- '--comment rollback' "$tmp/chamadas"; then
  echo "FALHA: enviou rollback sem tempo para ele"
  falhas=$((falhas + 1))
fi
# invalidação de 1000 s: o rollback cabe, com o executionTimeout encurtado ao que sobra
echo 1000 >"$tmp/demora-invalidacao"
caso "fumaça falha com pouco tempo: rollback com executionTimeout menor" 1 "voltando para \`$sha_velho\`" \
  "--comment rollback ${sha_velho:0:12}"
tempo_rollback=$(grep -oE 'rollback [0-9a-f]{12}, executionTimeout [0-9]+' "$tmp/saida" | grep -oE '[0-9]+$' || true)
if [[ -n "$tempo_rollback" ]] && ((tempo_rollback >= 900 && tempo_rollback < 2400)); then
  echo "ok   rollback com executionTimeout de ${tempo_rollback} s, abaixo de 2400 s"
else
  echo "FALHA: o executionTimeout do rollback não foi encurtado"
  falhas=$((falhas + 1))
fi
rm "$tmp/demora-invalidacao"

sed -i 's/DEPLOY_MIGRACAO=nao/DEPLOY_MIGRACAO=sim/' "$tmp/saida-deploy"
caso "fumaça falha com migração: sem rollback" 1 "sem rollback automático"
rm "$tmp/codigo-http"

echo Failed >"$tmp/status-deploy"
printf 'DEPLOY_ANTERIOR=%s\nDEPLOY_RESULTADO=revertido\n' "$sha_velho" >"$tmp/saida-deploy"
caso "falha na instância: relata a volta sozinha" 1 "voltou sozinha"
rm "$tmp/status-deploy"

printf 'DEPLOY_ANTERIOR=%s\nDEPLOY_RESULTADO=nada\n' "$sha_novo" >"$tmp/saida-deploy"
caso "nada a fazer: não invalida" 0 "nada a fazer"
if grep -q create-invalidation "$tmp/chamadas"; then echo "FALHA: invalidou sem deploy"; falhas=$((falhas + 1)); fi

# comando que não termina: a espera vai até depois do executionTimeout (2400 s) e diz que ainda está em andamento
echo InProgress >"$tmp/status-deploy"
printf 'DEPLOY_ANTERIOR=%s\n' "$sha_velho" >"$tmp/saida-deploy"
caso "tempo esgotado: diz que o comando continua, sem rollback" 1 "tempo esgotado, comando ainda em andamento"
esperou=$(cat "$tmp/relogio")
if ((esperou <= 2400 || esperou > 3300)) || grep -qE 'create-invalidation|--comment rollback' "$tmp/chamadas"; then
  echo "FALHA: esperou ${esperou} s (fora de (2400, 3300]) ou invalidou/reverteu"
  falhas=$((falhas + 1))
else
  echo "ok   esperou ${esperou} s no relógio, além do executionTimeout de 2400 s e dentro dos 55 min"
fi
# cada consulta leva 20 s: a espera é medida no relógio, não em tentativas, e continua acabando por volta de 2700 s
echo 20 >"$tmp/demora-consulta"
caso "tempo esgotado com consulta lenta" 1 "tempo esgotado, comando ainda em andamento"
esperou=$(cat "$tmp/relogio")
if ((esperou > 2400 && esperou <= 2700 + 30)); then
  echo "ok   com consulta lenta esperou ${esperou} s, não 270 tentativas de 30 s"
else
  echo "FALHA: com consulta lenta esperou ${esperou} s"
  falhas=$((falhas + 1))
fi
rm "$tmp/demora-consulta"
rm "$tmp/status-deploy"

# a AWS CLI falha em toda consulta do status: o script não inventa "Pending" e diz que o status é desconhecido
echo "An error occurred (AccessDeniedException) when calling the GetCommandInvocation operation: negado" >"$tmp/erro-aws"
caso "erro da AWS CLI: status desconhecido, com o erro" 1 "status desconhecido (erro da AWS CLI)"
if grep -q 'AccessDeniedException' "$tmp/saida" && ! grep -qE 'create-invalidation|--comment rollback' "$tmp/chamadas"
then
  echo "ok   o erro da AWS CLI aparece e nada é invalidado nem revertido"
else
  echo "FALHA: erro da AWS CLI escondido, ou invalidou/reverteu"
  falhas=$((falhas + 1))
fi
rm "$tmp/erro-aws"

rc=0
bash "$raiz/scripts/deploy-ssm.sh" deploy abc >/dev/null 2>&1 || rc=$?
if [[ "$rc" == 2 ]]; then echo "ok   sha curto recusado"; else echo "FALHA: sha curto (rc=$rc)"; falhas=$((falhas + 1)); fi

((falhas == 0)) || { echo "$falhas falha(s)"; exit 1; }
echo "Todos os casos passaram."
