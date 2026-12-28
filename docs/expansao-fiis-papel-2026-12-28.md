# Expansão para FIIs de papel: rodada de 28/12/2026

## Decisão de produto

Nesta rodada, priorizar a **Fase 8**, sem adicionar outros módulos: passar do RURA11 para fundos acessíveis a investidores em geral. A cobertura deve crescer com a base real de cotistas e a qualidade documental, não com o número de páginas. Não é recomendação de investimento. Não há publicação nem cobrança autorizada nesta rodada.

### Seleção reproduzível

Fonte: [CVM, informe mensal de FII 2026](https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_2026.zip), competência novembro/2026, ZIP de 26/12/2026, SHA-256 `560adc15b4ac316057b70ec9200816fb4ffcc244004582e5ad9707fafd81c91d`. Dados públicos, licença ODbL conforme o catálogo da CVM. O ZIP não entra no Git.

Critério: bolsa informada, **público-alvo investidores em geral**, CRI/CRA direto informado ≥ 50% do **ativo** (mesma base da investigação anterior), ordem por patrimônio líquido. É uma triagem por composição, não a classificação oficial ANBIMA nem prova de negociação atual. O processamento une `geral`, `complemento` e `ativo_passivo` por CNPJ, competência e versão. Usa a última versão presente na união: se incompleta, não recua silenciosamente. Um ISIN não é um ticker. Não inferir código de negociação pelo prefixo; conferir cadastro B3/Fundos.NET e sucessões por CNPJ.

```sh
python3 scripts/catalogo_fiis_papel.py /caminho/inf_mensal_fii_2026.zip --mes 2026-11 --limite 12
python3 -m unittest discover -s scripts -p 'test_catalogo_fiis_papel.py'
```

A rodada real encontrou 1.418 CNPJs com observação, 81 candidatos. Excluídos: 704 sem bolsa marcada; 345 fora do público geral; 250 abaixo do limite de CRI; 35 sem CRI informado; 3 com ativo/PL zero (Inter Teva Índice de Papel, Suno FOF, Kinea Premium Properties). As três últimas linhas são pendências de qualidade, não casos de risco. Nenhuma versão incompleta/duplicada ou dupla coluna CRI/CRI_CRA simultaneamente positiva na rodada. Valores não informados não são zero. Se o denominador ou a classe estiver incompleto, mostrar a lacuna.

| Ordem da triagem | Fundo | CNPJ (chave) | PL R$ bi | Cotistas (informados) | CRI/ativo | CRI/PL |
|---:|---|---|---:|---:|---:|---:|
| 1 | KNCR11 | 16.706.958/0001-32 | 12,686 | 603.529 | 76,24% | 77,30% |
| 2 | MXRF11 | 97.521.225/0001-25 | 5,272 | 1.636.540 | 67,78% | 70,16% |
| 3 | PCIP11 | 28.729.197/0001-13 | 4,775 | 109.814 | 84,79% | 85,73% |
| 4 | IRIM11 | 41.076.564/0001-95 | 2,906 | 190.446 | 74,34% | 76,58% |
| 5 | KNUQ11 | 42.754.362/0001-18 | 2,572 | 55.370 | 86,58% | 87,97% |
| 6 | RECR11 | 28.152.272/0001-26 | 2,358 | 171.312 | 91,72% | 102,22% |
| 7 | HCTR11 | 30.248.180/0001-96 | 2,266 | 113.336 | 89,07% | 89,08% |
| 8 | KNSC11 | 35.864.448/0001-38 | 2,160 | 274.728 | 86,97% | 87,84% |

Códigos conferidos nos informes FNET para KNCR11 ([1410966](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1410966)), MXRF11 ([1413891](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1413891)), PCIP11 ([1412034](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1412034)), KNUQ11 ([1410953](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1410953)), RECR11 ([1410670](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1410670)) e KNSC11 ([1410951](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1410951)). IRIM/HCTR conferência de código pendente antes de importação (nome/ISIN da CVM e listagens secundárias concordam). Não contar a soma dos cotistas como pessoas únicas ou clientes convertidos.

KNIP11 e KNHY11 **fora desta primeira expansão**, público qualificado. KNIP11 confirmado no [informe 1410967](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1410967). Não trazer FI-Infra, FIDC ou FoF sem exposição direta suficiente apenas porque um agregador chama de papel.

### Prioridades por alcance e complexidade

- **KNCR11 primeiro:** maior PL do recorte, motor `ConciliacaoPorCodigo` e três competências de pesquisa existentes ([fiis-de-papel.md](fiis-de-papel.md)). Não reutilizar resultado de setembro como posição atual de novembro; comparar mensalmente apenas dados equivalentes.
- **MXRF11 prioridade de produto:** 1,64 milhão de cotistas. Outro layout, exposição em CRI, cotas de FII, imóveis e sociedades. O informe 1413891 classifica como tijolo/logística, mas informa R$ 3.698.655.766,90 em CRI; rotular a divergência, não corrigir sem evidência. Separar composição direta e indireta, não aplicar o denominador do RURA11 indiscriminadamente.
- **KNSC11 segundo na validação do motor:** audiência de 274.728 cotistas e oportunidade de testar o motor Kinea fora da amostra, sem presumir que layout é idêntico.
- **PCIP11 na próxima leva:** PL de R$ 4,775 bi. O relatório [1418941](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1418941) anuncia consolidação das carteiras VCJR11, RBRR11 e RPRI11, mais de 220 CRIs. O ZIP ainda usa BRCVBICTF001; o formulário [1390374](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1390374) indica PCIP11 e BRPCIPCTF003. Guardar aliases com vigência e CNPJ; não somar os fundos predecessores ao patrimônio consolidado nem comparar variação de posição como compra/fluxo.
- Depois, IRIM11, KNUQ11, RECR11, HCTR11 conforme fonte e demanda. RECR11 ilustra por que CRI/PL pode ultrapassar 100% (PL desconta passivos; usar ativo para o corte). Não converter risco de inadimplência em perda financeira sem documento e valor claros.

## Roteiro de implementação por dependência

1. **Catálogo e identidade:** triagem local concluída nesta branch, testes sintéticos sem rede. Confirmar CNPJ/ticker/ISIN vigente e alias; não publicar lista quando o cadastro não puder ser confirmado.
2. **Importador por fundo:** a leitura de `InformeFiiCvm` agora recebe CNPJ explícito e mantém a interface histórica do RURA11. Os lotes carregam a identidade, e a gravação histórica recusa outro fundo antes de acessar o banco. A persistência e as novas rotas multi-fundo ainda precisam ser implementadas e validadas.
3. **Carteira KNCR11:** arquivos trimestrais CVM de mar/jun/set e relatórios gerenciais da mesma competência. Usar código de instrumento, origem de cada lote e classificação das diferenças. Capturar novembro como relatório separado, não comparar com trimestre como se fossem a mesma data. QA: cobertura em valor, lotes sem par e regras fora da amostra explícitas.
4. **Catálogo de fundos no site:** navegação público-geral por ticker, ficha inicial com datas e fonte, sem placeholder que pareça dado real, manter URLs e RURA11 funcionando. Só exibir dossiê/alerta de um fundo depois de existirem evidências de sua própria carteira.
5. **MXRF11 e KNSC11:** extratores e testes por layout; amostra real, publicar somente depois de reconciliar e revisar. O filtro por público geral não garante adequação de investimento.
6. **Adoção:** página pesquisável e compartilhável por ticker, uma pergunta por fundo que o relatório sozinho não resolve, convite para feedback voluntário e métrica de visitas recorrentes sem dados desnecessários. Nada de cadastro obrigatório no piloto nem de promessa de recomendação/score de calote.

A meta técnica não é copiar visualmente o RURA11 em escala. É garantir que os dados, fontes e alertas de um fundo não sejam atribuídos a outro, que a última competência seja clara e que ausência de evidência seja exibida. Primeiro marco: KNCR11 com carteira verificável em ambiente de teste; preparar MXRF11/KNSC11 conforme qualidade da fonte e capacidade real. Sem deploy automático ou mudanças em infraestrutura.

## Checklist de aceite (sem calendário)

- [x] Catálogo reproduzível: filtros público geral, CRI/ativo, PL e origem.
- [x] Leitura dos informes mensal e trimestral por CNPJ sem misturar RURA11, validada com amostras reais e testes de isolamento.
- [x] Persistência por fundo, versão e competência, com idempotência e validação de identidade.
- [x] Conciliar títulos KNCR11 por código e registrar divergências, tranches e lacunas (três trimestres, motor em teste).
- [x] Catálogo navegável, ficha individual e regressão RURA11 (API e interface verificadas localmente).
- [ ] Dossiê de devedores, alertas e qualidade de distribuição por fundo, com proveniência.
- [x] KNSC11 fora da amostra (PDF e CVM de 30/09/2026, 77,71% do valor CRI/CRA ligado por código).
- [x] Auditoria de chave MXRF11 com três fontes da mesma competência (46 de 98 lotes, 58,90% do valor).
- [ ] Generalizar extrator/associação MXRF11 e preservar chaves ambíguas na persistência.
- [ ] PCIP11 com aliases e sucessões antes de comparar carteiras.
- [x] Revisão independente, testes, documentação e experiência móvel dos pilotos (a validar novamente a cada expansão).
- [ ] Preparar piloto com fichas compartilháveis e métricas de uso, sem publicação automática.

Um fundo verificável é preferível a múltiplas fichas incompletas. A conclusão depende da validação das fontes, não de uma data.

### Evidência da leitura por CNPJ

ZIP trimestral FII 2026, [CVM](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip), SHA-256 `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe`. A data mais recente de posições dos três pilotos nesses arquivos é 30/09/2026.

| Fundo | Lotes CRI/CRA no trimestre | Código reconhecido no campo Emissor | Valor de todos os lotes CRI/CRA |
|---|---:|---:|---:|
| KNCR11 | 153 | 153 | R$ 8.869.439.363,7288 |
| KNSC11 | 149 | 149 | R$ 2.021.670.501,09 |
| MXRF11 | 98 | 0 | R$ 3.892.924.050,08 |

Reconhecer um código não é conciliá-lo com o relatório. MXRF11: CNPJ de emissora, emissão e série estão presentes, mas há pares 0/0 e campos código/ativo vazios. Para o MXRF, construir associação documental por emissora + emissão + série e mapear ambiguidades, sem tratar 0 como identificador confirmado e sem inventar código. Não misturar competência novembro com trimestre setembro.

A leitura preserva o número lógico de registro do CSV completo, inclusive quando o fundo está intercalado com outras classes; extrai código apenas quando há um padrão único no campo original e tipo CRI/CRA. A série RURA11 permanece protegida e o hash de conteúdo legado não muda com o novo campo de proveniência. Testes Java: 796 enumerados, 777 passaram, 19 opcionais pulados, nenhum erro; os sete novos (incluindo os ZIPs oficiais dos três fundos) passaram. Testes de integração PostgreSQL não executados (Docker indisponível); sem migração, API nova ou importação em produção nesta etapa.

### O que cada ficha deverá responder

- Qual o PL e a data de referência? Qual o número de cotistas informado e a origem?
- Em quais títulos e devedores o fundo está exposto? Qual parte ainda não pode ser identificada?
- O que mudou entre informações de mesma competência ou entre dois meses? Qual a diferença entre variação de valor e fluxo efetivo?
- Quais eventos documentados exigem atenção (atraso, waiver, reestruturação, recuperação, outros)? Separar evento, montante da posição, parcela vencida e perda.
- Quanto gerou e quanto distribuiu? Distinguir resultado contábil, caixa e proventos. Sem prova, exibir não disponível.
- Qual o grau de cobertura da coleta? Sem alerta novo não significa sem problemas.

### Como o produto atrai usuários

Cada fundo precisa ter URL estável, busca por ticker e resumo de trinta segundos em linguagem simples, com links de documentos oficiais; a página de detalhe preserva o rigor. Uma pessoa pode chegar procurando um título, um devedor ou um evento de crédito e comparar com outros fundos sem se cadastrar. Após validação e eventual autorização para publicar, medir visitas às fichas, recorrência semanal, cliques nas fontes e feedback voluntário. Meta inicial de produto: dez usuários recorrentes por semana, não dez fundos incompletos. Não presumir que a soma de cotistas do mercado se converte em clientes.


### Persistência validada em PostgreSQL

A migração V21 adiciona código reconhecido e número lógico de registro CSV às posições trimestrais; dados anteriores continuam com proveniência ausente, sem inventar valores nem alterar o hash legado. Um gravador compartilhado mantém a lógica de versões, condicionado à validação de identidade e à trava do fundo. O serviço de ingestão dos pilotos aceita exclusivamente KNCR11, KNSC11 e MXRF11, com seus CNPJs conferidos; RURA11 mantém serviço exclusivo.

Em PostgreSQL descartável 16.16 local, com os dois ZIPs oficiais acima, foram aplicadas as 20 migrações até V21. Cadastramos os três pilotos e a amostra histórica RURA11 separadamente, verificamos reimportação sem duplicação, proveniência por posição, rejeição de identidade incorreta e rollback de lote com versão conflitante; uma nova versão válida permaneceu gravada e não duplicou na segunda importação. Todos os ativos da amostra RURA11 permaneceram idênticos após as cargas. Testes do backend: 798 enumerados, 779 passaram, 19 opcionais pulados, zero falhas ou erros. Formatação dos quatro arquivos Java alterados conferida. Banco de teste desligado; nenhuma carga em produção.

Próxima etapa: conciliação de KNCR11 por código entre relatório gerencial e carteira CVM, com cobertura ponderada e divergências explícitas; só depois disponibilizar ficha navegável. As funções de ingestão ainda não têm API pública nem rotinas agendadas.


### Conciliação KNCR11: primeira execução completa

Três relatórios gerenciais oficiais relidos por coordenadas, com soma, ordem impressa, saldo MTM e códigos conferidos. Fonte e hashes constam em [fiis-de-papel.md](fiis-de-papel.md). 91/94/114 linhas de março/junho/setembro. A investigação manual anterior omitia Crediblue 26C3045601: o serviço atual liga 94,84% / 94,66% / 96,71% do valor CRI/CRA do informe CVM, respectivamente; não significa igualdade de posição ou de valores. Em setembro, ainda há 12 linhas divergentes, 14 sem lote e duas linhas de CRI agrupadas (R$ 89,0 mi) que não identificam os códigos individuais. Nenhuma atribuição especulativa.

A validação de arquitetura detectou dependência indevida da leitura no motor; o formato do código foi movido para tipo comum, sem duplicar regra ou quebrar a API histórica. Testes: 803 enumerados, 784 passaram, 19 opcionais pulados, zero falhas/erros; inclui PDF oficial e Postgres real. Formatação aprovada. Próximo: persistir esta conciliação com identidade de documento/versão/competência e preparar ficha navegável do KNCR11, testar perfil fora da amostra KNSC11. Nenhuma API/rotina pública ou produção foi alterada.


### Integração em paralelo: catálogo, ficha e dados reais

Subfrentes independentes: API de leitura e testes PostgreSQL, validação KNSC11 em PDF/CVM fora da amostra, armazenamento versionado da conciliação KNCR11. Integração de todas as mudanças em feat/catalogo-fiis-papel e nova interface SSR:
- /fundos-papel e /fundos-papel/{ticker}; busca por ticker/nome/CNPJ (pilotos), link da ficha RURA11 e menu.
- API GET /api/fundos/papel e /api/fundos/papel/{ticker}: somente classes permitidas, versões vigentes, datas independentes e origem. Fonte ausente permanece lacuna, não zero.
- V22: resultado da conciliação KNCR11 interno, histórico, FKs de identidade/hash e barreira de publicação. Não disponibilizar devedores ou conciliação sem revisão.
- KNSC11 30/09/2026: 149 lotes CRI/CRA; 104 ligados, R$ 1.570.957.856,33 de R$ 2.021.670.501,09 (77,7059%); 75 linhas individuais, 9 agrupadas R$ 271,2 mi, 45 lotes sem ligação individual, 2 tranches divergentes. [Evidência](fiis-de-papel-knsc11.md). A planilha de fundamentos atual do gestor é novembro, não serve para preencher lacunas setembro.

Validação local integrada: PostgreSQL 16.16 descartável, aplicado V22, 808 testes backend enumerados: 789 passaram, 19 opcionais pulados, zero falhas/erros; mais 5/5 testes MockMvc+PostgreSQL de catálogo. Frontend 306/306, build Next aprovado. Spring + Next via HTTP com ZIPs oficiais reais dos três pilotos, KNCR 159 posições totais (153 com código), KNSC 150 (149), MXRF 135 (0 códigos reconhecidos); ordem, versão, fontes, busca, ficha, ausência de código e 404 KNIP verificados em Chromium 1366/390px. Axe sem violações nas três rotas em ambas as telas. Esses totais de posições incluem instrumentos não CRI. As duas bases possuem competências distintas (mensal novembro/trimestral setembro). Nenhuma execução em produção, banco de teste encerrado.

Próximas tarefas: criar importador operacional opt-in dos informes e coletor de PDFs por identidade, competência e versão; revisar e disponibilizar resultado conciliação KNCR11 validado via gate interno, generalizar KNSC11 com critérios próprios. Separar agrupamentos por planilha oficial da mesma data, MXRF por emissora/emissão/série, dossiê/alertas de crédito e qualidade dos proventos; só ampliar após cobertura e validação.


### Operação explícita e terceira validação (sem produção)

- [x] Importador CVM opt-in por ano/ticker e dois ZIPs compartilhados. CLI real em PostgreSQL descartável com os ZIPs de 2026: 11 versões mensais/3 trimestrais novas por piloto, segunda carga 0/0. Par anual por fundo transacional; sem volta silenciosa ou alteração no RURA11. [Operação](importacao-fiis-papel.md).
- [x] Coletor de relatórios gerenciais KNCR11 opt-in por trimestre explícito; valida identidade, capa, status ativo, versão e hash. CLI Spring real utilizou listagem/documentos públicos Fundos.NET, com proxy HTTPS configurado no ambiente de teste. IDs 1157297, 1242367 e 1345792; três snapshots V22 internos, frações 94,84%, 94,66% e 96,71%; apto_publicacao=false nos três. [Operação](conciliacao-fii-papel-persistencia.md).
- [x] Pesquisa MXRF11: relatório XP FNET 1367646, informe trimestral FII e informe mensal de CRIs da CVM da mesma competência. 46 de 98 lotes ligados por chave única em todas as fontes, R$2.292.907.999,43, 58,8994% do valor; 52 não vinculados (0/0, colisões, divergências, lacunas). [Auditoria](fiis-de-papel-mxrf11.md). É experimento fixo por hashes da amostra, ainda não motor genérico nem publicação do resultado. Ligação não confirma igualdade do valor ou risco.
- [x] Busca e recortes na ficha por código, nome do ativo, emissor; ordenar por valor, filtrar CRI/CRA sem código. Totais continuam representando carteira completa, não o filtro.
- [x] Correção de CI: contagem de menu, glossário e frases do painel RURA11; alvo dos links de fontes da agenda com pelo menos 24 px. Rotas FIIs entram no axe, leitura, teclado e navegação com fixture isolada. CI remoto deve passar; validação local integral de leitura/teclado anterior e validação direcionada após a alteração do tamanho do alvo aprovadas.

Validação integrada da rodada: backend 824 enumerados (804 aprovados, 20 opcionais pulados) + 7 testes de integração explícitos aprovados; Python 22 (incluindo três fontes MXRF reais), frontend 308 testes e build aprovados; PostgreSQL real, CLI CVM e FNET e navegação/testes direcionados em desktop/celular. Banco encerrado. Nenhum deploy, merge ou ativação de coleta em produção.

Próximo: formalizar revisão/consulta interna da conciliação, criar gate seguro de publicação de cobertura e divergências; o vínculo de MXRF ainda precisa de integração e novas amostras antes de alimentar exposição por devedor. Depois dossiê/alertas e qualidade de distribuição, ampliando sem comprometer o rigor.
