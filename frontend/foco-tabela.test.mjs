import { test } from 'node:test';
import assert from 'node:assert/strict';
import { deslocamentoFoco } from './app/componentes/foco-tabela.mjs';

const limite = { left: 12, right: 363 }, fixa = { right: 130 };
test('revela o foco encoberto pela coluna sticky', () => {
  assert.equal(deslocamentoFoco({ left: 38, right: 105 }, limite, fixa), -96);
});
test('mantém o contorno também dentro da borda de rolagem direita', () => {
  assert.equal(deslocamentoFoco({ left: 335, right: 360 }, limite, fixa), 1);
});
test('não move o foco já visível nem oscila num link maior que o espaço livre', () => {
  assert.equal(deslocamentoFoco({ left: 140, right: 200 }, limite, fixa), 0);
  assert.equal(deslocamentoFoco({ left: 150, right: 600 }, limite, fixa), 16);
  assert.equal(deslocamentoFoco({ left: 134, right: 584 }, limite, fixa), 0);
});
test('não tenta rolar quando a coluna ocupa toda a área livre', () => {
  assert.equal(deslocamentoFoco({ left: 200, right: 240 }, limite, { right: 360 }), 0);
});
