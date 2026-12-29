# API v1 da carteira histórica dos FIIs de papel

As rotas usam os informes **trimestrais** CVM já importados no PostgreSQL. Os nove tickers do [catálogo](api-fiis-papel.md) são aceitos, inclusive em minúsculas. Um ticker fora do catálogo retorna HTTP 404. O contrato histórico de RURA11 permanece separado.

| Rota GET | Seleção |
|---|---|
| `/api/v1/fundos/papel/{ticker}/carteira/competencias` | Datas e versões importadas, ordenadas por data e versão decrescentes |
| `/api/v1/fundos/papel/{ticker}/carteira` | `dataReferencia` obrigatória em `AAAA-MM-DD`, `versao` positiva opcional, `tipo` exato opcional |

Use `pagina` a partir de zero e `tamanho` entre 1 e 200. Os valores padrão são zero e 50. Parâmetros inválidos retornam HTTP 400. Um pedido de página além do fim devolve `itens: []` e mantém o total do recorte.

```text
GET /api/v1/fundos/papel/KNCR11/carteira?dataReferencia=2026-06-30&versao=1&tipo=CRI%2FCRA&pagina=0&tamanho=25
```

A consulta de datas retorna `ticker`, `cnpjClasse`, `informes` e `lacunas`. `informes` usa o envelope de paginação `{pagina, tamanho, totalItens, temProxima, itens}`. Cada item contém data de referência, versão, data de entrega, nome informado, contagem e valor total do informe, URL, arquivos CSV, SHA-256 do ZIP e do conteúdo, instante de coleta e a flag aditiva `fonteContestada`. Essa flag avalia a evidência documental do recorte, não apaga a declaração. Versões antigas permanecem acessíveis.

A consulta da carteira devolve `ticker`, `cnpjClasse`, `dataReferenciaSolicitada`, `versaoSolicitada`, `tipoSolicitado`, `moeda: "BRL"`, `informe`, `totaisPorTipo`, `coberturaCriCra`, `ativos` e `lacunas`:

- `informe` tem os mesmos campos da listagem de datas. Sem `versao`, escolhe-se a maior versão importada **da data exata solicitada**. Use a versão retornada nas páginas seguintes para continuar no mesmo informe se houver retificação.
- `totaisPorTipo` traz `{tipo, posicoes, valorReais}` por tipo declarado, em ordem estável. Os totais cobrem todas as linhas do informe; o filtro `tipo` e a paginação só afetam `ativos`.
- `coberturaCriCra` inclui `posicoes`, `posicoesComCodigo`, `posicoesSemCodigo`, `valorReais`, `valorComCodigoReais` e `valorSemCodigoReais` para linhas declaradas como `CRI`, `CRA` ou `CRI/CRA`. Conta linhas com código identificado no próprio informe. O número de códigos associados em um relatório de conciliação é uma medida separada.
- `ativos` usa o mesmo envelope da listagem de datas, com `totalItens` do recorte filtrado. Os itens seguem a ordem original da versão do informe e conservam a evidência disponível, inclusive `registroCsv`, `codigoTitulo`, emissor, emissão, série, quantidade e valor. Um emissor declarado pode ser a securitizadora.
- Os valores monetários são os saldos em reais declarados nas posições trimestrais.

## Lacunas

| Valor | Significado |
|---|---|
| `SEM_INFORMES_TRIMESTRAIS` | Nenhuma versão foi importada para o ticker da listagem de datas |
| `SEM_INFORME_TRIMESTRAL_NO_RECORTE` | Não há informe exatamente nessa data e versão pedidas. A resposta tem `informe: null`, `coberturaCriCra: null` e listas vazias |
| `INFORME_TRIMESTRAL_SEM_POSICOES` | Há um informe importado que não contém linhas de posições declaradas |
| `POSICOES_DIVERGENTES_DO_INFORME` | A soma ou a quantidade das linhas disponíveis diverge da contagem ou do valor armazenado no informe. Os dois resultados ficam visíveis |
| `CRI_CRA_SEM_CODIGO_IDENTIFICADO` | Pelo menos uma linha de CRI/CRA não tem código identificado |
| `FONTE_TRIMESTRAL_CONTESTADA` | Manifesto de coleta observou divergência ou versão posterior na competência selecionada. Histórico e fonte importada permanecem; comparação suspensa. |
| `POSICOES_SEM_REGISTRO_CSV` | Pelo menos uma linha está sem o número de registro da origem, como pode ocorrer com uma importação anterior à captura desse campo |

Informe ausente e informe entregue sem posições são estados distintos de cobertura documental.

## Validação

`HistoricoCarteiraFiiPapelApiIT` usa PostgreSQL 16. Exercita datas e versões exatas, fontes preservadas, paginação, filtros, respostas sem dados e parâmetros inválidos. Com `FUNDO_FIXTURE_CVM_PAPEL_DIR` apontando para o ZIP trimestral oficial `inf_trimestral_fii_2026.zip`, testa junho e setembro dos nove fundos e confronta versões, totais, códigos e registros com as linhas importadas. Nenhum ZIP é versionado.

## Comparador trimestral

`GET /api/v1/fundos/papel/comparacao-carteira?dataReferencia=2026-06-30&tickers=KNCR11,KNSC11,MXRF11`

O comparador recebe uma data-base exata e dois a nove tickers distintos do catálogo, separados por vírgula. Normaliza maiúsculas e minúsculas e apresenta os fundos em ordem alfabética. A API retorna HTTP 400 quando a seleção inclui ticker fora do catálogo, repetição ou apenas um fundo. Para cada ticker, usa a maior versão importada da data pedida e identifica a fonte selecionada. A métrica monetária é a soma dos saldos declarados no informe trimestral em reais.

A resposta inclui `dataReferencia`, `moeda`, `comparacaoDisponivel`, `fundosComparaveis` e `fundos`. Cada fundo traz `ticker`, `cnpjClasse`, `informe`, `metricas` e `lacunas`. As métricas consistem em `posicoesDeclaradas`, `valorDeclaradoReais`, `totaisPorTipo` e `coberturaCriCra`, com as mesmas definições da carteira histórica. Cada tipo preserva a classificação declarada no informe.

Quando falta o informe da data-base, faltam posições declaradas há divergência entre as posições e o informe, ou a fonte está contestada, as métricas desse fundo ficam nulas e a lacuna é indicada. A fonte permanece visível quando existe. A API indica `comparacaoDisponivel: true` com pelo menos dois fundos aptos. Os demais continuam na resposta com suas lacunas. A cobertura de código parcial é apresentada nas métricas do fundo.

O [OpenAPI v1](openapi-carteira-fiis-papel.yaml) contém os tipos e um exemplo sintético de comparação com apenas um fundo apto.
