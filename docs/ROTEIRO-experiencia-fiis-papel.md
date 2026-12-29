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

## Etapa 1: ligar as telas aos endpoints que já existem (feita em 28/12/2026)

Verificada só com a API de amostras (dados fictícios no formato do contrato).

| Item | Endpoint | Onde ficou |
|---|---|---|
| 1.1 Histórico da carteira | `/api/v1/fundos/papel/{ticker}/carteira/competencias` e `/carteira` | caderno "Histórico" da ficha: lista de informes, versões e o informe de uma data por `?historico=AAAA-MM-DD` |
| 1.2 Comparador na mesma data-base | `/api/v1/fundos/papel/comparacao-carteira` | `/fundos-papel/comparar`, seção "Carteiras na mesma data-base" (`?data=`) |
| 1.3 Comparação de distribuição | `/api/v1/fundos/papel/comparacao-dividendos` | `/fundos-papel/comparar`, seção "Resultado e distribuição no mesmo mês" (`?mes=`) |
| 1.4 Resultado trimestral | `/api/v1/fundos/papel/{ticker}/dividendos/trimestral` | caderno "Resultado e distribuição" |
| 1.5 Eventos de crédito | `/api/fundos/papel/{ticker}/radar-credito/eventos` | caderno "Radar de crédito" |
| 1.6 Conciliação por competência | `/api/fundos/papel/{ticker}/conciliacao/{competencia}` | caderno "Conciliação", para o mês do informe trimestral da ficha |

O que ficou de fora dentro da etapa:

- posições linha a linha de uma data antiga, e abrir uma versão substituída de um informe;
- escolher o mês da conciliação (o backend não lista os meses disponíveis);
- telas para os eventos de um título (`/radar-credito/ativos/{codigo}/eventos`) e para o histórico de um evento;
- a tela não distingue pedido recusado (400) de falha de consulta: `consultar()` devolve o mesmo estado para os dois;
- os filtros da carteira e o parâmetro `?historico=` não se preservam um ao outro;
- a lista de datas trimestrais tem duas amostras de teste com datas diferentes (a do comparador e a da ficha); o
  servidor de teste as separa pelo parâmetro de página. Falta unificar;
- na amostra, o KNUQ11 tem série de distribuição na comparação mensal e não tem na ficha.

Divergências entre a prosa dos contratos e o código do backend, achadas na leitura (para a outra frente):

- `comparacao-dividendos`: `baseComum` vem preenchida em `DADOS_INSUFICIENTES` quando só há uma base; a prosa só fala
  de `BASES_INCOMPATIVEIS`;
- `dividendos/trimestral`: a resposta não traz `de` nem `ate`;
- eventos: o aviso do exemplo do OpenAPI é mais curto que o do código, e duas lacunas só existem no código
  (`SEM_EVENTO_VIGENTE_VERIFICADO_NO_RECORTE`, `EVENTO_COM_FONTE_DIVERGENTE`);
- conciliação: `/conciliacao` sem mês responde 404 para o MXRF11, que só tem a rota por mês;
- carteira histórica: informe sem posições vem com `coberturaCriCra` em zeros e `totaisPorTipo` vazio; a prosa não diz.

Os validadores da conciliação do mês exigem que os lotes por estado somem o total e que a fração bata com a divisão
(tolerância de um milionésimo). Se a resposta real divergir por arredondamento, a tela recusa: conferir na etapa 2.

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
- 3.3 Impressão: abrir os `<details>` no papel (a faixa de navegação já não sai).
- 3.4 `lacunas` da API no comparador de informe mais recente (no catálogo já é usada).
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

1. Etapa 2, quando houver backend com dados locais: é o que falta para dizer que as telas leem a API real.
2. Etapa 3, nos itens restantes.
3. Etapa 4 e as decisões da etapa 5.
