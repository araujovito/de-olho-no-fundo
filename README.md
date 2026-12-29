# Carteira Aberta

Projeto de portfólio independente: entender de onde vem o risco de um fundo, com fontes públicas, data de referência e distinção entre preço negociado e valor patrimonial. O primeiro recorte é o FIAGRO RURA11. Não é recomendação de investimento.

**Stack:** Java 21 · Spring Boot · PostgreSQL · Flyway · Next.js · Docker · GitHub Actions · AWS.

## Candidatos de release e preparação para produção (29/12/2026)

A demonstração registrada abaixo corresponde à versão anterior de RURA11.
O [PR #3](https://github.com/araujovito/de-olho-no-fundo/pull/3) propõe a
expansão de FIIs de papel. Esta branch de revisão incorpora a preparação
para produção e as correções paralelas de sigilo, HTTPS e ensaio de
upgrade. Nenhum desses candidatos foi promovido por esta revisão.

- **Produto:** catálogo, ficha, comparador e histórico de nove FIIs de papel no
  recorte auditado; ingestão de informes públicos, conciliação por competência,
  radar documental de CRI/CRA e qualidade da distribuição.
- **Engenharia:** versionamento e proveniência das fontes, reprocessamento
  idempotente, migrações V21–V36, filtros, paginação e testes de integração
  com PostgreSQL.
- **Evidência:** o [fechamento técnico](docs/fechamento-etapas-fiis-papel-2026-12-29.md)
  registra 1.449 testes locais aprovados na revisão inicial. A revisão de
  preparação para produção chegou a 1.579 testes locais aprovados na ponta
  anterior (0afcb54), além do [CI aprovado dessa ponta](https://github.com/araujovito/de-olho-no-fundo/actions/runs/52513429740).
  São resultados históricos desses commits, não validação da integração atual.
- **Reprodução:** [auditoria operacional](docs/qa-etapa7-fiis-papel.md),
  [catálogo e API](docs/api-fiis-papel.md), [histórico](docs/api-carteira-historica-fiis-papel.md),
  [radar](docs/api-radar-credito-fiis-papel.md) e [distribuição](docs/api-dividendos-fiis-papel.md).
  O [roteiro de produção](docs/ROTEIRO-PRODUCAO.md) registra os portões
  restantes, incluindo restauração, segurança, atualização de dados e
  homologação.
- **Limites:** cobertura documental não determina probabilidade de calote,
  ausência de dados não equivale a zero, e os testes não representam todo
  o mercado nem certificam produção. O upgrade V20–V36 em dados sintéticos
  não substitui um ensaio autorizado representativo do ambiente-alvo.

**English summary:** independent financial-data engineering project for
traceable fund portfolio analysis. The historical RURA11 demonstration and the
candidate expansion to nine audited paper real-estate funds are distinct;
the production-preparation branch adds operational safeguards and is not
a certified or deployed release.

## Situação da produção — registro de 09/12/2026

- **No ar:** <https://dtzljvdhpfcyx.cloudfront.net> (AWS, us-east-2: uma t3.small com o Compose atrás do CloudFront;
  só `/api/saude` da API é exposta, as páginas consultam a API pelo servidor Next). Último deploy em 09/12/2026, com
  as migrações V15 a V20: demonstração financeira, alertas por código, fatores externos e dossiê de devedores.
  Detalhes e custos em [docs/deploy-aws.md](docs/deploy-aws.md).
- **Páginas:** a ficha do RURA11 (`/`), os devedores (`/devedores`) e a página de cada um com o dossiê
  (`/devedor/{chave}`: eventos de crédito com o trecho do documento e a matriz de fatores externos), o painel de
  crédito (`/risco`, com o piloto de três devedores), a ficha de um título por código (`/credito/{codigo}`), o
  look-through, o livro de divergências, a carteira da CDA, a série longa, o comparador de três Fiagros, as
  companhias abertas, a lista pessoal guardada só no navegador e a página de case em PT e EN. Rotas e APIs em
  [frontend/README.md](frontend/README.md#páginas).
- **Base em produção:** 57 devedores no dossiê, 75 eventos de crédito e 14 trechos; conciliação dos quatro trimestres
  (tabela abaixo); 540 documentos listados no Fundos.NET para os alertas.
- **Em prévia, fora do `main`:** a direção visual "Relatório" (Z), que dá ao site a cara de um relatório impresso
  (títulos nominais, seções numeradas, ficha técnica rótulo e valor, tabelas que viram blocos no celular). Está no
  branch `codex/direcao-z` e se vê com `?direcao=z`; o site padrão não muda. Decisão e medidas em
  [docs/design/direcoes-2026-12.md](docs/design/direcoes-2026-12.md).

Verificação do frontend, da pasta `frontend/`: `npm test` (testes unitários e das amostras) e, com o build servido
contra `scripts/api-amostras.mjs`, os scripts de navegador `axe.mjs` (acessibilidade), `leitura.mjs` (regras de
leitura), `piloto-navegador.mjs` (ficha → painel → dossiês) e `privacidade-lista.mjs` (a lista não sai do
navegador). O CI roda os mesmos.

## Plano de unificação

O Carteira Aberta é o ponto de entrada para entender a carteira e o risco de um fundo,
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

### Série longa: o período em que o RURA11 reportava como FII

Até mai/2025 o RURA11 entregava os informes da CVM como FII; o informe Fiagro dele começa em jun/2025.
A série longa junta as duas fontes mês a mês:

```sh
docker compose up -d --build --wait
./scripts/importar-serie-fii.sh            # FII mensal e trimestral, 2022 a 2025 (um ZIP anual por vez)
for m in 2025-06 2025-07 2025-08 2025-09 2025-10 2025-11 2025-12 2026-01 2026-02 2026-03 \
         2026-04 2026-05 2026-06 2026-07 2026-08 2026-09 2026-10; do ./scripts/importar-informe.sh "$m"; done
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/serie-longa
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/serie-longa/carteiras-fii/2025-03-31
```

Cada mês traz o que cada fonte entregou (regime FII ou FIAGRO), com versão vigente, data de entrega, URL do ZIP,
CSVs de origem, SHA-256 do ZIP na primeira coleta e data da coleta. Um mês sem informe em nenhuma fonte aparece
em `lacunas` e com situação `LACUNA`, sem valor repetido do vizinho; se duas fontes cobrirem o mesmo mês, as duas
aparecem (`DUAS_FONTES`). Quando a cota declarada não bate com PL ÷ cotas emitidas, ela fica como veio, com
`cotaCoerente: false` e a conta ao lado. A importação segue as regras do informe Fiagro: reprocessar não grava
nada, versão maior vira vigente sem apagar a anterior, mesma versão com outro valor falha sem sobrescrever.

Conferido nos arquivos oficiais em 05/12/2026: 57 meses de fev/2022 a out/2026, **sem lacuna**. Abr/2025 está no
informe mensal FII (PL de R$ 1.635.392.258,51, 86.703 cotistas, entregue em 12/05/2025); o ZIP Fiagro de 05/2025
não traz o RURA11 e o de 04/2025 não existe. Em jun, jul e ago/2025 o informe Fiagro declara a cota patrimonial
igual ao PL (R$ 1.638.848.963,18 em jun); a série mostra o valor e marca a incoerência. A carteira ativo a ativo
do informe trimestral FII vai de 31/03/2022 (entregue sem ativo listado) a 31/03/2025 (84 ativos, R$ 1.608.628.687,29).
Detalhes em [Fontes e decisões](docs/fontes.md#série-longa-informes-do-período-fii).

Com os ZIPs oficiais numa pasta (nomes como na CVM: `inf_mensal_fii_AAAA.zip`, `inf_trimestral_fii_AAAA.zip`,
`inf_mensal_fiagro_AAAAMM.zip`), `FUNDO_FIXTURE_CVM_FII_DIR=/pasta mvn -f backend/pom.xml verify` confere a série
inteira; sem a variável, os testes usam recortes dos CSVs de 2025 com as linhas reais do RURA11.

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

Veja a [consulta documental por código](docs/evidencias-credito.md), com oito CRAs, data-base e fontes próprias, separada da conciliação da carteira.

A demonstração financeira é a terceira fonte importada. Os títulos de crédito (CRA, CRI, CPR), as notas e as provisões
são lidos do PDF e conferidos contra os totais impressos. Para importar a DF que está no diretório da coleta:

```sh
FUNDO_DF_DADOS=/caminho/da/coleta ./scripts/importar-demonstracao-financeira.sh
curl -fsS http://127.0.0.1:8797/api/credito                # todos os títulos da DF mais recente
curl -fsS http://127.0.0.1:8797/api/credito/CRA022007KK    # DF por código, CDA e relatório como vínculo provável
```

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

### Devedores, pares e divergências pela API

Depois de `importar-carteira.sh`, o comando abaixo extrai a tabela de devedores de todos os Relatórios Gerenciais
guardados e concilia cada trimestre com CDA, com o histórico dos anteriores. Não vai ao Fundos.NET.

```sh
./scripts/importar-conciliacao.sh
./scripts/importar-conciliacao.sh  # esperado: relatórios IGUAL, conciliações "já gravada com o mesmo conteúdo"
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/relatorios-gerenciais     # um por mês: aceito ou recusado, com o motivo
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/conciliacoes              # % conciliado e versões por trimestre
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/conciliacoes/2026-09      # pares (etapa, confiança, evidência) e sobras
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/divergencias/2026-09      # livro de divergências, os dois lados
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/exposicao/2026-09         # por devedor, top 5 e top 10
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/exposicao/2026-10         # mês sem CDA: ligação do último trimestre
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/devedores
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/devedores/leal/linha-do-tempo
```

Cada número sai com o documento do Fundos.NET (link, competência, entrega, data de coleta e SHA-256); cada linha do
relatório, com a página e o retângulo; cada posição da CDA, com o nó do XML. O emissor da CDA aparece como
`emissorDeclarado` e só é chamado de `securitizadora` num CRA ou CRI: nunca como devedor. Em mês sem CDA, a ligação ao
ativo vem do último trimestre com CDA, em `ligacao.competenciaCda`, com aviso. Conciliar de novo com o mesmo resultado
não grava nada; regra ou documento novos viram versão nova (`?versao=N` consulta a anterior). O texto de provisão do
relatório ainda não é extraído. Detalhes e números servidos nos quatro trimestres em
[Conciliação](docs/conciliacao.md#persistência-e-api-fase-4-parte-do-backend).

### Look-through e exposição por devedor pela API

Depois de `importar-conciliacao.sh`, o look-through lê o diretório da coleta (fora do repositório, só leitura) e, para
cada competência, grava o look-through e a exposição por devedor que soma direta e indireta.

```sh
FUNDO_LOOKTHROUGH_DADOS=/caminho/fundosnet ./scripts/importar-lookthrough.sh
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/lookthrough                        # competências e versões
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/lookthrough/2026-09                # direta, indireta e não detalhada = PL
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/lookthrough/2026-09/emissores      # por emissor declarado (não é devedor)
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/lookthrough/2026-09/nao-detalhado  # cada parcela com motivo e nó do XML
curl -fsS http://127.0.0.1:8797/api/fundos/rura11/lookthrough/2026-09/devedores      # por devedor: direta + indireta
```

`/devedores` reparte o PL em cinco partes que somam exatamente: direta e indireta por devedor, direta sem devedor
(caixa, título público, posição sem par), indireta só até o emissor (com o motivo de cada fundo investido) e não
detalhada. Cada devedor traz a direta e a indireta por fundo investido, com a CDA e o nó do XML, o Relatório
Gerencial, a página e a linha. Em set/2026, 54,0% do PL chega ao devedor, tudo pela direta: nenhum fundo investido
pelo RURA11 publica Relatório Gerencial no Fundos.NET, e a indireta (26,0% do PL) fica só até o emissor, com esse
motivo. Posição com prazo de confidencialidade não aparece. Método e números em
[Look-through](docs/lookthrough.md#por-devedor-direta--indireta).

## Arquitetura

[![Testes e build](https://github.com/araujovito/de-olho-no-fundo/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/araujovito/de-olho-no-fundo/actions/workflows/ci.yml)

O selo acima é o do workflow [`ci.yml`](.github/workflows/ci.yml): testes (incluindo os de integração com PostgreSQL),
build e subida pelo Compose com checagem de saúde a cada push; teste de mutação no `main`.

```mermaid
flowchart LR
    CVM[(CVM dados abertos<br/>informe mensal FIAGRO e FII,<br/>informe trimestral FII)] --> COL
    FN[(Fundos.NET<br/>CDA em XML,<br/>Relatório Gerencial em PDF)] --> COL
    COL[Coleta<br/>uma chamada por vez,<br/>reimportar não duplica] --> CRU[(Arquivo cru<br/>PostgreSQL, com SHA-256,<br/>origem e data de coleta)]
    CRU --> LEI[Leitura e extração<br/>CSV da CVM, XML da CDA,<br/>PDF pelas coordenadas com PDFBox]
    LEI --> AUTO{Autoverificação<br/>soma das linhas = TOTAL<br/>TOTAL = PL da CDA}
    AUTO -->|falhou| REC[Documento recusado,<br/>com o motivo]
    AUTO -->|passou| CON[Conciliação<br/>5 etapas, algoritmo húngaro,<br/>histórico entre trimestres]
    CON --> LIV[Pares com evidência<br/>e livro de divergências]
    CRU --> API[API Spring Boot]
    LIV --> API
    API --> PAG[Página Next.js]
```

Hoje a API serve o informe mensal, a série longa, as carteiras da CDA, o *look-through*, o comparador de
rastreabilidade e, desde a Fase 4, os pares e o livro de divergências da conciliação, gravados em versões, com a
exposição por devedor e a linha do tempo de cada devedor. Depois vieram os títulos de crédito da demonstração
financeira ([docs/evidencias-credito.md](docs/evidencias-credito.md)), os alertas por código
([docs/alertas.md](docs/alertas.md)), os fatores externos ([docs/fatores-externos.md](docs/fatores-externos.md)), o
dossiê de devedores ([docs/matriz-exposicao.md](docs/matriz-exposicao.md)) e as companhias abertas
([docs/companhias.md](docs/companhias.md)). Publicação na AWS:
[docs/deploy-aws.md](docs/deploy-aws.md). Por que cada ferramenta: [docs/decisoes.md](docs/decisoes.md).

## Conciliação por trimestre: Relatório Gerencial × CDA

Quanto do valor das linhas com devedor do relatório da gestora foi ligado a uma posição da CDA entregue à CVM.
Tolerâncias calibradas em set/2026 e aplicadas aos outros trimestres sem reajuste. Valores em R$ milhões, como
impressos no relatório. Detalhes, método e o contrafactual em [docs/conciliacao.md](docs/conciliacao.md).

| Trimestre | Conciliado | Linhas sem par | Divergências entre as fontes |
|---|---|---|---|
| dez/2025 | **100,00%** (1.426,9 de 1.426,9) | 0 | 12 |
| mar/2026 | **100,00%** (1.422,4 de 1.422,4) | 0 | 19 |
| jun/2026 | **94,54%** (1.311,3 de 1.387,1) | 1 (Consentini, 75,8) | 14 |
| set/2026 (calibração) | **99,99%** (1.324,8 de 1.324,9) | 1 (Copagri, 0,1) | 22 |

Divergências entre as fontes: taxa, valor, %PL incoerente e linhas somadas (67 nos quatro trimestres). Com a ligação
entre trimestres, o livro ganha mais quatro entradas de "par mudou por desempate histórico" (duas em mar, duas em set).
A auditoria contra a Demonstração Financeira de jun/2026 não encontrou par contradito
([docs/auditoria-df-2026-06.md](docs/auditoria-df-2026-06.md)).

### Exemplo do livro de divergências

Cada entrada traz os dois lados, com redação neutra e o caminho do nó no XML; nenhuma escolhe qual fonte está certa.

- **Taxa, Frialto (os quatro trimestres):** o relatório informa CDI + 6,50%; a CDA informa OUT 100% + 5% para a
  posição de mesmo valor (securitizadora OPEA, vencimento 2029-12-10).
- **Valor e %PL, Leal (set/2026):** o relatório informa R$ 19,4 mi e 1,7% do PL (R$ 19,4 mi seriam 1,18% do total); a
  CDA informa R$ 27,77 mi, 1,69% do PL. O par foi feito pela etapa 5, a única que usa o %PL.

## Demo de entrevista (5 minutos)

Roteiro da Fase 7. Pré-requisito: Compose no ar, carga feita e os documentos oficiais em `FUNDO_FIXTURES` (ver
[docs/conciliacao.md](docs/conciliacao.md#como-reproduzir)).

1. **Reimportar sem duplicar (1 min).** `./scripts/importar-carteira.sh` duas vezes: a segunda termina com
   `baixados=0, CDAs importadas=0`. O mesmo com `./scripts/importar-informe.sh 2026-10` (`novas versões=0`).
2. **Autoverificação barrando um layout quebrado (1 min).**
   `mvn -f backend/pom.xml test -Dtest=ExtratorRelatorioGerencialTest`: o caso
   `linhaPerdidaNaLeituraAparecePelaSomaEBloqueia` mostra uma linha sumida na extração sendo pega pela soma contra o
   TOTAL, e `semLinhaDeTotalODocumentoEhRecusado` mostra o documento recusado.
3. **A conciliação ligando "Hohl" a um CRA (1,5 min).** Em `target/conciliacao-oficial.md` (gerado pelo
   `ConciliacaoDocumentosOficiaisTest`): a linha "Hohl, R$ 66,1 mi" do relatório de jun/2026 ligada pela etapa 1, com
   confiança alta, a `TIT_AGRO_CRED_PRIV[5]` da CDA (R$ 66,12 mi), e a DF confirmando o CRA da Höhl Máquinas Agrícolas.
   O roteiro cita a True Securitizadora como emissora: conferir o nome no nó do XML antes da demo.
4. **Uma divergência com os dois documentos lado a lado (1,5 min).** Leal, set/2026: o relatório gerencial no PDF e a
   [CDA de set/2026 no Fundos.NET](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1348746), com a
   entrada do livro de divergências entre os dois.
