import { test } from 'node:test';
import assert from 'node:assert/strict';
import { contarMudancas, divergenciasPorTipo, frasesDoSlope, mesesComCda, nomesQueMudaram, respostaConcentracao, respostaDoPl,
  respostaQuemDeve, trimestresDaSparkline, trimestresParaComparar } from './app/narrativa.mjs';
import { compararTrimestres } from './app/graficos/OQueMudou.mjs';

const rel = (competencia, temCda = false, situacao = 'ACEITO') => ({ competencia, temCda, situacao });
const relatorios = [rel('2026-10'), rel('2026-09', true), rel('2026-08'), rel('2026-07', false, 'RECUSADO'),
  rel('2026-06', true), rel('2026-03', true), rel('2025-12', true), rel('2025-09'), rel('2025-06', true),
  rel('2025-03'), rel('2024-12', false, 'RECUSADO'), rel('2026-13', true)];

test('meses com CDA: só relatório aceito, competência válida, em ordem', () => {
  assert.deepEqual(mesesComCda(relatorios), ['2025-06', '2025-12', '2026-03', '2026-06', '2026-09']);
  assert.deepEqual(mesesComCda(null), []);
});

test('"O que mudou" compara os dois últimos trimestres com CDA até o mês mostrado', () => {
  assert.deepEqual(trimestresParaComparar(relatorios, '2026-10'), { antes: '2026-06', depois: '2026-09' });
  assert.deepEqual(trimestresParaComparar(relatorios, '2026-08'), { antes: '2026-03', depois: '2026-06' });
  assert.equal(trimestresParaComparar(relatorios, '2025-06'), null, 'um trimestre só não tem com o que comparar');
});

test('sparkline usa fins de trimestre com relatório aceito; recusado não entra nem vira zero', () => {
  assert.deepEqual(trimestresDaSparkline(relatorios, '2026-10'),
    ['2025-06', '2025-09', '2025-12', '2026-03', '2026-06', '2026-09']);
  assert.deepEqual(trimestresDaSparkline(relatorios, '2026-08', 3), ['2025-12', '2026-03', '2026-06']);
  assert.ok(!trimestresDaSparkline(relatorios, null, 20).includes('2024-12'));
});

const devedor = (chave, nome, valorMilhoes, percentualPl) => ({ chave, nome, valorMilhoes, percentualPl });

test('quem deve: total e o maior pelo valor impresso; sem devedor, null', () => {
  const r = respostaQuemDeve({ devedores: [devedor('b', 'B', 10, 0.6), devedor('a', 'A', 83.8, 5.1), devedor('c', 'C', 62, 3.8)] });
  assert.equal(r.total, 3);
  assert.equal(r.maior.nome, 'A');
  assert.equal(r.maior.percentualPl, 5.1);
  assert.equal(respostaQuemDeve({ devedores: [] }), null);
  assert.equal(respostaQuemDeve(null), null);
});

test('concentração usa os grupos da API, top 5 primeiro', () => {
  const r = respostaConcentracao({ devedores: [1, 2, 3], top5: { maiores: 5, percentualPl: 20.2, valorMilhoes: 330.3 },
    top10: { maiores: 10, percentualPl: 33.8, valorMilhoes: 552.9 } });
  assert.deepEqual(r.grupos.map(g => g.percentualPl), [20.2, 33.8]);
  assert.equal(r.total, 3);
  assert.equal(respostaConcentracao({ top10: { maiores: 10, percentualPl: 1 } }), null);
});

test('PL: o que chega ao devedor vem dos valores em R$ e a indireta que para no emissor é dita', () => {
  const lt = { competencia: '2026-09', patrimonioLiquido: 1645126021.13,
    diretaPorDevedor: { valor: 887996115.67, percentualDoPl: 53.98 }, indiretaPorDevedor: { valor: 0, percentualDoPl: 0 },
    indiretaAteEmissor: { valor: 427427054.21, percentualDoPl: 25.98 } };
  const r = respostaDoPl(lt);
  assert.equal(r.percentual, 54);
  assert.equal(r.indiretaParaNoEmissor, true);
  assert.equal(r.percentualAteEmissor, 25.98);
  assert.equal(respostaDoPl({ ...lt, indiretaPorDevedor: { valor: 1 } }).indiretaParaNoEmissor, false);
  assert.equal(respostaDoPl({ ...lt, indiretaPorDevedor: null }), null, 'parte ausente não vira zero');
  assert.equal(respostaDoPl({ ...lt, patrimonioLiquido: 0 }), null);
});

test('conta entradas, saídas e variações do slope', () => {
  const antes = [devedor('a', 'A', 1, 5), devedor('consentini', 'Consentini', 75.8, 4.6), devedor('c', 'C', 1, 2)];
  const depois = [devedor('a', 'A', 1, 5.5), devedor('fiagroconsentini', 'Fiagro Consentini', 66.1, 4), devedor('c', 'C', 1, 2.02)];
  const conta = contarMudancas(compararTrimestres(antes, depois));
  assert.deepEqual(conta, { entrou: 1, saiu: 1, subiu: 1, caiu: 0, igual: 1 });
});

test('"Consentini" que vira "Fiagro Consentini" é apontado, sem juntar; nomes parecidos sem palavra inteira, não', () => {
  const antes = [devedor('consentini', 'Consentini', 75.8, 4.6), devedor('leal', 'Leal', 19, 1.2), devedor('uisa', 'UISA', 5, 0.3)];
  const depois = [devedor('fiagroconsentini', 'Fiagro Consentini', 66.1, 4), devedor('lealdade', 'Lealdade Agro', 3, 0.2),
    devedor('uisa', 'UISA', 5, 0.3)];
  assert.deepEqual(nomesQueMudaram(antes, depois), [{ antes: 'Consentini', depois: 'Fiagro Consentini',
    chaveAntes: 'consentini', chaveDepois: 'fiagroconsentini' }]);
  assert.deepEqual(nomesQueMudaram([devedor('abc', 'ABC', 1, 1)], [devedor('fiagroabc', 'Fiagro ABC', 1, 1)]), [],
    'nome curto demais não conta');
});

test('divergências por tipo, maior primeiro, sem tipo zerado', () => {
  assert.deepEqual(divergenciasPorTipo({ porTipo: { TAXA_DIVERGE: 3, VALOR_DIVERGE: 12, LINHAS_SOMADAS: 3, X: 0 } }),
    [['VALOR_DIVERGE', 12], ['LINHAS_SOMADAS', 3], ['TAXA_DIVERGE', 3]]);
  assert.deepEqual(divergenciasPorTipo(null), []);
});

test('frase do slope não escreve parte com zero', () => {
  assert.equal(frasesDoSlope({ subiu: 7, caiu: 3, igual: 0 }), '7 subiram e 3 caíram em % do PL.');
  assert.equal(frasesDoSlope({ subiu: 1, caiu: 0, igual: 2 }), '1 subiu e 2 ficaram iguais em % do PL.');
  assert.equal(frasesDoSlope({ subiu: 2, caiu: 1, igual: 1 }), '2 subiram, 1 caiu e 1 ficou igual em % do PL.');
  assert.equal(frasesDoSlope({ subiu: 0, caiu: 0, igual: 0 }), '');
});
