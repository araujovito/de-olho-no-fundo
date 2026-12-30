# Raio-X de crédito: recorte v2

A página /fundos-papel/raio-x usa o contrato editorial v2 em paralelo ao v1
(/api/evidencias-credito), que permanece inalterado. Esta é uma primeira
fatia para inspeção de títulos por código exato; não é inventário corrente,
classificação de risco, posição reconciliada, recomendação ou busca jurídica.
O contrato não usa semelhança de rótulos como identidade.

- GET /api/raio-x-credito: índices de códigos conferidos.
- GET /api/raio-x-credito/23H1250138: posições independentes por fundo.
- Opcional ticker e cnpjClasse (CNPJ exige ticker), correspondência exata.
  Incompatibilidade fora do recorte retorna 404, parâmetros inválidos 400.
  Acervo inconsistente retorna 503 sem fallback. GET não realiza escrita.
- Cada posição mantém fonte, CNPJ, código, data/período, linha e valor.
  A DF usa milhares; relatório gerencial usa milhões e percentual de
  carteira conforme gestor. Não se somam frações nem se estima PL.
- Nome do relatório é preservado em cada observação; identidade jurídica
  não confirmada é explicitamente distinta do devedor documentado.
- O contrato permite o mesmo código em CNPJs diferentes e exige instrumento
  documental coerente, sem copiar posição entre fundos. A conferência
  estrutural não autentica o documento online.

## Recorte conferido

Fundos KNCR11 (16.706.958/0001-32) e KNSC11 (35.864.448/0001-38).
Fonte FNET: cada URL usa https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=ID#page=P.

- KNSC11 19E0311712: DF 1329256 p.21 linha 26 e p.28 nota 26;
  relatório 1345803 p.6 linha 21, 1407678 p.6 linha 22.
  Não confundir posição contábil com tabela de compromissadas reversas.
  Identificação JHSF Malls no relatório, sem confirmação jurídica aqui.
  A sucessão True/Opea e ata de 13/10/2025 abrangem códigos distintos
  19E0322333 e 19E0311712 (FNET 1012185). Não inferir execução ou calote.
- KNCR11 23H1250138: DF 1329253 p.16 linha 20, p.24 nota 20;
  relatório 1407672 p.7 linha 22. KNSC11 mesmo código: DF 1329256
  p.22 linha 63, p.33 nota 63; relatório 1407678 p.7 linha 75.
  A nota não nomeia a pessoa jurídica devedora; não preencher por inferência.
- KNCR11 26E4046156: DF 1329253 p.16 linha 14, pp.22–23 nota 14;
  relatório 1407672 p.7 linha 17 (rótulo TRX - O Parque).
  Nota identifica os créditos devidos pela Sociedade Beneficente de
  Senhoras – Hospital Sírio-Libanês; não atribuir o crédito a TRXF.

A v2 não migra atos do contrato v1; são próximos passos: fontes de papéis
jurídicos, vínculo duplo explícito de atas e eficácia não verificada,
identificação com CNPJ efetivamente documentado, busca por devedor,
mais casos e portabilidade para Java. KNIP11 continua fora do piloto.
