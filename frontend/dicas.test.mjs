// Camada de dica (valor no hover e no foco): o que dá para conferir sem navegador. Os gráficos saem do servidor com
// os data-atributos; aqui se confere que cada gráfico os tem, com os números certos e as áreas de acerto do tamanho
// mínimo, e as funções puras de graficos/dicas.mjs (leitura das linhas, ordem do teclado, posição da caixa).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import {
  ComparadorRastreabilidade, DecomposicaoPl, DevedoresMaiores, Divergencias, LinhaDoTempoDevedor, OQueMudou, SerieLonga,
  Sparkline, decomposicaoDoLookThrough, devedoresDaExposicao, divergenciasDeValor, linhaDoTempo,
} from './app/graficos/index.mjs';
import { gruposEmOrdem, lerLinhas, posicionar, proximoIndice, textoCorrido } from './app/graficos/dicas.mjs';

const amostra = nome => JSON.parse(readFileSync(new URL('./scripts/amostras/' + nome + '.json', import.meta.url), 'utf8'));
const TRIMESTRES = ['2025-12', '2026-03', '2026-06', '2026-09'];

const desescapar = s => s.replaceAll('&quot;', '"').replaceAll('&#x27;', "'").replaceAll('&lt;', '<').replaceAll('&gt;', '>')
  .replaceAll('&amp;', '&');
const atributos = tag => Object.fromEntries([...tag.matchAll(/([a-zA-Z-]+)="([^"]*)"/g)].map(([, k, v]) => [k, desescapar(v)]));

/** Por versão (svg): os alvos, com título, linhas e retângulo; as marcas e a mira de cada grupo. */
function lerSvgs(html) {
  return (html.match(/<svg[\s\S]*?<\/svg>/g) ?? []).map(svg => {
    const raiz = atributos(svg.match(/^<svg[^>]*>/)[0]);
    const tags = [...svg.matchAll(/<(rect|path|line|circle)\b[^>]*>/g)].map(m => ({ tipo: m[1], ...atributos(m[0]) }));
    const alvos = tags.filter(t => (t.class ?? '').split(' ').includes('gf-alvo')).map(t => ({ ...t,
      linhas: lerLinhas(t['data-dica-linhas']), largura: Number(t.width), altura: Number(t.height) }));
    return { raiz, tags, alvos, grupos: gruposEmOrdem(alvos.map(a => a['data-dica-grupo'])) };
  });
}

const graficos = {
  decomposicao: h(DecomposicaoPl, { titulo: 'PL',
    competencias: TRIMESTRES.map(c => decomposicaoDoLookThrough(amostra('lookthrough-devedores-' + c))) }),
  devedores: h(DevedoresMaiores, { titulo: 'Devedores', competencia: '2026-09',
    itens: devedoresDaExposicao(amostra('exposicao-2026-09'), amostra('divergencias-2026-09')) }),
  mudou: h(OQueMudou, { titulo: 'Mudou',
    antes: { competencia: '2026-06', itens: devedoresDaExposicao(amostra('exposicao-2026-06')) },
    depois: { competencia: '2026-09', itens: devedoresDaExposicao(amostra('exposicao-2026-09')) } }),
  linhadotempo: h(LinhaDoTempoDevedor, { ...linhaDoTempo(amostra('linha-do-tempo-hohl')), titulo: 'Hohl' }),
  divergencias: h(Divergencias, { titulo: 'Relatório × CDA', competencia: '2026-09', plMilhoes: 1645.13,
    itens: divergenciasDeValor(amostra('divergencias-2026-09')) }),
  comparador: h(ComparadorRastreabilidade, { titulo: 'Rastreável', ...amostra('comparador') }),
  serielonga: h(SerieLonga, { titulo: 'PL e cota', serie: amostra('serie-longa') }),
  sparkline: h(Sparkline, { rotulo: 'Hohl', escala: { min: 0, max: 5 },
    pontos: [{ competencia: '2025-12', valor: 4.4 }, { competencia: '2026-03', valor: 4.2 },
      { competencia: '2026-06', valor: null }, { competencia: '2026-09', valor: 3.8 }] }),
};

for (const [nome, el] of Object.entries(graficos)) {
  test(`${nome}: cada versão tem foco de teclado, alvos com dica e grupos ligados às marcas`, () => {
    const html = renderToStaticMarkup(el);
    const svgs = lerSvgs(html);
    assert.ok(svgs.length >= 1);
    for (const { raiz, tags, alvos, grupos } of svgs) {
      assert.equal(raiz.tabindex, '0', 'um ponto de parada do Tab por gráfico');
      assert.equal(raiz['data-dicas'], '');
      assert.ok(alvos.length > 0, 'há alvos');
      for (const a of alvos) {
        assert.ok(a['data-dica-titulo'], 'título da dica');
        assert.ok(a.linhas.length > 0 && a.linhas.every(l => l.valor !== ''), 'linhas com valor');
        assert.equal(a.fill, 'none', 'área de acerto transparente');
        assert.equal(a['pointer-events'], 'all');
        assert.ok(a.altura >= 17, `altura de acerto ${a.altura}`);
      }
      // toda marca ou mira com grupo tem um alvo com esse grupo
      for (const t of tags.filter(t => t['data-dica-grupo'])) assert.ok(grupos.includes(t['data-dica-grupo']), t['data-dica-grupo']);
      // a mira nasce escondida e não pega o ponteiro: sem JS, o gráfico fica como antes
      for (const t of tags.filter(t => (t.class ?? '').includes('gf-mira'))) {
        assert.equal(t.visibility, 'hidden');
        assert.equal(t['pointer-events'], 'none');
      }
    }
    // o title nativo das marcas saiu: a dica é a mesma no hover e no foco, e não duas caixas diferentes
    assert.doesNotMatch(html.replace(/<title id="[^"]+">[^<]*<\/title>/g, ''), /<title>/);
  });
}

test('devedores: uma dica por devedor, na ordem das barras, com %PL em destaque e R$ em seguida', () => {
  const [larga, compacta] = lerSvgs(renderToStaticMarkup(graficos.devedores));
  assert.equal(larga.grupos.length, 10);
  assert.equal(compacta.grupos.length, 10);
  for (const a of larga.alvos) assert.ok(a.altura >= 24 && a.largura >= 24, 'a linha inteira, ≥ 24 px');
  const primeiro = larga.alvos[0];
  assert.equal(primeiro.linhas[0].rotulo, 'do PL');
  assert.match(primeiro.linhas[0].valor, /^\d+,\d%$/);
  assert.match(primeiro.linhas[1].valor, /^R\$ [\d.]+,\d mi$/);
  assert.ok(larga.alvos.some(a => a.linhas.some(l => l.valor === 'divergência' && /^entre relatório e CDA: /.test(l.rotulo))));
  // a barra de cada grupo é marcada para se destacar
  assert.equal(larga.tags.filter(t => t['data-marca'] === 'devedor' && t['data-dica-grupo']).length, 10);
});

test('decomposição: painel A por parte e painel B por segmento, que não invadem o vizinho', () => {
  const [larga] = lerSvgs(renderToStaticMarkup(graficos.decomposicao));
  const a = larga.alvos.filter(x => x['data-dica-grupo'].startsWith('a'));
  assert.equal(a.length, 5, 'as cinco partes em R$');
  assert.match(a[0]['data-dica-titulo'], /^Direta, com devedor · 09\/2026$/);
  assert.deepEqual(a[0].linhas.map(l => l.rotulo), ['', 'do PL']);
  const b = larga.alvos.filter(x => x['data-dica-grupo'].startsWith('b0-'));
  assert.ok(b.length >= 3);
  for (let i = 1; i < b.length; i++)
    assert.ok(Math.abs(Number(b[i].x) - (Number(b[i - 1].x) + b[i - 1].largura)) < 1e-6, 'segmentos ladrilham a barra');
  assert.match(b[0]['data-dica-titulo'], /· 12\/2025 · v1$/);
});

test('linha do tempo: uma coluna por mês ladrilhando o eixo, com a mira no mês e a situação do mês sem valor', () => {
  const [larga] = lerSvgs(renderToStaticMarkup(graficos.linhadotempo));
  const meses = larga.alvos;
  for (let i = 1; i < meses.length; i++)
    assert.ok(Math.abs(Number(meses[i].x) - (Number(meses[i - 1].x) + meses[i - 1].largura)) < 1e-6, 'sem buraco entre meses');
  const semRelatorio = meses.find(m => m.linhas[0].valor === 'sem relatório aceito');
  assert.ok(semRelatorio, 'o mês sem relatório tem dica com a situação');
  const grupo = semRelatorio['data-dica-grupo'];
  const mira = larga.tags.filter(t => t['data-dica-grupo'] === grupo);
  assert.deepEqual(mira.map(t => t.tipo).sort(), ['line', 'rect'], 'fio da mira, sem ponto (não há valor)');
  const comValor = meses.find(m => m.linhas[0].rotulo === 'do PL');
  assert.ok(larga.tags.some(t => t.tipo === 'circle' && t['data-dica-grupo'] === comValor['data-dica-grupo']), 'ponto da mira');
});

test('série longa: uma faixa por mês cobrindo os dois painéis, com PL e cota do informe do mês', () => {
  const [larga] = lerSvgs(renderToStaticMarkup(graficos.serielonga));
  const serie = amostra('serie-longa').serie;
  assert.ok(larga.alvos.length >= serie.length);
  const jun25 = larga.alvos.find(a => a['data-dica-titulo'] === '06/2025');
  assert.ok(jun25.linhas.some(l => l.rotulo === 'PL, informe mensal Fiagro'));
  assert.ok(jun25.linhas.some(l => l.valor === 'cota declarada = PL'), 'a cota incoerente é dita, não desenhada');
  const fios = larga.tags.filter(t => t.tipo === 'line' && t['data-dica-grupo'] === jun25['data-dica-grupo']);
  assert.equal(fios.length, 2, 'o fio da mira cruza os dois painéis');
});

test('divergências: os dois lados com a chave da série e a diferença, sem escolher lado', () => {
  const [larga] = lerSvgs(renderToStaticMarkup(graficos.divergencias));
  const linhas = larga.alvos[0].linhas;
  assert.equal(linhas[0].cor, 'var(--cor-dado-2)');
  assert.match(linhas[0].rotulo, /^Relatório Gerencial, /);
  assert.equal(linhas[1].cor, 'var(--cor-dado-1)');
  assert.match(linhas[1].rotulo, /^CDA, /);
  assert.match(linhas[2].valor, /^R\$ [\d.]+,\d\d mi$/);
  assert.match(linhas[2].rotulo, /^de diferença \([\d,]+ p\.p\. do PL\)$/);
});

test('comparador: cada competência de cada fundo, com crédito e cotas na cor da série e a falta escrita', () => {
  const [larga] = lerSvgs(renderToStaticMarkup(graficos.comparador));
  const { fundos, competencias } = amostra('comparador');
  assert.equal(larga.grupos.length, fundos.length * competencias.length);
  const comNumero = larga.alvos.find(a => a.linhas.length === 3);
  assert.deepEqual(comNumero.linhas.map(l => l.cor), [null, 'var(--cor-dado-1)', 'var(--cor-dado-2)']);
  assert.ok(larga.alvos.some(a => a.linhas[0].valor === 'leitura recusada'));
});

test('o que mudou: um grupo por devedor, alvos de 24 px nos pontos e quem entrou dito como tal', () => {
  const [larga] = lerSvgs(renderToStaticMarkup(graficos.mudou));
  const pontos = larga.alvos.filter(a => a.largura === 24 && a.altura === 24);
  assert.ok(pontos.length >= larga.grupos.length, 'pelo menos um ponto por devedor');
  const entrou = larga.alvos.find(a => a.linhas[2].valor === 'entrou');
  assert.equal(entrou.linhas[0].valor, 'não consta');
  assert.deepEqual(larga.grupos, larga.grupos.map((_, i) => 'm' + i), 'ordem do teclado = ordem das linhas');
});

test('sparkline: uma faixa por trimestre ladrilhando os 96 px e "sem número" onde falta', () => {
  const [svg] = lerSvgs(renderToStaticMarkup(graficos.sparkline));
  assert.ok(Math.abs(svg.alvos.reduce((s, a) => s + a.largura, 0) - 96) < 1e-6, 'ladrilham os 96 px');
  // as do meio passam de 24 px; as das pontas vão da borda ao meio do caminho (18,7 px), e a célula da tabela em volta
  // não tem outro alvo que as dispute
  assert.ok(svg.alvos.slice(1, -1).every(a => a.largura >= 24));
  assert.ok(svg.alvos.every(a => a.altura >= 24));
  assert.deepEqual(svg.alvos.map(a => a.linhas[0].valor), ['4,4%', '4,2%', 'sem número', '3,8%']);
  assert.equal(svg.alvos[0]['data-dica-titulo'], 'Hohl · 12/2025');
});

test('lerLinhas: aceita só o formato esperado e só cor de token', () => {
  assert.deepEqual(lerLinhas('[["5,0%","do PL"],["R$ 1 mi","",  "var(--cor-dado-1)"]]'),
    [{ valor: '5,0%', rotulo: 'do PL', cor: null }, { valor: 'R$ 1 mi', rotulo: '', cor: 'var(--cor-dado-1)' }]);
  assert.deepEqual(lerLinhas('[["x","y","red;background:url(x)"]]'), [{ valor: 'x', rotulo: 'y', cor: null }]);
  assert.deepEqual(lerLinhas('não é json'), []);
  assert.deepEqual(lerLinhas('{"a":1}'), []);
  assert.deepEqual(lerLinhas('[[1,"y"],"solto"]'), []);
  assert.deepEqual(lerLinhas(null), []);
});

test('teclado: setas andam um alvo, Home e End vão às pontas, e não dá a volta', () => {
  assert.equal(proximoIndice(0, 'ArrowRight', 3), 1);
  assert.equal(proximoIndice(2, 'ArrowRight', 3), 2);
  assert.equal(proximoIndice(0, 'ArrowLeft', 3), 0);
  assert.equal(proximoIndice(1, 'ArrowUp', 3), 0);
  assert.equal(proximoIndice(1, 'ArrowDown', 3), 2);
  assert.equal(proximoIndice(1, 'Home', 3), 0);
  assert.equal(proximoIndice(0, 'End', 3), 2);
  assert.equal(proximoIndice(undefined, 'ArrowRight', 3), 1);
  assert.equal(proximoIndice(0, 'Enter', 3), null);
  assert.equal(proximoIndice(0, 'ArrowRight', 0), null);
  assert.deepEqual(gruposEmOrdem(['m1', 'm1', 'm0', '', null, 'm1']), ['m1', 'm0']);
});

test('posição da caixa: ao lado da âncora, vira para o outro lado na borda e nunca sai da janela', () => {
  const janela = { largura: 390, altura: 800 };
  const caixa = { largura: 200, altura: 60 };
  assert.deepEqual(posicionar({ ancora: { left: 50, right: 50, top: 100, bottom: 100 }, caixa, janela }), { left: 62, top: 100 });
  assert.deepEqual(posicionar({ ancora: { left: 300, right: 300, top: 100, bottom: 100 }, caixa, janela }), { left: 88, top: 100 });
  // âncora larga (a linha inteira de uma barra no celular): vai para baixo
  const larga = posicionar({ ancora: { left: 0, right: 390, top: 100, bottom: 130 }, caixa, janela });
  assert.deepEqual(larga, { left: 6, top: 142 });
  // perto do pé da janela: a caixa sobe para caber
  const pe = posicionar({ ancora: { left: 50, right: 50, top: 790, bottom: 790 }, caixa, janela });
  assert.ok(pe.top + caixa.altura <= janela.altura);
});

test('texto para leitor de tela: título e cada linha, valor antes do rótulo', () => {
  assert.equal(textoCorrido('Hohl', [{ valor: '5,0%', rotulo: 'do PL' }, { valor: 'R$ 82,3 mi', rotulo: '' }]),
    'Hohl: 5,0% do PL; R$ 82,3 mi');
});
