import test from 'node:test';
import assert from 'node:assert/strict';
import { cenarios, mercado, posicoesDoCenario, variacao } from './app/risco-cenarios.mjs';

test('os cenários ordenam exposição no fundo, preservam origem e não duplicam posição na própria tabela', () => {
  assert.equal(cenarios.length, 4);
  const vistos = new Map();
  for (const c of cenarios) {
    assert.ok(c.fontes.length >= 2);
    const linhas = posicoesDoCenario(c);
    assert.equal(new Set(linhas.map(p => p.id)).size, linhas.length);
    assert.deepEqual(linhas.map(p => p.valor), linhas.map(p => p.valor).sort((a, b) => b - a));
    for (const p of linhas) {
      assert.match(p.fonte, /id=1385016#page=11$/);
      assert.ok(p.nota);
      if (vistos.has(p.id)) assert.equal(p.valor, vistos.get(p.id));
      vistos.set(p.id, p.valor);
    }
  }
  assert.equal(vistos.size, 9);
  assert.equal(posicoesDoCenario(cenarios[0])[0].id, 'lermen');
});

test('indicadores de outubro e novembro são comparáveis; ausência não vira zero', () => {
  const ureia = mercado.series.find(s => s.nome === 'Ureia');
  assert.equal(variacao(ureia.anterior, ureia.recente).toFixed(1), '-1.3');
  assert.equal(variacao(0, 12), null);
  assert.equal(variacao(12, null), null);
  assert.equal(variacao(12, 12), 0);
  // Valores e páginas conferidos na Pink Sheet de 02/12/2026.
  assert.deepEqual(mercado.series.map(s => [s.anterior, s.recente, s.pagina]),
    [[420.0, 414.4, 2], [803.1, 779.8, 2], [125.0, 95.3, 1]]);
  assert.doesNotMatch(mercado.fonte, /#page=/);
});
