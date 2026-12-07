# Consulta documental por código: RURA11

A interface pesquisa **nove CRAs** da demonstração financeira do RURA11 de 30/06/2026.
Os registros são transcrições revisadas, não extração automática de PDFs nem a carteira completa.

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
- As cartas não comprovam posição atual, quitação ou recuperação integral. O relato de novembro não entra sem confirmação documental da emissora; a CDA de setembro segue sem atribuição por código.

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

A rota `/credito/CRA022007KK` junta, por código, o que cada fonte diz do título e mostra a fonte de cada campo
(`frontend/app/ficha-credito.mjs`). Não há migração nem rota nova na API. O que é documento público com o código
fica transcrito no frontend. O que vem da CDA chega só pela API (`/exposicao/{competencia}`), que já aplica o sigilo
da V12. Competência que a API não serve aparece como "não informado", sem valor.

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
  gerencial se ligam pelo nome. Em set e out/2026 há uma segunda linha "Copagri" (R$ 0,1 mi, CDI + 0,00%, p. 12), que
  aparece separada e não é somada.
- **Fora da ficha.** A ressalva do auditor na DF trata de fundos investidos, não deste CRA. O número do processo é o
  impresso pela emissora e não foi conferido no tribunal. Nenhum relatório gerencial cita a Copagri na p. 4.

[df22]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=22
[df23]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=23
[df25]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=25
[df28]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=28
[df29]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=29
[df61]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=61
[df62]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=62
