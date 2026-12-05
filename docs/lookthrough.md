# Look-through: abrir os Fiagros dentro do RURA11

Fase 5 do roteiro. O RURA11 tem parte do patrimônio em cotas de outros fundos, identificados na CDA só pelo CNPJ. Para saber a que o patrimônio está exposto, é preciso abrir a carteira desses fundos, na proporção que cabe ao RURA11, sem contar nada duas vezes e sem esconder o que não pôde ser aberto.

Código: `backend/src/main/java/br/dev/deolho/fundo/carteira/lookthrough/` (cálculo, domínio: não conhece Fundos.NET, banco nem HTTP) e `backend/src/main/java/br/dev/deolho/fundo/lookthrough/` (coleta em disco, o adaptador entre o Fundos.NET e o cálculo; fica fora de `carteira` pela regra do `ArquiteturaTest`). O cálculo recebe carteiras e devolve um `ResultadoLookThrough` imutável; a importação grava o resultado por competência, em versões, e a API o serve (ver [Persistência e API](#persistência-e-api)).

## O resultado em uma tabela

Valores em R$ milhões, CDAs do Fundos.NET, coleta de 05/12/2026. Cada linha soma o PL **exatamente** (não só dentro do arredondamento; ver [Sem dupla contagem](#sem-dupla-contagem)).

| Trimestre | PL | Direta | Cotas de fundos | Indireta detalhada | Indireta não detalhada | Das cotas, detalhado |
|---|---|---|---|---|---|---|
| dez/2025 | 1.649,33 | 1.339,20 (81,2%) | 310,13 (18,8%) | 145,76 (8,8%) | 164,36 (10,0%) | 47,0% |
| mar/2026 | 1.651,45 | 1.254,82 (76,0%) | 396,63 (24,0%) | 171,82 (10,4%) | 224,81 (13,6%) | 43,3% |
| jun/2026 | 1.650,48 | 1.292,52 (78,3%) | 357,97 (21,7%) | 96,53 (5,8%) | 261,44 (15,8%) | 27,0% |
| set/2026 | 1.645,13 | 953,72 (58,0%) | 691,41 (42,0%) | 432,47 (26,3%) | 258,94 (15,7%) | 62,5% |

**Os "42% do PL em cotas" são de set/2026.** Nos outros trimestres as cotas são 19% a 24% do PL. O salto de set/2026 é a entrada de R$ 254,01 mi no Itaúba Fiagro (68164780000149), a linha que o relatório chama de "Caixa Fiagro Itaúba".

A direta inclui a diferença entre o PL declarado do RURA11 e a soma das posições da sua própria CDA (dez −0,38; mar +0,22; jun **−17,33**; set −0,20 R$ mi; a de jun/2026 já estava registrada em `docs/fontes.md`). Ela é do balanço do próprio fundo e não é exposição a terceiro; fica numa linha separada.

### Por que ficou não detalhado

| Motivo | dez/2025 | mar/2026 | jun/2026 | set/2026 |
|---|---|---|---|---|
| PL do investido incoerente com as posições que ele declara | 159,62 | 192,71 | 239,61 | 212,14 |
| Carteira não divulgada na competência | 3,77 | 31,07 | 7,29 | 31,55 |
| Posição que o leitor não classifica | 0,02 | 0,03 | 12,79 | 13,61 |
| Fundo de nível 2 ou 3 não coletado (abaixo de R$ 1 mi atribuído) | 0,96 | 0,99 | 1,76 | 1,68 |
| Diferença entre PL e posições dentro da tolerância, e arredondamento | −0,01 | 0,00 | −0,01 | −0,05 |

A maior parte do não detalhado não é falta de documento: o investido entrega a CDA, mas o PL que ele declara não sustenta a divisão (ver [Fundos com PL incoerente](#fundos-com-pl-incoerente)). Divergência é dado: está registrada com os dois números, sem escolher um lado.

## Método

### Critério de proporção: valor da posição ÷ PL do investido

A cota vale V na CDA do RURA11; o investido declara PL P e posições p₁…pₙ. Cabe ao RURA11 V × pᵢ ÷ P de cada posição. A participação (V ÷ P) aparece em cada fundo aberto.

O outro critério, cotas detidas ÷ cotas emitidas, foi descartado por dois motivos: a CDA não traz o total de cotas do investido (seria preciso uma terceira fonte por fundo), e, multiplicado pelo PL do investido, ele dá um valor diferente de V sempre que o RURA11 avalia a cota de outro jeito, o que acontece (a diferença entre relatório e CDA nas maiores cotas chega a 4%, ver `docs/conciliacao.md`). Com V ÷ P o que se reparte é exatamente o valor que está no PL do RURA11.

### Quando o PL do investido não sustenta a divisão

A cota inteira fica não detalhada (`PL_INCOERENTE`), com os números no detalhe, quando:

- o PL declarado é zero ou negativo;
- V é maior que P (o RURA11 teria mais de 100% do fundo);
- a soma das posições declaradas difere do PL em mais de **2%** do PL.

A tolerância de 2% não foi ajustada ao resultado: nos documentos, as CDAs que fecham ficam até **0,69%** (MAV, set/2026; a do próprio RURA11 chega a 1,05% em jun/2026) e as que não fecham começam em **12,88%** (Sete Águas, jun/2026). Qualquer valor entre 1,05% e 12,88% classifica os mesmos fundos. Dividir por um PL que a própria carteira desmente seria inventar a participação.

### Níveis, ciclos e caminhos

- Uma cota dentro do investido é aberta do mesmo jeito, com o valor atribuído no lugar de V, até **3 níveis**.
- Um fundo que já está no caminho (o próprio RURA11, ou quem detém quem o detém) não é aberto de novo: a parcela fica não detalhada como `CICLO`. Abrir repetiria a carteira de um fundo que já está sendo repartida. Nos documentos reais **não há ciclo**: nenhum investido tem cotas do RURA11 nem de outro investido de nível 1. O tratamento está testado em casos sintéticos.
- O mesmo fundo por caminhos diferentes (A tem B e C, os dois têm D) não é ciclo: são valores diferentes, cada um contado uma vez.
- Datas: por padrão só vale a CDA do investido da **mesma competência**. O cálculo aceita uma defasagem (`Parametros.defasagemMaximaMeses`), e então a competência do investido e a diferença em meses aparecem em cada fundo aberto; nesta entrega ela fica em zero. A data de geração de cada CDA aparece ao lado (a do Ponto Rural de jun/2026 foi gerada em 03/11/2026, quatro meses depois).

### Sem dupla contagem

Cada posição de cada carteira vai para exatamente um lugar: direta, indireta detalhada, não detalhada, fora do patrimônio (futuros, listados à parte com o valor proporcional) ou é uma cota aberta, que some em favor do conteúdo. A sobra de cada abertura (V menos o que foi detalhado, inclusive o arredondamento das parcelas, que têm 8 casas) vira uma única linha não detalhada. Por isso direta + indireta detalhada + não detalhada = PL exatamente.

Testes de propriedade (`LookThroughPropriedadesTest`, jqwik, redes de até 5 fundos com cotas entre si, do próprio raiz, de fundos sem carteira, PL coerente, levemente diferente, incoerente e negativo):

1. direta + indireta detalhada + não detalhada = PL, e cada cota do raiz se reparte exatamente no seu valor;
2. nenhuma posição contada duas vezes: chaves únicas, cota nunca é exposição, cada posição de cada carteira aberta em cada caminho tem um único destino, nenhum fundo aparece duas vezes no mesmo caminho;
3. permutar a ordem das posições e dos fundos não muda o resultado.

### Leitor tolerante para os fundos investidos

O `LeitorCda` da Fase 2 recusa o documento inteiro diante de qualquer coisa desconhecida, o que continua certo para a carteira do RURA11. Nas 60 CDAs de fundos investidos, ele recusaria 32, por coisas que não impedem a leitura do resto. `LeitorCarteiraInvestida` recusa por posição:

| O que aparece nas CDAs dos investidos | Tratamento |
|---|---|
| Blocos `SWAP` (códigos 183, 184) | não classificado: os códigos não dizem se é ativo ou passivo |
| Bloco `DEP_PRAZO_TIT_IF` | depósito e título de instituição financeira, ativo |
| `DEMAIS_N_CODIF` com código 200 e 37 | não classificado. O 200 aparece como "COTA CDI" com o próprio fundo de emissor (Goplan), como "MEZAN/SINGCTVM..." (Ponto Rural) e como "Outras operações passivas e exigibilidades" (Sete Águas): o mesmo código para ativo e passivo. O 37 é "FCS" com a B3 de emissor (Biotrop). Quando o emissor declarado é o próprio fundo, o detalhe diz |
| CNPJ com 13 dígitos (`6175696000173`) | zero à esquerda recolocado só se o dígito verificador confere; registrado nos avisos |
| CPF (11 dígitos) como emissor, com `TP_PF_PJ_EMIS` = PF ou PJ | pessoa física: documento e nome **não são guardados** |
| CNPJ do emissor `00000000000000` ("DEFINIR", no TPUO) | emissor ausente |
| Título pré e pós-fixado ao mesmo tempo | a remuneração não entra no cálculo e não é lida |

Na raiz o leitor tolerante é conferido contra o `LeitorCda`: nas quatro CDAs do RURA11, mesmo PL, mesmo saldo, mesmas posições, nenhuma não classificada.

## Fundos investidos (nome no cadastro do Fundos.NET)

| CNPJ | Fundo | dez | mar | jun | set |
|---|---|---|---|---|---|
| 68164780000149 | Itaúba Fiagro | | | | **aberto**, 254,01 (7,35% do fundo) |
| 59521704000152 | Quatro Gerações | PL incoerente | PL incoerente | PL incoerente | PL incoerente, 79,21 |
| 58823628000177 | Capsicum I (FII) | aberto | aberto | aberto | aberto, 59,77 (46,5%) |
| 61080311000100 | TPUO | | | | aberto, 54,49 + 11,55 (35,4% + 7,5%) |
| 62871390000122 | Sete Águas | | PL incoerente | PL incoerente | PL incoerente, 40,59 + 17,63 |
| 64289974000110 | Agrosepac Fiagro | | | | aberto, 38,90 (92,3%) |
| 62728923000111 | Field Máquinas I | | sem CDA | PL incoerente | PL incoerente, 26,68 |
| 51550112000157 | Goplan | PL incoerente | aberto | aberto | aberto, 25,76 (17,5%) |
| 63884798000100 | Jatobá | PL incoerente | PL incoerente | PL incoerente | PL incoerente, 20,89 |
| 57131490000182 | Ponto Rural | PL incoerente | aberto | aberto | **sem CDA**, 15,70 |
| 52908543000105 | Opea Biofinance | aberto | aberto | PL incoerente | PL incoerente, 15,67 |
| 43616501000100 | Insumos Milenio TerraMagna | PL incoerente | PL incoerente | PL incoerente | |
| 54326875000107 | Möbius JMS | aberto | aberto | aberto | |
| 51170105000120 | MAV II | aberto | PL incoerente | aberto | aberto, 10,00 |
| 48946335000123 | Nagro Oikos | aberto | aberto | PL incoerente | PL incoerente, 7,69 |
| 66331205000168 | Bocom BBM III B | | | aberto | aberto, 5,32 |
| 41197105000160 | MAV | aberto | PL incoerente | aberto | aberto, 5,13 |
| 37645417000111 | Ubyfol Agro III | PL incoerente | aberto | | |
| 55476342000174 | Lavoro Agro II | PL incoerente | PL incoerente | PL incoerente | PL incoerente, 2,41 |

Nível 2: Vinci Crédito Terras (62161600000199, aberto em dez e jun; PL incoerente em set). Sem documento nenhum no Fundos.NET: 06175696000173 (presente em vários investidos, até R$ 5,33 mi atribuídos em set), 34658789000194 (Goplan e Agrosepac, até R$ 6,95 mi), 50628101000180 (Biotrop, Ubyfol e Nagro, até R$ 4,68 mi) e 36771728000164. A carteira deles, se existir, não está nesta fonte.

### Fundos com PL incoerente

O que a CDA do próprio fundo declara (R$ mi):

| Fundo | O que diverge |
|---|---|
| Quatro Gerações | posições somam 13,6% a 29,9% acima do PL nos quatro trimestres (170,0 × 149,6 em dez; 197,9 × 152,3 em set) |
| Sete Águas | posições 22,1% abaixo do PL em mar, 12,9% e 18,2% acima em jun e set. Os R$ 35,1 mi de código 200 descritos como "operações passivas" entram com o sinal do documento; lidos como passivo, a diferença continuaria (174,4 × 216,7 em jun) |
| Insumos Milenio TerraMagna | PL de 14,5, 14,0 e 6,0 com posições de 1.199, 1.252 e 1.110 |
| Jatobá | PL −0,01 (dez), 0,01 (jun) e 0,00 (set), com posições de 167 em jun e set; em mar, PL 1,83 contra 21,40 detidos pelo RURA11 |
| Opea Biofinance | PL 0,01 (jun) e 0,71 (set) com posições de 221 e 217; em dez e mar fecha |
| Field Máquinas I | PL 0,01 (jun) e 2,05 (set) com posições de 85 e 102 |
| Nagro Oikos | PL 0,01 em jun e set, com posições de 61 e 55; em dez e mar fecha |
| Lavoro Agro II | PL negativo nos quatro trimestres (−13,2 a −44,9) |
| Goplan (dez), Ubyfol (dez), Ponto Rural (dez) | PL de 28,3, 167,8 e 2,7 com posições de 110,1, 225,1 e 254,3; nos trimestres seguintes fecham |
| MAV e MAV II (mar) | posições somam zero com PL de 28,1 e 328,2 |

Valores de PL como 0,01 ou 0,00 ao lado de carteiras de centenas de milhões sugerem campo preenchido de outro jeito pelo administrador, mas isso não está escrito em lugar nenhum; o projeto não corrige, mostra.

## Maiores exposições indiretas detalhadas (set/2026)

Por emissor declarado. **Emissor de CRA é a securitizadora, não o devedor**; esta tabela não é exposição por devedor.

| Emissor | CNPJ | Direta | Indireta | Por onde |
|---|---|---|---|---|
| Opea Securitizadora | 02773542000122 | 265,06 | 57,58 | Itaúba (56,53) |
| Agrosepac Serrados Ltda | 29116865000108 | 0,00 | 57,53 | Agrosepac Fiagro, que declara também imóveis (código 48, descrição "IMÓVEIS") |
| Banco Daycoval | 62232889000190 | 0,00 | 55,67 | Goplan |
| Eco Securitizadora | 10753164000143 | 155,90 | 53,51 | Itaúba (53,36) |
| Vert Securitizadora | 25005683000109 | 19,16 | 17,36 | Itaúba (17,20) |
| Riza Securitizadora | 08769451000108 | 236,50 | 10,69 | Itaúba |

Entram só posições do ativo: um valor a pagar ao emissor declarado não é exposição a ele. O Goplan declara o Banco Daycoval como emissor de títulos com código 48 e, em dez/2025, lança as suas classes mezanino ("MZ CLASSE B CDI +", "MZ3 GOPLAN CDI +") como posições de código 48 com valor negativo; por isso, em dez/2025, a exposição indireta somada ao Daycoval é negativa (−10,71). O projeto mantém o sinal do documento.

Sem emissor: Capsicum, R$ 59,0 mi num ativo de descrição "Imovel/MAT - 4.911" (código 48); títulos públicos do Itaúba, R$ 113,19 mi; TPUO, R$ 59,4 mi num depósito/título de IF com emissor "DEFINIR".

## Casos de recuperação

Registrados em `Sucessoes` e conferidos nos documentos por `LookThroughDocumentosOficiaisTest.sucessoesBatemComAsCdasEComAConciliacao`. Uma sucessão sem evidência documental é recusada pelo construtor.

### Portal Agro → Fiagro Jatobá (63884798000100): ligada

| Elo | Fonte |
|---|---|
| O caso Portal Agro foi consolidado no Fiagro Jatobá | Relatório Gerencial out/2026, **id 1385016, p. 4**: "Em Portal Agro, tivemos a conclusão do leilão das UPIs, e a estratégia da reestruturação do caso teve êxito, com o Fiagro Jatobá - veículo que consolidou os CRAs - sendo o ganhador do leilão" |
| A cota Jatobá substituiu o CRA Portal Agro (fev/2026) | Demonstrações Financeiras jun/2026, **id 1329258, nota 21**, conforme `docs/auditoria-df-2026-06.md` |
| Jatobá é o CNPJ 63884798000100 | cadastro do Fundos.NET (listagem pelo CNPJ) |
| O CRA original é o `TIT_AGRO_CRED_PRIV[30]` de dez/2025 (Ceres, 41534746000162, venc. 30/12/2050, CDI + 6, R$ 16,22 mi) | conciliação de dez/2025 com a linha "Portal Agro, CRA, CDI+ 6,00%, 16,2" (relatório id 1082759, p. 11) |

Na CDA: o CRA está em dez/2025 e sai em mar/2026; a cota do Jatobá está nos quatro trimestres (R$ 5,09 mi em dez, quando o relatório já tinha a linha "Portal Agro, FIAGRO, 5,1", p. 12, e R$ 21,40 mi em mar). **Faltou:** a página da nota 21 da DF (o arquivo não foi baixado de novo nesta fase). E o Jatobá não abre: o PL declarado não sustenta a divisão em nenhum trimestre, então a parcela aparece inteira como não detalhada.

### Consentini → Fiagro TPUO (61080311000100): ligada, com uma lacuna declarada

| Elo | Fonte |
|---|---|
| O caso Consentini é resolvido com a adjudicação da fazenda em nome do Fiagro TPUO | Relatório Gerencial out/2026, **id 1385016, p. 4**: "atualizando sobre a resolução do caso de Consentini [...] seguimos com a adjudicação dessa metade da fazenda em nome do Fiagro TPUO" |
| Dação em pagamento e posse da fazenda em nome do Fiagro (apoio) | Relatório Gerencial set/2026, id 1350030, p. 4 |
| A linha passa a "Fiagro Consentini", FIAGRO, CDI+ 0,00% 54,5 e CDI+ 4,80% 11,6 (apoio) | Relatório Gerencial set/2026, id 1350030, p. 11 |
| TPUO é o CNPJ 61080311000100 | cadastro do Fundos.NET |
| O CRA original é o da Canal (41811375000119), venc. 06/05/2030, CDI + 4,8 | conciliação de dez/2025 e mar/2026, etapa 1, confiança alta; a DF de jun/2026 traz esse CRA (CRA024002S4) com devedor "Pessoa Física" e taxa CDI + 4,80% |

Na CDA: o CRA está em dez, mar e jun (66,07; 69,11; 72,22) e sai em set; o TPUO entra em set com duas posições (54,49 e 11,55), que a conciliação liga às duas linhas "Fiagro Consentini". **Faltou:** nenhum documento traz o nome Consentini ao lado do código ou do emissor do CRA (a DF dá "Pessoa Física"); esse elo é o da conciliação, como em todo par do projeto. E o relatório chama o veículo de "Fiagro TPUO" no texto e de "Fiagro Consentini" na tabela; a ligação tabela ↔ CNPJ é também da conciliação.

O TPUO abre (PL 153,77 = posições): o RURA11 tem 42,95% dele, e o que a CDA do TPUO declara é um depósito/título de IF de R$ 138,28 mi com emissor "DEFINIR" (CNPJ zerado) e R$ 15,03 mi em cotas de 06175696000173. O relatório descreve a fazenda como o ativo do veículo; a CDA do veículo não traz imóvel. Fica registrado como está.

## Persistência e API

### O que é gravado (migração `V7__lookthrough.sql`)

| Tabela | Uma linha por | Proveniência |
|---|---|---|
| `lookthrough_versao` | cálculo de uma competência: regra e parâmetros, PL, totais direto / indireto detalhado / não detalhado, SHA-256 do conteúdo, data da importação | `documento_raiz` (id do Fundos.NET) |
| `lookthrough_documento` | CDA usada: a do RURA11, a de cada fundo aberto e a de cada fundo cujo PL não sustentou a divisão | id, versão, entrega, data de geração, SHA-256 conferido contra o manifesto, data da coleta, nome no cadastro |
| `lookthrough_exposicao` | posição direta, indireta detalhada ou fora do patrimônio (derivativo, fora das somas) | id do documento e caminho do nó XML; caminho de cotas desde o RURA11; nível; **emissor declarado** (`emissor_declarado_cnpj`), sem campo de devedor |
| `lookthrough_nao_detalhada` | parcela não detalhada, com motivo e detalhe | o nó de origem (a cota na CDA de quem a detém, ou a posição não classificada) e, quando o detalhe vem dela, a CDA do investido |
| `lookthrough_fundo_aberto` | fundo aberto por caminho | CDA usada, PL, posições, participação, defasagem, avisos da leitura |
| `lookthrough_ligacao` e `_evidencia` | caso de recuperação (Consentini → TPUO, Portal Agro → Jatobá) | cada evidência com id do documento e página; o cadastro sem id; as lacunas declaradas |

O banco confere o que pode: a soma das três partes é igual ao PL (`CHECK` em `lookthrough_versao`), toda linha aponta um documento registrado na mesma versão (chave estrangeira), emissor pessoa física não tem documento nem nome, e só a indireta tem fator.

**Versões (regra 5 do produto).** O conteúdo de cada cálculo (todas as linhas, a regra e os parâmetros; não a data da importação) é resumido em SHA-256. Reimportar a competência com o mesmo conteúdo não grava nada. Conteúdo diferente (outra tolerância, um caso de recuperação novo, uma CDA reapresentada) vira a versão seguinte; a anterior apta à publicação fica como estava e é consultável com `?versao=N`. Duas importações simultâneas da mesma competência são serializadas por uma trava no banco.

### Importação

`LookThroughDoDisco` (pacote `lookthrough`) abre o diretório da coleta sem ir à rede, confere tamanho e SHA-256 de cada CDA do manifesto (um arquivo trocado depois da coleta para a importação inteira), calcula e achata o resultado com a proveniência (`LookThroughGravavel`). A gravação (`LookThroughGravado`) e o comando (`ImportarLookThrough`, `--fundo.importar-lookthrough=true`) ficam na raiz, fora do domínio. O diretório vem de `fundo.lookthrough.dados`; o script `scripts/importar-lookthrough.sh` o recebe pela variável `FUNDO_LOOKTHROUGH_DADOS` e monta como volume só de leitura.

```
FUNDO_LOOKTHROUGH_DADOS=/caminho/fundosnet ./scripts/importar-lookthrough.sh [AAAA-MM ...]
```

### API

Todas em `/api/fundos/rura11/lookthrough`, com `?versao=N` opcional (sem ela, a mais recente):

| GET | O que responde |
|---|---|
| `/` | competências gravadas, versão vigente, documento e data de coleta da CDA do RURA11, histórico de versões com a regra |
| `/{AAAA-MM}` | PL; direta (e a parte dela que é PL menos posições), indireta detalhada e não detalhada, cada uma com % do PL e fonte; soma e conferência com o PL; não detalhado por motivo; total fora do patrimônio |
| `/{AAAA-MM}/emissores?ordem=total\|direta\|indireta&limite=10` | maiores exposições por emissor declarado, direta e indireta separadas, a indireta por fundo investido, com o aviso de que emissor declarado não é devedor |
| `/{AAAA-MM}/nao-detalhado` | cada parcela com motivo, detalhe, fundo, nível, caminho, documento e nó XML, documento do investido e data de coleta |
| `/{AAAA-MM}/ligacoes-de-recuperacao` | os dois casos, com o valor do veículo na CDA do RURA11, como foi tratado (`ABERTO`, motivo do não detalhado ou `AUSENTE_NA_CARTEIRA`), evidências (documento e página) e lacunas |

Cada número leva uma `fonte`: os ids dos documentos do Fundos.NET de onde saiu e o intervalo das datas de coleta (`coletadoEmDe`, `coletadoEmAte`); nas linhas, o `documentoId`, o `caminhoXml` e o `coletadoEm`. A competência vem em toda resposta.

Exemplo, set/2026, da importação dos documentos reais (`LookThroughIT.documentosReaisSeDisponiveis`, que grava as respostas em `backend/target/lookthrough-api.json`), resumido:

```json
{
  "competencia": "2026-09",
  "versao": { "versao": 1, "regra": "proporção = valor da cota ÷ PL do investido; até 3 nível(is); ...", "conteudoSha256": "a5e7594a…" },
  "patrimonioLiquido": 1645126021.13,
  "direta": { "valor": 953719044.87, "percentualDoPl": 57.97,
              "fonte": { "documentos": [1348746], "coletadoEmDe": "2026-12-05T11:54:38.366925Z", "coletadoEmAte": "2026-12-05T11:54:38.366925Z" } },
  "diretaDiferencaSaldoPl": -195065.3,
  "indiretaDetalhada": { "valor": 432471788.85545297, "percentualDoPl": 26.29,
                         "fonte": { "documentos": [1348748, 1349497, 1360633, 1370324, 1371584, 1375824, 1375851, 1377838], "…": "…" } },
  "indiretaNaoDetalhada": { "valor": 258935187.40454703, "percentualDoPl": 15.74, "fonte": { "documentos": [1348746, 1348748, "… 17 ids"], "…": "…" } },
  "soma": 1645126021.13,
  "somaIgualAoPl": true,
  "naoDetalhadoPorMotivo": [ { "motivo": "PL_INCOERENTE", "valor": 212137454.19810186, "percentualDoPl": 12.89, "…": "…" }, "…" ]
}
```

Uma parcela de `/2026-09/nao-detalhado`:

```json
{
  "motivo": "PL_INCOERENTE",
  "motivoDescricao": "o PL declarado pelo investido não sustenta a divisão proporcional",
  "detalhe": "PL declarado 152333764.44; posições declaradas somam 197936907.79 (29.9% do PL)",
  "valor": 79210541.32, "percentualDoPl": 4.81,
  "cnpjFundo": "59521704000152", "nomeFundo": "QUATRO GERAÇÕES FI NAS CADEIAS PRODUTIVAS DO AGRONEGÓCIO - RESPONSABILIDADE LIMITADA",
  "nivel": 1,
  "documentoId": 1348746, "caminhoXml": "LISTA_ATIV/COTAS[9]", "documentoInvestidoId": 1386424,
  "coletadoEm": "2026-12-05T11:54:38.366925Z"
}
```

Os valores indiretos têm até 8 casas (a escala do cálculo); a apresentação arredonda, o dado não. Testes: `LookThroughGravavelTest` e `LookThroughDoDiscoTest` (unitários, no escopo do PITest), `LookThroughIT` (Testcontainers: idempotência, versão nova, respostas da API, `CHECK` da soma; e, com `FUNDOSNET_LOOKTHROUGH`, os quatro trimestres reais conferidos contra a tabela do início deste documento).

## Como reproduzir

Os arquivos oficiais não vão para o Git. A coleta usa o `ClienteFundosNet` da Fase 2 (uma chamada por vez, 1,5 s entre chamadas, espera crescente, identificação genérica) e grava num diretório local com `manifesto.tsv` (id, competência, versão, situação, entrega, SHA-256) e `listagens/<cnpj>.tsv`. Um id do manifesto nunca é baixado de novo; a listagem guardada é reaproveitada.

```
# compilar e montar o classpath (Docker, sem Java na máquina)
docker run --rm -v "$PWD":/w -w /w -v deolho-m2:/root/.m2 maven:3.9-eclipse-temurin-21 \
  mvn -B -ntp -q -f backend/pom.xml compile dependency:build-classpath -Dmdep.outputFile=/w/backend/target/cp.txt

# CDAs do RURA11 e dos investidos, até 3 níveis, coletando só fundos com ao menos R$ 1 mi atribuído
DIR=/caminho/fora/do/repositorio/fundosnet
docker run --rm --network host -v "$PWD":/w -w /w -v deolho-m2:/root/.m2 -v "$DIR":/dados maven:3.9-eclipse-temurin-21 \
  bash -c 'java -cp backend/target/classes:$(cat backend/target/cp.txt) \
    br.dev.deolho.fundo.lookthrough.ColetaLookThroughCli \
    cdas /dados 42479593000160 2025-12,2026-03,2026-06,2026-09 3 1000000'

# documentos usados como evidência dos casos de recuperação
... ColetaLookThroughCli baixar /dados 42479593000160 1082759 1350030 1385016

# cálculo e conferências nos documentos oficiais (grava backend/target/lookthrough.md)
docker run --rm -v "$PWD":/w -w /w -v deolho-m2:/root/.m2 -v "$DIR":/dados:ro -e FUNDOSNET_LOOKTHROUGH=/dados \
  maven:3.9-eclipse-temurin-21 mvn -B -ntp -f backend/pom.xml test -Dtest='LookThrough*'
```

Passada de 05/12/2026: 64 CDAs (4 do RURA11, 57 de 19 fundos de nível 1, 3 de nível 2) e 6 PDFs (relatórios de dez/2025, set/2026 e out/2026; três comunicados ao mercado de 2026, ids 1177636, 1247835 e 1388915, que não tratam dos dois casos). A listagem dos 26 fundos foi feita duas vezes: a primeira não guardava o nome do fundo, necessário para ligar Jatobá e TPUO aos CNPJs. As CDAs do RURA11 e os relatórios já tinham sido baixados para o banco local da Fase 2, que não estava disponível; foram baixados de novo uma vez para este diretório.

## Pendências

1. **Exposição por devedor dentro dos investidos.** A CDA dá o emissor (a securitizadora), não o devedor. Abrir até o devedor exige o relatório gerencial de cada investido, de outras gestoras, com outro layout (um perfil novo em `PerfilTabela` por gestora).
2. **PL incoerente responde pela maior parte do não detalhado** (R$ 160 a 240 mi por trimestre). Uma terceira fonte (o Informe Mensal da CVM de cada investido, com PL e cotas emitidas) diria qual dos dois números da CDA vale. Não foi usada: mudaria o critério para cotas detidas ÷ cotas emitidas, com os problemas descritos acima.
3. **Fundos fora do Fundos.NET** (06175696000173 e outros três): se forem fundos comuns, a CDA está no portal de dados abertos da CVM.
4. **Defasagem:** Ponto Rural (set/2026) e Field Máquinas (mar/2026) não têm CDA na competência. Com defasagem de 3 meses o Ponto Rural de set abriria pela CDA de jun; não foi ligado sem decisão do P.O.
5. **CDAs dos investidos fora do banco.** A importação lê as CDAs do diretório da coleta e guarda no banco só o resultado, com id, SHA-256 e data de coleta de cada documento usado (ver [Persistência e API](#persistência-e-api)); o arquivo em si continua só no diretório. Guardá-lo em `documento_fundosnet`, como as CDAs do RURA11, depende de o coletor da Fase 2 passar a baixar as dos investidos.
6. **Página da nota 21 da DF** para o caso Jatobá.

### Salvaguarda de publicação e validação do valor

O cálculo lê `APLIC/QTDE_DIAS_CONFID`. Um prazo positivo impede servir atributos da
posição ou abrir a cota correspondente. O valor patrimonial continua contabilizado,
agregado por carteira e caminho já público no motivo `POSICOES_RESTRITAS`, sem
nó específico, código, emissor ou quantidade. A passagem de dias não libera a linha.

A migração V8 mantém os cálculos antigos no banco, mas não os serve nem por
`?versao=N`. Rode `./scripts/importar-lookthrough.sh` sobre o manifesto local
para publicar versões recalculadas, sem redownload se os documentos estiverem disponíveis.

Em cada nível, a checagem de coerência compara o valor integral que o detentor
declarou com o PL do investido. A parcela atribuída ao RURA11 só entra no rateio e
no saldo não detalhado.
