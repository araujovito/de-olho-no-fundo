import { test } from 'node:test';
import assert from 'node:assert/strict';
import { amostra, posicoes, selecionar, validos } from './app/dados.mjs';
test('as duas posições VERT continuam distintas e ordenáveis', () => {
  const rows = selecionar(posicoes, '  vert ', 'menor');
  assert.deepEqual(rows.map(x => x.id), ['vert-2','vert-1']);
  assert.equal(Math.round(rows.reduce((s,x) => s + x.valor, 0) * 100), 392394095);
  assert.deepEqual(selecionar(posicoes, 'nenhum', 'maior'), []);
});
test('a resposta patrimonial recusa datas, nulos e links fora das fontes', () => {
  assert.ok(validos(amostra));
  assert.ok(validos([]));
  assert.equal(validos([{ ...amostra[0], patrimonioLiquido:null }]), false);
  assert.equal(validos([{ ...amostra[0], competencia:'2026-13-01' }]), false);
  assert.equal(validos([{ ...amostra[0], fonteUrl:'https://dados.cvm.gov.br.example' }]), false);
});
