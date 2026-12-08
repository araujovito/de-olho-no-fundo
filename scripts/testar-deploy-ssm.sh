#!/usr/bin/env bash
# Teste do scripts/deploy-ssm.sh sem AWS: "aws" e "curl" falsos no PATH. Confere o caminho feliz, o rollback
# automático quando o teste de fumaça falha, a recusa de rollback depois de migração, o "nada a fazer" e o tempo
# esgotado com o comando ainda rodando.
set -euo pipefail

raiz="$(cd "$(dirname "$0")/.." && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"' EXIT
mkdir -p "$tmp/bin"
export PATH="$tmp/bin:$PATH" GITHUB_STEP_SUMMARY=""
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
    if [[ -f "$tmp/erro-aws" ]]; then cat "$tmp/erro-aws" >&2; exit 254; fi
    cat "$tmp/status-\$(cat "$tmp/ultimo-modo")" 2>/dev/null || echo Success ;;
  *StandardOutputContent*) cat "$tmp/saida-\$(cat "$tmp/ultimo-modo")" ;;
  *StandardErrorContent*) echo ;;
  *create-invalidation*) echo I123 ;;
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
else echo 200; fi
EOF
printf '#!/usr/bin/env bash\ntrue\n' >"$tmp/bin/sleep"
chmod +x "$tmp/bin/"*

falhas=0
caso() { # caso <descrição> <rc esperado> <grep na saída> [grep nas chamadas]
  local rc=0
  : >"$tmp/chamadas"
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
if grep -q '/credito/' "$tmp/urls" || ! grep -qx 'https://dtzljvdhpfcyx.cloudfront.net/credito' "$tmp/urls"; then
  echo "FALHA: a fumaça deve testar /credito e nenhuma ficha"
  sed 's/^/     | /' "$tmp/urls"
  falhas=$((falhas + 1))
else
  echo "ok   fumaça só em páginas que não dependem da carga"
fi

echo 500 >"$tmp/codigo-http"
caso "fumaça falha: rollback para o anterior" 1 "voltando para \`$sha_velho\`" "--comment rollback ${sha_velho:0:12}"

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
consultas=$(grep -c -- '--query Status' "$tmp/chamadas" || true)
if ((consultas * 10 <= 2400)) || grep -qE 'create-invalidation|--comment rollback' "$tmp/chamadas"; then
  echo "FALHA: esperou ${consultas}0 s (menos que o executionTimeout) ou invalidou/reverteu"
  falhas=$((falhas + 1))
else
  echo "ok   esperou ${consultas}0 s, além do executionTimeout de 2400 s"
fi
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
