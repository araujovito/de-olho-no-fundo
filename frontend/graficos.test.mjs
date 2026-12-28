import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { afastarRotulos, barra100, caminhoDegraus, casasDoPasso, competencia, competenciaCurta, encurtar, escalaComum,
  lacunas, larguraTexto, linear, milhoes, numero, passoRedondo, pct, pp, reais, reaisEmMilhoes, ticks, trechos }
  from './app/graficos/base.mjs';
import { compararTrimestres, contarLacunasPercentual, dominioDoSlope, prepararComparacaoExposicoes } from './app/graficos/OQueMudou.mjs';
import { mesesContinuos } from './app/graficos/LinhaDoTempoDevedor.mjs';
import { mesesDaSerie, inicioDoRegime } from './app/graficos/SerieLonga.mjs';
import { porFundo } from './app/graficos/ComparadorRastreabilidade.mjs';
import { ordenarDevedores } from './app/graficos/DevedoresMaiores.mjs';
import { diferenca } from './app/graficos/Divergencias.mjs';
import { confiancaMaisBaixa, decomposicaoDoLookThrough, devedoresDaExposicao, divergenciasDeValor, sparklinesPorDevedor }
  from './app/graficos/adaptadores.mjs';

const amostra = nome => JSON.parse(readFileSync(new URL('./scripts/amostras/' + nome + '.json', import.meta.url), 'utf8'));

test('números em pt-BR: milhar com ponto, vírgula decimal, R$ e %, e traço quando não há número', () => {
  assert.equal(numero(1645.126), '1.645,13');
  assert.equal(numero(-10.71, 1), '-10,7');
  assert.equal(milhoes(1645.13), 'R$ 1.645,13 mi');
  assert.equal(reaisEmMilhoes(1645126021.13), 'R$ 1.645,13 mi');
  assert.equal(pct(53.98), '53,98%');
  assert.equal(pct(4.55, 1), '4,6%');
  assert.equal(pp(0.3), '+0,3 p.p.');
  assert.equal(pp(-0.25, 2), '−0,25 p.p.');
  assert.equal(pp(0), '0,0 p.p.');
  assert.equal(reais(10.2345), 'R$ 10,23');
  for (const f of [numero, milhoes, pct, pp, reais]) assert.equal(f(null), '–');
  assert.equal(numero(undefined), '–');
  assert.equal(competencia('2026-09'), '09/2026');
  assert.equal(competenciaCurta('2025-06'), 'jun/2025');
  assert.equal(competencia('2026-13'), 'não informada');
});

test('escala linear leva o domínio à faixa e volta', () => {
  const s = linear([0, 10], [100, 300]);
  assert.equal(s(0), 100);
  assert.equal(s(5), 200);
  assert.equal(s(10), 300);
  assert.equal(s.inverso(250), 7.5);
  const invertida = linear([0, 6], [200, 20]);
  assert.equal(invertida(6), 20);
  assert.equal(linear([3, 3], [0, 10])(3), 0, 'domínio degenerado não divide por zero');
});

test('ticks redondos começam no zero e cobrem o maior valor', () => {
  assert.equal(passoRedondo(888, 4), 250);
  assert.equal(passoRedondo(4.6, 4), 2);
  assert.equal(passoRedondo(0.6, 3), 0.2);
  assert.equal(passoRedondo(0.7, 3), 0.25);
  assert.deepEqual(ticks(0, 888, 4), [0, 250, 500, 750, 1000]);
  assert.deepEqual(ticks(0, 5, 4), [0, 2, 4, 6]);
  assert.deepEqual(ticks(0, 0, 4), [0, 0.25], 'sem dado o eixo ainda tem um intervalo');
  for (const max of [0.07, 1, 3.3, 17, 82.6, 1645.13, 99.99]) {
    const t = ticks(0, max, 4);
    assert.equal(t[0], 0);
    assert.ok(t.at(-1) >= max, `último tick ${t.at(-1)} cobre ${max}`);
    assert.ok(t.length >= 2 && t.length <= 7, `${t.length} ticks para ${max}`);
  }
  assert.equal(casasDoPasso(250), 0);
  assert.equal(casasDoPasso(2.5), 1);
  assert.equal(casasDoPasso(0.25), 2);
});

test('escala comum da coluna de sparklines é a mesma para todas as linhas e ignora a falta', () => {
  const e = escalaComum([[{ valor: 4.6 }, { valor: null }], [{ valor: 1.2 }], []]);
  assert.deepEqual(e, { min: 0, max: 5 });
  assert.deepEqual(escalaComum([]), { min: 0, max: 0.5 });
});

test('afastamento de rótulos: nenhum par a menos da distância, ordem mantida, isolado não se mexe', () => {
  const y = afastarRotulos([100, 101, 102, 200], 10);
  assert.equal(y[3], 200, 'rótulo isolado fica onde está');
  assert.ok(Math.abs((y[0] + y[1] + y[2]) / 3 - 101) < 1e-9, 'bloco centrado na média do que pediu');
  assert.ok(y[1] - y[0] >= 10 - 1e-9 && y[2] - y[1] >= 10 - 1e-9);
  // entrada fora de ordem: a saída volta na ordem da entrada
  const z = afastarRotulos([50, 10, 12], 10);
  assert.equal(z[0], 50);
  assert.ok(z[2] - z[1] >= 10 - 1e-9 && z[1] < z[2]);
  // limites
  const w = afastarRotulos([0, 1, 2], 10, 5, 100);
  assert.ok(w[0] >= 5 && w[2] <= 100);
  const teto = afastarRotulos([98, 99, 100], 10, 0, 100);
  assert.ok(teto[2] <= 100 + 1e-9 && teto[1] - teto[0] >= 10 - 1e-9);
});

test('afastamento de rótulos em entradas aleatórias: sem sobreposição e sem trocar a ordem', () => {
  let semente = 7;
  const aleatorio = () => (semente = (semente * 16807) % 2147483647) / 2147483647;
  for (let caso = 0; caso < 300; caso++) {
    const n = 1 + Math.floor(aleatorio() * 14);
    const desejados = Array.from({ length: n }, () => Math.round(aleatorio() * 300));
    const y = afastarRotulos(desejados, 18, 0, 400);
    const ordem = desejados.map((v, i) => [v, i]).sort((a, b) => a[0] - b[0] || a[1] - b[1]).map(([, i]) => i);
    for (let k = 1; k < ordem.length; k++) {
      assert.ok(y[ordem[k]] - y[ordem[k - 1]] >= 18 - 1e-6, `caso ${caso}: ${desejados} → ${y}`);
    }
    assert.ok(y.every(v => v >= -1e-6 && v <= 400 + 1e-6), `caso ${caso} dentro dos limites`);
  }
});

test('série com lacuna quebra em trechos e nunca vira zero; zero de verdade continua valor', () => {
  const pontos = [{ valor: 1 }, { valor: 2 }, { valor: null }, { valor: undefined }, { valor: 0 }, { valor: NaN }, { valor: 3 }];
  const t = trechos(pontos);
  assert.deepEqual(t.map(x => x.map(p => p.indice)), [[0, 1], [4], [6]]);
  assert.deepEqual(t.flat().map(p => p.valor), [1, 2, 0, 3]);
  assert.deepEqual(lacunas(pontos), [{ de: 2, ate: 3 }, { de: 5, ate: 5 }]);
  assert.equal(caminhoDegraus([[0, 10], [5, 20]], 5), 'M0 10 L5 10 L5 20 L10 20');
});

test('barra 100%: percentuais pelo maior resto somam exatamente 100 e a última parte fecha na largura', () => {
  const r = barra100([{ valor: 1 }, { valor: 1 }, { valor: 1 }], 3, 600);
  assert.equal(r.somaConfere, true);
  assert.deepEqual(r.partes.map(p => p.percentual), [33.34, 33.33, 33.33]);
  assert.equal(r.partes.reduce((s, p) => s + Math.round(p.percentual * 100), 0), 10000);
  const ultima = r.partes.at(-1);
  assert.ok(Math.abs(ultima.x + ultima.largura - 600) < 1e-9);
  const zero = barra100([{ valor: 5 }, { valor: 0 }, { valor: 5 }], 10, 100);
  assert.equal(zero.partes[1].largura, 0, 'parte zero não ocupa espaço');
  const naoFecha = barra100([{ valor: 5 }, { valor: 4 }], 10, 100);
  assert.equal(naoFecha.somaConfere, false);
  assert.deepEqual(naoFecha.partes.map(p => p.percentual), [50, 40]);
  assert.deepEqual(naoFecha.partes.map(p => p.largura), [50, 40]);
  assert.equal(naoFecha.percentualSomado, 90);
  assert.equal(naoFecha.diferenca, 1);
  const zeros = barra100([{ valor: 0 }, { valor: 0 }], 10);
  assert.deepEqual(zeros.partes.map(p => p.percentual), [0, 0]);
  assert.equal(zeros.diferenca, 10);
  for (const valores of [[6, 5], [10, -1], [9, null]]) {
    const incerta = barra100(valores.map(valor => ({ valor })), 10);
    assert.equal(incerta.exibivel, false);
    assert.deepEqual(incerta.partes.map(p => p.largura), [0, 0]);
  }
});

test('barra 100% com os quatro trimestres reais do look-through: soma ao PL ao centavo e 100,00%', () => {
  for (const c of ['2025-12', '2026-03', '2026-06', '2026-09']) {
    const d = decomposicaoDoLookThrough(amostra('lookthrough-devedores-' + c));
    const r = barra100(d.partes, d.patrimonioLiquido, 1);
    assert.equal(r.somaConfere, true, c);
    assert.ok(Math.abs(r.soma - d.patrimonioLiquido) < 0.01, c);
    assert.equal(Math.round(r.partes.reduce((s, p) => s + p.percentual, 0) * 100), 10000, c);
    assert.ok(Math.abs(r.partes.at(-1).x + r.partes.at(-1).largura - 1) < 1e-12, c);
  }
});

test('texto: largura estimada cresce com o texto e o corte usa reticências', () => {
  assert.ok(larguraTexto('Fiagro Quatro Gerações', 13) > larguraTexto('Hohl', 13));
  assert.equal(encurtar('Hohl', 100), 'Hohl');
  const curto = encurtar('Fiagro Sete Aguas - NH Agro', 80, 12);
  assert.ok(curto.endsWith('…') && larguraTexto(curto, 12) <= 80);
});

test('o que mudou: entrou e saiu só quando o devedor falta num dos relatórios; empate do arredondamento é igual', () => {
  const antes = [{ chave: 'a', nome: 'A', percentualPl: 4 }, { chave: 'b', nome: 'B', percentualPl: 3 }, { chave: 'c', nome: 'C', percentualPl: 1 }];
  const depois = [{ chave: 'a', nome: 'A', percentualPl: 4.5 }, { chave: 'c', nome: 'C', percentualPl: 1 }, { chave: 'd', nome: 'D', percentualPl: 2 }];
  const l = compararTrimestres(antes, depois, 2);
  const por = Object.fromEntries(l.map(x => [x.chave, x]));
  assert.equal(por.a.classe, 'subiu');
  assert.equal(por.b.classe, 'saiu');
  assert.equal(por.b.depois, null, 'saída não vira zero');
  assert.equal(por.d.classe, 'entrou');
  assert.equal(por.d.antes, null);
  assert.equal(por.c, undefined, 'fora dos 2 maiores dos dois lados');
  assert.equal(compararTrimestres([{ chave: 'x', nome: 'X', percentualPl: 2 }], [{ chave: 'x', nome: 'X', percentualPl: 2.04 }])[0].classe, 'igual');
  assert.deepEqual(dominioDoSlope(l), { lo: 2, hi: 5 });
});

test('o que mudou com os relatórios reais de 06/2026 e 09/2026', () => {
  const jun = devedoresDaExposicao(amostra('exposicao-2026-06'));
  const set = devedoresDaExposicao(amostra('exposicao-2026-09'));
  const l = compararTrimestres(jun, set, 10);
  assert.ok(l.length >= 10);
  for (const x of l) {
    assert.ok(['entrou', 'saiu', 'subiu', 'caiu', 'igual'].includes(x.classe));
    if (x.classe === 'entrou') assert.ok(!jun.some(d => d.chave === x.chave));
    if (x.classe === 'saiu') assert.ok(!set.some(d => d.chave === x.chave));
  }
});

test('comparação trimestral: linha presente com percentual ausente não vira saída', () => {
  const jun = amostra('exposicao-2026-06'), set = amostra('exposicao-2026-09');
  const chave = 'fiagroquatrogeracoes';
  const completo = prepararComparacaoExposicoes(jun, set);
  assert.equal(completo.estado, 'completa');
  assert.equal(completo.linhas.find(l => l.chave === chave).classe, 'subiu');
  for (const v of [null, undefined, NaN, Infinity, -1, '0']) {
    const incompleto = { ...set, devedores: set.devedores.map(d => d.chave === chave ? { ...d, percentualPl: v } : d) };
    assert.ok(incompleto.devedores.some(d => d.chave === chave));
    const r = prepararComparacaoExposicoes(jun, incompleto);
    assert.equal(r.estado, 'incompleta');
    assert.deepEqual(r.lacunas, [{ competencia: '2026-09', quantidade: 1 }]);
    assert.deepEqual(r.linhas, []);
    assert.deepEqual(compararTrimestres(jun.devedores, incompleto.devedores), []);
  }
});

test('comparação trimestral: entrada falsa, lacunas fora do ranking e zero explícito', () => {
  const jun = amostra('exposicao-2026-06'), set = amostra('exposicao-2026-09');
  const chave = 'fiagroquatrogeracoes';
  const removerPercentual = (e, chave) => ({ ...e, devedores: e.devedores.map(d =>
    d.chave === chave ? { ...d, percentualPl: null } : d) });
  const r = prepararComparacaoExposicoes(removerPercentual(jun, chave), removerPercentual(set, set.devedores.at(-1).chave));
  assert.deepEqual(r.lacunas, [{ competencia: '2026-06', quantidade: 1 }, { competencia: '2026-09', quantidade: 1 }]);
  assert.equal(r.estado, 'incompleta');
  assert.deepEqual(r.linhas, []);
  const zero = { ...set, devedores: set.devedores.map(d => d.chave === chave ? { ...d, percentualPl: 0 } : d) };
  assert.equal(contarLacunasPercentual(zero.devedores), 0);
  const z = prepararComparacaoExposicoes(jun, zero);
  assert.equal(z.estado, 'completa');
  assert.equal(z.linhas.find(l => l.chave === chave).classe, 'caiu');
  assert.equal(z.linhas.find(l => l.chave === chave).depois, 0);
  assert.equal(prepararComparacaoExposicoes(null, set).estado, 'ausente');
});

test('linha do tempo: meses contínuos, mês que falta vira SEM_DADO e só PRESENTE tem valor', () => {
  const m = mesesContinuos([
    { competencia: '2026-03', situacao: 'PRESENTE', percentualPl: 1.5 },
    { competencia: '2025-12', situacao: 'PRESENTE', percentualPl: 2 },
    { competencia: '2026-01', situacao: 'SEM_RELATORIO', percentualPl: null },
  ]);
  assert.deepEqual(m.map(x => [x.competencia, x.situacao, x.valor]),
    [['2025-12', 'PRESENTE', 2], ['2026-01', 'SEM_RELATORIO', null], ['2026-02', 'SEM_DADO', null], ['2026-03', 'PRESENTE', 1.5]]);
  const real = mesesContinuos(amostra('linha-do-tempo-hohl').pontos);
  const jul = real.find(x => x.competencia === '2026-07');
  assert.equal(jul.situacao, 'SEM_RELATORIO');
  assert.equal(jul.valor, null);
  assert.equal(trechos(real).length, 2, 'o mês sem relatório quebra a linha em dois trechos');
});

test('série longa: um traço por regime, troca em 06/2025 e cota incoerente fora do desenho', () => {
  const s = amostra('serie-longa');
  const m = mesesDaSerie(s);
  assert.equal(m.length, 57);
  assert.equal(m[0].competencia, '2022-02');
  assert.equal(inicioDoRegime(m, 'FIAGRO'), '2025-06');
  const jun = m.find(x => x.competencia === '2025-06');
  assert.equal(jun.regimes.FII, null);
  assert.equal(jun.regimes.FIAGRO.cota, null);
  assert.equal(jun.regimes.FIAGRO.cotaIncoerente, true);
  assert.ok(jun.regimes.FIAGRO.cotaDeclarada > 1e9, 'o valor declarado fica guardado para a tabela');
  const lac = mesesDaSerie({ serie: [{ competencia: '2024-01', situacao: 'INFORMADO', pontos: [{ regime: 'FII', patrimonioLiquido: 1 }] },
    { competencia: '2024-03', situacao: 'INFORMADO', pontos: [{ regime: 'FII', patrimonioLiquido: 2 }] }] });
  assert.deepEqual(lac.map(x => x.regimes.FII?.pl ?? null), [1, null, 2], 'mês ausente é lacuna, não zero nem vizinho repetido');
});

test('comparador: células por fundo e competência, sem número fica null', () => {
  const c = amostra('comparador');
  const p = porFundo(c.fundos, c.competencias);
  assert.deepEqual(p.map(f => f.ticker), ['RURA11', 'KNCA11', 'XPAG11']);
  const rura = p[0].celulas;
  assert.equal(rura.find(x => x.competencia === '2025-06').total, null);
  const set = rura.find(x => x.competencia === '2026-09');
  assert.equal(set.total, 80.56);
  assert.equal(set.credito, 53.98);
  assert.ok(Math.abs(set.cotas - 26.58) < 1e-9);
});

test('adaptadores: confiança mais baixa, divergência pelo livro, dumbbell só com os dois valores', () => {
  assert.equal(confiancaMaisBaixa({ ativosNaCda: [{ confianca: 'ALTA' }, { confianca: 'MEDIA' }] }), 'MEDIA');
  assert.equal(confiancaMaisBaixa({ ativosNaCda: [] }), null);
  const itens = devedoresDaExposicao(amostra('exposicao-2026-09'), amostra('divergencias-2026-09'));
  const q = itens.find(d => d.chave === 'fiagroquatrogeracoes');
  assert.equal(q.percentualPl, 5);
  assert.match(q.divergencia, /valor diferente/);
  assert.equal(devedoresDaExposicao(amostra('exposicao-2026-09'), amostra('divergencias-2026-09'))
    .filter(d => d.divergencia).length > 0, true);
  const sem = devedoresDaExposicao(amostra('exposicao-2026-09'), { competencia: '2026-06', divergencias: [{ relatorio: { linhas: [{ ordem: 1 }] } }] });
  assert.ok(sem.every(d => d.divergencia === null), 'livro de outra competência não marca nada');
  const dv = divergenciasDeValor(amostra('divergencias-2026-09'));
  const quatro = dv.find(d => d.nome === 'Fiagro Quatro Gerações');
  assert.equal(quatro.relatorio.valorMilhoes, 82.6);
  assert.ok(Math.abs(quatro.cda.valorMilhoes - 79.21054132) < 1e-6);
  assert.equal(quatro.cda.onde, 'LISTA_ATIV/COTAS[9]');
  const dif = diferenca(82.6, 79.21, 1645.13);
  assert.ok(Math.abs(dif.milhoes - 3.39) < 1e-9);
  assert.ok(Math.abs(dif.pontosDoPl - 0.2060627) < 1e-6);
  assert.deepEqual(diferenca(79.21, 82.6), { milhoes: dif.milhoes, pontosDoPl: null }, 'a diferença não tem lado');
  assert.equal(diferenca(null, 1), null);
});

test('sparklines: trimestre em que o devedor não aparece fica null', () => {
  const m = sparklinesPorDevedor(['2025-12', '2026-03', '2026-06', '2026-09'].map(c => amostra('exposicao-' + c)));
  const consentini = m.get('fiagroconsentini');
  assert.deepEqual(consentini.map(p => p.valor), [null, null, null, 4]);
  assert.equal(m.get('hohl').length, 4);
  assert.ok(m.get('hohl').every(p => Number.isFinite(p.valor)));
});

test('ordenação dos devedores: maior %PL primeiro, empate por valor e depois pelo nome', () => {
  const o = ordenarDevedores([{ nome: 'B', percentualPl: 2, valorMilhoes: 1 }, { nome: 'A', percentualPl: 2, valorMilhoes: 1 },
    { nome: 'C', percentualPl: 3 }, { nome: 'D', percentualPl: null }]);
  assert.deepEqual(o.map(d => d.nome), ['C', 'A', 'B']);
});
