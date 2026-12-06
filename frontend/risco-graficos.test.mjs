import test from 'node:test';
import assert from 'node:assert/strict';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { ConcentracaoCenario, barrasDoCenario } from './app/risco/ConcentracaoCenario.mjs';
import { cenarios, posicoesDoCenario } from './app/risco-cenarios.mjs';

test('concentração por cenário: % do PL do maior para o menor, lacuna contada e nunca desenhada como zero', () => {
  const { barras, semValor } = barrasDoCenario([{ nome: 'B', pl: 0.5 }, { nome: 'A', pl: 2.4 }, { nome: 'C', pl: null }]);
  assert.deepEqual(barras.map(p => p.nome), ['A', 'B']);
  assert.equal(semValor, 1);
  assert.equal(barrasDoCenario(undefined).barras.length, 0);
});

test('a figura usa os componentes comuns, só cores por variável, tabela equivalente e nenhum total', () => {
  for (const c of cenarios) {
    const posicoes = posicoesDoCenario(c);
    const html = renderToStaticMarkup(h(ConcentracaoCenario, { titulo: c.titulo, posicoes, competencia: '2026-10', maximo: 2.9 }));
    assert.match(html, /<figure class="gf"/);
    assert.match(html, /role="img"/);
    assert.match(html, /<table/);
    assert.match(html, /fill="var\(--cor-dado-1\)"/);
    assert.doesNotMatch(html, /fill="#|stroke="#|rgb\(/);
    assert.doesNotMatch(html, /[Ss]oma|[Tt]otal/);
    assert.match(html, /não é probabilidade|Não é probabilidade/);
    for (const p of posicoes) assert.ok(html.includes(p.nome));
    // camada de dica: um alvo por posição desenhada, em cada uma das duas versões do SVG (larga e compacta)
    const desenhadas = posicoes.filter(p => Number.isFinite(p.pl)).length;
    assert.match(html, /data-dicas=""/);
    assert.equal((html.match(/class="gf-alvo"/g) ?? []).length, 2 * desenhadas);
    assert.match(html, /data-dica-linhas="[^"]*impacto potencial/);
    assert.doesNotMatch(html, /<title>[^<]*do PL,/);
  }
  assert.equal(renderToStaticMarkup(h(ConcentracaoCenario, { titulo: 'x', posicoes: [], competencia: '2026-10' })), '');
});
