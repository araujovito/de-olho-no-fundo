import { test } from 'node:test';
import assert from 'node:assert/strict';
import { NUMEROS, valorEn } from './app/case.mjs';

test('página de case: cada número tem as duas línguas e o mesmo valor', () => {
  for (const n of NUMEROS) {
    assert.ok(n.pt && n.en && n.detalhePt && n.detalheEn, n.pt);
    assert.match(n.valor, /^\d+(,\d)?%?$/);
  }
  assert.equal(valorEn('54,0%'), '54.0%');
  assert.equal(valorEn('455'), '455');
});
