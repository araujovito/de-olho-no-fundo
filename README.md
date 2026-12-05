# De Olho no Fundo

Projeto de portfólio independente: entender de onde vem o risco de um fundo, com fontes públicas, data de referência e distinção entre preço negociado e valor patrimonial. O primeiro recorte é o FIAGRO RURA11. Não é recomendação de investimento.

## Plano de unificação

O De Olho no Fundo é o ponto de entrada para entender a carteira e o risco de um fundo,
não uma plataforma geral de finanças. O primeiro recorte permanece RURA11, sem dados
privados, sem nota de crédito automática e sem dependência dos outros repositórios em produção.

| Ordem | Entrega | Critério de aceite |
| --- | --- | --- |
| 1 | Ficha com dados reais da API; incorporar do Raio-X a conferência da fonte e competência. | Informe mensal e CDA têm datas separadas; o dado abre a fonte, duplicatas não são criadas e ausência não vira zero. |
| 2 | Um CRA com evidência, reaproveitando a extração do Credit Radar. | Rastrear posição, instrumento, emissor, devedor e garantia quando divulgados; manter vínculos ambíguos como não confirmados. |
| 3 | Histórico de documentos do Radar CVM. | Começar com emissores ou devedores comprovados; informar cobertura e deduplicar antes de emitir alertas. |
| 4 | Comparador do Capital Allocators Backtest. | Validar cotação, proventos e amortizações; comparar períodos equivalentes e distinguir retorno nominal, retorno real e referência. |

A interface continua em Next.js e o núcleo em Java 21 / Spring Boot + PostgreSQL.
Preferir comandos em lote para reutilizar Python; filas e serviços separados só quando houver
necessidade medida. Do Liquidação PIX, usar idempotência e rastreabilidade de reprocessamento,
não promessa de entrega exatamente uma vez. A transparência do documento não mede a chance de calote.
Os outros repositórios continuam independentes; conferir licenças e termos de código, documentos e
dados de terceiros antes de incorporar ou redistribuir. Projetos de política, finanças públicas
e jogos ficam fora.

Ver [roteiro técnico](docs/ROTEIRO.md), [fontes e limites](docs/fontes.md) e [frontend](frontend/README.md).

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

## Fase 2: carteira do RURA11 pelo Fundos.NET

```sh
docker compose up -d --build --wait
./scripts/importar-carteira.sh
./scripts/importar-carteira.sh  # esperado: baixados=0, CDAs importadas=0, já importadas=6
```

O comando lista os documentos do RURA11 no Fundos.NET, baixa as CDAs e os relatórios gerenciais que
ainda não estão no banco e guarda cada arquivo original (com SHA-256) no PostgreSQL local; o arquivo
não vai para o Git nem é redistribuído. Cada CDA é lida e conferida; aceita, grava as posições na
ordem do XML, com o caminho do nó de origem. Recusada, grava só o motivo. O relatório gerencial, por
enquanto, fica só como arquivo guardado. O ritmo é de uma chamada por vez, com intervalo mínimo e
repetição espaçada (ver [Fontes e decisões](docs/fontes.md)).

Passada de 04/12/2026: 304 documentos listados; 6 CDAs (jun/2025 a set/2026) e 54 relatórios
gerenciais guardados; as 6 CDAs aceitas, com 78, 77, 71, 71, 73 e 73 posições.

Depois da importação, a carteira fica disponível para a ficha, uma competência por CDA:

```sh
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/carteiras          # vigente por competência
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/carteiras/2026-09  # posições e verificações
```

Cada posição traz o documento de origem (link do Fundos.NET, SHA-256 e caminho no XML). Campo que a
CDA não traz sai `null`, e `outrasVersoes` lista os identificadores das demais versões conhecidas. As posições com prazo de confidencialidade positivo ficam de fora até confirmação de divulgação; a API não presume liberação pela passagem do tempo.

O extrator PDF e a conciliação entre fontes estão descritos em [Conciliação](docs/conciliacao.md).
A ficha consome a CDA importada. A conciliação entre posição e devedor continua pendente
quando não há identificação suficiente. Ver [Roteiro](docs/ROTEIRO.md).

Veja a [consulta documental por código](docs/evidencias-credito.md), com sete CRAs, data-base e fontes próprias, separada da conciliação da carteira.

### Conferir o recorte da carteira no navegador

Depois de importar os informes e a CDA conforme acima:

```sh
curl -fsS 'http://127.0.0.1:8797/api/fundos/rura11/carteiras/atual'
cd frontend
npm ci
FUNDO_API_URL=http://127.0.0.1:8797 npm run dev
```

Abra http://127.0.0.1:3000. A rota `/carteiras/atual` procura a CDA mais recente conhecida.
Versão cancelada, recusada ou indisponível não é substituída silenciosamente por uma antiga.
A carteira mostra o recorte divulgado de crédito; associações de devedores exigem evidência
e não são inferidas a partir do emissor. O XML original não é redistribuído pela API.
