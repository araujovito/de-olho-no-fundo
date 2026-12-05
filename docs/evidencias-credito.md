# Evidência de crédito: primeiro caso do RURA11

## O que está documentado

- [Demonstração financeira do RURA11, posição em 30/06/2026, página 22](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=22):
  CRA02300LWZ, emissor True Securitizadora S.A., devedora Höhl Máquinas Agrícolas Ltda.,
  vencimento 18/10/2029 e valor de 66.117 milhares de reais na data-base.
- [Quadro histórico publicado pela True, página 177](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=671448#page=177):
  a linha do mesmo código indica 74ª emissão, 1ª série, alienação fiduciária de imóvel e aval de terceiros.
  É um quadro anexado a outro instrumento, não o termo integral da emissão Höhl. Não confirma vigência,
  valor realizável, cobertura ou qualidade atual da garantia. A 2ª série tem outro código: CRA02300M2H.

## O que não está confirmado

- Não se usa essa demonstração de junho para atribuir devedor às posições da CDA de setembro.
- Duas posições da VERT podem ter emissor e vencimento iguais. Não são deduplicadas e nenhuma recebe devedor por coincidência.
- Esta é uma ficha documental manual para validar a interface, não a integração do Credit Radar.
  Antes de automatizar, obter o termo da operação, testar código de ativo/série/competência e guardar a evidência de cada campo.
  Um score de transparência, se entrar, mede documentação disponível, não risco de inadimplência.
