// Regra "toda sigla explicada na primeira vez" (docs/ROTEIRO-leitura.md): a função pura e os textos da abertura da
// home (parágrafo de análise e nota da auditoria), com a nota fechada e aberta. A página inteira, com o topo e as
// perguntas, é conferida no navegador por scripts/leitura.mjs, com a mesma função.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createElement as h, Fragment } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { SIGLAS, SIGLAS_DA_HOME, Sigla, primeiraOcorrencia, siglasSemExplicacao } from './app/glossario.mjs';
import { Analise, NotaAuditoria } from './app/abertura.mjs';
import { normalizarExposicao } from './app/devedores.mjs';
import { amostra as informes } from './app/dados.mjs';

const texto = html => html.replace(/<[^>]+>/g, ' ').replace(/&quot;/g, '"').replace(/&amp;/g, '&').replace(/\s+/g, ' ');
const exposicaoDe = c => normalizarExposicao(JSON.parse(readFileSync(
  new URL('./scripts/amostras/exposicao-' + c + '.json', import.meta.url), 'utf8')));

test('explicação antes, logo depois ou ausente', () => {
  assert.deepEqual(siglasSemExplicacao('Os maiores somam 30% do patrimônio líquido (PL).', ['PL']), []);
  assert.deepEqual(siglasSemExplicacao('Não trata dos CRAs (certificados de recebíveis do agronegócio).', ['CRA']), []);
  assert.deepEqual(siglasSemExplicacao('Siglas: CDI é a taxa de juros de referência entre bancos. Taxa CDI + 5%.', ['CDI']), []);
  const longe = 'O maior tem 5% do PL.' + ' Texto.'.repeat(20) + ' O patrimônio líquido é de R$ 1 mi.';
  assert.deepEqual(siglasSemExplicacao(longe, ['PL']).map(f => f.sigla), ['PL'], 'explicação longe demais depois');
  assert.deepEqual(siglasSemExplicacao('O maior tem 5% do PL.', ['PL']).map(f => f.sigla), ['PL']);
  assert.deepEqual(siglasSemExplicacao('Nada aqui.', ['PL']), [], 'sigla ausente não conta');
});

test('código de título não é sigla; plural e caixa contam', () => {
  assert.equal(primeiraOcorrencia('o CRA024002S4 tem taxa', 'CRA'), -1);
  assert.equal(primeiraOcorrencia('dos CRAs da carteira', 'CRA'), 4);
  assert.equal(primeiraOcorrencia('Fiagro PLX e PL', 'PL'), 13);
  assert.equal(primeiraOcorrencia('Look-through de 09/2026', 'look-through'), 0);
  assert.throws(() => primeiraOcorrencia('x', 'XYZ'));
});

test('acento não desloca a posição da explicação', () => {
  // "Comissão de Valores Mobiliários" com acentos: a janela de 80 caracteres é medida no texto original
  assert.deepEqual(siglasSemExplicacao('informado à Comissão de Valores Mobiliários (CVM)', ['CVM']), []);
});

test('toda sigla da home está no glossário, com o nome por extenso e uma explicação', () => {
  for (const s of SIGLAS_DA_HOME) {
    assert.ok(SIGLAS[s], s);
    assert.ok(SIGLAS[s].extenso.length > s.length, s);
    assert.ok(SIGLAS[s].explica.length > 0, s);
  }
  assert.equal(renderToStaticMarkup(h(Sigla, { s: 'PL' })), '<abbr title="patrimônio líquido">PL</abbr>');
});

test('abertura da home: siglas explicadas na primeira vez, com a nota fechada e aberta', () => {
  // Fiagro fica de fora aqui: na análise ele só aparece em nome de fundo; a explicação está na linha de tipo da
  // página (page.jsx), conferida no navegador.
  const siglas = SIGLAS_DA_HOME.filter(s => s !== 'Fiagro');
  for (const c of ['2026-10', '2026-09', '2026-06']) {
    const exposicao = exposicaoDe(c);
    const html = renderToStaticMarkup(h(Fragment, null, h(Analise, { exposicao, informe: informes[0] }),
      h(NotaAuditoria, { exposicao })));
    const aberta = texto(html);
    const fechada = texto(html.replace(/<details[\s\S]*<\/details>/, ''));
    assert.deepEqual(siglasSemExplicacao(fechada, siglas), [], c + ' fechada');
    assert.deepEqual(siglasSemExplicacao(aberta, siglas), [], c + ' aberta');
    // as siglas que a regra confere aparecem de fato (a regra não passa por ausência)
    for (const s of ['PL', 'CVM', 'CDA', 'DF']) assert.ok(primeiraOcorrencia(fechada, s) >= 0, `${c}: ${s} à vista`);
    for (const s of ['CRA', 'CDI']) assert.ok(primeiraOcorrencia(aberta, s) >= 0, `${c}: ${s} na nota`);
  }
});
