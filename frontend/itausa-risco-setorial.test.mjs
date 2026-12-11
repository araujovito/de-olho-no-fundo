import test from 'node:test';
import assert from 'node:assert/strict';
import { FONTES_RISCO_SETORIAL, RISCO_BANCO, RISCO_MOTIVA, RISCO_AEGEA_DFC, RISCO_AEGEA_DIVIDA,
  AEGEA_COMPARATIVO_ITAUSA, ponteMotiva, ponteAegea } from './app/itausa/risco-setorial/modelo.mjs';

test('Itaú: estoques no fechamento, variação em pontos percentuais comparáveis', () => {
  const serie = RISCO_BANCO.inadimplencia90;
  assert.equal(serie.at(-1).data, RISCO_BANCO.dataBase);
  assert.deepEqual(serie.map(s => s.decimos), [19, 19, 19, 19, 20]);
  assert.equal((serie.at(-1).decimos - serie.at(-2).decimos) / 10, 0.1);
});

test('Motiva: deduz investimento e juros pagos em financiamento, nunca soma venda de aeroportos', () => {
  assert.deepEqual(RISCO_MOTIVA.map(ponteMotiva), [
    { investimento: -7471000, depoisObras: -1587000, depoisObrasJuros: -3708000 },
    { investimento: -5310000, depoisObras: -121000, depoisObrasJuros: -2645000 },
  ]);
  const atual = RISCO_MOTIVA.at(-1);
  assert.equal(atual.vendaAeroportos, 5187000);
  assert.deepEqual(ponteMotiva({ ...atual, vendaAeroportos: 0 }), ponteMotiva(atual));
  assert.equal(ponteMotiva({ ...atual, juros: null }), null);
  assert.equal(ponteMotiva({ ...atual, fim: '2026-06-30' }), null);
});

test('Aegea: não debita juros já no caixa operacional nem confunde investimento direto e líquido', () => {
  assert.deepEqual(RISCO_AEGEA_DFC.map(ponteAegea), [
    { investimentoDireto: -4824463, depoisInvestimentoDireto: -3708030, depoisInvestimentoLiquido: -2992864 },
    { investimentoDireto: -5313051, depoisInvestimentoDireto: -4079503, depoisInvestimentoLiquido: -2538047 },
  ]);
  const atual = RISCO_AEGEA_DFC.at(-1);
  assert.equal(ponteAegea({ ...atual, concessao: 4458567 }), null);
  assert.equal(ponteAegea({ ...atual, fim: '2025-09-30' }), null);
});

test('alavancagem da Aegea usa comparativo reapresentado do próprio emissor', () => {
  for (const d of RISCO_AEGEA_DIVIDA) {
    assert.equal(d.bruta - d.caixa, d.liquida);
    assert.equal(Math.round(100 * d.liquida / d.ebitdaUdm), d.alavancagemCentesimos);
  }
  assert.equal(RISCO_AEGEA_DIVIDA[0].alavancagemCentesimos, 335);
  assert.equal(AEGEA_COMPARATIVO_ITAUSA.alavancagemCentesimos, 355);
  assert.equal(RISCO_AEGEA_DIVIDA[1].alavancagemCentesimos, 383);
  for (const fonte of Object.values(FONTES_RISCO_SETORIAL)) {
    assert.equal(new URL(fonte.url).protocol, 'https:');
    assert.ok(fonte.local);
  }
});
