#!/usr/bin/env bash
# Roda o Maven do backend sem Java nem Maven instalados: tudo em container (Maven 3.9 + Temurin 21, o mesmo do CI).
# O socket do Docker é montado porque os testes de integração sobem o PostgreSQL pelo Testcontainers; a rede do
# host evita que o Ryuk (o contêiner que limpa os outros) fique inalcançável a partir do contêiner do Maven.
#
# Sem argumentos roda `verify`. Para incluir o teste de mutação (docs/qualidade.md):
#   ./ferramentas/testar.sh verify org.pitest:pitest-maven:mutationCoverage
set -euo pipefail
cd "$(dirname "$0")/.."
if [ "$#" -eq 0 ]; then set -- verify; fi
docker run --rm --network host \
  -v "$PWD":/w -w /w \
  -v /var/run/docker.sock:/var/run/docker.sock \
  -v deolho-m2:/root/.m2 \
  -e TESTCONTAINERS_HOST_OVERRIDE=127.0.0.1 \
  maven:3.9-eclipse-temurin-21 mvn -B -ntp -f backend/pom.xml "$@"
