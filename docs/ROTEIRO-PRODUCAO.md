# Carteira Aberta — roteiro para produção

**Objetivo:** transformar a expansão dos FIIs de papel em um produto
disponível, sustentável e confiável para investidores reais, preservando
RURA11, rastreabilidade e dados públicos. Não basta compilar, passar no CI
ou abrir uma página de piloto.

Base inicial: revisão publicada `f35a54d3945ea3922284cee23bdcfeade8e8021d`
([auditoria](revisao-prontidao-piloto-2026-12-29.md)).
Nove fundos, 22 ZIPs da CVM (2016–2026), 1.451 testes aprovados, 22 navegações
reais e smoke de piloto. CI da entrega anterior verde, CI da revisão deve
ser confirmado. A recuperação in-place comprovadamente falhou; recuperação
em banco novo foi verificada em laboratório com dados sintéticos.
O projeto não está certificado para produção. Nenhum merge/deploy automatico,
provisionamento ou gasto faz parte desse roteiro técnico.

**Método:** etapas sem calendário artificial. Cada tarefa tem critério de
aceite que pode ser demonstrado; commit pequeno, revisão independente,
teste negativo e positivo e CI do SHA final. Separar implementação validada
localmente de homologação e produção. Só promover quando as dependências
do portão forem satisfeitas. Prioridades P0 (bloqueia publicação),
P1 (primeira versão de produção), P2 (estabilização/evolução).

## 1. P0 — recuperação e release seguro

- [ ] Eliminar o rollback destrutivo no mesmo banco migrado. Ensaiar
  restauração em banco novo, validar Flyway correspondente, fingerprint de
  dados, sequência e evidências, e preservar a base anterior. Falha deve
  abortar sem troca.
- [ ] Backup verificável: manifesto/hash, teste de leitura e recuperação,
  retenção definida, cópia criptografada fora do disco original, verificação
  periódica e alarme de backup atrasado. Definir destino e custo com aprovação.
- [ ] Definir RPO/RTO aprovados por Vitor (perda tolerada de dados e tempo
  de recuperação); medir restore de base representativa, não só sintética.
- [ ] Migrar homologação populada antes de produção, testar upgrade
  V33→V36 e posteriores, comportamento da versão anterior, snapshot e
  procedimento de retorno. Sem alteração de migrations já aplicadas.
- [ ] Separar promoção de código e atualização de dados. Merge não deve ser
  confundido com autorização de deploy; verificar gatilho existente e
  adotar gate explícito de release antes de ativar qualquer publicação.
- [ ] Smoke do release precisa testar conteúdo esperado, não apenas HTTP200:
  catálogo, ficha, carteira, radar, eventos, dividendos, comparador, RURA11.
  O script opt-in do piloto já existe; conectar à validação de release em
  homologação e decidir o que bloqueia a promoção. Nenhum deploy aqui.
- [ ] Aprovar política de versionamento/tag, release notes, CI verde da
  branch, revisão/PR e janela de manutenção. Executar rollback ensaiado com
  ação autorizada e plano de comunicação de falha.

**Aceite:** restaurar backup em banco separado e provar identidade;
zero falha silenciosa de migração/smoke; autorização explícita para
publicar, nenhuma credencial ou identificador operacional no Git.

## 2. P0/P1 — segurança, privacidade e limites de abuso

- [ ] Separar papéis PostgreSQL: proprietário/migração, ingestão
  administrativa e leitura da aplicação. Provar que leitor não altera,
  exclui ou lê documentos internos desnecessários; rotacionar credenciais
  por canal seguro e sem interromper operação; validar privilégios antes
  de mudar produção.
- [ ] Inventariar endpoints públicos vs administrativos. Manter catálogo/
  ficha públicos; revisão de fonte, importação, configurações e dado cru
  restritos a operação autorizada. Teste negativo de rotas administrativas,
  métodos de escrita e tentativa de acesso cruzado entre fundos.
- [ ] Validar entrada/intervalos/tickers/limites de paginação e corpo,
  impedir consultas sem limite e exposição de stacktrace, mensagens SQL,
  headers de segredo ou dados pessoais. Testes regressão e abuso somente local.
- [ ] Rever CORS/CSRF quando aplicável, cabeçalhos de segurança, redirecionamentos,
  cache com dados públicos, TLS, proteção contra scraping abusivo/DoS e
  limitação de requisições na borda. Sem criar conta obrigatória para leitura.
- [ ] Lint/análise estática e verificação de dependências do Java/Node/imagens;
  SBOM e verificação de segredos no CI. Tratar vulnerabilidades pela
  exploração real, não ignorar achados. Atualizações isoladas e reversíveis.
- [ ] Minimizar dados pessoais, logs e analytics; política de privacidade
  compatível com o que realmente é coletado. Não divulgar due diligence
  privada, PII ou atribuir devedor a partir de emissora.

**Aceite:** leituras públicas e fontes legítimas funcionam; operações
privilegiadas negadas aos papéis indevidos; zero achado crítico não
resolvido; controle de acesso e registros de auditoria verificados.

## 3. P1 — qualidade, atualidade e automação dos dados

- [ ] Calendário operacional por fonte/competência (CVM mensais/trimestrais,
  FNET, relatórios, CRI/CRA e eventos), última tentativa, última ingestão
  válida, idade, lacunas de cobertura, versão/retificação e fallback
  explícito. Separar fonte ausente, pendente, velha e conflitante.
- [ ] Job de ingestão com execução idempotente, lock, timeout, retries,
  backoff, tamanho máximo, limites de downloads e orçamento de chamadas.
  Não prometer atualização em tempo real de documentos mensais.
- [ ] Separar staging/validação/ativação; preservar fonte original e
  hashes, trilha append-only das contestações e revisões. Falhas não
  apagam evidência nem reativam associação por replay.
- [ ] Expandir adaptadores por layout com PDF oficial e fontes
  independentes; revisão humana de cada perfil e competência antes de
  expor vínculos; conflitos, classes duplicadas e campos contraditórios
  devem bloquear associação automática.
- [ ] Completar recortes de dividendos e eventos só onde houver evidência.
  HCTR não tem série gerencial validada; RECR previsão não comprova
  distribuição; IRIM/MCCI/RECR conciliações candidatas, não aprovações.
  Não usar OCR/semelhança de nome como confirmação; teste de texto ilegível.
- [ ] Atuar sobre alertas de ingestão e documentos não lidos; fila de
  revalidação/triagem e runbook para origem indisponível, dados atrasados,
  conflito de versão, erro de parsing ou mudança de esquema.

**Aceite:** o usuário consegue saber exatamente a competência, a fonte,
o que falta e a data da última atualização bem-sucedida. Resultado ou
posição contestados não podem ser apresentados como vigentes.

## 4. P1 — disponibilidade e observabilidade

- [ ] Distinguir liveness (processo vivo), readiness (API/DB/schema
  utilizáveis), qualidade de fonte (cobertura/freshness). HTTP503 deve
  bloquear readiness sem vazar exceções; qualidade parcial pode coexistir
  com HTTP200 quando dados incompletos são explicitados.
- [ ] Healthcheck de cada processo, logs estruturados/tipo de falha/
  correlation ID, métricas técnicas (latência, erros 4xx/5xx, conexões,
  consultas, CPU/memória/disco) e métricas de dados (atraso, carga,
  divergências, filas, PDFs não lidos).
- [ ] Definir SLO de disponibilidade, p95 e erro com Vitor a partir do
  orçamento e tráfego esperado; alarmes acionáveis, deduplicação,
  manutenção e runbook de incidente. Nenhuma métrica sintética vendida
  como disponibilidade real.
- [ ] Logging sem conteúdo sensível, retenção e rotação. Controle de
  saúde/saturação sem expor tabela interna, caminhos, stacktraces ou segredos.
- [ ] Ensaiar falhas locais: indisponibilidade do banco, fonte lenta,
  conteúdo incoerente, restart durante carga, falta de espaço, falha
  de backup e retorno ao estado recuperado.

**Aceite:** identificar falha e distinguir API saudável com dados parciais
de falha técnica; monitoramento aponta ação e nunca fabrica verde.

## 5. P1 — desempenho e capacidade

- [ ] Baseline com os 22 arquivos oficiais, tráfego concorrente local
  (catálogo, fichas, radar, resultados, comparação, RURA): p50/p95/p99,
  throughput, erros, CPU/memória, conexões, disco e tempos de carga.
  Documentar tamanho da amostra e configuração. Não testar agressivamente
  produção ou sites de terceiros.
- [ ] Identificar queries redundantes/N+1 e paginação em memória, EXPLAIN
  com dados representativos, índices somente com evidência e migrations
  reversíveis/seguras. Medir antes/depois e comparar resultado exato.
- [ ] Política de cache por competência/versão e invalidação de
  retificação; nunca servir fonte contestada como vigente. Limitar
  concorrência/número de consultas e tamanho de resposta.
- [ ] Medir geração/restore de backups, espaço ocupado por ZIPs V36,
  ingestão incremental e pressão sobre o banco. Definir limites e
  alarmes com margem; externalizar configuração e escolher capacidade
  antes de contratar recursos.
- [ ] Medir navegação no celular/desktop, tempo até conteúdo, tamanho de
  página, carga de JS, SSR/cache e interação. Não simplificar retirando
  a proveniência ou mascarando lacuna.

**Aceite:** metas de capacidade explícitas, acordadas depois da medição;
zero falha na carga nominal e degradação honesta sob saturação.
Registrar limites (não confundir teste local com SLA de produção).

## 6. P1/P2 — experiência pública, confiança e adoção

- [ ] Catálogo e busca rápida de tickers, identidade canônica, URLs
  compartilháveis, fichas que respondem rapidamente: onde está exposto,
  quando foi atualizado, o que não se sabe e fonte original. Histórico
  e comparação por recortes compatíveis. Layout mobile acessível.
- [ ] Estados explícitos de carregamento, lacuna, erro, fonte contestada
  e dados defasados em todas rotas. Não preencher com valores fictícios.
  Testes com API real e sintética, teclado, contraste, leitores de tela,
  responsividade e falhas de rede.
- [ ] Explicação de metodologia e limites: exposição do fundo ≠ lastro
  ≠ calote/perda; provento previsto ≠ pago; resultado ≠ caixa; cobertura
  documental não é recomendação. Dicionário e links citáveis.
- [ ] Melhorar conteúdo compartilhável, metadados e SEO para fichas
  públicas com informações oficiais; sem páginas duplicadas/spam.
  Feedback voluntário sem cadastro, analytics mínimos/privacidade.
- [ ] Medir uso real e retenção, referências abertas, erros de busca e
  feedback. Objetivo inicial de produto: usuários recorrentes, não
  quantidade de features. Só ampliar novos fundos/módulos após rigor
  e capacidade comprovados.
- [ ] README/arquitetura/ADRs, documentação do modo local, dados de
  exemplo claramente sintéticos, demo e relato técnico para portfólio.
  Nunca incluir detalhes sensíveis de operação.

**Aceite:** alguém que não conhece o projeto entende as nove fichas,
reproduz a metodologia e consegue usar/comparar sem suporte manual;
privacidade e acessibilidade testadas, valor medido sem inventar usuários.

## 7. P0 — checklist de promoção e operação real

- [ ] Código revisado e CI do SHA final aprovado, dependências verificadas.
- [ ] Homologação representativa com dados oficiais, carga/replay, restauração
  isolada e entradas negativas confirmadas; relatório e responsáveis claros.
- [ ] Acesso/segredos, capacidade, alertas, cópia de backup independente e
  procedimento de recuperação aprovados. Definir quem atende incidente.
- [ ] Aprovação explícita de Vitor para orçamento, ambiente e publicação
  em produção; não fazer merge que acione deploy por engano.
- [ ] Implantação controlada, verificação de saúde/conteúdo e latência, rollback
  ou correção para frente conforme plano. Só declarar produção disponível
  após confirmação real e registro de versão.
- [ ] Revisar resultados após lançamento, fontes defasadas, erros e
  utilização. Todo novo dado ou mudança passa pelos mesmos gates.

## Ordem inicial

1. Recuperação, smoke e portão de release.
2. Privilégios e segurança da superfície pública.
3. Readiness e rastreabilidade da atualidade/qualidade.
4. Capacidade e regressões concorrentes; somente otimizações demonstradas.
5. Automação de dados, experiência e adoção; homologação final.

As frentes técnicas independentes podem avançar em paralelo em branches
isoladas. A integração depende de testes, verificação do SHA e revisão;
um plano/changelog nunca substitui a evidência. Este arquivo será atualizado
por item comprovado, sem assinalar implantação ou acesso ainda inexistentes.

## Progresso — primeira entrega

- [x] Ferramenta local de backup e ensaio de recuperação, com manifesto
  SHA-256, verificação de dados e criação de destino novo sem sobrescrever.
  [Procedimento e limites](ensaio-backup-recuperacao.md). 3/3 testes (inclui
  PostgreSQL real), restore V36 com 35 migrações validadas; não certifica
  cópia externa, autenticação, ACLs, capacidade real nem RPO/RTO.
- [ ] Homologar recuperação com volume realista, papéis separados e cópia
  independente aprovada; estabelecer RPO/RTO. O portão de produção segue aberto.
- [x] Perfil público opt-in com guardas de privilégio do PostgreSQL e
  separação de runners/migração; falha fechada se configuração for
  incompatível. [Perfil e teste local](perfil-publico-leitura.md). Validação
  HTTP via credencial de leitura e rejeição de configurações inseguras.
- [ ] Homologar papel dedicado, credenciais separadas, permissões mínimas
  específicas e processo de migração; nenhuma credencial de produção foi
  criada ou trocada.
- [x] Sondas separadas para liveness, prontidão técnica e qualidade das
  fontes, incluindo sonda do frontend. [Contrato](operacao-prontidao.md).
  Schema antigo/DB indisponível retorna 503 sem detalhes de erro;
  falta de dados pode manter API disponível e qualidade em atenção.
- [x] Prova conjunta: perfil público de leitura em PostgreSQL com carga
  oficial 2016–2026 dos nove FIIs, CRI/CRA, smoke do frontend e respostas
  de prontidão e liveness após desligamento do banco **descartável**.
- [x] Benchmark HTTP loopback com 1, 4 e 8 clientes. Redução estrutural das
  consultas do comparador completo, 27→11; [dados e ressalvas](capacidade-fiis-papel.md).
  288 GETs por rodada, zero falhas. Nova repetição no perfil leitor:
  p95 global 23,62/36,44/63,96 ms, throughput 73/207/226 GET/s;
  comparador de nove fundos p95 15,4/35,41/44,57 ms. A amostragem pequena
  e o ambiente local não certificam tráfego ou SLA de produção.
- [x] Proposta de portão de release: opt-in para automático, SHA da ponta
  atual da main, CI oficial correspondente e mais recente; testes offline.
  [Política proposta](portao-release-producao.md). **Não entrou em vigor**;
  depende de aprovação, lint/CI e integração autorizada.
- [ ] Fazer instrumentação e alarmes acionáveis (latência, erros, pool,
  filas, backup, atualidade), definir limites de conexão/consulta
  em perfil público e medir degradação sob carga e falha.
- [ ] Decidir e homologar política de publicação com aprovação humana,
  observabilidade, recuperação e separação de privilégios reais; nenhuma
  mudança de produção autorizada nesta etapa.

## Progresso — segunda entrega

- [x] Cabeçalhos defensivos iniciais do navegador em todas as rotas Next.js:
  bloquear framing, objetos e recursos de câmera/microfone/localização;
  política de referência e proteção contra MIME sniffing.
  [Validação e limites](cabecalhos-seguranca-frontend.md). CSP de scripts
  completa e HSTS no proxy TLS ainda pendentes.
- [x] [Limites locais configuráveis](limites-perfil-publico.md) no perfil
  público: capacidade de leituras simultâneas por processo, recusa sem fila,
  timeout de aquisição de conexão/statement, liberação em exceção e
  sondas isentas. Não é limitação por IP, nem protege a borda.
- [x] [Métricas agregadas](metricas-operacionais.md) por família/status,
  distinguindo 503 de sobrecarga de outros erros, com JMX exclusivamente
  local e opt-in. Sem cardinalidade de visitantes ou exposição HTTP.
  Armazenamento e alertas persistentes, histogramas e SLOs ainda pendentes.
- [x] [Triagem dos manifestos de coleta FII](monitor-manifestos-fii.md):
  exportação somente-leitura, última tentativa vs última aplicação com
  informe por ticker/competência, idade e conflitos históricos.
  Não equivale a monitor contínuo, não altera fonte, nem declara vigência
  ou cobertura integral. Runner global, retenção e alertas por origem
  continuam pendentes.
- [ ] Homologar configurações de carga/timeout e capacidade real do
  ambiente; medir p95/p99 e saturação em janela representativa, preservar
  disponibilidade de sondas, definir política de limitação na borda.
- [ ] Criar agregação persistente privada e alertas, com objetivos
  operacionais aprovados; validar backup externo e intervalo de
  atualização de dados antes de habilitar rotina real.

**Prova integrada da segunda entrega:** PostgreSQL descartável com os 22 ZIPs
históricos, CRI/CRA e processo público com papel leitor + perfil de
métricas. 288/288 GETs válidos em 1, 4 e 8 clientes (p95 global 28,92,
40,29 e 66,97 ms). No ensaio curto com 12 clientes e teto de oito leituras
por processo, 36/48 GETs atendidos e 12 recusas HTTP 503, sem falha de
contrato adicional; a navegação/smoke voltou a funcionar logo após.
A saturação foi reproduzida de propósito em laboratório, não representa
tráfego de produção. Prontidão 503 e liveness 200 após parada intencional
do banco descartável. Exportação real de manifestos KNCR11 e PCIP11,
trimestre de setembro/2026, submetida à triagem sem pendência nesse
recorte. Endpoint JMX não disponível via HTTP (404). Testes de cabeçalho,
Node, Python e backend são registrados nesta rodada; nenhum critério de
implantação foi promovido automaticamente.

## Progresso — terceira entrega

- [x] [Planejamento offline dos arquivos CVM](planejamento-atualizacao-fii.md):
  conserva ano anterior e anos históricos no escopo, separa mudança do
  catálogo, digest dos bytes, competência e tentativa de importação.
  Teste 01/01/2027 à meia-noite em São Paulo: ausência dos dois arquivos
  do ano recém-iniciado não vira uma falha de cobertura em massa; 2026
  continua elegível e mudanças históricas entram na revisão anual. Alteração
  de metadado sem reconferência dos bytes bloqueia a fila, sem aprovar
  retificação. A ferramenta não baixa nem executa importações.
- [x] [Executor e monitor independente de ciclos](runner-ciclos-coleta.md):
  lock exclusivo local, timeout e interrupção de grupo POSIX, registro
  atômico privado de início/fim, preservação do último sucesso do processo.
  Processo ausente, crash, saturação de prazo e erro são estados diferentes.
  11 testes com subprocessos reais de laboratório, sem banco/serviço
  externo. Não é scheduler, não garante encerrar tarefas delegadas a
  containers/daemons e código zero não certifica aplicação de dados.
- [x] [Histórico privado de métricas](monitoramento-metricas-locais.md):
  SQLite local, retenção, deltas de contadores, reinício/lacunas/erros,
  limiares explícitos e códigos de saída diagnósticos. 11 testes e
  serialização do MBean em Tomcat real; conexão entre JVMs via Attach
  não pôde ser validada neste ambiente. Não habilitar JMX remoto para
  contornar isso. Sem cron, envio de alertas ou metas de SLA adotadas.
- [x] [Inventário de dependências](supply-chain-producao.md): coerência
  dos manifestos Node, origem/versão/hash declarados no lockfile,
  inventário Maven, referências de ações/imagens e inspeção de JAR.
  Testados 150 registros npm, 13 dependências Maven diretas e 46 arquivos
  JAR reais em montagem de ensaio, além de casos adversos. Novo passo CI
  gera inventário de build; validar JAR real na CI. Não equivale a SBOM
  completo, scanner de CVEs, fixação de digests ou atestação de proveniência.
- [x] [Descoberta pública opt-in](descoberta-publica.md): sitemap somente
  com URLs canônicas verificadas e robots configurável. Rodado Next.js local
  com configuração desabilitada (0 URLs) e habilitada no domínio fictício
  (14 URLs inicialmente; 15 após incluir a página de atualização); quatro testes de contrato. Não foi alterada a visibilidade
  real nem submetido sitemap. Robots não é controle de acesso.
- [ ] Homologar a cadeia completa da atualização: descoberta, download
  controlado, registro de bytes conferidos, execução autorizada,
  triagem de manifestos, retenção, alarmes independentes, supervisão e
  recuperação após falhas. Nenhum processo automático ou produção ativado.
- [ ] Avaliar digests e SHAs oficiais, SBOM completo, scanner de dependências
  e imagens, verificação de segredos e política de exceções observáveis.
- [ ] Definir janela, objetivos de serviço e alertas, políticas de
  rastreamento e privacidade, retenção/backup independentes, homologação
  com recursos representativos e promoção autorizada.
- [x] [Atualização pública das fontes](atualizacao-fontes.md): página
  dedicada a competência, coleta registrada, lacunas, contestação e
  evidência não medida, sem adicionar consulta aos demais caminhos.
  O contrato rejeita resposta incompatível; amostra real com os nove FIIs
  aceita. Navegador local desktop/celular, estado vazio, erro HTTP e
  JSON inválido testados, sem violações encontradas pelo axe nas telas
  avaliadas. Não equivale a monitoramento em tempo real de toda a CVM.

## Progresso — quarta entrega

- [x] [Aquisição controlada dos ZIPs CVM](aquisicao-zip-fii.md):
  staging novo, limite de anos/bytes/tempo/retentativas, origem HTTPS fixa
  sem redirect, validação estrutural e CRC sem extrair. A confirmação de
  bytes integra o planejador sem afirmar competência ou ativar dados.
  Transporte injetado e 22 ZIPs oficiais congelados de 2016–2026 testados:
  cerca de 26 MB comprimidos e 192 MB expandidos; o ensaio fixture não
  registra prova de download externo. Coleta HTTPS ao vivo, agendamento
  e operação fim a fim em ambiente-alvo ainda pendentes.
- [x] [Equivalência funcional após backup/restore](ensaio-backup-recuperacao.md):
  base descartável com os nove FIIs e resultados trimestrais oficiais
  2016–26; banco novo com fingerprint de dados igual e validação Flyway
  das 35 migrations. Perfil público pronto nos dois bancos; 167 consultas
  distintas com hash de JSON e status iguais (corpo dos erros esperados
  não comparado). Backup ~884 kB, 0,6 s; restauração 0,8 s no laboratório,
  sem inferir RTO de produção. Cópia independente, criptografia,
  recuperação temporal, reconstituição de ACL e troca real continuam
  portões específicos.
- [x] [Fixação das Actions](supply-chain-producao.md): 11 referências
  flutuantes da CI substituídas pelos commits das mesmas versões
  oficiais confirmadas; 14/14 referências inventariadas fixas.
  Gate local/CI detecta referência mutável no escopo dos dois workflows.
  Inventário real JAR passou na CI anterior. Verificação de imagens,
  dependências transitivas, vulnerabilidades, SBOM e proveniência
  completa ainda necessárias.
- [x] [Triagem de incidentes](triagem-incidentes.md): matriz de sinais
  e evidências mínimas; separa disponibilidade, qualidade documental,
  falha do coletor, saturação e recuperação. Não define SLA, responsável,
  notificação nem intervenção de produção.
- [x] Correção da primeira ocorrência de termos técnicos na página de
  catálogo: a CI anterior detectou quatro falhas de legibilidade.
  O teste completo foi repetido sem flexibilizar nenhuma regra; página
  de atualização adicionada às suítes gerais de leitura, teclado e axe
  com amostra válida. Build e 511 testes frontend aprovados no integrado.
- [x] [Inventário de evidências locais](operacao-prontidao.md):
  contagens agregadas de emissões/classes CRI/CRA por último recorte,
  versões de eventos com evidências conflitantes ou sem identidade
  confirmada e PDFs de alertas sem leitura/verificação. O contrato
  preserva cobertura externa e falhas anteriores ao registro como
  não medidas. Zero evidências locais não prova zero eventos ou risco.
  Oito testes com PostgreSQL descartável, amostra oficial, papel leitor
  e cenários de contestação/ausência; falta validar carga histórica
  e limites no ambiente-alvo.
- [x] [Reprodução dos testes documentais](qa-documentos-oficiais.md):
  14 dos 21 antes abortados reexecutados com sucesso, incluindo
  FIAGRO de outubro, FII histórico 2021 e CDA, relatórios e demonstração
  financeira oficiais de RURA11. Correções na busca do par histórico e
  no diretório de evidências de testes; não alteram cálculos. Sete
  pendências explícitas (quatro por acervo incompleto, três testes
  opt-in de coleta ao vivo), não consideradas aprovadas.
- [x] Extensão opcional do painel de fontes: inventário local validado
  e exibido sem perder compatibilidade com payload antigo. Dados extras
  inválidos são omitidos com aviso, sem substituir contagens por zero.
  Parser verificou JSON real com nove fundos; browser desktop/mobile,
  teclado, axe, leitura e cenários legado/vazio/misto/inválido/503
  exercitados. A cobertura de eventos e dividendos continua não medida.

## Progresso — quinta entrega

- [x] Integração da revisão paralela: revogação de histórico quando a CDA
  vigente não pode ser publicada, independentemente da disponibilidade do
  relatório gerencial; links de fontes CVM validados por HTTPS; ensaio de
  restauração em banco separado e upgrade V20→V36 com dados sintéticos.
  Os arquivos integrados correspondem aos dos PRs #5, #6 e #8, cujo CI
  passou antes da integração. README distingue demonstração e candidata.
  A CI do novo SHA integrado é necessária; o Maven não resolveu as
  dependências nesta sessão local. O ensaio sintético não certifica AWS.
- [x] [Regressão de foco nas tabelas](qa-foco-tabelas.md): corrigidas 24
  ocorrências em quatro rotas com coluna fixa (issue #9). Navegação com
  teclado, ambas as direções de rolagem, telas de 375, 390 e 1366 px e
  alternativa Z exercitadas em Chromium com dados de amostra; quatro
  novos testes unitários. Próximo gate: CI completa do SHA e fumaça na
  versão efetivamente publicada. Não equivale a auditoria WCAG completa.
- [ ] Após homologação e publicação autorizada, executar o piloto de
  cinco usuários ([issue #7](https://github.com/araujovito/de-olho-no-fundo/issues/7))
  com três tarefas neutras e dados realmente disponíveis no produto.
  Registrar apenas resultados agregados e corrigir as maiores fricções.
  Não afirmar adoção antes da coleta, nem convidar para uma versão não publicada.
