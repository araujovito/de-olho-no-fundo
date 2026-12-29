# Operação de leitura: disponibilidade e atualização

A disponibilidade técnica não comprova atualização nem cobertura dos documentos financeiros. As sondas legadas de saúde foram mantidas sem mudança de contrato.

## Sondas independentes

| Sonda | HTTP 200 | HTTP 503 |
| --- | --- | --- |
| Backend `GET /api/v1/operacao/vivo` | processo responde, sem consultar banco | falha do próprio processo/transporte (não é emitido em erro do banco) |
| Backend `GET /api/v1/operacao/prontidao` | acesso de leitura às tabelas e colunas representativas das superfícies FII, resultados, CRI, CRA, radar, eventos e conciliações | falha de acesso, schema incompleto ou indisponibilidade do banco |
| Frontend `GET /api/prontidao` | API nova confirmou explicitamente a prontidão | backend não respondeu, não pôde ser interpretado ou não confirmou prontidão |
| Backend `GET /api/v1/operacao/qualidade` | indicadores puderam ser calculados (inclusive se faltam dados) | não foi possível consultar as fontes locais |

Todas as respostas novas são sem cache; nenhuma expõe conexão, stacktrace, mensagem de driver ou informação de carteira além de ticker e metadados temporais. A prontidão não exige importação e não contata CVM/FNET, para que uma lacuna de dados não derrube uma interface ainda utilizável. A consulta de readiness não lê linhas; o limite de transação JDBC é 3 segundos, sem incluir a espera do pool/conexão, que precisa ser configurada e observada separadamente. A qualidade usa snapshot consistente com limite JDBC de 5 segundos.

## Metas de atualização

A consulta de qualidade usa a data de avaliação no fuso de São Paulo. Defaults operacionais configuráveis:

- `fundo.operacao.atraso-mensal-meses=2`: mês de referência alvo para informe mensal CVM de FII, CRI e CRA.
- `fundo.operacao.atraso-trimestral-meses=2`: trimestre civil encerrado até o mês de avaliação menos essa margem, para composição trimestral e resultado trimestral da versão exata indicada pelo catálogo de FII.
- Valores aceitos: 1–12 meses. Em dezembro, com margem 2, o alvo mensal é outubro e trimestral setembro. Isso é uma meta operacional conservadora, não um prazo regulatório.

Cada recorte retorna fonte, data de referência original, data da coleta registrada, competência-alvo e flags. O status primário explicita `SEM_DADOS`, `SEM_POSICOES` (carteira trimestral), `DATA_FUTURA`, `FONTE_CONTESTADA`, `DEFASADO` ou `NA_META`; a flag `defasado` é independente da contestação. Nenhuma data é inventada a partir de data de upload. Para CRI/CRA verifica o último lote separado por tipo, não cada emissão. Para resultado, não usa dados de outra versão ou competência como substituto.

`situacao=RECORTES_NA_META` significa apenas que os recortes examinados satisfazem sua meta de competência. Não valida todas as posições, campos ou a versão recém-publicada na fonte externa. A cobertura integral permanece explicitamente não verificada. A cobertura de eventos e dividendos gerenciais é `NAO_MEDIDA`: as sondas não verificam PDFs, ingestão completa, evidências de todos os títulos, fontes externas ou reconciliação econômica. `ATENCAO` ou `SEM_DADOS` não são risco de crédito, recomendação financeira ou falha de disponibilidade técnica.

## Como validar localmente

```sh
curl --fail-with-body -i http://127.0.0.1:8080/api/v1/operacao/vivo
curl --fail-with-body -i http://127.0.0.1:8080/api/v1/operacao/prontidao
curl --fail-with-body -i http://127.0.0.1:8080/api/v1/operacao/qualidade
curl --fail-with-body -i http://127.0.0.1:3000/api/prontidao
```

Testes focalizados: `OperacaoLeituraTest`, `OperacaoLeituraPgTest` com PostgreSQL descartável e fixtures oficiais existentes; `node --test frontend/prontidao.test.mjs`. A integração PG prova estado de schema incompleto, banco vazio e carga com recortes reais. Não execute testes de falha em um ambiente de produção.

Próximos incrementos: observar taxa de 503 e latência separadamente, freshness por fonte/competência e alertas com janela de tolerância; medir as lacunas explícitas dos eventos/PDFs; garantir smoke com dados oficiais em CI; definir SLOs e responsáveis antes de conectar qualquer mecanismo de alerta. Não houve mudança de configuração de deploy, monitoramento externo ou infraestrutura.
