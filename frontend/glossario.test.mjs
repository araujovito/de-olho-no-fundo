// Regra "toda sigla explicada na primeira vez" (docs/ROTEIRO-leitura.md): a função pura e os textos da abertura da
// home (parágrafo de análise e nota da auditoria), com a nota fechada e aberta. A página inteira, com o topo e as
// perguntas, é conferida no navegador por scripts/leitura.mjs, com a mesma função.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createElement as h, Fragment } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { CONFERIDOS, CONFERIDOS_COMPANHIAS, conferidosDaRota, Explica, ExplicaLista, curtaNoContexto, GLOSSARIO, Glossario, SIGLAS, SIGLAS_DA_HOME, Sigla, ancora, primeiraOcorrencia,
  siglasSemExplicacao } from './app/glossario.mjs';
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

test('cada termo do glossário tem definição, explicação curta que a regra aceita e âncora única', () => {
  const ancoras = new Set();
  for (const [t, g] of Object.entries(GLOSSARIO)) {
    assert.ok(['sigla', 'termo'].includes(g.tipo), t);
    assert.ok(g.definicao.length > 20 && g.curta.length > 5, t);
    // a explicação curta, posta ao lado do termo, satisfaz a própria regra (fonte única: texto e verificador)
    assert.deepEqual(siglasSemExplicacao(`Texto sobre ${t} (${g.curta}).`, [t]), [], t);
    assert.deepEqual(siglasSemExplicacao(renderToStaticMarkup(h(Explica, { t })).replace(/<[^>]+>/g, ''), [t]), [], t);
    // a linha do glossário de /sobre também explica o termo ao lado dele
    assert.deepEqual(siglasSemExplicacao(`${t} ${g.definicao}`, [t]), [], t + ' (definição)');
    ancoras.add(ancora(t));
  }
  assert.equal(ancoras.size, CONFERIDOS_COMPANHIAS.length);
  assert.equal(ancora('cota patrimonial'), 'glossario-cota-patrimonial');
  assert.equal(ancora('Fundos.NET'), 'glossario-fundos-net');
});

test('explicação por contexto: na ficha de companhia, provisão não fala de fundo, e a regra aceita as duas', () => {
  for (const [t, g] of Object.entries(GLOSSARIO))
    for (const [contexto, curta] of Object.entries(g.porContexto ?? {})) {
      assert.deepEqual(siglasSemExplicacao(`Texto sobre ${t} (${curta}).`, [t]), [], t + ' ' + contexto);
      assert.equal(curtaNoContexto(t, contexto), curta);
    }
  const naFicha = renderToStaticMarkup(h(ExplicaLista, { termos: ['provisão'], contexto: 'companhia' }));
  assert.doesNotMatch(naFicha, /fundo/);
  assert.match(naFicha, /perdas esperadas/);
  assert.match(renderToStaticMarkup(h(ExplicaLista, { termos: ['provisão'] })), /fundo/);
  assert.equal(curtaNoContexto('CVM', 'companhia'), GLOSSARIO.CVM.curta);
});

test('termos das companhias: cobrados só nas rotas /itausa, e cada um com a explicação que a regra aceita', () => {
  for (const t of ['RI', 'ITR', 'DFC', 'p.p.', 'EBITDA', 'JCP', 'capex', 'BRGAAP', 'IFRS', 'ROE', 'equivalência', '3T26', '9M26',
    'valor justo', 'covenant']) {
    assert.ok(CONFERIDOS_COMPANHIAS.includes(t), t);
    assert.ok(!CONFERIDOS.includes(t), t);
  }
  assert.equal(conferidosDaRota('/itausa'), CONFERIDOS_COMPANHIAS);
  assert.equal(conferidosDaRota('/itausa/aegea?periodo=2024-12-31&direcao=z'), CONFERIDOS_COMPANHIAS);
  assert.equal(conferidosDaRota('/itausa?direcao=z'), CONFERIDOS_COMPANHIAS);
  assert.equal(conferidosDaRota('/itausaxyz'), CONFERIDOS);
  assert.equal(conferidosDaRota('/divergencias'), CONFERIDOS);
  // "p.p." como palavra: "0,73 p.p." conta, "app.pages" não
  assert.equal(primeiraOcorrencia('diferença de 0,73 p.p. no período', 'p.p.'), 18);
  assert.equal(primeiraOcorrencia('app.p.paginas', 'p.p.'), -1);
  assert.deepEqual(siglasSemExplicacao('Margem do 3T25 e do 3T26.', ['3T26']).map(f => f.sigla), ['3T26']);
  assert.deepEqual(siglasSemExplicacao('No terceiro trimestre (3T26), a margem subiu.', ['3T26']), []);
});

test('termos comuns: plural e maiúscula de início de frase contam', () => {
  assert.equal(primeiraOcorrencia('Exposições somadas', 'exposição'), 0);
  assert.equal(primeiraOcorrencia('as competências da CDA', 'competência'), 3);
  assert.deepEqual(siglasSemExplicacao('Competência 09/2026.', ['competência']).map(f => f.sigla), ['competência']);
  assert.deepEqual(siglasSemExplicacao('Competência (mês a que os números se referem) 09/2026.', ['competência']), []);
});

test('usos que não são a sigla ficam de fora: DF numa lista de estados, FII no nome de um fundo', () => {
  assert.equal(primeiraOcorrencia('Pulverizado Agro DF - GO - TO', 'DF'), -1);
  assert.equal(primeiraOcorrencia('MT - DF', 'DF'), -1);
  assert.equal(primeiraOcorrencia('GO - TO. A DF de junho', 'DF'), 11);
  assert.equal(primeiraOcorrencia('Fiagro FII Capsicum e FIAGRO-FII', 'FII'), -1);
  assert.equal(primeiraOcorrencia('Fiagro FII Capsicum; informe FII', 'FII'), 29);
});

test('glossário de /sobre: todos os termos, em ordem alfabética, com âncora e definição', () => {
  const html = renderToStaticMarkup(h(Glossario));
  for (const t of CONFERIDOS_COMPANHIAS) assert.ok(html.includes(`id="${ancora(t)}"`), t);
  const ids = [...html.matchAll(/id="([^"]+)"/g)].map(m => m[1]);
  assert.equal(ids.length, CONFERIDOS_COMPANHIAS.length);
  assert.ok(ids.indexOf(ancora('CDA')) < ids.indexOf(ancora('competência')), 'ordem sem diferenciar caixa');
  assert.ok(html.includes('<abbr title="patrimônio líquido">PL</abbr>'));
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
