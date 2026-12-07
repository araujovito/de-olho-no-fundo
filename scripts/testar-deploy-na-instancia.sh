#!/usr/bin/env bash
# Teste do scripts/deploy-na-instancia.sh sem AWS e sem Docker: um repositório "origin" local faz o papel do GitHub,
# um clone raso faz o papel de /opt/deolhofundo e um "docker" falso registra as chamadas (e falha quando pedido).
# Confere a decisão de serviços, o backup antes de migração, a recusa de andar para trás e as voltas automáticas.
set -euo pipefail

raiz="$(cd "$(dirname "$0")/.." && pwd)"
script="$raiz/scripts/deploy-na-instancia.sh"
tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"' EXIT

export GIT_AUTHOR_NAME=teste GIT_AUTHOR_EMAIL=teste@exemplo GIT_COMMITTER_NAME=teste GIT_COMMITTER_EMAIL=teste@exemplo
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1
export DEPLOY_LOGS="$tmp/logs" DEPLOY_BACKUPS="$tmp/backups" DEPLOY_TRAVA="$tmp/trava" DEPLOY_DIR="$tmp/instancia"
mkdir -p "$DEPLOY_BACKUPS" "$tmp/bin"

# docker falso: guarda a linha de comando; "compose exec ... pg_dump" devolve um dump de mentira; "up" falha enquanto
# existir o arquivo $tmp/falhar-up.
cat >"$tmp/bin/docker" <<EOF
#!/usr/bin/env bash
echo "docker \$*" >>"$tmp/chamadas"
case "\$*" in
  *pg_dump*) printf 'PGDMP-falso' ;;
  *" up "*) [[ ! -e "$tmp/falhar-up" ]] ;;
esac
EOF
chmod +x "$tmp/bin/docker"
export PATH="$tmp/bin:$PATH"

git init -q -b main "$tmp/origin"
commit() { # commit <arquivo> <mensagem>
  mkdir -p "$(dirname "$tmp/origin/$1")"
  echo "$2" >>"$tmp/origin/$1"
  git -C "$tmp/origin" add -A
  git -C "$tmp/origin" commit -q -m "$2"
  git -C "$tmp/origin" rev-parse HEAD
}
c0="$(commit README.md inicial)"
git clone -q --depth 1 --branch main "file://$tmp/origin" "$DEPLOY_DIR"

falhas=0
rodar() { # rodar <rc esperado> <modo> <sha>; a saída fica em $tmp/saida
  local esperado="$1" rc=0
  : >"$tmp/chamadas"
  bash "$script" "$2" "$3" >"$tmp/saida" 2>&1 || rc=$?
  if [[ "$rc" != "$esperado" ]]; then
    echo "FALHA: $2 ${3:0:7} saiu com $rc, esperado $esperado"
    cat "$tmp/saida"
    falhas=$((falhas + 1))
  fi
}
espera() { # espera <descrição> <condição...>
  local descricao="$1"
  shift
  if "$@"; then echo "ok   $descricao"; else
    echo "FALHA: $descricao"
    sed 's/^/     | /' "$tmp/saida" "$tmp/chamadas"
    falhas=$((falhas + 1))
  fi
}
tem() { grep -qF -- "$1" "$tmp/${2:-saida}"; }
head_instancia() { git -C "$DEPLOY_DIR" rev-parse HEAD; }

# 1. Só a página mudou: reconstrói só o frontend, sem dependências; clone raso vira completo.
c1="$(commit frontend/app.js pagina)"
rodar 0 deploy "$c1"
espera "frontend: só a página" tem "DEPLOY_SERVICOS=frontend"
espera "frontend: --no-deps" tem "up -d --build --no-deps --wait --wait-timeout 600 frontend" chamadas
espera "frontend: main no commit pedido" test "$(head_instancia)" = "$c1"
espera "frontend: continua no ramo main" test "$(git -C "$DEPLOY_DIR" symbolic-ref --short HEAD)" = main
espera "frontend: clone deixou de ser raso" test "$(git -C "$DEPLOY_DIR" rev-parse --is-shallow-repository)" = false

# 2. Commit mais velho que o atual (CI atrasada): nada a fazer, nenhuma chamada ao Docker.
rodar 0 deploy "$c0"
espera "antigo: nada a fazer" tem "DEPLOY_RESULTADO=nada"
espera "antigo: Docker não chamado" test ! -s "$tmp/chamadas"

# 3. Só documentação: avança o código sem reconstruir nada.
c2="$(commit docs/nota.md documentacao)"
rodar 0 deploy "$c2"
espera "docs: nenhum serviço" tem "DEPLOY_SERVICOS=nenhum"
espera "docs: sem up" bash -c "! grep -q ' up ' '$tmp/chamadas'"

# 4. Migração nova: backup antes, backend reconstruído.
c3="$(commit backend/src/main/resources/db/migration/V99__teste.sql migracao)"
rodar 0 deploy "$c3"
espera "migração: avisada" tem "DEPLOY_MIGRACAO=sim"
espera "migração: pg_dump antes do up" bash -c "grep -n pg_dump '$tmp/chamadas' | grep -q '^1:'"
espera "migração: arquivo de backup" bash -c "ls '$DEPLOY_BACKUPS'/fundos-*-antes-deploy-${c3:0:7}.dump >/dev/null"

# 5. Rollback por cima de migração: recusado, instância parada onde estava.
rodar 1 rollback "$c2"
espera "rollback com migração: recusado" tem "rollback automático recusado"
espera "rollback com migração: não mexeu" test "$(head_instancia)" = "$c3"

# 6. Build falha sem migração: volta sozinha ao commit anterior.
c4="$(commit backend/src/Main.java quebrado)"
touch "$tmp/falhar-up"
rodar 1 deploy "$c4"
rm "$tmp/falhar-up"
espera "build falhou: tentou voltar" tem "DEPLOY_RESULTADO=reversao-falhou"
espera "build falhou: código voltou" test "$(head_instancia)" = "$c3"
# (o docker falso falha também na volta; o caso de volta bem-sucedida é o 7)

# 7. Build falha só na primeira subida: revertido e saudável.
c5="$(commit compose.aws.yaml composicao)"
cat >"$tmp/bin/docker" <<EOF
#!/usr/bin/env bash
echo "docker \$*" >>"$tmp/chamadas"
case "\$*" in *" up "*) [[ \$(grep -c ' up ' "$tmp/chamadas") -gt 1 ]] ;; esac
EOF
rodar 1 deploy "$c5"
espera "compose: todos os serviços" tem "DEPLOY_SERVICOS=todos"
espera "compose: revertido" tem "DEPLOY_RESULTADO=revertido"
espera "compose: código voltou" test "$(head_instancia)" = "$c3"

# 8. Rollback sem migração no caminho, e recusa de commit fora do main.
printf '#!/usr/bin/env bash\necho "docker $*" >>"%s"\n' "$tmp/chamadas" >"$tmp/bin/docker"
c6="$(commit frontend/app.js outra-pagina)"
rodar 0 deploy "$c6"
rodar 0 rollback "$c3"
espera "rollback: voltou" test "$(head_instancia)" = "$c3"
# c3..c6 inclui o compose.aws.yaml do caso 7: a volta reconstrói tudo, pelo mesmo diff da ida.
espera "rollback: reconstruiu pelo diff" tem "DEPLOY_SERVICOS=todos"
git -C "$tmp/origin" checkout -q -b outro
fora="$(commit frontend/x.js fora-do-main)"
git -C "$tmp/origin" checkout -q main
rodar 1 deploy "$fora"
espera "fora do main: recusado" bash -c "grep -qE 'não existe no GitHub|não está no ramo main' '$tmp/saida'"
rodar 1 deploy "nao-e-sha"
espera "sha inválido: recusado" tem "sha inválido"

if ((falhas)); then
  echo "$falhas falha(s)"
  exit 1
fi
echo "Todos os casos passaram."
