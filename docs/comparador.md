# Comparador de rastreabilidade (Fase 6)

Quanto da carteira de cada Fiagro de crédito dá para seguir até o devedor com documentos oficiais. É a métrica do próprio projeto, aplicada a três fundos com o mesmo método e nas mesmas competências.

Não há preço de bolsa, rentabilidade nem retorno total no comparador: a licença da B3 não permite publicar o preço (`docs/decisoes.md`) e não há proventos validados.

## Método

**% do PL rastreável = valor (na CDA) das posições que a conciliação ligou a uma linha do Relatório Gerencial ÷ PL declarado na mesma CDA.**

- Numerador e denominador vêm do mesmo documento oficial (a CDA trimestral do Fundos.NET). O relatório da gestora só decide quais posições têm devedor nomeado.
- A ligação é a do motor de `docs/conciliacao.md`, com as tolerâncias calibradas no RURA11 (R$ 0,14 mi e 6,5%) aplicadas sem reajuste aos outros dois fundos: eles são a amostra fora da calibração.
- O número sai separado em **crédito** (CRA, CRI, CPR e outros títulos de crédito) e **cotas** (cotas de FIDC e Fiagro com devedor ou cedente nomeado no relatório). Caixa, título público, LCI e compromissada nunca entram no numerador.
- Uma leitura do relatório que não passa na autoverificação (soma das linhas contra o total impresso, linhas incompletas) **não vira número**: fica como `LEITURA_RECUSADA`, com o motivo.
- Se o relatório de uma gestora não tivesse tabela por devedor, o fundo entraria com 0% e o motivo (`SEM_TABELA_POR_DEVEDOR`). Não houve esse caso.
- Uma competência só é **comparável** quando todos os fundos têm número nela. Quando falta alguém, a competência aparece com a falta escrita, fundo a fundo.

Documentos usados: em cada competência, a CDA e o Relatório Gerencial **ativos** (status AC no Fundos.NET, maior versão). O ID de cada um fica guardado com o número.

## Fundos e regra de escolha

A regra foi fixada antes de baixar qualquer relatório (`docs/decisoes.md`): os dois maiores PL de crédito (CRA como maior classe da carteira) entre os 37 Fiagros abertos ao público geral e negociados em bolsa do informe mensal Fiagro da CVM de 10/2026, além do RURA11, com CDA em XML e Relatório Gerencial no Fundos.NET nos mesmos quatro trimestres do RURA11 (dez/2025 a set/2026). O maior da lista, o Itaúba (R$ 4,57 bi), ficou de fora por não ter Relatório Gerencial e ter uma única CDA.

| Fundo | CNPJ | Gestora | PL (CDA de set/2026) | Perfil de leitura |
|---|---|---|---|---|
| RURA11 (referência) | 42.479.593/0001-60 | Itaú Asset | R$ 1,65 bi | `itau-asset-rural` (por formato) |
| KNCA11 | 41.745.701/0001-37 | Kinea | R$ 2,16 bi | `kinea-credito-agro` (por colunas) |
| XPAG11 | 43.741.189/0001-86 | XP Asset | R$ 1,46 bi | `xp-credito-agro` (por colunas) |

Cada gestora tem o próprio perfil de leitura (`PerfilTabela`), não um `if` no extrator. Os layouts da Kinea e da XP têm colunas numéricas que o formato sozinho não distingue:

- **Kinea**: duas taxas e dois saldos.
- **XP**: volume, duration e % PL.

Por isso o perfil novo lê pela posição das colunas do cabeçalho de cada página.

## Resultado (documentos de 05/12/2026)

% do PL rastreável; entre parênteses, só crédito.

| Competência | RURA11 | KNCA11 | XPAG11 | Comparável |
|---|---|---|---|---|
| 2025-12 | 86,29% (67,49%) | 96,80% (82,58%) | 79,33% (61,10%) | sim |
| 2026-03 | 85,82% (61,80%) | 90,81% (76,67%) | 82,12% (60,93%) | sim |
| 2026-06 | 79,10% (57,41%) | 83,12% (69,48%) | 76,92% (55,24%) | sim |
| 2026-09 | 80,56% (53,98%) | 85,98% (72,31%) | 79,91% (57,96%) | sim |

Em R$ mi (PL da CDA → valor rastreável; pares; linhas do relatório):

| Competência | RURA11 | KNCA11 | XPAG11 |
|---|---|---|---|
| 2025-12 | 1.649,33 → 1.423,22; 64 de 69 | 2.189,70 → 2.119,59; 38 de 40 | 1.453,06 → 1.152,66; 41 de 55 |
| 2026-03 | 1.651,45 → 1.417,21; 63 de 68 | 2.185,41 → 1.984,47; 36 de 38 | 1.468,55 → 1.205,98; 44 de 56 |
| 2026-06 | 1.650,48 → 1.305,47; 63 de 69 | 2.172,68 → 1.805,93; 34 de 36 | 1.475,84 → 1.135,21; 43 de 52 |
| 2026-09 | 1.645,13 → 1.325,39; 65 de 71 | 2.164,73 → 1.861,28; 38 de 40 | 1.463,55 → 1.169,48; 46 de 59 |

No lado do relatório (fração do total impresso que achou par):

- **RURA11**: 100%, 100%, 94,54% e 99,99%. São os mesmos números de antes da mudança na regra de crédito.
- **KNCA11**: 100% nos quatro trimestres. As duas linhas que sobram são caixa: LCI e títulos públicos.
- **XPAG11**: 81,3%, 82,5%, 84,6% e 84,4%.

## Como ler os números

- **A diferença entre fundos é, em boa parte, de composição, não de transparência.** O KNCA11 tem pouco caixa e o relatório lista tudo. O RURA11 tem mais cotas de FIDC e caixa. Um ponto a menos não quer dizer um relatório pior.
- **KNCA11: o relatório lista o devedor de todo o crédito.** Quase todos os pares saem na etapa 2, porque a taxa impressa é a de aquisição, e não o cupom da CDA. A Kinea mostra "% da carteira", não "% do PL"; a métrica não usa esse campo.
- **XPAG11: os 15–20% que sobram são divergência, não falha de leitura.** A soma das linhas bate com o total impresso em todos os trimestres. O que não liga:
  - **CRAs da FS Bio (I, II e V) e Agrogalaxy Sr.** O valor no relatório difere do da CDA em R$ 0,4 a 0,9 mi, acima da tolerância.
  - **Agrogalaxy Sr.** O relatório repete o valor de R$ 48,32 mi em dez/2025 e mar/2026.
  - **Tranches de FIDC (Agrojive, TerraMagna, Goplan)** que o relatório lista uma a uma e a CDA agrega, ou o contrário.
  - **Etapa 1 nunca liga.** O relatório imprime o valor com duas casas, e a etapa 1 exige a mesma taxa e o valor dentro do arredondamento impresso; os pares saem na etapa 2.
- **Cotas de FIDC contam como rastreáveis** quando o relatório nomeia o FIDC e o valor bate. O FIDC é uma camada a mais até o devedor final. Por isso o crédito aparece separado.

## Protocolo fora da amostra

- Nenhuma tolerância do motor mudou.
- **Perfis.** Os da Kinea e da XP foram montados olhando o relatório de set/2026; da XP também vi a estrutura de texto de mar/2026. Depois foram aplicados aos outros trimestres.
- **Defeito de leitura encontrado fora da amostra.** Em dez/2025, mar/2026 e jun/2026, a Kinea alinha à esquerda o código e o devedor, colados (9 pt de distância com fonte de 7 pt). O "-" do emissor caía na coluna de tipo. A leitura passou a usar:
  - fronteira entre títulos do cabeçalho em vez do centro mais próximo;
  - vão de uma fonte entre células.

  O teste `TabelaPorColunasTest.kineaComCodigoAlinhadoAEsquerdaNaoEngoleODevedor` registra o caso.
- **XP de set/2026.** Há um código invisível fora da margem esquerda, na mesma linha do cabeçalho, que agora fica de fora.
- **Mudanças no leitor da CDA e no motor.** As CDAs da Kinea e da XP trouxeram três formas novas:
  - `DEP_PRAZO_TIT_IF`;
  - `DEMAIS_CODIF`;
  - código de aplicação 147.

  Antes, a regra de crédito fora do bloco era ter emissor. Passou a ser o código de aplicação 48 ou 152, porque compromissada e depósito têm emissor e não são crédito ao agro. A Kinea e a XP chamam de "FIDC" a cota que o Itaú chama de "FIAGRO". Nos quatro trimestres do RURA11 nada mudou.

## Onde está no código

- `carteira.rastreabilidade`: a métrica (`Rastreabilidade`), os fundos e a regra (`FundoComparado`) e a comparação por competência (`Comparacao`). Esse pacote está no PITest.
- `carteira.relatorio.TabelaPorColunas`: o perfil por colunas.
- `RastreabilidadeTrimestral`: o cálculo sobre os documentos guardados. Grava em `rastreabilidade_trimestral` (migração V6).
- `ImportarComparador`: o comando `--fundo.importar-comparador=true`. Coleta os três fundos com o coletor do RURA11 (no mesmo ritmo, um depois do outro, sem baixar de novo o que já está no banco) e recalcula.
- `GET /api/comparador/rastreabilidade` responde com:
  - o método;
  - as competências comparáveis;
  - as faltas;
  - por fundo e competência: os percentuais, os valores em R$ mi e os links para os dois documentos no Fundos.NET.

## Como reproduzir

```
COMPARADOR_COLETAR=/pasta mvn -f backend/pom.xml test -Dtest=ColetaComparadorManualTest -Dgroups=documentos-oficiais
COMPARADOR_FIXTURES=/pasta mvn -f backend/pom.xml test -Dtest=ComparadorDocumentosOficiaisTest
```

- **O primeiro comando baixa as CDAs e os relatórios.** Um documento por vez, com 2,5 s entre pedidos, em `/pasta/<ticker>/cda-AAAA-MM.xml` e `relatorio-AAAA-MM.pdf`.
- **O segundo comando confere os números desta página.** Grava o detalhe, com pares por etapa e sobras de cada lado, em `target/comparador-oficial.md`. Os percentuais esperados estão fixos no teste: uma linha perdida na leitura muda o número e o teste falha.
- Os documentos oficiais não entram no repositório.

## Pendências

1. **Contar ou não a cota de FIDC como rastreável.** Hoje conta, com o crédito separado. Decisão do P.O.
2. **XPAG11: auditar a FS Bio e o Agrogalaxy Sr. contra uma terceira fonte**, a Demonstração Financeira. Se a diferença for de data de marcação, é divergência entre os documentos, não da leitura.
3. **Agregar tranches de FIDC**, com o relatório listando sênior e mezanino e a CDA uma posição só. Seria uma regra nova no motor, e por isso precisaria de nova calibração, com protocolo.
4. **Repetir os perfis no relatório de dez/2026**, como novo teste fora da amostra, antes de publicar o número desse trimestre.
