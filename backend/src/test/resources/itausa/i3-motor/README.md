# Recorte de teste do motor da holding (fases I3 e I4)

Arquivos pequenos tirados dos documentos oficiais, para os testes rodarem sem os arquivos completos (que ficam fora
do repositório). Nada aqui foi editado: cada CSV tem o cabeçalho original e só as linhas listadas, na codificação
original (latin-1, separador `;`, fim de linha CRLF).

## CSVs da CVM

Contém dados do Portal de Dados Abertos da CVM, disponibilizados sob a Open Database License (ODbL) 1.0
(<https://dados.cvm.gov.br/>). Arquivos completos lidos em 10/12/2026 (SHA-256 em
`~/Documents/de-olho-no-fundo-dados/cvm-cia/COLETA-2026-12-10.txt`):

| Recorte | Arquivo de origem | SHA-256 do ZIP de origem | Linhas mantidas |
|---|---|---|---|
| `itr_cia_aberta_2026.csv` | `itr_cia_aberta_2026.zip` | `0722205f10db5bb9017ac844dcfb09ab1a3811f957ed62d678750f00807bd500` | ITR de 30/09/2026 da Itaúsa e de seis investidas com registro |
| `itr_cia_aberta_DRE_ind_2026.csv` | idem | idem | conta 3.04.06 da Itaúsa (trimestre e acumulado, último e penúltimo exercício) |
| `itr_cia_aberta_DRE_con_2026.csv` | idem | idem | contas 3.09, 3.09.01, 3.11 e 3.11.01 das investidas |
| `itr_cia_aberta_DFC_MI_ind_2026.csv` | idem | idem | contas 6.02.07 e 6.03.03 da Itaúsa |
| `fre_cia_aberta_2026.csv` | `fre_cia_aberta_2026.zip` | `7341c6db7d973fe4fc626f4695351d2487001a0961869f44bf17a26ffb1a8431` | as duas versões do FRE 2026 da Itaúsa |
| `fre_cia_aberta_participacao_sociedade_2026.csv` | idem | idem | as 11 sociedades declaradas pela Itaúsa (sem dado de pessoa física) |

Os testes montam ZIPs com esses recortes; o SHA-256 que a API devolve nas amostras é o do ZIP montado, não o do
arquivo completo da CVM.

## Páginas do PDF do ITR

`itr-2026-09-30-doc162174-paginas.pdf`: páginas 22, 29, 31, 40, 60, 61, 62, 63 e 65 do PDF do ITR de 30/09/2026 da
Itaúsa (ID 162174, versão 1, entregue à CVM em 09/11/2026), gerado pelo sistema da CVM/B3 e obtido no pacote
`itr-2026-09-30-doc162174-v1.zip` (SHA-256 do pacote `42d17d44d3998cf8a6b077cacba001a3e0a5ee1856f8f955e8538ada9428e9d1`;
do PDF completo, `e3e44d50561d6e7d88f1429bd3fe99c26dbe65ad066313f16e4f42fff7acae1f`). Documento público regulatório,
disponível em <http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=162174>.

As páginas foram separadas com `pdfseparate` e unidas com `pdfunite` (poppler), sem regravar o conteúdo de cada
página; o rodapé "PÁGINA: N de 90" de cada uma continua lá e é por ele que o leitor identifica a página. Por que
cada uma está aqui:

| Página | Conteúdo usado |
|---:|---|
| 22 | Relatório da Administração, p. 1: participação na Aegea (13,3% → 14,0%), valor líquido e valor da Itaúsa em 30/09, desconto de 17,9% |
| 29 | Relatório da Administração, p. 8: proventos recebidos (R$ 5.564 mi) e pagos (R$ 3.330 mi) no fluxo de caixa |
| 31 | Relatório da Administração, p. 10: soma das partes de 30/09 (gráfico sem texto; R$ 5.411 mi e R$ 822 mi da Aegea no texto) |
| 40 | Relatório da Administração, p. 19: efeito de R$ 275 mi da capitalização na equivalência da Aegea; NTS como ativo financeiro |
| 60 | nota 12.2, movimentação dos investimentos (tabela sem camada de texto) |
| 61 | notas da tabela 12.2: valor de mercado do Itaú com a IUPAR (R$ 183.118 mi) e o efeito da venda de aeroportos na Motiva |
| 62 | notas 12.2.1 e 12.2.3: aportes na Aegea (12,82% → 13,98%) e compras de Alpargatas (30,61%) |
| 63 | nota 12.3, reconciliação dos investimentos (tabela sem camada de texto) e a regra das preferenciais da Aegea |
| 65 | nota 12.4: participação total no Itaú Unibanco de 37,52% |

O PDF recortado tem 3,1 MB porque o gerador embute as fontes em cada página; regravar com Ghostscript reduziria só
20% e mudaria o texto extraído, por isso não foi feito.
