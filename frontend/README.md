# Ficha do RURA11

Next.js / React, renderizado no servidor. A chamada à API Spring é feita pelo servidor Next (`FUNDO_API_URL`); o
navegador não fala com a API. Sem a variável, a visão patrimonial e a carteira mostram um recorte oficial fixo de
setembro e outubro de 2026, rotulado como amostra, e as seções de devedores, divergências e look-through dizem que a
API não está configurada: nenhum devedor aparece sem fonte. Com a API configurada e indisponível, a tela informa o
erro, sem trocar os dados pela amostra.

```sh
npm ci
npm test
npm run dev -- --port 3000
```

Abra http://127.0.0.1:3000. Com o backend importado (README da raiz: carteira, conciliação e look-through),
`FUNDO_API_URL=http://127.0.0.1:8797 npm run dev -- --port 3000`. Sem Node instalado, da pasta `frontend/`:
`docker run --rm -v "$PWD":/app -w /app node:22-alpine sh -c 'npm ci && npm test && npm run build'`.
Para produção local: `npm run build && npm start -- --port 3000`.

## Páginas

| Rota | O que mostra | API |
|---|---|---|
| `/` | Visão geral (PL, cota patrimonial, cotistas, competência, ficha técnica, histórico) | `informes-mensais` |
| `/` · Exposição por devedor | Relatório escolhido (`?competencia=AAAA-MM`; padrão, o mais recente aceito): concentração top 5 e top 10, tabela por devedor com R$, %PL, setor, região, garantia, instrumento, securitizadora/emissor da CDA, página e posição da linha no PDF, nó do XML, etapa e confiança | `relatorios-gerenciais`, `exposicao/{AAAA-MM}` |
| `/` · Divergências | Livro do trimestre com CDA usado na ligação, os dois lados com documento, página ou nó | `divergencias/{AAAA-MM}` |
| `/` · Look-through | Direta, indireta detalhada e não detalhada, somando o PL | `lookthrough/{AAAA-MM}` |
| `/` · Carteira e Crédito | Recorte de crédito da CDA e consulta de CRA por código (inalterados) | `carteiras/atual` |
| `/devedor/{chave}` | Linha do tempo: valor e %PL por mês, entrada, saída, meses sem relatório aceito e provisão como não extraída | `devedores/{chave}/linha-do-tempo` |
| `/comparador` | % do PL rastreável de RURA11, KNCA11 e XPAG11 por competência | `/api/comparador/rastreabilidade` |

Regras que a tela segue (ROTEIRO, seção 7):

- **Proveniência.** Valor e %PL abrem o PDF no Fundos.NET na página da linha (`downloadDocumento?id=…#page=N`); a
  coluna de origem mostra página, linha e posição (x, y em pontos do PDF), e a do ativo, o nó do XML da CDA. O arquivo
  não passa pelo site.
- **Securitizadora não é devedor.** O devedor é o nome do relatório; a securitizadora/emissor é o que a CDA declara.
  Em cota de Fiagro, aparece o CNPJ do fundo investido.
- **Mês sem CDA.** Os números são os do relatório do mês; um aviso diz de que CDA vem a ligação ao ativo. A coluna de
  divergência some, porque o livro é de outro mês.
- **Divergência é dado.** "Sim"/"Não" na tabela e, no livro, o que cada fonte informa, sem escolher lado.
- **Linha do tempo.** Mês sem relatório aceito aparece como tal, nunca como saída; provisão aparece como "não
  extraída", com a pendência que a API devolve.
- **Sem preço e sem nota.** Só cota patrimonial (licença da B3, `docs/decisoes.md`); concentração é soma, não nota de
  risco. A atribuição da ODbL da CVM está na seção de fontes e no rodapé.

A lógica de dados (formato, ordenação, top N, selo, linha do tempo, validação) fica em `app/devedores.mjs`, testada
em `devedores.test.mjs`. Direção visual: `docs/decisoes.md` ("área de fundos de instituição financeira").

Referências de interface: páginas de fundos de bancos e gestoras, informes de investimento e as fichas da ANBIMA/CVM
(faixa de indicadores, ficha técnica, tabelas densas).
