# Painel de crédito do RURA11

A rota `/risco`, acessível pela página de devedores, combina duas camadas que não são somadas:

- **Exposição por devedor**: relatório aceito mais recente da API, ordenado pelo valor informado, com instrumento, setor, região, garantias e página da fonte. Emissor só quando a conciliação é da mesma competência; não equivale a devedor. A API indisponível não é substituída por valores de demonstração.
- **Casos documentados**: leitura manual das cartas de setembro e outubro de 2026 (Fundos.NET 1350030 e 1385016, p. 4), com a exposição das pp. 11 e 12 de outubro. As datas são independentes. Não é o rol completo de provisionados (a carta de setembro conta seis casos e nomeia quatro) nem monitoramento judicial. Processos exigem número e tribunal confirmados antes de inserir links. As duas linhas da operação Consentini continuam separadas. A Portal Agro mostra as duas linhas de outubro (R$ 5,9 mi na p. 11 e R$ 0,8 mi na p. 12; R$ 6,7 mi somadas, como na tabela da API) e avisa que setembro também imprimia duas (R$ 15,2 mi e R$ 5,8 mi), sem explicação na carta para a mudança dos valores.

## Próxima etapa: sinais verificáveis

Montar calendário apenas para parcelas e vencimentos comprovados por código/série e documento. A data de vencimento de um título não é a data da próxima amortização. Registrar atraso, quebra contratual, renegociação, provisão e recuperação como eventos distintos, com competência, data do fato se explícita, e página. Concentração (% do PL) mede impacto potencial no fundo, não chance de inadimplência. Separar falta de dados de situação regular; não gerar nota probabilística sem histórico com desfechos, cobertura e calibração.

## Cenários externos

Quatro cenários com nove exposições selecionadas (carta de outubro, p. 11): seca/calor, chuva excessiva no Sul, fertilizantes e energia/frete. Cada cenário tem uma figura de barras do % do PL, na mesma escala para todos e sem total, com a tabela equivalente. A ordenação interna é pelo valor da exposição, não pela perda esperada. A região da carteira não substitui coordenadas, área de cultivo ou rota. As tabelas têm posições repetidas entre cenários; não devem ser somadas. A matriz não estende a hipótese a devedores indiretos de um veículo sem a posição e a evidência próprias.

A Pink Sheet de 02/12/2026 traz valores observados de outubro e novembro de 2026 em USD (Brent na p. 1; ureia e DAP na p. 2, com a especificação impressa no documento). Não projetamos esses valores para o custo da empresa. Os dossiês mostram o diesel da UF quando há região declarada e a safra quando há cultura e UF documentadas. Não se atribui o preço médio ao devedor. Para a próxima camada, versionar séries, introduzir chuva observada e calendário de cada cultura, e testar sensibilidade a custo/receita só quando houver dados de operação, travas e repasse. A informação disponível não permite regressão de inadimplência.

**Séries importadas (07/12/2026).** ENSO (ONI, RONI e a previsão de probabilidades do CPC), oito preços da Pink Sheet, diesel S10 médio por UF (ANP) e safra por UF e cultura (Conab) passaram a ser importados com a fonte, a licença e o SHA-256 de cada arquivo, e servidos em `/api/fatores` ([fatores-externos.md](fatores-externos.md)). A página consulta essas séries pela API. O catálogo informa último período importado, fonte, licença e lacunas. O painel também agrupa as classificações já documentadas em `/api/devedores`, por competência, sem inferir impacto. O calendário de plantio da Conab ficou como lacuna (só em PDF).

## Conferência das transcrições (06/12/2026)

Antes de juntar ao `main`, os números e fatos transcritos foram conferidos contra os documentos:

- **Cartas da gestora** (Fundos.NET 1350030, set/2026, e 1385016, out/2026; p. 4 e p. 11): os fatos dos cinco cartões, os 9,3% de valor bruto e os 3,0% de provisão de outubro e as nove posições dos cenários batem com o texto. Corrigido: a Consentini "segue com a adjudicação" (não "avanço"); a Portal Agro tem linha em outubro. Observado e não usado no painel: na p. 11 de setembro, a linha Leal traz R$ 19,4 mi com 1,7% do PL, proporção que não acompanha as outras linhas da mesma tabela (Lot, R$ 41,0 mi, 2,5%); em outubro a linha é R$ 28,2 mi, 1,7%.
- **Pink Sheet** (Banco Mundial, 02/12/2026): ureia 420,0 → 414,4, DAP 803,1 → 779,8 e Brent 125,0 → 95,3 conferem. O link da p. 2 servia para os fertilizantes, não para o Brent (p. 1); corrigido.
- **CMO de outubro de 2026, foco especial** (Banco Mundial, p. 8): trata da interrupção no estreito de Ormuz e da transmissão para energia, fertilizantes e transporte, como o cenário cita.
- **Fertz**: o site da empresa declara produção e distribuição de NPK no porto de Vila do Conde, em Barcarena (PA).
- **Não conferido no conteúdo**: as páginas do INMET, do Mapa e da ANP respondem, mas o texto delas não foi lido item a item; o painel só as cita como referência das hipóteses, sem transcrever número. A licença da Pink Sheet não está registrada em [fontes.md](fontes.md); registrar antes de publicar a rota.

## Conferência com o formato da API (06/12/2026)

As amostras que o CI serve às páginas (`frontend/scripts/amostras/`) passaram a ser as respostas completas da API, sem recorte. Saem de `DevedoresDocumentosOficiaisIT`, `LookThroughIT` e `LookThroughPorDevedorIT`, que importam os documentos oficiais do Fundos.NET num PostgreSQL de teste e chamam as rotas pelos mesmos controllers e a mesma serialização da API (MockMvc); cada teste grava o corpo em `backend/target/`. Os 20 arquivos de exposição, divergências, look-through, relatórios gerenciais e carteira atual são iguais, campo a campo, ao que esses testes gravaram.

- **O que divergia.** O código das páginas já seguia o contrato da API; o problema estava nas amostras. As exposições não traziam `linhas[].origem`, o livro de divergências de set/2026 vinha sem a página de 29 linhas do relatório, o look-through por devedor vinha recortado e a lista de relatórios era montada à mão, sem out/2026. Os validadores das páginas recusavam a exposição e o look-through por devedor, e a tabela de `/risco` (como `/`, `/devedores`, `/divergencias` e `/lookthrough`, que começam a carga pela exposição) mostrava o aviso de dado indisponível sem o CI acusar.
- **`/risco` com a resposta da API.** O relatório aceito mais recente é o de out/2026 (Fundos.NET 1385016). A tabela mostra os 57 devedores do relatório, cada um com a página da fonte (p. 11 ou 12). Outubro não tem CDA: a ligação vem da conciliação de set/2026 (CDA 1348746), e o painel mostra "Sem emissor ligado na competência" em vez do emissor do trimestre anterior.
- **Testes.** `frontend/amostras.test.mjs` passa cada amostra pelos validadores e pela carga das páginas, por HTTP, e confere a fonte de cada linha da tabela de `/risco`. O `scripts/axe.mjs` agora falha se uma rota mostrar aviso de erro de consulta ou tiver menos figuras do que o esperado. Rodados em 06/12/2026: `npm test` (158 testes) e axe em todas as rotas, em 1366 e 390 px, sem violação séria ou crítica e sem rota sem dado (Firefox, com o build de produção e a API de amostras); `scripts/privacidade-lista.mjs` também passou.
- **Atualização de 09/12/2026.** `linha-do-tempo-hohl.json` passou a ser a resposta completa da API em produção
  (mesmos 13 meses e valores, agora com `periodos`, `relatorio` e `linhas`); a coluna Origem de `/devedor/hohl` saiu
  do vazio. O parágrafo abaixo vale para `comparador.json` e `serie-longa.json`.
- **Fora desta conferência.** `linha-do-tempo-hohl.json`, `comparador.json` e `serie-longa.json` continuam recortes de uma base local de 05/12/2026, com parte dos campos da API: a linha do tempo sem `periodos`, `relatorio` e `linhas` (a ficha do devedor fica sem o link da fonte de cada mês) e o comparador sem `metodo`, `foraDaComparacao`, `competenciasComparaveis`, `pares` e `linhasRelatorio`. Trocar a linha do tempo pela resposta do teste de integração muda a série (o teste importa só os relatórios de dez/2025, mar, jun, set e out/2026) e pede revisar os testes dos gráficos que usam essa amostra.
- **Sigilo.** O branch `fix/sigilo-conciliacao` não está neste branch. Ele muda quais versões de conciliação e de look-through são servidas, não a forma das respostas. Na carteira atual da amostra (CDA de set/2026), as 73 posições têm `diasConfidencialidade` 0 e `temRestricoes` é falso; as CDAs de dez/2025, mar e jun/2026 não foram conferidas quanto a sigilo.

## Ordem da próxima entrega

1. **Validar com a base restaurada e o sigilo.** O formato da API está conferido (seção anterior). Falta abrir `/risco` contra a base restaurada e o acervo autorizado, com o bloqueio de posições confidenciais (branch `fix/sigilo-conciliacao`) aplicado, antes de publicar.
2. **Ampliar a cobertura dos cenários sem inventar vínculo.** Instrumento e série por fonte explícita, região como reportada (não sede nem município inferido), diretas separadas das indiretas, e a parte da carteira que ficou sem classificação visível, com competência.
3. **Agenda de 90 dias** só com amortizações e vencimentos documentados por título e série (ver "Próxima etapa" acima), com os eventos versionados.
4. **Painel de companhia** (Fase 9 do roteiro): dívida que vence em 12 e 24 meses ao lado do caixa, dívida em moeda estrangeira quando declarada e fatos relevantes recentes.

### Caso de aceite da agenda: Nativa (CRA022008C4)

- **Não agrupar pelo nome.** A [carta de outubro, p. 11](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1385016#page=11) traz Nativa (GO, R$ 10,4 mi, 0,6% do PL, CDI+5%) e Nativa MT (R$ 18,2 mi, 1,1%, CDI+6%). A carta não imprime os códigos. A [DF de junho do RURA11, p. 23](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=23) identifica Nativa Agrícola Ltda. como devedora do CRA022008C4; a [Eco](https://ecoagro.agr.br/emissoes-integra/354) confirma esse código, a 185ª emissão e CDI+5% para a 1ª série. Isso sustenta o vínculo com a linha GO como hipótese documental, não como identificador explícito no relatório de outubro. Não atribuir o evento à posição MT.
- **O fato, a condição e a agenda são coisas diferentes.** A [ata de 29/10/2026, pp. 2–3](https://ecoagro.agr.br/public/storage/Arquivo/1793305603AGTCRA_CRA%20Nativa%20185%C2%AA%20Emiss%C3%A3o_Delibera%C3%A7%C3%A3o.pdf#page=2) registra pagamento parcial da parcela do CDCA vencida em 30/06. A repactuação e a não declaração de vencimento antecipado foram aprovadas sob condição de assinatura de memorando até 16/11. A [Eco ainda indica 30/12 como vencimento final no relatório de outubro](https://ecoagro.agr.br/public/storage/Arquivo/1794925532185%C2%AA%20Emiss%C3%A3o_S%C3%A9ries1_2_3_Nativa_Outubro_2026-Relatorio%20Mensal.pdf#page=1), mas nos documentos revisados não foi localizado memorando assinado nem calendário atualizado. Registrar 30/12 como **vencimento final reportado**, não como nova parcela confirmada. Não afirmar quitação, assinatura ou mora posterior pela ausência de atualização.
- **Aceite do teste:** a consulta por código mostra o evento no instrumento correto, mantém o vencimento histórico e deixa a agenda atual como não confirmada. Uma atualização com aditivo verificável cria nova versão e não apaga o histórico. O valor de outubro da posição do fundo não é o saldo da emissão.

### Recorte climático de dezembro: Mato Grosso

A [previsão mensal do INMET](https://portal.inmet.gov.br/noticias/dezembro-como-ser%C3%A1-o-clima-no-brasil-5) indica chuva abaixo da média principalmente no norte de MT, acima da média em outras áreas e as maiores anomalias de calor no noroeste. Lermen (R$ 47,1 mi) e Agronorte (R$ 39,2 mi) somam R$ 86,3 mi em posições associadas ao estado na carta de outubro, não em posições demonstradamente expostas à seca. Sem município, área, cultura e fase de safra compatíveis, manter **parcela afetada desconhecida**. Não confundir previsão mensal com chuva observada ou projeção sazonal.

## Piloto da agenda de 90 dias

Em `/risco#agenda-credito`, a janela usa a data de Brasília. A primeira
operação é a Nativa Agrícola (GO), CRA022008C4; a associação da linha
da carta de outubro com o título é corroborada, não trazida por chave
naquela carta. O vencimento reportado e a renegociação com nova data não
confirmada aparecem separados. Não ligar o evento a Nativa MT. Não mudar
para inadimplência só porque uma data passou; exigir documento específico.
