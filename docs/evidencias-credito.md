# Consulta documental por código: RURA11

A interface pesquisa **nove CRAs** da demonstração financeira do RURA11 de 30/06/2026.
Os registros são transcrições revisadas, não extração automática de PDFs nem a carteira completa. As fichas por
código de todos os títulos da DF vêm da extração automática conferida (seção "A DF como terceira fonte de produção").

| Código | Posição na DF | Nota de garantia | Devedor na DF |
| --- | --- | --- | --- |
| CRA02300LWZ | 2, [p. 22][df22] | 2, [p. 25][df25] | Höhl Máquinas Agrícolas |
| CRA02300A6P | 3, [p. 22][df22] | 3, [p. 25][df25] | Mineração Morro Verde |
| CRA024006HE | 6, [p. 22][df22] | 6, [p. 25][df25] | Avivar Alimentos |
| CRA02300I7L | 7, [p. 22][df22] | 7, [p. 25][df25]: sem detalhamento | Vale Grande |
| CRA026001JL | 9, [p. 22][df22] | 9, [p. 25][df25]: sem garantias declaradas pela nota | Lar Cooperativa Agroindustrial |
| CRA024002S4 | 1, [p. 22][df22] | 1, [p. 25][df25] | Pessoa física (operação Consentini na emissora) |
| CRA02200AYH | 31, [p. 23][df23] | 31, [p. 28][df28] | Dacalda Açúcar e Álcool |
| CRA021005QS | 43, [p. 23][df23] | 43, [p. 29][df29] | Usinas Itamarati |
| CRA022007KK | 29, [p. 23][df23] | 29, [p. 28][df28] | Copagri Comercial Paranaesnse Agrícola (grafia da DF) |

[Quadro histórico da emissora, p. 177](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=671448#page=177):
**CRA02300LWZ** é a 74ª emissão, série 1. A série 2 tem outro código (**CRA02300M2H**), e não aparece
neste recorte da DF do fundo. O quadro é um anexo histórico, não o termo integral nem prova de vigência.

## Consentini: mesma operação, valores distintos

A [DF de junho][df22] registra R$ 72,218 milhões e identifica o devedor como pessoa física.
A [Canal](https://www.canalsecuritizadora.com.br/emissao/cra024002s4) liga o mesmo código,
a 89ª emissão, série 1, e o vencimento de 06/05/2030 à operação Consentini.
A [gestora](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1244447#page=11) informa
R$ 75,8 milhões e alienação fiduciária de terras. O vínculo documental preserva a divergência de
R$ 3,582 milhões. A causa dessa diferença não é presumida e o motor de conciliação não foi alterado.

Na [carta de agosto](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1316908#page=4),
a gestora registra a saída do CRA e a substituição por cotas de um Fiagro para consolidar a garantia.
Os instrumentos não são tratados como o mesmo título nem somados como posições simultâneas.

## Dacalda: posição de junho e relatos posteriores

- A [DF de 30/06/2026][df23], linha 31, identifica Opea, Dacalda e o código CRA02200AYH com posição de R$ 10,659 milhões. A [nota 31][df28] lista fiança, cessão fiduciária e alienação fiduciária.
- As cartas do RURA11 de [setembro](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1350030#page=4) e [outubro](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1385016#page=4) citam a operação pelo nome. Registram, respectivamente, provisão por atraso com recebimento de juros no início de outubro, e juros e amortização com acompanhamento mantido.
- O [relatório de outubro do PLCA11, p. 5](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1387376#page=5) identifica o mesmo código e registra R$ 1.114.391 (2,07% do PL daquele fundo). Serve como amostra para um eventual comparador: o saldo pertence ao PLCA11, não ao RURA11.
- O [aviso da Opea](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1390449#page=1) é anúncio; a [carta de novembro do RURA11, p. 4](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1407698#page=4) é confirmação da gestora sobre recebimento integral atualizado, encerramento do caso no fundo e reversão da provisão. A carta cita a operação por nome; o código vem da DF, como indicado acima. A data exata da liquidação e o valor recebido ou revertido não foram individualizados. Não usar a posição de R$ 8,3 mi de outubro nem os R$ 0,8 mi líquidos da linha agregada de provisões de novembro como valores do evento. O vínculo da CDA de setembro continua inalterado.

## Regra e limites

- O cruzamento começa pela correspondência **exata do código na data-base**. Espaços nas pontas
  e caixa são normalizados. Não há aproximação por emissor, valor, vencimento ou nome.
- A nota é ligada pelo número impresso da posição, dentro do mesmo documento e da mesma data.
  Emissão e série só entram quando há um único registro externo com o mesmo código e sem contradição
  no vencimento. Uma nota vaga, uma nota não localizada e ausência de garantia expressamente
  declarada são estados diferentes.
- Se houver duplicidade para o código na data-base, não se escolhe devedor. Se só a nota ou o quadro
  for ambíguo, preserva-se a linha da DF e omite-se o campo não confirmado.
- **Não se transfere o devedor da DF de junho à CDA de setembro.** As posições de crédito da CDA usada
  na ficha não trazem código individual que autorize o vínculo; duas linhas da VERT continuam separadas.
- Não se mede cobertura, valor realizável ou vigência atual da garantia. Não é nota de risco.
  O próximo aumento de cobertura requer transcrição ou extração verificável e um novo documento
  com código de posição explícito para qualquer ligação à CDA.

## Ficha do CRA da Copagri (CRA022007KK)

A rota `/credito/CRA022007KK` junta, por código, o que cada fonte diz do título e mostra a fonte de cada campo.
Desde a importação da DF (seção seguinte), tudo o que vem da DF e da CDA chega por `/api/credito/CRA022007KK`. O
`frontend/app/ficha-credito.mjs` guarda só o complemento curado de outros documentos: CNPJ da emissora, emissão e
série, devedora atual e o fato relevante da Opea, além da lista de documentos revisados para a liquidação. Nenhum
valor da DF ou da CDA fica no frontend, e um teste confere isso.

- **Instrumento.** A [DF de 30/06/2026, posição 29][df23] registra Opea, a devedora "Copagri Comercial Paranaesnse Agrícola S.A."
  (grafia do documento), o vencimento em 18/11/2026 e R$ 12.305 mil, tanto em 2026 quanto em 2025. A [nota 29][df28]
  traz aval e cessão fiduciária, emissão em 07/11/2022 e taxa de aquisição CDI + 5,50%. O
  [fato relevante da Opea de 16/10/2026](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1353804#page=1)
  identifica o título como série única da 55ª emissão e a devedora como Grupo Safras, atual denominação da Copagri.
  A Opea dá o mesmo número de emissão a outro CRA, herdado da True (CRA023004S9, Fundos.NET 1368420). Por isso a
  chave é o código, não a emissão.
- **Três estados separados.** A inadimplência é **documentada** só na [nota 21 (b.4), p. 62][df62]: "o ativo encontra-se
  inadimplente e o devedor ingressou com pedido de recuperação judicial", com data-base 30/06/2026. O vencimento é o
  **informado** na DF. A liquidação fica **não confirmada**: o título venceu e nenhum documento revisado registra o
  pagamento. A ficha não diz que o pagamento faltou. Os estados não se deduzem um do outro, e os testes cobrem cada
  combinação.
- **Provisão.** A [nota 21 (b), p. 61][df61] provisiona R$ 48.160 mil para quatro CRAs (CRA023006BT, CRA024002S4,
  CRA0240058Y e CRA022007KK) e não abre o valor por código. A ficha mostra "código citado, valor não individualizado".
  O valor fica nulo: não é zero e não é um quarto do total.
- **Histórico por data-base.** As duas linhas da DF se ligam pelo código. As posições da CDA de 12/2025 a 09/2026 são
  **vínculo provável**, com a confiança e a etapa da conciliação (alta, etapa 2), porque a CDA não traz código. Só
  entram as posições com o mesmo CNPJ de emissor e o mesmo vencimento da DF. A remuneração passa de 100% + 6,5 para
  100% + 13 em set/2026, e a quantidade também muda. A ficha não interpreta essa mudança. As linhas do relatório
  gerencial são as do devedor que a conciliação ligou a essa posição (vínculo provável). Em set e out/2026 há uma segunda linha "Copagri" (R$ 0,1 mi, CDI + 0,00%, p. 12), que
  aparece separada e não é somada.
- **Fora da ficha.** A ressalva do auditor na DF trata de fundos investidos, não deste CRA. O número do processo é o
  impresso pela emissora e não foi conferido no tribunal. Nenhum relatório gerencial cita a Copagri na p. 4.

## A DF como terceira fonte de produção

A demonstração financeira passou a ser lida pelo backend como a CDA e o relatório gerencial: guardada em
`documento_fundosnet` com o hash, extraída por `carteira/demonstracao/ExtratorDemonstracaoFinanceira`, conferida e
gravada nas tabelas da migração V15. Os nove títulos transcritos acima continuam na consulta de `/carteira`. As
fichas de `/credito/{codigo}` cobrem todo CRA, CRI e CPR das tabelas da DF, e a lista fica em `/credito`.

**O que é lido.** De cada linha das tabelas de composição da carteira (nota 5(d) CRA, 4(e) CRI, 5(c) CPR), o número na
nota, o tipo, a securitizadora e o devedor como impressos, o código do ativo, o vencimento, o valor em R$ mil de cada
exercício e o retângulo na página. Da nota com o mesmo número, o texto, as garantias listadas, a data de emissão e a
taxa de aquisição. A garantia pode estar descrita, citada sem detalhe, declarada inexistente, em termos não reconhecidos
ou sem nota localizada, e esses cinco estados ficam separados. Da nota de provisões (nota 21 na DF de jun/2026), cada
item com "provisão para perdas" e montante: o total agregado como impresso, os códigos citados, o texto de cada
subitem e o percentual **só quando a nota o imprime**. O agregado nunca é rateado.

**DF de 30/06/2026 (Fundos.NET 1329258).** A leitura extrai 69 títulos (67 CRA, 1 CRI, 1 CPR), 69 notas localizadas e
2 itens de provisão:

- a) R$ 15.285 mil, citando 4JATOMZ4 e CRA02300GTM, com "provisão equivalente a aproximadamente 95,24%";
- b) R$ 48.160 mil, com quatro subitens. Só o b.2 (CRA024002S4) imprime percentual, de 20%.

As somas fecham exatamente com o total impresso: CRA 2026 é 988.593 − 48.160 = 940.433, CRA 2025 é 1.343.911 − 42.741 =
1.301.170, e o CRI dá 10.691 e 15.422. A conferência por amostra contra o PDF (`DemonstracaoFinanceiraOficialTest`)
cobre:

- as linhas 1, 7, 29, 31, 32 e 67, o CRI e a CPR;
- as notas 9, 29 e 34;
- os dois itens de provisão.

As linhas 31 e 32 contam porque a célula de quatro linhas da Tecnomyl não pode invadir a da Dacalda.

**Quando a DF é recusada.** Ficam bloqueantes:

- a data-base e o CNPJ impressos, conferidos com a listagem do Fundos.NET;
- ao menos uma linha de título;
- código legível e único por linha;
- data em cada linha;
- cada ano do cabeçalho igual à data-base ou ao comparativo;
- soma das linhas mais a provisão igual ao total impresso, por tabela e exercício (cada tabela com o próprio total;
  a segunda tabela de um tipo é `total-cra-2-<data>`). Uma tabela sem Total cujo cabeçalho se repete logo no início da
  página seguinte é a mesma tabela, qualquer que seja o tipo das linhas novas (uma tabela pode misturar CRA e CRI).
  O rodapé vai até a primeira linha que não começa por "Provisão" nem por "Total". A DF de jun/2026 imprime
  "Provisão, Total" (soma + provisão = total); o layout "Total bruto, Provisão, Total líquido" também é aceito: a soma
  é conferida com o bruto (`total-cra-<data>`) e o bruto mais a provisão, impressa negativa, com o líquido
  (`total-liquido-cra-<data>`);
- tipo e número únicos por linha e número maior que zero; nota e letra únicas por item de provisão, montante de
  provisão não negativo e percentual de provisão em (0, 100].
  São as restrições do banco que a leitura pode violar: conferidas antes, viram recusa com o motivo.

Se ainda assim o banco recusar a gravação de uma DF por violar uma restrição que o extrator não confere, a importação
grava a recusa dela como a verificação bloqueante `gravacao-no-banco`, com o erro do banco, e segue com a próxima DF.
Um erro transitório do banco (lock, timeout, conexão) interrompe o comando sem apagar o que já estava gravado.

Nota não localizada, provisão da tabela sem item de mesmo montante na nota e tabela sem linha Total ficam como
informativas. A última não é bloqueante porque a DF oficial de jun/2026 imprime a tabela de CPR (uma linha) sem Total:
recusar por isso recusaria o documento autêntico; a divergência diz que aquelas linhas não foram conferidas. A data-base vem
do texto da DF ("Em 30 de junho de 2026 e 2025"), não de uma constante. Reimportar o mesmo arquivo com a mesma leitura
não grava nada (`IGUAL`). Uma leitura diferente, por exemplo depois de corrigir o extrator, substitui a anterior
(`ATUALIZADO`).

**API.** `GET /api/credito` lista os títulos pela DF mais recente que traz cada código. `GET /api/credito/{codigo}`
serve a ficha:

- a linha de cada DF pelo código: vínculo `CONFIRMADO_POR_CODIGO`, com documento, página e retângulo;
- a nota do título, ou `null` quando a DF não tem nota com o número (a página mostra "Nota não localizada", que não
  é nota sem garantia);
- os itens de provisão que citam o código, com o subitem do código quando existe;
- a posição da CDA, como **provável**;
- a linha do relatório gerencial que a conciliação ligou a essa posição, também **provável**.

Campo ausente é `null` e aparece como "não informado".

**Ligação à CDA (`LigacaoDfCda`).** A CDA não imprime código, então a ligação é sempre provável e usa o motor de
conciliação sem mudá-lo:

- Na competência da data-base da DF, a âncora é a única posição de crédito (`TIT_AGRO_CRED_PRIV`, `DEMAIS_N_CODIF`)
  com o mesmo vencimento e o mesmo valor ao R$ mil.
- Nos outros trimestres vale a única posição com o mesmo vencimento e o mesmo CNPJ de emissor da âncora.
- Duas candidatas dão `AMBIGUO`, sem escolha. Traço na DF dá `FORA_DA_CARTEIRA_NA_DF`. Sem âncora, dá `SEM_ANCORA`.

Só entram competências com conciliação liberada para publicação ([sigilo-conciliacao.md](sigilo-conciliacao.md)).
Em CRA022007KK, as quatro CDAs ligam (confiança alta, etapa 2). Em CRA021005QS, jun/2026 liga e os outros meses
ficam ambíguos, porque há duas posições da VERT com o mesmo vencimento.

**Frontend.** A ficha mantém os três estados com as mesmas regras de antes:

- A inadimplência só aparece quando o texto da nota a afirma: "encontra-se inadimplente".
- Recuperação judicial ou provisão não contam como inadimplência.
- Vencimentos diferentes entre DFs não escolhem data.
- A liquidação vencida sem fonte de pagamento fica "não confirmada".

**Limites.**

- A grafia é a do documento ("Paranaesnse", "Agronegocio S.A..").
- A ficha mostra a garantia declarada, sem avaliá-la.
- Um item de provisão com um único código citado é tratado como individualizado. Com vários, o valor do título fica nulo.

[df22]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=22
[df23]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=23
[df25]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=25
[df28]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=28
[df29]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=29
[df61]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=61
[df62]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=62
