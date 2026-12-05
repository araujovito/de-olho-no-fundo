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
- **Classes mutadas:** `carteira.cda.*`, `carteira.relatorio.*`, `carteira.conciliacao.*` e `carteira.Verificacao`
  (pacote `br.dev.deolho.fundo`).
- **Mutadores:** `DEFAULTS` (fronteira de condição, condição negada ou removida, operações matemáticas, incremento,
  chamada `void` removida e retornos trocados por vazio, nulo, zero, `true` ou `false`).
- **Testes usados:** os de `carteira.*`.

### Exclusões

| O quê | Por quê |
| --- | --- |
| `ProcessadorCda` (classe mutada) | Só grava no banco; quem o exercita é o `ImportacaoCarteiraIT`, que precisa de Testcontainers. |
| `ConciliacaoDocumentosOficiaisTest`, `CalibracaoTest` | Leem os documentos oficiais de `FUNDO_FIXTURES`, que não ficam no repositório e o CI não tem. |
| Métodos com a tag `documentos-oficiais` (em `LeitorCdaTest` e `ExtratorRelatorioGerencialTest`) | O mesmo: numa máquina com os documentos, matariam mutantes que o CI não mata, e o score dependeria da máquina. |
| `*IT` | Testes de integração com banco (Testcontainers). |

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

### Defeito encontrado

- **Cabeçalho sem uma coluna do perfil sai como `IllegalStateException`, não como `DocumentoRecusado`**
  (`ExtratorRelatorioGerencial.Colunas.de`). O resto do extrator recusa o documento (PDF ilegível, total ausente);
  quem chamar o extrator esperando a recusa, como o `ProcessadorCda` faz com a CDA, não registra a verificação e deixa a
  exceção subir. Teste: `ExtratorRelatorioGerencialLimitesTest.cabecalhoSemColunaDoPerfilRecusaODocumento`,
  desativado com `@Disabled("defeito: ...")` até a correção. Hoje nenhum código de produção chama o extrator.

## Os 46 sobreviventes

### Equivalentes (30): nenhum teste pode distinguir o mutante do original

| Onde | Mutantes | Por quê |
| --- | ---: | --- |
| `LeitorCda.fabricaSegura` | 5 | Com `disallow-doctype-decl`, todo DOCTYPE é recusado antes; processamento seguro, XInclude, expansão de entidades e acesso externo a DTD/schema só agem sobre o que já foi recusado. Ficam como defesa em profundidade. |
| `AlgoritmoHungaro.resolver` | 2 | `c == -∞` já é pego por `c < 0`; o atalho `m == 0` dá o mesmo resultado que o caminho geral. |
| `AlgoritmoHungaro.minimizar` | 4 | Fronteiras de `<` em empates de custo escolhem outro caminho de aumento com o mesmo custo (o contrato é: máximo de pares, depois menor custo); `j1 < 0` é inalcançável, porque a matriz completada sempre tem solução finita. |
| `MotorConciliacao.cotas` | 4 | `size < 2` e `deste.size() == 1` filtram o mesmo caso duas vezes; `mascara <= 1 << n` gera só subconjunto vazio; aceitar o grupo vazio na disputa não muda a contagem (erro NaN para toda posição). |
| `MotorConciliacao.cotas` (linha 249) | 2 | Trocar `custo < melhor − 1e-9` por `≤` ou `+ 1e-9` só muda o resultado quando os custos diferem menos que 1e-9, isto é, em ruído de ponto flutuante. |
| `MotorConciliacao.nomes` | 1 | Todas as linhas de um par têm o mesmo devedor, então o redutor que junta nomes diferentes nunca roda. |
| `ExtratorRelatorioGerencial.extrair` (linha 57) | 2 | Trocar `fimCabecalho + 1` por `− 1` ou `>=` só traz para o corpo palavras do próprio cabeçalho, que não têm R$ nem %PL e são descartadas. |
| `ExtratorRelatorioGerencial.linha` | 1 | Uma célula nunca é texto em branco: as palavras não têm espaço. |
| `LeitorPalavrasPdf` (construtor) | 1 | `setSortByPosition(false)` é o padrão do PDFBox; a chamada deixa a intenção explícita. |
| `LeitorPalavrasPdf.writeString` | 8 | O `PDFTextStripper` do PDFBox 3 já entrega cada palavra numa chamada própria, separada nos espaços e nos vãos; dentro de uma chamada não há espaço nem salto, e o fechamento de palavra na troca de trecho repete um fechamento que já acontece. A numeração de trecho decrescente (`trecho − 1`) continua única. Equivalentes com esta versão do PDFBox. |

### Aceitos sem teste (16): mudam o resultado, mas testar exige um caso artificial

| Onde | Mutantes | O que o teste precisaria |
| --- | ---: | --- |
| `LeitorPalavrasPdf.vao` | 5 | PDF com kerning negativo (letras que se sobrepõem); as fontes padrão do PDFBox usadas em `PdfDeTeste` não geram isso. |
| `LeitorPalavrasPdf.tamanho` | 2 | Texto com tamanho de fonte 0 em pontos (o tamanho vem só da matriz de texto). |
| `LeitorPalavrasPdf` (linhas 65 e 86), `ExtratorRelatorioGerencial` (linhas 116, 121, 147, 191) | 6 | Fronteiras `>`/`>=` em coordenadas `float`: o teste teria de acertar a igualdade exata depois das conversões do PDF (a altura A4 é 841,89 pt). |
| `ExtratorRelatorioGerencial.Colunas.distribuir` (linha 116, retorno `true`) | 1 | Texto centralizado encostado (menos de 1,5 fonte) na coluna Tipo e que troca de coluna quando o bloco se funde com os números. |
| `ExtratorRelatorioGerencial.comeca` (linha 202) | 1 | Uma linha de exatamente duas palavras, "Devedor Setor", numa página antes da tabela: hoje é tomada por cabeçalho e o extrator falha; com o mutante, é pulada. |
| `MotorConciliacao.cotas` (linha 227) | 1 | Exatamente 65.536 combinações de somas, que roda as 65.536 atribuições. |

Score sem os equivalentes: 508 ÷ (554 − 30) = 96,9%.

## Limite

`mutationThreshold` = **91**: o score alcançado (91,7%) arredondado para baixo. O build falha se o score ficar abaixo
disso. Entre rodadas o score varia um pouco (alguns mutantes morrem por estourar o tempo, e isso depende da máquina):
foram necessários 4 mutantes mortos a menos para cair abaixo de 91%. Ao matar sobreviventes, suba o limite para o novo
score arredondado para baixo; não baixe o limite para fazer o build passar.

## CI

Job `mutacao` em `.github/workflows/ci.yml`, separado do `backend` e só em push para o `main`. A análise leva cerca de
2,5 min além do build (4 threads); fora do job dos testes, ela não atrasa o resultado de cada push. O relatório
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
