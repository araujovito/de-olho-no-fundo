import test from 'node:test';
import assert from 'node:assert/strict';
import { FONTES_RISCO_SETORIAL, RISCO_BANCO, RISCO_MOTIVA, RISCO_AEGEA_DFC, RISCO_AEGEA_DIVIDA,
  AEGEA_COMPARATIVO_ITAUSA, MOTIVA_CAPEX_GERENCIAL, clausulasDividaAegea, comparativoCreditoItau, ponteMotiva, ponteAegea } from './app/itausa/risco-setorial/modelo.mjs';

test('Itaú: estoques no fechamento, variação em pontos percentuais comparáveis', () => {
  const serie = RISCO_BANCO.inadimplencia90;
  assert.equal(serie.at(-1).data, RISCO_BANCO.dataBase);
  assert.deepEqual(serie.map(s => s.decimos), [19, 19, 19, 19, 20]);
  assert.equal((serie.at(-1).decimos - serie.at(-2).decimos) / 10, 0.1);
});

test('Itaú: 2T26 e 3T26 separam estoque curto, formação e segmento empresarial', () => {
  const historico = RISCO_BANCO.inadimplencia90;
  const [b, a] = historico.slice(-2);
  const { anterior, atual } = comparativoCreditoItau(b.data, a.data);
  assert.deepEqual([b.decimos, a.decimos, anterior.atraso15a90, atual.atraso15a90], [19, 20, 18, 17]);
  assert.deepEqual([anterior.formacaoAcima90, atual.formacaoAcima90], [8, 8]);
  assert.deepEqual([anterior.empresasBrasilAcima90, atual.empresasBrasilAcima90], [20, 21]);
  assert.equal(comparativoCreditoItau('2026-03-31', a.data), null);
  assert.equal(comparativoCreditoItau(a.data, b.data), null);
  assert.equal(comparativoCreditoItau(a.data, '2026-12-31'), null);
  assert.equal(new URL(FONTES_RISCO_SETORIAL.itauFormacao.url).hash, '#page=15');
});

test('Motiva: deduz investimento e juros pagos em financiamento, nunca soma venda de aeroportos', () => {
  assert.deepEqual(RISCO_MOTIVA.map(ponteMotiva), [
    { desembolsos: -7471000, aposDesembolsos: -1587000, aposDesembolsosEJuros: -3708000 },
    { desembolsos: -5310000, aposDesembolsos: -121000, aposDesembolsosEJuros: -2645000 },
  ]);
  const atual = RISCO_MOTIVA.at(-1);
  assert.equal(atual.vendaAeroportos, 5187000);
  assert.deepEqual(ponteMotiva({ ...atual, vendaAeroportos: 0 }), ponteMotiva(atual));
  assert.equal(ponteMotiva({ ...atual, juros: null }), null);
  assert.equal(ponteMotiva({ ...atual, fim: '2026-06-30' }), null);
});

test('Motiva: investimentos gerenciais sobem, mas as duas saídas da DFC caem', () => {
  const { anterior, atual, variacaoPct } = MOTIVA_CAPEX_GERENCIAL;
  assert.deepEqual([anterior, atual, variacaoPct], [5036, 5579, 10.8]);
  assert.equal(Number(((atual / anterior - 1) * 100).toFixed(1)), variacaoPct);
  const [p0, p1] = RISCO_MOTIVA.map(ponteMotiva);
  assert.ok(Math.abs(p1.desembolsos) < Math.abs(p0.desembolsos));
  assert.equal(p1.aposDesembolsosEJuros - p0.aposDesembolsosEJuros, 1063000);
  assert.notEqual(FONTES_RISCO_SETORIAL.motivaCapex.url, FONTES_RISCO_SETORIAL.motiva.url);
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

test('Aegea: limite e cumprimento reportados têm a data-base e a nota do ITR', () => {
  const { data } = RISCO_AEGEA_DIVIDA.at(-1);
  assert.deepEqual(clausulasDividaAegea(data), {
    dataBase: '2026-09-30', limiteCentesimos: 400, cumprimentoReportado: true, fonte: 'aegeaCovenants',
  });
  assert.equal(new URL(FONTES_RISCO_SETORIAL.aegeaCovenants.url).hash, '#page=86');
  for (const dataAlheia of ['2025-09-30', '2026-06-30', '2026-12-31', null]) {
    assert.equal(clausulasDividaAegea(dataAlheia), null);
  }
});
