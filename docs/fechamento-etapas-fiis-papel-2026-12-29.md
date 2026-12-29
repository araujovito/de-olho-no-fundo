# Carteira Aberta — fechamento técnico da expansão dos FIIs de papel

Rodada de 29/12/2026. Base de revisão publicada: `revisao/etapa4-radar` em
`4d1f02877c9d68fc1781d9b00aecd0a33fc3d5dc`. Ponta da implementação integrada
`revisao/etapas-finais`: `bc5c0561bace2ffd141e6b10733494149ec0b5c2` (árvore
`843fc32791de174daddc0deffa51bd169a1887a9`), 19 commits incrementais. Um commit exclusivamente de formatação após a ponta
acima corrigiu a indentação de duas linhas SQL reportadas pelo Spotless:
`3b87e9457e8010be30e14ac1276361492e387268`. Nenhuma alteração de comportamento.
Main e branches Codex/Claude preservadas. Nenhum merge ou deploy. Total de testes aprovados nesta rodada integrada: **1.449**
(896 Java, 499 frontend, 54 Python).

## Entregas verificáveis

| Etapa | Entrega | Evidência / condição |
| --- | --- | --- |
| 1–2 | Estabilização, ingestão incremental e histórico | 22 ZIPs CVM 2016–2026, 815 mensais, 269 trimestrais, 25.928 posições; auditoria de 57.814 campos na etapa 2. |
| 3 | Conciliação por gestora e competência | Adaptadores offline IRIM/MCCI/RECR e PCIP, gate interno PCIP em duas competências. Cobertura documental não é probabilidade de calote. |
| 4 | Radar de CRI/CRA, eventos e vigência | V35/V36 mantém observações e revisão explícita; fonte substituída preserva trilha, FKs, provas e histórico. Replay não reativa. Auditoria local de documentos separa lacunas e candidatos. |
| 5 | Qualidade da distribuição | Sete competências adicionais de PCIP, IRIM, MCCI, RECR em cinco PDFs oficiais pinados. MXRF suspende derivados se a prova de cotas for contestada. |
| 6 | API e frontend comparáveis | Lacunas mensais/trimestrais explícitas, bases exatas, filtros/paginação, hashes, dados históricos preservados, versões contestadas sem métricas indevidas. |
| 7 | QA operacional | Migração V33 com dados já gravados até V36 em PostgreSQL descartável; replay, evidências reais e HTTP de nove fundos; testes e reprodução documentados. |

Referências: [histórico CVM](etapa2-revisao-historico-fiis-2026-12-28.md),
[conciliação](etapa3-plano-conciliacao-multifundo.md),
[gate PCIP](gate-conciliacao-pcip11.md), [vigência radar](vigencia-securitizacao.md),
[auditoria de eventos](auditoria-coleta-eventos-oficiais.md),
[dividendos](api-dividendos-fiis-papel.md),
[histórico da carteira](api-carteira-historica-fiis-papel.md),
[QA e reprodução](qa-etapa7-fiis-papel.md).

## Resultado dos testes e medição

- Python: **54/54** aprovados, sem skips, inclusive documentos oficiais e recortes adversariais.
- Frontend: **499/499** aprovados, sem skips; build Next.js aprovado. Navegação Chromium
  headless em 390 e 1366 px, HTTP 200, sem overflow/erros e zero violações axe
  nas seções de radar e comparador examinadas (API sintética).
- Java: compilação integral Java 21/ECJ; suíte PG real e atualização de V33 ocupado
  para V36; nenhuma fonte de produção. A primeira integração encontrou dois
  stubs obsoletos de testes após o método de consulta em lote; corrigidos
  (3/3 em rerun dirigido). Reteste integral local: **858/878 testes** aprovados (19 abortados por
  fixtures/operações externas opcionais e 1 teste já desabilitado no extrator
  gerencial RURA por exceção de cabeçalho sem coluna); mais **38/40 IT** em
  PostgreSQL real (2 fixtures opcionais indisponíveis). Zero falhas. São
  **896 testes Java aprovados**. A execução anterior não foi ocultada; os stubs
  foram ajustados para conferir o novo contrato. CI remoto da ponta corrigida
  em execução, Spotless aprovado; consultar o GitHub Actions para resultado final.
- HTTP real em Spring + PostgreSQL 16.16: 9 fundos, 1.330 lotes diretos CRI/CRA,
  89 páginas de ativos com totais exatos; 9 fundos comparáveis em setembro de
  2026, 2 em dezembro de 2016. HCTR decimal, alias PCIP, RURA separado,
  fundos qualificados excluídos, códigos de erro e lacunas verificados.
- 22 ZIPs históricos e 9 PDFs Kinea pinados por hash. Coleta de quatro documentos
  oficiais de eventos: dois candidatos documentais e dois PDFs ilegíveis sem OCR;
  um atraso registrado exclusivamente em banco de teste, sem associação a saldo
  de fundo. Repasse multipágina sem identidade suficiente não virou evento.

Medição local da ponta de código publicada (loopback, sem TLS, concorrência
de outras tarefas, amostra pequena; não é SLA ou benchmark de produção):

| Operação | Mediana | p95 |
| --- | ---: | ---: |
| Carteira paginada (89 chamadas) | 8,66 ms | 22,73 ms |
| Comparador (11 chamadas) | 17,72 ms | 48,79 ms |
| Radar KNCR (10 chamadas) | 27,95 ms | 126,47 ms |
| Radar RECR paginado (10 chamadas) | 31,33 ms | 41,52 ms |
| Eventos (9 chamadas) | 23,19 ms | 61,81 ms |

Carga dos informes: 21,07 s; replay: 6,24 s. Resultados: 12,65 s;
replay: 15,47 s. A revisão exige mais trabalho de vigência que a base anterior;
não confundir diferença de latência com equivalência de ambiente.

## Limites e próximos passos de produto

- Gates de revisão documental continuam internos. Não converter candidatos de
  PCIP/IRIM/MCCI/RECR em exposições por devedor antes de aprovação e evidência
  única; fontes indisponíveis e conflitos permanecem registrados.
- Série de distribuição não é completa para todos os meses/fundos. RECR tem
  previsão, não cobertura; HCTR ainda sem série gerencial validada. Saldos de
  resultado, reservas, resultado contábil, pagamentos e caixa são distintos.
- Radar não é cobertura exaustiva de comunicados, não estima probabilidade de
  inadimplência e não prova pagamento ou perda do fundo. Nova fonte exige revisão.
- As etapas de implementação e QA foram executadas em branches de revisão.
  A próxima decisão de negócio é validar o piloto em ambiente autorizado
  separado e definir implantação/monitoramento; não houve operação de produção.
