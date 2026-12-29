# Revisão independente de prontidão — Carteira Aberta

Escopo: ponta publicada `revisao/etapas-finais` em
`ce28e92118f05493863217230667cee12212ef0a` (21 commits sobre etapa 4).
Verificação de integridade, ponta a ponta e operação; nenhum acesso à
produção, alteração na main, merge ou deploy.

## Parecer

As sete etapas de implementação foram fechadas. A revisão independente
encontrou dois problemas de integridade de dados e um de recuperação operacional.
As correções de código são locais à revisão e testadas abaixo. **Não tratar
a branch como pronta para publicação em produção** até validar o piloto,
o procedimento de recuperação e os gatilhos de deploy. A disponibilidade
de séries, evidências e revisões humanas continua limitada pelas fontes.

| Prioridade | Achado verificável | Encaminhamento |
| --- | --- | --- |
| P1 | Um CSV de resultado CVM alterado mantendo competência/versão era rejeitado pela importação, mas não deixava evidência durável; o endpoint ainda retornava o valor anterior como DECLARADO. | Corrigido: manifesto de conflito do resultado, separado da composição, retenção do valor antigo como histórico e suspensão da resposta vigente; replay não reativa. Se a carteira também divergir, sua contestação é registrada. |
| P2 | O extrator gerencial do RURA gerava exceção inesperada ao faltar coluna do perfil, com teste desabilitado preexistente. | Corrigido: a recusa documental usa o mesmo tipo de erro do restante do extrator. Teste reativado, red/green demonstrado. |
| P2 | Consulta mensal de dividendos podia ler versões de cotas de instantes diferentes durante ingestão concorrente. | Corrigido: leitura transacional consistente por consulta/comparação. |
| P1 operacional | O procedimento de rollback com `pg_restore --clean --if-exists` na mesma base migrada falhou em laboratório: novas FKs impedem remover objetos antigos, e o histórico Flyway pode ficar incompatível. | Não usar restauração in-place como estratégia de recuperação. Ensaiar banco novo com parada/controle de escritores, validar versão/dados antes de qualquer troca; ver [runbook de prontidão V36](prontidao-operacional-v36.md). |
| P1 operacional | Merge na main pode acionar publicação automática se a variável da role AWS estiver configurada; smoke anterior verifica apenas rotas legadas. | Não autorizar merge até revisar gatilho e smoke das novas rotas. Não foram consultadas variáveis nem serviços de produção. |
| P1 operacional | Backups automáticos no mesmo disco/instância não demonstram sobrevivência à perda da instância. | Exigir cópia independente e restauração comprovada antes de produção. Não provisionar sem autorização. |

## Verificações desta revisão

- PG16.16 real, Spring Boot e Next.js em loopback, importação dos ZIPs CVM
  de 2026 para os nove FIIs, resultados e CRI/CRA setembro, sem dados particulares.
- 22 navegações reais (catálogo, nove fichas e comparador em 390 e 1366px)
  tanto antes quanto depois das correções,
  HTTP 200, sem erros JS/5xx/overflow horizontal e sem violações axe nas páginas.
  Reproduzir depois de iniciar API e site de homologação local com:
  `cd frontend && CHROME_PATH=/caminho/chromium node scripts/papel-real-e2e.mjs http://127.0.0.1:3000`.
- Regressão do CSV financeiro: CLI real com alteração sintética controlada
  em MXRF setembro v1; API previamente devolvia o valor antigo mesmo após
  a falha. Após correção, teste real PG/MockMvc protege o resultado e não
  suspende a carteira se somente o resultado diverge. Fonte ilegível e erro
  genérico não são evidência de conflito inventado.
- Extrator RURA: red 1/1 esperado no teste antes desabilitado; green 23 testes
  aprovados/24 enumerados, 1 fixture opcional ausente, zero falhas.
- Restaurabilidade: V33 e V36 com schema real/linhas sintéticas, pg_dump e
  pg_restore 16.16; restore em banco novo com `--exit-on-error --single-transaction`
  passou, Flyway validou e hashes de dados iguais. Não é uma certificação
  do backup de produção nem do volume de dados real.
- Smoke de piloto carregado com API oficial local aprovado; teste negativo
  com API sintética indisponível falhou corretamente, embora rota legada
  de saúde e página de catálogo retornassem HTTP 200.
- CI da entrega anterior ce28e92 (run 52500359851) concluído com sucesso.
- Reteste integrado: **860/879 Java Test** e **38/40 IT** com PG real,
  total **898 aprovados**, zero falhas e 21 fixtures/operações opcionais
  abortadas. Não há mais teste desabilitado no extrator RURA.
  Frontend 499 testes e Python 54 da rodada anterior (sem alteração de
  funções Python); repetição frontend sem falhas. Total de 1.451 testes
  aprovados nas suítes das últimas versões, mais navegação e smoke.
  CI da nova revisão deve ser consultado pelo SHA publicado.

## Condições para o piloto e a operação

1. Branch de revisão e CI aprovados; não executar deploy como efeito colateral.
2. Ambiente separado, com dados oficiais, configuração/segredos de homologação
   e acesso controlado. Importação opcional, sem escolher arquivo ou fonte
   divergente apenas para preencher lacunas.
3. Testar recuperação em banco novo e guarda independente de backup; definir
   procedimento autorizado de troca e retorno, sem destruir a base original.
4. Smoke das rotas novas (catálogo, ficha, comparador, radar e dividendos);
   conferir se há dados esperados, não apenas HTTP 200.
5. Executar o [smoke opt-in](prontidao-operacional-v36.md) com o recorte esperado.
6. Validar processo de revisão explícita, lacunas, alertas e monitoração do
   ciclo temporal antes do lançamento. Não prometer cobertura exaustiva,
   recomendação de investimento ou classificação de inadimplência.
