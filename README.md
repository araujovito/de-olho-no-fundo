# De Olho no Fundo

Projeto de portfólio independente: entender de onde vem o risco de um fundo, com fontes públicas, data de referência e distinção entre preço negociado e valor patrimonial. O primeiro recorte é o FIAGRO RURA11. Não é recomendação de investimento.

## Fase 0: fundação

Java 21 + Spring Boot, Maven, PostgreSQL 16, Flyway, Redis 7, Docker Compose e GitHub Actions. Redis fica disponível para uso futuro; o projeto ainda não usa cache.
Nenhum dado pessoal, posição particular ou credencial de produção faz parte do projeto.

```sh
docker compose up -d --build --wait
curl -f http://127.0.0.1:8797/actuator/health
docker compose down
```

O Flyway aplica a primeira migração ao subir. O teste de integração usa um PostgreSQL isolado e exige Docker: `mvn -f backend/pom.xml verify`. O CI executa esse teste em ambiente com Docker.

## Fase 1: informe mensal do RURA11

Para testar em casa, inicie o Compose e importe uma competência da CVM:

```sh
docker compose up -d --build --wait
./scripts/importar-informe.sh 2026-10
./scripts/importar-informe.sh 2026-10  # esperado: novas versões=0
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/informes-mensais
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/informes-mensais/2026-10/versoes
```

Confira na [ficha de outubro de 2026](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1379676):
patrimônio líquido de R$ 1.637.532.924,20, cota patrimonial de R$ 10,23 e 112.101 cotistas.
O patrimônio e a cota não representam a cotação na bolsa.
Sem importação, a listagem é vazia e uma competência não encontrada responde 404.

O importador grava por CNPJ da classe, competência e versão. Sem alteração nos valores da mesma versão,
reprocessar é uma operação sem efeito; uma versão maior aparece como vigente sem apagar a anterior.
Divergência na mesma versão ou arquivo inválido falha com registro no log, sem sobrescrever os dados daquele mês.
O CSV de subclasse não é importado como outra classe. A origem, a data de entrega e a primeira coleta,
com SHA-256 do ZIP aceito, acompanham cada versão. O ISIN informado não é usado para buscar preços da B3.

Após conferir o comando manual, é possível agendar `./scripts/importar-informe.sh --janela`
semanalmente no cron da máquina que hospeda o Compose. Ele revê os últimos 12 meses completos,
trata 404 apenas no mês recém-encerrado como ainda não publicado e sinaliza outras falhas ao final.
Direcione a saída para log, use o caminho absoluto e rode com uma conta que já tenha acesso ao Docker.
Nada é agendado por padrão.

O teste com ZIP real é opcional no CI; em ambiente preparado,
rode `FUNDO_FIXTURE_OUTUBRO_ZIP=/caminho/inf_mensal_fiagro_202610.zip mvn -f backend/pom.xml test`.

Próximo recorte proposto: uma competência trimestral de carteira, com fonte independente.
Ver [Roteiro](docs/ROTEIRO.md) e [Fontes e decisões](docs/fontes.md).
