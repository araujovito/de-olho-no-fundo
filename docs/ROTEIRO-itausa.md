# Roteiro: Itaúsa e investidas, análise ampla

Versão 1, 10/12/2026. Este roteiro amplia a branch `pesquisa/itausa-e-investidas`, que monta um recorte estático em
`frontend/app/itausa/`. A proposta é aplicar à Itaúsa o mesmo método usado no RURA11 ([ROTEIRO.md](ROTEIRO.md)):

- documentos oficiais guardados;
- extração com autoverificação;
- conciliação entre fontes, em que a divergência é mostrada como dado;
- *look-through* sem dupla contagem;
- proveniência até a conta, a linha ou a página.

## 0. Decisão de cobertura (10/12/2026)

A Itaúsa entra no site **pelo nome**, por escolha editorial do projeto. É uma exceção registrada à regra da Fase 9, que
escolhe a camada funda por tipo de empresa. Nos dados da DFP 2025, a Itaúsa é a 3ª holding do universo em ativo total
consolidado, atrás de Axia e Suzano Holding. Não é a maior.

Esta exceção vale só para a Itaúsa. A regra 9 do produto continua igual: nenhuma lista pessoal sai do navegador, e
nenhum texto público trata de quem usa o site.

**Entidades da camada funda Itaúsa:** a holding e cada sociedade em que ela declara participação no FRE mais recente
(versão 2, doc. 159348, entregue em 03/07/2026):

| Sociedade | CNPJ | % declarado no FRE | Registro na CVM | Dados abertos da CVM |
|---|---|---:|---|---|
| Itaú Unibanco Holding | 60.872.504/0001-23 | 37,52 | Cat. A, bolsa | DFP, ITR, FRE, IPE |
| IUPAR (Itaú Unibanco Participações) | 04.676.564/0001-08 | 66,53 | a conferir | veículo de controle do banco |
| Aegea Saneamento e Participações | 08.827.501/0001-58 | 13,27 | Cat. A, balcão | DFP, ITR, IPE (fora do universo de bolsa) |
| Motiva Infraestrutura de Mobilidade | 02.846.056/0001-97 | 10,38 | Cat. A, bolsa | DFP, ITR, FRE, IPE |
| Alpargatas | 61.079.117/0001-05 | 30,16 | Cat. A, bolsa | DFP, ITR, FRE, IPE |
| Dexco | 97.837.181/0001-47 | 37,75 | Cat. A, bolsa | DFP, ITR, FRE, IPE |
| Nova Transportadora do Sudeste (NTS) | 04.992.714/0001-84 | 8,50 | Cat. B, balcão | DFP, ITR (individual), IPE |
| Copa Energia | 03.237.583/0001-67 | 48,93 | sem registro | só balanço publicado pela empresa (PDF) |
| Águas do Rio Investimentos | 50.875.903/0001-94 | 2,56 | a conferir | participação indireta ligada à Aegea |
| Itautec | 54.526.082/0001-31 | 100,00 | a conferir | controlada; provento extraordinário em 2026 |
| ITH Zux Cayman | sem CNPJ | 100,00 | sem registro | controlada no exterior |

O número é o do FRE. O relatório do 3T26 dá 14,0% na Aegea depois do aporte de agosto. Os dois estão certos em
datas diferentes, e a tela mostra os dois (ver I3).

## 1. Fontes

| Fonte | O que traz | Formato | Licença | Uso |
|---|---|---|---|---|
| CVM `CIA_ABERTA/DOC/DFP` e `ITR` | Todas as contas (BPA, BPP, DRE, DRA, DFC, DMPL, DVA), individual e consolidado, versões | CSV `;` latin-1 | ODbL | Séries, equivalência (3.04.06), proventos recebidos (6.02.07) e pagos (6.03.03) |
| CVM `CIA_ABERTA/DOC/FRE` | Participações em sociedades, posição acionária, capital social, partes relacionadas, remuneração, administradores, auditor, valores mobiliários | CSV | ODbL | Cadeia societária, controle, governança |
| CVM `CIA_ABERTA/DOC/FCA` | Cadastro: valores mobiliários, auditor, escriturador, RI | CSV | ODbL | Classes de ação (ITSA3/ITSA4), auditor |
| CVM `CIA_ABERTA/DOC/IPE` | Fatos relevantes, comunicados, avisos aos acionistas, atas | CSV + link | ODbL | Agenda, eventos, proventos anunciados |
| CVM `CIA_ABERTA/DOC/VLMO` | Valores mobiliários negociados e detidos por controladores, administradores e conselhos | CSV | ODbL | Movimento do grupo de controle e da administração, agregado |
| CVM `eventos-recompra_acoes` | Programas de recompra aprovados | CSV | ODbL | Recompras da holding e das investidas |
| CVM `CIA_ABERTA/DOC/CGVN` | Informe do Código de Governança (pratica, não pratica, explica) | CSV | ODbL | Governança comparável |
| RAD/ENET (PDF do ITR e da DFP) | Notas explicativas: investimentos por investida, equivalência, dividendos, debêntures | PDF | documento público regulatório | Equivalência por investida, cronograma de dívida, com página |
| RI da Itaúsa | Relatório da Administração, valor do portfólio e desconto, ponte recorrente × contábil | PDF / página | sem licença aberta declarada | Citar com link e página; números isolados, sem redistribuir o documento |
| RI das investidas, Copa Energia | Release, análise gerencial, balanço anual publicado | PDF | idem | Métricas gerenciais, sempre rotuladas como gerenciais |
| BCB IF.data / dados abertos | Indicadores de bancos (capital, carteira, inadimplência) | CSV/API | conferir antes de usar | Contexto do Itaú Unibanco (fase I8) |
| ANP, ANTT, SINISA | Contexto setorial de GLP, rodovias e saneamento | CSV | conferir antes de usar | Contexto, nunca no lugar do dado da empresa (fase I8) |
| B3 COTAHIST | Preço | TXT | **não usar** (decisões.md) | O valor de mercado vem só do que a Itaúsa publica, com data |

**Dados pessoais:** o FRE e o VLMO identificam pessoas físicas do grupo de controle e da administração, com CPF. O site
**nunca grava nem mostra CPF**. Pessoas físicas aparecem **agregadas** (por exemplo, "pessoas físicas do grupo de
controle: N, X% do capital"). Pessoas jurídicas aparecem pelo nome. Mostrar nomes de administradores fica para uma
decisão do dono, registrada em `decisoes.md` antes de entrar.

## 2. Fases e critérios de aceite

### I1. Cadeia societária pelo FRE (*look-through* da holding)
- Importar `participacao_sociedade`, `posicao_acionaria`, `capital_social`, `capital_social_classe_acao` e
  `distribuicao_capital` do FRE de 2023 a 2026, para as companhias do universo e da camada funda.
- Guardar cada versão (`ID_Documento`, `Versao`, data de entrega), sem sobrescrever.
- Montar a cadeia direta e indireta: Itaúsa → IUPAR → Itaú Unibanco, Itaúsa → Aegea → Águas do Rio. A participação
  direta e a indireta ficam separadas. A participação econômica efetiva é o produto dos percentuais, marcado como
  **cálculo**. Ciclos e auto-participação são recusados.
- **Aceite:**
  - as 11 sociedades da tabela acima, com versão e data;
  - um teste de propriedade: a participação efetiva nunca passa de 100% e nunca é negativa;
  - o histórico de versões mostra a Aegea mudando entre os FRE;
  - nenhum CPF no banco nem na API (teste que varre a resposta).

### I2. Séries contábeis completas da camada funda
- Hoje a camada larga guarda 7 números por companhia. Para a camada funda, guardar **todas as contas** da DFP e do ITR,
  individual e consolidado, de 2021 a 2026, com arquivo, linha, versão e SHA-256.
- Guardar as duas leituras:
  - **como divulgado na época**: a versão vigente na data de corte;
  - **última versão**: a reapresentação.
- Uma consulta com data de corte não enxerga documento entregue depois dela.
- Aegea (balcão) e NTS (categoria B) entram pela camada funda, fora do critério de bolsa do universo.
- Copa Energia não tem registro na CVM e fica como **lacuna declarada**. O balanço anual que ela publica entra como
  fonte de empresa, com página, em fase própria (I8).
- **Aceite:**
  - DRE 3T26 da Itaúsa: equivalência de R$ 4.910 mi no trimestre (conta 3.04.06, individual);
  - a reapresentação da Aegea de 2025 aparece como duas versões, não como uma sobrescrita;
  - teste de data de corte.

### I3. Motor da holding: conciliação de participação, equivalência e proventos (o centro técnico)
Cada conciliação tem etapa, evidência e tolerância declarada. A diferença é mostrada, não corrigida.
1. **Participação:** FRE × nota explicativa (PDF do ITR) × relatório do RI, cada um com a sua data. Aegea: 13,27% no
   FRE de julho e 14,0% no relatório do 3T26, depois do aporte de R$ 732 mi em agosto.
2. **Equivalência por investida:**
   - extração da tabela de investimentos da nota explicativa do ITR da Itaúsa (PDF, por posição das palavras, como no
     relatório gerencial do RURA11);
   - **autoverificação**: a soma por investida é igual à conta 3.04.06 do CSV, ou a importação é barrada;
   - comparação com o lucro de cada investida (CSV) multiplicado pelo percentual. A diferença é explicada pelas causas
     que o documento declarar (mais-valia, ajustes, IUPAR, valor justo da NTS), sem inventar causa.
3. **Proventos:**
   - recebidos na DFC individual (6.02.07) × relatório do RI. Nos 9M26: R$ 5.503 mi na CVM e R$ 5.564 mi no RI, uma
     divergência a explicar ou a registrar;
   - pagos (6.03.03) × RI: R$ 3.330 mi nas duas fontes;
   - caixa e competência nunca se somam.
- **Aceite:** as três conciliações para o 3T26, cada uma com o estado *conciliado*, *divergente com causa declarada* ou
  *divergente sem causa*, e um teste com PDF real.

### I4. Soma das partes, desconto e sensibilidade
- Reproduzir o valor líquido do portfólio só com o que a Itaúsa publica: listadas pelo valor de mercado na data do
  quadro, Aegea pela estimativa, Copa pelo valor contábil, NTS pelo valor justo, mais os demais ativos e passivos.
- Calcular `desconto = 1 − valor de mercado da Itaúsa / valor líquido` só com entradas **da mesma data**. A API recusa
  datas diferentes.
- Sensibilidade por investida, marcada como cálculo e nunca como projeção.
- **Aceite:** R$ 174.734 mi e 20,15% em 30/10/2026, e um teste que recusa datas diferentes.

### I5. Governança e controle
- **FRE:**
  - controle: IUPAR, acordo de acionistas, pessoas físicas agregadas;
  - transações com partes relacionadas (30 linhas no FRE 2026);
  - remuneração total por órgão;
  - auditor.
- **CGVN:** práticas adotadas, parciais e não adotadas, com a explicação da empresa.
- **VLMO:** saldo e movimento mensal de ações detidas por controladores, conselho e diretoria, agregado por tipo de
  cargo e classe de ação.
- **Recompra:** programas aprovados (quantidade, prazo, finalidade).
- **Aceite:** ITSA3 e ITSA4 separadas; VLMO sem CPF nem nome de pessoa física; o CGVN mostra o texto da explicação com
  o documento de origem.

### I6. Dívida da holding e das investidas
- Debêntures da Itaúsa: emissões, saldo e cronograma pela nota explicativa, com autoverificação (soma das parcelas =
  saldo do balanço individual).
- *Covenants* declarados pelas investidas (dívida líquida/EBITDA da Aegea e da Motiva), como a empresa os declara.
- Dívida da holding nunca é somada à dívida das investidas.

### I7. Eventos, agenda e alertas
- IPE da Itaúsa e das investidas com registro: fatos relevantes, avisos aos acionistas (proventos anunciados), atas e
  comunicados, com data e link.
- Reaproveitar o sistema de alertas (`alerta/`), vigiando **por CNPJ do emissor**, e não só por código de título.
- Para proventos, separar data de aprovação, data-com, data ex, data de pagamento, valor bruto e JCP líquido. Só o que
  o documento traz: o texto do aviso não é resumido por modelo.

### I8. Contexto setorial e Copa Energia
- Itaú Unibanco: IF.data (capital, carteira, inadimplência), depois de conferir a licença.
- Copa Energia: balanço anual publicado (PDF), extraído com perfil e autoverificação (ativo = passivo + PL).
- ANP (GLP), ANTT (rodovias), SINISA (saneamento): contexto rotulado, nunca no lugar do dado da empresa.

### I9. Páginas
- Hoje `/itausa` e `/itausa/[empresa]` são estáticas, com o visual atual. Elas passam a consumir a API, mantendo os
  números do RI rotulados como "gerencial, RI" e com link.
- Telas novas:
  - cadeia societária (diagrama acessível com tabela equivalente);
  - conciliações da holding (etapa, evidência, estado);
  - proventos (caixa × competência);
  - governança;
  - eventos;
  - soma das partes com data única.
- Visual Z (`?direcao=z`) e visual atual, sem quebrar a prévia.
- Acessibilidade: axe a 1366 px e 375 px, `leitura.mjs`, `teclado.mjs`. As rotas novas entram nos scripts do CI e o
  `verificar-itausa.mjs` passa a rodar no CI.

### I10. QA e auditoria
- Amostra conferida contra o PDF: 10 números por fase, com página.
- Revisão independente do código e dos dados.
- Nenhum número sem fonte na tela (teste que percorre o HTML).

## 3. Contratos de API (versão 1)

Todos os números seguem o padrão da camada larga: `{ valor, unidade, origem: { arquivo, linha, versao, documento,
entregaEm, sha256, url }, estado }`. `estado` pode ser `informado`, `calculado`, `nao-se-aplica` ou `nao-localizado`.
Ausente nunca vira zero.

| Rota | Fase | Conteúdo |
|---|---|---|
| `GET /api/companhias/{cnpj}/participacoes` | I1 | Participações declaradas (última versão e histórico por versão) |
| `GET /api/companhias/{cnpj}/cadeia` | I1 | Árvore direta e indireta com participação efetiva calculada |
| `GET /api/companhias/{cnpj}/controle` | I1/I5 | Posição acionária: PJ pelo nome, PF agregada, por classe |
| `GET /api/companhias/{cnpj}/demonstracoes?demonstracao=DRE&escopo=ind&periodo=2026-09-30&corte=AAAA-MM-DD` | I2 | Todas as contas, com versão |
| `GET /api/holdings/{cnpj}/conciliacoes?periodo=` | I3 | Participação, equivalência e proventos, com etapa e estado |
| `GET /api/holdings/{cnpj}/soma-das-partes?data=` | I4 | Entradas da mesma data, valor líquido e desconto |
| `GET /api/companhias/{cnpj}/governanca` | I5 | Partes relacionadas, remuneração, CGVN, VLMO agregado, recompras |

Migrações reservadas: **V21** FRE (I1), **V22** demonstrações completas (I2), **V23** motor da holding (I3/I4),
**V24** governança (I5). V25 em diante ficam livres para I6–I8.

## 4. Regras específicas

1. Holding não é a soma das investidas. Resultado da investida, equivalência, provento e valor justo são medidas
   diferentes e nunca se somam.
2. Participação tem data. Sem data, o número não é mostrado.
3. Métrica gerencial (recorrente, EBITDA ajustado) sempre tem o rótulo "gerencial" e o nome de quem a divulgou.
4. Sem preço da B3. O valor de mercado vem só do quadro publicado pela Itaúsa, com a data.
5. Sem CPF, sem pessoa física nominal no VLMO, sem recomendação nem preço-alvo.
6. A Copa Energia sem dado na CVM aparece como lacuna, nunca com número estimado pelo site.

## 5. Riscos

| Risco | Mitigação |
|---|---|
| Layout da nota explicativa muda entre trimestres | Autoverificação contra a conta 3.04.06 barra a importação |
| Volume das demonstrações completas na t3.small | Só a camada funda (11 CNPJs) guarda todas as contas; índice por CNPJ e período |
| Dados pessoais no FRE e no VLMO | Descartados na leitura; teste que procura padrão de CPF na resposta |
| Números do RI sem licença aberta | Citação pontual com link e página, sem redistribuir documento |
| Escopo cresce sem fim (8 empresas × todos os temas) | Rodada 1 fechada (seção 6); o resto fica listado aqui |

## 6. Rodada 1 (execução com agentes)

Fases I1, I2, I3, I4, I5 e I9 nesta rodada, nesta branch (`itausa/analise-ampla`), sem merge no `main`. I6, I7 e I8
ficam para a rodada 2, salvo o que cair naturalmente nas anteriores. O que ficar de fora é registrado na seção 7 ao
fim da rodada.

## 7. Estado

Preenchido ao fim de cada rodada.

**Rodada 1, junção de 10/12/2026** (I1–I5 e I9 implementadas em `itausa/analise-ampla`):

| Fase | Documentação | Importador | Migração | Rotas |
|---|---|---|---|---|
| I1 | [itausa-fre.md](itausa-fre.md) | `scripts/importar-itausa-fre.sh` | V21 | `participacoes`, `cadeia`, `controle` |
| I2 | [itausa-demonstracoes.md](itausa-demonstracoes.md) | `scripts/importar-itausa-demonstracoes.sh` | V22 | `demonstracoes` |
| I3/I4 | [itausa-motor.md](itausa-motor.md) | `scripts/importar-holding.sh` | V23 | `holdings/{cnpj}/conciliacoes`, `soma-das-partes` |
| I5 | [itausa-governanca.md](itausa-governanca.md) | `scripts/importar-itausa-governanca.sh` | V24 | `governanca` |

As amostras reais de cada rota estão em `frontend/scripts/amostras/itausa-*.json` e são servidas por
`frontend/scripts/api-amostras.mjs` só na combinação de parâmetros em que foram gravadas.

Divergências entre o roteiro e os documentos, registradas pelas fases:

- Das 11 sociedades, só 7 têm registro ativo e demonstrações na CVM (Itaúsa, Itaú Unibanco, Aegea, Motiva,
  Alpargatas, Dexco, NTS). IUPAR, Águas do Rio e Copa Energia não aparecem no cadastro nem nos índices da DFP e do
  ITR de 2021 a 2026; a Itautec teve o registro cancelado em 15/08/2019; a ITH Zux Cayman vem no FRE com o CNPJ
  00000000000000. As cinco ficam como lacuna com motivo.
- Aegea e NTS entregam o FRE de 2023 a 2026, ao contrário do que a tabela da seção 1 sugere.
- As tabelas 12.2 e 12.3 da nota do ITR 3T26 da Itaúsa são desenhos vetoriais, sem camada de texto: entram por
  transcrição versionada com autoverificação contra a conta 3.04.06, e não por posição das palavras.
- Os CSVs da CVM só trazem as contas da última versão de cada documento. As versões anteriores ficam com data,
  documento e link, sem contas.

Pendências conhecidas: os testes com os arquivos oficiais completos (`*DocumentosOficiaisIT`,
`HoldingsDocumentosCompletosTest`) só rodam com `CVM_CIA_DADOS` ou `HOLDING_DADOS`, que `ferramentas/testar.sh`
monta só para leitura quando indicados; a importação completa da governança (I5) para as 7 companhias não foi conferida pela API; o motor (I3) lê o
FRE direto do CSV, e não da V21.

### Correções antes do merge

- **Histórico de publicação:** integrar pela branch `itausa/analise-ampla-limpa`, derivada de
  `pesquisa/itausa-e-investidas`. Ela consolida o trabalho da rodada já pseudonimizado, sem incluir os
  commits anteriores à troca dos nomes no recorte. Não mesclar a branch original na limpa, nem na
  `main`. Isso não remove o histórico já publicado: qualquer ação sobre a branch original ou cópias
  exige uma decisão separada do responsável pelo repositório.
- **Proventos:** a visão geral e a página de proventos consultam o caixa com o mesmo período da
  transcrição por competência (30/09/2026, 9M26). Se o período não estiver disponível ou a resposta trouxer
  outra data, o caixa fica como lacuna. A seção geral de conciliações continua mostrando o último período.
- **Cadeia societária:** não tratar um caminho calculado com documentos de datas diferentes como
  participação comprovada em uma data-base única. Em Águas do Rio, o produto de 13,27% e 49,81% é
  indicativo; o percentual de 2,56% declarado no FRE da Itaúsa fica separado, sem somá-lo ao caminho.
  Data de entrega do formulário não é data-base da posição acionária.


### Revisão de 11/12/2026, antes da publicação

A revisão percorreu os contratos, os importadores, as migrações e as páginas de I1–I5/I9. Os testes abaixo usam
recortes ou respostas simuladas; não equivalem à conferência de todas as entregas da CVM.

- A ficha não agrupa mais só pelo código: a demonstração das mutações do patrimônio líquido (DMPL) preserva cada
  componente do patrimônio e a ponte mantém as divulgações distintas. O teste reproduz seis componentes da mesma
  conta no recorte da Itaúsa, que antes viravam uma única linha.
- Datas inválidas não abrem o período mais recente nas páginas de conciliações e soma das partes. A ficha rejeita
  respostas de outra companhia ou combinação de filtros. O quadro histórico só entra na data solicitada.
- Os importadores aceitam o caminho local como um único argumento, mesmo com espaços. O motor exige o FRE antes de
  iniciar o banco; a governança também pode usar arquivos locais, montados para leitura.
- O CI passa a conferir extração ITR/DFP, os argumentos dos importadores, a montagem do acervo para testes e o
  padrão sintético dos quatro recortes de posição acionária. A regra não libera publicação da branch anterior.

**Executado nesta revisão:** 317 testes de frontend, 11 em Python, oito cenários de linha de comando com Docker
simulado, build de produção Next e 42 verificações HTTP com API de amostras, nos layouts padrão e Z.

**Ainda não validado nesta revisão:** Maven com PostgreSQL, importação integral dos arquivos oficiais, navegador com
axe e CI no novo commit. A fase I10 não está encerrada; I6–I8 seguem fora desta entrega. Sem push, merge ou deploy.

### Piloto posterior à revisão: caixa por investida

O [piloto de caixa por investida](itausa-caixa-investidas.md) acrescenta à tela de proventos o recorte da
controladora de janeiro a setembro de 2026. Separa dinheiro recebido, resultado da participação e efeitos
extraordinários descritos pela administração. É uma primeira entrega documental, não encerra I6–I8 e não substitui
o teste da importação com o acervo completo.

### Três melhorias da Itaúsa e investidas

Preparadas na branch `itausa/tres-melhorias`, depois do piloto e sem alterações na `main`:

1. [Caixa por investida](itausa-caixa-investidas.md): seletor no quadro de proventos para 9M26, 1T26, 2T26 e 3T26.
   Recebimentos da controladora e resultado das participações saem em colunas distintas, com evidência de cada corte.
   O caso da Itautec separa o efeito no resultado do 2T26 do dinheiro recebido no 3T26. Os demais quadros
   de proventos mantêm o recorte 9M26.
2. [Reapresentações da Aegea](itausa-dfp-piloto-aegea.md): primeira publicação de 2024, revisão de setembro e
   comparativo de 2024 dentro da DFP de 2025 são bases distintas. Só a última serve à comparação anual disponível.
   A ficha separa lucro consolidado da parte atribuível aos controladores.
3. [Risco setorial](itausa-risco-setorial.md): painel com séries comparáveis do Itaú, caixa após imobilizado, intangível e juros pagos
   da Motiva e endividamento/fluxo de investimento da Aegea. O piloto cobre três investidas; diferenças
   de fonte ficam visíveis e ausência de análise não significa baixo risco.

A cobertura documental acima não valida a base inteira. Antes de integrar, rodar Maven/PostgreSQL e
os testes com o acervo oficial completo; publicar somente pela linhagem sem o histórico da branch original.

### Regressões de leitura e dos novos fluxos

O job de acessibilidade inclui o painel setorial na lista compartilhada de páginas e roda as verificações
específicas de caixa trimestral e risco. A checagem de leitura percorre os três recortes trimestrais. O teste
do seletor também abre um trimestre com o teclado e JavaScript desativado. A fonte comum dos efeitos gerenciais
fica junto à lista, com siglas e períodos explicados antes dos números. Esses testes usam um servidor local com
respostas de amostra e não substituem o teste do backend com os arquivos oficiais.
