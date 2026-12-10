import test from 'node:test';
import assert from 'node:assert/strict';
import { cenarios, posicoesDoCenario } from './app/risco-cenarios.mjs';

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
