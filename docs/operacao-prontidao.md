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

## Evidências locais adicionais (sem certificação de cobertura)

A resposta de qualidade inclui `evidenciasLocais` como extensão aditiva: clientes antigos podem ignorá-la. Os campos legados `coberturaEventos` e `coberturaDividendosGerenciais` permanecem `NAO_MEDIDA` e `situacao` continua referindo-se apenas à competência dos recortes existentes. Os dois avisos novos são sempre verdadeiros: `coberturaExternaNaoVerificada` e `falhasAntesDeRegistroNaoMedidas`. Não há inferência sobre documentos que nunca foram listados/baixados, coleta que falhou antes de persistir observação ou manifesto, ou janela não examinada. Combine com o [monitor de ciclos](runner-ciclos-coleta.md), [triagem dos manifestos](monitor-manifestos-fii.md) e [auditoria documental](auditoria-coleta-eventos-oficiais.md).

| Inventário local | O que realmente é contado |
| --- | --- |
| `cri` / `cra` | Competência do último lote de cada tipo, contagens declaradas no lote e persistidas de emissões/classes; emissões sem registro ativo/passivo ou créditos; classes sem código CETIP; presença de hash semântico (não seu valor). A falta de um registro não indica atraso, perda ou falha de pagamento. As contagens declaradas são as gravadas por nosso importador, não o total externo da CVM. |
| `eventos` | Todos os registros locais (inclusive cancelados), quantos sem versão e com última versão cancelada, quantos sem o mesmo arquivo mensal da prova de identidade ou com fonte mensal bloqueada, quantos com PDF da última versão divergente. Quantidade de versões de arquivos-fonte armazenadas e IDs de documentos com mais de um hash. Inclui último registro temporal, não a data do evento ou recebimento financeiro. |
| `pdfsAlertas` | PDFs do **cache de alertas** com último status gravado AC, quantos ilegíveis (texto nulo), quantos com texto extraído vazio, quantos sem sequer um par documento/código verificado, e última data de download. Contagens podem se sobrepor; não somar. Não abrange PDFs arquivados em outros módulos nem o universo de documentos Fundos.NET. Status AC é observação local anterior, não confirmação online atual. |

`SEM_REGISTRO_LOCAL` significa ausência no universo consultado; zero eventos registrados não significa que não ocorreram eventos, e zero PDFs ilegíveis não prova leitura completa. `EVIDENCIA_LOCAL_PARCIAL` significa que existem registros, **sem** certificação de cobertura. `INCONSISTENTE_LOCAL` identifica contagem do lote diferente das linhas persistidas ou evento sem versão. `FONTE_CONTESTADA` indica fonte mensal pendente/divergente para o lote, ou evidência documental/arquivo mensal de identidade contestado no inventário de eventos; tem precedência sobre inconsistência. A vigência exata do lote CRI/CRA separa `VIGENTE`, `FONTE_PENDENTE`, `FONTE_DIVERGENTE` e `SEM_LOTE`. Mesmo quando o hash semântico existe, a cobertura externa não é medida. Os contadores de identidade são sinais agregados necessários, não substituem a validação de chave/ordinais/SHA/trecho realizada pelo endpoint de eventos; um arquivo de identidade diferente pode exigir revisão mesmo quando o recorte aceito foi atualizado de forma legítima.

Os PDFs de dividendos editoriais não estão contemplados por esse cache: uma série curada de relatórios não comprova a lista de documentos que deveriam ter sido examinados. Nenhum indicador novo mede qualidade de dividendo, risco, lastro, exposição de um fundo, pagamento de classe, calote, perda ou garantia.

O endpoint continua somente leitura em snapshot repeatable read (timeout transacional de 5s, limites do perfil público); consulta metadados/agregações SQL de tamanho de resposta fixo, não traz PDFs, texto, hashes, nomes de documentos, URLs ou mensagens de exceção. O CRI/CRA usa somente a competência do último lote, enquanto o inventário de eventos/cache agrega o histórico local. Estes últimos ainda exigem varrer os registros pertinentes e devem ser medidos em homologação com maior acervo; caso a consulta falhe/expire, qualidade retorna 503, não um sucesso parcial inventado. Prontidão verifica as tabelas de alerta existentes sem varrer linhas. Não há migração nova nem mudança nos privilégios; a conta de leitura com SELECT nas tabelas existentes é suficiente no ensaio, não prova do papel remoto de produção.

`OperacaoLeituraPgTest` usa PostgreSQL descartável com ZIPs oficiais FII/CRI/CRA, cenários negativos sintéticos de PDF/observação/contagem e conta de leitura dedicada. `RadarEventosCreditoApiIT` verifica via rotas reais do Spring os eventos/PDFs versionados, inclusive cancelados, PDF contestado e acervo sem evento registrado. Nenhuma coleta externa, verificação de todos os PDFs de produção ou medição de SLO foi realizada.

### Custo observado do inventário (laboratório)

Com os nove FIIs de 2026, informes/resultados trimestrais e lotes CRI/CRA
oficiais de setembro, perfil público e papel leitor, foi ensaiada a
mesma base descartável antes/depois: três aquecimentos e vinte GETs
sequenciais por versão. As 40 respostas foram válidas. Resposta
anterior: 6.582 bytes, p50 29,16 ms, p95 46,87 ms; resposta com
inventário: 7.853 bytes, p50 24,12 ms, p95 38,12 ms. A ordem dos ensaios,
cache aquecido, amostra pequena e tabelas de eventos/PDF vazias não
permitem afirmar melhoria de velocidade ou capacidade produtiva.
A evidência demonstra apenas ausência de degradação grosseira nesta
amostra local; medir com histórico de eventos/PDF e concorrência na
homologação. Nenhum teste de carga em serviço externo.
