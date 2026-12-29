# Revisão independente 2 — Carteira Aberta

**Base congelada:** frontend `138bce359cf6090d98e87c5667b4e866976b406f` (já contém o backend `c06661afe545bef59420306c3ce4a02e890ed3a7`). Esta rodada não altera branches de desenvolvimento, main, produção ou a revisão publicada `fb3feb2`.

## Correções verificadas

| Frente | Commit integrado | Achado e tratamento |
|---|---|---|
| Gate da Kinea | `f995d8b` | Reaplica a correção anterior à ponta atual; conflito CVM observado bloqueia revisão mesmo quando a gravação é rejeitada. |
| Gate do MXRF11 | `7daf5d2` | Na ponta original, adulterar os bytes do PDF preservando o metadado SHA mantinha o resumo REVISADO. A correção revalida bytes, posições e provas oficiais; conflito/retificação no período impede o resumo, a comparação e os códigos derivados para radar/eventos. Junho não perde revisão válida por uma divergência em setembro. |
| Frontend | `9ce7238` | Seis grupos adversariais falharam na base e passaram após correção. Referência, versão, SHA e CNPJ da ficha, prova do evento, identidade da posição, somas, denominador e hash da revisão precisam ser coerentes. O histórico continua distinto da posição atual. |
| Visual | sem alteração | Navegação, gráficos, leitura, teclado e acessibilidade em 320, 390 e 1366 px (fixtures sintéticas). Não houve defeito persistente que justificasse mudança. |

A revisão sintética em banco de teste não equivale à aprovação humana da publicação de dados. Nunca executar o preparo de um teste de aprovação em produção.

## Resultados efetivamente medidos

- Java: 816 testes `*Test` aprovados; 31 abortados e 1 ignorado. Mais 32 testes de integração selecionados (5 abortados, sem falhas), total **848 aprovados**. A mesma fonte oficial de junho, anteriormente indisponível, foi obtida e o seu hash confirmado. Os abortados são testes condicionais não executados: não devem ser anunciados como aprovados. A suite de integração usa `CatalogoFiiPapelApiIT`, `HistoricoCarteiraFiiPapelApiIT`, `RadarEventosCreditoApiIT`, `RadarCreditoFiiPapelApiIT` e `ImportarFiisPapelIT`; o teste novo `ConciliacaoMxrfVigenciaTest` faz parte do primeiro conjunto.
- Node: **484 aprovados**, inclusive prova de colisão do MXRF a partir da auditoria oficial. Build Next de produção aprovado. Python: **23 aprovados**, inclusive os dois perfis MXRF, sem skip.
- Total: **1.355 testes aprovados**, sem contar duplicadamente os testes direcionados dos agentes, nem adicionar ao total as navegações. O GitHub Actions do novo conjunto ainda não rodou.
- PostgreSQL descartável: migrações V26 → V32 aplicadas sobre base povoada; reimportação dos nove fundos reconheceu ZIPs idênticos. 99 mensais, 27 trimestrais e 4.248 posições nas três datas trimestrais de 2026; 27 registros de resultado. Comparação independente, por chave/versão/registro CSV/SHA, das **189 rubricas** dos resultados com a fonte original: 27 negativas e 27 nulas mantidas. Lotes CRI (junho: 2.352 emissões/4.715 classes; setembro: 2.490/5.036) e CRA setembro (656/1.194) foram importados como declarações, não como exposições do fundo.
- Chrome real, Next build e API Spring/PG reais, em 390/1366: **22 navegações aprovadas** (nove fichas, histórico do MXRF, comparador alinhado, em cada viewport). Sem overflow de página, estados inválidos ou erros JS. O primeiro ensaio do comparador desktop teve timeout esperando inatividade total de rede; o novo teste aguarda conteúdo renderizado e usa página nova por viewport. Todas as asserções foram repetidas e aprovadas após integração.
- Agente visual (independente, fixtures sintéticas): 30 combinações adicionais de páginas/viewport, 16 verificações Axe regulares e 10 com detalhes expandidos, teclado/leitura e gráficos. Um timeout transitório não persistiu no reteste. Esses números são validação da interface anterior às correções do contrato, não prova adicional de conteúdo financeiro.

## Casos de fontes reais

1. **MXRF11 30/09/2026:** 98 linhas CRI/CRA, 46 vínculos sem ambiguidade. Registro FII 38506 / JFL `23I1696564` não é inequívoco: CVM declara duas emissões, mesmo CNPJ Opea + 174/1, códigos `23F2356215` e `23I1696564`. O [edital 1416270](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1416270) é convocação futura, classificada como prevista em fixture de teste, sem afirmação de resultado. A consulta por ativo retorna o evento e zero posições de fundo; a consulta do MXRF retorna zero eventos ligados. Riza 38594/`24F2269312` série 1 e 38488/`24F2269311` série 2 mantêm vínculos distintos. O relatório de outubro menciona vendas de JFL; a foto de setembro não prova exposição atual. Não estimar perda ou calote a partir do aviso.
2. **MXRF11 outubro v2:** importação mensal retornou versão 2 em 17/11/2026, PL de R$ 5.197.799.914,65, VP por cota R$ 9,163862 e 567.206.273 cotas, comparados com [informe retificado 1388005](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1388005). O ZIP corrente não contém a versão 1; não simulamos uma versão 1 como se fosse arquivo original. Outubro não possui perfil de conciliação auditado e a rota segue 404. Os campos de passivo/CRI agregado do informe mensal não são persistidos nesse DTO; não inferir que os validamos no banco.
3. Comparador de dividendos MXRF11 x KNCR11 retorna `BASES_INCOMPATIVEIS` quando as bases não são equivalentes; não transforma `null` em zero ou resultados financeiros em pagamentos.

## Reprodução isolada

Usar um PostgreSQL local exclusivo para QA, nunca credenciais ou URL de produção. O script `frontend/scripts/papel-api-real-rodada2.mjs` exige URLs HTTP 127.0.0.1 e só consulta. Rode contra o API e o frontend da mesma branch, já com as migrações e as fixtures descritas abaixo. Scripts de carga podem ser executados no ambiente descartável conforme `docs/importacao-fiis-papel.md` e `docs/qa-fiis-papel.md`.

- ZIP FII trimestral 2026 SHA256 `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe`; mensal 2026 `560adc15b4ac316057b70ec9200816fb4ffcc244004582e5ad9707fafd81c91d`.
- ZIP CRI 2026 `46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a`; CRA 2026 `f298d747f265f87db6dcd5f9aaf5e5063ca20fc266d8729ce06dd61b3fe0a96b`.
- PDFs 1277999, 1367646, 1416270 oficiais; conteúdos e hashes esperados estão em `ConciliacaoMxrfAmostra.java`, no teste de vigência e nas fontes. O edital 1416270 baixado tem SHA `595314cf7724cdc076279a2e92e6b8f9331acfc841a8aa4a723da962ce6fca63`.
- Auditorias junho/setembro geradas por `scripts/auditar_chave_mxrf11.py`, hashes `6f4223265170220baf412c1827a9f5b2ffebdf7968f8035885a8f7d89966703f` e `bf922ecc832284e772bf241a50eefb908aab1fbc25694927a739fd77bb7e08fe`. Não commitar PDFs/ZIPs ou base de teste. Use os arquivos e os resumos de aprovação **sintéticos** do caso `ConciliacaoMxrfVigenciaTest` para as duas competências, e o evento JFL previsto, código `23I1696564`, documento 1416270, p.1, data 2027-01-08; somente no banco de QA.
- `FUNDO_FIXTURE_CVM_PAPEL_DIR`, `FUNDO_FIXTURE_MXRF_CONCILIACAO_DIR`, `FUNDO_FIXTURE_MXRF_DIR`, `FUNDO_FIXTURE_MXRF_JUN_DIR`, `FUNDO_FIXTURE_CVM_CRA_DIR` apontam para os diretórios das fontes; `FUNDO_FIXTURE_MXRF_AUDIT` aponta para o JSON de setembro. Defina as URLs locais `FUNDO_PG_TEST_URL`, `FUNDO_PG_TEST_API_URL`, `FUNDO_PG_TEST_RADAR_URL`, `FUNDO_PG_TEST_IMPORT_URL` com os bancos descartáveis permitidos pelos testes.
- Rode os testes Java, Node/Python e build; depois `CHROME_PATH=/caminho/do/chrome node frontend/scripts/papel-api-real-rodada2.mjs http://127.0.0.1:4352 http://127.0.0.1:4351`.

## Limitações para próximas revisões

Não testar somente hash do ZIP ou tolerância numérica. Um lote trimestral que não chegou à comparação da mesma versão por falha anterior (mensal/lacuna) pode não deixar o marcador tipado. A integridade integral dos bytes do ZIP CRI não foi reconstituída no banco; tentativa de substituir lote CRI não está registrada como retificação. As verificações revalidam as provas que sustentam ligações inequívocas, sem transformar todos os campos de declaração do lastro em prova de recebimento pelo fundo. O histórico antigo 2016–2020 opcional e outras fixtures ausentes não foram executados nesta rodada. Preservar as lacunas sem preencher com comparações entre datas não coincidentes. Não realizar merge ou deploy sem revisar o novo CI e as pontas que avançarem.
