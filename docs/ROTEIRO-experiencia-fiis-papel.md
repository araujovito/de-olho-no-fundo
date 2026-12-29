# Roteiro: o que falta na experiência dos FIIs de papel (frontend)

Escrito em 28/12/2026, na branch `feat/experiencia-fiis-papel`. O que já foi entregue está em
[fundos-papel-experiencia.md](fundos-papel-experiencia.md). Este roteiro cobre só o frontend; o backend, as fontes e
os importadores são da outra frente (`feat/backend-fiis-papel-evolucao`).

Regras que valem para todas as etapas: nada vai para o `main`, não há deploy, o backend não é alterado por aqui, nenhum
número é inventado, estado sem dado é dito por extenso, e nenhum teste é desativado. Cada etapa termina com testes,
verificação de navegador (axe, leitura, teclado, navegação), commit e push na branch.

## Feito nesta rodada, depois da junção com o backend novo

- Radar de crédito no contrato novo: CRA cruzado como o CRI, lote mensal próprio, origem da ligação.
- Seção "Resultado e distribuição" da ficha ligada a `/api/v1/fundos/papel/{ticker}/dividendos`.

## Etapa 1: ligar as telas aos endpoints que já existem

Cada item usa um contrato já servido pelo backend. Podem ser feitos em paralelo, porque tocam arquivos diferentes.

| Item | Endpoint | Tela | Observação |
|---|---|---|---|
| 1.1 Histórico da carteira na ficha | `/api/v1/fundos/papel/{ticker}/carteira/competencias` e `/carteira` | caderno "Histórico" | Hoje a ficha diz "série ainda não servida". O contrato novo é a carteira trimestral por data e versão, não a série mensal de patrimônio: o caderno passa a listar as datas disponíveis e a abrir a carteira de cada uma. A série mensal de patrimônio e cotistas continua sem endpoint |
| 1.2 Comparador na mesma data-base | `/api/v1/fundos/papel/comparacao-carteira` | `/fundos-papel/comparar` | Hoje o comparador usa o informe mais recente de cada fundo e avisa quando as datas diferem. Com o endpoint, o leitor pode escolher uma data comum |
| 1.3 Comparação de distribuição | `/api/v1/fundos/papel/comparacao-dividendos` | `/fundos-papel/comparar` | Só quando a situação é `COMPARAVEL`; `BASES_INCOMPATIVEIS` e `DADOS_INSUFICIENTES` viram texto, sem número lado a lado |
| 1.4 Resultado trimestral | `/api/v1/fundos/papel/{ticker}/dividendos/trimestral` | caderno "Resultado e distribuição" | Complementa a série mensal, que só existe para parte dos fundos |
| 1.5 Eventos de crédito | `/api/fundos/papel/{ticker}/radar-credito/eventos` | caderno "Radar de crédito" | Atos e comunicados com prova documental, separados do estado declarado no informe |
| 1.6 Conciliação por competência | `/api/fundos/papel/{ticker}/conciliacao/{competencia}` | caderno "Conciliação" | Existe para o MXRF11; a peça atual só lê o resumo da maior data |

## Etapa 2: conferir contra o backend real

Tudo foi verificado só com a API de amostras. Falta subir o backend com informes importados e abrir as telas.

- 2.1 Subir o backend da branch de evolução com banco local e a carga oficial (roteiro em `docs/importacao-fiis-papel.md`).
- 2.2 Abrir catálogo, as nove fichas e o comparador; anotar toda resposta que a tela recusa ("Dados recusados").
- 2.3 Corrigir os validadores onde a resposta real e legítima for recusada, e a amostra onde ela divergir.
- 2.4 Medir o tamanho das páginas com carteiras reais (o MXRF11 tem cerca de cem posições).

Depende de dados oficiais baixados e de um banco local; é a etapa com mais incerteza.

## Etapa 3: acabamento que ficou da revisão

- 3.1 Comparador no celular: hoje cabem dois fundos por vez. Avaliar blocos por fundo abaixo de 480 px.
- 3.2 Rótulos de gráfico abaixo de 12 px a 320 px de largura.
- 3.3 Impressão: abrir os `<details>` no papel e tirar a faixa de navegação.
- 3.4 `lacunas` da API no catálogo e no comparador (hoje o caso "sem posições" é deduzido de `posicoes === 0`).
- 3.5 Situação do fundo no radar lida do campo `situacaoFundo`, não escrita fixa.
- 3.6 Alinhar a amostra do radar à carteira da mesma ficha (contagens diferentes hoje).
- 3.7 Retirar ou reaproveitar `QualidadeDividendo` (formato proposto antes do contrato real; sem uso na ficha).

## Etapa 4: verificações que não foram feitas

- 4.1 Leitor de tela real (NVDA ou VoiceOver) em catálogo, ficha e comparador.
- 4.2 Firefox e Safari: os testes de navegador rodam só em Chrome.
- 4.3 Alto contraste forçado e zoom só de fonte.
- 4.4 Isolar a oscilação do `piloto-navegador` (telas do RURA11) sob carga da máquina.

Os itens 4.1 e 4.2 em Safari precisam de uma pessoa e de outro aparelho.

## Etapa 5: decisões que não são do frontend

- 5.1 Juntar `feat/experiencia-fiis-papel` e `feat/backend-fiis-papel-evolucao` no `main`.
- 5.2 Deploy na AWS (o backend novo traz migrações; o roteiro de deploy é da outra frente).
- 5.3 Série mensal de patrimônio e cotistas: endpoint ainda não existe (proposta na seção 2 do registro).
- 5.4 Prefixo das rotas: os endpoints novos usam `/api/v1/` e os antigos `/api/` sem versão.

## Ordem sugerida

1. Etapa 1 (itens 1.1, 1.2 e 1.4 primeiro: são os que mais mudam o que o leitor vê).
2. Etapa 3, em paralelo, nos itens que não tocam os mesmos arquivos.
3. Etapa 2, quando houver backend com dados locais.
4. Etapa 4 e as decisões da etapa 5.
