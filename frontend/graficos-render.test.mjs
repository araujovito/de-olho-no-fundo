import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import {
  ComparadorRastreabilidade, DecomposicaoPl, DevedoresMaiores, Divergencias, LinhaDoTempoDevedor, OQueMudou, SerieLonga,
  Sparkline, EscalaDaSparkline, decomposicaoDoLookThrough, devedoresDaExposicao, divergenciasDeValor, linhaDoTempo,
} from './app/graficos/index.mjs';

const amostra = nome => JSON.parse(readFileSync(new URL('./scripts/amostras/' + nome + '.json', import.meta.url), 'utf8'));
const TRIMESTRES = ['2025-12', '2026-03', '2026-06', '2026-09'];
const fonte = h('p', { className: 'linha-de-fonte' }, 'Fonte de teste');

const graficos = {
  decomposicao: h(DecomposicaoPl, { titulo: 'Como o PL se divide', fonte,
    competencias: TRIMESTRES.map(c => decomposicaoDoLookThrough(amostra('lookthrough-devedores-' + c))) }),
  devedores: h(DevedoresMaiores, { titulo: '10 maiores devedores', competencia: '2026-09', fonte,
    itens: devedoresDaExposicao(amostra('exposicao-2026-09'), amostra('divergencias-2026-09')) }),
  mudou: h(OQueMudou, { titulo: 'O que mudou', fonte,
    antes: { competencia: '2026-06', itens: devedoresDaExposicao(amostra('exposicao-2026-06')) },
    depois: { competencia: '2026-09', itens: devedoresDaExposicao(amostra('exposicao-2026-09')) } }),
  linhadotempo: h(LinhaDoTempoDevedor, { ...linhaDoTempo(amostra('linha-do-tempo-hohl')), titulo: 'Hohl mês a mês', fonte }),
  divergencias: h(Divergencias, { titulo: 'Relatório × CDA', competencia: '2026-09', plMilhoes: 1645.13, fonte,
    itens: divergenciasDeValor(amostra('divergencias-2026-09')) }),
  comparador: h(ComparadorRastreabilidade, { titulo: 'Rastreável', fonte, ...amostra('comparador') }),
  serielonga: h(SerieLonga, { titulo: 'PL e cota', serie: amostra('serie-longa'), fonte }),
};

for (const [nome, el] of Object.entries(graficos)) {
  test(`${nome}: figura com title, desc, duas versões, tabela equivalente e linha de fonte`, () => {
    const html = renderToStaticMarkup(el);
    assert.match(html, /^<figure class="gf"/);
    const svgs = html.match(/<svg [^>]*>/g) ?? [];
    assert.equal(svgs.length, 2, 'versão larga e compacta');
    for (const svg of svgs) {
      assert.match(svg, /role="img"/);
      const [, t, d] = svg.match(/aria-labelledby="([^" ]+) ([^"]+)"/);
      assert.match(html, new RegExp(`<title id="${t}">[^<]+</title>`));
      assert.match(html, new RegExp(`<desc id="${d}">[^<]{20,}</desc>`));
    }
    assert.equal(new Set(svgs.map(s => s.match(/aria-labelledby="([^"]+)"/)[1])).size, 2, 'ids diferentes nas duas versões');
    assert.match(html, /<details><summary>Ver os números em tabela<\/summary>/);
    assert.match(html, /<div class="table-wrap" tabindex="0" role="region" aria-label="[^"]+"><table class="densa"><caption>[^<]+<\/caption><thead><tr><th scope="col"/);
    assert.match(html, /<th scope="row" class="fixa">/);
    assert.match(html, /<p class="linha-de-fonte">Fonte de teste<\/p><\/figure>$/);
  });

  test(`${nome}: sem cor fixa, sem animação e sem vermelho/verde`, () => {
    const html = renderToStaticMarkup(el);
    assert.doesNotMatch(html, /#[0-9a-fA-F]{3,8}\b(?![-\w])/, 'cor só por variável CSS');
    assert.doesNotMatch(html, /rgb\(|hsl\(|\b(red|green|crimson|tomato)\b/i);
    assert.doesNotMatch(html, /animation|transition|@keyframes|<animate/i);
    assert.doesNotMatch(html, /gradient|filter=|drop-shadow|box-shadow/i);
    const variaveis = new Set(html.match(/var\(--[a-z0-9-]+\)/g));
    const permitidas = ['--cor-superficie', '--cor-texto', '--cor-texto-2', '--cor-filete', '--cor-dado-1', '--cor-dado-2', '--cor-neutro',
      '--cor-dado-fundo', '--cor-marca', '--fonte-sans', '--fonte-mono', '--tam-12', '--tam-13', '--tam-15'];
    for (const v of variaveis) assert.ok(permitidas.includes(v.slice(4, -1)), `variável fora da lista: ${v}`);
  });
}

test('decomposição: a tabela fecha cada competência em 100,00% com o PL, e a hachura tem o nome escrito', () => {
  const html = renderToStaticMarkup(graficos.decomposicao);
  assert.match(html, /<th scope="row" class="fixa">Soma \(PL\)<\/th><td class="numero">1\.649,33<\/td><td class="numero">100,00%<\/td>/);
  assert.match(html, /<td class="numero">1\.645,13<\/td><td class="numero">100,00%<\/td><\/tr><\/tbody>/);
  assert.match(html, /hachura: não detalhado/);
  assert.match(html, /<desc[^>]*>[^<]*As partes somam exatamente o PL\./);
  assert.match(html, /versão 1 do cálculo/);
  assert.doesNotMatch(html, /não somam o PL/);
});

test('decomposição na home (só o painel A): mede em % do PL e a ponta da barra leva um número só', () => {
  const html = renderToStaticMarkup(h(DecomposicaoPl, { titulo: 'X', painelB: false,
    competencias: [decomposicaoDoLookThrough(amostra('lookthrough-devedores-2026-09'))] }));
  assert.match(html, />Em % do PL · 09\/2026</);
  assert.match(html, />53,98%</);
  assert.doesNotMatch(html, /mi · /, 'sem "R$ … mi · …%" na ponta');
  assert.match(html, /<td class="numero">888,0[0-9]<\/td>/, 'o R$ continua na tabela');
  assert.match(html, /R\$ 888,0[0-9] mi/, 'e na dica');
});

test('decomposição: partes que não fecham com o PL viram aviso, não uma barra 100% silenciosa', () => {
  const html = renderToStaticMarkup(h(DecomposicaoPl, { titulo: 'X', competencias: [{ competencia: '2026-09', patrimonioLiquido: 100e6,
    partes: [{ chave: 'diretaPorDevedor', nome: 'A', valor: 60e6 }, { chave: 'naoDetalhada', nome: 'B', valor: 30e6 }] }] }));
  assert.match(html, /as partes somam R\$ 90,00 mi e o PL é R\$ 100,00 mi/);
  assert.match(html, /As partes não somam o PL\./);
  assert.match(html, /data-marca="diferencaNaoConciliada"/);
  assert.match(html, /Diferença não conciliada<\/th><td class="numero">10,00<\/td><td class="numero">10,00%<\/td>/);
  assert.match(html, /Soma das partes informadas<\/th><td class="numero">90,00<\/td><td class="numero">90,00%<\/td>/);
  assert.match(html, /60,00%/);
  assert.doesNotMatch(html, /66,67%/);
});

test('decomposição: acima do PL mantém os números e não desenha composição', () => {
  const html = renderToStaticMarkup(h(DecomposicaoPl, { titulo: 'X', competencias: [{ competencia: '2026-09',
    patrimonioLiquido: 100e6, partes: [{ chave: 'diretaPorDevedor', nome: 'A', valor: 110e6 }] }] }));
  assert.match(html, /Composição não desenhada/);
  assert.match(html, /110,00%/);
  assert.doesNotMatch(html, /data-marca="diretaPorDevedor"/);
});

test('devedores: barras do zero, %PL na ponta, divergência em palavra e confiança média como textura', () => {
  const html = renderToStaticMarkup(graficos.devedores);
  assert.equal((html.match(/data-marca="devedor"/g) ?? []).length, 20, '10 barras em cada versão');
  assert.match(html, />5,0%</);
  assert.match(html, />divergência</);
  assert.match(html, /fill="url\(#devedores-[^)]+-m\)"/);
  assert.match(html, /ligação CDA × relatório de confiança média/);
  // toda barra começa no mesmo x (o zero da escala)
  const inicios = new Set([...html.matchAll(/<path d="M([\d.]+) [\d.]+H[^"]*" fill="[^"]*" data-marca="devedor"/g)].map(m => m[1]));
  assert.equal(inicios.size, 2, 'um zero por versão');
});

test('linha do tempo: o mês sem relatório é faixa rotulada e a linha não desce a zero', () => {
  const html = renderToStaticMarkup(graficos.linhadotempo);
  assert.equal((html.match(/data-marca="serie"/g) ?? []).length, 4, 'dois trechos em cada versão');
  assert.match(html, /sem relatório aceito/);
  assert.match(html, /data-marca="lacuna"/);
  assert.match(html, /<td>sem relatório aceito: [^<]+<\/td>/);
});

test('o que mudou: entradas e saídas escritas, sem ponto no lado que falta', () => {
  const html = renderToStaticMarkup(graficos.mudou);
  assert.match(html, /· entrou/);
  assert.match(html, /saiu/);
  assert.match(html, /<td class="numero">não consta<\/td>/);
  // duas séries (azul com par, laranja sem par): legenda com chave em traço nas duas versões
  assert.equal((html.match(/>nos dois trimestres</g) ?? []).length, 2);
  assert.equal((html.match(/>só num deles \(entrou ou saiu\)</g) ?? []).length, 2);
});

test('divergências: os dois lados com formas diferentes e a fonte de cada um', () => {
  const html = renderToStaticMarkup(graficos.divergencias);
  assert.match(html, /data-marca="relatorio"/);
  assert.match(html, /data-marca="cda"/);
  assert.match(html, /<td>CDA, doc\. 1348746, LISTA_ATIV\/COTAS\[9\]<\/td>/);
  assert.match(html, /diferença de R\$ 3,39 mi/);
  assert.match(html, /nenhum é tratado como o certo/);
});

test('comparador e série longa: mesma escala, faltas escritas, troca de regime anotada', () => {
  const comp = renderToStaticMarkup(graficos.comparador);
  assert.match(comp, /leitura recusada/);
  assert.match(comp, /mesma escala nos 3 painéis/);
  const serie = renderToStaticMarkup(graficos.serielonga);
  assert.match(serie, /jun\/2025: informe FII → informe Fiagro/);
  assert.match(serie, /cota declarada = PL/);
  assert.match(serie, /não há eixo duplo/);
});

test('sparkline: tamanho de palavra, texto alternativo com a falta e escala declarada', () => {
  const html = renderToStaticMarkup(h(Sparkline, { rotulo: 'Hohl', escala: { min: 0, max: 5 },
    pontos: [{ competencia: '2026-03', valor: 4.3 }, { competencia: '2026-06', valor: null }, { competencia: '2026-09', valor: 3.8 }] }));
  assert.match(html, /^<svg class="gf-spark" viewBox="0 0 96 24" width="96" height="24" role="img"/);
  assert.match(html, /aria-label="Hohl: 03\/2026 4,3%; 06\/2026 sem número; 09\/2026 3,8%\. Escala de 0% a 5%\."/);
  assert.doesNotMatch(html, /<path/, 'pontos isolados entre lacunas não viram linha');
  assert.equal(renderToStaticMarkup(h(Sparkline, { pontos: [{ valor: 1 }], escala: null })), '');
  assert.match(renderToStaticMarkup(h(EscalaDaSparkline, { escala: { min: 0, max: 5 }, competencias: ['2025-12', '2026-09'] })),
    /Escala de 0% a 5% do PL, igual em todas as linhas · 12\/2025 a 09\/2026/);
});

test('sem dado, nenhum gráfico desenha nada', () => {
  for (const C of [DecomposicaoPl, DevedoresMaiores, Divergencias, LinhaDoTempoDevedor, SerieLonga])
    assert.equal(renderToStaticMarkup(h(C, { titulo: 'X' })), '');
  assert.equal(renderToStaticMarkup(h(OQueMudou, { titulo: 'X', antes: { itens: [] }, depois: { itens: [] } })), '');
  assert.equal(renderToStaticMarkup(h(ComparadorRastreabilidade, { titulo: 'X', fundos: [], competencias: [] })), '');
});

test('comparador: crédito ausente não vira coluna de crédito zero', () => {
  const competencias = [{ competencia: '2026-09', comparavel: true,
    fundos: [{ ticker: 'AAAA11', percentualDoPl: 70, percentualCreditoDoPl: null, situacao: 'INFORMADO' }] }];
  const html = renderToStaticMarkup(h(ComparadorRastreabilidade, { titulo: 'X', fundos: [{ ticker: 'AAAA11' }], competencias }));
  assert.match(html, /data-marca="sem-divisao"/);
  assert.doesNotMatch(html, /data-marca="credito"/);
  assert.doesNotMatch(html, /data-marca="cotas"/);
  assert.match(html, /crédito não informado/);
  assert.match(html, /divisão entre crédito e cotas/);
});
