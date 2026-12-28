import { test } from 'node:test';
import assert from 'node:assert/strict';
import { agruparExposicaoUF } from './app/ousado/mapa-uf.mjs';

test('um percentual faltante não vira zero, nem um total parcial vira exposição confirmada', () => {
  const r = agruparExposicaoUF([
    { regioes: ['MG'], percentualPl: 2.2 },
    { regioes: ['MG'], percentualPl: null },
    { regioes: ['PR'], percentualPl: undefined },
    { regioes: ['AL'], percentualPl: 0 },
    { regioes: ['SP'], percentualPl: 1.2 },
    { regioes: ['SP'], percentualPl: 2.3 },
  ]);
  assert.deepEqual(r.uma.get('MG'), { soma: null, n: 2, falta: 1 });
  assert.deepEqual(r.uma.get('PR'), { soma: null, n: 1, falta: 1 });
  assert.deepEqual(r.uma.get('AL'), { soma: 0, n: 1, falta: 0 });
  assert.deepEqual(r.uma.get('SP'), { soma: 3.5, n: 2, falta: 0 });
  assert.equal(r.uma.has('RJ'), false);
});

test('regiões múltiplas e ausentes ficam separadas e obedecem à mesma regra de lacunas', () => {
  const r = agruparExposicaoUF([
    { regioes: ['GO - TO'], percentualPl: 3 },
    { regioes: ['GO - TO'], percentualPl: '1' },
    { regioes: ['Diversas'], percentualPl: 2 },
    { regioes: [], percentualPl: 0 },
    { percentualPl: -1 },
  ]);
  assert.equal(r.uma.size, 0);
  assert.deepEqual(r.varias.get('GO - TO'), { soma: null, n: 2, falta: 1 });
  assert.deepEqual(r.varias.get('Diversas'), { soma: 2, n: 1, falta: 0 });
  assert.deepEqual(r.semUf, { soma: null, n: 2, falta: 1 });
  assert.deepEqual(agruparExposicaoUF([]).semUf, { soma: null, n: 0, falta: 0 });
});
