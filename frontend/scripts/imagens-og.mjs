// Imagens de compartilhamento (Open Graph e Twitter), 1200 × 630: faixa da marca, título da página e um gráfico real
// do site, desenhado pelos mesmos componentes com as respostas da API guardadas em scripts/amostras/ (recortadas,
// sem posição restrita). Grava um HTML por imagem em <saída>/og-<nome>.html; capturar-og.cjs tira o PNG.
//
// Uso (da pasta frontend/): node scripts/imagens-og.mjs <pasta-de-saída>
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { copyFileSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { ComparadorRastreabilidade, DecomposicaoPl, DevedoresMaiores, decomposicaoDoLookThrough, devedoresDaExposicao }
  from '../app/graficos/index.mjs';
import { SITE } from '../app/metadados.mjs';
import { competencia } from '../app/graficos/base.mjs';

const aqui = dirname(fileURLToPath(import.meta.url));
const saida = process.argv[2];
if (!saida) { console.error('Uso: node scripts/imagens-og.mjs <pasta-de-saída>'); process.exit(2); }
mkdirSync(saida, { recursive: true });
copyFileSync(join(aqui, '../public/fonts/ibm-plex-sans-latin.woff2'), join(saida, 'ibm-plex-sans-latin.woff2'));
const amostra = nome => JSON.parse(readFileSync(join(aqui, 'amostras', nome + '.json'), 'utf8'));

const TRIMESTRES = ['2025-12', '2026-03', '2026-06', '2026-09'];
const expo = amostra('exposicao-2026-09');
const livro = amostra('divergencias-2026-09');
const lts = TRIMESTRES.map(c => amostra('lookthrough-devedores-' + c));
const comparador = amostra('comparador');

const IMAGENS = {
  ficha: {
    titulo: 'RURA11: quem deve ao fundo',
    sub: `Maiores devedores em ${competencia(expo.competencia)}, em % do PL, como impressos no Relatório Gerencial`,
    fonte: `Fonte: Relatório Gerencial ${competencia(expo.competencia)} (Fundos.NET, documento ${expo.relatorio.documentoId})`,
    grafico: h(DevedoresMaiores, { titulo: 'Maiores devedores', mostrarTitulo: false, competencia: expo.competencia,
      itens: devedoresDaExposicao(expo, livro), limite: 6 }),
  },
  lookthrough: {
    titulo: 'Os Fiagros dentro do Fiagro',
    sub: `Como o PL do RURA11 se divide em ${competencia(lts.at(-1).competencia)}: o que chega ao devedor, o que para no emissor e o que não pôde ser aberto`,
    fonte: `Fonte: CDA do RURA11 ${competencia(lts.at(-1).competencia)} e CDAs dos fundos investidos (Fundos.NET)`,
    grafico: h(DecomposicaoPl, { titulo: 'Como o PL se divide', mostrarTitulo: false,
      competencias: [decomposicaoDoLookThrough(lts.at(-1))] }),
    lado: true,
  },
  comparador: {
    titulo: 'Rastreabilidade comparada',
    sub: '% do PL que os documentos ligam a um devedor, três Fiagros de crédito na mesma escala',
    fonte: 'Fonte: CDA e Relatório Gerencial de cada fundo, na mesma competência (Fundos.NET)',
    grafico: h(ComparadorRastreabilidade, { titulo: '% do PL rastreável', mostrarTitulo: false, fundos: comparador.fundos,
      competencias: comparador.competencias }),
  },
  sobre: {
    titulo: 'Cada número com endereço no documento oficial',
    sub: 'Ficha do Fiagro RURA11: devedores, look-through e divergências entre as fontes',
    fonte: 'Fontes: CVM (dados abertos, ODbL) e Fundos.NET',
    grafico: h(DevedoresMaiores, { titulo: 'Maiores devedores', mostrarTitulo: false, competencia: expo.competencia,
      itens: devedoresDaExposicao(expo, livro), limite: 8 }),
    lado: true,
  },
};

const CSS = readFileSync(join(aqui, '../app/site.css'), 'utf8').replaceAll("url('/fonts/", "url('")
  + `html,body{margin:0;width:1200px;height:630px;overflow:hidden;background:var(--cor-superficie)}
.og{width:1200px;height:630px;display:grid;grid-template-rows:56px auto 1fr auto;box-sizing:border-box}
.og-faixa{background:var(--cor-marca);color:var(--cor-marca-texto);font-weight:700;font-size:22px;display:flex;align-items:center;padding:0 56px}
.og-cab{padding:28px 56px 8px}
.og-cab h1{font-size:44px;line-height:1.1;letter-spacing:-.02em;margin:0 0 8px}
.og-cab p{font-size:21px;color:var(--cor-texto-2);margin:0}
.og-graf{padding:12px 56px 0;overflow:hidden}
.og-graf .gf{max-width:1000px}
.og-graf details,.og-graf .gf-nota,.og-graf .gf-cab{display:none}
.og.lado{grid-template-columns:400px 1fr;grid-template-rows:56px 1fr auto}
.og.lado .og-faixa,.og.lado .og-rodape{grid-column:1/-1}
.og.lado .og-cab{padding:40px 24px 0 56px}
.og.lado .og-cab h1{font-size:40px}
.og.lado .og-graf{padding:36px 40px 0 0}
.og-rodape{padding:10px 56px 18px;font-size:15px;color:var(--cor-texto-2);border-top:1px solid var(--cor-filete)}`;

for (const [nome, img] of Object.entries(IMAGENS)) {
  const html = `<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><title>og-${nome}</title><style>${CSS}</style></head>`
    + `<body><div class="og${img.lado ? ' lado' : ''}"><div class="og-faixa">${SITE}</div>`
    + `<div class="og-cab"><h1>${img.titulo}</h1><p>${img.sub}</p></div>`
    + `<div class="og-graf">${renderToStaticMarkup(img.grafico)}</div><div class="og-rodape">${img.fonte}</div></div></body></html>`;
  writeFileSync(join(saida, `og-${nome}.html`), html);
  console.log(`og-${nome}.html`);
}
