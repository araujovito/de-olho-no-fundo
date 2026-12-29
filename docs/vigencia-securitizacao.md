# Observação de fontes CRI/CRA (etapa 4, V35)

A carga continua opt-in nos runners `ImportarRadarCri`/`ImportarRadarCra`. Nenhum lote existente é substituído. Outro SHA do ZIP anual é recusado, mas agora deixa uma observação independente por tipo e competência. O hash aceito, hash observado, coleta, URL e estado permanecem em `radar_fonte_observacao`. Falha de download, ausência de arquivo ou arquivo que muda durante leitura não constitui uma observação dos bytes estáveis. Falha de interpretação de bytes estáveis com hash distinto de lote aceito é pendência, não confirmação de retificação.

- `RECORTE_IDENTICO`: a projeção semântica mensal consumida pelo radar é igual. Outra compressão, ordem/registro de CSV ou alteração em outro mês não implica alteração desta competência. As provas históricas e SHA aceito ficam intocados.
- `RECORTE_DIVERGENTE`: a projeção semântica diverge. A vigência deve ser suspensa.
- `PENDENTE_LEITURA`: não foi possível verificar a projeção (arquivo novo inválido, recorte aceito inconsistente). A vigência deve ser suspensa, sem conclusão sobre alteração efetiva.

A identidade `radar-recorte-v1` usa todos os registros vigentes de emissão/classes/ativo-passivo/créditos efetivamente lidos pelo radar, ordenados canonicamente sem o ordinal físico, preservando múltiplas classes iguais, campo ausente versus zero e presença de aba. Decimais numericamente iguais têm hash igual; precisão não é arredondada. **Não** é uma comparação de todas as colunas do ZIP, de versões antigas descartadas pelo leitor ou de campos ainda não incorporados. Não prova ausência de alterações fora da projeção. Lotes novos recebem SHA semântico inicial; lotes legados não ganham prova retroativa, compara-se somente seu recorte comprometido se completo. Um lote novo cujo hash semântico guardado não corresponde à projeção atual não é certificado como idêntico.

A observação usa transação independente `REQUIRES_NEW`, lendo o lote comprometido, sem FK ou espera pela trava do lote concorrente. A importação usa trava do lote para serializar tentativa de duplicação. O erro e rollback do importador não revertem a observação. A corrida entre primeiros ZIPs idênticos na projeção deixa um lote aceito e uma observação da tentativa recusada; se um lote ainda não foi comprometido não se inventa evidência de um aceite. Dimensionar o pool para a conexão adicional da observação. Erro do próprio banco em gravar observação não é mascarado. A versão futura e sua revalidação são uma etapa separada. Repetir ZIP aceito não remove conflito/pendência histórica, nem reativa vínculos.

Contrato consumidor: `VigenciaSecuritizacao.situacao(banco,tipo,competencia)` retorna `SEM_LOTE`, `VIGENTE`, `FONTE_DIVERGENTE` ou `FONTE_PENDENTE`; `.bloqueada()` é verdadeiro nas duas últimas. A divergência prevalece se também houver pendência. Sem alteração de API nesta fatia. RURA11 e lotes de outras competências/tipos permanecem separados.

## Verificação

Java 21 / ECJ 3.41.0, compilação integral do backend e testes focados após Palantir Java Format 2.75.0; JUnit Console **2/2** aprovados, sem skips, PostgreSQL 16.16 real descartável com 34 migrações Flyway até V35. CLI com ZIPs oficiais CRI e CRA 2026, setembro CRI 2.490 emissões/5.036 classes, junho CRI 2.352/4.715 e setembro CRA 656/1.194. Mutação sintética de outro mês não bloqueou, mutação do mesmo mês persistiu mesmo com rollback externo, replay não desbloqueou, ZIP efetivo inválido suspendeu somente CRA. Corrida de primeira carga (2 threads) preservou um lote/uma observação em agosto; testes de unidade confirmam ordem, multiplicidade e nulo/zero. Sem rede no runner de teste; suíte Maven integral e consumidores integrados não testados nesta fatia.

## Integração e revisão da etapa 4

Consumidores do radar, histórico de eventos, gates MXRF/PCIP e interface foram integrados. Consultas não substituem posições arquivadas, mas suspendem vínculo, classe/lastro e associação de evento para fonte contestada. Contratos e testes em `docs/api-radar-credito-fiis-papel.md` e `docs/api-eventos-credito-fiis-papel.md`. Os filtros de categoria/data não revelam declarações ocultadas via contagem ou ordenação. O bloqueio respeita tipo CRI/CRA e competência; outra posição com mesma chave em mês não contestado não reabilita a prova histórica de um evento.

Verificação integrada: compilação de todo o backend via ECJ Java 21 e **25/25 testes Java dirigidos** em JUnit + PG16.16 descartável (34 migrations V1–35), incluindo MockMVC, gates PCIP/MXRF de junho/setembro, radar/eventos, arquivo oficial e mutações controladas. **487/487 testes Node**, inclusive prova MXRF oficial, build Next aprovado. A suíte Maven integral desta ponta local não foi rodada. Na última versão publicada anterior (`21ac0b8`), o CI remoto completo está aprovado (Maven, frontend, acessibilidade, scripts; mutação opcional pulada).

Teste de renderização com API sintética, sem usar dados de produção, rodado em Chromium headless 159 nos tamanhos 390 e 1366 px: HTTP 200, aviso e lacunas visíveis, vínculo suspenso, sem estado de classe adimplente ou evento afirmado, sem rolagem horizontal e zero violações axe no radar.
```bash
cd frontend
npm ci
npm run build
CHROME_PATH=/caminho/chromium node scripts/papel-vigencia-navegador.mjs
```

Esta fatia não instala rotina automática, não substitui lote contestado, não infere perda ou risco e não publica em produção. Próxima melhoria: revisão explícita de uma versão substituta com identidade e evidências independentes, retendo a trilha anterior. Medir custo de revalidação por evento em carteiras grandes.

## Revisão explícita e substituição (V36)

A operação não é automática nem está disponível por HTTP. O importador original continua recusando um ZIP diferente; repetir o aceito nunca remove uma contestação. Em particular, uma alteração observada em outro mês não contesta este mês se a projeção semântica for igual. A revisão não declara pagamento, calote, perda, situação futura ou identidade do devedor.

1. Identificar o tipo e a competência contestada e inspecionar a observação mais recente (inclusive as observações anteriores não resolvidas; o ID é o limite explícito da decisão).
2. Conferir o arquivo ativo no endereço anual oficial da CVM, seus hashes e os registros do mês. Para substituir, primeiro executar o importador normal para registrar uma observação legível do novo arquivo. Se a leitura for pendente, não substituir por esse arquivo.
3. Registrar parecer humano sobre as evidências examinadas. O operador deve confirmar o SHA atual, o novo SHA e o número da última observação. O runner baixa novamente da URL oficial fixa, sem redirecionamentos, com timeout, limite e retentativas: a comparação de hash detecta alteração ocorrida entre conferência e operação. **Não aceita arquivo local, URL arbitrária nem omissão de hashes.** Executar só em ambiente administrativo controlado; não é uma autorização automática para produção.

Exemplo de consulta, com o artefato backend e credenciais de teste/desenvolvimento:

```bash
java -jar backend.jar --spring.main.web-application-type=none \
  --fundo.operar-revisao-radar=true \
  --radar-revisao.acao=situacao --radar-revisao.tipo=CRI \
  --radar-revisao.competencia=2026-09
```

Exemplo de operação, **substituir os marcadores somente por dados efetivamente conferidos**:

```bash
java -jar backend.jar --spring.main.web-application-type=none \
  --fundo.operar-revisao-radar=true \
  --radar-revisao.acao=substituir --radar-revisao.tipo=CRI \
  --radar-revisao.competencia=2026-09 \
  --radar-revisao.observacao-id=ID_VERIFICADO \
  --radar-revisao.sha256-anterior=SHA_ATIVO \
  --radar-revisao.sha256-novo=SHA_CANDIDATO \
  '--radar-revisao.parecer=PARECER_DOCUMENTADO'
```

- `substituir`: exige SHA distinto do ativo, candidato idêntico à última observação legível (hash do ZIP e recorte) e integridade do recorte anterior. Preserva o lote anterior integralmente em JSONB com manifesto, linhas, ordinais, nulos e valores, e guarda bytes do ZIP revisado deduplicados por SHA. A troca das linhas ativas, a trilha de revisão e os bytes são uma única transação PostgreSQL (a chave da competência do lote permanece para preservar FKs de snapshots PCIP/MXRF, sem alterar seus hashes); falha restaura tudo. Eventos e conciliações presos ao SHA anterior continuam suspensos; não revalidar por equivalência de código ou por certeza apenas da classe/lastro. O replay de um evento com prova diferente é recusado. O restauro de um SHA já substituído está bloqueado mesmo em operação explícita, para evitar reativar automaticamente provas históricas. Uma eventual restauração exigirá uma política independente de re-prova dos consumidores.
- `revalidar`: mesmo comando, ação `revalidar` e SHA anterior igual ao novo; exige download atual oficial reproduzindo o mesmo recorte **e os mesmos ordinais físicos**, mesmo se houver pendência/observação divergente anterior. Não reescreve lote. Somente essa decisão explícita pode levantar a contestação e restaurar as provas intactas do SHA vigente. Nenhuma revisão válida para outra competência ou tipo é usada.
- A revisão guarda ação, observação, competência/tipo, SHA anterior/novo, hashes semânticos, URL/arquivo, data de coleta/decisão e parecer. FK composta impede que uma decisão aponte para observação de outra competência, tipo ou SHA ativo; triggers impedem atualização/exclusão normal de revisões e bytes. Observações históricas não são eliminadas. Consultar SQL administrativo somente leitura `radar_fonte_observacao`, `radar_fonte_revisao` e `radar_fonte_zip_revisado`. Controle de acesso e backups continuam responsabilidade do operador; não é uma proteção contra o administrador do banco.
- O limite de revisão é a **última observação exata** do mesmo tipo/mês. Qualquer observação não coberta posterior de recorte divergente ou leitura pendente suspende novamente. A trava por tipo/competência ordena revisor e observador, sem depender da trava de linha na transação independente de observação. O observador lê o lote depois da trava em READ COMMITTED. Outra competência/tipo não toma a mesma trava. O lote/recorte antigo, inclusive registros não disponíveis no ZIP novo, continua arquivado. Não inventamos bytes originais que nunca foram armazenados: no caso do primeiro lote anterior à V36, temos o SHA, a URL e o recorte integral carregado, mas não o ZIP bruto anterior no banco.
- A promoção pode atualizar o vínculo direto determinístico do radar real com o lote corrente, mas **não aprova** um manifesto PCIP/MXRF com hash anterior, nem cria/revisa um evento, nem confirma uma declaração ligada a SHA substituído. O catálogo de eventos continua sendo uma trilha curada por documento/trecho oficial e não uma busca integral de todos os emissores. Faltando documento ou identidade única, manter pendência.

### Verificação adicional

No PG16 descartável, repetir o teste de CLI com recortes oficiais CRI e CRA de 2026, mantidos no acervo local, e versões **sintéticas marcadas como teste**. O runner de revisão recebe apenas a fonte oficial simulada pelo fixture para que não publique nem revalide dados reais. Cobrir observação stale, hash esperado incorreto, rollback atomicamente, arquivamento de manifesto/ordinais e ZIP, replay anterior, revisão explícita, adulteração dos ordinais e observação concorrente pós-revisão. As verificações PG dos gates acrescentam substituição com snapshot PCIP revisado e MXRF pendente (estado da fixture), conferindo que as linhas de snapshots/revisões permanecem intactas e o SHA anterior não volta a validar, mesmo com a fonte mensal corrente vigente. O teste de consumidores usa MockMVC com fixture sintética, verifica a suspensão e restauração por prova idêntica, a troca de SHA que preserva a suspensão do evento histórico e a recusa de replay com prova antiga. A regressão do fato relevante oficial do Fundos.NET 1414602 continua tratando resgate **previsto** como previsão, não pagamento confirmado. Nenhum evento foi inserido em ambiente externo.

### Custo da revalidação de eventos

O cache existe apenas na consulta `REPEATABLE_READ`: a vigência mensal é lida uma vez por tipo/competência e a identidade corrente uma vez por código/competência. Cada declaração histórica ainda compara SHA, chave e ordinais próprios; outra requisição relê o banco. A associação de carteira também agrupa posições por código antes de confrontar as identidades. Teste PG16 com 20 eventos sintéticos, quatro códigos CRA de uma mesma competência, via MockMVC: **1 consulta de vigência + 4 de identidade** (contra 4 + 4 pelo algoritmo anterior, que já reutilizava prova idêntica); uma nova consulta a cinco eventos do mesmo código após contestação fez 1 consulta de vigência e nenhuma de identidade, suprimindo as declarações. Contagem de consultas reais de revalidação, não latência de produção nem total SQL da consulta trimestral.
