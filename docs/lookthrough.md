# Look-through: abrir os Fiagros dentro do RURA11

Fase 5 do roteiro. O RURA11 tem parte do patrimônio em cotas de outros fundos, identificados na CDA só pelo CNPJ. Para saber a que o patrimônio está exposto, é preciso abrir a carteira desses fundos, na proporção que cabe ao RURA11, sem contar nada duas vezes e sem esconder o que não pôde ser aberto.

Código: `backend/src/main/java/br/dev/deolho/fundo/carteira/lookthrough/` (cálculo, domínio: não conhece Fundos.NET, banco nem HTTP) e `backend/src/main/java/br/dev/deolho/fundo/lookthrough/` (coleta em disco, o adaptador entre o Fundos.NET e o cálculo; fica fora de `carteira` pela regra do `ArquiteturaTest`). O cálculo recebe carteiras e devolve um `ResultadoLookThrough` imutável; a importação grava o resultado por competência, em versões, e a API o serve (ver [Persistência e API](#persistência-e-api)).

## O resultado em uma tabela

Valores em R$ milhões, CDAs do Fundos.NET, coleta de 05/12/2026, importação depois da salvaguarda de sigilo (V9: posição com prazo de confidencialidade fica agregada, sem identificação, no não detalhado). Cada linha soma o PL **exatamente** (não só dentro do arredondamento; ver [Sem dupla contagem](#sem-dupla-contagem)).

| Trimestre | PL | Direta | Cotas de fundos | Indireta detalhada | Indireta não detalhada | Das cotas, detalhado |
|---|---|---|---|---|---|---|
| dez/2025 | 1.649,33 | 1.339,20 (81,2%) | 310,13 (18,8%) | 107,56 (6,5%) | 202,57 (12,3%) | 34,7% |
| mar/2026 | 1.651,45 | 1.254,82 (76,0%) | 396,63 (24,0%) | 131,79 (8,0%) | 264,84 (16,0%) | 33,2% |
| jun/2026 | 1.650,48 | 1.292,51 (78,3%) | 357,97 (21,7%) | 77,91 (4,7%) | 280,06 (17,0%) | 21,8% |
| set/2026 | 1.645,13 | 953,72 (58,0%) | 691,41 (42,0%) | 427,43 (26,0%) | 263,98 (16,0%) | 61,8% |

Antes da V9 a indireta detalhada era 145,76 / 171,82 / 96,53 / 432,47: a diferença são posições e cotas com prazo de confidencialidade, que deixaram de ser abertas e passaram ao não detalhado.

**Os "42% do PL em cotas" são de set/2026.** Nos outros trimestres as cotas são 19% a 24% do PL. O salto de set/2026 é a entrada de R$ 254,01 mi no Itaúba Fiagro (68164780000149), a linha que o relatório chama de "Caixa Fiagro Itaúba".

A direta inclui a diferença entre o PL declarado do RURA11 e a soma das posições da sua própria CDA (dez −0,38; mar +0,22; jun **−17,33**; set −0,20 R$ mi; a de jun/2026 já estava registrada em `docs/fontes.md`). Ela é do balanço do próprio fundo e não é exposição a terceiro; fica numa linha separada.

### Por que ficou não detalhado

| Motivo | dez/2025 | mar/2026 | jun/2026 | set/2026 |
|---|---|---|---|---|
| PL do investido incoerente com as posições que ele declara | 159,62 | 192,71 | 239,61 | 212,14 |
| Posições com restrição (prazo de confidencialidade), agregadas | 42,75 | 50,19 | 18,99 | 5,33 |
| Carteira não divulgada na competência | 0,12 | 20,94 | 6,94 | 31,55 |
| Posição que o leitor não classifica | | | 12,77 | 13,44 |
| Fundo de nível 2 ou 3 não coletado (abaixo de R$ 1 mi atribuído) | 0,08 | 0,99 | 1,76 | 1,56 |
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

**Depois da V9** a tabela acima vale para quem tem CDA e PL coerente; abrem de fato, por competência: dez/2025 Capsicum e Möbius; mar/2026 Capsicum, Möbius e Goplan; jun/2026 Capsicum, MAV II, Goplan, MAV, Möbius e Vinci Crédito Terras (nível 2); set/2026 Itaúba, TPUO, Capsicum, Agrosepac, MAV II, Goplan e MAV. Os demais "aberto" passaram ao não detalhado (`/nao-detalhado` diz o motivo de cada parcela).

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

Números da importação anterior à V9 (a indireta detalhada de set/2026 caiu de 432,47 para 427,43 com a salvaguarda de sigilo); a API `/emissores` responde com os atuais.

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

## Por devedor: direta + indireta

O "pronto quando" da Fase 5: a exposição por devedor soma direta e indireta, e o que não chega ao devedor aparece com o tamanho e o motivo. Código: `carteira.devedor.ExposicaoConsolidada` (cálculo, no PITest), `lookthrough.DevedoresDosInvestidos` (o que se sabe dos devedores de cada fundo investido, pelo diretório da coleta) e `LookThroughPorDevedor` (grava e serve).

### Método

Cada posição do look-through vai para um lugar só, e as cinco partes somam o PL exatamente (teste de propriedade `ExposicaoConsolidadaPropriedadesTest`, jqwik: soma igual ao PL, cada posição uma vez e no seu valor, só igualdade normalizada junta devedores, permutação não muda nada; e `CHECK` no banco):

| Parte | O que entra |
|---|---|
| Direta por devedor | posição da CDA do RURA11 ligada pela conciliação do RURA11 (a versão vigente gravada, da mesma CDA do look-through; se forem CDAs diferentes, a competência não é calculada) a uma linha do Relatório Gerencial. A cota de fundo que a conciliação liga a uma linha "FIAGRO" não entra: ela é aberta pelo look-through |
| Indireta por devedor | participação × posição do investido ligada pela conciliação **do próprio investido** (CDA × Relatório Gerencial dele, o mesmo motor e as mesmas tolerâncias do RURA11, sem reajuste) |
| Direta sem devedor | o resto da direta: caixa, título público, passivo, posição sem par (com o motivo da conciliação) e a diferença entre o PL e as posições da CDA |
| Indireta só até o emissor | o resto da indireta detalhada, com o emissor declarado e o motivo do fundo |
| Não detalhada | a do look-through, sem mudança |

- **Relatório do investido.** Para cada fundo aberto: a listagem guardada diz se há Relatório Gerencial ativo (AC, maior versão) na competência da CDA usada; o manifesto, se foi coletado; o registro de perfis, se há perfil de leitura da gestora (um `PerfilTabela` próprio, não um `if`). Lido, passa pela autoverificação: soma das linhas = TOTAL e, no investido, TOTAL = PL da CDA dele (que no RURA11 é só informativa e aqui barra, porque é a única garantia de que a tabela é a carteira inteira). Qualquer passo que falhe vira motivo (`SEM_RELATORIO_GERENCIAL`, `LISTAGEM_NAO_GUARDADA`, `RELATORIO_NAO_COLETADO`, `LAYOUT_NAO_SUPORTADO`, `RELATORIO_RECUSADO`, `SEM_TABELA_POR_DEVEDOR`, `CDA_RECUSADA_NA_CONCILIACAO`). Devedor só sai de linha conciliada; nunca é deduzido do emissor.
- **Posição com várias linhas** (séries de um CRA listadas à parte): repartida pelo valor impresso de cada linha, a última levando o arredondamento. Se as linhas somam zero ou menos, a posição fica sem devedor (`RATEIO_SEM_BASE`).
- **Nomes entre gestoras.** O mesmo devedor só quando o nome normalizado (sem acento, caixa, pontuação) é igual. Quando a chave de um devedor contém a de outro, de outra gestora, com ao menos 4 caracteres ("Agrogalaxy" e "Agrogalaxy Sr"), os dois ficam separados e o par vai para a lista `ambiguos`. Dentro do mesmo relatório vale o que a Fase 4 já faz.
- **Sigilo.** As parcelas saem só das posições que o look-through grava como exposição; posição com prazo de confidencialidade nunca é exposição (fica agregada no não detalhado, V9). A versão só é servida se o look-through de que deriva está apto à publicação.

### Fundos investidos cobertos

Nenhum. A coleta de 05/12/2026 tem a listagem completa do Fundos.NET de todos os 19 fundos de nível 1 e dos de nível 2: **nenhum deles publica Relatório Gerencial** no Fundos.NET, em competência nenhuma (o único com "Relatórios" além de rating é MAV e MAV II, um "Outros Relatórios" de 2022 e outro de 2023). São fundos de investidor profissional ou de cota única; o que eles entregam é CDA, informe mensal e trimestral estruturados, demonstrações financeiras e relatório de agência de rating. Por isso nada foi baixado nesta fase, nenhum perfil novo foi registrado (`DevedoresDosInvestidos.PERFIS_REGISTRADOS` está vazio) e toda a indireta detalhada fica **só até o emissor**, com o motivo `SEM_RELATORIO_GERENCIAL` e o número de documentos da listagem no detalhe. O caminho completo (relatório lido, autoverificado e conciliado) está testado com documentos montados (`DevedoresDosInvestidosTest`), à espera de um investido que publique.

| Competência | Fundos abertos, todos sem relatório | Indireta só até o emissor, por fundo (R$ mi) |
|---|---|---|
| dez/2025 | 2 | Capsicum 59,86; Möbius 47,70 |
| mar/2026 | 3 | Capsicum 61,41; Möbius 45,73; Goplan 24,66 |
| jun/2026 | 6 | Capsicum 56,55; MAV II 8,91; Goplan 7,28; MAV 4,08; Vinci Crédito Terras (nível 2) 1,17; Möbius −0,07 |
| set/2026 | 7 | Itaúba 254,01; TPUO 59,59; Capsicum 59,03; Agrosepac 36,92; MAV II 8,99; Goplan 5,30; MAV 3,60 |

### Números (importação de 05/12/2026)

R$ milhões; entre parênteses, % do PL.

| Competência | PL | Direta por devedor | Indireta por devedor | Direta sem devedor | Indireta só até o emissor | Não detalhada |
|---|---|---|---|---|---|---|
| dez/2025 | 1.649,33 | 1.113,09 (67,49%) | 0,00 | 226,11 (13,71%) | 107,56 (6,52%) | 202,57 (12,28%) |
| mar/2026 | 1.651,45 | 1.020,58 (61,80%) | 0,00 | 234,24 (14,18%) | 131,79 (7,98%) | 264,84 (16,04%) |
| jun/2026 | 1.650,48 | 947,50 (57,41%) | 0,00 | 345,01 (20,90%) | 77,91 (4,72%) | 280,06 (16,97%) |
| set/2026 | 1.645,13 | 888,00 (53,98%) | 0,00 | 65,72 (4,00%) | 427,43 (25,98%) | 263,98 (16,05%) |

**Quanto do PL chega ao devedor: 67,5%, 61,8%, 57,4% e 54,0%**, tudo pela direta. A direta por devedor bate com a parte "só crédito" do comparador (`docs/comparador.md`: 67,49 / 61,80 / 57,41 / 53,98%), que mede a mesma coisa por outro caminho. A queda em set/2026 é a troca de crédito direto por cotas (Itaúba): o que saiu da direta voltou como indireta que para no emissor. Direta sem devedor: diferença entre PL e posições (−0,38; 0,22; −17,33; −0,20) e posições sem par no relatório (226,49; 234,01; 362,34; 65,92), quase tudo caixa e título público, que o relatório agrega na linha de caixa. Nenhum caso ambíguo entre gestoras (só há uma gestora com relatório).

Os 10 maiores devedores (R$ mi). Indireta zero em todos, pelo motivo acima. Um caso mostra o limite: em jun/2026 "Agrosepac" é devedor direto do RURA11 (R$ 34,24 mi); em set/2026 o RURA11 tem cotas do Agrosepac Fiagro, cuja CDA declara a Agrosepac Serrados Ltda como emissora da maior parte da carteira. Sem relatório do fundo não há linha de devedor, e o nome do emissor não é ligado ao devedor do relatório do RURA11: a exposição aparece como indireta só até o emissor.

**dez/2025** (48 devedores)

| # | Devedor | Direta | Indireta | Total | % do PL |
|---|---|---|---|---|---|
| 1 | Hohl | 74,23 | 0,00 | 74,23 | 4,50 |
| 2 | Consentini | 66,07 | 0,00 | 66,07 | 4,01 |
| 3 | Morro Verde | 52,21 | 0,00 | 52,21 | 3,17 |
| 4 | Frialto | 50,73 | 0,00 | 50,73 | 3,08 |
| 5 | Lermen | 42,26 | 0,00 | 42,26 | 2,56 |
| 6 | Avivar Alimentos | 40,19 | 0,00 | 40,19 | 2,44 |
| 7 | Tecoha - Melcher | 37,28 | 0,00 | 37,28 | 2,26 |
| 8 | José Domingos Lot | 36,90 | 0,00 | 36,90 | 2,24 |
| 9 | JB | 35,92 | 0,00 | 35,92 | 2,18 |
| 10 | Itapecuru Bioenergia | 35,77 | 0,00 | 35,77 | 2,17 |

**mar/2026** (45 devedores)

| # | Devedor | Direta | Indireta | Total | % do PL |
|---|---|---|---|---|---|
| 1 | Hohl | 70,24 | 0,00 | 70,24 | 4,25 |
| 2 | Consentini | 69,11 | 0,00 | 69,11 | 4,18 |
| 3 | Morro Verde | 52,31 | 0,00 | 52,31 | 3,17 |
| 4 | Frialto | 47,45 | 0,00 | 47,45 | 2,87 |
| 5 | Lermen | 44,20 | 0,00 | 44,20 | 2,68 |
| 6 | Avivar Alimentos | 40,19 | 0,00 | 40,19 | 2,43 |
| 7 | José Domingos Lot | 38,62 | 0,00 | 38,62 | 2,34 |
| 8 | Agronorte | 36,73 | 0,00 | 36,73 | 2,22 |
| 9 | JB | 36,43 | 0,00 | 36,43 | 2,21 |
| 10 | Comber | 33,20 | 0,00 | 33,20 | 2,01 |

**jun/2026** (44 devedores)

| # | Devedor | Direta | Indireta | Total | % do PL |
|---|---|---|---|---|---|
| 1 | Hohl | 66,12 | 0,00 | 66,12 | 4,01 |
| 2 | Morro Verde | 52,81 | 0,00 | 52,81 | 3,20 |
| 3 | Lermen | 44,29 | 0,00 | 44,29 | 2,68 |
| 4 | Frialto | 42,76 | 0,00 | 42,76 | 2,59 |
| 5 | José Domingos Lot | 40,38 | 0,00 | 40,38 | 2,45 |
| 6 | Avivar Alimentos | 37,86 | 0,00 | 37,86 | 2,29 |
| 7 | Agronorte | 36,85 | 0,00 | 36,85 | 2,23 |
| 8 | LAR Cooperativa | 35,64 | 0,00 | 35,64 | 2,16 |
| 9 | Agro Ávila | 35,43 | 0,00 | 35,43 | 2,15 |
| 10 | Agrosepac | 34,24 | 0,00 | 34,24 | 2,07 |

**set/2026** (41 devedores)

| # | Devedor | Direta | Indireta | Total | % do PL |
|---|---|---|---|---|---|
| 1 | Hohl | 62,28 | 0,00 | 62,28 | 3,79 |
| 2 | Morro Verde | 55,54 | 0,00 | 55,54 | 3,38 |
| 3 | Lermen | 46,38 | 0,00 | 46,38 | 2,82 |
| 4 | José Domingos Lot | 41,04 | 0,00 | 41,04 | 2,49 |
| 5 | Frialto | 39,76 | 0,00 | 39,76 | 2,42 |
| 6 | Agronorte | 38,88 | 0,00 | 38,88 | 2,36 |
| 7 | Agro Ávila | 36,93 | 0,00 | 36,93 | 2,24 |
| 8 | LAR Cooperativa | 36,32 | 0,00 | 36,32 | 2,21 |
| 9 | Avivar Alimentos | 35,62 | 0,00 | 35,62 | 2,17 |
| 10 | Impacto Bioenergia | 33,24 | 0,00 | 33,24 | 2,02 |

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
| `/{AAAA-MM}/devedores?versao=N&limite=K` | exposição por devedor somando direta e indireta (ver [Por devedor](#por-devedor-direta--indireta) e abaixo) |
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

### Exposição por devedor (migração `V10__lookthrough_por_devedor.sql`)

Tabelas: `lookthrough_devedor_versao` (aponta a versão do look-through e a da conciliação de que deriva; as cinco partes e um `CHECK` de que fecham o PL), `lookthrough_devedor_parcela` (por devedor: tipo, nó da CDA, cota na raiz, fator, relatório, linha e página), `lookthrough_devedor_sem_devedor` (posição a posição, com categoria, motivo e emissor declarado), `lookthrough_devedor_investido` (o que se soube de cada fundo aberto) e `lookthrough_devedor_ambiguo`. Mesmo esquema de versões: conteúdo igual não grava; outra versão do look-through ou da conciliação, ou um relatório de investido novo, vira versão nova. A importação do look-through (`scripts/importar-lookthrough.sh`) calcula a exposição por devedor logo depois de gravar cada competência, se a conciliação do RURA11 já estiver gravada (rode `importar-conciliacao.sh` antes); sem ela, a competência é pulada com o motivo no log.

`GET /api/fundos/rura11/lookthrough/{AAAA-MM}/devedores` (com `?versao=N` e `?limite=K`, de 1 a 100; sem limite, todos): as cinco partes com % do PL, `soma` e `somaIgualAoPl`; `devedores` do maior total para o menor, cada um com `direta`, `indireta`, `total`, `percentualDoPl`, as grafias, o detalhe da direta (CDA e nó, relatório, página, linha, data de coleta) e a indireta por fundo investido (CDA do investido e nó, cota na CDA do RURA11, fator, relatório do investido, página e linha); `semDevedor` agregado por categoria, motivo e fundo, com o número de posições, as CDAs e os detalhes; `naoDetalhadoPorMotivo`; `investidos`; `ambiguos`. Set/2026, resumido (de `LookThroughPorDevedorIT.documentosReaisSeDisponiveis`, que grava as respostas em `backend/target/lookthrough-devedores/`):

```json
{
  "competencia": "2026-09",
  "versao": {
    "versao": 1,
    "conteudoSha256": "88906234…",
    "importadoEm": "2026-12-05T15:00:00Z",
    "versaoLookThrough": 1,
    "versaoConciliacao": 1
  },
  "aviso": "Devedor é o que o Relatório Gerencial da gestora informa, ligado à posição da CDA pela conciliação. O que não chega a um devedor aparece separado, com o motivo: nada é atribuído a devedor sem linha de relatório conciliada.",
  "patrimonioLiquido": 1645126021.13,
  "documentoCdaRaiz": 1348746,
  "documentoRelatorioRaiz": 1350030,
  "diretaPorDevedor": {
    "valor": 887996115.67,
    "percentualDoPl": 53.98
  },
  "indiretaPorDevedor": {
    "valor": 0,
    "percentualDoPl": 0.0
  },
  "diretaSemDevedor": {
    "valor": 65722929.2,
    "percentualDoPl": 4.0
  },
  "indiretaAteEmissor": {
    "valor": 427427054.20915437,
    "percentualDoPl": 25.98
  },
  "naoDetalhada": {
    "valor": 263979922.05084565,
    "percentualDoPl": 16.05
  },
  "soma": 1645126021.13,
  "somaIgualAoPl": true,
  "numeroDeDevedores": 41,
  "devedores": [
    {
      "posicao": 1,
      "chave": "hohl",
      "nome": "Hohl",
      "grafias": [
        "Hohl"
      ],
      "direta": 62281137.58,
      "indireta": 0,
      "total": 62281137.58,
      "percentualDoPl": 3.79,
      "diretaDetalhe": [
        {
          "devedorImpresso": "Hohl",
          "valor": 62281137.58,
          "documentoCda": 1348746,
          "caminhoXml": "LISTA_ATIV/TIT_AGRO_CRED_PRIV[39]",
          "documentoRelatorio": 1350030,
          "pagina": 11,
          "linhaRelatorio": 3,
          "coletadoEm": "2026-12-05T11:54:38.366925Z"
        }
      ],
      "indiretaPorFundo": []
    },
    "…"
  ],
  "semDevedor": [
    {
      "categoria": "INDIRETA_ATE_EMISSOR",
      "motivo": "SEM_RELATORIO_GERENCIAL",
      "motivoDescricao": "o fundo investido não tem Relatório Gerencial ativo da competência no Fundos.NET",
      "cnpjFundo": "68164780000149",
      "nomeFundo": "ITAÚBA FIAGRO RESPONSABILIDADE LIMITADA",
      "valor": 254008918.74926516,
      "percentualDoPl": 15.44,
      "posicoes": 29,
      "documentosCda": [
        1348748
      ],
      "documentoRelatorio": null,
      "detalhes": [
        "a listagem guardada (30 documentos) não tem Relatório Gerencial ativo de 2026-09; nem de outra competência"
      ]
    },
    "…"
  ],
  "investidos": [
    {
      "cnpjFundo": "41197105000160",
      "nomeFundo": "MAV FI EM CADEIAS PRODUTIVAS DO AGRONEGÓCIO - DIREITOS CREDITÓRIOS - FIAGRO-DIREITOS CREDITÓRIOS",
      "documentoCda": 1375824,
      "conciliado": false,
      "motivo": "SEM_RELATORIO_GERENCIAL",
      "motivoDescricao": "o fundo investido não tem Relatório Gerencial ativo da competência no Fundos.NET",
      "detalhe": "a listagem guardada (139 documentos) não tem Relatório Gerencial ativo de 2026-09; nem de outra competência",
      "documentoRelatorio": null,
      "perfil": null
    },
    "…"
  ],
  "ambiguos": []
}
```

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

# exposição por devedor nos documentos oficiais (precisa também da coleta do comparador, para a conciliação do RURA11)
docker run --rm --network host -v "$PWD":/w -w /w -v /var/run/docker.sock:/var/run/docker.sock -v deolho-m2:/root/.m2 \
  -e TESTCONTAINERS_HOST_OVERRIDE=127.0.0.1 -v "$DIR":/lt:ro -v /caminho/fundosnet-comparador:/cmp:ro \
  -e FUNDOSNET_LOOKTHROUGH=/lt -e COMPARADOR_FIXTURES=/cmp maven:3.9-eclipse-temurin-21 \
  mvn -B -ntp -f backend/pom.xml verify -Dit.test='LookThroughPorDevedorIT#documentosReaisSeDisponiveis' -Dtest=none \
  -Dsurefire.failIfNoSpecifiedTests=false

# cálculo e conferências nos documentos oficiais (grava backend/target/lookthrough.md)
docker run --rm -v "$PWD":/w -w /w -v deolho-m2:/root/.m2 -v "$DIR":/dados:ro -e FUNDOSNET_LOOKTHROUGH=/dados \
  maven:3.9-eclipse-temurin-21 mvn -B -ntp -f backend/pom.xml test -Dtest='LookThrough*'
```

Passada de 05/12/2026: 64 CDAs (4 do RURA11, 57 de 19 fundos de nível 1, 3 de nível 2) e 6 PDFs (relatórios de dez/2025, set/2026 e out/2026; três comunicados ao mercado de 2026, ids 1177636, 1247835 e 1388915, que não tratam dos dois casos). A listagem dos 26 fundos foi feita duas vezes: a primeira não guardava o nome do fundo, necessário para ligar Jatobá e TPUO aos CNPJs. As CDAs do RURA11 e os relatórios já tinham sido baixados para o banco local da Fase 2, que não estava disponível; foram baixados de novo uma vez para este diretório.

## Pendências

1. **Exposição por devedor dentro dos investidos.** O cálculo e a API estão prontos ([Por devedor](#por-devedor-direta--indireta)), mas nenhum investido publica Relatório Gerencial no Fundos.NET; a indireta para no emissor. Caminhos possíveis, todos fora do Fundos.NET ou de outro tipo de documento, e por isso decisão do P.O.: relatório no site da gestora (fonte sem registro de condições de uso), demonstrações financeiras anuais do investido (lista auditada, mas anual e em PDF de layout livre), relatório de agência de rating (traz concentração, raramente o nome do devedor). Para CPR, CDCA e nota comercial o emitente declarado é o devedor pelo próprio instrumento; usar isso seria uma regra nova, por tipo de título, que não foi aplicada.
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
