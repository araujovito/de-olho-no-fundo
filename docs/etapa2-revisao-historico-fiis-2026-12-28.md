# Etapa 2 — revisão do motor de ingestão e histórico

Base: `73928a0` (segunda revisão independente), derivada da implementação Codex/Claude. A etapa 2 já tinha carga incremental, manifesto e operação histórica; esta revisão evita duplicar essas funcionalidades e corrige regressões efetivamente reproduzidas.

## Escopo disponível

Os [informes mensais](https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/) e [trimestrais](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/) da CVM disponibilizam ZIPs anuais **2016–2026**. Foram obtidos e verificados 22 ZIPs, 25.971.872 bytes, sem recorrer a fontes pagas ou extrapolar a série. São os nove fundos do catálogo, não todos os FIIs.

| Conferência independente | Número |
|---|---:|
| Pares fundo/ano avaliados | 99 |
| Pares aplicados | 75 |
| Ausências bilaterais declaradas | 24 |
| Informes mensais/versionados | 815 |
| Informes trimestrais/versionados | 269 |
| Posições trimestrais | 25.928 |
| Registros de resultado trimestral | 269 |
| Campos numéricos comparados (mensal / posições / resultados) | 4.075 / 51.856 / 1.883 |
| Total de campos conferidos | **57.814** |

Carga inicial em PostgreSQL descartável: 13 s (com migração/partida); replay: 4 s no ambiente de teste, sem generalizar desempenho de produção. As quatro tabelas financeiras tiveram fingerprints de linhas completas idênticos após os reprocessamentos finais, inclusive os resultados; manifesto registrou novas tentativas. O importador não preenche ausência com zero.

## Datas no histórico

| Fundo | Primeiro mensal | Primeiro trimestral |
|---|---|---|
| KNCR11 | 2017-01 | 2016-12-31 |
| MXRF11 | 2017-01 | 2016-12-31 |
| RECR11 | 2017-10 | 2017-12-31 |
| HCTR11 | 2018-10 | 2018-12-31 |
| PCIP11 | 2019-04 | 2019-06-30 |
| MCCI11 | 2019-08 | 2019-09-30 |
| KNSC11 | 2020-10 | 2020-12-31 |
| IRIM11 | 2021-05 | 2021-06-30 |
| KNUQ11 | 2022-12 | 2022-12-31 |

Todos têm observações até novembro/2026 no mensal e setembro/2026 no trimestral. Isso não afirma continuidade sem lacunas antes ou entre datas: consulte o manifesto de cada fundo. A classificação do fundo, assim como o regime FII/Fiagro, não deve ser retroprojetada.

## Correções

- **`d71209e`** — observação trimestral é independente de falha mensal e de rollback. Toda versão efetivamente lida é confrontada com histórico sob trava da classe; múltiplos conflitos preservados com hashes; nenhum par parcial é gravado. Ausência ou erro não vira conflito por presunção. Testes com mensal ausente/inválido, várias versões conflitantes, reordenação, rejeição, lacunas e replay. A coluna de registro legado mantém compatibilidade.
- **`e76992e`** — status HTTP 429/503 continua identificável mesmo se o corpo de erro exceder limites; `Retry-After` preservado. Chaves usam versão numérica, evitando `v01` e `v1` serem interpretadas como identidades distintas. Migração V33 amplia quantidade, valor e total para `numeric` sem escala fixa. A carga histórica real provou duas diferenças de precisão, e a migração não as corrige silenciosamente: reparo explícito, transacional e auditado, com prova do ZIP original, hash, linha, identidade e arredondamento antigo.
- **`1e69c66`** — 27 dos 269 resultados declaram referência em dia útil anterior ao fim-calendário do mês de fechamento. A carga abortava no registro 644 de KNCR11 **2017-12-29**, mesmo com informe geral/versão correspondente. Agora a API usa o mês solicitado, preserva a data literal e registra lacuna quando há mais de uma data distinta no mês; nunca adivinha, redata, mistura ou soma. A correção preserva dados históricos e a UI não rejeita a data válida. Na fonte real não houve mês com duas datas. Consulta HTTP pós-correção devolveu `2017-12-29`, `DECLARADO`, registro 644.

## Prova do reparo de precisão

Em banco descartável que havia aplicado V32 e importado as fontes antes da correção, a comparação de 25.928 linhas com os CSVs identificou exatamente duas divergências (ambas MXRF11):

| Referência, versão, linha | Campo | Fonte oficial | Persistência antiga |
|---|---|---:|---:|
| 2021-06-30 v1, 23011 | Valor | 0,00000000000027 | 0 |
| 2022-09-30 v1, 29866 | Quantidade | 783955,003802895 | 783955,00380290 |

V33 + reparo no ZIP original: 1 ajuste em cada execução, 0 na repetição; exatamente 2 registros de auditoria preservados. A tentativa com ZIP deliberadamente modificado, mesmo com as linhas originais intactas, foi recusada por SHA divergente e não modificou a auditoria. Posteriormente toda a série foi conferida novamente: **zero diferenças ou sobras** nos mensais, ativos e resultados. Não interpretar diferenças minúsculas como perda financeira, fraude ou mudança de exposição.

Nenhum banco real foi tocado. Para um ambiente que já importou dados em V32, revisar a [auditoria de ingestão histórica](auditoria-ingestao-historica-fii.md); fazer backup/ensaio autorizado antes de migração ou qualquer reparo. A execução normal da API não repara dados. Teste explicitamente em banco descartável:

```sh
java -jar backend/target/de-olho-no-fundo.jar --spring.main.web-application-type=none \
  --fundo.reparar-precisao-fii=true --reparo-fii.dir=/dados/cvm \
  --reparo-fii.ticker=MXRF11 --reparo-fii.referencia=2021-06-30 --reparo-fii.versao=1
# repetir para 2022-09-30, mesma versão, usando os bytes originais
```

O recorte seletivo `--fiis-papel.competencia=2026-10 --fiis-papel.periodicidade=MENSAL --fiis-papel.ticker=MXRF11` não mudou nenhum fingerprint financeiro (a v2 de outubro permanece vigente). Usar ano **ou** competência, não os dois simultaneamente.

## Reprodução da verificação independente

O utilitário `scripts/auditar_historico_fii_export.py` compara TSV local exportado do PostgreSQL descartável, sem cabeçalho, com valores decimais e registros dos ZIPs efetivamente importados. Ele exige exatamente o SHA original (um ZIP anual reescrito pode ter dados idênticos e hash diferente; nesse caso, use o arquivo coletado originalmente para esta prova). Rode com `--dir /dados/cvm --modo mensal|ativos|resultados --tsv /dados/export.tsv`. Colunas na ordem:

- mensal: `cnpj_classe, competencia, versao, patrimonio_liquido, valor_patrimonial_cota, numero_cotistas, cotas_emitidas, valor_ativo, arquivo_sha256`;
- ativos: `cnpj_classe, data_referencia, versao, registro_csv, quantidade, valor, arquivo_sha256` (SHA do informe trimestral pai);
- resultados: `cnpj_classe, data_referencia, versao, registro_csv, resultado_contabil_reais, resultado_financeiro_reais, financeiro_acumulado_reais, parcela_rendimento_retido_reais, rendimentos_declarados_reais, rendimentos_pagos_antecipadamente_reais, rendimento_liquido_a_pagar_reais, arquivo_sha256`.

Use TSV com representação decimal literal, nulos como campo vazio e somente os nove CNPJs do catálogo. Sem armazenar ZIPs, relatórios brutos, bases ou credenciais no Git.

## Revisão final integrada

- 837 testes Java `*Test` aprovados (22 abortados e 1 ignorado), 34 IT aprovados (3 abortados), 485 Node e 23 Python: **1.379 aprovados**, sem falhas. Build Next aprovado. As contagens não incluem novamente os testes direcionados dos agentes.
- PostgreSQL 16: migração V32 → V33 bem-sucedida na base histórica, reprocessamento e reparo repetidos, consulta HTTP do KNCR11 em 29/12/2017 e comparação CSV independente.
- Regressão real da rodada anterior repetida: 22 navegações (nove fichas, histórico MXRF e comparador em 390/1366 px) com API/PG reais; fontes, vínculos e bases incompatíveis mantidos; sem overflow ou erro JS.

## Limites

A revisão adicional do manifesto CRI/CRA demanda identidade semântica mensal e versões de cada emissão: mudança do hash anual isolada não prova retificação. Não bloquear revisão por falta de dados ou mera mudança de ZIP. Os gates de publicação e correspondência preservam limites de fonte/competência. A fixture de ZIP anterior de 2026 para teste de retificação e outras fixtures opcionais indisponíveis não foram executadas nesta rodada. Migração V33 foi reservada **localmente**; se trabalho concorrente criou outra V33, coordenar renumeração antes de integrar. Nenhum push, deploy ou merge foi feito nesta etapa.

## SHA256 dos 22 ZIPs utilizados

```text
241371adbb9279811fc91dc9cb9ba8dfb6d9f23106b5f7c87b5bb5d810ee1594  inf_mensal_fii_2016.zip
4d24ef325dce8a532b9ae65f69ab19c47a01d2c78be136ea9d74d4490fea1f29  inf_mensal_fii_2017.zip
8ecca5956b4cec26c8c85b6ebcd12d5d78bd31697f8cdc54273187db46907695  inf_mensal_fii_2018.zip
ba542efca10362e6ab5a49b56add4374748f6f4eb81c0a2bedb107d144e385b9  inf_mensal_fii_2019.zip
aec2dbc88d324d002517e96cc2cf74f404bfe038c1a254f6935ef0af5c411ba5  inf_mensal_fii_2020.zip
d7450231a77295b9f8a0daac94510062912f6ca8335b0dedc48571123526de0b  inf_mensal_fii_2021.zip
2fcc2f2ab36152422145f5e04d88c13739c4f5b96f590fc52e380374f88e95a7  inf_mensal_fii_2022.zip
1054b6e2f43cedb6489f9960b9cfa4d16a12c17cc3a01a3b7081bb7553ae0b5c  inf_mensal_fii_2023.zip
471794dbf929d572a73263d9825110f7187ce919631b69e0adcb5592b0e59598  inf_mensal_fii_2024.zip
9ec9dc51e9b9a23088308ca16f426271efba559ed2baf05677da1c844a1fd727  inf_mensal_fii_2025.zip
560adc15b4ac316057b70ec9200816fb4ffcc244004582e5ad9707fafd81c91d  inf_mensal_fii_2026.zip
042079e6bd359145c723987732e1ffe2dd77fc192ec50134d0aec7e869ab5827  inf_trimestral_fii_2016.zip
18edef574db9d35f9620eedcb3123322c86931dbb2d25190205e3a703fe8c289  inf_trimestral_fii_2017.zip
61406daef4cdf406a8b205d4e70ef90c313fe5219412c1276f63e76bac39459d  inf_trimestral_fii_2018.zip
533551809790a518b2948993088aeaa249c5ddca741606293a253c98602db2fe  inf_trimestral_fii_2019.zip
30baf63f9534f49c0b1014eb5eb8dd527ac1835dad6490504088478295916965  inf_trimestral_fii_2020.zip
a099a3504addc22228b0c20a8ba591f7f6dbe3414626c0161f159409288df600  inf_trimestral_fii_2021.zip
bb28ef3d7787a9b1cceb3c67a9560349f904908f81b1bbefaeb1d82006b37906  inf_trimestral_fii_2022.zip
bc9bd84acfe2fe881e7ba8e9ac9bdf9adccfa603b65a81c2d3cf7cb8175b1eda  inf_trimestral_fii_2023.zip
11673bc019d71eb5ed2f10a8011d8148101ebc36bb17dbcabebd50efca66db89  inf_trimestral_fii_2024.zip
8ededfd38c8520a0f1db479080ce6e83d74471d861c25ab986b593afdd811811  inf_trimestral_fii_2025.zip
7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe  inf_trimestral_fii_2026.zip
```
