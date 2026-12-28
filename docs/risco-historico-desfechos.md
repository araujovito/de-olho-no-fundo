# Medir os desfechos do radar de crédito

Em `/risco#historico-desfechos`, recorte documental fechado em **11/12/2026**.
O histórico não muda com o relógio. Ao receber outra fonte, acrescentar uma
entrada, sem sobrescrever o registro anterior. Na lista de prazos, decorrer
tempo só muda a legenda, não a situação do crédito.

Cada entrada distingue três datas: **fato ou prazo**, **divulgação oficial** e
**primeiro registro localizado no projeto**. A data escrita no aviso ou na ata
não prova quando o documento ficou público. Para referências mensais, manter
a competência e não preencher um dia. Datas são comparadas em dias civis de
Brasília; não há precisão de horário no painel.

## O que os três recortes mostram

| Título | Registro contemporâneo ou retrospectivo | Desfecho no recorte |
| --- | --- | --- |
| Lot, CRA023006BT | Pesquisa registrou em 08/12 o [não pagamento do CRA em 27/11](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1397570#page=1), aviso datado de 30/11. Em 10/12, registrou a [ata de 09/12](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1406158#page=2). | Credores não anteciparam o vencimento e deram novo prazo. A obrigação original do devedor era 25/11. O [aviso assinado em 16/12](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1414580#page=1), conferido em 18/12, confirma que o devedor não pagou até 11/12 e que não houve repasse aos titulares em 15/12. São etapas da mesma parcela, não perdas separadas. Não comprova regularização posterior, perda definitiva ou caixa do fundo. |
| Dacalda, CRA02200AYH | Pesquisa de 06/12 registrou o [aviso divulgado em 23/11](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1390449#page=1): notas comerciais não pagas em 17/11, remuneração do CRA não paga em 19/11 e resgate anunciado para 24/11. | A [carta de novembro do RURA11, p. 4](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1407698#page=4), divulgada em 10/12 e registrada em 11/12, confirmou pagamento integral atualizado ao fundo. O dia, o valor e a reversão individual não foram publicados ali. |
| Agrivale, CRA02200BKP | O dossiê (commit `bf47e40`, 08/12) incluiu a [ata de 30/06](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1239601#page=2), entregue em 03/07 conforme a amostra pública do acervo do projeto. O [fluxo agregado de julho](https://dados.cvm.gov.br/dataset/securit-doc-inf_mensal_cra/resource/81591e13-aa53-43d4-a83a-1480a5f06666) foi conferido em 11/12. São leituras retrospectivas. | Julho não comprova recebimento individual do fundo nem quitação de dezembro. O [termo, Anexo II p. 71](https://ecoagro.agr.br/public/storage/Arquivo/1668690762CRA%20Agrivale%20-%20Termo%20de%20Securitiza%C3%A7%C3%A3o%286524749.12%29_compressed.pdf#page=71) registra a parcela prevista para 29/12. |

Os registros de pesquisa foram verificados no acompanhamento original;
nenhuma conversa ou identificação privada é publicada. “Primeiro
registro localizado” não afirma que não houve leitura anterior.

## Tempo de captura e comparação com a carta

São duas medições, com amostras contadas separadamente:

1. **Tempo de captura** = data do primeiro registro demonstrável no projeto menos a primeira publicação da fonte.
2. **Diferença para a carta** = primeira publicação na carta sobre o mesmo fato menos a data desse registro.

A segunda exige o mesmo código, fato e camada de evidência. Repasse previsto,
recebimento dos titulares e caixa do RURA11 são fatos diferentes. Uma data
positiva põe o registro antes da carta, uma negativa depois, e zero indica o
mesmo dia civil, sem dizer quem publicou primeiro. Ausência de comparação
não equivale a zero dias. Uma medição antes da carta pode ficar depois do fato.

Para habilitar uma medição, a fonte e a carta devem ter identificadores
estáveis em `fonte.documentoId` e links HTTPS. O primeiro registro exige
`registro.evidencia` (URL do commit ou arquivo público fixado por SHA completo
do Carteira Aberta, e identificador da prova). Antes de preencher, conferir
a data de publicação, o conteúdo e a data do registro; não usar data da ata,
competência, edição posterior ou leitura retrospectiva. O mesmo documento
em páginas, URLs de visualização/download ou revisões distintas não conta duas
vezes. Revisões e espelhos devem manter o mesmo identificador editorial.
Nada disso demonstra previsão. Um registro feito depois de um fato
não passa a antecipá-lo por ter chegado antes da carta.

Exemplo sintético (não é medição do radar): fato no dia 15, fonte publicada no
dia 18, registro com prova no dia 19 e carta no dia 30. A captura levou um dia
e o registro veio 11 dias antes da carta, mas quatro dias depois do fato.

Neste recorte de 10 eventos, **não há capturas com prova pública vinculada nem pares comparáveis**. A carta de novembro só
mostra a posição de Lot, não a deliberação de dezembro nem o repasse.
Para Dacalda, o alerta registrou um não pagamento e um resgate anunciado;
a carta registra o recebimento integral, outro fato. E não há evento
correspondente na carta para a revisão histórica da Agrivale.
