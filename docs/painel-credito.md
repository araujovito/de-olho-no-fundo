# Painel de crédito do RURA11

A rota `/risco`, acessível pela página de devedores, combina duas camadas que não são somadas:

- **Exposição por devedor**: relatório aceito mais recente da API, ordenado pelo valor informado, com instrumento, setor, região, garantias e página da fonte. Emissor só quando a conciliação é da mesma competência; não equivale a devedor. A API indisponível não é substituída por valores de demonstração.
- **Casos documentados**: leitura manual das cartas de setembro e outubro de 2026 (Fundos.NET 1350030 e 1385016, p. 4), com a exposição da p. 11 de outubro. As datas são independentes. Não é o rol completo de provisionados (a carta de setembro conta seis casos e nomeia quatro) nem monitoramento judicial. Processos exigem número e tribunal confirmados antes de inserir links. As duas linhas da operação Consentini continuam separadas. A Portal Agro mostra a única linha de outubro (R$ 5,9 mi) e avisa que setembro imprimia duas (R$ 15,2 mi e R$ 5,8 mi), sem explicação na carta.

## Próxima etapa: sinais verificáveis

Montar calendário apenas para parcelas e vencimentos comprovados por código/série e documento. A data de vencimento de um título não é a data da próxima amortização. Registrar atraso, quebra contratual, renegociação, provisão e recuperação como eventos distintos, com competência, data do fato se explícita, e página. Concentração (% do PL) mede impacto potencial no fundo, não chance de inadimplência. Separar falta de dados de situação regular; não gerar nota probabilística sem histórico com desfechos, cobertura e calibração.

## Cenários externos

Quatro cenários com nove exposições selecionadas (carta de outubro, p. 11): seca/calor, chuva excessiva no Sul, fertilizantes e energia/frete. Cada cenário tem uma figura de barras do % do PL, na mesma escala para todos e sem total, com a tabela equivalente. A ordenação interna é pelo valor da exposição, não pela perda esperada. A região da carteira não substitui coordenadas, área de cultivo ou rota. As tabelas têm posições repetidas entre cenários; não devem ser somadas. A matriz não estende a hipótese a devedores indiretos de um veículo sem a posição e a evidência próprias.

A Pink Sheet de 02/12/2026 traz valores observados de outubro e novembro de 2026 em USD (Brent na p. 1; ureia e DAP na p. 2, com a especificação impressa no documento). Não projetamos esses valores para o custo da empresa. A série ANP é referenciada para conferência de diesel local, sem transcrever preço não verificado. Para a próxima camada, versionar séries, introduzir chuva observada e calendário de cada cultura, e testar sensibilidade a custo/receita só quando houver dados de operação, travas e repasse. A informação disponível não permite regressão de inadimplência.

## Conferência das transcrições (06/12/2026)

Antes de juntar ao `main`, os números e fatos transcritos foram conferidos contra os documentos:

- **Cartas da gestora** (Fundos.NET 1350030, set/2026, e 1385016, out/2026; p. 4 e p. 11): os fatos dos cinco cartões, os 9,3% de valor bruto e os 3,0% de provisão de outubro e as nove posições dos cenários batem com o texto. Corrigido: a Consentini "segue com a adjudicação" (não "avanço"); a Portal Agro tem linha em outubro. Observado e não usado no painel: na p. 11 de setembro, a linha Leal traz R$ 19,4 mi com 1,7% do PL, proporção que não acompanha as outras linhas da mesma tabela (Lot, R$ 41,0 mi, 2,5%); em outubro a linha é R$ 28,2 mi, 1,7%.
- **Pink Sheet** (Banco Mundial, 02/12/2026): ureia 420,0 → 414,4, DAP 803,1 → 779,8 e Brent 125,0 → 95,3 conferem. O link da p. 2 servia para os fertilizantes, não para o Brent (p. 1); corrigido.
- **CMO de outubro de 2026, foco especial** (Banco Mundial, p. 8): trata da interrupção no estreito de Ormuz e da transmissão para energia, fertilizantes e transporte, como o cenário cita.
- **Fertz**: o site da empresa declara produção e distribuição de NPK no porto de Vila do Conde, em Barcarena (PA).
- **Não conferido no conteúdo**: as páginas do INMET, do Mapa e da ANP respondem, mas o texto delas não foi lido item a item; o painel só as cita como referência das hipóteses, sem transcrever número. A licença da Pink Sheet não está registrada em [fontes.md](fontes.md); registrar antes de publicar a rota.

## Ordem da próxima entrega

1. **Validar com a API real e o sigilo.** As amostras do CI não trazem a origem de cada linha, e a tabela do painel cai no aviso de dado indisponível; o percurso com dados foi verificado só com uma API local de teste. Validar com base restaurada e acervo autorizado, incluindo o bloqueio de posições confidenciais (branch `fix/sigilo-conciliacao`), antes de publicar.
2. **Ampliar a cobertura dos cenários sem inventar vínculo.** Instrumento e série por fonte explícita, região como reportada (não sede nem município inferido), diretas separadas das indiretas, e a parte da carteira que ficou sem classificação visível, com competência.
3. **Agenda de 90 dias** só com amortizações e vencimentos documentados por título e série (ver "Próxima etapa" acima), com os eventos versionados.
4. **Painel de companhia** (Fase 9 do roteiro): dívida que vence em 12 e 24 meses ao lado do caixa, dívida em moeda estrangeira quando declarada e fatos relevantes recentes.

### Caso de aceite da agenda: Nativa (CRA022008C4)

- **Não agrupar pelo nome.** A [carta de outubro, p. 11](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1385016#page=11) traz Nativa (GO, R$ 10,4 mi, 0,6% do PL, CDI+5%) e Nativa MT (R$ 18,2 mi, 1,1%, CDI+6%). A carta não imprime os códigos. A [DF de junho do RURA11, p. 23](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=23) identifica Nativa Agrícola Ltda. como devedora do CRA022008C4; a [Eco](https://ecoagro.agr.br/emissoes-integra/354) confirma esse código, a 185ª emissão e CDI+5% para a 1ª série. Isso sustenta o vínculo com a linha GO como hipótese documental, não como identificador explícito no relatório de outubro. Não atribuir o evento à posição MT.
- **O fato, a condição e a agenda são coisas diferentes.** A [ata de 29/10/2026, pp. 2–3](https://ecoagro.agr.br/public/storage/Arquivo/1793305603AGTCRA_CRA%20Nativa%20185%C2%AA%20Emiss%C3%A3o_Delibera%C3%A7%C3%A3o.pdf#page=2) registra pagamento parcial da parcela do CDCA vencida em 30/06. A repactuação e a não declaração de vencimento antecipado foram aprovadas sob condição de assinatura de memorando até 16/11. A [Eco ainda indica 30/12 como vencimento final no relatório de outubro](https://ecoagro.agr.br/public/storage/Arquivo/1794925532185%C2%AA%20Emiss%C3%A3o_S%C3%A9ries1_2_3_Nativa_Outubro_2026-Relatorio%20Mensal.pdf#page=1), mas nos documentos revisados não foi localizado memorando assinado nem calendário atualizado. Registrar 30/12 como **vencimento final reportado**, não como nova parcela confirmada. Não afirmar quitação, assinatura ou mora posterior pela ausência de atualização.
- **Aceite do teste:** a consulta por código mostra o evento no instrumento correto, mantém o vencimento histórico e deixa a agenda atual como não confirmada. Uma atualização com aditivo verificável cria nova versão e não apaga o histórico. O valor de outubro da posição do fundo não é o saldo da emissão.

### Recorte climático de dezembro: Mato Grosso

A [previsão mensal do INMET](https://portal.inmet.gov.br/noticias/dezembro-como-ser%C3%A1-o-clima-no-brasil-5) indica chuva abaixo da média principalmente no norte de MT, acima da média em outras áreas e as maiores anomalias de calor no noroeste. Lermen (R$ 47,1 mi) e Agronorte (R$ 39,2 mi) somam R$ 86,3 mi em posições associadas ao estado na carta de outubro, não em posições demonstradamente expostas à seca. Sem município, área, cultura e fase de safra compatíveis, manter **parcela afetada desconhecida**. Não confundir previsão mensal com chuva observada ou projeção sazonal.
