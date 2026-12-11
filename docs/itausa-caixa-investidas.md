# Itaúsa: piloto de caixa por investida

O quadro novo em [/itausa/proventos](/itausa/proventos#caixa-investidas) responde a duas perguntas diferentes: quanto
entrou na **controladora individual** e quanto foi reconhecido no resultado da participação. O recorte inicial cobre
**01/01 a 30/09/2026 (9M26)**. O seletor do quadro também oferece **1T26, 2T26 e 3T26**, sem mudar a competência dos demais
quadros. O site não estima períodos ausentes. Não muda a API, a ingestão, as fichas ou os números do bloco de competência.

## Fonte e método

- [Demonstrações da Itaúsa 3T26](https://filemanager-cdn.mziq.com/published/afd9200b-9b01-4d1c-bdd9-9b2c1e9b3b4d/ef6eda31-91e8-4bc5-829e-a33b244f4ead#page=61),
  [ITR v1, documento 162174 na CVM](https://www.rad.cvm.gov.br/ENETWeb/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=162174),
  entregue em 09/11/2026. O PDF publicado no RI tem 98 páginas e SHA-256
  `165de1a4f074fcd20f8d73d9581e14bfe5026ae4822f01f2ebfaefe8aad1e0d5`. As páginas abaixo são as desse PDF,
  não as da exportação de 91 páginas. Conferência visual das tabelas em 11/12/2026. Não foi identificada licença de
  redistribuição no PDF; o piloto guarda as referências e os números transcritos, não redistribui o documento.
- **Caixa:** nota 8, p. 61, linha *Recebimentos* da controladora, após o saldo de 31/12/2025. O sinal negativo na nota
  é baixa do valor a receber; na tela vira entrada positiva de caixa. O total fecha em R$ 5.503 mi na conta 6.02.07
  do fluxo de caixa individual na p. 15. O recebimento da Aegea (R$ 1 mi) aparece na coluna Aegea, não nas colunas
  de Águas do Rio. O traço da Dexco não vira número.
- **Resultado:** nota 12.2, p. 67, linha de resultado de participação depois de 31/12/2025. Soma R$ 15.039 mi;
  não é receita de caixa nem o lucro integral das investidas. NTS aparece nos recebimentos, mas não está na
  equivalência: a Itaúsa a reconhece como ativo financeiro (Relatório da Administração no ITR, p. 47).
- **Duas vias financeiras:** Itaú direto e IUPAR aparecem como linhas distintas. Somam R$ 4.069 mi de caixa, sem
  repetir a cifra combinada na tabela. Itautec não compõe as sete fichas principais, mas aparece como linha
  separada no caixa individual. NTS, Dexco, Alpargatas, Aegea, Copa Energia, Motiva e Itaú ficam explícitas.
- **Diferença de caixa:** o gráfico gerencial (p. 36) reporta R$ 5.564 mi em vez de R$ 5.503 mi. A diferença de
  R$ 61 mi fica toda no subtotal não financeiro (R$ 1.495 mi gerencial vs. R$ 1.434 mi na nota). Não se atribui
  essa diferença a uma empresa. O relatório individual e o gerencial não são somados.
- **Eventos no resultado:** a tabela gerencial classifica os efeitos da Itautec e da Motiva como não recorrentes
  (p. 35). O efeito de R$ 275 mi da capitalização da Aegea está incluído no recorrente gerencial (p. 31) e não é
  um recebimento de proventos. Os R$ 851 mi que aparecem no resultado da Itautec não classificam a recorrência dos
  R$ 911 mi que entraram em caixa. Os destaques não formam uma ponte completa do lucro e não estimam caixa recorrente.

## Aceite e próximos recortes

- Os valores devem manter unidade, versão, período, escopo e origem; a tela não exibe a tabela se seus totais não
  fecharem com a DFC e a linha da nota 12.2.
- `frontend/itausa-caixa-investidas.test.mjs` compara os totais com a DFC e o detalhamento de resultado com o recorte
  versionado. Também confere os estados ausentes, a separação de efeitos e os erros de dupla contagem.
- O roteiro do frontend verifica valores e links das páginas no HTML de ambas as direções visuais.
- Trimestre não usa provento declarado por competência como substituto de pagamento. Os testes trimestrais isolados conferem
  a versão, o período, a escala, as duas medidas e os deltas contra o recorte oficial da CVM.

## Série trimestral reconciliada

A primeira coluna é lida das notas de março; as duas seguintes são diferenças de acumulados dentro de 2026
(6M26 menos 3M26, 9M26 menos 6M26). Todas as notas são da controladora. A DFC individual 6.02.07 confirma
os totais de recebimentos. A DRE individual 3.04.06 confirma os totais de equivalência **publicados para cada
trimestre**, sem precisar derivá-los. O desdobramento por investida usa o delta da rubrica correspondente.

| R$ milhões | 1T26 | 2T26 | 3T26 | 9M26 |
|---|---:|---:|---:|---:|
| Entrou em caixa | 1.499 | 299 | 3.705 | 5.503 |
| Resultado de participação | 4.546 | 5.583 | 4.910 | 15.039 |

- [ITR 1T26 v1, doc. 157117](https://www.rad.cvm.gov.br/ENETWEB/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=157117),
  11/05/2026: nota 8 p. 13, nota 11.2 p. 19 do PDF interno de notas explicativas. SHA-256 da nota
  `8757ed381e9ec23c76a5f78c3b0e8668975dd1e2170e919ad4174e7c03080dde`.
- [ITR 2T26 v2, doc. 160385](https://www.rad.cvm.gov.br/ENETWEB/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=160385),
  11/08/2026: nota 8 p. 13, nota 12.2 p. 19 do PDF interno. SHA-256 da nota
  `38e5b4859cc00e72e30f2a45e0b7ad9d16ffbfff3e3d70b5fde0541d3a842f46`.
- 3T26: nota 8 p. 61, nota 12.2 p. 67 do PDF do RI acima. Em todos os cortes a DFC usa os recebimentos
  da controladora, sem a eliminação de Itautec que afeta o total consolidado. O traço é preservado; igual
  antes e depois de outro valor publicado significa sem incremento na precisão das notas.
- As notas de março e junho foram conferidas visualmente nos PDFs internos dos XML oficiais; a v2 de junho é
  a fonte, não uma suposição de que o espelho da v1 permaneceu válido. Os oito registros de conciliação em
  `frontend/test-fixtures/itausa/cvm-fluxos-trimestrais-2026.csv` são recorte da
  [base pública ITR da CVM](https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/ITR/DADOS/itr_cia_aberta_2026.zip),
  contas e períodos da controladora da Itaúsa, coletada em 11/12/2026 (SHA-256 da coleta
  `0722205f10db5bb9017ac844dcfb09ab1a3811f957ed62d678750f00807bd500`).
- Os efeitos gerenciais do resultado usam a coluna do trimestre na seção 1.6: p. 6 do relatório dentro do XML
  de março/junho e p. 35 do PDF 3T26. São eventos selecionados, não uma reconciliação da equivalência ou de caixa
  recorrente. Itautec exemplifica a diferença: **R$ 851 mi** de efeito gerencial no resultado do 2T26, **R$ 911 mi**
  em caixa no 3T26, confirmado pela nota 8 e pelo [fato relevante de julho](https://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&Tela=99&descTipo=IPE&numProtocolo=1540729&numSequencia=1065435&numVersao=1#page=1).
- A diferença de R$ 61 mi do gerencial permanece no recorte 9M26, sem atribuição. Em outro período, o
  [relatório anual de 2025](https://api.mziq.com/mzfilemanager/v2/d/afd9200b-9b01-4d1c-bdd9-9b2c1e9b3b4d/617fc6ff-ee6c-c8ff-7290-afae3e396676?origin=2#page=7)
  identifica a redução de capital da Alpargatas, diferença de R$ 253 mi entre totais de 2025; isso não explica 2026.
