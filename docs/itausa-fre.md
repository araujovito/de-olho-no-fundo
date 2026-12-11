# Itaúsa, fase I1: cadeia societária pelo FRE

Atualizado em 10/12/2026. Entrega da fase I1 de [ROTEIRO-itausa.md](ROTEIRO-itausa.md): as participações que cada
companhia declara no Formulário de Referência (FRE) da CVM, a posição acionária sem dado pessoal, o capital social e a
cadeia direta e indireta, com a participação efetiva calculada. Cada número sai com arquivo, linha, versão, documento,
data de entrega, SHA-256 do ZIP e link do documento na CVM.

- Código das regras (sem Spring, banco nem HTTP; no PITest): `backend/src/main/java/br/dev/deolho/fundo/companhia/societario/`
  (`LeitorFre`, `TipoAcionista`, `AgregacaoPessoasFisicas`, `MontagemFre`, `CamadaFunda`, `CadeiaSocietaria`).
- Na raiz: `FreCvm` (ZIP e decodificação), `FreSocietario` (gravação), `FreServido`, `ParticipacoesServidas` e
  `ControleServido` (consultas), `SocietarioController` (API) e `ImportarFreSocietario` (importador). Tabelas:
  `V21__fre_cadeia_societaria.sql`.
- Importação: `./scripts/importar-itausa-fre.sh` (FRE de 2023 a 2026; `./scripts/importar-itausa-fre.sh 2026` para um
  ano; com `FUNDO_CVM_CIA_DADOS` apontando para o diretório dos ZIPs, não vai à rede). O universo de bolsa vem do
  cadastro já importado por `./scripts/importar-companhias.sh`. Rodar de novo não grava nada em dobro.

## Fonte e licença

[`CIA_ABERTA/DOC/FRE`](https://dados.cvm.gov.br/dataset/cia_aberta-doc-fre), licença ODbL (a mesma atribuição de
[fontes.md](fontes.md)). Arquivos coletados em 10/12/2026 e guardados fora do Git:

| Arquivo | SHA-256 |
|---|---|
| `fre_cia_aberta_2023.zip` | `d55b7a95a7e43ed8cf7f92699135d18392d261ee11f5e94b03b82376226de02d` |
| `fre_cia_aberta_2024.zip` | `73fb6fe5a3a98c92e883f60ee2331bf7da3d557ee289e769fe9e1cbadd444a7e` |
| `fre_cia_aberta_2025.zip` | `76c81b38546b4f37444c2afe15a35aa6e1b801c99bdc742784e93f3f586fe238` |
| `fre_cia_aberta_2026.zip` | `7341c6db7d973fe4fc626f4695351d2487001a0961869f44bf17a26ffb1a8431` |

Cada ZIP tem 38 CSVs (`;`, latin-1, CRLF). A fase usa o índice (`fre_cia_aberta_AAAA.csv`) e cinco tabelas:
`participacao_sociedade`, `posicao_acionaria`, `capital_social`, `capital_social_classe_acao` e `distribuicao_capital`.
O recorte usado nos testes está em `backend/src/test/resources/itausa/i1-fre/`, com a atribuição e o que foi alterado
no README de lá.

## Quem entra

- **Universo:** as companhias do universo de bolsa ([companhias.md](companhias.md)).
- **Camada funda Itaúsa:** a Itaúsa e cada sociedade com CNPJ em que ela declara participação no FRE do mesmo ano
  (`CamadaFunda`). É o que traz a Aegea (balcão) e a NTS (categoria B), que estão fora do universo. IUPAR, Copa Energia,
  Águas do Rio e Itautec não entregaram FRE de 2023 a 2026; a ITH Zux Cayman não tem CNPJ.

Nos arquivos completos de 2023 a 2026 (`FreDocumentosOficiaisIT`, 10/12/2026), com o universo de 307 companhias:

| Ano | Entregas no índice | Documentos com conteúdo | Recusados |
|---|---:|---:|---:|
| 2023 | 3.087 | 303 | 0 |
| 2024 | 3.066 | 309 | 0 |
| 2025 | 3.021 | 308 | 0 |
| 2026 | 1.621 | 305 | 0 |

São 1.225 documentos: 1.197 só do universo, 20 do universo e da camada funda (Itaúsa, Itaú Unibanco, Motiva,
Alpargatas e Dexco, nos quatro anos) e 8 só da camada funda (Aegea e NTS).

## Versões

O índice lista todas as versões entregues; as tabelas trazem só a mais recente de cada companhia e ano. Por isso:

- cada versão do índice vira uma entrega (`fre_entrega`), com data e link, e nada é apagado;
- uma versão só tem conteúdo (`fre_documento` e as tabelas) se estava nas tabelas quando foi lida; as anteriores
  aparecem na API com `comConteudo: false`;
- a chave é o `ID_Documento`, não a versão: no índice de 2026, B3 e Energisa Minas Rio têm dois documentos diferentes
  na versão 1;
- a **versão vigente** é a última com conteúdo, por data de referência, versão, data de entrega e documento;
- reimportar o mesmo documento com o mesmo conteúdo não grava nada; com conteúdo diferente, a importação falha sem
  sobrescrever (resumo SHA-256 do conteúdo, sem arquivo nem linha, porque a CVM regera o ZIP).

A `Data_Referencia` do FRE é o fim do exercício (31/12/2026 num FRE entregue em julho de 2026). A data que diz quando a
companhia declarou é a de entrega, e é ela que a API mostra junto de cada percentual.

## Pessoas físicas e CPF

A posição acionária da CVM identifica pessoas físicas com nome e CPF, inclusive na composição de acionistas pessoa
jurídica (até a pessoa física final). Regra (`TipoAcionista` e `AgregacaoPessoasFisicas`):

1. É tratada como pessoa física a linha com `Tipo_Pessoa_Acionista = PF`, ou com documento de 11 dígitos, ou com algo
   no formato de CPF no nome, mesmo que o tipo diga outra coisa. Na dúvida, agrega-se.
2. Nome, CPF, nacionalidade, UF, representante legal e datas da pessoa física não são copiados nem para o objeto lido.
3. As pessoas físicas de um mesmo nível (acionistas diretos da companhia, ou a composição de um acionista pessoa
   jurídica) viram uma linha só: quantidade de pessoas, soma das ações e dos percentuais de ordinárias, preferenciais e
   total, quantas são controladoras e quantas participam de acordo de acionistas. Se uma pessoa não informou um
   número, a soma fica nula.
4. O que está abaixo de uma pessoa física (a composição dela) é descartado e só contado: 129 linhas nos quatro anos.
5. Sem tipo, só "Ações Tesouraria" e "Outros" são aceitos; outra coisa recusa o documento. A mensagem de recusa nunca
   repete o valor lido.
6. O banco também barra: o agregado não tem nome nem identificador, e um nome no formato de CPF viola um `CHECK`.

Nos quatro anos: 4.492 linhas de pessoas físicas somadas, cobrindo 18.950 linhas de pessoas; 11.461 pessoas
jurídicas pelo nome. A varredura do banco (todas as colunas de todas as tabelas `fre_*`) e das três rotas da camada
funda não encontrou nenhum CPF formatado nem nenhum dos 3.554 CPFs distintos dos arquivos originais.

## Cadeia direta e indireta

`CadeiaSocietaria`, regra pura:

- **Direta:** o percentual que a companhia declara no FRE dela (`Participacao_Emissor`).
- **Indireta:** o produto dos percentuais ao longo do caminho, rotulado **cálculo**. O produto é exato, sem
  arredondar: 66,53% × 26,346% = 17,5279938%.
- **De onde vem cada ligação:** uma sociedade com FRE é seguida pelo FRE vigente dela (`participacao-declarada`); uma
  sociedade sem FRE (a IUPAR) é seguida pela posição acionária que as investidas informam, onde ela aparece como
  acionista direto (`posicao-acionaria-da-investida`, percentual do total de ações). É assim que a cadeia faz Itaúsa →
  IUPAR → Itaú Unibanco: a IUPAR não entrega FRE, e o Itaú Unibanco informa que ela tem 26,346% do total.
- **Direta e indiretas não se somam.** Uma sociedade alcançada por mais de um caminho aparece em cada um, e o resumo
  por sociedade (`porSociedade`) lista a direta e as indiretas separadas. Motivo: o percentual declarado pode já
  incluir a parte indireta (ver Itaú Unibanco abaixo).
- **Primeiro elo de uma sociedade sobreposta.** Quando uma sociedade de nível 1 também aparece mais abaixo (o Itaú
  Unibanco, direto e pela IUPAR), os caminhos que descem por ela usam como primeiro elo a posição direta que ela
  informa no FRE dela (19,975%), e não o declarado pela Itaúsa (37,52%, que já é o total). Antes da revisão de
  10/12/2026 o declarado entrava nos dois lugares, e um neto do Itaú somava cerca de 55% pelos dois caminhos, contra
  37,52% na nota 12.4 do ITR 3T26. Sem posição direta conhecida, o caminho fica com o declarado e com
  `primeiroElo = declarado-sobreposto`. Cada indireta traz `primeiroElo` e, quando não é `declarado`, uma `observacao`.
- **Recusas, listadas e não seguidas:** participação da sociedade nela mesma (`AUTO_PARTICIPACAO`), sociedade que já
  está no caminho (`CICLO`) e percentual fora de 0 a 100 (`PERCENTUAL_FORA_DO_INTERVALO`). Percentual ausente não vira
  zero: o nó entra com a efetiva nula.
- **Limites:** profundidade de 1 a 5 (padrão 3) e 5.000 nós; o que passa é marcado (`temMais`, `truncada`).
- **Teste de propriedade** (jqwik, grafos gerados com ciclos, autoparticipação e percentuais ausentes ou inválidos): a
  efetiva fica sempre entre 0 e 100, nunca cresce ao descer um nível, nenhum caminho repete sociedade, e toda ligação
  de um nó expandido vira filho ou recusa.

Nos arquivos de 2026 há três companhias que declaram participação nelas mesmas (Bemobi, OSX Brasil e Direcional, essa
com 70%); na Bemobi, é uma controlada no exterior lançada com o CNPJ da própria Bemobi. A cadeia mostra a recusa.

## Itaúsa: as 11 sociedades (FRE versão 2, doc. 159348, entregue em 03/07/2026)

| Sociedade | CNPJ | % no FRE |
|---|---|---:|
| Itaú Unibanco Holding | 60.872.504/0001-23 | 37,52 |
| IUPAR | 04.676.564/0001-08 | 66,53 |
| Aegea | 08.827.501/0001-58 | 13,27 |
| Motiva | 02.846.056/0001-97 | 10,38 |
| Alpargatas | 61.079.117/0001-05 | 30,16 |
| Dexco | 97.837.181/0001-47 | 37,75 |
| NTS | 04.992.714/0001-84 | 8,50 |
| Copa Energia | 03.237.583/0001-67 | 48,93 |
| Águas do Rio Investimentos | 50.875.903/0001-94 | 2,56 |
| Itautec | 54.526.082/0001-31 | 100,00 |
| ITH Zux Cayman | sem CNPJ (`00000000000000`) | 100,00 |

Os percentuais conferem com a tabela da seção 0 do roteiro.

### Histórico (versão com conteúdo de cada ano)

| Sociedade | 2023 (v6, 17/05/2024) | 2024 (v8, 12/05/2025) | 2025 (v6, 12/05/2026) | 2026 (v2, 03/07/2026) |
|---|---:|---:|---:|---:|
| Aegea | 12,88 | 12,82 | 12,82 | 13,27 |
| Itaú Unibanco | 19,83 | 19,83 | 37,40 | 37,52 |
| Águas do Rio | 4,08 | 3,10 | 2,56 | 2,56 |
| Alpargatas | 29,53 | 29,45 | 29,41 | 30,16 |
| Dexco | 37,85 | 37,84 | 37,75 | 37,75 |
| Motiva (CCR S.A. até 2024) | 10,35 | 10,38 | 10,38 | 10,38 |
| IUPAR, Copa, NTS, Itautec, ITH Zux | sem mudança | | | |

## Divergências encontradas (dado, não correção)

1. **Itaú Unibanco, base do percentual.** Nos FRE de 2023 e 2024 a Itaúsa declara 19,83%, próximo da posição direta
   que o Itaú informa (19,829% no FRE de 2023 do Itaú). A partir do FRE de 2025 declara 37,40% e depois 37,52%. O FRE
   do Itaú de 03/11/2026 informa 19,975% de posição direta da Itaúsa e 26,346% da IUPAR, da qual a Itaúsa tem 66,532%.
   Direta mais indireta via IUPAR dá 37,5029938% (cálculo). O FRE não tem campo que diga se o percentual declarado é
   direto ou total. A API mostra os três números e a observação, sem somar o declarado à indireta.
2. **Aegea, datas diferentes.** A Itaúsa declara 13,27% (03/07/2026); a Aegea informa 13,981% de posição direta da
   Itaúsa (FRE de 17/11/2026). O roteiro já registra o 14,0% do relatório do 3T26, depois do aporte de agosto; a
   conciliação com o RI é da fase I3.
3. **Demais investidas com FRE:** Alpargatas 30,16% declarado × 30,442% na posição da investida (26/11/2026); Dexco
   37,75% × 37,279% (23/11/2026); Motiva 10,38% × 9,363% do total (13/11/2026; nas ordinárias, 10,33%). Na NTS os dois
   números coincidem (8,50%).
4. **Roteiro × arquivos:** a tabela da seção 0 lista Aegea e NTS só com DFP, ITR e IPE; as duas entregam FRE nos quatro
   anos e entram pela camada funda. IUPAR, Águas do Rio e Itautec ("a conferir" no roteiro) não têm FRE de 2023 a 2026
   nos dados abertos; o campo `Possui_Registro_CVM` vem vazio nas 11 linhas da Itaúsa.

## API

Mesmo formato de número da camada larga: `{ valor, unidade, estado, origem, formula }`, com `estado` em `informado`,
`calculado` ou `nao-localizado` (valor nulo; ausente nunca vira zero). `origem` traz `arquivo`, `linha` (e `linhas`
numa soma de pessoas físicas), `versao`, `documento`, `entregaEm`, `sha256` (do ZIP) e `url` (documento na CVM); o
endereço do ZIP e a data da coleta estão na versão (`vigente.fonte`, `vigente.coletadoEm`). CNPJ inválido: 400; sem
FRE importado: 404.

| Rota | Conteúdo |
|---|---|
| `GET /api/companhias/{cnpj}/participacoes` | `vigente`, `participacoes` (da vigente), `versoes` (todas, com `comConteudo`) e `historico` por sociedade (`pontos` por versão e `mudou`) |
| `GET /api/companhias/{cnpj}/cadeia?profundidade=3` | `metodo`, árvore `participacoes` (`relacao` direta ou indireta, `fonte`, `percentual`, `efetiva` calculada na indireta), `porSociedade` (`direta`, `diretaNaPosicaoDaInvestida`, `indiretas` com o caminho, `primeiroElo` e `observacao`, `conferencia` e `observacao`), `recusas`, `truncada` |
| `GET /api/companhias/{cnpj}/controle` | `acionistas` (árvore: `pj` pelo nome e CNPJ, `pessoas-fisicas` somadas, `outros`, `tesouraria`; ações e percentual de ordinárias, preferenciais e total), `capitalSocial` com classes preferenciais, `distribuicao`, `versoes` e `historico` dos acionistas diretos |

Amostras geradas pela API sobre o recorte (`FreSocietarioApiIT`): `frontend/scripts/amostras/itausa-i1-fre-61532644000115.json`
(Itaúsa) e `itausa-i1-fre-60872504000123.json` (Itaú Unibanco), cada uma com as três respostas. O SHA-256 citado nelas
é o do ZIP montado com o recorte.

## Testes

- `LeitorFreTest`, `LeitorFreTabelasTest`, `CadeiaSocietariaTest`, `CadeiaSocietariaPropriedadesTest`: regras puras
  (PITest no pacote: 161 de 165 mutantes mortos, 98%).
- `FreSocietarioApiIT`: o recorte real de 2023 a 2026; as 11 sociedades com versão e data; o histórico da Aegea; a
  cadeia Itaúsa → IUPAR → Itaú e Itaúsa → Aegea → Águas do Rio; a recusa da Bemobi; a varredura da API e do banco
  atrás dos CPFs e nomes fictícios do recorte; reimportação sem duplicar e com conflito; o importador.
- `FreDocumentosOficiaisIT`: só com `CVM_CIA_DADOS` apontando para os arquivos completos; importa os quatro anos,
  confere o aceite, varre banco e API atrás dos CPFs dos arquivos originais e grava `target/fre-oficial/relatorio.txt`,
  de onde saem os números desta página.

## Fora desta fase

- `posicao_acionaria_classe_acao` e `distribuicao_capital_classe_acao` (classes preferenciais por acionista) não foram
  importadas; as classes aparecem só no capital social.
- Partes relacionadas, remuneração, administradores e auditor do FRE ficam para a fase I5.
- A conciliação da participação com a nota explicativa e o relatório do RI é da fase I3.
