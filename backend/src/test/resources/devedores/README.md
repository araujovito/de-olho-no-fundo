# Recortes do levantamento de devedores (dez/2026)

Recortes para os testes do dossiê de devedores ([docs/matriz-exposicao.md](../../../../../docs/matriz-exposicao.md)).
Os arquivos completos ficam fora do repositório (`~/Documents/de-olho-no-fundo-dados/devedores-2026-12/`).

| Arquivo | Origem | SHA-256 do original | O que ficou |
|---|---|---|---|
| `inventario.json` | Inventário de devedores do RURA11 montado a partir dos documentos do fundo no Fundos.NET (Relatório Gerencial de out/2026, id 1385016, pp. 11–12, com o histórico de dez/25 a out/26; CDAs; DF de 30/06/2026, id 1329258), gerado em 07/12/2026 | `582ad4af0ab93ff014bc9083ca1796180df0d64514cf61450df19ad8e2668ff4` | As entradas de 14 devedores (hohl, dacalda, agronorte, leal, comber, fiagroquatrogeracoes, copagri, nativa, solinftec, portalagro, terrafortecmaa, morroverde, alibem, solubio), sem alteração de valor; reformatado (indentação). Só empresas, cooperativas e fundos: nenhuma pessoa física no recorte versionado (a regra de pessoa física é testada com um devedor fictício). |
| `documentos.json` | Levantamento dos documentos de cada emissão no Fundos.NET (B3), com trechos literais, gerado em 07/12/2026 | `d6d3671807d07e95c8182db66748540fc876376e7599a7e261e3e86dc6cae529` | As entradas cujos códigos são desses devedores, mais Agrológica (código fora do inventário de out/26); `documentos_do_fundo` inteiro. Sem alteração de valor. |
| `1395253.xml` | Informe Mensal CRA, Fundos.NET id 1395253 (CRA02300LWZ, Höhl), competência 10/2026 | `193c3b8d78530527e51fd9198b6fe0c735595a1ae6451a7381e82c75eaa8b83c` | Arquivo inteiro. |
| `1394661.xml` | Informe Mensal CRA, id 1394661 (CRA02200AYH, Dacalda), 10/2026 | `43f4c98c2a129178bcaa8f3f611e2c34908506df21b56ad378923cf15a6faf2a` | Inteiro. |
| `1394582.xml` | Informe Mensal CRA, id 1394582 (CRA0230060P e CRA0230060Q, Agro Norte), 10/2026 | `268f7fd41c5ccb3aa727792b08210ce2e2dc0eae2110f87580e455a4dfd5cfac` | Inteiro. |
| `1396708.xml` | Informe Mensal CRA, id 1396708 (CRA022007KK, Copagri), 10/2026 | `51d4d20705dd3b8fc463e30212140c6805e664c7c1b13ba4bce80e18db7a1883` | Inteiro. |
| `1392762.xml` | Informe Mensal CRA, id 1392762 (CRA022008C4, Nativa Agrícola), 10/2026 | `678cebc86c9c7de2efc199effb7f9404d85cf2bd9dc98638eb6dff3bef51219f` | Inteiro. |
| `1392260.xml` | Informe Mensal CRA, id 1392260 (CRA02300A6P, Morro Verde), 10/2026 | `ec22e337533faeaffad731d99042905b44bea1c2dcd9423e48188077209d74d9` | Inteiro. |
| `1395177.xml` | Informe Mensal CRA, id 1395177 (CRA024003EA, Terra Forte), 10/2026 | `cabae1fa4f078db15c53200e26aa6757837cf66aa5318616b14f8a6d51e43abe` | Inteiro. |
| `1391220.xml` | Informe Mensal CRA, id 1391220 (CRA02300GTM, Portal Agro), 09/2026 | `d043cfbc1891f5a883e0bba6f941653e85323c0aa00ca7be159271efd7e6ccf4` | Inteiro. |

Os Informes Mensais são documentos públicos entregues pelas securitizadoras ao Fundos.NET
([condições de uso registradas em docs/fontes.md](../../../../../docs/fontes.md)). O Informe da Solubio (1395164)
ficou de fora de propósito: o teste confere a leitura sem o XML (a situação sai do JSON, com a nota).
