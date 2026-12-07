import test from 'node:test';
import assert from 'node:assert/strict';
import { agenda90, eventosPiloto, hojeEmBrasilia } from './app/risco-agenda.mjs';

test('janela de 90 dias usa Brasília, inclui o último dia e separa pendências sem data', () => {
  const referencia = hojeEmBrasilia(new Date('2026-12-07T01:00:00Z'));
  assert.equal(referencia, '2026-12-06');
  const entradas = ['2026-12-05', '2026-12-06', '2027-03-06', '2027-03-07', '2027-02-29', null].map(data => ({ data }));
  const a = agenda90(entradas, referencia);
  assert.equal(a.ate, '2027-03-06');
  assert.deepEqual(a.naJanela.map(e => e.data), ['2026-12-06', '2027-03-06']);
  assert.deepEqual(a.datasPassadas.map(e => e.data), ['2026-12-05']);
  assert.deepEqual(a.semData.map(e => e.data), ['2027-02-29', null]);
});

test('o vencimento documentado pode passar sem mudar a situação nem atribuir o evento a Nativa MT', () => {
  const antes = agenda90(eventosPiloto, '2026-12-06');
  const depois = agenda90(eventosPiloto, '2026-12-31');
  assert.equal(antes.naJanela[0].codigo, 'CRA022008C4');
  assert.equal(antes.naJanela[0].data, '2026-12-30');
  assert.equal(antes.naJanela[0], depois.datasPassadas[0]);
  assert.equal(depois.naJanela.length, 0);
  assert.match(depois.datasPassadas[0].rotulo, /cronograma vigente não confirmado/);
  for (const e of eventosPiloto) {
    assert.equal(e.nome, 'Nativa Agrícola (GO)');
    assert.ok(e.fontes.length > 0 && e.fontes.every(f => f.url.startsWith('https://')));
  }
});
