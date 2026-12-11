# Recorte do FRE da CVM para a fase I1 (cadeia societária)

Contém dados do [Portal de Dados Abertos da CVM](https://dados.cvm.gov.br/), disponibilizados sob a
[Open Database License (ODbL) 1.0](https://opendatacommons.org/licenses/odbl/1-0/)
([resumo](https://opendatacommons.org/licenses/odbl/summary/)). Conjunto: `CIA_ABERTA/DOC/FRE`
(Formulário de Referência). Este recorte é uma base derivada e segue sob a mesma licença.

Os arquivos completos não ficam no Git. Os ZIPs foram coletados em 10/12/2026
(`~/Documents/de-olho-no-fundo-dados/cvm-cia/COLETA-2026-12-10.txt`):

| ZIP | SHA-256 do original |
|---|---|
| `fre_cia_aberta_2023.zip` | `d55b7a95a7e43ed8cf7f92699135d18392d261ee11f5e94b03b82376226de02d` |
| `fre_cia_aberta_2024.zip` | `73fb6fe5a3a98c92e883f60ee2331bf7da3d557ee289e769fe9e1cbadd444a7e` |
| `fre_cia_aberta_2025.zip` | `76c81b38546b4f37444c2afe15a35aa6e1b801c99bdc742784e93f3f586fe238` |
| `fre_cia_aberta_2026.zip` | `7341c6db7d973fe4fc626f4695351d2487001a0961869f44bf17a26ffb1a8431` |

De cada ano ficaram o índice (`fre_cia_aberta_AAAA.csv`) e as cinco tabelas usadas (`participacao_sociedade`,
`posicao_acionaria`, `capital_social`, `capital_social_classe_acao`, `distribuicao_capital`), com o cabeçalho, em
latin-1, `;` e CRLF, como no original. Linhas mantidas:

- **2023 a 2025:** só a Itaúsa (61.532.644/0001-15), para o histórico das participações entre versões (a Aegea vai de
  12,88% a 12,82%; o Itaú Unibanco passa de 19,83% para 37,40%).
- **2026:** a Itaúsa e as investidas que entregam FRE (Itaú Unibanco, Aegea, Motiva, Alpargatas, Dexco e NTS), mais a
  B3 (duas entregas diferentes na versão 1 do índice), a Bemobi (declara participação nela mesma, caso de recusa da
  cadeia) e o Banrisul (capital com classes preferenciais PNA e PNB).

**O que foi alterado, e só isto:** nas linhas de `posicao_acionaria` de pessoa física (`Tipo_Pessoa_* = PF`, no
acionista, no acionista relacionado e no representante legal), o nome virou `PESSOA FISICA NNN` e o CPF virou um CPF
fictício com dígitos verificadores válidos (`900.000.NNN-DD`), com a mesma troca em todas as linhas da mesma pessoa.
O recorte é público e o projeto não guarda CPF nem nome de pessoa física (docs/ROTEIRO-itausa.md, seção 1). Os
testes conferem que nenhum desses CPFs fictícios nem nomes trocados chega ao banco ou à API. Todas as outras colunas
e linhas são cópia byte a byte do original.

Os números de linha citados pelos testes e pelas amostras do frontend são os deste recorte, não os do arquivo da CVM,
e o SHA-256 que as amostras citam é o do ZIP montado com o recorte.
