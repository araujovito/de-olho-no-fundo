# Metodologia de extração: FIIs de papel (Fase 8)

Como tirar dos documentos, sem adivinhar, a entrada do motor de conciliação por código (`carteira.fii`). Para cada fundo: as linhas da tabela de carteira do relatório gerencial e os lotes CRI/CRA do informe trimestral de FII, na mesma data. Valem os princípios das Fases 2 e 3:

- **Ler, não adivinhar.** Cada valor sai de um lugar identificável do documento. O que não for lido com certeza vira linha recusada, com motivo; não ganha valor por suposição.
- **A leitura se confere contra o próprio documento.** Uma verificação bloqueante falhando recusa o documento inteiro; uma informativa registra a diferença, sem esconder nem corrigir.
- **Proveniência fina.** Do informe: arquivo, número da linha e SHA-256 do ZIP. Do relatório: id do Fundos.NET, página e retângulo da linha.
- **Layout é perfil, não `if`.** Cada gestora tem um perfil de tabela (`PerfilTabela`). Um layout novo é um perfil novo, conferido num documento e só depois aplicado aos outros.

Evidências desta metodologia: KNCR11, mar, jun e set/2026, em [fiis-de-papel.md](fiis-de-papel.md).

## 1. Informe trimestral de FII (CSV da CVM)

**Arquivo:** `inf_trimestral_fii_AAAA.zip` → `inf_trimestral_fii_ativo_AAAA.csv` (e `geral`, para versão e entrega). O projeto já baixa e lê esse arquivo para a série longa do RURA11 (`InformeFiiCvm`). A Fase 8 reaproveita a leitura e acrescenta o código.

1. **Formato.** Latin-1, separador `;`, decimal com ponto. O valor pode trazer resíduo de ponto flutuante (`61161.420000003`): guardar como veio.
2. **Seleção.** `CNPJ_Fundo_Classe` do fundo, `Data_Referencia` do trimestre e `Tipo = "CRI/CRA"`. As outras linhas (FII, LCI/LCA) também são guardadas, mas não entram na conciliação por código.
3. **Versão.** O arquivo anual só guarda a última versão de cada informe, e a CVM regera os ZIPs. Guardar `Versao` e `Data_Entrega` (do `geral`). Reimportar compara valores, não o hash do ZIP (regra da série longa, [fontes.md](fontes.md)).
4. **Código.** Tirado do campo `Emissor` por `CodigoDoTitulo.extrair`. Linha CRI/CRA sem código, ou com dois, fica numa lista **"sem código"**, com a linha, e conta numa verificação. Nunca é descartada em silêncio.
5. **Emissor não é chave.** A mesma securitizadora muda de nome entre trimestres (Virgo → Riza em set/2026, com o mesmo CNPJ) e o CNPJ perde o zero à esquerda (`8769451000108`). O emissor é guardado como texto; a chave é o código.
6. **Compromissada.** `"(COMPROMISSADA)"` no emissor marca operação lastreada no título. Fica como lote (`LoteInforme.compromissada()`); o motor a separa com o motivo.
7. **Lotes.** Cada linha é um lote, com origem `inf_trimestral_fii_ativo_AAAA.csv, linha N`. Linhas do mesmo código **não são somadas na leitura**: somar e repartir é trabalho do motor.

**Verificações:**

| Regra | Tipo | O quê |
|---|---|---|
| `informe-encontrado` | bloqueante | o fundo tem linhas na data pedida |
| `codigos-lidos` | bloqueante | toda linha CRI/CRA tem exatamente um código, ou está na lista "sem código" com motivo; a lista vazia é o esperado |
| `cri-contra-informe-mensal` | informativa | soma dos lotes CRI/CRA × `CRI` + `CRI_CRA` do informe mensal do mesmo mês. No KNCR11, −100,2 / −99,7 / −99,7 R$ mi em mar, jun e set/2026: a diferença é registrada e acompanhada; um salto indica leitura ou informe trocado |

## 2. Relatório gerencial (PDF da gestora)

**Coleta.** Pelo coletor do Fundos.NET que já existe, no mesmo ritmo e com o mesmo identificador. O PDF cru fica fora do repositório e não é redistribuído. Escolha do documento por competência:
1. só documentos ativos (`AC`); os inativos (`IC`, substituídos) ficam registrados;
2. entre os ativos, a maior versão;
3. a data de referência tem de ser o último dia do mês. O KNCR11 publicou um relatório com referência 15/10/2026 (id 1353832) além do de 30/10/2026: o fora de fim de mês fica registrado e não entra.

**Leitura.** `ExtratorRelatorioGerencial` com coordenadas das palavras (PDFBox) e um perfil `PorColunas` por gestora: cada palavra vai para a coluna cujo título está mais perto. Para a tabela "CARTEIRA DE ATIVOS" da Kinea (fundos de CRI), conferida no relatório de set/2026 do KNCR11 e aplicada a mar e jun sem mudança:

| Coluna | Título no PDF | Campo |
|---|---|---|
| tipo | `ATIVO` (1ª ocorrência) | tipo: `CRI`, `CRA`, `FII`, `LCI`, `Cx.` |
| código | `CÓDIGO DO` | código do ativo |
| devedor | `DEVEDOR IMOBILIÁRIO` | devedor, como escrito, inclusive o sufixo de tranche ("– Sênior") |
| emissor | `EMISSOR` | descartado (abreviação da securitizadora) |
| indexador | `INDEX.` | `CDI+`, `IPCA+`, `%CDI` |
| taxa | `TAXA` (1ª) | taxa de aquisição |
| — | `TAXA` (2ª), `SALDO` (1ª) | descartadas (taxa MTM, saldo de aquisição) |
| valor | `SALDO MTM` (2ª ocorrência de `SALDO`) | R$ milhões, uma casa |
| % | `% DA` | % da carteira |

O saldo MTM é o valor usado. Em mar e jun/2026, ele bateu com o informe em todos os códigos que ligam (fora as quatro divergências persistentes e o par do EZ Tower). Nas linhas em que as duas colunas diferem, o MTM está mais perto do informe em 45 e 63 casos, e o de aquisição em 1. Linhas `LCI` e `Cx.` não têm devedor; as `FII` são cotas, sem código de título.

**O que a primeira aplicação do extrator ensinou (06/12/2026):**
1. **Faixa do cabeçalho de 10 pt.** Com 22 pt, a faixa engoliu a primeira linha de cada página. Em set/2026 sumiram 3 das 114 linhas, inclusive a maior (JHSF Malls II, R$ 423,8 mi). A verificação `soma-contra-total` recusou o documento: soma 10.472,0 × total 10.979,5. Com 10 pt, as três competências passam: mar 10.962,2 × 10.962,0; jun 10.974,3 × 10.974,6; set 10.978,4 × 10.979,5.
2. **Título de duas linhas desalinhado.** "CARTEIRA", embaixo de "% DA", começa à esquerda do "%", e o perfil exige as palavras do título da esquerda para a direita. O título da coluna fica "% DA".
3. **O número da linha não tem título** no layout de CRI da Kinea, e cai na coluna de tipo ("2 CRI").
4. **O código é lido, mas não guardado.** `RelatorioGerencial.Linha` não tem campo de código: o extrator usa a coluna só para deduzir o tipo (perfil da XP).

**Mudanças no extrator (tarefas da Fase 8):**
- `Linha` ganha `Optional<String> codigo`, validado por `CodigoDoTitulo.valido`. Código fora do padrão em linha de CRI/CRA recusa a linha, com motivo.
- O perfil ganha a **coluna de ordem sem título**: as palavras à esquerda da primeira coluna com título são o número impresso da linha.
- Nova verificação bloqueante `ordem-continua`: os números impressos vão de 1 a N sem buraco nem repetição. Ela pega uma linha perdida mesmo quando a soma não pega, por exemplo uma linha de valor pequeno dentro do arredondamento acumulado.
- O tipo vem da coluna de tipo, sem o número. `FII`, `LCI` e `Cx.` entram no mapa do perfil.

**Verificações do relatório** (as atuais continuam):

| Regra | Tipo | O quê |
|---|---|---|
| `tabela-encontrada`, `linhas-completas`, `escala-em-milhoes` | bloqueante | como hoje |
| `soma-contra-total` | bloqueante | soma das linhas × linha "Total", até meio décimo por linha |
| `ordem-continua` | bloqueante | nova, acima |
| `codigo-nas-linhas-de-titulo` | bloqueante | toda linha `CRI`/`CRA` tem código válido |
| `percentual-coerente` | informativa | como hoje (% da carteira × valor ÷ total) |
| `total-contra-informe-mensal` | informativa | total do relatório × ativo do informe mensal do mesmo mês |

## 3. Da extração ao motor

- Só as competências de fim de trimestre têm informe trimestral; as outras mostram só o relatório, com aviso, como no RURA11.
- `LinhaRelatorio` recebe a ordem, o código, o devedor, o indexador, o valor **como impresso** (sem reescalar: a escala dá o arredondamento) e a origem (página e retângulo).
- `LoteInforme` recebe o código, o emissor, a quantidade, o valor em reais e a origem.

## 4. Testes que a Fase 8 exige

- **Arquivos de referência (golden files)** dos três trimestres do KNCR11: número de linhas, soma e total, e um teste que falha se uma única linha sumir. Os PDFs ficam em `FUNDO_FIXTURES`, fora do repositório, como os do RURA11.
- **Perfil novo por gestora:** conferido num documento e aplicado aos outros trimestres sem ajuste. Se precisar de ajuste, ele é registrado aqui com o motivo, como o desvio do KNCA11 em dez/2025.
- **Cada fundo novo da mesma gestora é conferido.** Ainda não se sabe se KNIP11, KNHY11, KNUQ11 e KNSC11 usam o mesmo layout do KNCR11: isso é o primeiro passo de cada um, e não uma premissa.
