import test from 'node:test';
import assert from 'node:assert/strict';
import { comPrazosNoRadar, CORTE_RADAR, radarCredito } from './app/risco-radar.mjs';

test('radar distingue o repasse do Lot, a amortização da Agrivale e o recebimento da Dacalda', () => {
  const casos = comPrazosNoRadar(CORTE_RADAR);
  assert.deepEqual(casos.map(c => [c.codigo, c.estado]), [
    ['CRA023006BT', 'repasse-nao-confirmado'],
    ['CRA02200BKP', 'previsto'],
    ['CRA02200AYH', 'recebimento-confirmado'],
  ]);
  assert.deepEqual(casos[0].prazos.map(p => p.data), ['2026-12-11', '2026-12-15']);
  assert.deepEqual(casos[1].prazos.map(p => p.data), ['2026-12-29']);
  assert.equal(casos[2].prazos.length, 0);
  assert.match(casos[2].limite, /não informa a data exata/);
  assert.ok(casos.every(c => c.fontes.length && c.fontes.every(f => f.url.startsWith('https://'))));
});

test('data passada só muda a leitura do prazo; não muda o estado nem altera a fonte', () => {
  const noDia = comPrazosNoRadar('2026-12-15');
  const depois = comPrazosNoRadar('2026-12-30');
  assert.deepEqual(noDia[0].prazos.map(p => p.passou), [true, false]);
  assert.ok(depois[0].prazos.every(p => p.passou));
  assert.ok(depois[1].prazos.every(p => p.passou));
  assert.deepEqual(depois.map(c => c.estado), radarCredito.map(c => c.estado));
  assert.ok(radarCredito.every(c => c.prazos.every(p => !Object.hasOwn(p, 'passou'))));
});
