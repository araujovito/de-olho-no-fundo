# Verificação de foco em tabelas roláveis

O issue #9 descreve um link focado que ficava oculto atrás da primeira
coluna fixa, embora o axe estivesse verde. O teste antigo de teclado
tratava esse caso como aviso. Com a exceção removida, o candidato anterior
reproduziu 24 falhas: `/lookthrough` (1), `/devedor/hohl` (8),
`/devedor/dacalda` (7), `/comparador` (8).

## Alteração e critérios

- Limitar a largura da coluna fixa em tela pequena, mantendo quebra de
  texto, rolagem horizontal e a coluna fixa no layout padrão.
- Ao receber foco visível por teclado, calcular a área restante da
  região rolável e revelar o controle, sem trocar o foco, interceptar
  cliques ou rolar a página verticalmente. Repetir a geometria depois
  da rolagem nativa para tratar Tab e Shift+Tab.
- O teste de teclado não dispensa mais os elementos sob `th.fixa`.
  O novo teste de navegador começa a navegação nos extremos opostos
  da rolagem; verifica um ponto visível e a existência de contorno,
  além de exigir controles exercitados nas rotas móveis do layout padrão.
- Layout Z mantém sua apresentação em blocos. Uma tabela sem overflow
  não é contada como uma visita do ensaio horizontal.

## Evidências locais de 29/12/2026

Chromium Headless Shell 159.0.8154.112, build Next.js de produção local
com API de amostras; nenhuma consulta ao ambiente de produção.

| Verificação | Resultado |
|---|---|
| Regressão antes da correção, 4 rotas | 24 falhas |
| Teste estrito depois, 4 rotas × 375/1366 px | 0 falhas |
| Axe, 4 rotas × 390/1366 px | 0 violações encontradas |
| Tab/Shift+Tab em tabelas roláveis, 2 layouts × 3 larguras × 4 rotas | 482 visitas a controles; 0 falhas |
| Testes de geometria | 4/4 aprovados |
| Teste estrito repetido no build com correções paralelas integradas | 8/8 verificações de rota/tela aprovadas |
| Node integrado | 519 aprovados, 1 fixture opcional não executada, 0 falhas |

Os números de visitas não representam usuários, dispositivos reais ou
controles únicos. O hit test confirma visibilidade parcial e o teste de
contorno verifica o estilo computado; não é avaliação visual completa de
cada pixel, nem auditoria abrangente de acessibilidade. Safari, Firefox e
hardware móvel não foram testados nesta rodada. O teste de teclado global
mais o novo teste de regressão fazem parte da CI; o piloto requer repetição
da fumaça no SHA publicado, e não apenas no candidato local.

## Reproduzir

Na pasta `frontend`, com dependências instaladas, build e API de amostras
em execução conforme o workflow `ci.yml`:

```sh
node scripts/teclado.mjs http://127.0.0.1:3000 /lookthrough,/devedor/hohl,/devedor/dacalda,/comparador
node scripts/foco-tabelas-navegador.mjs http://127.0.0.1:3000
node --test foco-tabela.test.mjs
```

Usar `CHROME_PATH` apontando para Chromium/Chrome disponível. O segundo
comando é adicionado ao workflow existente, sem infraestrutura adicional.
