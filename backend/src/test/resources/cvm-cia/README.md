# Recorte dos dados abertos de companhias da CVM

Contém dados do [Portal de Dados Abertos da CVM](https://dados.cvm.gov.br/), disponibilizados sob a
[Open Database License (ODbL) 1.0](https://opendatacommons.org/licenses/odbl/1-0/)
([resumo](https://opendatacommons.org/licenses/odbl/summary/)). Conjuntos: `CIA_ABERTA/CAD`, `CIA_ABERTA/DOC/DFP`, `CIA_ABERTA/DOC/ITR` e `CIA_ABERTA/DOC/IPE`.

Os arquivos completos não ficam no Git. Este diretório tem recortes, coletados em 06/12/2026, com as linhas copiadas
byte a byte (latin-1, `;`, CRLF), cabeçalho incluído:

| Arquivo | Origem | SHA-256 do original | O que ficou |
|---|---|---|---|
| `cad_cia_aberta.csv` | `CIA_ABERTA/CAD/DADOS/cad_cia_aberta.csv` | `0aa3e3ee51068406686160681762de63421d304ae53bfb7e985ac0044f14de80` | Todas as linhas de 11 CNPJs: 7 que satisfazem o critério do universo (algumas com a linha de balcão ao lado) e 4 que não satisfazem (categoria B com aspas no endereço, sem tipo de mercado, registro cancelado). |
| `dfp_cia_aberta_2025.csv` e `dfp_cia_aberta_{BPA,BPP,DRE}_{con,ind}_2025.csv` | `dfp_cia_aberta_2025.zip` | `d8624b54b2ab2f4963b3b3f3ddc8b159b4e5c9216d9788f711148c8570da31f8` | Petrobras (consolidado, plano de empresas), Bradesco (instituição financeira), IRB (seguradora), TIM (consolidado entregue zerado) e Belora (só individual, escala UNIDADE): contas até o nível 3 do exercício `ÚLTIMO`, mais as linhas `PENÚLTIMO` da conta 1 da Petrobras. No BPA consolidado, as duas linhas da BRF com aspas soltas na descrição. No índice, também as duas linhas do Banco Votorantim (fora do universo) com a mesma versão. |
| `dfp_cia_aberta_2024.csv` e `dfp_cia_aberta_{BPA,BPP,DRE}_{con,ind}_2024.csv` | `dfp_cia_aberta_2024.zip` | `ddf81280f2d6e9b1090121ba41b695cd2dd1f87ce5d1a28d58969fd36d2e8c76` | Petrobras e Banese (plano antigo de instituição financeira, com "Disponibilidades" no lugar de "Caixa e Equivalentes de Caixa"), com o mesmo filtro. |
| `itr_cia_aberta_2025.csv` e `itr_cia_aberta_{BPA,BPP,DRE}_{con,ind}_2025.csv` | `itr_cia_aberta_2025.zip` | `6df2922b90783a5e65314c3e48f3acde34564854f050ea7dd0433bffb0a99f1b` | Índice: todas as linhas de Petrobras, Bradesco e TIM (a Petrobras tem duas versões do ITR de 30/06/2025). Demonstrações: Petrobras nos três trimestres (consolidado e individual), Bradesco (instituição financeira) e TIM (sem demonstração consolidada) no de 30/09/2025; contas até o nível 3 do `ÚLTIMO`, com os dois períodos da DRE (três meses e acumulado), mais as linhas `PENÚLTIMO` das contas 1 e 3.01 e a conta 3.01.01 (nível 4) da Petrobras, para os filtros. |
| `ipe_cia_aberta_2025.csv` | `ipe_cia_aberta_2025.zip` | `6a52c8b107a54ee6f96b58656667f659158d37461bdea392167b3ccc82975cf7` | 18 linhas: fatos relevantes e comunicados de Petrobras (dois documentos no mesmo protocolo, um sem assunto, reapresentações na versão 2), Bradesco e TIM (entrega um dia antes da data de referência informada); um aviso aos debenturistas da Petrobras (outra categoria); e, fora do universo do recorte, um fato relevante do BRB e um comunicado da Bemobi com aspas no assunto. |

Os números de linha citados pelos testes são os deste recorte, não os do arquivo da CVM.
