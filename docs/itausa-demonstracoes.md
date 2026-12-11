# Itaúsa e investidas: demonstrações completas da camada funda (fase I2)

Conferido em 10/12/2026. Fase I2 do [roteiro da Itaúsa](ROTEIRO-itausa.md#i2-séries-contábeis-completas-da-camada-funda).
A camada larga ([companhias.md](companhias.md)) guarda sete números por companhia. A camada funda guarda **todas as
contas** da DFP e do ITR de 2021 a 2026, nas oito demonstrações, individual e consolidado, com arquivo, linha,
versão, documento, data de entrega e SHA-256. Ela também serve duas leituras de cada período: a última versão e o
que estava divulgado numa data de corte.

- Código: `backend/src/main/java/br/dev/deolho/fundo/companhia/demonstracoes/` tem as regras, sem Spring, banco nem
  HTTP; o pacote está no PITest pela regra `companhia.*` e no `ArquiteturaTest` pela regra de `companhia..`. Na raiz
  ficam `DemonstracoesCvm` (ZIP e decodificação), `DemonstracoesCompletas` (gravação e consulta),
  `DemonstracoesController` (API) e `ImportarDemonstracoesItausa` (importador). A tabela está em
  `V22__demonstracoes_completas.sql`.
- Lista da camada: `backend/src/main/resources/itausa/camada-funda.json`, versionada e conferida por teste contra o
  recorte do FRE (`CamadaFundaTest`).
- Importação: `./scripts/importar-itausa-demonstracoes.sh` baixa da CVM a DFP de 2021 a 2025 e o ITR de 2021 a 2026.
  Com `CVM_CIA_DADOS=<diretório>`, lê os ZIPs já baixados, com os nomes da CVM. Para escolher conjunto e ano:
  `./scripts/importar-itausa-demonstracoes.sh itr 2026`. Rodar de novo não grava nada em dobro.

## Quem está na camada funda

A lista vem do FRE 2026 v2 da Itaúsa: documento 159348, entregue em 03/07/2026, arquivo
`fre_cia_aberta_participacao_sociedade_2026.csv`. Ela traz a holding e as 11 sociedades em que a Itaúsa declara
participação. O registro de cada uma foi conferido no cadastro da CVM (`cad_cia_aberta.csv`) e nos índices da DFP e do
ITR de 2021 a 2026.

| Sociedade | CNPJ | % no FRE | Registro (cadastro da CVM) | Demonstrações |
|---|---|---:|---|---|
| Itaúsa (holding) | 61.532.644/0001-15 | — | Cat. A, ativo; bolsa e balcão | sim |
| Itaú Unibanco Holding | 60.872.504/0001-23 | 37,52 | Cat. A, ativo; bolsa | sim |
| Aegea Saneamento e Participações | 08.827.501/0001-58 | 13,27 | Cat. A (desde 25/02/2026), ativo; balcão | sim |
| Motiva Infraestrutura de Mobilidade | 02.846.056/0001-97 | 10,38 | Cat. A, ativo; bolsa | sim |
| Alpargatas | 61.079.117/0001-05 | 30,16 | Cat. A, ativo; bolsa e balcão | sim |
| Dexco | 97.837.181/0001-47 | 37,75 | Cat. A, ativo; bolsa e balcão | sim |
| NTS | 04.992.714/0001-84 | 8,50 | Cat. B, ativo; balcão | sim, só individual |
| Copa Energia | 03.237.583/0001-67 | 48,93 | não está no cadastro | **lacuna** |
| IUPAR | 04.676.564/0001-08 | 66,53 | não está no cadastro | **lacuna** |
| Águas do Rio Investimentos | 50.875.903/0001-94 | 2,56 | não está no cadastro | **lacuna** |
| Itautec | 54.526.082/0001-31 | 100,00 | cancelado em 15/08/2019 (voluntário) | **lacuna** |
| ITH Zux Cayman | sem CNPJ (o FRE traz `00000000000000`) | 100,00 | exterior | **lacuna** |

O que a conferência acrescenta ao roteiro:

- O roteiro marca IUPAR, Águas do Rio e Itautec como "a conferir". Conferidos: IUPAR e Águas do Rio não estão no
  cadastro de companhias abertas, e a Itautec teve o registro cancelado em 2019. Nenhuma das três aparece nos índices
  da DFP e do ITR de 2021 a 2026, como a Copa.
- A coluna `Possui_Registro_CVM` do FRE vem vazia nas 11 linhas. Por isso o registro foi conferido no cadastro, e
  não no FRE.
- A seção 5 do roteiro fala em "11 CNPJs" com todas as contas. Têm demonstrações na CVM **7**, contando a holding.
  As outras 5 sociedades são lacunas declaradas. A API devolve o motivo da lacuna e nenhum número.

## O que é importado

São os 16 CSVs de demonstração de cada ZIP anual: BPA, BPP, DRE, DRA, DFC pelo método direto (DFC_MD) e pelo
indireto (DFC_MI), DMPL e DVA, cada um em individual e consolidado. Entram todas as linhas das 7 companhias: todos
os níveis de conta, contas fixas e não fixas, e as colunas `ÚLTIMO` e `PENÚLTIMO`. O índice de cada ZIP lista todas
as versões entregues, e cada versão vira uma linha de `demonstracao_entrega`.

**A CVM publica nos CSVs só as contas da versão mais recente de cada documento.** O índice prova que as outras
versões foram entregues, com data, número do documento e link, mas as contas delas não estão nos dados abertos. Essas
versões ficam gravadas **sem contas** (`conteudo_sha256` nulo). Nenhum valor de outra versão é posto no lugar.

Regras de leitura (`LeitorContas`). Uma linha fora delas recusa o arquivo inteiro:

- toda linha tem o número de colunas do cabeçalho;
- `ORDEM_EXERC` é `ÚLTIMO` ou `PENÚLTIMO`. O arquivo é lido em latin-1; se viesse em outra codificação, nenhum dos
  dois casaria e o arquivo seria recusado, sem gravar texto trocado;
- `MOEDA = REAL`, escala `MIL` ou `UNIDADE`, `ST_CONTA_FIXA` S ou N, versão positiva, código de conta numérico;
- no `ÚLTIMO`, `DT_FIM_EXERC` é a data de referência do documento; no `PENÚLTIMO`, é anterior a ela;
- nos fluxos (todas as demonstrações menos BPA e BPP), `DT_INI_EXERC` é anterior ao fim;
- na DMPL, `COLUNA_DF` (o componente do patrimônio) não é vazia.

O valor é guardado como veio, com a escala, e também em reais, sem arredondar. O banco confere a conversão (`CHECK`),
e confere também que a coluna `ÚLTIMO` termina na data de referência. Os CSVs são lidos linha a linha: a DMPL
individual do ITR de 2021 tem 194 MB, acima do limite por arquivo da camada larga.

**Gravação sem sobrescrita:**

- a mesma versão com o mesmo conteúdo não é gravada de novo;
- com conteúdo diferente, a importação falha e a versão gravada fica como estava;
- uma versão com contas não as perde quando uma coleta posterior deixa de trazê-las (é o que acontece quando a CVM
  recebe uma versão nova).

O conteúdo é comparado pelo SHA-256 das contas sem arquivo nem número de linha. Assim, um arquivo reordenado não conta
como mudança.

### Números da importação completa

Arquivos de `COLETA-2026-12-10.txt`, conferidos por `DemonstracoesDocumentosOficiaisIT` em 10/12/2026: 11 ZIPs,
nenhum documento recusado e **347.735 contas**.

| Companhia | Versões entregues (índice) | Com contas | Sem contas | Contas |
|---|---:|---:|---:|---:|
| Itaúsa | 28 | 23 | 5 | 52.384 |
| Itaú Unibanco | 24 | 23 | 1 | 48.937 |
| Aegea | 29 | 23 | 6 | 59.904 |
| Motiva | 24 | 23 | 1 | 57.488 |
| Alpargatas | 31 | 23 | 8 | 52.094 |
| Dexco | 24 | 23 | 1 | 54.032 |
| NTS | 24 | 23 | 1 | 22.896 |

Os 23 documentos com contas de cada companhia são 5 DFP (2021 a 2025) e 18 ITR (três por ano, de 2021 a 2026). Nenhuma
das 7 usa o método direto da DFC: o arquivo DFC_MD é lido e não traz linhas delas. A NTS só tem demonstrações
individuais, e a consulta do consolidado dela responde "não localizado" sem período.

## As duas leituras e a data de corte

O mesmo período pode ser publicado mais de uma vez:

- em versões novas do mesmo documento;
- na coluna comparativa (`PENÚLTIMO`) do documento seguinte, que é onde aparece uma reapresentação.

Cada uma dessas publicações é uma versão do período. Elas são ordenadas pela data de entrega na CVM; no mesmo dia,
pelo número do documento. A CVM informa só a data, sem a hora: a Alpargatas entregou as v1 e v2 da DFP 2024 no
mesmo dia.

- **Última versão** (sem `corte`): a publicação mais recente do período. Se houve reapresentação, é ela.
- **Como divulgado na época** (com `corte`): a publicação mais recente entre as entregues até a data de corte,
  inclusive. **Nada entregue depois do corte entra na resposta**: nem a versão, nem a lista de versões, nem a de
  períodos. O teste de propriedade `LeiturasPropriedadesTest` confere isso com publicações sorteadas.

Se a versão vigente é uma das que estão no índice sem contas, a resposta diz isso e não traz números. Uma versão sem
contas conta só no período do próprio documento, porque sem as contas não se sabe o que a coluna comparativa dela
trazia. E só entra se a companhia tiver contas daquela demonstração e escopo em alguma publicação visível no corte.

Isso deixava um caso de fora (revisão de 10/12/2026): a Aegea entregou a DFP 2025 v1 em 11/04/2026, sem contas nos
CSVs, e ela trazia 2024 reapresentado como comparativo (a v2, do dia 13, muda a receita de 14.212.394 para 14.029.309
mil). Com corte em 12/04/2026, a leitura de 2024 continua na DFP 2024 v3, a mais recente com valores conhecidos, mas
a resposta agora lista a v1 em `versoes` (coluna `PENULTIMO`, sem contas, não selecionada) e explica em `avisos`. A
regra só infere o comparativo pelo padrão dos documentos visíveis no corte: um documento do mesmo formulário que traz
na coluna comparativa o período à mesma distância da data de referência dele (a DFP de 2024 traz 2023).

Quando o valor de uma conta difere entre a versão selecionada e outra publicação do mesmo período, o outro valor
aparece ao lado (`outrasVersoes`), com a própria origem. A divergência é dado: nenhum dos dois é corrigido. A conta é
a mesma quando o código, o componente da DMPL, o início e o fim coincidem.

## API

`GET /api/companhias/{cnpj}/demonstracoes?demonstracao=DRE&escopo=ind&periodo=2026-09-30&corte=AAAA-MM-DD`

- `demonstracao`: `BPA`, `BPP`, `DRE`, `DRA`, `DFC_MD`, `DFC_MI`, `DMPL` ou `DVA`. Obrigatório.
- `escopo`: `ind` ou `con`. Obrigatório.
- `periodo`: data de fim do período. Sem ele, vale o mais recente visível.
- `corte`: data de corte. Sem ela, vale a última versão.
- Respostas de erro: 400 para CNPJ, demonstração, escopo ou data inválidos; 404 para CNPJ fora da camada funda. Uma
  lacuna (Copa, por exemplo) responde 200 com `estado: "nao-localizado"`, o motivo e nenhuma conta.

Campos da resposta:

- `companhia`;
- `leitura` (`ultima-versao` ou `vigente-no-corte`) e o `criterio` por extenso;
- `estado` (`informado` ou `nao-localizado`) e `motivo`;
- `periodosDisponiveis`;
- `versoes`: as publicações do período, com documento, data de entrega, link, coluna, se as contas estão nos dados
  abertos e qual foi selecionada;
- `avisos`: textos sobre versões sem contas de documentos posteriores que trariam o período como comparativo;
- `contas`, na ordem do arquivo da CVM. Cada conta traz `{ codigo, descricao, contaFixa, colunaDf, inicio, fim, valor,
  unidade: "BRL", valorInformado, escala, estado, origem, outrasVersoes }`, e a `origem` traz `{ arquivo, linha,
  versao, documento, entregaEm, sha256, url, fonteUrl, coletadoEm, formulario, dataReferenciaDocumento, coluna }`.

Na DRE do ITR, a mesma conta aparece duas vezes: os três meses e o acumulado do ano, cada um com o próprio `inicio`.

Amostras com as respostas reais, sobre os arquivos completos: `frontend/scripts/amostras/itausa-i2-demonstracoes-
61532644000115.json` (Itaúsa, DRE individual, 30/09/2026) e `...-08827501000158.json` (Aegea, DRE consolidada de
2024, com a reapresentação). Elas são geradas pelo `DemonstracoesDocumentosOficiaisIT`; o comando está no javadoc
do teste.

## Critérios de aceite, conferidos

1. **Equivalência da Itaúsa no 3T26 = R$ 4.910 mi no trimestre.** Conta 3.04.06, "Resultado de Equivalência
   Patrimonial", individual, ITR de 30/09/2026 v1 (documento 162174, entregue em 09/11/2026):
   - linha 184179 de `itr_cia_aberta_DRE_ind_2026.csv`, `ORDEM_EXERC = ÚLTIMO`, de 01/07/2026 a 30/09/2026,
     `4910000` em `MIL`, ou seja, R$ 4.910.000.000;
   - no mesmo documento: acumulado de 2026 de R$ 15.039 mi, o mesmo trimestre de 2025 (`PENÚLTIMO`) de
     R$ 4.327 mi e o acumulado de 2025 de R$ 12.739 mi;
   - o PDF do documento (`itr-2026-09-30-doc162174-v1.zip`, página 6, "DFs Individuais / Demonstração do
     Resultado", coluna "Trimestre Atual 01/07/2026 à 30/09/2026") mostra `4.910.000`.
   O consolidado da mesma conta é outro número: R$ 4.969 mi no trimestre (página 15 do PDF). O critério é o individual.
2. **A reapresentação da Aegea de 2025 aparece como duas versões.**
   - Exercício de 2025: a DFP 2025 v1 (documento 156154, 11/04/2026) e a v2 (documento 156163, 13/04/2026) estão no
     índice. Só a v2 tem contas nos dados abertos.
   - Exercício de 2024: são quatro publicações. A DFP 2024 tem v1 (19/03/2025) e v2 (20/03/2025), as duas sem contas
     nos dados abertos, e v3 (documento 151964, 19/09/2025). A quarta é a coluna comparativa da DFP 2025 v2.
   - Na DRE consolidada de 2024, 22 das 32 contas têm valor diferente entre a DFP 2024 v3 e a DFP 2025 v2. Lucro do
     período (3.11): R$ 2.396,851 mi na DFP 2024 v3 e R$ 1.803,468 mi na reapresentação. Parcela dos controladores
     (3.11.01): R$ 773,875 mi e R$ 104,025 mi. São os mesmos números do
     [piloto da Aegea](itausa-dfp-piloto-aegea.md).
3. **Data de corte.**
   - Corte em 01/01/2026: o 2024 da Aegea é o da DFP 2024 v3, sem nenhum documento de 2026 na resposta.
   - Corte em 12/04/2026: a vigente de 2025 é a DFP 2025 v1, sem contas nos dados abertos. A resposta fica "não
     localizado", com o motivo, e não menciona a v2.
   - Testes: `DemonstracoesApiIT.dataDeCorte` (recorte), `LeiturasTest`, `LeiturasPropriedadesTest` e
     `DemonstracoesDocumentosOficiaisIT` (arquivos completos).

Outras versões entregues fora da DFP, registradas como dado: a Aegea entregou em 19/09/2025, no mesmo dia da DFP
2024 v3, a DFP 2023 v2 e os ITR de 31/03/2025 e 30/06/2025 na v2.

## Limites

- As contas das versões anteriores à última de cada documento não estão nos dados abertos da CVM. Elas só existiriam
  aqui se tivessem sido coletadas antes de serem substituídas, ou se fossem extraídas do PDF ou do XML do documento,
  o que não é feito nesta fase. A data de entrega também não tem hora.
- A data de corte usa a data de entrega na CVM, que pode diferir da data em que a empresa tornou o documento
  público (o piloto da Aegea registra um caso).
- A DFP de 2026 só sai em 2027. O 4º trimestre de 2026 não está aqui.
- Copa, IUPAR, Águas do Rio, Itautec e ITH Zux Cayman não têm demonstrações nos dados abertos. Nenhum número delas é
  estimado.
