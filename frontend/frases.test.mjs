// Contagem de frases e palavras (docs/ROTEIRO-leitura.md, Etapa 4), a mesma do script de leitura do CI.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { frases, frasesLongas, palavras } from './app/frases.mjs';

test('divide no ponto seguido de maiúscula, número ou aspas', () => {
  assert.deepEqual(frases('Primeira frase. Segunda frase! "Terceira"? 4 fundos.'),
    ['Primeira frase.', 'Segunda frase!', '"Terceira"?', '4 fundos.']);
  assert.deepEqual(frases('  '), []);
});

test('abreviação e número decimal não terminam frase', () => {
  assert.equal(frases('Relatório do auditor, pp. 2–3 (documento 1). Outra.').length, 2);
  assert.equal(frases('R$ 1,6 bi. e mais.').length, 1, 'minúscula depois do ponto');
  assert.equal(frases('Nota 21, p. 61. Fim.').length, 2);
  assert.equal(frases('PETRÓLEO BRASILEIRO S.A. - PETROBRAS tem 3,5 mi.').length, 1);
});

test('palavras: só o que tem letra ou dígito', () => {
  assert.equal(palavras('R$ 1,2 mi · 5,1% do PL'), 6);
  assert.equal(palavras('— · ()'), 0);
});

test('frases longas acima do limite', () => {
  const longa = Array.from({ length: 31 }, (_, i) => 'P' + i).join(' ') + '.';
  assert.deepEqual(frasesLongas(['Curta. ' + longa]).map(f => f.palavras), [31]);
  assert.deepEqual(frasesLongas([longa], 31), []);
});
