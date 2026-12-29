# Catálogo e ficha dos FIIs de papel

As rotas SSR `/fundos-papel` e `/fundos-papel/{ticker}` são uma primeira ficha navegável dos pilotos KNCR11, KNSC11 e MXRF11. A navegação parte da ficha RURA11 e do menu Mais, sem substituir o painel Fiagro. Busca por ticker, nome ou CNPJ no servidor, sem cadastro obrigatório.

- API de leitura: `GET /api/fundos/papel` e `GET /api/fundos/papel/{ticker}`.
- Valida identidade explícita por ticker/CNPJ, versão e proveniência; dados ausentes ou resposta incompleta não viram estimativa. Só as classes piloto têm ficha.
- O informe mensal tem patrimônio, ativo, valor patrimonial da cota e cotistas; o informe trimestral mostra sua própria data/versão e posições declaradas. Não são o mesmo período automaticamente.
- A tabela preserva tipo, código reconhecido, emissor declarado (não tratado como devedor), emissão e série originais, quantidade, valor e registro lógico do CSV. Lotes de CRI/CRA sem código ficam visíveis e no total. Não é prova de pagamento, calote, concentração por devedor nem ausência de risco.
- A fonte da CVM fica vinculada ao ZIP, versão, coleta e hash. Códigos agrupados e conciliação gerencial ainda não entram na interface; aguardar publicação revisada do resultado.

Teste inicial UI: `npm test` (306 aprovados), `npm run build`, HTTP e Chromium 1366/390px com API fictícia isolada e explícita, busca KNCR, três fichas, datas mensal e trimestral diferentes, código ausente MXRF, ticker KNIP fora do escopo (404). Axe WCAG A/AA e boas práticas: nenhuma violação nas três rotas testadas nos dois tamanhos. A API fictícia não entra no Git nem em produção.

Para repetir com uma API de teste que tenha os informes oficiais de novembro/setembro dos pilotos:

```sh
FUNDO_API_URL=http://127.0.0.1:8080 npm run dev
CHROME_PATH=/caminho/chromium node scripts/fiis-papel-navegador.mjs http://127.0.0.1:3000
CHROME_PATH=/caminho/chromium node scripts/axe.mjs http://127.0.0.1:3000 '/fundos-papel,/fundos-papel/KNCR11,/fundos-papel/MXRF11'
```

Nenhum deploy ou carga em produção nesta rodada.


Teste integrado posterior: API Spring com PostgreSQL 16.16 e atualizações V1–V22; importação dos dois ZIPs CVM reais dos três pilotos em banco descartável. Navegação e axe repetidos contra esses dados reais, com resultado aprovado nos dois tamanhos (1366/390px). As posições totais KNCR11/KNSC11/MXRF11 são 159/150/135; códigos reconhecidos 153/149/0. Não se presume que identificação de código seja conciliação. Nenhum dado foi exibido de ambiente produtivo.

## Regressão de integração contínua

No primeiro push integrado, o job backend e frontend passaram; o job "acessibilidade" passou pelo axe, mas a etapa adicional de leitura falhou porque esperava a quantidade antiga de links do menu e encontrou explicações incompletas de Informe Mensal/FII e uma linha de fontes longa no painel RURA11. Corrigimos as explicações, dividimos as fontes em lista e ligamos a quantidade esperada de links ao catálogo de navegação, que permanece coberto por teste de lista exata. Adicionamos as rotas dos pilotos ao CI (axe, leitura, teclado e teste de navegação) e amostras fictícias identificadas, usadas exclusivamente pelo servidor de testes, incluindo carteira ausente e códigos ausentes. Não são dados publicados.

A ficha também permite filtrar por texto do código, nome do ativo ou emissor informado, limitar a CRI/CRA (inclusive sem código) e ordenar por valor. O recorte altera apenas as linhas exibidas; os indicadores permanecem os da carteira inteira. URL GET compartilhável, buscador sem necessidade de cadastro. Teste unitário verifica que a ordenação não modifica a lista original; navegador verifica recorte sem código, busca inexistente, 404 e navegação nos dois tamanhos.
