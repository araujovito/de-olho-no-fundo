# Qualidade dos testes: mutação

Cobertura de linha diz que o teste passou pela linha, não que conferiu alguma coisa. Uma revisão manual do leitor da
CDA mostrou isso na prática: 13 de 14 mutações feitas à mão sobreviviam a uma suíte verde. O teste de mutação faz a
mesma revisão em todo o módulo de regras, de forma automática: muda o código de produção (troca `>` por `>=`, apaga
uma condição, devolve `null`) e roda os testes. Se nenhum teste falha, o mutante "sobreviveu" e há um comportamento
que nenhum teste confere.

## Ferramenta e escopo

- **PITest 1.30.2** (`pitest-maven`) com **pitest-junit5-plugin 1.2.3**. O plugin roda qualquer engine da JUnit
  Platform, então os testes de propriedade do **jqwik** entram na análise normalmente; nada foi excluído por causa
  dele. O `junit-platform-launcher` entra como dependência de teste porque o plugin usa o do projeto.
- **Classes mutadas:** `carteira.cda.*`, `carteira.relatorio.*`, `carteira.conciliacao.*`, `carteira.lookthrough.*`,
  `lookthrough.*` (a coleta em disco do look-through, fora de `carteira` por depender do Fundos.NET) e
  `carteira.Verificacao` (pacote `br.dev.deolho.fundo`).
- **Mutadores:** `DEFAULTS` (fronteira de condição, condição negada ou removida, operações matemáticas, incremento,
  chamada `void` removida e retornos trocados por vazio, nulo, zero, `true` ou `false`).
- **Testes usados:** os de `carteira.*` e `lookthrough.*`.

### Exclusões

| O quê | Por quê |
| --- | --- |
| `ProcessadorCda` (classe mutada) | Só grava no banco; quem o exercita é o `ImportacaoCarteiraIT`, que precisa de Testcontainers. |
| `ConciliacaoDocumentosOficiaisTest`, `CalibracaoTest` | Leem os documentos oficiais de `FUNDO_FIXTURES`, que não ficam no repositório e o CI não tem. |
| Métodos com a tag `documentos-oficiais` (em `LeitorCdaTest` e `ExtratorRelatorioGerencialTest`) | O mesmo: numa máquina com os documentos, matariam mutantes que o CI não mata, e o score dependeria da máquina. |
| `*IT` | Testes de integração com banco (Testcontainers). |
| `ColetaLookThroughCli` (e a classe anônima dela) | Só liga o `ClienteFundosNet` real ao disco e imprime; a lógica da coleta está no `ColetorLookThrough`, testado com um Fundos.NET em memória. |
| `LookThroughDocumentosOficiaisTest` | Lê a coleta de `FUNDOSNET_LOOKTHROUGH`, fora do repositório. |

### Por que DEFAULTS e não STRONGER

`STRONGER` acrescenta a remoção do outro ramo das condições e mutações de `switch`. Medido no mesmo código:

| Mutadores | Mutantes | Mortos | Score | Tempo da análise |
| --- | ---: | ---: | ---: | ---: |
| DEFAULTS | 554 | 508 | 91,7% | 2 min 22 s |
| STRONGER | 775 | 714 | 92,1% | 4 min 13 s |

São 40% mais mutantes e quase o dobro do tempo para o mesmo score, e os 15 sobreviventes a mais estão nos mesmos
pontos já listados abaixo (fronteiras de geometria do PDF e desempates do algoritmo húngaro). Fica `DEFAULTS`; vale
rodar `STRONGER` à mão quando o motor de conciliação mudar muito.

## Resultado

Score de mutação = mutantes mortos (incluindo os que estouram o tempo) ÷ mutantes gerados.

| Pacote | Score antes | Score depois | Linhas antes | Linhas depois |
| --- | ---: | ---: | ---: | ---: |
| `carteira` (Verificacao) | 100% (6/6) | 100% (6/6) | 100% | 100% |
| `carteira.cda` | 73,0% (54/74) | 93,2% (69/74) | 99% | 99% |
| `carteira.conciliacao` | 73,6% (226/307) | 95,4% (293/307) | 94% | 99% |
| `carteira.relatorio` | 61,7% (103/167) | 83,8% (140/167) | 95% | 99% |
| **Total** | **70,2% (389/554)** | **91,7% (508/554)** | **95%** | **99%** |

O pacote de relatório tinha 95% das linhas cobertas e só 62% dos mutantes mortos: a diferença que a cobertura não
mostra. Os testes novos estão em `LeitorCdaLimitesTest`, `ExtratorRelatorioGerencialLimitesTest`,
`RelatorioGerencialTest`, `MotorConciliacaoLimitesTest` e `TaxaTest`.

### Segunda rodada: ligação entre trimestres

A tabela acima foi medida antes de o código da ligação entre trimestres (`HistoricoDePares`, `IdentificadorEstavel` e
o desempate em `MotorConciliacao`) entrar. Com ele, o módulo passou a 682 mutantes, e o score caiu para 86,4%, abaixo
do limite de 91%: o desempate só tinha teste na etapa das cotas, e as regras do histórico só eram exercitadas através
do motor. Medição completa (`verify` + análise) no mesmo código, antes e depois dos testes novos:

| Pacote | Score antes | Score depois | Linhas depois |
| --- | ---: | ---: | ---: |
| `carteira` (Verificacao) | 100% (6/6) | 100% (6/6) | 100% |
| `carteira.cda` | 93,2% (69/74) | 93,2% (69/74) | 99% |
| `carteira.conciliacao` | 86,0% (374/435) | 95,2% (414/435) | 99% |
| `carteira.relatorio` | 83,8% (140/167) | 88,0% (147/167) | 99% |
| **Total** | **86,4% (589/682)** | **93,3% (636/682)** | **99% (937/942)** |

Antes, 98% das linhas (926/942). Os testes novos estão em `HistoricoDeParesTest`, `IdentificadorEstavelTest`,
`LigacaoEntreTrimestresLimitesTest` (a margem de cada etapa, a soma de concordância, a escolha entre duas trocas e a
redação do livro) e `LeitorPalavrasPdfTest`. Este último derrubou mutantes que a primeira rodada tinha aceitado sem
teste: o operador `Tc` do PDF (espaçamento entre letras) reproduz kerning negativo e fonte abaixo de um ponto com as
fontes padrão do PDFBox, sem precisar de um PDF real. Nenhum defeito novo apareceu.

### Defeito encontrado

- **Cabeçalho sem uma coluna do perfil sai como `IllegalStateException`, não como `DocumentoRecusado`**
  (`ExtratorRelatorioGerencial.Colunas.de`). O resto do extrator recusa o documento (PDF ilegível, total ausente);
  quem chamar o extrator esperando a recusa, como o `ProcessadorCda` faz com a CDA, não registra a verificação e deixa a
  exceção subir. Teste: `ExtratorRelatorioGerencialLimitesTest.cabecalhoSemColunaDoPerfilRecusaODocumento`,
  desativado com `@Disabled("defeito: ...")` até a correção. Hoje nenhum código de produção chama o extrator.

### Terceira rodada: look-through

O pacote `carteira.lookthrough` (Fase 5, ver `docs/lookthrough.md`) entrou no escopo com o mesmo limite. Na primeira
medição com ele, o total caiu para 88% (855/968): o pacote tinha 25 mutantes não mortos de 286, e a linha de comando
ainda contava. Com a linha de comando fora e os testes novos (dígito verificador com resto 2, caractere que não é dígito
com os mesmos verificadores, limite de tamanho incluído, código e emissor vazios, nome do emissor nas duas ordens, raiz
com PL zero e com diferença entre PL e posições, último nível sem leitura, versão maior em qualquer ordem):

| Pacote | Score |
| --- | ---: |
| `carteira.lookthrough` | 96,7% (176/182) |
| `lookthrough` (coleta) | 98,0% (100/102) |
| **Total do módulo** | **94,1% (916/973)** |

Os 8 que ficam: os 5 de `LeitorCarteiraInvestida.fabricaSegura`, equivalentes pelo mesmo motivo dos de
`LeitorCda.fabricaSegura`; a fronteira `<=` na escolha do nome do emissor (`ResultadoLookThrough.acumular`), equivalente
porque nomes iguais dão o mesmo nome; a fronteira `>=` na escolha da versão em `CarteirasEmDisco`, que só muda algo com
duas CDAs ativas da mesma versão na mesma competência, o que o Fundos.NET não publica; e o `interrupt()` de
`CarteirasEmDisco.motivoDaFalta`, sem cobertura porque exigiria interromper a thread no meio de uma leitura de disco.

### Quarta rodada: look-through gravado

`LookThroughGravavel` (o resultado achatado com a proveniência) e `LookThroughDoDisco` (o cálculo pelo diretório da
coleta, com o SHA-256 conferido) entraram no pacote `lookthrough`, que já estava no escopo. A gravação
(`LookThroughGravado`), o comando e o controller ficam na raiz, fora da mutação, exercitados pelo `LookThroughIT`.
Medido em 05/12/2026: `LookThroughGravavel` 90,9% (50/55), `LookThroughDoDisco` 91,7% (22/24); o pacote `lookthrough`
fica em 95,0% (172/181) e o total do módulo em **95,1% (1166/1226)**. Os 7 que ficam nas duas classes novas: duas guardas de estado
que o cálculo não produz (parcela não detalhada sem caminho, caminho sem fundo aberto), que só existem para falhar alto
se o domínio mudar; dois testes de emissor nulo na montagem da linha (`LookThroughGravavel`, linhas 418 e 419), em que o
ramo do emissor ausente coincide com o resultado nos dados de teste; a junção de motivos quando o mesmo veículo tem mais
de um (nenhum cenário produz dois); o `null` devolvido para um id fora do manifesto, que o chamador já recusa com a
mesma mensagem; e o `interrupt()` da leitura da listagem, sem cobertura pelo mesmo motivo do de `CarteirasEmDisco`.

### Quinta rodada: devedores, pares e divergências

O pacote `carteira.devedor` (`ConciliacaoPlana`, `ExposicaoPorDevedor`, `LinhaDoTempo`) entrou no escopo. A extração dos
relatórios guardados, a conciliação gravada e a API ficam na raiz, fora da mutação, exercitadas pelo `DevedoresApiIT`.
A primeira medição deixou um sobrevivente no pacote: o teste `isBlank()` no agrupamento, equivalente porque um nome em
branco já dá chave vazia e é descartado logo depois; o teste redundante saiu. Medido em 05/12/2026: `carteira.devedor`
100% (53/53) e o total do módulo em **95,0% (1215/1279)**.

## Os 46 sobreviventes

Contagem da segunda rodada. Os números de linha são os do código no commit medido.

### Equivalentes (35): nenhum teste pode distinguir o mutante do original

| Onde | Mutantes | Por quê |
| --- | ---: | --- |
| `LeitorCda.fabricaSegura` | 5 | Com `disallow-doctype-decl`, todo DOCTYPE é recusado antes; processamento seguro, XInclude, expansão de entidades e acesso externo a DTD/schema só agem sobre o que já foi recusado. Ficam como defesa em profundidade. |
| `AlgoritmoHungaro.resolver` (linha 44) | 1 | `c == -∞` já é pego por `c < 0`. Os outros mutantes do húngaro que a primeira rodada listava como equivalentes (atalho `m == 0`, fronteiras de `<` em empates, `j1 < 0`) saem desta rodada mortos por estouro de tempo; continuam equivalentes pelo mesmo motivo. |
| `MotorConciliacao.cotas` (linhas 344, 353, 357, 366) | 4 | `size < 2` e `deste.size() == 1` filtram o mesmo caso duas vezes; `b <= size` só testa um bit que a máscara (menor que `1 << size`) nunca tem; aceitar o grupo vazio na disputa não muda a contagem (erro NaN para toda posição). |
| `MotorConciliacao.cotas` (linha 382) | 1 | Trocar `custo < melhor − 1e-9` por `+ 1e-9` só muda o resultado quando os custos diferem menos que 1e-9, isto é, em ruído de ponto flutuante. |
| `MotorConciliacao.nomes` | 1 | Todas as linhas de um par têm o mesmo devedor, então o redutor que junta nomes diferentes nunca roda. |
| `MotorConciliacao.desempatar` (linha 263) | 1 | Com histórico vazio toda avaliação é SEM_HISTORICO, o ganho de toda troca é zero e nada troca: o atalho só evita a busca. |
| `MotorConciliacao.desempatar` (linha 270) | 1 | A chave do cache `i × 1.000.003 − j` continua única para menos de um milhão de posições. |
| `MotorConciliacao.desempatar` (linha 279) | 1 | Tirar um dos dois testes de par proibido: com tolerância maior que zero a margem é finita e o aumento de erro de um par proibido é infinito, então `delta > limite` já barra a troca; com tolerância zero, só valor idêntico casa, e os dois pares cruzados são ambos permitidos ou ambos proibidos. |
| `MotorConciliacao.desempatar` (linha 282) | 1 | Aceitar ganho zero: uma troca de ganho zero só seria escolhida com aumento de erro negativo, e a atribuição de cada etapa é ótima, então trocar dois pares nunca baixa o erro. |
| `MotorConciliacao.desempatar` (linhas 286 e 287) | 3 | Fronteiras e o sinal da folga de 1e-12 na comparação de erros: só mudam o resultado quando dois erros diferem exatamente por 1e-12. |
| `MotorConciliacao.desempatar` (linha 310) | 3 | O erro total da solução desempatada é recalculado, mas nada depois do desempate o lê (`registrar` usa a matriz de custo e a atribuição). |
| `MotorConciliacao.cotas`, margem (linha 336) | 2 | A margem de uma soma menor ou igual a zero nunca é calculada: essa soma não cabe em cota nenhuma (`relativa` devolve o máximo), e a margem só é pedida para unidades que já têm par. |
| `MotorConciliacao.nomesTrocados` (linha 604) | 1 | Toda posição ligada é crédito ou cota, e as duas têm identificador estável. |
| `ExtratorRelatorioGerencial.extrair` (linha 57) | 2 | Trocar `fimCabecalho + 1` por `− 1` ou `>=` só traz para o corpo palavras do próprio cabeçalho, que não têm R$ nem %PL e são descartadas. |
| `ExtratorRelatorioGerencial.linha` | 1 | Uma célula nunca é texto em branco: as palavras não têm espaço. |
| `LeitorPalavrasPdf` (construtor) | 1 | `setSortByPosition(false)` é o padrão do PDFBox; a chamada deixa a intenção explícita. |
| `LeitorPalavrasPdf.writeString` (linhas 70, 71 e 73) | 6 | O PDFBox 3 só entrega numa mesma chamada letras com vão de até cerca de 1,4 pt em fonte 10 (medido em `LeitorPalavrasPdfTest`); acima disso cada palavra vem numa chamada própria, e a troca de linha também fecha a chamada. Por isso o "salto" (vão maior que um quinto da fonte) e a troca de linha dentro de uma chamada nunca acontecem, e guardar o espaço como letra anterior não muda nada (o vão do espaço para a letra seguinte é zero). Equivalentes com esta versão do PDFBox. |

### Aceitos sem teste (11): mudam o resultado, mas testar exige um caso artificial

| Onde | Mutantes | O que o teste precisaria |
| --- | ---: | --- |
| `LeitorPalavrasPdf` (linhas 65, 82 e 86), `ExtratorRelatorioGerencial` (linhas 116, 121, 147, 191) | 8 | Fronteiras `>`/`>=` em coordenadas `float`: o teste teria de acertar a igualdade exata depois das conversões do PDF (a altura A4 é 841,89 pt). |
| `ExtratorRelatorioGerencial.Colunas.distribuir` (linha 116, retorno `true`) | 1 | Texto centralizado encostado (menos de 1,5 fonte) na coluna Tipo e que troca de coluna quando o bloco se funde com os números. |
| `ExtratorRelatorioGerencial.comeca` (linha 202) | 1 | Uma linha de exatamente duas palavras, "Devedor Setor", numa página antes da tabela: hoje é tomada por cabeçalho e o extrator falha; com o mutante, é pulada. |
| `MotorConciliacao.cotas` (linha 360) | 1 | Exatamente 65.536 combinações de somas, que roda as 65.536 atribuições. |

Score sem os equivalentes: 636 ÷ (682 − 35) = 98,3%.

## Limite

`mutationThreshold` = **92**. O build falha se o score ficar abaixo disso. Entre rodadas do mesmo código o score varia
(alguns mutantes morrem por estourar o tempo, e isso depende da máquina e da carga): no código anterior aos testes
desta rodada, três medições deram 588, 589 e 592 mortos de 682. Por isso o limite não é o score arredondado para baixo
(93%, que cairia com 2 mortos a menos), e sim um ponto abaixo: com 636 mortos, são precisos 9 a menos para cair abaixo
de 92%. A primeira rodada usava 91 (91,7% arredondado para baixo, a 4 mortos da falha). Ao matar sobreviventes, suba o
limite mantendo essa folga; não baixe o limite para fazer o build passar.

## CI

Job `mutacao` em `.github/workflows/ci.yml`, separado do `backend` e só em push para o `main`. A análise levou cerca de
2,5 min além do build (4 threads) com 554 mutantes; com 682, a medição da segunda rodada levou 9 min 46 s numa máquina
com outras compilações em paralelo (tempo de CI ainda não medido). Fora do job dos testes, ela não atrasa o resultado
de cada push. O relatório
HTML/XML (`backend/target/pit-reports/`) é publicado como artefato `relatorio-mutacao`, também quando o limite falha.

## Como rodar localmente

```sh
mvn -f backend/pom.xml test-compile org.pitest:pitest-maven:mutationCoverage
# relatório: backend/target/pit-reports/index.html
```

Sem Java local, com Maven em container (o mesmo que o CI usa: Maven 3.9 + Temurin 21):

```sh
docker run --rm -v "$PWD/backend":/app -w /app -v deolho-fundo-m2:/root/.m2 \
  maven:3.9.11-eclipse-temurin-21 mvn -B -ntp test-compile org.pitest:pitest-maven:mutationCoverage
```

Para comparar com `STRONGER` sem mexer no limite, troque o mutador no `pom.xml` só na cópia local e passe
`-DreportsDirectory=target/pit-stronger` para não sobrescrever o relatório.

### Terceira rodada: companhias abertas (06/12/2026)

O pacote `companhia` (critério do universo, leitura do cadastro e da DFP, camada larga e cálculos; ver
[companhias.md](companhias.md)) entrou nas classes e nos testes mutados. Ele não depende de Spring, banco nem HTTP
(regra `companhiaSoJavaPuro` do `ArquiteturaTest`), então roda inteiro no PITest; quem grava e serve (`Companhias`,
`CompanhiasCvm`) fica na raiz e é coberto pelo `CompanhiasApiIT`.

Na primeira medição completa o pacote teve 175 de 181 mutantes mortos (96,7%): sobreviviam as regras de código de
conta (uma conta com a descrição certa e o código errado) e a situação de dois tipos de número. Com os testes
`codigoErradoComDescricaoCertaNaoEReconhecido` e `situacaoDeCadaTipoDeNumero`, ficou em **181 de 181 (100%)**. O total
do projeto, medido com o pacote novo antes desses dois testes, foi de 1.664 de 1.767 (94,2%); a rodada com os dois
testes foi feita só no pacote, então o total esperado, 1.670 de 1.767 (94,5%), é uma conta, não uma medição. O limite
de 92% não mudou.

### Quarta rodada: ITR e IPE (06/12/2026)

Com as regras do ITR (`Formulario`, `PeriodosItr`, `CamadaTrimestral`, `ExtratorTrimestre`) e a leitura do IPE
(`LeitorIpe`, `DocumentoIpe`) no pacote `companhia`, a medição completa deu **240 de 241 (99,6%)** no pacote e
**1.733 de 1.827 (94,9%)** no projeto. O sobrevivente era a escolha das colunas exigidas pela DFP no `LeitorDfp` (sem
teste que lesse uma DFP sem as colunas de período do ITR); o caso entrou no `LeitorItrTest`. Medido de novo no main
depois do merge (`verify` com `mutationCoverage`, 06/12/2026): **241 de 241 (100%)** no pacote e **1.736 de 1.833
(95%)** no projeto. O limite de 92% não mudou.

### Quinta rodada: continuidade do crédito na conciliação (07/12/2026)

Com `IdentificadorEstavel.Atributos`, `Tolerancias.Continuidade` e o estado `ATRIBUTOS_MUDARAM` no histórico
([conciliacao.md](conciliacao.md#atributos-do-título-continuidade-do-crédito)), a medição completa (`verify` com
`mutationCoverage`) deu **1.773 de 1.869 (94,9%)** no projeto, contra 1.736 de 1.833 (95%) antes: dos 36 mutantes
novos, sobreviveram dois. Um é o construtor de `Continuidade` com tolerância zero, morto depois pelo caso de
tolerância zero em `ContinuidadeDoCreditoTest` (o total esperado, 1.774 de 1.869, é uma conta, não uma medição). O
outro é equivalente: em `Atributos.mudancaDesde`, o sinal "+" da variação (`signum() > 0` contra `>= 0`) só difere com
variação zero, que nunca passa de um limite não negativo e por isso nunca é escrita. O limite de 92% não mudou.
