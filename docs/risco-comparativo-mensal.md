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

O valor do quadro é posição, não dinheiro aplicado ou recuperado no mês. Somar as duas linhas do mesmo nome
em novembro não é identificar uma emissão: as cartas não publicam código em todas as linhas. A venda de um
CRA Terra Forte foi comunicada, sem código, série ou ganho aberto na carta. Dacalda foi dada como quitada
pela gestora, não deduzida por ausência. O montante do recebimento não foi divulgado nessa carta.
Uma ausência vira `null`, nunca zero. A variação só é calculada quando os dois saldos constam no quadro.
O conjunto não é adequado para medir caixa, inadimplência ou qualidade do dividendo.

Para ampliar, arquive a próxima dupla de cartas com data da posição, id e página. Mantenha snapshots históricos;
não reatribua um fato novo à data de uma posição anterior. Aumente o universo somente depois de validar a
identidade dos nomes agrupados e conservar as linhas sem par. A data de publicação difere da data da carteira.
