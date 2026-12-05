# Consulta documental por código: RURA11

A interface pesquisa **seis CRAs** da demonstração financeira do RURA11 de 30/06/2026.
Os registros são transcrições revisadas, não extração automática de PDFs nem a carteira completa.

| Código | Posição na DF | Nota de garantia | Devedor na DF |
| --- | --- | --- | --- |
| CRA02300LWZ | 2, [p. 22][df22] | 2, [p. 25][df25] | Höhl Máquinas Agrícolas |
| CRA02300A6P | 3, [p. 22][df22] | 3, [p. 25][df25] | Mineração Morro Verde |
| CRA024006HE | 6, [p. 22][df22] | 6, [p. 25][df25] | Avivar Alimentos |
| CRA02300I7L | 7, [p. 22][df22] | 7, [p. 25][df25]: sem detalhamento | Vale Grande |
| CRA026001JL | 9, [p. 22][df22] | 9, [p. 25][df25]: sem garantias declaradas pela nota | Lar Cooperativa Agroindustrial |
| CRA021005QS | 43, [p. 23][df23] | 43, [p. 29][df29] | Usinas Itamarati |

[Quadro histórico da emissora, p. 177](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=671448#page=177):
**CRA02300LWZ** é a 74ª emissão, série 1. A série 2 tem outro código (**CRA02300M2H**), e não aparece
neste recorte da DF do fundo. O quadro é um anexo histórico, não o termo integral nem prova de vigência.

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

[df22]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=22
[df23]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=23
[df25]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=25
[df29]: https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=29
