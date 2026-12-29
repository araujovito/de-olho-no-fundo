# Handoff: FIIs de papel — desenvolvimento e revisão

## Escopo entregue nesta branch

- Catálogo de nove classes com identidade e elegibilidade verificadas na triagem de novembro/2026.
- Importação opt-in e idempotente de informes mensais e trimestrais CVM; validação de 126 informes e 1.453 linhas de carteira em PostgreSQL descartável.
- Conciliação independente KNCR11/KNSC11 com documentação FNET dos três trimestres. Resumo público somente mediante revisão explícita; não há aprovação automática nem publicação do snapshot bruto.
- Radar documental de CRI mensal: separa classe, lastro e posição FII. Vínculo por código direto e chave documental, sem concluir pagamento ou perda do FII.
- Precisão decimal das cotas declaradas de HCTR11, sem arredondamento, preservando o contrato histórico RURA11.

## Contratos para desenvolvimento

| Área | Referência |
|---|---|
| Catálogo, identidade, fontes e nove classes | [API](api-fiis-papel.md), [ampliação](expansao-fiis-papel-nove.md) |
| Ingestão CVM | [operacional](importacao-fiis-papel.md) |
| Coleta FNET e resumo de conciliação | [gate e API](conciliacao-fii-papel-resumo-revisado.md), [fontes KNUQ11](conciliacao-knuq11.md) |
| Radar CRI mensal | [contrato e casos documentais](api-radar-credito-fiis-papel.md) |
| MXRF11: conciliação por competência | [contrato e revisão](conciliacao-mxrf-por-competencia.md), [fontes auditadas](fiis-de-papel-mxrf11.md) |
| MXRF11: comparação histórica | [contrato, saldos e lacunas](comparacao-carteira-mxrf11.md) |
| FIIs de papel: qualidade da distribuição | [série mensal piloto e contrato](api-dividendos-fiis-papel.md) |
| QA operacional | [carga histórica, migração e desempenho](qa-fiis-papel.md) |

As migrations V23 (conciliação), V24 (radar CRI) e V25 (cotas FII) precisam coexistir em ordem. Novas migrations devem partir da última versão efetivamente presente na branch de desenvolvimento; não altere migrations já aplicadas. O teste de operação é feito em banco descartável. Não aplique alterações em produção por este handoff.

## Próximas frentes

- Implementação de backend em branch de desenvolvimento própria, a partir do tip confirmado de `feat/catalogo-fiis-papel`.
- Frontend em `feat/experiencia-fiis-papel`: usar contratos acima, distinguir estados sem dado, revisão pendente e fonte divergente. Não inferir código de título ou devedor por nome; não apresentar cobertura como risco.
- Revisão independente: auditoria de documentos, versões, competências, acurácia, valores e testes; PR/revisão sem alterar branches simultâneas.
- Prioridades: ingestão histórica/incremental com retificações de CRI sem sobrescrever silenciosamente; novos perfis de conciliação e adaptadores de relatório gerencial; CRA, dossiês e alertas com evidência independente; qualidade da distribuição e histórico comparável.
- Não confundir PL mensal e composição trimestral; não agregar posição de fundos predecessores sem evidência de continuidade; não somar classes ou montantes de lastro como perda do FII.

As amostras oficiais são obtidas das fontes indicadas, com hashes documentados. Os ZIPs e PDFs não entram no Git. Os testes de interface usam amostras explicitamente fictícias. Main e ambiente de produção não são destinos deste desenvolvimento.
