# Fixtures dos alertas

Respostas do Fundos.NET gravadas para os testes de `alerta`, sem rede. Nenhuma é documento oficial: os campos e a
forma são os da resposta real de 07/12/2026 (listagem de um certificado com `idFundo=...&paginaCertificados=true` e
o XML do Informe Mensal de CRA), mas ids, nomes, CNPJs e o código `CRA099999ZZ` são fictícios. Os PDFs são gerados
no próprio teste, com o PDFBox, menos o `pdf-que-derruba-o-pdfbox.pdf` (abaixo).

- `listagem-certificado.json`: seis documentos de um CRA, cobrindo cada regra de seleção (antes do `desde`, versão
  inativa, download que devolve HTML).
- `listagem-certificado-reapresentado.json`: a mesma listagem depois de uma reapresentação (102 vira `IC`, entra 107
  na versão 2).
- `listagem-fundo.json`: um relatório gerencial e uma CDA (a CDA não é verificada).
- `informe-mensal-cra.xml`: recorte do Informe Mensal de CRA com o código na tag `CodigoNegociacaoMercadoSec`.
- `lista-teste.json`: lista de acompanhamento com o código fictício e as duas origens.
- `listagem-certificado-com-falhas.json`: quatro documentos novos do mesmo CRA, do mais antigo ao mais novo: um PDF que
  derruba o PDFBox, um arquivo vazio, um que o banco recusa (restrição criada no teste) e um normal que cita o código.
- `pdf-que-derruba-o-pdfbox.pdf`: PDF de 1 página, escrito à mão (gerado uma vez, 07/12/2026), cuja fonte Type0 aponta
  para um CMap de codificação sem faixas. O PDFBox 3.0.5 abre o arquivo e, ao extrair o texto, lança
  `IndexOutOfBoundsException` (uma RuntimeException, não IOException) em `CMap.readCode`. A falha não depende das fontes
  instaladas na máquina.
