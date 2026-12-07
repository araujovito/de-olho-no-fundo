#!/bin/bash
# Roda NA instância, como root, pelo Run Command do SSM. Não se chama à mão: o scripts/deploy-ssm.sh lê este arquivo
# do commit que está sendo publicado e o envia inteiro no comando, precedido de "set -- <modo> <sha>". Assim a
# instância nunca executa uma versão velha da lógica de deploy que esteja no disco dela.
#
#   deploy <sha>    leva o ramo main da instância até <sha> (só para a frente) e reconstrói o que mudou
#   rollback <sha>  volta o ramo main a <sha> (só para trás) e reconstrói o que mudou; recusa se houver migração
#
# Por que "git merge --ff-only <sha>" e não "git pull" nem "git checkout --detach <sha>":
# - pull publica o que estiver no main na hora, que pode ser um commit mais novo do que o que passou na CI;
# - checkout --detach tira a instância do ramo main, e o "git pull --ff-only" manual do docs/deploy-aws.md deixaria
#   de funcionar;
# - merge --ff-only <sha> leva o main local exatamente ao commit testado, continua no ramo main e recusa andar para
#   trás: se a CI de um commit antigo terminar depois da de um mais novo, o antigo vira "nada a fazer".
#
# Linhas "DEPLOY_<CHAVE>=valor" na saída são lidas pelo deploy-ssm.sh. O build vai para um arquivo de log na
# instância: a saída do Run Command é cortada em 24.000 caracteres e aparece no log público do GitHub Actions.
set -euo pipefail

modo="${1:?modo: deploy ou rollback}"
alvo="${2:?sha de 40 caracteres}"
dir="${DEPLOY_DIR:-/opt/deolhofundo}"
pasta_migracoes="backend/src/main/resources/db/migration/"
# Os três caminhos abaixo só mudam no teste local (scripts/testar-deploy-na-instancia.sh).
pasta_logs="${DEPLOY_LOGS:-/var/log/deolhofundo-deploy}"
pasta_backups="${DEPLOY_BACKUPS:-/root}"
trava="${DEPLOY_TRAVA:-/run/deolhofundo-deploy.lock}"

falhar() {
  echo "ERRO: $*" >&2
  echo "DEPLOY_RESULTADO=erro"
  exit 1
}

[[ "$modo" == deploy || "$modo" == rollback ]] || falhar "modo desconhecido: $modo"
[[ "$alvo" =~ ^[0-9a-f]{40}$ ]] || falhar "sha inválido: $alvo"

# O Run Command roda sem HOME, e o git precisa dele para ler a configuração.
export HOME="${HOME:-/root}"
cd "$dir"

# Um deploy por vez na máquina, mesmo que alguém dispare outro à mão pelo SSM.
exec 9>"$trava"
flock -n 9 || falhar "outro deploy em andamento nesta instância"

ramo="$(git symbolic-ref --short -q HEAD || true)"
[[ "$ramo" == main ]] || falhar "a instância está em '${ramo:-HEAD solto}', não no ramo main; corrija à mão antes"
[[ -z "$(git status --porcelain --untracked-files=no)" ]] || falhar "há arquivos versionados alterados na instância"

anterior="$(git rev-parse HEAD)"
echo "DEPLOY_ANTERIOR=$anterior"

# A primeira subida clona com --depth 1. A conferência de ancestralidade abaixo precisa do histórico: na primeira
# vez busca tudo; depois, só o que falta.
if [[ "$(git rev-parse --is-shallow-repository)" == true ]]; then
  git fetch --quiet --unshallow origin main
else
  git fetch --quiet origin main
fi
git cat-file -e "${alvo}^{commit}" 2>/dev/null || falhar "commit $alvo não existe no GitHub"
git merge-base --is-ancestor "$alvo" origin/main || falhar "commit $alvo não está no ramo main do GitHub"

if [[ "$modo" == deploy ]]; then
  if git merge-base --is-ancestor "$alvo" "$anterior"; then
    echo "A instância já está em $anterior, que contém $alvo: nada a fazer."
    echo "DEPLOY_RESULTADO=nada"
    exit 0
  fi
  git merge-base --is-ancestor "$anterior" "$alvo" || falhar "o histórico da instância divergiu do main"
else
  [[ "$alvo" != "$anterior" ]] || falhar "a instância já está em $alvo"
  git merge-base --is-ancestor "$alvo" "$anterior" || falhar "rollback só volta para um commit anterior ao atual"
fi

# O que mudou entre o que está no ar e o alvo decide o que reconstruir. Na volta o diff é o mesmo, ao contrário.
mudou="$(git diff --name-only "$anterior" "$alvo")"
migracoes="$(git diff --name-only "$anterior" "$alvo" -- "$pasta_migracoes")"
servicos=()
todos=false
if grep -qx 'compose.aws.yaml' <<<"$mudou"; then
  todos=true
else
  if grep -q '^backend/' <<<"$mudou"; then servicos+=(backend); fi
  if grep -qE '^(frontend/|infra/frontend\.Dockerfile$)' <<<"$mudou"; then servicos+=(frontend); fi
fi
echo "DEPLOY_SERVICOS=$($todos && echo todos || echo "${servicos[*]:-nenhum}")"
echo "DEPLOY_MIGRACAO=$([[ -n "$migracoes" ]] && echo sim || echo nao)"

if [[ "$modo" == rollback && -n "$migracoes" ]]; then
  # O Flyway não desfaz migração: o código antigo com o banco novo pode quebrar de outro jeito. Volta à mão, com o
  # backup tirado antes do deploy (docs/deploy-aws.md, "Deploy automático").
  echo "Migrações entre $alvo e $anterior:" >&2
  echo "$migracoes" >&2
  falhar "rollback automático recusado: houve migração de banco"
fi

# Backup antes de migração nova, como na atualização de 06/12/2026. Guarda os três últimos deste tipo; os backups
# manuais têm outro nome e não são tocados.
if [[ "$modo" == deploy && -n "$migracoes" ]]; then
  backup="$pasta_backups/fundos-$(date +%F-%H%M)-antes-deploy-${alvo:0:7}.dump"
  docker compose exec -T postgres pg_dump -U fundo -d fundos -Fc >"$backup"
  [[ "$(head -c 5 "$backup")" == PGDMP ]] || falhar "backup $backup não parece um dump do pg_dump"
  echo "DEPLOY_BACKUP=$backup ($(du -h "$backup" | cut -f1))"
  find "$pasta_backups" -maxdepth 1 -name 'fundos-*-antes-deploy-*.dump' -printf '%T@ %p\n' | sort -rn | tail -n +4 \
    | cut -d' ' -f2- | xargs -r rm --
fi

reconstruir() {
  local log="$1"
  if $todos; then
    docker compose up -d --build --wait --wait-timeout 600 >>"$log" 2>&1
  elif ((${#servicos[@]})); then
    # --no-deps: mudar só a página não reinicia a API, e vice-versa.
    docker compose up -d --build --no-deps --wait --wait-timeout 600 "${servicos[@]}" >>"$log" 2>&1
  fi
}

mkdir -p "$pasta_logs"
log="$pasta_logs/$(date +%F-%H%M%S)-$modo-${alvo:0:7}.log"
echo "DEPLOY_LOG=$log"

if [[ "$modo" == deploy ]]; then
  git merge --ff-only --quiet "$alvo"
else
  git reset --hard --quiet "$alvo"
fi

if ! reconstruir "$log"; then
  tail -n 40 "$log" >&2
  if [[ "$modo" == deploy && -z "$migracoes" ]]; then
    # Sem migração, voltar o código basta: a versão anterior estava saudável.
    echo "Build ou saúde falhou; voltando a instância para $anterior." >&2
    git reset --hard --quiet "$anterior"
    if reconstruir "$log"; then
      echo "DEPLOY_RESULTADO=revertido"
    else
      tail -n 40 "$log" >&2
      echo "DEPLOY_RESULTADO=reversao-falhou"
    fi
    exit 1
  fi
  falhar "build ou saúde falhou em $modo para $alvo; ver $log"
fi

docker image prune -f >>"$log" 2>&1
docker compose ps --format 'table {{.Service}}\t{{.Status}}'
echo "DEPLOY_RESULTADO=ok"
