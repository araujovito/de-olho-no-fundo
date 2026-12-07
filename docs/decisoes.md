# Decisões de stack

Um porquê curto para cada escolha (ROTEIRO, seção 6). As decisões sobre os dados e a conciliação estão em
[fontes.md](fontes.md), [conciliacao.md](conciliacao.md) e [qualidade.md](qualidade.md); as de publicação, em
[deploy-aws.md](deploy-aws.md).

## Em uso

| Escolha | Por quê |
|---|---|
| **Java 21** | Versão com suporte longo e a da vaga-alvo. *Records* dão tipos imutáveis para cada bloco da CDA e para o resultado da conciliação; a *sealed interface* `PosicaoCda` fecha o conjunto de tipos de posição, e o compilador aponta o `switch` que esquecer um. |
| **Spring Boot 3.5** (web, JDBC, Actuator) | API e comandos de importação no mesmo artefato: a importação é o mesmo jar com `--fundo.importar-...=true` e sem servidor web. Actuator só com `health`, que é o que o Compose e o CI consultam. |
| **JDBC, sem JPA** | As tabelas são poucas e as consultas, explícitas (versão vigente por competência, série com lacuna). SQL escrito à mão deixa a regra visível no código e no teste. |
| **PostgreSQL 16** | `numeric` guarda os valores como vieram (cota com 13 casas, resíduo de ponto flutuante), sem arredondar. `bytea` guarda o arquivo original de cada documento na mesma transação que o hash e os metadados. |
| **Flyway** | O esquema muda por migração versionada, aplicada na subida da API; local, CI e produção chegam ao mesmo banco pelo mesmo caminho. |
| **`BigDecimal`** | Dinheiro e percentual não passam por `double`. A vírgula decimal é tratada no leitor, nunca no domínio. |
| **Apache PDFBox 3** | Dá a posição de cada palavra no PDF, que é o que o extrator do Relatório Gerencial usa para separar colunas; e a página e o retângulo de cada linha ficam como proveniência. |
| **Algoritmo húngaro próprio** | Atribuição ótima dentro de cada etapa da conciliação; a gulosa da prova de conceito tomava a posição que servia a outra linha. É curto, testado contra força bruta, e evita uma dependência para um problema pequeno. |
| **JUnit 5** | Base dos testes; os documentos oficiais ficam fora do repositório e os testes que os usam são pulados sem eles. |
| **Testcontainers** | Os testes de integração (`*IT`) usam um PostgreSQL de verdade, descartável, em vez de um banco em memória com outro dialeto. |
| **jqwik** | Propriedades que valem para qualquer entrada: permutar linhas não muda o resultado, nenhum ativo da CDA é usado duas vezes, histórico vazio dá o mesmo que um trimestre só. |
| **ArchUnit** | As fronteiras entre coleta, leitura, domínio e API viram teste: cruzá-las quebra o build. Detalhes em [ArchUnit](#archunit-fronteiras-entre-módulos-como-teste). |
| **Spotless + palantir-java-format** | Formatação conferida no CI só nos arquivos que cada branch altera, para não reformatar o repositório de uma vez com vários branches abertos. Detalhes em [Formatação](#formatação-palantir-java-format-só-nos-arquivos-alterados). |
| **PITest** | Mede se os testes conferem o comportamento, não só se passam pela linha. Limite de 91% no CI do `main` ([qualidade.md](qualidade.md)). |
| **Next.js 16 / React 19** | A página lê a API pelo servidor Next: o navegador não fala com a API, e um erro dela aparece como erro, sem troca silenciosa pela amostra. |
| **Docker Compose** | O mesmo arquivo sobe o projeto em casa, no CI e, com `compose.aws.yaml`, em produção. As importações rodam como `docker compose run` da mesma imagem. |
| **GitHub Actions** | Testes e build em cada push, subida pelo Compose com checagem de saúde, e mutação só no `main` para não atrasar cada push. |
| **AWS: EC2 + CloudFront, por Terraform** | Mesmo desenho do De Olho no Deputado: o menor custo que mantém API, banco e página juntos, HTTPS sem domínio próprio, nenhuma porta aberta à internet. Instância própria pela conta de memória em [deploy-aws.md](deploy-aws.md). |

## Previsto no roteiro, ainda fora do código

| Item | Situação |
|---|---|
| **Redis** | Sobe no Compose local desde a Fase 0, mas o código não usa cache. Fica fora da produção (`compose.aws.yaml`). |
| **Mockito** | Vem no `spring-boot-starter-test`, mas nenhum teste o usa: as regras são funções sobre dados, testadas com dados. |

## ArchUnit: fronteiras entre módulos como teste

**O quê.** `ArchUnit 1.4.1` (`archunit-junit5`), regras em `backend/src/test/java/br/dev/deolho/fundo/ArquiteturaTest.java`,
rodando no `mvn verify` como qualquer teste.

**Por quê.** As fronteiras do roteiro (coleta, leitura, domínio, API) só existem enquanto alguém as confere. Um
teste falha no CI na hora em que a fronteira é cruzada; uma regra escrita num documento, não. A alternativa de
separar em módulos Maven daria a mesma garantia pelo compilador, mas obrigaria a reorganizar o projeto inteiro
enquanto outros branches estão abertos; o ArchUnit dá a garantia sem mover nenhum arquivo.

**Os módulos, como o código está hoje (dez/2026):**

| Módulo | Pacote | O que faz |
| --- | --- | --- |
| Coleta | `fundosnet` | Lista e baixa documentos do Fundos.NET, guarda o arquivo cru |
| Leitura | `carteira.cda`, `carteira.relatorio` | Transforma XML e PDF em tipos Java |
| Domínio | todo o resto de `carteira` (hoje `carteira.conciliacao` e os tipos comuns de `carteira`) | Regras: conciliação, e depois o *look-through* |
| Raiz | `br.dev.deolho.fundo` | Aplicação, importadores e controllers (API) |

O domínio é definido por exclusão ("`carteira`, menos a leitura") de propósito: um pacote novo, como o
`carteira.lookthrough`, entra nas regras de domínio sem ninguém precisar lembrar de incluí-lo.
`ArquiteturaRegrasTest.pacoteNovoEmCarteiraEhDominioSemAjuste` confere isso com um pacote de exemplo que grava no
banco.

**Regras:**

1. O domínio não depende de Spring, de JDBC (`java.sql`, `javax.sql`, `org.springframework.jdbc`, driver do
   PostgreSQL), de HTTP (`java.net.http`, `org.springframework.web`/`http`, servlet), da coleta nem da raiz.
2. A leitura não depende do domínio (fora os tipos comuns `carteira.Verificacao` e `carteira.DocumentoRecusado`).
3. A leitura não depende de JDBC, de HTTP nem da coleta, **fora os `Processador*`** (abaixo).
4. A coleta não depende de `carteira` nem da raiz: ela chama quem processa o documento pela interface
   `fundosnet.ProcessadorDocumento`.
5. Nada depende dos controllers (classes com `@RestController`/`@Controller` e as aninhadas nelas).
6. Os controllers não dependem da coleta: a API serve o que já foi importado. É o critério de pronto da Fase 0
   ("um teste de arquitetura falha se a API importar a camada de coleta diretamente"), conferido também com um
   controller de exemplo em `ArquiteturaRegrasTest`.
7. Sem ciclos entre pacotes abaixo da raiz.

**Violação real encontrada e decisão.** O `ProcessadorCda` mora em `carteira.cda`, mas é o adaptador entre a coleta
e a leitura: implementa `fundosnet.ProcessadorDocumento` e grava as posições com `JdbcTemplate`. A regra desejável
("a leitura não sabe de banco nem de coleta") é violada por ele, e só por ele. Mover a classe para a raiz resolveria,
mas mexe num arquivo que outros branches tocam; ficou a exceção pelo nome (`Processador*`), com um teste
(`aExcecaoDoProcessadorCdaContinuaNecessaria`) que falha quando a exceção deixar de ser necessária. Os leitores
(`LeitorCda`, `ExtratorRelatorioGerencial`) usam `@Component` do Spring; isso é permitido na leitura (é só a
anotação de registro do bean) e proibido no domínio.

## Formatação: palantir-java-format, só nos arquivos alterados

**O quê.** Spotless (`spotless-maven-plugin` 2.46.1) com o `palantir-java-format` 2.75.0, chamado por
`ferramentas/formatacao.sh`, que passa ao Spotless (`-DspotlessFiles`) só os arquivos Java alterados desde o ponto em
que o branch saiu da base (padrão `origin/main`), incluindo mudanças não commitadas e arquivos novos. O CI roda
`./ferramentas/formatacao.sh check` antes dos testes; para formatar, `./ferramentas/formatacao.sh apply`.

**Por que o palantir-java-format.** O código já segue o estilo dele de perto: 4 espaços, linhas de até 120
colunas, continuação com 8. O `google-java-format` puro usa 2 espaços e 100 colunas, e a variante AOSP, 4 espaços
e 100 colunas: as duas mudariam quase toda linha longa do projeto. Medido no `main` de 05/12/2026: o palantir mexe
em 56 dos 65 arquivos Java, mas em proporção pequena de linhas (109 de 661 no `MotorConciliacao`, por exemplo),
quase sempre quebrando de outro jeito uma expressão longa.

**Por que só os alterados.** Reformatar o repositório inteiro de uma vez conflitaria com todos os branches abertos
(há vários agentes trabalhando em paralelo). Conferindo só o que cada branch altera, o projeto converge para o
formato à medida que os arquivos são tocados, e nenhum branch herda conflito de formatação de outro. O custo: um
arquivo tocado sai formatado por inteiro, não só nas linhas mudadas. A formatação por linha (`--lines`) foi testada
e não serve: o palantir ignora o intervalo e formata o arquivo todo.

**Por que um script, e não o `ratchetFrom` do Spotless.** O `ratchetFrom` faz a mesma escolha de arquivos, mas pelo
JGit, que não reconhece uma worktree do Git (o `.git` dela é um arquivo, não um diretório) e falha com "Cannot find
git repository". Neste projeto vários agentes trabalham em worktrees; o script usa o `git` de linha de comando e
funciona nos dois casos.

**Base no CI.** Num pull request, o branch de destino; num push a outro branch, o `origin/main`; num push ao `main`,
o commit anterior ao push (`github.event.before`), porque ali o `origin/main` já é o próprio commit e nada seria
conferido. O checkout usa `fetch-depth: 0` para essas bases existirem.

# Decisões de produto e de dados

Registro das decisões de produto e de dados que mudam o que o site mostra. Cada uma com a data, o que foi decidido, por quê e o que faria a decisão mudar.

## 05/12/2026 | Sem preço de bolsa no site; só a cota patrimonial

**Decisão.** O site não importa nem exibe preço de fechamento (nem variação de preço, ágio/deságio ou retorno total). A página mostra apenas a **cota patrimonial** do Informe Mensal da CVM, com competência e fonte.

**Por quê.** As condições da B3 consultadas em 05/12/2026 (citações e links em [`fontes.md`](fontes.md#preço-de-bolsa-licença-consultada-em-05122026)) não permitem a um site público e gratuito republicar o fechamento obtido no site da B3, e a única permissão gratuita encontrada vale para quem já recebe os dados por contrato:

1. A página da série histórica COTAHIST diz que os dados são de propriedade exclusiva da B3, destinam-se estritamente à consulta informativa e que a coleta automatizada é vedada para quaisquer finalidades, comerciais ou não.
2. Os termos de uso do site vedam reprodução, publicação e distribuição do conteúdo sem consentimento por escrito, e limitam o uso dos dados do site ao uso pessoal.
3. O FAQ de distribuidores diz que dados de fim de dia e históricos de D-1 **obtidos pelas plataformas de Market Data da B3** podem ser distribuídos gratuitamente **por distribuidores ou redistribuidores**. O projeto não é distribuidor e não recebe dados por essas plataformas; o arquivo do site institucional não é uma delas. No melhor caso, a situação é ambígua, e a regra do roteiro é não publicar no ambíguo.

**Cota patrimonial × preço (texto que a página usa).** A cota patrimonial é o patrimônio líquido do fundo dividido pelo número de cotas, informada pelo administrador à CVM uma vez por mês. O preço é quanto a cota foi negociada na bolsa num dia. Os dois costumam diferir (ágio ou deságio) e o site mostra só o primeiro. A variação da cota patrimonial também não é o retorno do cotista: não inclui os rendimentos distribuídos, e o site não tem proventos validados para somá-los.

**O que mudaria a decisão.** Uma autorização por escrito da B3, a contratação de um distribuidor autorizado que permita exibição pública, ou uma fonte pública com licença aberta para o fechamento (nenhuma encontrada). Até lá, a Fase 6 fica sem preço; o item do roteiro registra o motivo.

**Fora de escopo por consequência:** robô no site da B3 (vedado pela própria página), preço "para uso pessoal" guardado no servidor, e qualquer cálculo de retorno total.

## 05/12/2026 | Comparador de rastreabilidade: fundos escolhidos por regra fixada antes de olhar os resultados

Ver [`comparador.md`](comparador.md). A regra de escolha (os dois maiores PL de crédito entre os 37 Fiagros abertos ao público geral e negociados em bolsa, com CDA em XML e Relatório Gerencial nos mesmos trimestres do RURA11) foi aplicada ao informe de 10/2026 antes de baixar qualquer relatório. Fundo cujo relatório não tem tabela por devedor fica com 0% e o motivo; não é trocado por outro.

## 05/12/2026 | Direção visual: área de fundos de instituição financeira

**Decisão.** A página segue o padrão de ficha de fundo de banco, gestora e ANBIMA/CVM: fundo cinza muito claro,
painéis brancos com borda fina, uma cor institucional (azul-marinho `#0a2d5c`) só no cabeçalho, nos links e nos
destaques, texto quase preto, raio de 2 px. Cabeçalho fixo com a navegação em texto; faixa de indicadores (PL, cota,
cotistas, competência) como num extrato; ficha técnica em chave-valor; dados em tabelas densas, números à direita
com algarismos tabulares e formato pt-BR; rodapé com fontes, atribuição da ODbL, aviso legal e data da coleta.
IBM Plex Sans, a fonte que já estava no projeto; hierarquia por tamanho e peso.

**Por quê.** O público confere números contra documentos; o visual de extrato e de informe de investimento é o que
ele já sabe ler, e não compete com os dados. A versão anterior (rótulos numerados em monoespaçada, cartões, laranja de
destaque) parecia peça de apresentação.

**Regras que o visual não pode quebrar.** Sem gradiente, sombra grande, ícone decorativo, emoji, roxo ou neon; selos
com palavra ("Sim", "Não", "Sem relatório aceito"), nunca só cor; contraste AA; divergência sem cor de alerta. No
celular, as tabelas largas rolam na horizontal com a primeira coluna fixa; a ordem das colunas põe valor e %PL antes do
texto, para o top 5, a data do dado e o link do documento caberem na primeira tela.

**Próximo passo da direção visual.** O [briefing de design](design/briefing.md) (05/12/2026) mantém esta direção e
a detalha para inscrição em prêmios: tese, referências, critérios dos júris e metas por cargo. O
[Design System](design/sistema.md) (05/12/2026) põe essa direção em tokens (cores com contraste medido, escala
tipográfica, espaço em múltiplos de 4, grade de 12/4 colunas) e em componentes compartilhados (linha de fonte,
"ver origem", tabela de dados, faixa de indicadores, ficha chave-valor, selo e aviso).

## 07/12/2026 | Conciliação: a mesma chave do crédito não basta para confirmar continuidade

**Decisão.** O histórico entre trimestres só confirma que um título de crédito é o mesmo se, além do identificador
(emissor + vencimento + indexador), a quantidade e a taxa declaradas na CDA ficaram dentro de
`Tolerancias.Continuidade`: quantidade até **110%** de variação relativa, taxa até **0,005 p.p.** Fora disso, a
concordância é `ATRIBUTOS_MUDARAM`, a confiança desce um nível e o par leva o motivo, gravado (V17,
`conciliacao_par.motivo_historico`) e servido pela API. Cotas ficam fora.

**Por quê.** A CDA não traz o código do ativo; a chave do crédito é inferência. A Copagri de set/2026 saía com
confiança alta só porque a chave era a de jun, embora a quantidade tenha ido de 20.885 para 102.119 e o spread de 6,5
para 13. Medido nas 4 CDAs do RURA11 (113 pares de crédito entre trimestres consecutivos): a quantidade mudou em 2
(ECO +71,3% com a mesma taxa, compra da mesma série; Copagri +389%), a taxa só na Copagri; amortização reduz o preço
unitário, não a quantidade. O limite de quantidade segue o protocolo das outras tolerâncias (maior caso legítimo
× 1,5, arredondado em 10 pontos); o de taxa é meia unidade da casa que a CDA imprime. Efeito: só a Copagri de set/2026
muda (alta → média); os pares não mudam.

**Descartado.** Spread ou quantidade na chave (o histórico deixaria de achar a posição e calaria o motivo); preço
unitário como critério (a amortização o derruba legitimamente); tratar como "contraria" (confiança baixa, sem outro
devedor reivindicando a posição); só deixar de confirmar, sem estado próprio (a confiança voltaria a alta e o motivo
se perderia); aplicar às cotas (CNPJ é identidade; a quantidade de cotas muda por subscrição e resgate). Detalhe e
medição em [conciliacao.md](conciliacao.md#atributos-do-título-continuidade-do-crédito).
