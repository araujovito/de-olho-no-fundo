# Carteira Aberta | Roteiro v4

> **Produto:** abrir o RURA11 no celular e, em 30 segundos, saber **quem deve dinheiro ao fundo**, quanto do patrimônio está com cada devedor, o que mudou desde o último trimestre e **onde a própria gestora e o documento entregue à CVM não dizem a mesma coisa**. Cada número leva à página e ao trecho do documento oficial de onde saiu.
>
> **Por que existe:** a qualidade do crédito dentro da carteira é o que move o valor de um Fiagro, e hoje ela está espalhada em documentos que não conversam entre si. O projeto é também o portfólio para a vaga-alvo **ANBIMA: Analista Desenvolvedor Java Júnior**. O assunto (conciliação de informação regulatória de fundos, com rastreabilidade) é o próprio domínio da vaga.
>
> **Não é** recomendação de investimento nem avaliação de crédito. O site mostra o que os documentos dizem e onde eles divergem, sem nota de risco própria.

Este roteiro substitui o v2 (commit `0eaefb3`, de 04/12/2026) e **preserva tudo o que o v2 já entregou e validou**. O que muda vem de uma investigação feita em 04/12/2026, descrita na seção 2.

**v4 (06/12/2026):** o site passa a servir quem acompanha uma carteira própria de fundos e ações. Cada visitante marca os seus itens numa lista que **só existe no navegador**. O conjunto que o site cobre é escolhido por critério público, escrito neste roteiro, e não pela carteira de ninguém. Os fundos continuam; entram as companhias abertas (Fase 9). A Fase 8 (FIIs de papel) segue válida, com prioridade menor.

---

## Próxima publicação: piloto do painel de crédito
- Fechar o fluxo ficha do RURA11 → painel → Dacalda, Copagri ou Agro Norte → documento de origem.
- A posição, a situação no Informe e o evento têm cada um sua data. Um fato novo não vira atributo da carteira de um mês anterior.
- Conferir o [roteiro de homologação](piloto-credito.md) com os dados autorizados antes de promover a versão. O piloto com amostras não significa deploy.

## Revisão de dezembro de 2026: o que o painel acrescenta à carta

O radar, o comparativo da carteira e a qualidade do dividendo ficam no painel de risco. A comparação de dividendos mostra cobertura contábil no mês, no trimestre e em 12 meses, com gráfico mensal da diferença por cota; as demonstrações de junho de 2026 dão um recorte anual separado de base distribuível e de caixa. Essas duas bases não se completam nem se substituem.

As três próximas frentes podem usar branches separadas. A integração deve preservar as rotas e os resultados anteriores.

| Ordem | Frente | Critério de aceite |
|---|---|---|
| 1 | Histórico de desfechos no radar | Lot, Dacalda e Agrivale: registrar por código do título a data do fato, a divulgação e a observação do projeto quando verificável. Distinguir pagamento do devedor, repasse aos titulares e recebimento pelo fundo. Contar antecedência apenas quando houver duas datas comparáveis; prazo passado ou silêncio não confirmam atraso. |
| 2 | Motivos da mudança mensal de posição | Separar o evento documentado da variação líquida. Compra, venda, amortização ou ajuste só explicam um valor se a fonte fizer essa ligação. Ausência no quadro não vira zero, saída nem quitação. |
| 3 | Cadeia de exposição indireta | Conferir cota, título e devedor com a mesma data-base de carteira; rótulo de emissor e coincidência de taxa não são prova do ativo. Mostrar o elo sem fonte como lacuna. Não somar o recorte ao total da carteira nem alterar exposição confirmada por coincidência. |

Antes de publicar, verificar o painel em celular e desktop, com a direção padrão e a prévia Z. Homologar as rotas com o acervo autorizado antes de tratar a demonstração local como resultado de produção.

## 1. A empresa: orquestração de agentes

O projeto é tocado como uma empresa enxuta. Cada agente tem cargo, responsabilidade e critério de entrega. **Thoth é o P.O.**: mantém o backlog, define o aceite de cada fase e revisa cada entrega antes de ela chegar ao Vitor. **Vitor é o dono do produto**: aprova a direção, testa e dá o veredito final.

| Cargo | Responsabilidade | Entra |
|---|---|---|
| **P.O. (Thoth)** | Backlog, prioridade, critérios de aceite, revisão de cada entrega, decisões de escopo, registro de decisões | Sempre |
| **Engenheiro de Dados** | Coleta na CVM e no Fundos.NET, arquivo cru versionado, parsers de XML e CSV, importadores idempotentes | Fases 1, 2, 5 |
| **Engenheiro de Documentos** | Extração de tabelas de PDF por coordenada, autoverificação da extração, perfis de layout | Fase 2 |
| **Backend** | Java 21 + Spring Boot: motor de conciliação, regras, API, contratos | Fases 3 em diante |
| **Analista de Crédito** | Papéis de crédito (emissor, securitizadora, devedor, lastro), interpretação de divergências, linha do tempo de devedores, *look-through* | Fases 2, 3, 5 |
| **Frontend** | Next.js/React, mobile primeiro: página do fundo, devedor, divergências, proveniência | Fases 4 em diante |
| **QA** | Testes, conferência contra fonte oficial, **teste fora da amostra**, auditoria manual de pares conciliados | Toda fase, antes do aceite |
| **DevOps** | Docker, CI, publicação, custo | Fases 0 e 7 |

**Regras da empresa** (iguais ao v2, mais duas):
1. Nenhuma entrega vai ao Vitor sem passar pelo P.O., que confere o critério de aceite da fase.
2. Nenhum agente decide escopo sozinho; mudança de prioridade passa pelo P.O.
3. Nenhum número sem fonte, competência e data de coleta visíveis.
4. O Vitor recebe o resumo da fase pronta e aprova (ou pede ajuste) em uma mensagem.
5. **Uma fase por vez, sem trabalho paralelo duplicado.** Antes de mexer em arquivo, conferir `git status`: mais de um agente usa este repositório.
6. **Regra calibrada em um mês é testada em outro.** Tolerâncias e heurísticas só valem depois de passar em competências que não serviram para construí-las.

## 2. O que a investigação de 04/12/2026 mudou

Fatos verificados nos arquivos oficiais. Os scripts da prova de conceito estão descritos na seção 3.

1. **O RURA11 consta no [CDA aberto da CVM](https://dados.cvm.gov.br/dataset/fi-doc-cda) na competência trimestral de setembro de 2026.** O arquivo `cda_fie_202609.csv` tem 77 posições com o RURA11 como titular (CNPJ 42.479.593/0001-60, documento 1348746). Entre as 46 posições classificadas como títulos do agronegócio, há 45 CRAs e uma CPR. Os códigos do ativo e os identificadores do emissor vieram vazios nessas 46 linhas. No arquivo de outubro o RURA11 aparece apenas como ativo de outros fundos; isso não contradiz a entrega trimestral de setembro. Use o CSV para conferir quantidade, valores e PL da CDA, sem sobrescrever o PL do Informe Mensal.
2. **O [XML da CDA no Fundos.NET](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1348746) traz mais detalhes.** Há entregas trimestrais (dez/2025, mar/2026, jun/2026 e set/2026). O XML fornece campos de emissor, vencimento, indexador, taxa e valor quando preenchidos, além do CNPJ em posições em cotas de outros fundos. **Emissor não é devedor**: o XML não permite afirmar quem é o devedor só a partir do CNPJ do emissor.
3. **O Relatório Gerencial mensal (PDF) traz a tabela por devedor**: setor, região, garantia, tipo, indexador, taxa, R$ e %PL, com cerca de 55 a 57 devedores. **Não traz CNPJ** de ninguém.
4. **A ligação entre devedor e ativo funciona.** Uma prova de conceito extraiu a tabela do PDF pela posição das palavras e conciliou com a CDA em cinco etapas:

   | Trimestre | Linhas extraídas | Soma das linhas × TOTAL do relatório | Valor conciliado |
   |---|---|---|---|
   | dez/2025 | 69 | +R$ 0,1 mi | 100% |
   | mar/2026 | 68 | −R$ 0,2 mi | 98,5% |
   | jun/2026 | 69 | R$ 0,0 | 94,5% |
   | set/2026 | 71 | −R$ 0,3 mi | 100% (menos R$ 0,1 mi) |

   Em todos os quatro, o TOTAL do relatório é igual ao PL da CDA. As regras foram montadas em set/2026; dez, mar e jun serviram de teste fora da amostra e expuseram dois defeitos de extração, já corrigidos (cabeçalho sem a coluna "Taxa" e garantia longa invadindo a coluna "Tipo").
5. **As duas fontes divergem, e a divergência é informação:**
   - a taxa difere em vários CRAs (Frialto: 6,50% no relatório × 5% na CDA; José Domingos Lot: 5% × 2%);
   - Leal, set/2026: R$ 19,4 mi no relatório, mas %PL de 1,7%, que corresponde aos R$ 27,8 mi da CDA;
   - Consentini, jun/2026: R$ 75,8 mi × R$ 72,2 mi, com a mesma taxa;
   - mar/2026: a cota que em setembro é da Portal Agro aparece dividida entre "Biotrop" e "Portal Agro".
6. **Cerca de 42% do PL está em cotas de outros Fiagros.** Para chegar às empresas, é preciso abrir esses fundos também.
7. **Antes de 05/2025** o RURA11 reportava como FII: `FII/DOC/INF_TRIMESTRAL` tem a carteira ativo a ativo até 31/03/2025. A série do informe mensal de Fiagro na CVM começa em 05/2025.
8. **Universo comparável:** o informe de 10/2026 lista 316 Fiagros, 37 deles abertos ao público geral e negociados em bolsa.

## 3. Ativos herdados

- **Do v2 (Thoth):** Fase 0 quase pronta; Fase 1 com importação manual validada (out e set/2026), versões por (classe, competência, versão), SHA-256 do arquivo, reapresentação sem apagar histórico, e o achado de que `BRRURAR01M16` é o recibo RURA13, não a cota RURA11 (`BRRURACTF004`).
- **Da investigação:** uma prova de conceito descartável, em Python, mantida fora do repositório. Ela serve de especificação executável para a Fase 3, que a reimplementa em Java; não é código a ser portado linha a linha.

---

## 4. Backlog: fases e critérios de aceite

### Fase 0: Fundação | pronta (05/12/2026)
**Responsáveis:** P.O. + DevOps
- [x] Java 21, Spring Boot, Maven, PostgreSQL 16, Flyway, Redis 7 disponível, Compose, CI definido.
- [x] Subida ponta a ponta pelo Compose em ambiente limpo. **Homologado em 05/12/2026** a partir de uma cópia limpa do repositório (`git archive`, projeto Compose próprio `deolho-fundo-homolog`, volume novo, desmontado com `down -v` no fim): build e subida em 49 s com `--wait`, os três serviços saudáveis, `/actuator/health` = `UP`, Flyway aplicou V1 a V4 num banco vazio. O CI repete a subida pelo Compose a cada push.
- [x] Publicar em `araujovito/de-olho-no-fundo` (repositório público); CI verde no GitHub Actions (as três últimas execuções do `main` em 05/12/2026, todas verdes).
- [x] **Guardas de qualidade desde o início:** ArchUnit para as fronteiras entre módulos (coleta, extração, conciliação, API), PITest com limite mínimo de mutação nos módulos de regra, e formatação verificada no CI. **Feito:** `ArquiteturaTest` (7 fronteiras; o domínio é "carteira menos a leitura", então o `carteira.lookthrough` entra sem ajuste; uma violação real aceita e registrada, o `ProcessadorCda`); formatação com o palantir-java-format conferida no CI só nos arquivos alterados (`ferramentas/formatacao.sh`); mutação com limite de 92% ([qualidade.md](qualidade.md)). Porquês em [decisoes.md](decisoes.md). Medido em 05/12/2026 com o nome trocado entre trimestres incluído: 639 de 689 mutantes mortos (93%), acima do limite de 92%.
- **Pronto quando:** o app sobe pelo README a partir de ambiente limpo, o CI fica verde e um teste de arquitetura falha se a API importar a camada de coleta diretamente.

### Fase 1: Informe mensal | importação validada (v2)
**Responsáveis:** Eng. de Dados + QA
- [x] Informe Mensal FIAGRO da CVM: PL, cota patrimonial e cotistas conferidos com a ficha oficial; reimportação idempotente; reapresentação versionada.
- [x] Homologar o Compose e uma rodada da janela de 12 meses antes de agendar. **Feito em 05/12/2026**, no mesmo ambiente limpo da Fase 0: `./scripts/importar-informe.sh 2026-10` gravou 1 versão e a segunda execução, 0; a API devolve PL R$ 1.637.532.924,20, cota R$ 10,23 e 112.101 cotistas, os números da ficha oficial; competência não importada responde 404. A janela (`--janela`, 12 meses completos: dez/2025 a nov/2026) importou 10 competências novas, reconheceu out/2026 como já importada e tratou nov/2026 como ainda não publicada pela CVM (404 só no mês recém-encerrado); a segunda passada gravou 0. A série longa também subiu pelo Compose: `importar-serie-fii.sh` gravou 40 informes mensais e 13 trimestrais FII (0 na segunda passada) e, com os meses Fiagro, `GET /serie-longa` devolveu 57 meses de fev/2022 a out/2026 sem lacuna, como na seção abaixo. Agendar continua sendo decisão do Vitor (cron da máquina, README).
- [x] **Série longa:** juntar `FII/DOC/INF_MENSAL` e `INF_TRIMESTRAL` (até 03/2025) ao `FIAGRO/DOC/INF_MENSAL` (desde 05/2025). Verificar onde está abril/2025; se não existir, a lacuna aparece como lacuna.
  **Feito (05/12/2026), conferido nos arquivos oficiais:** 57 meses, de fev/2022 a out/2026, **sem lacuna**. FII mensal de fev/2022 a mai/2025 (40 meses); Fiagro de jun/2025 a out/2026 (17 meses). **Abril/2025 está no informe mensal FII** (PL R$ 1.635.392.258,51, 86.703 cotistas, entregue em 12/05/2025); mai/2025 também veio como FII, e o ZIP Fiagro de 05/2025 não traz o RURA11. Primeiro ponto: fev/2022, PL R$ 600.311.737,55, 5.097 cotistas. Carteira do trimestral FII: 13 informes de 31/03/2022 (entregue sem ativo listado) a 31/03/2025 (84 ativos, R$ 1.608.628.687,29). Achado: em jun, jul e ago/2025 o Fiagro declara a cota igual ao PL; a série mostra o valor e marca a incoerência. Endpoint `GET /api/fundos/rura11/serie-longa`; mês sem fonte sai como `LACUNA`. Detalhes em `docs/fontes.md`.
- **Pronto quando:** a série de PL e cota patrimonial cobre desde a entrada em bolsa (2022), com a fonte de cada ponto e as lacunas declaradas.

### Fase 2: Coleta e extração da carteira (nova)
**Responsáveis:** Eng. de Dados + Eng. de Documentos + Analista de Crédito + QA
- [x] **Coletor do Fundos.NET** (condições de uso registradas em `docs/fontes.md`; passada real em 05/12/2026: 304 documentos listados, 60 baixados, 6 CDAs aceitas, 54 Relatórios Gerenciais guardados; a segunda execução não baixa nada): listar os documentos do fundo (`pesquisarGerenciadorDocumentosDados?cnpjFundo=`), baixar (`downloadDocumento?id=`) e guardar o arquivo cru com id, categoria, competência, data de entrega e SHA-256. Ritmo espaçado, repetição com espera crescente, nunca dois downloads do mesmo id. **Antes de automatizar:** registrar as condições de uso do Fundos.NET. A interface não é uma API documentada e pode mudar sem aviso.
- [x] **Parser da CDA (XML `urn:cda`):** tipos Java (records) para cada bloco (`TIT_PUB`, `TIT_AGRO_CRED_PRIV`, `COTAS`, `DEMAIS_N_CODIF`). Valores em `BigDecimal`, vírgula decimal tratada no parser, nunca no domínio. Revisado pela QA com leitura independente das quatro CDAs; os casos de aceitação silenciosa que ela achou foram corrigidos. **Pendente:** o XSD oficial não foi localizado; sem ele, os códigos de aplicação valem pelo que foi observado e um código novo recusa o documento.
- [x] **Extrator do Relatório Gerencial (PDF):** Apache PDFBox com coordenadas de cada palavra, lidas na ordem do conteúdo. Colunas de texto livre separadas pela fronteira do cabeçalho e pelo centro da célula; colunas numéricas reconhecidas pelo **formato do valor** (tipo, indexador, taxa, R$, %PL), não pela posição. Notas de rodapé descartadas pelo marcador sobrescrito que as abre (a altura da fonte não separa: em set/2026 tabela e nota têm 6 pt). O layout é tratado como **perfil por gestora**, para que um segundo layout seja um perfil novo, não um `if`.
- [x] **Autoverificação da extração**, que barra a importação quando falha: soma das linhas = TOTAL declarado (tolerância do arredondamento); TOTAL = PL da CDA da mesma data; R$/PL coerente com %PL linha a linha (incoerência vira divergência registrada, não erro).
- [x] **Proveniência fina:** cada linha extraída guarda página e retângulo; cada posição da CDA guarda o caminho do nó XML. (A ligação ao id do documento entra com o coletor.)
- [x] **Papéis distintos** (regra do v2, mantida; nos tipos, o emissor da CDA não tem campo de devedor e o devedor do relatório não tem CNPJ): instrumento, securitizadora (emissora do CRA) e devedor nunca se confundem. Um devedor pode ter vários instrumentos e um instrumento pode ter mais de um devedor.
- **Pendências que passam para a Fase 3:** processar os 54 Relatórios Gerenciais guardados (escolhendo a versão ativa por competência: 3 estão substituídos), opção de reprocessar uma CDA já aceita quando o leitor mudar, e o XSD oficial da CDA.
- **Pronto quando:** os quatro trimestres com CDA (dez/2025 a set/2026) e os 12 relatórios mensais são coletados, extraídos e passam na autoverificação; um teste com o PDF real de cada trimestre falha se uma única linha sumir.

### Fase 3: Motor de conciliação (nova, o centro técnico do projeto)
**Responsáveis:** Backend + Analista de Crédito + QA
- [x] **Conciliação em etapas, da regra mais estrita à mais frouxa.** Cada par guarda a etapa que o casou e a evidência:
  1. mesma taxa e valor dentro do arredondamento do relatório;
  2. só valor (CDA sem taxa, ou taxa divergente entre as fontes);
  3. cota de Fiagro por valor relativo (as fontes avaliam a cota de jeitos diferentes);
  4. várias linhas do relatório que somam um único ativo da CDA (séries de CRA, tranches de cota);
  5. mesma taxa, com o %PL do relatório batendo com a CDA.

  O que não fecha fica **não conciliado**. Nenhuma etapa adivinha.

  Desvio aceito na implementação: as etapas 3 e 4 rodam juntas para as cotas. Em sequência, a etapa 3 entregava a uma linha sozinha a cota que só uma soma de linhas fechava (Portal Agro, mar/2026). O crédito segue em sequência 1 → 2 → 4 → 5. Detalhes em `docs/conciliacao.md`.
- [x] **Atribuição ótima, não gulosa:** algoritmo húngaro (custo = erro normalizado) dentro de cada etapa, implementado e testado no projeto. O número de candidatos por linha vira a medida de ambiguidade e define a confiança (alta, média, baixa).
- [x] **Livro de divergências:** taxa diverge, valor diverge, %PL incoerente com R$, linha agregada e nome trocado entre trimestres (a mesma posição, pelo CNPJ do fundo investido ou pelo identificador estável do título, com outro nome no relatório do trimestre anterior; usa a ligação entre trimestres, abaixo). Cada divergência traz os dois lados com proveniência e redação neutra ("o relatório informa X; a CDA informa Y"; no nome trocado, "em mar/2026 o relatório chama de X (linha, página); em set/2026, de Y", com o nó do XML de cada CDA). Nos quatro trimestres oficiais, encadeados, não aparece nenhum nome trocado ([conciliacao.md](conciliacao.md#ligação-entre-trimestres)).
- [x] **Terceira fonte como gabarito:** as Demonstrações Financeiras anuais (Fundos.NET, por exemplo o id 1329258, ref. 30/06/2026) listam os CRAs. A QA usa a DF de jun/2026 para auditar manualmente uma amostra de pares e medir **falsos pares**, não só cobertura. Feito em `docs/auditoria-df-2026-06.md`: nenhum par de jun/2026 contradito pela DF (0 de 53 decididos; IC 95% até 6,7%, por etapa até 60%, amostra pequena); a DF mostrou o par Ponto Rural de set/2026 trocado, e `ParTrocadoSet2026Test` confere a correção feita pela ligação entre trimestres.
- [x] **Testes que chamam atenção pelo método**:
  - testes de propriedade (jqwik): permutar as linhas não muda o resultado; dividir um ativo em tranches é recomposto pela etapa 4; nenhum ativo da CDA é usado duas vezes;
  - arquivos de referência (*golden files*) dos quatro trimestres reais;
  - protocolo fora da amostra documentado: a tolerância de cada etapa é escolhida em um trimestre e avaliada nos outros, e o resultado vai para `docs/conciliacao.md`;
  - [x] mutação (PITest) no módulo de regras, com limite no CI ([qualidade.md](qualidade.md)).
- [x] **Ligação entre trimestres pelo CNPJ do fundo investido** (feita: o histórico só desempata trocas que o arredondamento do relatório não decide; corrigiu Biotrop/Ponto Rural em set/2026, confirmado pela DF, e TerraMagna/Goplan em mar/2026, ainda sem terceira fonte). O motor recebe um trimestre por vez, e as cotas de Biotrop e Ponto Rural têm valores quase iguais; um trimestre isolado não decide. O histórico de pares anteriores entra como evidência, não como regra que se sobrepõe ao valor.
- **Resultado (05/12/2026), tolerâncias calibradas em set/2026 e aplicadas sem reajuste:** dez/2025 100%, mar/2026 100%, jun/2026 94,54% (sobra: Consentini, R$ 75,8 mi), set/2026 99,99%. Auditoria contra a DF e ligação entre trimestres feitas.
- **Pronto quando:** nos quatro trimestres, ≥ 94% do valor está conciliado (o patamar da prova de conceito); a auditoria contra a DF de jun/2026 não encontra par falso na amostra; toda sobra aparece no livro de divergências com o motivo.

### Fase 4: Página do RURA11 | MVP
**Responsáveis:** Frontend + Backend + QA
- [x] **Backend: os pares e o livro de divergências viram dado servido** (05/12/2026). Migração `V8__relatorio_gerencial_e_conciliacao.sql`; os Relatórios Gerenciais guardados são extraídos com página e retângulo e as verificações gravadas (aceitos ou recusados, com o motivo); cada trimestre com CDA é conciliado com o histórico dos anteriores e gravado em versões (mesmo conteúdo não grava; regra ou documento novo vira versão nova, a anterior continua consultável); `scripts/importar-conciliacao.sh` reprocessa; API em `/api/fundos/rura11` (`relatorios-gerenciais`, `conciliacoes[/{AAAA-MM}]`, `divergencias/{AAAA-MM}`, `exposicao/{AAAA-MM}`, `devedores[/{chave}/linha-do-tempo]`). Nos documentos oficiais, os números servidos são os da Fase 3: 100,00 / 100,00 / 94,54 / 99,99%. Ver `docs/conciliacao.md`, "Persistência e API".
- [x] Página mobile primeiro: PL, cota patrimonial, **exposição por devedor** (R$, %PL, setor, região, garantia, instrumento, securitizadora), concentração (top 5, top 10), competência de cada bloco e fonte. **Tela feita (05/12/2026)**: seção "Exposição por devedor" da ficha, com o relatório escolhido por `?competencia=` (padrão, o mais recente aceito), tabela com a primeira coluna fixa no celular, etapa e confiança do par; set/2026: top 5 R$ 332,8 mi (20,2% do PL), top 10 R$ 554,5 mi (33,7%). Ver `frontend/README.md`.
- [x] **Proveniência visível:** tocar em um número abre o documento oficial na página certa, com o trecho destacado (retângulo guardado na Fase 2). **Tela feita**: valor e %PL abrem o PDF no Fundos.NET na página da linha; a página, a linha e a posição (x, y) aparecem como texto, e a posição da CDA com o nó do XML. **Desvio:** o trecho não é destacado sobre o PDF (o arquivo não é servido pelo site; o visualizador do Fundos.NET não aceita marcação).
- [x] **Linha do tempo do devedor:** quando entrou, como o valor mudou, quando passou a ter provisão (texto do relatório), quando saiu. **Tela feita** em `/devedor/{chave}` (entrada, valor e %PL por mês, saída, meses sem relatório aceito com o motivo). **Falta:** o texto de provisão não é extraído; a tela mostra "não extraída" com a pendência da API.
- [x] **Selo de divergência** onde as fontes discordam, com os dois lados. **Tela feita**: coluna "Divergência" (Sim/Não) na exposição de mês com CDA e seção "Divergências entre relatório e CDA" com os dois lados, documento, página ou nó, em redação neutra.
- [x] Meses sem CDA mostram só o relatório, com o aviso de que a ligação ao ativo vem do último trimestre. **Tela feita**: aviso com a competência e o link da CDA usada; sem coluna de divergência nesses meses.
- **Pronto quando:** o Vitor, no celular e sem ajuda, encontra os cinco maiores devedores, diz de quando é o dado, abre o documento de origem de um deles e acha uma divergência, tudo em 30 segundos cada. Thoth revisa e demonstra antes do aceite. **Situação (05/12/2026):** telas prontas e conferidas com os documentos reais; o teste com o Vitor no celular ainda não foi feito e é dele (a Fase 4 só fecha depois dele).

### Fase 5: *Look-through*, abrir os Fiagros dentro do Fiagro
**Responsáveis:** Eng. de Dados + Analista de Crédito + Backend
- [x] Aplicar coleta, extração e conciliação às cotas de Fiagro que o RURA11 tem, começando pelas maiores (feito para a CDA, em 05/12/2026: 64 CDAs, 4 do RURA11, 57 de 19 fundos de nível 1 e 3 de nível 2, em diretório fora do repositório, pelo `ClienteFundosNet`; ver `docs/lookthrough.md`). Os "cerca de 42%" são de set/2026 (R$ 691,4 mi, com os R$ 254,0 mi do Itaúba); em dez, mar e jun as cotas são 18,8%, 24,0% e 21,7% do PL. **Relatórios dos investidos (05/12/2026):** nenhum dos fundos investidos publica Relatório Gerencial no Fundos.NET, em competência nenhuma (listagens completas guardadas na coleta); não houve o que baixar nem layout de gestora a perfilar. O caminho (listagem → manifesto → perfil por gestora → autoverificação soma = TOTAL e TOTAL = PL da CDA → conciliação com o mesmo motor e tolerâncias) está implementado e testado com documentos montados, com o registro de perfis vazio.
- [x] Exposição indireta proporcional à participação (valor da posição ÷ PL do investido), separada da direta e **sem dupla contagem**, com níveis e ciclos tratados e testes de propriedade (soma igual ao PL, nenhuma posição duas vezes, permutação). Resultado, em R$ mi, na importação depois da salvaguarda de sigilo (V9): dez/2025 direta 1.339,2, indireta detalhada 107,6, não detalhada 202,6; mar/2026 1.254,8, 131,8, 264,8; jun/2026 1.292,5, 77,9, 280,1; set/2026 953,7, 427,4, 264,0. O não detalhado é, em sua maior parte, PL do investido incoerente com as posições que ele mesmo declara (R$ 160 a 240 mi por trimestre), registrado com os dois números; depois vêm as posições com prazo de confidencialidade, agregadas sem identificação (R$ 5 a 50 mi).
- [x] Os casos de recuperação ganham a ligação entre o CRA original e o veículo, com evidência documental: Portal Agro → Jatobá (63884798000100) e Consentini → TPUO (61080311000100), ambos no relatório gerencial de out/2026 (id 1385016, p. 4) e no cadastro do Fundos.NET; Jatobá também na DF de jun/2026 (id 1329258, nota 21). Lacuna declarada: nenhum documento põe o nome Consentini ao lado do CRA (a DF dá "Pessoa Física"); esse elo é o da conciliação.
- [x] O look-through virou dado servido (05/12/2026): migração `V7__lookthrough.sql`, uma versão por competência (reimportar o mesmo resultado não grava nada; regra ou documento novo vira versão nova, sem apagar a anterior), importação pelo diretório da coleta com SHA-256 conferido (`scripts/importar-lookthrough.sh`, caminho pela variável `FUNDO_LOOKTHROUGH_DADOS`) e `GET /api/fundos/rura11/lookthrough[/{AAAA-MM}[/emissores|/nao-detalhado|/ligacoes-de-recuperacao]]`, com documento do Fundos.NET, nó XML, competência e data de coleta em cada número. Ver `docs/lookthrough.md`, "Persistência e API". Tela compacta na ficha (direta, indireta detalhada e não detalhada, somando o PL), 05/12/2026. **Página de detalhe** em `/lookthrough` (05/12/2026): por competência, resumo somando o PL, maiores emissores declarados (rotulados como não devedores) com a indireta aberta por fundo investido, cada parcela não detalhada com motivo, CDA e nó do XML, e os casos Consentini → TPUO e Portal Agro → Jatobá com evidências e lacunas. A exposição por devedor (`lookthrough/{AAAA-MM}/devedores`) tem lugar na página e aparece quando o backend a servir.
- [x] **Exposição por devedor direta + indireta** (05/12/2026): migração `V10__lookthrough_por_devedor.sql` e `GET /api/fundos/rura11/lookthrough/{AAAA-MM}/devedores`. O PL em cinco partes que somam exatamente (teste de propriedade e `CHECK` no banco): direta por devedor (conciliação do RURA11), indireta por devedor (participação × exposição conciliada no investido), direta sem devedor, indireta só até o emissor (com o motivo do fundo) e não detalhada. Nome de devedor entre gestoras só por igualdade normalizada; os parecidos ficam listados sem somar. Cada parcela com CDA e nó, relatório, página e linha; posição restrita não aparece. Ver `docs/lookthrough.md`, "Por devedor".
- **Pronto quando:** a exposição por devedor soma direta + indireta, e a parcela não detalhada aparece com seu tamanho. **Resultado (05/12/2026), em % do PL, dez/2025, mar, jun e set/2026:** chega ao devedor 67,5 / 61,8 / 57,4 / 54,0 (toda pela direta; bate com a parte de crédito do comparador); indireta só até o emissor 6,5 / 8,0 / 4,7 / 26,0; não detalhada 12,3 / 16,0 / 17,0 / 16,0; direta sem devedor (caixa, título público, sem par) 13,7 / 14,2 / 20,9 / 4,0. A soma e a separação estão feitas; a **indireta por devedor é zero** porque nenhum investido publica Relatório Gerencial no Fundos.NET. Chegar ao devedor dentro dos investidos depende de outra fonte (site da gestora, DF anual, rating) ou de uma regra por tipo de título (CPR/CDCA: emitente é devedor), decisão do P.O.

### Fase 6: Cotação, posição pessoal e comparador (v2, Fase 4)
**Responsáveis:** Eng. de Dados + Backend + Frontend
- [x] ~~Preço de fechamento por arquivo oficial ou provedor autorizado~~ **Licença verificada em 05/12/2026: a B3 não permite publicar o preço** (termos do site e da página do COTAHIST; ver `docs/fontes.md` e `docs/decisoes.md`). A página fica só com a cota patrimonial e explica cota × preço; sem ágio/deságio.
- [x] Variação de preço separada de retorno total; sem proventos validados, sem retorno total. Sem preço publicável, nenhum dos dois é mostrado; o comparador diz por quê.
- [x] Quantidade de cotas só no navegador; nunca a posição do Vitor no repositório, no servidor ou em testes públicos. **Feito (05/12/2026):** seção "Sua posição" da ficha; a quantidade fica no `localStorage` (campo sem `name`, formulário não enviado: nada na URL, no servidor ou em log), com botão Apagar. Mostra o valor patrimonial da posição (cotas × cota patrimonial, com a data da cota e o aviso de que não é preço de mercado) e a parte proporcional dos 5 maiores devedores do relatório e da parcela não detalhada do look-through, cada uma com o documento e a data. Testes com quantidades fictícias e `localStorage` simulado (`frontend/posicao.test.mjs`).
- [x] Comparador com 2 ou 3 Fiagros de crédito dentre os 37 listados ao público geral, só com período, método e cobertura comparáveis. **O comparador inclui a métrica do próprio projeto:** quanto da carteira de cada fundo é rastreável até o devedor. **Feito (backend):** RURA11, KNCA11 e XPAG11, de dez/2025 a set/2026, as quatro competências comparáveis. % do PL rastreável: RURA11 86,29 / 85,82 / 79,10 / 80,56; KNCA11 96,80 / 90,81 / 83,12 / 85,98; XPAG11 79,33 / 82,12 / 76,92 / 79,91. Método, regra de escolha e limites em `docs/comparador.md`; `GET /api/comparador/rastreabilidade`. Tela em `/comparador` (05/12/2026).
- **Pronto quando:** a tela distingue as séries e a comparação diz o que não é comparável.

### Fase 7: Publicação e portfólio (v2, Fase 5)
**Responsáveis:** DevOps + P.O. + QA
- [x] Condições de reutilização e atribuição de cada fonte registradas antes de publicar. **Feito:** `docs/fontes.md`, "Condições de reutilização e atribuição" (consultadas em 05/12/2026: ODbL da CVM com o texto de atribuição, que está no rodapé e na seção de fontes da página; Fundos.NET sem licença declarada, tratado pela leitura mais restrita) e "Preço de bolsa" (B3 não permite publicar).
- [x] Publicação na AWS reaproveitando o desenho do De Olho no Deputado (Terraform, EC2 pequena com Compose, CloudFront). Avaliar se os dois projetos cabem na mesma instância. Plano gratuito e alerta de orçamento não travam a cobrança. **Feito em 06/12/2026:** <https://dtzljvdhpfcyx.cloudfront.net>, t3.small própria (a medição para dividir com o Deputado não foi feita; o Vitor preferiu desligar o Deputado, que segue com disco e IP cobrados), carga completa conferida contra o uso local, alerta de orçamento de US$ 35 contando o gasto antes do crédito. Lighthouse e axe medidos na URL pública ([design/inscricao.md](design/inscricao.md#medido-na-url-pública-06122026)). Detalhes em [deploy-aws.md](deploy-aws.md).
- [x] README com diagrama, a tabela de conciliação por trimestre, o livro de divergências como exemplo e evidência do CI. **Feito:** `README.md`, seção "Arquitetura" (selo do workflow `ci.yml` e diagrama em Mermaid), "Conciliação por trimestre: Relatório Gerencial × CDA" e "Exemplo do livro de divergências".
- [ ] Demo de entrevista em 5 minutos: (1) reimportar sem duplicar; (2) extrair o PDF e mostrar a autoverificação barrando um layout quebrado; (3) a conciliação ligando "Hohl" a um CRA da True Securitizadora; (4) uma divergência com os dois documentos lado a lado. **Roteiro escrito** no `README.md` ("Demo de entrevista (5 minutos)"); falta o Vitor ensaiar e apresentar.
- [ ] Post no LinkedIn só após aprovação do rascunho pelo Vitor.
- **Pronto quando:** o site está no ar, o Vitor compartilha o link e o post sai.

### Fase 8: FIIs de papel, outros fundos (prioridade da semana de 28/12/2026)
**Responsáveis:** Eng. de Dados + Eng. de Documentos + Backend + Frontend + QA

O projeto passa do RURA11 para os maiores FIIs de papel. A diferença de fundo: esses fundos não entregam CDA, mas o **informe trimestral de FII da CVM** traz cada CRI com o **código**, e o relatório gerencial da Kinea também traz. Com a chave comum, a ligação é pelo código, e as etapas por taxa e valor do RURA11 deixam de ser o caminho principal. Investigação e motor: [fiis-de-papel.md](fiis-de-papel.md). Extração: [metodologia-extracao.md](metodologia-extracao.md).

- [x] **Investigação no KNCR11** (mar, jun e set/2026; 06/12/2026). Pelo código, liga 94,8%, 94,6% e 96,6% do valor CRI/CRA do informe; o que não liga é sobretudo compromissada lastreada em CRI. Em mar e jun, todo código ligado fica dentro do arredondamento do relatório, exceto quatro divergências persistentes (HSLG, Autonomy, Concórdia e RBR Log, com o relatório entre 1,3× e 2× o informe) e um par repartido de outro jeito entre dois códigos (EZ Tower, mar). Em set, 60 posições têm a mesma razão relatório ÷ informe (mediana 1,00178): uma diferença de data de cálculo, não de posição. Também em set, a família JFL e o HGBS Araraquara (R$ 483,6 mi) estão no relatório e não no informe.
- [x] **Motor de conciliação por código, com tranches** (`carteira.fii`, 06/12/2026). Um código com várias linhas no relatório (CashMe 180: sênior CDI e outra tranche em IPCA) tem os lotes do informe repartidos entre as linhas. Cada lote vai para uma linha só, e fica a repartição que fecha mais linhas e, empatando, a de menor diferença. Acima de 4.096 combinações, o grupo é comparado pela soma, com motivo, sem exceção. Classes:
  - igual (arredondamento do relatório, sem parâmetro);
  - deslocamento comum, medido no próprio documento;
  - repartição entre códigos do mesmo devedor;
  - diverge;
  - sem lote no informe;
  - para os lotes sem linha: compromissada ou código fora do relatório.

  Testes: 27 exemplos com os números reais, 3 propriedades (jqwik) e o pacote no PITest do CI.
- [x] **Metodologia de extração** (06/12/2026): leitura do informe (código pelo emissor, lotes sem somar, compromissada, versões) e do relatório (perfil `PorColunas` da Kinea para CRI, conferido em set/2026 e aplicado a mar e jun sem ajuste: as três passam na soma contra o Total), verificações bloqueantes e informativas, e as mudanças que o extrator precisa.
- [ ] **Extrator:** `Linha` com código; coluna de ordem sem título; verificações `ordem-continua` e `codigo-nas-linhas-de-titulo`; perfil `kinea-cri` em `PerfilTabela`; arquivos de referência dos três trimestres do KNCR11 (um teste falha se uma linha sumir).
- [ ] **Informe trimestral com código:** estender a leitura de `InformeFiiCvm` aos fundos da Fase 8, com o código e a origem de cada lote; verificações `codigos-lidos` e `cri-contra-informe-mensal` (no KNCR11 a diferença é estável, −100 R$ mi, e fica registrada como informativa).
- [ ] **Persistência e API por fundo:** hoje as rotas são `/api/fundos/rura11/...`. Migração com o fundo como chave nas tabelas novas; `GET /api/fundos/{ticker}/conciliacao-por-codigo[/{AAAA-MM}]` com grupos, tranches, classes, lotes sem linha e o deslocamento medido, cada número com a origem. Versões como na Fase 4: o mesmo conteúdo não grava; regra ou documento novo vira versão nova.
- [ ] **Site com vários fundos:** página de entrada com a lista; rotas `/fundos/{ticker}/...`, com o RURA11 como um fundo entre outros (as rotas atuais redirecionam); por fundo, a carteira com devedor, a classe de cada diferença em redação neutra ("o relatório informa X; o informe da CVM informa Y") e a explicação do deslocamento quando houver.
- [ ] **Ordem dos fundos atualizada em 28/12:** apenas destinados a investidores em geral; KNCR11, MXRF11 e KNSC11 primeiro, PCIP11 em seguida (consolidação de carteiras). KNIP11 e KNHY11 fora desta leva. Ver [catálogo e sprint de novembro](expansao-fiis-papel-2026-12-28.md). O layout é conferido fundo a fundo, não presumido.
- [ ] **Divergências persistentes:** procurar uma terceira fonte para as quatro do KNCR11 (a DF anual do fundo lista os CRIs, como a do RURA11 serviu de gabarito); registrar o que ela disser, inclusive se não decidir.
- [ ] **Parâmetros do deslocamento fora da amostra:** faixa de 0,15%, limite de 1%, mínimo de 10 posições e fração mínima de 25%, calibrados só em set/2026 do KNCR11. Aplicar sem reajuste a outro fundo da Kinea e aos outros trimestres, e registrar o resultado em [fiis-de-papel.md](fiis-de-papel.md).
- **Pronto quando:**
  - os fundos piloto passam na autoverificação em todos os trimestres de 2026 com informe;
  - em cada trimestre, ≥ 94% do valor CRI/CRA do informe está ligado pelo código (patamar do KNCR11: 94,6 a 96,6%);
  - toda tranche fora de "igual" aparece com a classe e os dois valores;
  - os parâmetros do deslocamento foram avaliados fora da amostra;
  - o site mostra os fundos piloto e o RURA11 com a mesma proveniência (documento, página e linha; arquivo e linha do CSV).
- **Riscos próprios:**
  - fundos da mesma gestora com layouts diferentes;
  - o arquivo anual da CVM só guarda a última versão do informe;
  - o Fundos.NET pode mudar sem aviso;
  - mais fundos na mesma t3.small (hoje ~640 MB usados de 1,9 GB). Medir a memória depois da 1ª leva antes de pensar em outra instância.

### Fase 9: Minha lista e companhias abertas (nova, 06/12/2026)
**Responsáveis:** Eng. de Dados + Backend + Frontend + Analista de Crédito + QA

O site cobre fundos e ações. Quem usa marca os seus itens, e a página "Minha lista" mostra o painel de cada um. A cobertura é pública e ampla; a lista é privada.

- [x] **Minha lista, só no navegador.** Marcar e desmarcar qualquer fundo ou companhia coberta; `localStorage`, como a quantidade de cotas da Fase 6 (sem `name`, sem envio, botão "Apagar tudo"); exportar e importar um arquivo local é opcional. Página "Minha lista" com o painel de cada item e a data de cada dado. Testes: a lista não aparece em requisição nenhuma nem na URL (interceptação de `fetch` no teste); apagar limpa tudo. **Feito (06/12/2026), para fundos:** botão "na minha lista" (`aria-pressed`) na ficha do RURA11 e no comparador (RURA11, KNCA11, XPAG11); página `/minha-lista` (na navegação) com o painel resumido de cada item (PL, cota, PL da CDA e % do PL rastreável, cada um com competência e documento, e o link para a página do item), estado vazio, "Tirar da lista", "Apagar tudo" com confirmação e exportar/importar JSON local. O servidor monta o painel de todos os itens cobertos e o navegador filtra: nenhuma consulta depende da lista. Modelo `{ tipo: 'fundo' | 'companhia', cnpj, rotulo }` com validação do CNPJ (numérico e alfanumérico); companhia já é aceita e aparece com aviso até a API dela existir. Testes: `frontend/minha-lista.test.mjs` (`fetch`, `XMLHttpRequest`, `sendBeacon`, cookie, histórico e `console` interceptados; `localStorage` corrompido e item inválido descartados) e, no navegador, `frontend/scripts/privacidade-lista.mjs` no job de acessibilidade do CI, que também passa o axe em `/minha-lista` vazia e com itens fictícios. **Companhias (06/12/2026):** botão na página de cada companhia (`/companhias/{cnpj}`) e painel resumido em `/minha-lista` sem o aviso, montado para as 307 no servidor e filtrado no navegador; `privacidade-lista.mjs` também marca uma companhia (a primeira com DFP na ordem da página) e confere que o CNPJ dela não sai em requisição depois de marcar.
- [ ] **Universo de companhias, por critério público.** Cadastro da CVM (`CIA_ABERTA/CAD`, ODbL): registro ativo, categoria A e negociação em bolsa. Em 06/12/2026 são **307 companhias** (305 com DFP de 2025). O cadastro repete o CNPJ em várias linhas, uma por tipo de mercado (93 repetições entre as ativas): o universo é contado por CNPJ.
- [ ] **Camada larga, para todas as 307.** DFP e ITR da CVM em lote (`CIA_ABERTA/DOC/DFP` e `ITR`, ODbL): ativo, caixa, dívida bruta, patrimônio líquido, receita e resultado, cada número com arquivo, linha, versão e data de entrega; a dívida líquida aparece como cálculo, rotulada. As contas vêm do plano padrão da CVM e são conferidas contra a DF em PDF numa amostra antes de valer para todas. Bancos e seguradoras têm plano próprio e ficam com "não se aplica" onde a conta não existe. Fatos relevantes e comunicados pelo `CIA_ABERTA/DOC/IPE` (disponível em 06/12/2026): data, assunto e o link do documento, sem resumo automático. **Entregue no backend (06/12/2026), aguardando aceite:** DFP de 2023 a 2025 (main), ITR de 2023 a 2026 com os três meses e o acumulado do exercício separados, e fatos relevantes e comunicados do IPE de 2024 a 2026, só das companhias do universo; API em `/api/companhias/{cnpj}`, `/trimestres` e `/fatos-relevantes`. Amostra do ITR (as cinco do critério da DFP) conferida contra o PDF do documento, contra a DFP e contra o ITR do ano anterior; uma divergência de R$ 1 mil registrada. Detalhes em [companhias.md](companhias.md). Falta: mostrar trimestres e fatos relevantes nas telas.
  - **Telas (06/12/2026):** `/companhias` com o critério do universo escrito na página, busca por nome ou CNPJ e filtro por setor declarado, e os números da DFP mais recente de cada companhia; `/companhias/{cnpj}` com arquivo, linha, versão e data de entrega ao lado de cada número, dívida bruta e líquida rotuladas como cálculo e "não se aplica" em bancos e seguradoras. Amostras do CI geradas pela API sobre o recorte de teste e conferidas por `CompanhiasApiIT`; as rotas novas entram no axe. Detalhes em [companhias.md](companhias.md#telas). Ainda não mostram ITR nem fatos relevantes.
- [ ] **Camada funda, por tipo de empresa, não por nome.** O tipo vem do setor declarado no cadastro da CVM. Cada tipo estreia pela maior empresa do tipo pelo ativo total da DFP mais recente, calculada pelo importador, e depois se estende às outras do mesmo tipo.
  - *Holdings* (setor "Emp. Adm. Part. – …", 65 no universo; a CVM inclui aqui empresas operacionais com controladas): participações e equivalência patrimonial por investida, pela nota explicativa da DF e pelo Formulário de Referência (`FCA`/`FRE`), com a página. Mesma regra da Fase 5: direta e indireta separadas, sem dupla contagem, soma conferida contra o patrimônio.
  - *Empresas reguladas* (energia elétrica, saneamento): o que a empresa declara × a fonte do regulador. Fonte e licença do regulador são verificadas antes, como foi feito com a B3.
  - *Endividamento:* cronograma de vencimento da dívida pela nota explicativa da DF, extraído com perfil e autoverificação como o relatório gerencial (soma das parcelas = dívida declarada).
- [ ] **Painel de risco por item, sem nota própria.**
  - *Fundo:* concentração por devedor, divergências entre fontes, parcela não detalhada e provisões como a gestora as declarou.
  - *Companhia:* dívida que vence em 12 e 24 meses ao lado do caixa, dívida em moeda estrangeira quando declarada, e os fatos relevantes recentes.

  Ponto de partida: o branch `feat/painel-risco-rura11` (rota `/risco`), revisado e juntado ao main.
  Revisão de 06/12/2026 (branch `feat/painel-risco`): transcrições conferidas contra as cartas e a Pink Sheet, figura de concentração por cenário e `/risco` no axe. O que foi conferido e a ordem da próxima entrega estão em [painel-credito.md](painel-credito.md).
  Conferência de 06/12/2026 (branch `fix/amostras-ci`): as amostras do CI passaram a ser as respostas completas da API, gravadas pelos testes de integração com os documentos oficiais; `/risco`, `/lookthrough` e `/divergencias` renderizam com elas, e o axe falha se uma página cair no aviso de consulta indisponível. Falta abrir `/risco` contra a base restaurada com o bloqueio de sigilo ([painel-credito.md](painel-credito.md#conferência-com-o-formato-da-api-06122026)).
- [ ] **Gráficos revisados** pelo método do design system ([design/graficos.md](design/graficos.md)):
  - paleta validada por script (série 2 de verdade no lugar do grafite, cinza só como neutro);
  - valor no hover e no foco de teclado em todos os gráficos, sem tirar a tabela equivalente.
- **Pronto quando:**
  - a lista pessoal funciona sem que nada dela saia do navegador (teste);
  - as 307 companhias têm a camada larga com proveniência, conferida na amostra;
  - ao menos um tipo tem a camada funda completa, com autoverificação;
  - o painel de risco existe para fundo e para companhia;
  - a paleta passa no validador.
- **Riscos próprios:**
  - a profundidade por tipo pode sugerir interesse, mitigada pela regra 9 e pelo critério escrito;
  - preço continua fora (licença da B3): sem cotação, sem rendimento sobre preço;
  - a DF em PDF muda de layout entre empresas, o que pede um perfil por empresa, e o trabalho cresce com o universo.

---

## 5. Fontes de dados

| Fonte | O que traz | Formato | Periodicidade | Situação |
|---|---|---|---|---|
| CVM, `FIAGRO/DOC/INF_MENSAL` | PL, cota patrimonial, cotistas, totais por tipo de ativo | ZIP/CSV `;` latin-1 | Mensal, desde 05/2025 (o RURA11, desde 06/2025) | Em uso (Fase 1) |
| CVM, `FII/DOC/INF_TRIMESTRAL` e `INF_MENSAL` | Carteira ativo a ativo e informe do período FII | ZIP/CSV | Para o RURA11: mensal de 02/2022 a 05/2025; trimestral até 31/03/2025 | Em uso (Fase 1, série longa) |
| Fundos.NET, CDA | Posição por ativo: securitizadora, taxa, vencimento, valor; cotas por CNPJ | XML `urn:cda` | Trimestral, até 45 dias | Fase 2 |
| Fundos.NET, Relatório Gerencial | Devedor, setor, região, garantia, taxa, R$, %PL; texto sobre provisões | PDF | Mensal | Fase 2 |
| Fundos.NET, Demonstrações Financeiras | Lista anual auditada de ativos | PDF | Anual (jun) | Fase 3 (gabarito) |
| B3, COTAHIST | Preço de fechamento | TXT | Diária | **Não usar**: licença não permite publicação (ver `docs/decisoes.md`) |

**Não usar:** API paga da ANBIMA; dados em tempo real; robô em site sem condições de uso registradas.

## 6. Stack e escolhas que mostram qualidade

Java 21 (records, *sealed interfaces* para estados como publicado, confidencial ou não disponível) · Spring Boot · PostgreSQL 16 + Flyway · Apache PDFBox · JUnit 5, Mockito, Testcontainers, jqwik, PITest, ArchUnit · Next.js/React · GitHub Actions · Docker · AWS.

Cada escolha precisa de um porquê registrado em `docs/decisoes.md`. Ferramenta que não foi usada não entra no README.

## 7. Regras do produto (o P.O. cobra)

1. **Fonte, competência e coleta em todo número.** Proveniência até a página e o trecho.
2. **Nunca apresentar palpite como fato:** rentabilidade passada não é promessa; par conciliado mostra a confiança.
3. **Cota patrimonial ≠ preço de mercado.** RURA11 é Fiagro negociado em bolsa, não ETF.
4. **Carteira com atraso:** a CDA é trimestral; a tela mostra a competência e nunca a apresenta como a de hoje.
5. **Reapresentação versionada, nunca append cego** (já implementado na Fase 1).
6. **Divergência é dado.** O que as fontes discordam é mostrado com redação neutra, nunca escondido nem "corrigido" escolhendo um lado.
7. **Securitizadora não é devedora.** Ligar devedor a instrumento só com evidência.
8. **Neutralidade:** nenhuma nota de risco própria. Inadimplência e provisão aparecem como a gestora as declarou, com a fonte.
9. **A carteira de quem usa não sai do navegador.** A lista pessoal fica no `localStorage`: sem envio, sem URL, sem log, sem análise de uso. O que o site cobre e a ordem em que cada item ganha profundidade seguem critério escrito aqui; nenhuma prioridade é justificada pela carteira de alguém.

## 8. Riscos que o P.O. monitora

| Risco | Mitigação |
|---|---|
| Fundos.NET muda a interface ou restringe acesso | Arquivo cru guardado; coletor isolado atrás de uma interface; falha alta, nunca dado vazio |
| Layout do PDF muda | Autoverificação barra a importação; perfil de layout versionado; teste com PDF real por trimestre |
| Tolerâncias ajustadas a um só mês | Protocolo fora da amostra (regra 6 da empresa) |
| Par falso parecendo certo | Auditoria contra a DF; confiança por par; etapa e evidência visíveis |
| Divergência lida como acusação | Redação neutra; os dois lados; fonte de cada lado |
| Dupla contagem no *look-through* | Exposição direta e indireta separadas; teste de propriedade que soma ao PL |
| Licença de dados da B3 | Verificar antes de publicar preço |
| Dispersão de escopo | P.O. corta o que não cabe na fase atual |
| Carteira de alguém deduzida pelo que o site cobre ou pela ordem do que ganhou profundidade | Universo amplo por critério público; profundidade por tipo, estreando pela maior empresa do tipo; lista pessoal só no navegador (regra 9) |
| Plano de contas diferente por setor (bancos, seguradoras) | A camada larga marca "não se aplica" em vez de calcular índice com conta errada |

## 9. Backlog futuro

- **Detector "relatório × CDA" para os 37 Fiagros abertos:** quanto de cada carteira é rastreável e onde as fontes divergem. É o achado com mais potencial de virar texto público.
- Alerta quando um devedor, uma securitizadora ou um fundo investido publica fato relevante (ligação com o `radar-cvm`). **Piloto por código em 07/12/2026** ([alertas.md](alertas.md)): lista versionada (CRA022007KK), verificação no Fundos.NET com deduplicação por documento + código, `GET /api/alertas` e seção na ficha `/credito/[codigo]`. Falta: agendar na instância, avisar alguém (e-mail/SNS) e vigiar pelo devedor, não só pelo código.
- Perfis de layout para outras gestoras (para os FIIs de papel, entrou na Fase 8).
- Fundos de crédito comuns (Informe Diário + CDA da CVM), com a mesma página.
- Indicador de concentração e de provisão ao longo do tempo, sem nota própria.
- [x] **Tipo de título na carteira (CRA, CPR e outros), visível e buscável.** Feito em 06/12/2026: a Tabela C do padrão XML da CDA 3.0 da CVM ([fontes.md](fontes.md)) traduz `COD_TP_ATIV` em `carteira.cda.TipoDeAtivo`; a API da carteira devolve `tipoAtivo: {codigo, nome}` em cada posição (nulo sem código; nome nulo fora da tabela); a página mostra o tipo e a busca por "CRA" encontra os CRAs. Sobrou: conferir os códigos de aplicação (`COD_TP_APLIC`) observados contra o mesmo padrão.

## 10. Próxima ação

Atualizado em 06/12/2026 (v4). As Fases 0 a 6 estão entregues e o site está no ar. A Fase 7 depende do Vitor. Em 28/12, a prioridade da semana passou para a Fase 8: catálogo de fundos para o público geral, investigação, motor e metodologia existentes. A Fase 9 fica preservada.

1. **Fase 9, gráficos:** paleta validada e hover/foco em todos os gráficos.
2. **Fase 9, painel de risco:** o painel do fundo está no main (`/risco`, revisado contra as cartas de set e out/2026); formato da API conferido em 06/12/2026 (`fix/amostras-ci`); falta validar contra a base restaurada com o bloqueio de sigilo e fazer o painel de companhia. Para a agenda de 90 dias, usar o [caso Nativa](painel-credito.md#caso-de-aceite-da-agenda-nativa-cra022008c4) como teste: renegociação condicional não confirma data de pagamento.
3. **Fase 9, Minha lista:** feita para fundos e companhias (`/minha-lista`).
4. **Fase 9, universo e camada larga** das 307 companhias, conferida numa amostra; telas da lista (`/companhias`) e da companhia (`/companhias/{cnpj}`) no main. Falta ITR e fatos relevantes.
5. **Vitor:** aprovar (ou ajustar) o rascunho do post no LinkedIn; só depois ele sai.
6. **Vitor:** ensaiar a demo de 5 minutos do `README.md` contra o site publicado.
7. **Vitor:** teste com leitor de tela (NVDA ou Orca) e, depois, a inscrição na Awwwards (US$ 65, alvo Honorable Mention), com o kit de [design/inscricao.md](design/inscricao.md).
8. **Vitor (P.O.):** escolher a fonte para os devedores dentro dos Fiagros investidos, ou deixar a indireta parada no emissor ([lookthrough.md](lookthrough.md#pendências)).
9. **Pendência técnica resolvida (06/12/2026):** a propriedade `historicoSemRelacaoComACarteiraNaoMudaNada` às vezes sorteava um caso acima do teto de 65.536 combinações de cotas, e o motor lançava exceção. O teste passou a descartar essas carteiras no gerador (`dentroDoTetoDeCombinacoes`, pelo pior caso); o motor continua recusando acima do teto, como em [conciliacao.md](conciliacao.md).
