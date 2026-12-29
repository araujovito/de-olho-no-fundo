import test from 'node:test';
import assert from 'node:assert/strict';
import { comPrazosNoRadar, CORTE_RADAR, radarCredito } from './app/risco-radar.mjs';

test('radar distingue o repasse do Lot, a amortização da Agrivale e o recebimento da Dacalda', () => {
  const casos = comPrazosNoRadar(CORTE_RADAR);
  assert.deepEqual(casos.map(c => [c.codigo, c.estado]), [
    ['CRA023006BT', 'repasse-nao-realizado'],
    ['CRA02200BKP', 'previsto'],
    ['CRA02200AYH', 'recebimento-confirmado'],
    ['CRA021005L2', 'evento-iniciado'],
  ]);
  assert.equal(casos[0].prazos.length, 0);
  assert.match(casos[0].fontes[0].url, /id=1414580#page=1$/);
  assert.match(casos[0].limite, /mesma parcela renegociada/);
  assert.match(casos[0].limite, /perda definitiva/);
  assert.deepEqual(casos[1].prazos.map(p => p.data), ['2026-12-29']);
  assert.equal(casos[2].prazos.length, 0);
  assert.match(casos[2].limite, /não informa a data exata/);
  assert.ok(casos.every(c => c.fontes.length && c.fontes.every(f => f.url.startsWith('https://'))));
});

test('data passada só muda a leitura do prazo; não muda o estado nem altera a fonte', () => {
  const noDia = comPrazosNoRadar('2026-12-29');
  const depois = comPrazosNoRadar('2026-12-30');
  assert.deepEqual(noDia[1].prazos.map(p => p.passou), [false]);
  assert.ok(depois[1].prazos.every(p => p.passou));
  assert.deepEqual(depois.map(c => c.estado), radarCredito.map(c => c.estado));
  assert.ok(radarCredito.every(c => c.prazos.every(p => !Object.hasOwn(p, 'passou'))));
});

test('radar da Cocari mantém o evento iniciado sem concluir recebimento nem novo atraso', () => {
  const c = comPrazosNoRadar('2027-01-10').find(x => x.id === 'cocari');
  assert.equal(c.estado, 'evento-iniciado');
  assert.match(c.rotulo, /liquidação não confirmada/);
  assert.match(c.evento, /23\/12\/2026.*17\/12.*Iniciado/);
  assert.match(c.limite, /posição de dezembro e o recebimento pelo fundo permanecem sem confirmação/);
  assert.equal(c.prazos.length, 0);
  assert.equal(c.fontes[0].url, 'https://app.opea.com.br/pt/emissoes/CRA021005L2');
});
