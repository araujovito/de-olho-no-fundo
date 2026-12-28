// Cabeçalho único e índice "Nesta página": o HTML sem JavaScript (o que o servidor manda e o que fica se o JS não
// carregar) e a regra da seção atual. O comportamento com JavaScript (aria-expanded, Escape, foco de volta ao botão,
// seção marcada ao rolar) é conferido no navegador por scripts/leitura.mjs.
import test from 'node:test';
import assert from 'node:assert/strict';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import Cabecalho, { PAGINAS, todasAsPaginas } from './app/navegacao.mjs';
import IndiceDaPagina, { secaoAtual } from './app/componentes/IndiceDaPagina.mjs';

const contar = (html, trecho) => html.split(trecho).length - 1;

test('cada página do site aparece uma vez no menu do celular, e as principais são quatro', () => {
  const ids = todasAsPaginas('pt').map(([id]) => id);
  assert.deepEqual(ids, ['ficha', 'devedores', 'carteira', 'companhias', 'fundos-papel', 'risco', 'divergencias', 'lookthrough', 'comparador', 'sobre', 'minha-lista']);
  assert.equal(new Set(ids).size, ids.length);
  assert.equal(PAGINAS.pt.principais.length, 4);
  assert.deepEqual(todasAsPaginas('en').map(([, href]) => href), ['/', '/lookthrough', '/comparador', '/en/about']);
});

test('sem JavaScript, "Mais" e "Menu" são <details>, e a página atual tem aria-current nas duas versões', () => {
  const html = renderToStaticMarkup(h(Cabecalho, { pagina: 'lookthrough' }));
  assert.equal(contar(html, '<details'), 2);
  assert.match(html, /<summary class="revelar-botao">Mais<span class="seta" aria-hidden="true"><\/span><\/summary>/);
  assert.match(html, /<summary class="revelar-botao"><span class="tres-linhas" aria-hidden="true">.*<\/span>Menu<\/summary>/);
  // uma vez dentro do "Mais" (computador) e uma no menu do celular; o CSS mostra uma das duas
  assert.equal(contar(html, 'aria-current="page"'), 2);
  assert.equal(contar(html, '<a href="/lookthrough" aria-current="page">Look-through</a>'), 2);
  // o "Mais" que contém a página atual ganha a marca visual do item atual
  assert.match(html, /<details class="revelar menu-mais" data-atual="">/);
  assert.match(html, /<nav class="site-nav" aria-label="Site">/);
  // sem aria-expanded no <summary>: o navegador já anuncia o estado do <details>
  assert.doesNotMatch(html, /aria-expanded/);
});

test('"Minha lista" fica fora do "Mais", e a versão em inglês não tem "More"', () => {
  const pt = renderToStaticMarkup(h(Cabecalho, { pagina: 'minha-lista' }));
  assert.match(pt, /<li class="nav-lista"><a href="\/minha-lista" aria-current="page">Minha lista<\/a><\/li>/);
  assert.doesNotMatch(pt, /<details class="revelar menu-mais" data-atual/);
  const en = renderToStaticMarkup(h(Cabecalho, { pagina: 'sobre', idioma: 'en' }));
  assert.equal(contar(en, '<details'), 1);
  assert.match(en, /<header class="topo" lang="en">/);
  assert.equal(contar(en, '<a href="/en/about" aria-current="page">About</a>'), 2);
});

test('índice sem JavaScript: lista de links na coluna e o mesmo conteúdo num <details> "Nesta página"', () => {
  const secoes = [['#auditoria', 'Auditoria'], ['#devedores', 'Devedores'], ['#pl', 'PL']];
  const html = renderToStaticMarkup(h(IndiceDaPagina, { secoes, rotulo: 'Nesta página' }));
  assert.match(html, /^<nav class="nesta-pagina" aria-label="Nesta página">/);
  assert.equal(contar(html, '<a href="#devedores">Devedores</a>'), 2);
  assert.match(html, /<details class="revelar nesta-pagina-celular"><summary class="revelar-botao">Nesta página<span class="seta"/);
  assert.doesNotMatch(html, /aria-current/);
  assert.equal(renderToStaticMarkup(h(IndiceDaPagina, { secoes: [] })), '');
});

test('seção atual: a última cujo topo passou da linha de leitura; antes da primeira, nenhuma', () => {
  const topos = { '#a': -900, '#b': 120, '#c': 700, '#sumiu': null };
  const topo = href => topos[href];
  assert.equal(secaoAtual(['#a', '#b', '#c'], topo, 300), '#b');
  assert.equal(secaoAtual(['#a', '#b', '#c'], topo, 120), '#b');
  assert.equal(secaoAtual(['#a', '#b', '#c'], topo, 119), '#a');
  assert.equal(secaoAtual(['#b', '#c'], topo, 100), null);
  assert.equal(secaoAtual(['#a', '#sumiu', '#c'], topo, 800), '#c');
});
