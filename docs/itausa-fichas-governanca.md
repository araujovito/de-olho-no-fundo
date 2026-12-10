# Itaúsa: fichas e governança (fase I9)

Parte da fase I9 do [roteiro da Itaúsa](ROTEIRO-itausa.md): as oito fichas (`/itausa/[empresa]`) e a página de
governança (`/itausa/governanca`). As telas da holding (`/itausa`, cadeia, conciliações, soma das partes, proventos)
são de outra frente da mesma fase.

## O que cada página consome

| Página | Rotas da API | Amostra servida por `scripts/api-amostras.mjs` |
|---|---|---|
| `/itausa/holding` | `demonstracoes` (DRE individual por padrão) | DRE individual de 30/09/2026 da Itaúsa |
| `/itausa/<investida>` | `demonstracoes` (consolidado; NTS no individual) | Aegea: `?periodo=2024-12-31` (DRE consolidada) |
| `/itausa/copa-energia` | `demonstracoes` (lacuna declarada) | sem amostra: a página usa o motivo da camada funda |
| `/itausa/governanca` | `controle` e `governanca` | Itaúsa; Dexco só na governança |

Regras puras em `frontend/app/itausa/ficha-modelo.mjs` e `frontend/app/itausa/governanca/modelo.mjs`, testadas em
`frontend/itausa-fichas.test.mjs` e `frontend/itausa-governanca.test.mjs` com as amostras reais.

## Decisões

- **A holding é a oitava ficha** (`/itausa/holding`), aberta pelo individual: é nele que está a equivalência
  patrimonial (conta 3.04.06, R$ 4.910 mi no 3T26). A NTS também abre pelo individual, porque só entrega esse escopo.
- **Duas leituras.** A tabela abre na última versão do período. A data de corte mostra a versão que valia naquele dia.
  O link "como divulgado na época" usa como corte a entrega da primeira publicação do próprio período e só aparece
  quando o período tem mais de uma publicação. Os arquivos da CVM só trazem as contas da última versão de cada
  documento: uma versão anterior sem contas aparece listada, com data e link, e a leitura nela fica "sem contas".
- **Ponte.** Quando outra publicação do mesmo período trouxe valor diferente (`outrasVersoes` da API), os dois lados
  ficam lado a lado, com documento, versão, entrega e linha, e a diferença é rotulada como cálculo. Na Aegea de 2024:
  receita de R$ 14.029.309 mil no comparativo da DFP 2025 v2 e R$ 14.212.394 mil na DFP 2024 v3.
- **Filtros pela URL, validados antes da API.** Formulário GET, que funciona sem JavaScript. Valor fora do formato
  volta ao padrão, e a tela diz qual parâmetro foi ignorado.
- **Pessoa física só agregada.** A posição acionária mostra "Pessoas físicas (somadas)" com a quantidade de pessoas;
  a composição abaixo de uma pessoa física não é lida, e um CNPJ fora do formato de 14 dígitos não passa adiante. É a
  segunda barreira, depois da API.
- **Tesouraria e "outros" zerados nas composições** saem da tabela da posição acionária: o FRE repete as duas linhas
  em toda composição. Saem só as informadas como 0% nas três colunas, e a contagem aparece na legenda.
- **Texto da companhia** (explicação do CGVN, objeto e relação das transações, honorários do auditor, motivo da
  recompra) vai com `data-origem="api"` e `data-texto-da-companhia`. O `scripts/leitura.mjs` tira esse texto das
  regras de frase e de termos do glossário: ele é do documento, com as palavras no sentido da companhia.
- **Direção Z.** As tabelas usam `z-blocos` sob `?direcao=z` e viram um bloco por linha até 559 px. O
  `scripts/verificar-itausa.mjs` confere que nenhuma tabela rola de lado nessa largura.

## Observações dos documentos (divergência é dado)

- **Objeto cortado no FRE.** Em `fre_cia_aberta_transacao_parte_relacionada_2026.csv`, o campo `Objeto_Contrato` da
  Itaúsa vem cortado no próprio arquivo ("Contrato de alugue", "Avai", "Doaçã"). A página mostra como está e avisa.
- **Quantidade repetida na composição da Companhia ESA.** No FRE 2026 v2 (documento 159348), a soma das quantidades
  das pessoas físicas na composição da Companhia ESA é 2.415.000.221. É o mesmo número das ações ordinárias da
  Itaúsa que as mesmas pessoas físicas somam no primeiro nível. Os percentuais da composição são outros (99,871% do
  capital da ESA). A página mostra o que o FRE declara, com uma nota neutra.
- **CGVN com `\n` escrito.** O texto da prática recomendada traz `\n` como dois caracteres, e a explicação usa `#` no
  lugar da quebra de linha. A página separa os dois em parágrafos.

## Verificação

`node --test`, `npm run build` e, com `scripts/api-amostras.mjs` e `next start`: `scripts/axe.mjs`,
`scripts/leitura.mjs`, `scripts/teclado.mjs` (rotas em `scripts/rotas-itausa.mjs`) e `scripts/verificar-itausa.mjs`,
que entrou no job de acessibilidade do CI.
