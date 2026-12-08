# Recortes dos arquivos de fatores externos

Recortes dos arquivos oficiais coletados em 07/12/2026, para os testes rodarem sem rede
([docs/fatores-externos.md](../../../../../docs/fatores-externos.md)). As linhas mantidas são cópias byte a byte do
original (mesma codificação e fim de linha), cabeçalho incluído.

| Arquivo | Origem e licença | SHA-256 do original | O que ficou |
|---|---|---|---|
| `oni.ascii.txt` | [NOAA CPC](https://www.cpc.ncep.noaa.gov/data/indices/oni.ascii.txt), domínio público ([aviso do NWS](https://www.weather.gov/disclaimer)) | `437ecb9a1775e8954a4cb88abbf52d6f436077b0e3799c637228d364768c14e8` | Cabeçalho e os 22 trimestres de DJF 2025 a SON 2026. |
| `RONI.ascii.txt` | [NOAA CPC](https://www.cpc.ncep.noaa.gov/data/indices/RONI.ascii.txt), domínio público | `76abd371c18128cdb89e3fd2111ab112d76b0272d0b02209d1afae39769de61c` | Mesma janela. |
| `enso-probabilidades.html` | [NOAA CPC, ENSO Probabilities](https://www.cpc.ncep.noaa.gov/products/analysis_monitoring/enso/roni/probabilities/), domínio público | `3a24d50993fa62ec36b9c4d14eacc0bf83795bd2261af1a4531e67b7763f7564` | Da linha "Issued November 2026" ao fim da tabela, sem o CSS e o JavaScript da página. |
| `CMO-Historical-Data-Monthly.xlsx` | Banco Mundial, Commodity Price Data (The Pink Sheet), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | `d7a0549513bec7dc4e3d86973f9ff723082cfd045b2c4a3283b6a4088ecc4e14` | Mesmo pacote, com a aba "Monthly Prices" só nas linhas 1 a 6 (título, data, nomes e unidades) e nos meses 2025M12 a 2026M11; a aba "Description" inteira; as outras abas vazias e sem desenhos, tabelas e configurações de impressão. |
| `anp-diesel-2026-11.csv` | ANP, Série Histórica de Preços de Combustíveis, arquivo mensal de diesel e GNV de nov/2026 ([`11-diesel-gnv.csv`](https://www.gov.br/anp/pt-br/centrais-de-conteudo/dados-abertos/arquivos/shpc/dsan/2026/11-diesel-gnv.csv)); dados abertos (Decreto 8.777/2016) | `3109f1555d2416191d0ebb4781c5dabece5eb40844b2ffe2781e70fa0033432a` | Cabeçalho, todas as linhas do AC e do AP (diesel S500, S10) e as duas linhas de Juiz de Fora (MG) com o complemento entre aspas e ponto e vírgula dentro. |
| `LevantamentoGraos.txt` | Conab, [Portal de Informações](https://portaldeinformacoes.conab.gov.br/download-arquivos.html), CC BY-ND 3.0 (recorte sem alteração de nenhum valor) | `e5490e4933fb768ac7c8721febe8fbd3ae077441d795294ad05c645a64bb7234` | Cabeçalho; soja e milho de MT e BA nos levantamentos 11 e 12 de 2025/26; milho 3ª safra de AC (zerado); trigo do PR de 2025 nos levantamentos 11 e 12. |
