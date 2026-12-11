import assert from 'node:assert/strict';
import test from 'node:test';
import { agroSepac, contextoCotaItauba, itauBa, mostrarCadeia } from './app/lookthrough-cadeia.mjs';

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

test('Caixa na carta de novembro é rótulo, não tipo do ativo ou identificação da série', () => {
  const c = contextoCotaItauba;
  assert.equal(c.data, '2026-11-30');
  assert.equal(c.rotuloNaCarta, 'Caixa Fiagro Itaúba');
  assert.equal(c.instrumento, 'cota de Fiagro fechado');
  assert.deepEqual([c.valorMilhoesNaCarta, c.percentualPlRuraNaCarta], [251.8, 15.3]);
  assert.deepEqual(c.exemplosDeSeries.map(s => [s.numero, s.percentualCdi, new URL(s.fonte).hash]),
    [[3, 91, '#page=51'], [4, 91, '#page=56']]);
  assert.match(c.fonte, /id=1407698#page=12$/);
  assert.equal(c.percentualCdiNaCarta, 91);
  assert.equal(c.serieRura11, null);
  assert.equal(itauBa.cotaReais, 254008918.75);
  assert.equal(itauBa.situacao, 'candidato');
});
