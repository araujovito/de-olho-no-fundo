import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { ACUMULADOS_INVESTIDAS, obterTrimestreInvestidas, resolverPeriodoInvestidas } from './app/itausa/caixa-trimestral.mjs';

const [cabecalho, ...linhas] = readFileSync(new URL('./test-fixtures/itausa/cvm-fluxos-trimestrais-2026.csv', import.meta.url), 'utf8').trim().split('\n');
const cvm = linhas.map(r => Object.fromEntries(cabecalho.split(';').map((k, i) => [k, r.split(';')[i]])));
const cvmValor = (p, conta, ini) => {
  const linhas = cvm.filter(r => r.CD_CVM === '007617' && r.CD_CONTA === conta && r.DT_FIM_EXERC === p.fim &&
    r.DT_INI_EXERC === ini && r.ORDEM_EXERC === 'ÚLTIMO' && Number(r.VERSAO) === p.dados.caixaFonte.versao);
  assert.equal(linhas.length, 1);
  assert.equal(linhas[0].ESCALA_MOEDA, 'MIL');
  return Number(linhas[0].VL_CONTA) / 1000;
};

test('caixa trimestral fecha com a DFC acumulada e resultado fecha com a DRE trimestral', () => {
  const t = ['1T26', '2T26', '3T26'].map(p => obterTrimestreInvestidas(p));
  assert.deepEqual(t.map(p => p.caixa), [1499, 299, 3705]);
  assert.deepEqual(t.map(p => p.resultado), [4546, 5583, 4910]);
  let anterior = 0;
  for (const p of t) {
    const atual = cvmValor(p, '6.02.07', '2026-01-01');
    assert.equal(atual - anterior, p.caixa);
    assert.equal(cvmValor(p, '3.04.06', p.inicio), p.resultado);
    anterior = atual;
  }
});

test('mantém o trimestre de Itautec, resultado negativo e diferença entre traço e delta zero', () => {
  const q = p => obterTrimestreInvestidas(p);
  const l = (p, id) => q(p).linhas.find(x => x.id === id);
  assert.equal(l('2T26', 'itautec').resultado, 869);
  assert.equal(l('2T26', 'itautec').caixa, null);
  assert.equal(l('3T26', 'itautec').caixa, 911);
  assert.equal(l('3T26', 'itautec').resultado, 4);
  assert.equal(q('2T26').efeitos.itens.find(x => x[0] === 'Itautec')[1], 851);
  assert.equal(q('3T26').efeitos.eventoCaixa.valor, 911);
  assert.equal(l('2T26', 'aegea').resultado, -27);
  assert.equal(l('3T26', 'dexco').resultado, -61);
  assert.equal(l('3T26', 'dexco').caixa, null);
  assert.equal(l('3T26', 'aegea').caixa, 0);
  assert.equal(l('3T26', 'nts').resultado, null);
  assert.equal(q('3T26').linhas.filter(x => x.setor === 'financeiro').reduce((s, x) => s + x.caixa, 0), 2501);
});

test('rejeita período fora da série, versão misturada, ausências e entidades duplicadas', () => {
  const [a, b, c] = ACUMULADOS_INVESTIDAS;
  for (const errado of [
    { ...b, escopo: 'Consolidado' }, { ...b, fim: a.fim }, { ...b, dfc: 1800 },
    { ...b, caixaFonte: { ...b.caixaFonte, versao: 1 } },
    { ...b, linhas: b.linhas.map((x,i) => i === 3 ? b.linhas[2] : x) },
    { ...b, linhas: b.linhas.map((x,i) => i === 3 ? { ...x, resultado: undefined } : x) },
  ]) assert.equal(obterTrimestreInvestidas('3T26', [a, errado, c]), null);
  assert.equal(obterTrimestreInvestidas('4T26'), null);
  assert.equal(resolverPeriodoInvestidas(['2T26', '3T26']), '9M26');
  assert.equal(resolverPeriodoInvestidas('2026'), '9M26');
  assert.equal(resolverPeriodoInvestidas('2T26'), '2T26');
});
