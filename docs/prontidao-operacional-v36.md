# Revisão pós-entrega: prontidão operacional V36

A revisão foi feita sobre a entrega `ce28e921`, sem acessar infraestrutura ou dados de produção e sem alterar o workflow de deploy. Este documento substitui, para o piloto, qualquer orientação anterior de rollback no mesmo banco migrado.

## Bloqueadores antes da produção

| Prioridade | Achado | Ação de aceite |
|---|---|---|
| P1 | O workflow de deploy pode disparar publicação após CI da `main` quando configurado. Não foram consultadas configurações de produção. | Não mesclar com finalidade apenas de teste; confirmar a política de publicação e obter autorização de implantação. |
| P1 | O fluxo de rollback anterior com `pg_restore --clean --if-exists` sobre o banco migrado falha na V34–36 e pode deixar um esquema parcialmente restaurado. | Recuperação lado a lado em banco novo, validação e plano de retorno, com backup e autorização. |
| P1 | O dump automático antes de migração é guardado no mesmo disco da instância, com três gerações e validação apenas do cabeçalho PGDMP. | Validar recuperação real, cópia separada do disco original, retenção e objetivo de recuperação. A escolha de armazenamento/custo cabe ao responsável. |
| P1 | O smoke de deploy testa `/`, `/sobre`, `/credito`, `/api/saude` (saúde da API de crédito antiga), não as novas fichas, radar, dividendos e comparador. HTTP 200 pode representar uma página de contingência. | Testar a carga e os estados do piloto com as nove fichas e o script opt-in de smoke, sem confundir página carregada com dados disponíveis. Não alterar automaticamente o deploy. |
| P2 | Limites de memória e disco do Compose/EC2 foram desenhados para volumes anteriores; V36 conserva arquivos de até 50 MB, versões e snapshots. Uma ficha abre diversas consultas simultâneas e o comparador multiplica esse custo. O QA local sequencial não mede o pico de uso. | Medir memória, disco, espaço de backup, p95, erros e concorrência realista no piloto. Definir alertas/limites antes de abrir tráfego amplo; não contratar recursos sem autorização. |
| P2 | A configuração de produção deve ser validada antes de publicar. O mesmo usuário do PostgreSQL inicializa a base, migra e atende leitura pública; a política de menor privilégio não está segregada. | Pré-produção: separar papéis de migração/importação e leitura, configurar permissões e verificar o acesso operacional às provas. |

## Ensaio de recuperação descartável

PostgreSQL, pg_dump e pg_restore 16.16; Flyway 11.7.2. Banco isolado, com as 32 migrations reais até V33 e dados **sintéticos** de um lote CRI. Aplicadas V34–V36 (35 migrations no total); foram adicionados uma observação, um ZIP de teste e um registro de revisão V36. Não são afirmações financeiras reais.

- Backup custom format V33 e V36; restauração em dois bancos novos e vazios com `--exit-on-error --single-transaction` retornou 0. O Flyway validou as versões 33 e 36 nas respectivas restaurações.
- SHA-256 dos dumps data-only (normalizados apenas os marcadores aleatórios restrict/unrestrict) foi idêntico antes/depois nas duas versões: preservou dados, versões, sequência e bytes V36. Introspecção ordenada de colunas, constraints, índices e triggers divergente em apenas uma expressão CHECK antiga: PostgreSQL distribuiu cast equivalente sobre os mesmos três CNPJs. Não é alegada identidade textual de todo o DDL.
- Em um terceiro banco descartável, inicialmente V36 restaurado, foi executado o comando antigo de rollback V33 (`--clean --if-exists`, sem parada no erro). Resultado: código 1, não conseguiu remover constraints e tabelas prévias referenciadas por FKs novas (`radar_cri_lote_pkey`, `informe_trimestral_fii_identidade_arquivo`, `documento_fundosnet_identidade_arquivo`). A tabela `radar_fonte_revisao` continuou presente, embora o histórico Flyway reportasse versão máxima 33.
- Não foram incluídos os volumes reais da AWS, todos os dados financeiros, falhas do disco ou restauração sob tráfego. A prova demonstra o mecanismo de falha e a alternativa tecnicamente viável, não garante RPO/RTO ou recuperação de produção.

Procedimento de piloto: gerar dump do banco de teste, restaurar em outro banco descartável, comparar dados/sequências, validar Flyway, consultas e evidências do SHA esperado. Depois simular a recuperação no sentido V36→V33 em banco **novo**, nunca sobrescrevendo o original. Registrar duração e espaço necessário.

## Portão de piloto e de produção

- Piloto local/privado: CI completo aprovado para o SHA, stack representativa, datasets oficiais e recortes conferidos, teste de carga e replay, smoke com dados e prova de recuperação descartável. As lacunas legítimas e os gates internos devem continuar visíveis.
- Antes de publicar: escolher e aprovar ambiente, confirmar orçamento, políticas de acesso, backup independente, observabilidade/alertas, janela de migração, plano de rollback e teste representativo de carga. Conferir fontes atualizadas, sem autorizar revisão documental pelo simples deploy. Não tratar uma conclusão de roteiro como autorização para produção.


### Smoke de prontidão do recorte

Com o frontend buildado apontando para uma API isolada e carregada, execute da pasta `frontend` (Chrome local, apontar `CHROME_PATH` quando necessário):

```sh
node scripts/smoke-piloto-fiis.mjs http://127.0.0.1:3000 2026-09-30 2026-09
```

Informe a data-base e o mês comparáveis esperados na amostra. O teste usa GET apenas, recusa endereços não locais, não abre fontes externas; testa saúde, catálogo confirmado (nove fundos esperados, qualificados de fora), uma ficha com carteira, radar/eventos, distribuição e histórico, e comparação renderizada. Não exige a existência de eventos positivos: `sem-eventos` é válido. Não muda o deploy.

Verificação desta revisão: Chrome headless, build local Next e API de amostras. Cenário positivo executado com sucesso; no negativo, as rotas dos FIIs ficaram indisponíveis enquanto a antiga saúde e a página de contingência do catálogo ainda respondiam 200. O novo smoke falhou corretamente com "HCTR11: catálogo não confirmou fonte". A API de amostras não prova dados de produção.
