#!/usr/bin/env bash
# Deploy na instância pelo Run Command do SSM, sem SSH. Usado pelo .github/workflows/deploy.yml e, com --profile, da
# máquina do dono. A lógica que roda na instância está em scripts/deploy-na-instancia.sh (enviado inteiro no comando).
#
#   scripts/deploy-ssm.sh [opções] deploy <sha>     publica <sha> (40 caracteres, precisa estar no main)
#   scripts/deploy-ssm.sh [opções] rollback <sha>   volta a instância para <sha>, anterior ao que está no ar
#
# Opções:
#   --profile <nome>       perfil da AWS CLI (no GitHub Actions as credenciais vêm do OIDC, sem perfil)
#   --regiao <região>      padrão us-east-2
#   --instancia <id>       padrão $DEPLOY_INSTANCIA ou i-06c3cc8afa2b40ebe
#   --distribuicao <id>    padrão $DEPLOY_DISTRIBUICAO ou E1BG1J8WVBPAPY
#   --site <url>           padrão $DEPLOY_SITE ou https://dtzljvdhpfcyx.cloudfront.net
#   --sem-rollback         se o teste de fumaça falhar, só avisa (não volta a versão anterior)
#
# Passos: comando na instância e espera o resultado; invalidação /* no CloudFront e espera; teste de fumaça (HTTP 200
# em /, /sobre e /credito, páginas que respondem 200 mesmo com o banco vazio, e em /api/saude, que só responde 200 com
# a API no ar). Se o teste falhar e não houve migração, volta ao commit anterior pelo mesmo caminho. Sai com 0 só se a
# versão pedida ficou no ar e respondeu.
set -euo pipefail

raiz="$(cd "$(dirname "$0")/.." && pwd)"
regiao=us-east-2
instancia="${DEPLOY_INSTANCIA:-i-06c3cc8afa2b40ebe}"
distribuicao="${DEPLOY_DISTRIBUICAO:-E1BG1J8WVBPAPY}"
site="${DEPLOY_SITE:-https://dtzljvdhpfcyx.cloudfront.net}"
auto_rollback=true
aws_opcoes=()
# Só páginas que não dependem de dado carregado: a ficha /credito/<código> é 404 enquanto a DF não foi importada (passo
# manual, docs/deploy-aws.md), e um deploy correto não pode ser revertido por isso. /credito responde 200 com a lista
# vazia ou com a API fora (mostra o aviso): testa a rota e a renderização da página sem exigir a carga. Por isso as
# páginas não pegam uma API quebrada; /api/saude pega: é uma rota do Next (a distribuição só tem o comportamento padrão,
# que vai para o Next; a API não tem porta pública) que consulta /api/credito na API e responde 503 se ela falha. Lista
# vazia é 200: continua sem depender da DF.
caminhos_fumaca=(/ /sobre /credito /api/saude)
# O Run Command mata o comando na instância depois de executionTimeout. A espera aqui vai além disso (com folga para o
# SSM registrar o TimedOut): esperar menos deixava o script desistir com o deploy ainda rodando e relatar um resultado
# vazio, como se tivesse falhado. 40 min são quatro vezes a pior subida vista (~10 min de build do Maven e do Next na
# t3.small).
tempo_execucao_s=2400
folga_ssm_s=300
intervalo_s=10
# Tudo conta no relógio de parede ($SECONDS), não em tentativas: cada consulta da AWS CLI também leva tempo. O job tem
# 60 min e a credencial do OIDC, uma hora, emitida logo antes deste passo; o script se dá 55 min (os outros 5 são dos
# passos antes dele e de folga). Deploy, invalidação, fumaça e, se preciso, o rollback cabem nesse orçamento: o
# rollback recebe o executionTimeout que ainda cabe, menos a reserva para invalidar e testar de novo depois dele, e
# não é enviado se sobrar menos que o mínimo (um comando cortado no meio do build é pior do que não reverter).
orcamento_s=3300
reserva_pos_comando_s=600
rollback_minimo_s=900
inicio_s=0

uso() {
  sed -n '2,17p' "$0" | sed 's/^# \{0,1\}//'
  exit 2
}

while (($#)); do
  case "$1" in
    --profile) aws_opcoes+=(--profile "${2:?}"); shift 2 ;;
    --regiao) regiao="${2:?}"; shift 2 ;;
    --instancia) instancia="${2:?}"; shift 2 ;;
    --distribuicao) distribuicao="${2:?}"; shift 2 ;;
    --site) site="${2:?}"; shift 2 ;;
    --sem-rollback) auto_rollback=false; shift ;;
    -h | --help) uso ;;
    --*) echo "opção desconhecida: $1" >&2; uso ;;
    *) break ;;
  esac
done
(($# == 2)) || uso
modo="$1"
sha="$2"
[[ "$modo" == deploy || "$modo" == rollback ]] || uso
[[ "$sha" =~ ^[0-9a-f]{40}$ ]] || { echo "sha precisa ter 40 caracteres hexadecimais: $sha" >&2; exit 2; }
[[ "$instancia" =~ ^i-[0-9a-f]{8,17}$ ]] || { echo "instância inválida: $instancia" >&2; exit 2; }
site="${site%/}"

aws_() { aws "${aws_opcoes[@]}" --region "$regiao" "$@"; }

# Segundos desde o início. Nos testes (scripts/testar-deploy-ssm.sh) o relógio é um arquivo que o "sleep" falso avança.
agora_s() {
  if [[ -n "${DEPLOY_RELOGIO_TESTE:-}" ]]; then cat "$DEPLOY_RELOGIO_TESTE"; else echo "$SECONDS"; fi
}
inicio_s="$(agora_s)"
restante_s() { echo $((orcamento_s - ($(agora_s) - inicio_s))); }

resumo() {
  echo "$*"
  if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then echo "$*" >>"$GITHUB_STEP_SUMMARY"; fi
}

# Envia o script da instância com os argumentos na frente e devolve o id do comando.
enviar() {
  local modo_remoto="$1" sha_remoto="$2" tempo_s="$3" parametros
  parametros="$(mktemp)"
  # O shebang vem antes do "set --": o Run Command grava os comandos num arquivo e o executa, e o script usa bash.
  {
    printf '#!/bin/bash\nset -- %q %q\n' "$modo_remoto" "$sha_remoto"
    cat "$raiz/scripts/deploy-na-instancia.sh"
  } | jq -Rs --arg tempo "$tempo_s" '{commands: [.], executionTimeout: [$tempo]}' >"$parametros"
  aws_ ssm send-command \
    --document-name AWS-RunShellScript \
    --instance-ids "$instancia" \
    --comment "$modo_remoto ${sha_remoto:0:12}" \
    --timeout-seconds 600 \
    --parameters "file://$parametros" \
    --query Command.CommandId --output text
  rm -f -- "$parametros"
}

# Espera o comando terminar, mostra a saída e devolve 0 só se o status final for Success. A saída fica em $saida, o
# status em $status_final e o id em $comando_id. O status é sempre um que a AWS devolveu: se nenhuma consulta deu
# certo, $status_final é "desconhecido" e $erro_aws tem o último erro da AWS CLI (nunca vira um "Pending" inventado).
saida=""
status_final=""
comando_id=""
erro_aws=""
esperar() {
  local id="$1" limite_s="$2" desde status="" lido agora arquivo_erro
  arquivo_erro="$(mktemp)"
  desde="$(agora_s)"
  while (($(agora_s) - desde < limite_s)); do
    sleep "$intervalo_s"
    # Logo depois do envio a invocação pode ainda não existir (InvocationDoesNotExist): o erro aparece no log e a
    # consulta se repete, mas não conta como status lido.
    if agora="$(aws_ ssm get-command-invocation --command-id "$id" --instance-id "$instancia" \
      --query Status --output text 2>"$arquivo_erro")"; then
      status="$agora"
      case "$status" in
        Pending | InProgress | Delayed) continue ;;
        *) break ;;
      esac
    else
      erro_aws="$(tr -s '\n' ' ' <"$arquivo_erro")"
      echo "  consulta do status falhou (AWS CLI): $erro_aws" >&2
    fi
  done
  status_final="${status:-desconhecido}"
  if ! saida="$(aws_ ssm get-command-invocation --command-id "$id" --instance-id "$instancia" \
    --query StandardOutputContent --output text 2>"$arquivo_erro")"; then
    saida=""
    echo "  saída do comando não lida (AWS CLI): $(tr -s '\n' ' ' <"$arquivo_erro")" >&2
  fi
  echo "----- saída do comando $id ($status_final) -----"
  echo "$saida"
  if lido="$(aws_ ssm get-command-invocation --command-id "$id" --instance-id "$instancia" \
    --query StandardErrorContent --output text 2>"$arquivo_erro")"; then
    while IFS= read -r agora; do echo "[stderr] $agora"; done <<<"$lido"
  else
    echo "  stderr do comando não lido (AWS CLI): $(tr -s '\n' ' ' <"$arquivo_erro")" >&2
  fi
  echo "-----"
  rm -f -- "$arquivo_erro"
  [[ "$status_final" == Success ]]
}

valor() { sed -n "s/^DEPLOY_$1=//p" <<<"$saida" | tail -n 1; }

# A espera acabou sem status final: o comando continua na instância e o resultado ainda não existe.
em_andamento() { [[ "$status_final" == Pending || "$status_final" == InProgress || "$status_final" == Delayed ]]; }

# Nenhuma consulta do status deu certo: não se sabe se o comando rodou, terminou ou falhou.
status_desconhecido() {
  resumo "- **status desconhecido (erro da AWS CLI)**$1 do comando $comando_id: ${erro_aws:-sem mensagem}. Nada foi" \
    "invalidado nem revertido. Conferir com \`aws ssm get-command-invocation --command-id $comando_id" \
    "--instance-id $instancia\` e ver docs/deploy-aws.md, \"Deploy automático\"."
}

tempo_esgotado() {
  resumo "- **tempo esgotado, comando ainda em andamento**$1: depois de ${espera_s}s o comando $comando_id está" \
    "$status_final na instância. Nada foi invalidado nem revertido. Acompanhar com \`aws ssm get-command-invocation" \
    "--command-id $comando_id --instance-id $instancia\` e ver docs/deploy-aws.md, \"Deploy automático\"."
}

invalidar() {
  local id
  id="$(aws "${aws_opcoes[@]}" cloudfront create-invalidation --distribution-id "$distribuicao" --paths '/*' \
    --query Invalidation.Id --output text)"
  echo "Invalidação $id criada; esperando concluir."
  aws "${aws_opcoes[@]}" cloudfront wait invalidation-completed --distribution-id "$distribuicao" --id "$id"
}

# HTTP 200 em cada caminho, com algumas tentativas: logo depois do build a página ainda aquece.
fumaca() {
  local caminho codigo tentativa ok=true
  for caminho in "${caminhos_fumaca[@]}"; do
    codigo=000
    for tentativa in 1 2 3 4 5; do
      codigo="$(curl -s -o /dev/null -w '%{http_code}' --max-time 30 "$site$caminho" || true)"
      [[ "$codigo" == 200 ]] && break
      sleep $((tentativa * 5))
    done
    echo "  $codigo $site$caminho"
    [[ "$codigo" == 200 ]] || ok=false
  done
  $ok
}

# publicar <modo> <sha> <executionTimeout>: espera até executionTimeout + folga do SSM.
espera_s=0
publicar() {
  local modo_remoto="$1" sha_remoto="$2" tempo_s="$3" id
  espera_s=$((tempo_s + folga_ssm_s))
  id="$(enviar "$modo_remoto" "$sha_remoto" "$tempo_s")"
  comando_id="$id"
  echo "Comando $id enviado para $instancia ($modo_remoto ${sha_remoto:0:12}, executionTimeout ${tempo_s}s)."
  esperar "$id" "$espera_s"
}

# ---------- deploy ou rollback pedido ----------
if publicar "$modo" "$sha" "$tempo_execucao_s"; then
  comando_ok=true
else
  comando_ok=false
fi
resumo "### $modo ${sha:0:12}"
if [[ "$status_final" == desconhecido ]]; then
  status_desconhecido ""
  exit 1
fi
if em_andamento; then
  tempo_esgotado ""
  exit 1
fi
anterior="$(valor ANTERIOR)"
resultado="$(valor RESULTADO)"
migracao="$(valor MIGRACAO)"
resumo "- antes: \`${anterior:-?}\`; serviços: $(valor SERVICOS); migração: ${migracao:-?}; resultado: ${resultado:-?}"
if [[ -n "$(valor BACKUP)" ]]; then resumo "- backup na instância: $(valor BACKUP)"; fi

if ! $comando_ok; then
  case "$resultado" in
    revertido) resumo "- **falhou** no build ou na saúde; a instância voltou sozinha para \`$anterior\`." ;;
    *) resumo "- **falhou** na instância ($resultado). Ver a saída acima e docs/deploy-aws.md, \"Deploy automático\"." ;;
  esac
  exit 1
fi
if [[ "$resultado" == nada ]]; then
  resumo "- nada a fazer: a instância já tem esse commit."
  exit 0
fi

invalidar
echo "Teste de fumaça em $site:"
if fumaca; then
  resumo "- no ar e respondendo 200 em ${caminhos_fumaca[*]}."
  exit 0
fi

resumo "- **teste de fumaça falhou** depois do $modo."
if [[ "$modo" != deploy ]] || ! $auto_rollback; then
  exit 1
fi
if [[ "$migracao" == sim ]]; then
  resumo "- sem rollback automático: houve migração de banco. Ver docs/deploy-aws.md, \"Rollback\"."
  exit 1
fi

# O rollback recebe o que sobra do orçamento, menos a folga do SSM e a reserva para invalidar e testar depois dele.
tempo_rollback_s=$(($(restante_s) - folga_ssm_s - reserva_pos_comando_s))
((tempo_rollback_s <= tempo_execucao_s)) || tempo_rollback_s=$tempo_execucao_s
if ((tempo_rollback_s < rollback_minimo_s)); then
  resumo "- **tempo insuficiente para rollback**: restam $(restante_s)s dos ${orcamento_s}s do job e da credencial," \
    "e o rollback precisa de ${rollback_minimo_s}s de execução mais $((folga_ssm_s + reserva_pos_comando_s))s de" \
    "espera, invalidação e teste. Nada foi revertido; à mão: \`scripts/deploy-ssm.sh --profile deolho rollback" \
    "$anterior\` (docs/deploy-aws.md, \"Rollback\")."
  exit 1
fi
resumo "- voltando para \`$anterior\` (executionTimeout ${tempo_rollback_s}s)."
if publicar rollback "$anterior" "$tempo_rollback_s"; then
  invalidar
  if fumaca; then
    resumo "- rollback concluído: \`$anterior\` no ar e respondendo."
  else
    resumo "- **rollback feito, mas o site continua falhando**: o problema pode não ser do código."
  fi
elif [[ "$status_final" == desconhecido ]]; then
  status_desconhecido " no rollback"
elif em_andamento; then
  tempo_esgotado " no rollback"
else
  resumo "- **rollback falhou** ($(valor RESULTADO)). Intervir pelo Session Manager."
fi
exit 1
