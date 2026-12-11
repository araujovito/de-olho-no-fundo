import assert from 'node:assert/strict';
import test from 'node:test';
import { agroSepac, itauBa, mostrarCadeia } from './app/lookthrough-cadeia.mjs';

test('os estudos aparecem apenas na competência das duas carteiras', () => {
  assert.equal(mostrarCadeia('2026-09'), true);
  for (const valor of ['2026-06', '2026-10', '2026-09-30', undefined, null])
    assert.equal(mostrarCadeia(valor), false);
});

test('o código literal do Agrosepac identifica uma rubrica a receber, não uma posição de título', () => {
  assert.equal(agroSepac.situacao, 'rubrica-confirmada');
  assert.equal(agroSepac.classe, 'Valores a receber');
  assert.equal(agroSepac.codigo, 'CRA02300F4I');
  assert.equal(agroSepac.rubricaReais, 2395745.16);
  assert.deepEqual([agroSepac.documentoRaiz, agroSepac.documentoInvestido], [1348746, 1371584]);
  assert.notEqual(agroSepac.emissor, agroSepac.devedor);
  assert.equal(new URL(agroSepac.notaDevedora).hash, '#page=13');
});

test('Itaúba conserva candidato distinto do código ausente na carteira', () => {
  assert.equal(itauBa.situacao, 'candidato');
  assert.equal(itauBa.codigoNaCda, null);
  assert.equal(itauBa.codigoCandidato, 'CRA02300GIH');
  assert.equal(itauBa.quantidade, 70000);
  assert.equal(itauBa.seriesMesmoVencimento, 1);
  assert.notEqual(itauBa.saldoInformeReais, itauBa.posicaoReais);
  assert.deepEqual([itauBa.documentoRaiz, itauBa.documentoInvestido], [1348746, 1348748]);
  assert.equal(new URL(itauBa.termo).hash, '#page=105');
});
