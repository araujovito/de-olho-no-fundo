import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { BARRAS, ico, png, raster, svg } from './scripts/icones.mjs';

test('ícone: barras em pixel inteiro nos três tamanhos, ICO com três PNG e o SVG igual ao gravado', () => {
  for (const lado of [16, 32, 48]) assert.equal(raster(lado).length, lado * lado * 4);
  assert.throws(() => raster(20), /fora da grade/);
  const p = png(16);
  assert.equal(p.subarray(1, 4).toString(), 'PNG');
  const i = ico();
  assert.deepEqual([i.readUInt16LE(2), i.readUInt16LE(4)], [1, 3]);
  assert.equal(readFileSync(new URL('./app/icon.svg', import.meta.url), 'utf8'), svg());
  assert.deepEqual(readFileSync(new URL('./app/favicon.ico', import.meta.url)), i);
  assert.ok(BARRAS.every(([, , w], k) => k === 0 || w < BARRAS[k - 1][2]), 'barras em ordem decrescente');
});
