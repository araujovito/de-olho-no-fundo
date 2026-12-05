import { test } from 'node:test';
import assert from 'node:assert/strict';
import { CHAVE, apagarCotas, calcularPosicao, carregarCotas, guardarCotas, lerQuantidade } from './app/posicao.mjs';

// Quantidades fictícias. Nenhuma posição real entra nos testes.
function armazenamentoSimulado() {
  const dados = new Map();
  return { dados, getItem: k => dados.has(k) ? dados.get(k) : null, setItem: (k, v) => dados.set(k, String(v)),
    removeItem: k => dados.delete(k) };
}

test('quantidade: inteiro positivo, com ou sem ponto de milhar; o resto é recusado, não adivinhado', () => {
  assert.equal(lerQuantidade('250'), 250);
  assert.equal(lerQuantidade(' 1.250 '), 1250);
  assert.equal(lerQuantidade('12.345.678'), 12345678);
  for (const ruim of ['', '0', '-5', '1,5', '12.34', '1.2345', 'abc', '1e3', '10000000000', null])
    assert.equal(lerQuantidade(ruim), null, String(ruim));
});

test('guarda só o número, numa chave só, e apaga', () => {
  const a = armazenamentoSimulado();
  assert.equal(carregarCotas(a), null);
  assert.ok(guardarCotas(a, 300));
  assert.deepEqual([...a.dados.entries()], [[CHAVE, '300']]);
  assert.equal(carregarCotas(a), 300);
  assert.equal(guardarCotas(a, 0), false);
  assert.equal(guardarCotas(a, 2.5), false);
  assert.equal(carregarCotas(a), 300, 'valor inválido não substitui o guardado');
  apagarCotas(a);
  assert.equal(a.dados.size, 0);
  assert.equal(carregarCotas(a), null);
});

test('armazenamento indisponível ou adulterado não quebra a tela', () => {
  const recusa = { getItem() { throw new Error('bloqueado'); }, setItem() { throw new Error('cheio'); }, removeItem() { throw new Error('x'); } };
  assert.equal(carregarCotas(recusa), null);
  assert.equal(guardarCotas(recusa, 10), false);
  assert.doesNotThrow(() => apagarCotas(recusa));
  assert.equal(carregarCotas(null), null);
  const a = armazenamentoSimulado();
  a.setItem(CHAVE, '<script>');
  assert.equal(carregarCotas(a), null);
});

test('valor patrimonial = cotas × cota; cada parte é a posição × %PL do documento, ao centavo', () => {
  const p = calcularPosicao({
    cotas: 1000, cota: { valor: 10.28, competencia: '2026-10-01' },
    devedores: [{ chave: 'a', nome: 'DEVEDOR A', percentualPl: 5.2 }, { chave: 'b', nome: 'DEVEDOR B', percentualPl: 3.33 },
      { chave: 'c', nome: 'SEM %', percentualPl: null }],
    naoDetalhado: { percentualDoPl: 15.74, competencia: '2026-09' },
  });
  assert.equal(p.valor, 10280);
  assert.deepEqual(p.devedores.map(d => [d.chave, d.valor]), [['a', 534.56], ['b', 342.32]]);
  assert.deepEqual(p.naoDetalhado, { percentualDoPl: 15.74, competencia: '2026-09', valor: 1618.07 });
});

test('cota com muitas casas arredonda só o resultado, e sem cota ou sem cotas não há posição', () => {
  const p = calcularPosicao({ cotas: 3, cota: { valor: 10.2345678912345 } });
  assert.equal(p.valor, 30.7);
  assert.deepEqual(p.devedores, []);
  assert.equal(p.naoDetalhado, null);
  assert.equal(calcularPosicao({ cotas: 0, cota: { valor: 10 } }), null);
  assert.equal(calcularPosicao({ cotas: 10, cota: null }), null);
  assert.equal(calcularPosicao({ cotas: 10, cota: { valor: 0 } }), null);
});
