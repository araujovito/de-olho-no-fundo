# Carteira mês a mês: piloto do painel de crédito

A seção `/risco#comparativo-mensal` compara as datas da carteira de 30/10/2026 e 30/11/2026.
É uma curadoria reproduzível de duas cartas do RURA11, não um buscador de meses ou a carteira inteira.
Os documentos são primários: [outubro, id 1385016](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1385016)
e [novembro, id 1407698](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1407698).
Os indicadores vêm da p. 10 de cada carta, as posições do quadro nas pp. 11–12 e os eventos citados da p. 4 de novembro.

| Posição (R$ milhões) | Outubro | Novembro | Diferença calculada |
| --- | ---: | ---: | ---: |
| Cooperativa Integrada | 24,9 | 23,3 + 20,1 = 43,4 | +18,5 |
| Fiagro Bortolozzo | Não localizada | 8,4 | Não calculada |
| Terra Forte (CMAA) | 15,1 | Não localizada | Não calculada |
| Dacalda | 8,3 | Não localizada | Não calculada |
| José Domingos Lot | 40,4 | 40,7 | +0,3 |

## Como ler posição e evento

O valor do quadro é a posição na data de referência, não dinheiro aplicado ou recuperado no mês.
Os eventos são documentados separadamente: compra ou nova aplicação, venda, amortização de principal,
mudança no valor da posição e quitação informada pela gestão. A classificação exige a competência
do relato, página da carta e descrição verificável. Sem esses três elementos, fica **Motivo não informado**.
Nem a ausência no quadro nem uma diferença de valor são evidência de evento.

- **Cooperativa Integrada e Bortolozzo:** nova aplicação informada. Os R$ 20,1 milhões da nova linha da Integrada
  não são o valor pago nem a diferença líquida de R$ 18,5 milhões. Somar linhas do mesmo nome não prova identidade
  de emissão, pois o quadro não informa código para todas as posições. Os R$ 8,4 milhões do Bortolozzo são saldo.
- **Terra Forte:** venda de um CRA com ganho, sem código, série, preço de venda ou ganho aberto nessa carta.
- **Dacalda:** quitação informada pela gestora. Não é uma amortização parcial comprovada nem caixa calculado
  pela diferença dos quadros. A carta não informa o montante recebido nem separa principal e juros.
- **Lot:** diferença de posição de R$ 0,3 milhão sem decomposição na carta. Não presumir marcação a mercado,
  efeito de amortização, atraso, entrada de caixa ou perda.

Uma ausência vira `null`, nunca zero. A diferença só é calculada quando os dois saldos constam no quadro.
O conjunto não é adequado para medir caixa, inadimplência ou qualidade do dividendo.
Nenhuma amortização parcial ou mudança de valor foi isolada para as cinco linhas deste piloto.

Para ampliar, arquive a próxima dupla de cartas com data da posição, id e página. Mantenha snapshots históricos;
não reatribua um fato novo à data de uma posição anterior. Aumente o universo somente depois de validar a
identidade dos nomes agrupados e conservar as linhas sem par. A data de publicação difere da data da carteira.
