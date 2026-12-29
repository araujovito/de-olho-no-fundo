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
- **Fora desta conferência.** `comparador.json` e `serie-longa.json` continuam recortes de uma base local de 05/12/2026, com parte dos campos da API: o comparador sem `metodo`, `foraDaComparacao`, `competenciasComparaveis`, `pares` e `linhasRelatorio`. `linha-do-tempo-hohl.json` deixou de ser recorte em 09/12/2026: é a resposta de `/api/fundos/rura11/devedores/hohl/linha-do-tempo` em produção, com os mesmos 13 meses e valores do recorte e agora com `periodos`, `relatorio` e `linhas` (a coluna Origem de `/devedor/hohl` mostra a página e a linha de cada mês). A resposta do teste de integração não serviria, porque ele importa só os relatórios de dez/2025, mar, jun, set e out/2026 e encurtaria a série.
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

### Agrivale: parcela, vencimento e fluxo da emissão

- **Identidade e posição.** O código **CRA02200BKP**, 208ª emissão da Eco, série única, ISIN BRECOACRAC62, consta na [DF do fundo de junho, p. 23](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=23) e no [cadastro da Eco](https://ecoagro.agr.br/emissoes-integra/366). A [carta do RURA11 de novembro, p. 11](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1407698#page=11) traz Agrivale a CDI + 4,93%, R$ 9,2 mi e 0,6% do PL; ela não imprime o código nessa linha.
- **Datas contratuais.** O [termo do CRA, Anexo II, p. 71](https://ecoagro.agr.br/public/storage/Arquivo/1668690762CRA%20Agrivale%20-%20Termo%20de%20Securitiza%C3%A7%C3%A3o%286524749.12%29_compressed.pdf#page=71) prevê juros e amortização de 50% do saldo nominal em 29/12/2026. O vencimento final em 29/06/2027 prevê juros e o saldo remanescente. O primeiro aditamento não altera o Anexo II; a ata de junho trata apenas daquela parcela. Os 50% não incidem sobre R$ 9,2 mi e nenhuma dessas duas datas confirma caixa recebido.
- **Junho e julho, no nível da emissão.** A [ata de 30/06, pp. 2–3](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1239601#page=2) registra juros pagos em junho e amortização postergada, sem aceleração por esse evento. Ela separa 13/07 para a CPR-F e 14/07 para o repasse aos titulares do CRA, via evento genérico B3. O [relatório da Eco de setembro](https://ecoagro.agr.br/public/storage/Arquivo/1793383149208%C2%AA%20Emiss%C3%A3o_S%C3%A9ries1_1_Agrivale_Setembro_2026-Relatorio%20Mensal.pdf) classifica o lançamento de 14/07, de R$ 132,39763489 por título, como remuneração. A classificação mensal agregada no leiaute da CVM não substitui a data ou o comprovante individual do repasse.
- **Como conferir o principal em julho.** No [Informe Mensal de CRA de 2026](https://dados.cvm.gov.br/dataset/securit-doc-inf_mensal_cra/resource/81591e13-aa53-43d4-a83a-1480a5f06666), pacote CVM de 07/12/2026, localize CRA02200BKP em `inf_mensal_cra_classe_2026.csv`. Cruze `CNPJ_Emissora=10.753.164/0001-43`, `Codigo_Identificacao_Certificado=BRECOACRAC62`, `Data_Referencia=2026-07-01` e `Versao=1` com `inf_mensal_cra_fluxo_caixa_2026.csv`. A classe mostra amortizações zero, mas o fluxo discrimina **R$ 4.522.001,81** de amortização e **R$ 247.727,76** de juros, que somam R$ 4.769.729,57. Em junho o mesmo fluxo mostra amortização zero e juros de R$ 207.234,04. Multiplicar os lançamentos da Eco de 14/07 (R$ 132,39763489) e 29/07 (R$ 3,88035275) por 35 mil títulos reproduz o total de julho, ao arredondar aos centavos. Esse cruzamento não separa o saldo pago a cada investidor.
- **Limites.** O piloto não importa os CSVs no navegador, não estima a liquidação de dezembro a partir do valor da posição, nem afirma nova mora ou quitação integral. A data contratual é separada da data de recebimento e não identifica a reaplicação feita pelo fundo.

### Radar de crédito: três estados para não confundir

O radar abre a página `/risco` nos dois layouts. É um recorte documental, não uma varredura nova a cada visita.
A data de conferência é fixa até que alguém atualize as fontes. Se uma data passar, só muda o rótulo do prazo.
A agenda de 90 dias continua para os eventos já documentados, incluindo o vencimento final da Agrivale.

- **Lot, CRA023006BT:** a [ata da Opea de 09/12, pp. 1–2](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1406158#page=2) distingue a obrigação da CPR-F (original de 25/11), o CRA (previsto para 27/11) e as datas reprogramadas. O [fato relevante assinado em 16/12](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1414580#page=1) confirma o não pagamento do devedor até 11/12 e o repasse não realizado em 15/12. As duas etapas pertencem à mesma parcela; os prazos previstos permanecem no histórico. Os R$ 40,7 mi da carta de novembro são exposição, não valor vencido nem perda confirmada.
- **Agrivale, CRA02200BKP:** a amortização de 29/12 vem do Anexo II do termo e não substitui o vencimento final de 29/06/2027.
- **Dacalda, CRA02200AYH:** o recebimento integral foi confirmado pela gestora, não inferido da ausência da posição. A carta não deu a data exata, o montante nem a reversão individual.

O [histórico de desfechos](risco-historico-desfechos.md) do próprio radar separa data do fato, divulgação e registro no projeto.

Na mesma página, [Carteira mês a mês](risco-comparativo-mensal.md) compara um recorte de outubro e novembro.
[Qualidade do dividendo](risco-qualidade-dividendo.md) usa os doze meses da carta de novembro e separa a cobertura
contábil da composição do resultado. Essas duas seções preservam a competência de cada fonte.

### Cocari: vencimento da 5ª série e identificação histórica

- **Junho/2026, confirmação nominal:** as [DFs do RURA11, p. 23, linha 46](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=23) identificam Opea, Cocari, CRA021005L2, 17/12/2026 e R$ 1.947 mil. O [CDA de junho](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1243612) lista Opea/17/12/2026, 6.185 títulos e R$ 1.946.861,11, compatíveis com o valor arredondado das DFs.
- **Setembro/2026, associação provável:** o [CDA de setembro](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1348746) repete emissora, data e quantidade, com R$ 1.963.094,36 (0,119% do PL), sem código. O [informe anual de 2022, item 2.1](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=353870) declara R$ 6.620.234,82 investidos pelo fundo na L2; o [boletim da B3 de 20/04/2022, p. 17](https://www.b3.com.br/data/files/A2/B0/94/72/332508104532BBF7AC094EA8/Boletim%20Diario%20de%20Operacoes_2022_04_20.pdf#page=17) mostra a mesma cifra em um negócio de 6.185 títulos L2, sem identificar o comprador. O cruzamento reforça a hipótese, sem provar posse contínua.
- **Novembro/2026, exposição sem série identificada:** a [carta do RURA11, p. 12](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1407698#page=12) lista o CRA da Cocari a IPCA + 9,95%, R$ 2,0 mi e 0,1% do PL. Não informa código, ISIN ou quantidade; os números são arredondados. Essa linha não confirma posição nominal em L2, nem indica amortização ou caixa recebido.
- **Evento de dezembro:** conferir [L2/BRRBRACRA181, 23ª emissão, 5ª série](https://app.opea.com.br/pt/emissoes/CRA021005L2). A [2ª série, KY/BRRBRACRA157](https://app.opea.com.br/pt/emissoes/CRA021005KY) também vence em 17/12. Emissora, data, taxa ou preço unitário coincidentes não confirmam a série. Exigir código/ISIN ou identificação inequívoca da série 5 para promover o evento. Mesmo um pagamento confirmado da série não informa, por si só, quanto o fundo recebeu. Os R$ 1,96 mi são a posição de setembro, não caixa ou atraso de dezembro.

### IRRF sobre rendimentos da carteira

A subseção “IRRF de 5%” de Qualidade do dividendo registra a [Lei 15.588/2026](https://www.planalto.gov.br/ccivil_03/_ato2023-2026/2026/lei/l15588.htm#art36),
arts. 36 (parágrafo único), 38 e 40 (IV). É uma regra sobre rendimentos
do fundo, com efeitos a partir de 01/01/2027 e transição conforme **emissão
e integralização** até 31/12/2026. Compra posterior no mercado secundário
não desfaz a transição. Não aplicamos a alíquota ao saldo da carteira,
à devolução de principal, ao resultado contábil total ou ao dividendo por cota.

Para medir efeito no RURA11, documentar tipo de instrumento (não o da
garantia), código/série, datas de emissão e integralização e rendimentos
sujeitos à retenção. Em novembro, o quadro de operações previstas de
dezembro ([carta, p. 12](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1407698#page=12))
não é uma base tributável: valores previstos não são rendimentos, e CPR
em garantia não identifica o título. Impacto não apurado não significa zero.

### Cocari, conferência de 23/12/2026

No [portal da Opea, 23ª emissão, 5ª série](https://app.opea.com.br/pt/emissoes/CRA021005L2)
(CRA021005L2, ISIN BRRBRACRA181), a seção Pagamentos ainda apresentava o evento de
17/12 com o estado “Iniciado”: juros R$ 2,40184926 e amortização R$ 317,84682463,
total R$ 320,24867389 por título. PU de 17/12: zero. O registro é uma leitura
datada do portal, não um comprovante de liquidação, inadimplemento do lastro ou
entrada em caixa. As demonstrações de junho identificam a série; a posição
de dezembro do RURA11 não está confirmada. Não multiplicamos o valor do evento
por quantidade histórica ou saldo de novembro. A série 2 não é o título
monitorado. A atualização está na agenda e no Radar; não integra a medição
de antecedência do histórico de desfechos.
