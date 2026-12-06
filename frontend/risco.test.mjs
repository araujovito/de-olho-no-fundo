import test from 'node:test';
import assert from 'node:assert/strict';
import { baseDosCasos, casos, fonteDaPosicao, linhasDoPainel, relatorios, situacoes } from './app/risco.mjs';

test('todo evento tem data e página da carta, sem projetar uma atualização mais recente', () => {
  assert.equal(new Set(casos.map(c => c.id)).size, casos.length);
  for (const c of casos) {
    assert.ok(situacoes[c.situacao]);
    assert.ok(c.acompanhar);
    assert.deepEqual(c.fatos.map(f => f.mes), c.fatos.map(f => f.mes).sort());
    for (const f of c.fatos) {
      assert.ok(f.mes <= baseDosCasos);
      assert.match(f.fonte, new RegExp('id=' + relatorios[f.mes] + '#page=4$'));
    }
  }
  assert.match(fonteDaPosicao, /id=1385016#page=11$/);
  assert.equal(casos.find(c => c.id === 'lot').fatos.at(-1).mes, '2026-09');
  assert.equal(casos.find(c => c.id === 'consentini').posicoes.length, 2);
});

test('ordena exposição, mantém lacunas e não traz emissor do trimestre anterior', () => {
  assert.deepEqual(linhasDoPainel(undefined), []);
  const ativo = { securitizadora: { nome: 'Securitizadora' } };
  const devedores = [{ chave: 'sem-valor', valorMilhoes: null },
    { chave: 'maior', valorMilhoes: 8.3, ativosNaCda: [ativo], linhas: [
      { origem: { documentoId: 1385016, pagina: 11 } }, { origem: { documentoId: 1385016, pagina: 11 } }, {}] }];
  const linhas = linhasDoPainel({ devedores, ligacao: { mesmoMes: false } });
  assert.deepEqual(linhas.map(d => d.chave), ['maior', 'sem-valor']);
  assert.deepEqual(linhas[0].ativosDoMes, []);
  assert.deepEqual(linhas[0].fontes, [fonteDaPosicao]);
  assert.deepEqual(linhas[1].fontes, []);
  assert.deepEqual(linhasDoPainel({ devedores, ligacao: { mesmoMes: true } })[0].ativosDoMes, [ativo]);
});
