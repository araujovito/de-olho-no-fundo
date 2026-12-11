# Recorte da fase I2 (demonstrações completas da camada funda Itaúsa)

Contém dados do [Portal de Dados Abertos da CVM](https://dados.cvm.gov.br/), disponibilizados sob a
[Open Database License (ODbL) 1.0](https://opendatacommons.org/licenses/odbl/1-0/)
([resumo](https://opendatacommons.org/licenses/odbl/summary/)). Conjuntos: `CIA_ABERTA/CAD`, `CIA_ABERTA/DOC/DFP`,
`CIA_ABERTA/DOC/ITR` e `CIA_ABERTA/DOC/FRE`.

Os arquivos completos não ficam no Git. Os recortes abaixo, dos arquivos coletados em 10/12/2026 (SHA-256 em
`COLETA-2026-12-10.txt`, fora do repositório), têm as linhas copiadas byte a byte (latin-1, `;`, quebra de linha
original), cabeçalho incluído, salvo onde a tabela diz outra coisa. Os números de linha citados pelos testes são os
deste recorte, não os do arquivo da CVM.

| Arquivo | Origem | SHA-256 do original | O que ficou |
|---|---|---|---|
| `fre_cia_aberta_2026.csv` | `fre_cia_aberta_2026.zip` | `7341c6db7d973fe4fc626f4695351d2487001a0961869f44bf17a26ffb1a8431` | As duas linhas da Itaúsa no índice (FRE 2026 v1, doc. 158624, e v2, doc. 159348). |
| `fre_cia_aberta_participacao_sociedade_2026.csv` | idem | idem | As 11 participações declaradas pela Itaúsa no FRE 2026 v2. |
| `cad_cia_aberta_camada_funda.csv` | `cad_cia_aberta.csv` | `0aa3e3ee51068406686160681762de63421d304ae53bfb7e985ac0044f14de80` | **Só oito colunas** (`CNPJ_CIA`, `DENOM_SOCIAL`, `DT_CANCEL`, `MOTIVO_CANCEL`, `SIT`, `CD_CVM`, `TP_MERC`, `CATEG_REG`), das linhas dos CNPJs da tabela do roteiro que aparecem no cadastro. Endereço, telefone, e-mail e o nome do responsável ficaram de fora, e a quebra de linha passou a ser CRLF. |
| `dfp_cia_aberta_2024.csv` e `dfp_cia_aberta_{8 demonstrações}_{con,ind}_2024.csv` | `dfp_cia_aberta_2024.zip` | `ddf81280f2d6e9b1090121ba41b695cd2dd1f87ce5d1a28d58969fd36d2e8c76` | Índice: Aegea (v1 a v3) e Itaúsa (v1 e v2). Demonstrações: todas as linhas da DRE consolidada da Aegea (DFP 2024 v3, `ÚLTIMO` e `PENÚLTIMO`); os outros 15 CSVs só com o cabeçalho. |
| `dfp_cia_aberta_2025.csv` e os 16 CSVs de 2025 | `dfp_cia_aberta_2025.zip` | `d8624b54b2ab2f4963b3b3f3ddc8b159b4e5c9216d9788f711148c8570da31f8` | Índice: Aegea (v1 e v2) e Itaúsa. Demonstrações: todas as linhas da DRE consolidada da Aegea (DFP 2025 v2); os outros só com o cabeçalho. |
| `itr_cia_aberta_2026.csv` e os 16 CSVs de 2026 | `itr_cia_aberta_2026.zip` | `0722205f10db5bb9017ac844dcfb09ab1a3811f957ed62d678750f00807bd500` | Índice: as quatro linhas da Itaúsa (30/06/2026 tem v1 e v2). Demonstrações: todas as linhas da DRE individual da Itaúsa nos três ITR de 2026; DMPL individual e BPA individual do ITR de 30/09/2026; os outros só com o cabeçalho. |

O BPA consolidado da Itaúsa, por exemplo, fica vazio de propósito: o teste confere que demonstração sem publicação
aparece como "não localizado", e não como zero.
