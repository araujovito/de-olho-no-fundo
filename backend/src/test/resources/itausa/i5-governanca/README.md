# Recorte dos dados abertos da CVM para a governança da Itaúsa (fase I5)

Contém dados do [Portal de Dados Abertos da CVM](https://dados.cvm.gov.br/), disponibilizados sob a
[Open Database License (ODbL) 1.0](https://opendatacommons.org/licenses/odbl/1-0/)
([resumo](https://opendatacommons.org/licenses/odbl/summary/)). Conjuntos: `CIA_ABERTA/DOC/FRE`, `CIA_ABERTA/DOC/FCA`,
`CIA_ABERTA/DOC/CGVN`, `CIA_ABERTA/DOC/VLMO` e `CIA_ABERTA/EVENTOS/RECOMPRA_ACOES`.

Os arquivos completos não ficam no Git. Este diretório tem recortes dos arquivos coletados em 10/12/2026, com as linhas
copiadas byte a byte (latin-1, `;`, CRLF), cabeçalho incluído. As linhas escolhidas são as da Itaúsa
(61.532.644/0001-15) e da Dexco (97.837.181/0001-47), mais uma linha de outra companhia por arquivo, para conferir o
filtro. Nenhuma linha escolhida tem CPF; as colunas de CPF do auditor vêm vazias.

**Única alteração em relação ao arquivo da CVM (revisão de 10/12/2026):** na linha da Dexco em que a parte relacionada
são duas pessoas físicas (linha 50 do recorte de 2026 e linha 2 do de 2023), os dois nomes foram trocados por
`PESSOA FISICA 001 e PESSOA FISICA 002`, no mesmo padrão do recorte da fase I1. O projeto não guarda nome de pessoa
física (docs/ROTEIRO-itausa.md, seção 1). O pseudônimo não tem marca de pessoa jurídica, então o teste de omissão
continua valendo. Todas as outras linhas seguem byte a byte.

| Arquivo | ZIP de origem | SHA-256 do ZIP | O que ficou |
|---|---|---|---|
| `fre_cia_aberta_2026.csv` | `fre_cia_aberta_2026.zip` | `7341c6db7d973fe4fc626f4695351d2487001a0961869f44bf17a26ffb1a8431` | Índice: as 2 versões da Itaúsa e as 3 da Dexco, mais 1 linha de outra companhia. |
| `fre_cia_aberta_transacao_parte_relacionada_2026.csv` | idem | idem | As 30 transações da Itaúsa (versão 2) e as 18 da Dexco (versão 3), entre elas a linha com dois nomes de pessoas físicas como parte relacionada; mais 1 linha de outra companhia. |
| `fre_cia_aberta_remuneracao_total_orgao_2026.csv` | idem | idem | 12 linhas da Itaúsa (três órgãos em quatro exercícios), 12 da Dexco e 1 de outra companhia. |
| `fre_cia_aberta_auditor_2026.csv` | idem | idem | 1 linha da Itaúsa, 2 da Dexco e 1 de outra companhia. |
| `fre_cia_aberta_transacao_parte_relacionada_2023.csv` | `fre_cia_aberta_2023.zip` | `d55b7a95a7e43ed8cf7f92699135d18392d261ee11f5e94b03b82376226de02d` | Só a linha da Dexco em que a parte relacionada são duas pessoas físicas e o campo `Tipo_Pessoa` veio "PJ". |
| `fca_cia_aberta_2026.csv`, `fca_cia_aberta_valor_mobiliario_2026.csv` | `fca_cia_aberta_2026.zip` | `62c72d77c41612eacf8bab2efffd1d1122a4386617d7158787c33cb838e49bc5` | Índice e valores mobiliários (ITSA3, ITSA4, DXCO3, debêntures, nota comercial). |
| `cgvn_cia_aberta_2026.csv`, `cgvn_cia_aberta_praticas_2026.csv` | `cgvn_cia_aberta_2026.zip` | `0276cf4d54bad69567cd1e510adb7d7adf780e28041443518f3349bccb3e7aee` | Índice e as 54 práticas de cada uma. |
| `vlmo_cia_aberta_2026.csv`, `vlmo_cia_aberta_con_2026.csv` | `vlmo_cia_aberta_2026.zip` | `a9f653ebe61794a567ad248f7dc50121873e6631c0c61de60d685a4a9a35602e` | Índice (10 meses da Itaúsa, 11 entregas da Dexco) e o consolidado das duas (246 e 361 linhas). Mais as 2 linhas do índice e as 5 do consolidado de outra companhia (07.857.093/0001-14) que tem duas entregas com a mesma versão em 01/2026, para a recusa. |
| `cia_aberta_recompra_acoes.csv`, `cia_aberta_recompra_acoes_quantidades.csv`, `cia_aberta_recompra_acoes_intermediarios.csv` | `cia_aberta_recompra_acoes.zip` | `61cedaf0beaddce45bed4c6876cbd2177c69cf768db07af958c8677135f9c6cf` | Os programas da Itaúsa e da Dexco e o primeiro do arquivo (de outra companhia), com as quantidades desses programas. Do arquivo de intermediários, só o cabeçalho (não é lido). |

Os números de linha citados pelos testes são os deste recorte, não os do arquivo da CVM. O SHA-256 que as amostras do
frontend citam é o do ZIP montado com este recorte nos testes, não o do arquivo completo.
