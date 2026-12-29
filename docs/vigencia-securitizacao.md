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
