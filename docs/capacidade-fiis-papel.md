# Capacidade e desempenho — FIIs de papel

## Baseline local em 29/12/2026

Base `fec9353` (ponta revisada): PostgreSQL 16.16 descartável, JVM 21.0.13.1 com heap máximo de 950 MiB, serviços e cliente na mesma máquina (9 CPUs lógicas visíveis, aproximadamente 9,7 GiB de memória total, ambiente compartilhado). Importação inicial e replay dos 22 ZIPs oficiais mensais/trimestrais CVM de 2016–2026 dos nove FIIs, resultados trimestrais e CRI/CRA set/2026. Consulte [QA da etapa 7](qa-etapa7-fiis-papel.md) para preparar a mesma amostra; o recorte de consulta é 30/09/2026, não o estado atual da carteira.

Carga mista: catálogo, comparador de nove e quatro fundos, radar KNCR completo, radar RECR página de 50 e carteira PCIP página de 50. Dois GETs de aquecimento por rota; 16 amostras de cada rota por rodada (96 GETs), clientes fechados (cada cliente inicia novo GET após a resposta). As respostas são verificadas contra contrato/recorte esperado; ausência de dados não conta como sucesso. p95 é o percentil pelo método nearest-rank; latências apenas de sucessos, falhas contadas separadamente. Inclui parsing/validação e abertura HTTP no cliente Python.

| Clientes simultâneos | GETs bem-sucedidos | GET/s | p50 total (ms) | p95 total (ms) | p95 comparador 9 (ms) | p95 radar KNCR (ms) |
|---:|---:|---:|---:|---:|---:|---:|
| 1 | 96/96 | 58,40 | 13,95 | 36,74 | 25,39 | 38,35 |
| 4 | 96/96 | 126,62 | 25,57 | 75,17 | 69,30 | 98,09 |
| 8 | 96/96 | 186,99 | 37,27 | 78,67 | 61,31 | 83,19 |

Sem falhas em 288 GETs medidos; lote de dados de sucesso de aproximadamente 3,2 MB por rodada. Radar completo KNCR retornou aproximadamente 115 kB por resposta; o paginado RECR retornou aproximadamente 37 kB, mas são fundos diferentes, portanto não é comparação causal da paginação. Importação inicial/replay de carteiras 22,0/5,9 s; resultados 13,7/13,1 s (com tempo de startup JVM). Não medir latência de página frontend a partir destes números.

## Reprodução

Em checkout com os artefatos oficiais já conferidos conforme o QA da etapa 7 e a base de teste **descartável**, execute o backend com host 127.0.0.1. Execute:

```sh
python3 -m unittest discover -s scripts -p 'test_qa_carga_fiis_papel.py'
python3 scripts/qa_carga_fiis_papel.py --api http://127.0.0.1:8797 \
  --clientes 1 4 8 --repeticoes 16 > carga-http.json
```

Porta pode variar; máximo de 12 clientes, 40 repetições por rota e quatro níveis distintos. GETs fixos, sem proxy, sem redirecionamento, sem escrita, sem credenciais. Não executar contra produção ou ambiente com dados reais privados. O JSON contém contadores, falhas, p50/p95 global e por rota, bytes e duração; o processo retorna erro para resposta incorreta. As 16 amostras por rota são insuficientes para estimativa estável da cauda; são evidência de uma amostra inicial.

## Gate de capacidade antes do lançamento

- Medir demanda real (frequência por endpoint, distribuição de recortes e volume/tamanho de respostas, número de usuários e simultaneidade esperada). Não extrapolar os 8 clientes locais para tráfego de produção.
- Usar ambiente de homologação isolado equivalente ao candidato de produção: frontend estático/SSR, proxy/TLS, rede entre serviços, banco PostgreSQL e configuração de pool realistas. Repetir várias rodadas com carga aberta gradual, teste de duração (soak) e consultas frias e quentes; manter importação e leitura em paralelo e medir contenção, filas e estabilidade após falha. Definir alvos p95/p99, taxa de erro e capacidade com margem *depois* de medir tráfego esperado.
- Registrar CPU/RSS/GC, tamanho do banco/índices, conexões ativas/pendentes e espera do pool, locks, I/O, tempo SQL por fingerprint, latência HTTP e filas de importação. No radar, examinar planos e payloads, primeiro para os casos realmente frequentes. Preservar data, versão da fonte e classificação contestada em qualquer ajuste de índice/cache.
- Planejar tamanho inicial de JVM e pool a partir de medições em ambiente equivalente; contar as conexões de cada réplica + jobs dentro do limite do banco e reservar conexões administrativas. Não aumentar pool/heap às cegas. Medir crescimento histórico, WAL e espaço temporário das importações para definir reserva de disco e backup.
- Validar limite de página/recorte na API, timeouts e backpressure nos clientes/proxy e observar taxa de erros. Com dados validados, repetir benchmark e comparar latência e integridade após cada mudança. Não publicar SLA com base no loopback, nem inferir custo AWS, disponibilidade ou escalabilidade horizontal.

## Primeira otimização: agrupamento das leituras do comparador

O comparador executava até 3 consultas por fundo (informe vigente da competência, verificação de evidência conflitante, agregação de posições). Agora são duas consultas para todo o lote, mais uma verificação de vigência por fundo que possui informe: de 27 para 11 consultas no máximo ao comparar nove fundos completos (redução estrutural de 59%, não de latência). Para quatro fundos completos, de 12 para 6. As leituras permanecem em transação repeatable read, com agrupamento exclusivamente da maior versão de cada classe/competência solicitada; ausência e contestação mantêm as métricas indisponíveis. Não há cache de informação financeira ou alteração de contrato.

Nova base descartável carregada e reimportada com os mesmos arquivos; novo processo JVM e mesma configuração, execução em ambiente compartilhado. Resultados da rodada após a mudança:

| Clientes | GETs OK | GET/s | p50 total (ms) | p95 total (ms) | p50 comparador 9 (ms) | p95 comparador 9 (ms) | p95 radar KNCR (ms) |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 96/96 | 38,95 | 14,23 | 101,19 | 13,78 | 442,81 | 65,46 |
| 4 | 96/96 | 156,58 | 20,97 | 50,58 | 19,51 | 50,58 | 56,79 |
| 8 | 96/96 | 253,61 | 25,09 | 50,23 | 23,74 | 46,26 | 53,97 |

Sem falhas em 288 GETs. Com 4 e 8 clientes houve melhora observada de throughput e p95, mas o p95 do comparador sequencial piorou fortemente (uma cauda de 442,81 ms; n=16, p95 corresponde ao maior tempo). Mudanças entre execuções podem incluir JIT, caches e concorrência com outros trabalhos; não atribuir diferenças de rotas sem mudança de código à otimização. A redução de viagens SQL é confirmada pela estrutura do código; o benefício de latência da mudança precisa ser repetido em ambiente equivalentemente isolado antes de estabelecer um alvo de desempenho. Se a regressão sequencial for persistente, reavaliar o plano SQL e a própria alteração.

Validação de integridade: sete testes de integração `HistoricoCarteiraFiiPapelApiIT` com PostgreSQL local passaram (incluindo versão, data, totais, ausência, contestação e isolamento por classe), e `qa_http_fiis_papel.py --repeticoes 1` passou em base oficial com nove fundos, 1.330 posições CRI/CRA, nove comparáveis em setembro/2026 e dois em dezembro/2016. A suíte de scripts teve 48 aprovados e 10 ignorados por fixtures opcionais (58 testes descobertos; os quatro novos passaram).
