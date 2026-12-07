# Fixtures dos alertas

Respostas do Fundos.NET gravadas para os testes de `alerta`, sem rede. Nenhuma é documento oficial: os campos e a
forma são os da resposta real de 07/12/2026 (listagem de um certificado com `idFundo=...&paginaCertificados=true` e
o XML do Informe Mensal de CRA), mas ids, nomes, CNPJs e o código `CRA099999ZZ` são fictícios. Os PDFs são gerados
no próprio teste, com o PDFBox.

- `listagem-certificado.json`: seis documentos de um CRA, cobrindo cada regra de seleção (antes do `desde`, versão
  inativa, download que devolve HTML).
- `listagem-certificado-reapresentado.json`: a mesma listagem depois de uma reapresentação (102 vira `IC`, entra 107
  na versão 2).
- `listagem-fundo.json`: um relatório gerencial e uma CDA (a CDA não é verificada).
- `informe-mensal-cra.xml`: recorte do Informe Mensal de CRA com o código na tag `CodigoNegociacaoMercadoSec`.
- `lista-teste.json`: lista de acompanhamento com o código fictício e as duas origens.
