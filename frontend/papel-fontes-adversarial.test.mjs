import test from 'node:test';
import assert from 'node:assert/strict';
import { lacunasEmFrase } from './app/componentes/papel/fontes.mjs';

test('lacuna desconhecida com nome de propriedade herdada permanece exclusivamente texto', () => {
  const tabela = { SEM_INFORME: 'informe ausente' };
  const entrada = ['SEM_INFORME', 'constructor', 'toString', '__proto__', 'hasOwnProperty', null, 'texto inválido'];
  const desconhecida = codigo => 'lacuna não reconhecida' + (codigo ? ' (' + codigo + ')' : '');
  const resultado = lacunasEmFrase(entrada, tabela, desconhecida);
  assert.deepEqual(resultado[0], { codigo: 'SEM_INFORME', reconhecida: true, frase: 'informe ausente' });
  for (const linha of resultado.slice(1, 5)) {
    assert.equal(linha.reconhecida, false);
    assert.equal(linha.frase, desconhecida(linha.codigo));
  }
  for (const linha of resultado.slice(5)) {
    assert.equal(linha.reconhecida, false);
    assert.equal(linha.frase, desconhecida(null));
  }
  assert.ok(resultado.every(linha => typeof linha.frase === 'string'));
});
