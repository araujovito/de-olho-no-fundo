import assert from 'node:assert/strict';
import test from 'node:test';
import {
  dividendoExercicioJunho26,
  fonteDividendo, linhasContabeis, lucroContabilAcumuladoEmCentimosDeMilhao,
  resumirCobertura, serieDividendo,
} from './app/risco-dividendo.mjs';

test('novembro cobre a distribuição, mas o período setembro–novembro não', () => {
  assert.deepEqual(resumirCobertura(serieDividendo, '2026-11', '2026-11'),
    { resultado: 136, distribuido: 100, diferenca: 36, cobertura: 1.36 });
  assert.deepEqual(resumirCobertura(serieDividendo, '2026-09', '2026-11'),
    { resultado: 242, distribuido: 290, diferenca: -48, cobertura: 242 / 290 });
  assert.equal(serieDividendo.length, 12);
  assert.deepEqual(resumirCobertura(serieDividendo, '2025-12', '2026-11'),
    { resultado: 1253, distribuido: 1308, diferenca: -55, cobertura: 1253 / 1308 });
});

test('base de distribuição anual concilia a nota 8 sem virar caixa nem série mensal', () => {
  const { inicio, fim, nota, ressalva } = dividendoExercicioJunho26;
  assert.deepEqual([inicio, fim], ['2025-07-01', '2026-06-30']);
  assert.equal(nota.baseDistribuicao, 220235 - 2999);
  assert.equal(nota.baseDistribuicao, nota.lucroContabil + nota.ajustesLiquidos);
  assert.equal(nota.rendimentosDoExercicio, 215013);
  assert.equal(nota.rendimentosDoExercicio, nota.pagosDoExercicio + nota.aPagarDoExercicio);
  assert.equal(nota.baseDistribuicao - nota.rendimentosDoExercicio, 2223);
  assert.match(nota.fonte, /id=1329258#page=52/);
  assert.match(ressalva, /id=1329258#page=2/);
});

test('DFC distingue rendimentos pagos e recebidos de devolução do principal', () => {
  const { nota, dfc } = dividendoExercicioJunho26;
  assert.equal(dfc.rendimentosPagos, 214212);
  assert.equal(dfc.rendimentosPagos, nota.pagosDoExercicio + dfc.pagamentosDoExercicioAnterior);
  assert.equal(dfc.caixaOperacionalLiquido, 214713);
  assert.equal(dfc.caixaOperacionalLiquido - dfc.rendimentosPagos, 501);
  assert.equal(dfc.rendimentoCRARecebido, 153164);
  assert.equal(dfc.amortizacaoCRAEmInvestimentos, 186364);
  assert.match(dfc.fonte, /id=1329258#page=10/);
});

test('cobertura não substitui dados faltantes por zero e aceita valores negativos de resultado', () => {
  const linhas = [{ mes: '2026-09', resultado: -10, distribuido: 0 },
    { mes: '2026-11', resultado: 0, distribuido: 20 }];
  assert.equal(resumirCobertura(linhas, '2026-09', '2026-11'), null);
  assert.equal(resumirCobertura([...linhas, linhas[0]], '2026-09', '2026-09'), null);
  assert.equal(resumirCobertura([{ mes: '2026-10', resultado: null, distribuido: 0 }], '2026-10', '2026-10'), null);
  assert.equal(resumirCobertura(linhas, '2026-13', '2026-11'), null);
  assert.deepEqual(resumirCobertura(linhas, '2026-09', '2026-09'),
    { resultado: -10, distribuido: 0, diferenca: -10, cobertura: null });
  assert.equal(resumirCobertura(linhas, '2026-11', '2026-11').cobertura, 0);
});

test('DRE preserva as linhas agregadas e fontes, sem imputar ganho por devedor', () => {
  assert.deepEqual(linhasContabeis.map(linha => linha.valores), [[143, 124], [9, 7], [-35, 93], [-15, -14], [-2, 8], [101, 218]]);
  assert.match(linhasContabeis[0].nota, /Inclui marcação a mercado/);
  assert.match(linhasContabeis[2].nota, /sem valores separados/);
  assert.match(linhasContabeis[4].nota, /não o valor da reversão de Dacalda/);
  assert.equal(lucroContabilAcumuladoEmCentimosDeMilhao, 1764);
  assert.match(fonteDividendo.demonstracao, /id=1407698#page=8/);
  assert.match(fonteDividendo.comentario, /id=1407698#page=4/);
});
