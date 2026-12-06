// Catálogo dos gráficos para captura (só desenvolvimento; não é rota do site e não entra no build).
// Renderiza cada gráfico com as respostas reais da API salvas em scripts/amostras/ e grava um HTML estático por
// gráfico em <saída>/viz-<nome>.html, com o site.css do projeto (tokens e tabelas do design system) e as fontes.
//
// Uso (da pasta frontend/): node scripts/catalogo-graficos.mjs <pasta-de-saída>
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { copyFileSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  ComparadorRastreabilidade, DecomposicaoPl, DevedoresMaiores, Divergencias, EscalaDaSparkline, LinhaDoTempoDevedor,
  OQueMudou, SerieLonga, Sparkline, decomposicaoDoLookThrough, devedoresDaExposicao, divergenciasDeValor, escalaComum,
  linhaDoTempo, sparklinesPorDevedor,
} from '../app/graficos/index.mjs';
import { competencia, pct } from '../app/graficos/base.mjs';

const aqui = dirname(fileURLToPath(import.meta.url));
const saida = process.argv[2];
if (!saida) { console.error('Uso: node scripts/catalogo-graficos.mjs <pasta-de-saída>'); process.exit(2); }
mkdirSync(saida, { recursive: true });
for (const f of ['ibm-plex-sans-latin.woff2', 'ibm-plex-mono-latin-400.woff2']) copyFileSync(join(aqui, '../public/fonts', f), join(saida, f));
const amostra = nome => JSON.parse(readFileSync(join(aqui, 'amostras', nome + '.json'), 'utf8'));

const TRIMESTRES = ['2025-12', '2026-03', '2026-06', '2026-09'];
const lookthrough = TRIMESTRES.map(c => amostra('lookthrough-devedores-' + c));
const exposicoes = TRIMESTRES.map(c => amostra('exposicao-' + c));
const livro = amostra('divergencias-2026-09');
const expoSet = exposicoes.at(-1), expoJun = exposicoes.at(-2);
const dia = iso => (iso ? iso.slice(0, 10).split('-').reverse().join('/') : '–');

// Linha de fonte provisória: o cargo de Páginas troca por <LinhaDeFonte/>. Os dados dela são os das amostras.
const fonte = (texto, url) => h('p', { style: { fontSize: 'var(--tam-12)', color: 'var(--cor-texto-2)', margin: '8px 0 0' } },
  'Fonte: ', url ? h('a', { href: url, style: { color: 'var(--cor-marca)' } }, texto) : texto);

const lt = lookthrough.at(-1);
const graficos = {
  decomposicao: h(DecomposicaoPl, {
    titulo: `Como o PL se divide em ${competencia(lt.competencia)}: ${pct(lt.diretaPorDevedor.percentualDoPl, 1)} chega ao devedor`,
    competencias: lookthrough.map(decomposicaoDoLookThrough),
    fonte: fonte(`CDA do RURA11 (doc. ${lt.documentoCdaRaiz}) e CDAs dos fundos investidos · Relatório Gerencial (doc. ${lt.documentoRelatorioRaiz}) · competência ${competencia(lt.competencia)} · coletado em ${dia(lt.coletadoEmCdaRaiz)}`,
      'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=' + lt.documentoCdaRaiz),
  }),
  devedores: (() => {
    const itens = devedoresDaExposicao(expoSet, livro);
    const top5 = [...itens].sort((a, b) => b.percentualPl - a.percentualPl).slice(0, 5).reduce((s, d) => s + d.percentualPl, 0);
    return h(DevedoresMaiores, {
      titulo: `10 maiores devedores em ${competencia(expoSet.competencia)}; os 5 primeiros somam ${pct(top5, 1)} do PL`,
      competencia: expoSet.competencia, itens,
      fonte: fonte(`Relatório Gerencial (doc. ${expoSet.relatorio.documentoId}) · competência ${competencia(expoSet.competencia)} · coletado em ${dia(expoSet.relatorio.coletadoEm)}`, expoSet.relatorio.url),
    });
  })(),
  'o-que-mudou': h(OQueMudou, {
    titulo: `O que mudou entre ${competencia(expoJun.competencia)} e ${competencia(expoSet.competencia)} nos maiores devedores`,
    antes: { competencia: expoJun.competencia, itens: devedoresDaExposicao(expoJun) },
    depois: { competencia: expoSet.competencia, itens: devedoresDaExposicao(expoSet) },
    fonte: fonte(`Relatórios Gerenciais (docs. ${expoJun.relatorio.documentoId} e ${expoSet.relatorio.documentoId})`, expoSet.relatorio.url),
  }),
  sparkline: (() => {
    const series = sparklinesPorDevedor(exposicoes);
    const top = devedoresDaExposicao(expoSet).sort((a, b) => b.percentualPl - a.percentualPl).slice(0, 10);
    const escala = escalaComum(top.map(d => series.get(d.chave)));
    const celula = { padding: '6px 12px 6px 0', borderBottom: '1px solid var(--cor-filete)', textAlign: 'left' };
    const num = { ...celula, textAlign: 'right' };
    return h('figure', { style: { margin: 0, fontFamily: 'var(--fonte-sans)', color: 'var(--cor-texto)' } },
      h('p', { style: { fontWeight: 600, fontSize: 'var(--tam-15)', margin: '0 0 4px' } }, 'Sparklines de % do PL na tabela de devedores'),
      h('table', { style: { borderCollapse: 'collapse', fontSize: 'var(--tam-13)', fontVariantNumeric: 'tabular-nums lining-nums', width: '100%' } },
        h('caption', { style: { textAlign: 'left', color: 'var(--cor-texto-2)', paddingBottom: 6 } },
          h(EscalaDaSparkline, { escala, competencias: TRIMESTRES })),
        h('thead', null, h('tr', null, h('th', { scope: 'col', style: celula }, 'Devedor'),
          h('th', { scope: 'col', style: num }, `% do PL ${competencia(expoSet.competencia)}`),
          h('th', { scope: 'col', style: celula }, '12/2025 → 09/2026'))),
        h('tbody', null, top.map(d => h('tr', { key: d.chave }, h('th', { scope: 'row', style: { ...celula, fontWeight: 400 } }, d.nome),
          h('td', { style: num }, pct(d.percentualPl, 1)),
          h('td', { style: celula }, h(Sparkline, { pontos: series.get(d.chave), escala, rotulo: d.nome })))))),
      fonte(`Relatórios Gerenciais de ${TRIMESTRES.map(competencia).join(', ')}`, expoSet.relatorio.url));
  })(),
  'linha-do-tempo': (() => {
    const r = amostra('linha-do-tempo-hohl');
    const props = linhaDoTempo(r);
    return h(LinhaDoTempoDevedor, { ...props, titulo: `${props.nome}: % do PL mês a mês`,
      fonte: fonte('Relatórios Gerenciais mensais do RURA11 (um documento por mês; links na tabela da página)') });
  })(),
  divergencias: h(Divergencias, {
    titulo: `Maiores diferenças de valor entre relatório e CDA em ${competencia(livro.competencia)}`,
    competencia: livro.competencia, itens: divergenciasDeValor(livro), plMilhoes: lt.patrimonioLiquido / 1e6,
    fonte: fonte(`Relatório Gerencial (doc. ${expoSet.relatorio.documentoId}) e CDA (doc. ${lt.documentoCdaRaiz}) · ${competencia(livro.competencia)}`, expoSet.relatorio.url),
  }),
  comparador: (() => {
    const c = amostra('comparador');
    return h(ComparadorRastreabilidade, { titulo: '% do PL rastreável até o devedor, por Fiagro', fundos: c.fundos,
      competencias: c.competencias, fonte: fonte('CDA e Relatório Gerencial ativos de cada fundo no Fundos.NET (links na tabela)') });
  })(),
  'serie-longa': (() => {
    const s = amostra('serie-longa');
    return h(SerieLonga, { titulo: `PL e cota patrimonial, ${competencia(s.inicio)} a ${competencia(s.fim)}`, serie: s,
      fonte: fonte('Informes mensais FII (até 05/2025) e Fiagro (desde 06/2025), dados abertos da CVM', 'https://dados.cvm.gov.br/') });
  })(),
};

// O CSS real do site (tokens e tabelas do design system), com as fontes copiadas ao lado do HTML.
const CSS = readFileSync(join(aqui, '../app/site.css'), 'utf8').replaceAll("url('/fonts/", "url('")
  + 'body{padding:24px 16px}main{max-width:760px;margin:0 auto;background:var(--cor-superficie);padding:16px}';

// A camada de dica do site (app/graficos/dicas.mjs), embutida como módulo: o file:// não deixa importar o arquivo.
const DICAS = readFileSync(join(aqui, '../app/graficos/dicas.mjs'), 'utf8') + '\nligarDicas(document);\n';

for (const [nome, el] of Object.entries(graficos)) {
  const html = `<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">`
    + `<title>viz-${nome}</title><style>${CSS}</style></head><body><main>${renderToStaticMarkup(el)}</main>`
    + `<script type="module">${DICAS}</script></body></html>`;
  writeFileSync(join(saida, `viz-${nome}.html`), html);
  console.log(`viz-${nome}.html`);
}
