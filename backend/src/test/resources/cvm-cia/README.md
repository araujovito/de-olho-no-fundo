# Recorte dos dados abertos de companhias da CVM

Contém dados do [Portal de Dados Abertos da CVM](https://dados.cvm.gov.br/), disponibilizados sob a
[Open Database License (ODbL) 1.0](https://opendatacommons.org/licenses/odbl/1-0/)
([resumo](https://opendatacommons.org/licenses/odbl/summary/)). Conjuntos: `CIA_ABERTA/CAD` e `CIA_ABERTA/DOC/DFP`.

Os arquivos completos não ficam no Git. Este diretório tem recortes, coletados em 06/12/2026, com as linhas copiadas
byte a byte (latin-1, `;`, CRLF), cabeçalho incluído:

| Arquivo | Origem | SHA-256 do original | O que ficou |
|---|---|---|---|
| `cad_cia_aberta.csv` | `CIA_ABERTA/CAD/DADOS/cad_cia_aberta.csv` | `0aa3e3ee51068406686160681762de63421d304ae53bfb7e985ac0044f14de80` | Todas as linhas de 11 CNPJs: 7 que satisfazem o critério do universo (algumas com a linha de balcão ao lado) e 4 que não satisfazem (categoria B com aspas no endereço, sem tipo de mercado, registro cancelado). |
| `dfp_cia_aberta_2025.csv` e `dfp_cia_aberta_{BPA,BPP,DRE}_{con,ind}_2025.csv` | `dfp_cia_aberta_2025.zip` | `d8624b54b2ab2f4963b3b3f3ddc8b159b4e5c9216d9788f711148c8570da31f8` | Petrobras (consolidado, plano de empresas), Bradesco (instituição financeira), IRB (seguradora), TIM (consolidado entregue zerado) e Belora (só individual, escala UNIDADE): contas até o nível 3 do exercício `ÚLTIMO`, mais as linhas `PENÚLTIMO` da conta 1 da Petrobras. No BPA consolidado, as duas linhas da BRF com aspas soltas na descrição. No índice, também as duas linhas do Banco Votorantim (fora do universo) com a mesma versão. |
| `dfp_cia_aberta_2024.csv` e `dfp_cia_aberta_{BPA,BPP,DRE}_{con,ind}_2024.csv` | `dfp_cia_aberta_2024.zip` | `ddf81280f2d6e9b1090121ba41b695cd2dd1f87ce5d1a28d58969fd36d2e8c76` | Petrobras e Banese (plano antigo de instituição financeira, com "Disponibilidades" no lugar de "Caixa e Equivalentes de Caixa"), com o mesmo filtro. |

Os números de linha citados pelos testes são os deste recorte, não os do arquivo da CVM.
