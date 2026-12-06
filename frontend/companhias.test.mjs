import test from 'node:test';
import assert from 'node:assert/strict';
import { buscarCompanhias, dataDfp, resumoDfp, urlCvm } from './app/companhias/dados.mjs';

test('separa DFP indexada e números sem promover a entrega mais nova', () => {
  const antiga = { dataReferencia: '2025-06-30', versao: 2 };
  const nova = { dataReferencia: '2026-06-30', versao: 1 };
  assert.deepEqual(resumoDfp({ ultimaEntregaIndexada: nova, exercicios: [antiga] }),
    { entrega: nova, numeros: antiga, pendente: true });
  assert.equal(resumoDfp({ ultimaEntregaIndexada: nova, exercicios: [nova, antiga] }).pendente, false);
  assert.equal(resumoDfp({ ultimaEntregaIndexada: { ...nova, versao: 2 }, exercicios: [nova] }).pendente, true);
  assert.equal(resumoDfp({ ultimaEntregaIndexada: nova }).numeros, null);
});
test('busca tolera acento e máscara no CNPJ, e fonte aceita só hosts oficiais', () => {
  const a = { companhia: { cnpj: '02042142000111', denominacaoSocial: 'Companhia Açúcar' } };
  assert.deepEqual(buscarCompanhias([a], 'acucar'), [a]);
  assert.deepEqual(buscarCompanhias([a], '02.042.142/0001-11'), [a]);
  assert.equal(dataDfp('2026-06-30'), '30/06/2026');
  assert.equal(urlCvm('http://www.rad.cvm.gov.br/ENET'), 'https://www.rad.cvm.gov.br/ENET');
  assert.equal(urlCvm('https://www.rad.cvm.gov.br.example.com/'), null);
  assert.equal(urlCvm('javascript:alert(1)'), null);
});
