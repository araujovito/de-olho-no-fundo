# Auditoria da conciliação de jun/2026 contra a Demonstração Financeira

Fase 3, item "Terceira fonte como gabarito" do roteiro. A conciliação (`docs/conciliacao.md`) liga linhas do Relatório Gerencial a posições da CDA sem chave comum. Cobertura alta não diz se os pares estão certos. Aqui uma terceira fonte, que nenhuma das duas usou, é usada para contar **falsos pares**.

## Fonte

Demonstrações Financeiras do RURA11 em 30/06/2026, com parecer do auditor independente (Fundos.NET, id 1329258, PDF de 64 páginas, baixado uma vez em 04/12/2026). O arquivo não fica no repositório; para rodar os testes, ele vai em `FUNDO_FIXTURES` como `df-2026-06.pdf`.

O que a DF traz e as outras duas fontes não trazem juntas:

| Nota | Conteúdo por ativo |
|---|---|
| 5(d), CRA | número na nota, securitizadora, **devedor**, **código do ativo**, vencimento, valor em R$ mil (2026 e 2025) e, numa nota por número, garantias, data de emissão e **taxa de aquisição** |
| 4(e) e 5(c), CRI e CPR | o mesmo, para o CRI Cibrafértil e a CPR Vilas Boas |
| 5(a) e 5(b), cotas | **nome do fundo investido** (e classe de cota), quantidade e valor em R$ mil |
| 21 | provisões para perda: cota Jatobá (que substituiu o CRA Portal Agro) e quatro CRAs, por código |

O devedor de alguns CRAs aparece só como "Pessoa Física" (nove no total, seis com saldo em 2026, um deles sem par no motor). O CNPJ do fundo investido não aparece.

## Relatório do auditor (pp. 2 a 6 do PDF)

- **Opinião com ressalva**, da PricewaterhouseCoopers Auditores Independentes, assinada em São Paulo em 25/09/2026 (p. 6).
- **Base da ressalva (pp. 2–3): limitação de escopo** sobre cotas de fundos investidos. O auditor não obteve evidência apropriada e suficiente da posição patrimonial desses fundos em 30/06/2026 nem concluiu sobre o valor justo por outros procedimentos:
  - **Fundos Investidos I**: 10 fundos, R$ 230.797 mil, 13,98% do PL. Sem informações financeiras recentes auditadas.
  - **Fundos Investidos II**: 3 fundos, R$ 85.484 mil, 5,18% do PL. Sem informações financeiras auditadas porque não completaram o primeiro exercício social.
  - Consequência, nas palavras do relatório: "não foi praticável determinar a necessidade de eventuais ajustes" nesses investimentos, nos resultados do exercício e no valor da cota.
- **Não há parágrafo de ênfase.** Na seção de Principais Assuntos de Auditoria (p. 3), o auditor declara que, além do assunto da base para a ressalva, não há outro PAA a comunicar.
- **O que a ressalva não trata:** os CRAs e as provisões da nota 21. A nota 21 (pp. 61–62) registra provisão para perdas de CRA de R$ 48.160 mil, agregada para quatro códigos (CRA023006BT, CRA024002S4, CRA0240058Y e CRA022007KK), sem valor por ativo. É informação da administração nas notas, não achado do auditor.

Ressalva não é afirmação de que os valores estão errados: é a declaração de que o auditor não conseguiu verificá-los. Para esta auditoria da conciliação, a DF serve como fonte de nomes, códigos e valores; a limitação de escopo atinge o valor justo das cotas, não a identidade dos fundos investidos que a nota 5 lista.

## Método

**Ligação DF ↔ CDA, independente do motor.** Para crédito (CRA, CRI, CPR): mesmo vencimento e mesmo valor ao R$ mil. Para cotas: mesmo valor ao R$ mil (ou a soma de classes do mesmo fundo, quando a DF abre a posição em classes). Nas 63 posições pareadas pelo motor a ligação foi única: nenhuma posição da CDA coube em duas linhas da DF, nem o contrário. A securitizadora não entrou na chave, porque diverge entre CDA e DF em seis casos (ver achados).

**Veredito por par.** Com a posição da CDA ligada a uma linha da DF, compara-se o devedor (ou fundo) que a DF dá com o devedor da linha do relatório que o motor escolheu:

| Veredito | Quando |
|---|---|
| **C**, confirma | a DF nomeia o mesmo devedor ou fundo (grafia ou razão social podem variar, o nome é o mesmo) |
| **I**, compatível | a DF não nomeia o devedor (pessoa física) ou usa um nome que não é o do relatório, mas nada nela aponta para outra linha do relatório; o que ela traz (taxa, setor, garantia) é coerente |
| **N**, não decide | o nome do fundo na DF não cita o devedor e nada mais na DF ajuda |
| **X**, contradiz | a DF liga a posição a outro devedor do relatório |

Taxa de falso par = X ÷ (C + X). I e N ficam fora do denominador e aparecem à parte, com o pior caso (todos falsos).

**A taxa da DF não é árbitro.** A DF informa a taxa "de aquisição" pelo fundo, que pode diferir do cupom do título (compra com ágio ou deságio). As divergências de taxa ficam registradas, mas não entram no veredito.

**Amostra estratificada** (definida no pedido da auditoria):

- todos os pares de confiança baixa ou média: 9;
- todos os pares das etapas 2, 3, 4 e 5: 7 + 11 + 4 + 0 = 22 (inclui os 9 acima);
- 15 dos 41 pares da etapa 1, sorteados com `random.Random(20260630).sample(lista, 15)` (Python 3), onde `lista` são os números dos pares da etapa 1 na ordem em que o motor os devolve (a numeração da tabela abaixo). **Semente: 20260630.** Sorteados: 2, 6, 8, 11, 12, 14, 16, 27, 32, 34, 35, 37, 39, 46, 56.

Como a DF cobre todas as posições, os outros 26 pares da etapa 1 também foram conferidos (censo). Os dois resultados aparecem separados: o da amostra é o do protocolo; o do censo elimina qualquer dúvida sobre o sorteio, que foi feito depois de a lista de pares ser conhecida.

**Execução.** `ConciliacaoDocumentosOficiaisTest` com as tolerâncias calibradas (R$ 0,14 mi e 6,5%), CDA e relatório de jun/2026. Resultado igual ao de `docs/conciliacao.md`: 63 pares, 94,54% do valor, uma sobra de cada lado.

## Pares auditados

Valores do relatório e da CDA em R$ mi; da DF, em R$ mil. "Nº DF" é o número do ativo na nota indicada. **A** marca os pares da etapa 1 sorteados. Securitizadoras e taxas só aparecem em "Observação" quando as fontes divergem.

| # | Etapa | Conf. | Relatório | CDA | DF | Veredito | Observação |
|---|---|---|---|---|---|---|---|
| 1 | 3 | alta | Fiagro Quatro Gerações 78,7 | `COTAS[4]` 76,07 | 5(a) Quatro Gerações, 76.073 | C | |
| 2 A | 1 | alta | Hohl 66,1 | `TIT_AGRO_CRED_PRIV[5]` 66,12 | CRA 2, Höhl Máquinas Agrícolas | C | |
| 3 | 3 | média | Fiagro FII Capsicum 59,3 | `COTAS[13]` 57,28 | 5(a) Capsicum, 57.283 | C | |
| 4 | 1 | alta | Morro Verde 52,8 | `TIT[26]` 52,81 | CRA 3, Mineração Morro Verde | C | |
| 5 | 1 | alta | Lermen 44,3 | `TIT[35]` 44,29 | CRA 4, pessoa física | I | taxa CDI + 4,85% na DF, a mesma do relatório e única na nota; provisão (nota 21 b.3) |
| 6 A | 1 | alta | José Domingos Lot 40,4 | `TIT[12]` 40,38 | CRA 5, pessoa física | I | taxa CDI + 5,00% igual; provisão (21 b.1, recuperação judicial) |
| 7 | 4 | média | Fiagro Sete Águas 39,4 + 17,1 | `COTAS[12]` 55,89 | 5(b) 1 e 4, Sete Águas, subordinadas D 38.967 e C 16.925 | C | a DF abre a posição nas mesmas duas parcelas do relatório |
| 8 A | 1 | alta | Avivar Alimentos 37,9 | `TIT[47]` 37,86 | CRA 6, Avivar Alimentos | C | |
| 9 | 2 | alta | Frialto 37,7 | `TIT[8]` 37,67 | CRA 7, Vale Grande Indústria e Comércio de Alimentos | I | a DF lista outro CRA da Frialto (nº 39) com o mesmo vencimento; ligar a razão social à marca pede o CNPJ. Securitizadora: CDA Opea, DF Eco. Taxa: relatório 6,50; CDA 5; DF 0,90 |
| 10 | 1 | alta | Agronorte 36,9 | `TIT[11]` 36,85 | CRA 8, Agro Norte Pesquisa e Sementes | C | |
| 11 A | 1 | alta | LAR Cooperativa 35,6 | `TIT[24]` 35,64 | CRA 9, Lar Cooperativa Agroindustrial | C | |
| 12 A | 1 | alta | Agro Ávila 35,4 | `TIT[46]` 35,43 | CRA 10, Agro Avila | C | |
| 13 | 1 | alta | Agrosepac 34,2 | `TIT[45]` 34,24 | CRA 11, Agrosecpac (grafia da DF) | C | taxa DF 6,00; relatório e CDA 6,50 |
| 14 A | 1 | alta | Tecoha - Melcher 33,6 | `TIT[40]` 33,58 | CRA 12, Tecoha - Melcher | C | |
| 15 | 1 | alta | Comber 33,2 | `TIT[1]` 33,19 | CRA 13, Comber Biomassa | C | |
| 16 A | 1 | alta | Impacto Bioenergia 32,1 | `TIT[32]` 32,06 | CRA 14, Impacto Bioenergia | C | taxa DF 8,34; relatório e CDA 5,00 |
| 17 | 3 | alta | TerraMagna 32,0 | `COTAS[1]` 32,00 | 5(b) 2, Insumos Milenio Terramagna, 32.003 | C | |
| 18 | 1 | alta | JB 31,9 | `TIT[14]` 31,89 | CRA 15, Companhia Alcoolquímica Nacional | I | o nome na DF não é "JB"; setor do relatório (açúcar e etanol) coerente |
| 19 | 1 | alta | Coplana 29,8 | `TIT[13]` 29,77 | CRA 16, Coplana | C | |
| 20 | 1 | alta | Horita 27,8 | `TIT[42]` 27,84 | CRA 17, pessoa física | I | indexador: relatório USD + 7,40%; DF IPCA + 7,4% |
| 21 | 3 | média | Fiagro Maqcampo 25,8 | `COTAS[8]` 25,78 | 5(b) 3, FIAGRO Field Máquinas I, 25.778 | N | o nome do fundo não cita o devedor |
| 22 | 1 | alta | Coop. Integrada 23,6 | `TIT[41]` 23,63 | CRA 18, Coop. Integrada | C | taxa DF 2,48; relatório e CDA 2,35 |
| 23 | 1 | alta | Leal 23,0 | `TIT[29]` 23,02 | CRA 19, Leal Empreendimentos e Participações | C | securitizadora: CDA Opea, DF Vert. Taxa DF 4,50; relatório e CDA 4,75 |
| 24 | 1 | alta | Vilas Boas (CPR) 20,4 | `TIT[25]` 20,44 | 5(c), CPR Vilas Boas | C | |
| 25 | 1 | alta | Solinftec 19,3 | `TIT[38]` 19,28 | CRA 20, Solinftec | C | emissor: CDA Opea, DF Vórtx |
| 26 | 2 | alta | UISA 17,6 | `TIT[18]` 17,59 | CRA 21, Usinas Itamarati | C | taxa: relatório 5,25; CDA e DF 4,50 |
| 27 A | 1 | alta | Nativa MT 17,1 | `TIT[27]` 17,07 | CRA 22, Nativa Agronegócios | C | a CDA traz o CNPJ do emissor sem o nome |
| 28 | 3 | baixa | Fiagro Biotrop 16,8 | `COTAS[7]` 16,52 | 5(b) 5, FIAGRO Opea Biofinance, 16.515 | N | o nome do fundo não cita a Biotrop; ver achado 1 |
| 29 | 1 | alta | Santa Colomba 15,5 | `TIT[37]` 15,47 | CRA 23, Santa Colomba | C | |
| 30 | 4 | alta | Portal Agro 15,5 + 5,6 | `COTAS[14]` 20,94 | 5(a) Jatobá, 20.939; nota 21(a) | C | a DF registra que esta cota substituiu o CRA Portal Agro em fev/2026 |
| 31 | 3 | baixa | FIAGRO Ponto Rural 15,2 | `COTAS[11]` 15,17 | 5(b) 6, Ponto Rural, 15.170 | C | ver achado 1 |
| 32 A | 1 | alta | Terra Forte (CMAA) 14,7 | `TIT[36]` 14,69 | CRA 24, Terra Forte Empreendimentos e Participações | C | securitizadora: CDA Eco, DF Opea. Indexador: relatório CDI + 3,00%; DF IPCA + 4,2957% |
| 33 | 4 | média | Fiagro Goplan 14,0 + 10,8 | `COTAS[15]` 24,79 | 5(b) 7 e 8, Goplan, sênior 4 14.000 e sênior 3 10.792 | C | a DF abre a posição nas mesmas duas parcelas |
| 34 A | 1 | alta | Agrivale 13,7 | `TIT[6]` 13,72 | CRA 25, Agrivale | C | |
| 35 A | 1 | alta | Fertz 13,2 | `TIT[15]` 13,24 | CRA 26, Fertz Fertilizantes | C | |
| 36 | 2 | alta | Agrológica 13,1 | `TIT[28]` 13,12 | CRA 27, Agrológica | C | taxa: relatório e DF 6,50; CDA 8 |
| 37 A | 1 | alta | Capal 12,9 | `TIT[20]` 12,90 | CRA 28, Capal | C | |
| 38 | 2 | alta | Copagri 12,3 | `TIT[39]` 12,31 | CRA 29, Copagri | C | taxa: relatório e DF 5,50; CDA 6,5. Provisão (21 b.4) |
| 39 A | 1 | alta | Pedro Merola 12,2 | `TIT[16]` 12,16 | CRA 30, pessoa física | I | taxa CDI + 4% igual |
| 40 | 2 | alta | Cibra (CRI) 10,7 | `DEMAIS_N_CODIF[2]` 10,69 | 4(e), CRI Cibrafértil | C | |
| 41 | 1 | alta | Dacalda 10,7 | `TIT[7]` 10,66 | CRA 31, Dacalda | C | |
| 42 | 3 | baixa | FIAGRO Nagro 10,1 | `COTAS[6]` 10,11 | 5(b) 9, Nagro Oikos, 10.107 | C | |
| 43 | 1 | alta | Tecnomyl 10,1 | `TIT[31]` 10,07 | CRA 32, Tecnomyl | C | |
| 44 | 1 | alta | Nativa 9,8 | `TIT[30]` 9,83 | CRA 33, Nativa Agrícola | C | |
| 45 | 2 | alta | Alibem 9,8 | `DEMAIS_N_CODIF[3]` 9,81 | CRA 34, Alibem | C | taxa prefixada: relatório 14,80; DF 14,08 |
| 46 A | 1 | alta | Solubio 9,2 | `TIT[2]` 9,25 | CRA 35, Solubio | C | taxa DF 4,44; relatório e CDA 5,25 |
| 47 | 1 | alta | FS Bio 9,0 | `TIT[33]` 8,95 | CRA 36, FS Indústria de Biocombustíveis | C | |
| 48 | 4 | média | FIAGRO DC Mav 8,9 + 1,1 | `COTAS[2]` 10,00 | 5(b) 10 e 15, Mav II, 8.900 e 1.100 | C | |
| 49 | 1 | alta | Itaueira 8,5 | `TIT[9]` 8,47 | CRA 37, Itaueira | C | |
| 50 | 1 | alta | Usina São José 5,9 | `TIT[44]` 5,90 | CRA 38, Usina São José | C | |
| 51 | 3 | média | FIAGRO DC Mav 5,7 | `COTAS[5]` 5,69 | 5(b) 11, Mav, 5.686 | C | |
| 52 | 1 | alta | Frialto 5,1 | `TIT[10]` 5,09 | CRA 39, Frialto | C | |
| 53 | 1 | alta | Edson Ignácio 5,1 | `TIT[4]` 5,06 | CRA 40, pessoa física | I | taxa CDI + 3,50% igual |
| 54 | 3 | alta | Fiagro BBM 3,8 | `COTAS[3]` 3,81 | 5(b) 12, Bocom BBM FIAGRO III B | C | |
| 55 | 1 | alta | Paranatex 2,9 | `TIT[21]` 2,92 | CRA 41, Paranatex | C | |
| 56 A | 1 | alta | Santa Helena 2,5 | `TIT[3]` 2,45 | CRA 42, Energética Santa Helena | C | |
| 57 | 2 | alta | UISA 2,4 | `TIT[17]` 2,42 | CRA 43, Usinas Itamarati | C | taxa: relatório e DF 7,00; CDA 6 |
| 58 | 1 | alta | Minerva 2,4 | `TIT[19]` 2,37 | CRA 44, Minerva | C | emissor: CDA Habitasec, DF Eco |
| 59 | 3 | alta | FIAGRO Lavoro 2,3 | `COTAS[9]` 2,31 | 5(b) 13, Lavoro Agro II | C | |
| 60 | 1 | alta | UISA 2,2 | `TIT[23]` 2,24 | CRA 45, Usinas Itamarati | C | |
| 61 | 1 | alta | Cocari 1,9 | `TIT[22]` 1,95 | CRA 46, Cocari | C | |
| 62 | 3 | alta | Jumasa 1,6 | `COTAS[10]` 1,61 | 5(b) 14, Möbius JMS, 1.610 | I | a sigla não é o nome; o saldo caiu de 51.979 (jun/2025) para 1.610, coerente com o pagamento antecipado da Jumasa que o relatório de jun/2026 descreve |
| 63 | 1 | alta | FS Bio 1,1 | `TIT[43]` 1,11 | CRA 47, FS Indústria de Biocombustíveis | C | emissor: CDA Vórtx, DF Eco |

`TIT[n]` abrevia `LISTA_ATIV/TIT_AGRO_CRED_PRIV[n]`; `COTAS[n]` é `LISTA_ATIV/COTAS[n]`.

## Taxa de falso par

Nenhum par foi contradito pela DF. Intervalos de 95% para a proporção de falsos pares entre os pares decididos (C + X), com 0 falsos: Clopper-Pearson (exato) e Wilson. **As amostras são pequenas**: zero falsos em 4 ou 6 pares é compatível com uma taxa real alta, e os intervalos dizem isso.

| Estrato | Pares | C | I | N | X | Falso par | IC 95% Clopper-Pearson | IC 95% Wilson |
|---|---|---|---|---|---|---|---|---|
| Etapa 1, amostra sorteada | 15 | 13 | 2 | 0 | 0 | 0/13 | 0 a 24,7% | 0 a 22,8% |
| Etapa 1, censo | 41 | 35 | 6 | 0 | 0 | 0/35 | 0 a 10,0% | 0 a 9,9% |
| Etapa 2 | 7 | 6 | 1 | 0 | 0 | 0/6 | 0 a 45,9% | 0 a 39,0% |
| Etapa 3 | 11 | 8 | 1 | 2 | 0 | 0/8 | 0 a 36,9% | 0 a 32,4% |
| Etapa 4 | 4 | 4 | 0 | 0 | 0 | 0/4 | 0 a 60,2% | 0 a 49,0% |
| Etapa 5 | 0 | | | | | sem pares em jun/2026 | | |
| Confiança baixa ou média | 9 | 7 | 0 | 2 | 0 | 0/7 | 0 a 41,0% | 0 a 35,4% |
| Amostra do protocolo (etapa 1 sorteada + etapas 2 a 5) | 37 | 31 | 4 | 2 | 0 | 0/31 | 0 a 11,2% | 0 a 11,0% |
| Todos os pares de jun/2026 | 63 | 53 | 8 | 2 | 0 | 0/53 | 0 a 6,7% | 0 a 6,8% |

**Pior caso**, se todo I e todo N fosse falso par: etapa 1, 6 de 41; etapa 2, 1 de 7; etapa 3, 3 de 11; total, 10 de 63. Nenhum deles tem indício de troca: nos I a DF não nomeia o devedor ou usa outra razão social, e nos dois N (Maqcampo e Biotrop) nenhuma outra linha do relatório cabe na posição.

Por valor (linhas do relatório): os pares confirmados somam R$ 1.067,7 mi, 77,0% do conciliável (R$ 1.387,1 mi); os compatíveis, R$ 201,0 mi (14,5%); os que a DF não decide, R$ 42,6 mi (3,1%). O resto, R$ 75,8 mi (5,5%), é a Consentini, sem par (achado 2).

## Achados

### 1. Biotrop × Ponto Rural: a DF fixa o fundo da Ponto Rural; em set/2026 o par está trocado

A DF de jun/2026 lista o fundo **Ponto Rural** com R$ 15.170 mil (e R$ 15.160 mil em jun/2025). Na CDA de jun/2026, a única cota com esse valor ao R$ mil é a do fundo **CNPJ 57131490000182** (R$ 15.169.508). O motor liga essa posição à linha "FIAGRO Ponto Rural" em jun (par 31, confirmado), e também em dez/2025 e mar/2026.

A outra cota, **CNPJ 52908543000105** (R$ 16.515 mil), aparece na DF como "FIAGRO Opea Biofinance". O nome não cita a Biotrop, então a DF não confirma esse par por nome (par 28, N). Mas nenhuma outra linha do relatório cabe nessa posição, e o fundo é o mesmo que o motor liga à Biotrop em dez, mar e jun.

Em set/2026 o motor liga "FIAGRO Ponto Rural" (R$ 15,8 mi) ao fundo 52908543000105 e "Fiagro Biotrop" (R$ 15,7 mi) ao 57131490000182. O CNPJ de um fundo não muda entre trimestres; com a DF de jun, esse par de set/2026 é **falso**, e o da Biotrop, por consequência, também. É um falso par fora do trimestre auditado: a DF de jun, sozinha, não audita set/2026, mas a identidade do fundo por CNPJ faz a ligação.

Por que o motor erra: em set/2026 as duas cotas valem R$ 15,67 e 15,70 mi, e as duas atribuições têm o mesmo erro total (cerca de R$ 0,13 mi). É o empate que a confiança baixa sinaliza. O defeito está descrito em `ParTrocadoSet2026Test`, que **falha hoje** de propósito: ele tira da DF o valor da Ponto Rural, acha na CDA de jun o CNPJ com esse valor e exige que o motor ligue "FIAGRO Ponto Rural" ao mesmo CNPJ em set/2026. O motor não foi alterado; a correção prevista é a ligação entre trimestres pelo CNPJ do fundo investido (pendência 1 de `docs/conciliacao.md`).

### 2. Consentini e o CRA da Canal de R$ 72,22 mi: a DF aponta que são o mesmo título; a diferença é de valor

O motor deixa sem par, em jun/2026, a linha "Consentini, CRA, CDI + 4,80%, R$ 75,8 mi" e a posição da CDA de R$ 72,22 mi da Canal Securitizadora (vencimento 06/05/2030). O que a DF acrescenta:

- A posição é o CRA **CRA024002S4**, Canal, vencimento 06/05/2030, **R$ 72.218 mil**: o mesmo valor da CDA, ao R$ mil.
- O devedor é **pessoa física**; a taxa de aquisição é **CDI + 4,80%**, a única com esse spread entre os 47 CRAs da nota. O relatório descreve a Consentini como produtor rural, com garantia de alienação fiduciária de terras; a DF lista aval e alienação fiduciária para esse CRA.
- A nota 21 (b.2) registra que o produtor rural pediu recuperação judicial ou proteção contra credores, com provisão de 20%. O valor de R$ 72.218 mil é bruto: a provisão está numa linha separada.

O histórico reforça: em dez/2025 e mar/2026 o motor liga a Consentini a essa mesma posição (mesma securitizadora e vencimento) na etapa 1, confiança alta (R$ 66,1 e 69,1 mi no relatório; R$ 66,07 e 69,11 mi na CDA). Em set/2026 a linha passa para cotas ("Fiagro Consentini") e o CRA sai da CDA.

Conclusão da auditoria: a DF **não nomeia** a Consentini, mas tudo o que ela traz é coerente com a Consentini ser a devedora do CRA de R$ 72,22 mi, e nada aponta para outra linha. A DF concorda com a CDA no valor (R$ 72,2 mi), não com o relatório (R$ 75,8 mi). De mar para jun a posição cresce 4,5% na CDA, ritmo próximo ao do trimestre anterior (4,6%), e 9,7% no relatório. A DF não explica a diferença de R$ 3,58 mi. Para o motor, isso é um **par ausente** (falso negativo), não um falso par: a regra de valor está certa em recusar R$ 3,58 mi de diferença. A informação que ligaria os dois é a mesma do achado 1, a continuidade entre trimestres. Por isso não há teste que falha para este caso: o motor faz o que a regra declara.

### 3. Securitizadora: CDA e DF divergem em seis CRAs

Mesmo vencimento e mesmo valor, securitizadora diferente: pares 9 (CDA Opea, DF Eco), 23 (Opea × Vert), 25 (Opea × Vórtx), 32 (Eco × Opea), 58 (Habitasec × Eco) e 63 (Vórtx × Eco). No par 27 a CDA traz o CNPJ do emissor sem o nome. Os dois documentos vêm do mesmo administrador. Para a Fase 4 isso quer dizer que a "securitizadora" mostrada na página precisa dizer de qual fonte vem. Reforça a decisão de `docs/fontes.md`: nome não é chave.

### 4. Taxa: a DF tem uma terceira versão em 10 pares

A DF informa a taxa de aquisição, e ela difere da taxa do relatório em 10 dos 63 pares (Frialto 37,7, Agrosepac, Impacto, Coop. Integrada, Leal, UISA 17,6, Solubio e Alibem no valor; Terra Forte e Horita no indexador). Em três pares da etapa 2, em que relatório e CDA divergem, a DF concorda com o relatório (Agrológica 6,50, Copagri 5,50, UISA 2,4 a 7,00); em um, concorda com a CDA (UISA 17,6 a 4,50). Como taxa de aquisição e cupom são coisas diferentes, isso não decide qual fonte está certa. Pode ser informação para o selo de divergência da Fase 4, com o rótulo certo.

### 5. As linhas somadas da etapa 4 batem com as classes de cota da DF

Sete Águas (subordinadas C e D), Goplan (sêniores 3 e 4) e DC Mav (duas linhas de Mav II) aparecem na DF como classes separadas do mesmo fundo, com os valores das linhas do relatório; a CDA declara uma posição por fundo. A Portal Agro é a cota do Jatobá, que a DF diz ter substituído o CRA Portal Agro. Os quatro pares da etapa 4 são, portanto, a mesma estrutura vista de três lugares.

## Testes

- `AuditoriaDemonstracaoFinanceiraTest`: os 53 pares confirmados, cada um com a posição da CDA e o padrão que acha a evidência no texto da DF (código, vencimento e valor no crédito; nome do fundo e valor nas cotas). Falha se o motor deixar de produzir um deles ou se a DF lida não for a auditada. Roda com `df-2026-06.pdf`, `cda-2026-06.xml` e `relatorio-2026-06.pdf` em `FUNDO_FIXTURES`; sem eles, é pulado.
- `ParTrocadoSet2026Test`: **falha hoje**, de propósito (achado 1). Com os documentos presentes, `mvn test` fica vermelho até a ligação entre trimestres existir.

Para reproduzir: `FUNDO_FIXTURES=<pasta com os documentos> mvn -f backend/pom.xml test -Dtest='AuditoriaDemonstracaoFinanceiraTest,ParTrocadoSet2026Test'`.

## Limites

- **Um trimestre só.** A DF é anual e só existe para 30/06. Dez/2025, mar/2026 e set/2026 não têm gabarito equivalente; o achado 1 só alcança set/2026 porque o CNPJ do fundo é estável.
- **Amostra pequena.** O censo dá 0 falsos em 53 decididos, e o limite superior de 95% fica perto de 7%. Por etapa, os limites vão de 10% a 60%. "Nenhum falso par na amostra" não quer dizer "taxa zero".
- **Oito pares ficam sem decisão por nome** (cinco de pessoa física, JB, Frialto 37,7 e Jumasa) e dois sem nenhuma (Maqcampo, Biotrop). Para fechá-los seria preciso o CNPJ do devedor ou do fundo, por exemplo nos termos de securitização (código do CRA) ou no regulamento de cada fundo.
- **Ligar razão social e marca** (Vale Grande e Frialto; Companhia Alcoolquímica Nacional e JB) depende de fonte externa. A auditoria não usou nenhuma e registrou esses pares como compatíveis, não como confirmados.
