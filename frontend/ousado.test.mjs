// Direções das rodadas 2 e 3 (app/ousado): escolha da direção e selos de situação por devedor.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { escolherDirecao } from './app/ousado/direcao.mjs';
import { CHAVE_DO_CASO, selosPorDevedor, rotuloDoSelo } from './app/ousado/situacao.mjs';
import { casos } from './app/risco.mjs';
import { NOTA_21 } from './app/abertura.mjs';

test('direção: URL vence cookie e ambiente; "atual" desliga; valor desconhecido não cai no cookie', () => {
  assert.equal(escolherDirecao('x', 'y', 'y'), 'x');
  assert.equal(escolherDirecao(null, 'y', 'x'), 'y');
  assert.equal(escolherDirecao(null, null, 'x'), 'x');
  assert.equal(escolherDirecao('atual', 'y', 'x'), null);
  assert.equal(escolherDirecao('z', 'y', 'x'), 'z');
  assert.equal(escolherDirecao(null, 'z', null), 'z');
  assert.equal(escolherDirecao('w', 'y', 'x'), null);
  assert.equal(escolherDirecao(null, 'w', null), null);
  assert.equal(escolherDirecao(null, null, null), null);
});

test('todo caso das cartas tem chave de devedor, e a chave existe no relatório de 10/2026', () => {
  const exp = JSON.parse(readFileSync(new URL('./scripts/amostras/exposicao-2026-10.json', import.meta.url), 'utf8'));
  const chaves = new Set(exp.devedores.map(d => d.chave));
  for (const c of casos) {
    assert.ok(CHAVE_DO_CASO[c.id], 'caso sem chave: ' + c.id);
    assert.ok(chaves.has(CHAVE_DO_CASO[c.id]), 'chave fora do relatório: ' + CHAVE_DO_CASO[c.id]);
  }
});

test('selos: todo selo tem fonte e data; provisão de vínculo provável não vira confirmada; caso não vira provisão', () => {
  const mapa = selosPorDevedor();
  const todos = [...mapa.values()].flat();
  assert.ok(todos.length >= casos.length);
  for (const s of todos) {
    assert.match(s.href, /^https:\/\/fnet\.bmfbovespa\.com\.br\/.+#page=\d+$/);
    assert.ok(s.quando, 'selo sem data');
    assert.match(rotuloDoSelo(s), /: abrir a /);
  }
  for (const n of NOTA_21) {
    const prov = (mapa.get(n.chave) ?? []).filter(s => s.texto === 'Provisão na DF');
    assert.equal(prov.length, 1, n.chave);
    assert.equal(prov[0].provavel, n.vinculo === 'provavel', n.chave);
    assert.equal(prov[0].nivel, 'registro');
    if (prov[0].provavel) assert.match(rotuloDoSelo(prov[0]), /vínculo provável/);
  }
  // Nenhum selo diz perda, calote ou nota de risco.
  for (const s of todos) assert.doesNotMatch(s.texto, /perda|calote|risco|default/i);
});
