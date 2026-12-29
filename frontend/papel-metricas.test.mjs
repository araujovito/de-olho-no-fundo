// Contas das telas de FIIs de papel: nada inventado, denominador explícito, nenhum ticker fixo.
import test from 'node:test';
import assert from 'node:assert/strict';
import { razao, composicaoPorTipo, maioresPosicoes, concentracaoPorPosicao, vencimentosPorAno, metricasDoFundo,
  competenciasDoGrupo, selecaoDoComparador, paginaComparador, classificarCatalogo, historicoPapel, MAXIMO_COMPARADOS,
  FILTROS_CATALOGO, ORDENS_CATALOGO } from './app/papel-metricas.mjs';
import { amostraFiisPapel } from './scripts/amostras-fiis-papel.mjs';

const a = (ordem, tipo, valor, extra = {}) => ({ ordem, tipo, valor, ...extra });
const carteira = [a(1, 'CRI/CRA', 300, { codigoTitulo: '26A0000001', dataVencimento: '2030-01-15' }),
  a(2, 'FII', 100), a(3, 'CRI/CRA', 500, { dataVencimento: '2030-06-01' }), a(4, null, 100), a(5, 'CRI/CRA', 0)];

test('razão: sem denominador positivo ou sem numerador não há número', () => {
  assert.equal(razao(1, 4), 0.25);
  for (const [x, y] of [[1, 0], [1, null], [null, 4], [undefined, 4], [1, -2], [NaN, 4], ['1', 4]]) assert.equal(razao(x, y), null);
  assert.equal(razao(0, 4), 0);
});

test('composição por tipo: soma fecha no total, tipo vazio é dito, a lista original não muda', () => {
  const copia = JSON.stringify(carteira);
  const c = composicaoPorTipo(carteira);
  assert.deepEqual(c.map(g => [g.tipo, g.valor, g.posicoes]), [['CRI/CRA', 800, 3], ['FII', 100, 1], ['Tipo não informado', 100, 1]]);
  assert.equal(c.reduce((s, g) => s + g.fracao, 0), 1);
  assert.equal(JSON.stringify(carteira), copia);
  assert.deepEqual(composicaoPorTipo([]), []);
  assert.equal(composicaoPorTipo([a(1, 'FII', 0)])[0].fracao, null);
});

test('maiores posições e concentração: por linha do informe, com faixa impossível sem número', () => {
  assert.deepEqual(maioresPosicoes(carteira, 2).map(p => [p.ordem, p.fracao]), [[3, 0.5], [1, 0.3]]);
  const c = concentracaoPorPosicao(carteira);
  assert.equal(c.posicoes, 5); assert.equal(c.total, 1000);
  assert.deepEqual(c.faixas, [{ n: 1, valor: 500, fracao: 0.5 }, { n: 5, valor: 1000, fracao: 1 }, { n: 10, valor: null, fracao: null }]);
  assert.deepEqual(concentracaoPorPosicao([]).faixas.map(f => f.fracao), [null, null, null]);
  // empate de valor: vale a ordem do informe
  assert.deepEqual(maioresPosicoes([a(2, 'FII', 10), a(1, 'FII', 10)], 1).map(p => p.ordem), [1]);
});

test('vencimentos: só o que tem data entra por ano; o resto fica contado à parte', () => {
  const v = vencimentosPorAno(carteira);
  assert.deepEqual(v.anos, [{ ano: '2030', valor: 800, posicoes: 2, fracao: 0.8 }]);
  assert.deepEqual(v.semData, { valor: 200, posicoes: 3, fracao: 0.2 });
  assert.deepEqual(v.comData, { valor: 800, posicoes: 2 });
  assert.deepEqual(vencimentosPorAno([a(1, 'FII', 5, { dataVencimento: 'data inválida' })]).anos, []);
});

test('métricas padronizadas: resumo não inventa carteira, ausência fica null e cada grupo leva a sua data', () => {
  const mensal = { competencia: '2026-11-01', versao: 2, patrimonioLiquido: 1000, valorAtivo: 1100, numeroCotistas: 50, valorPatrimonialCota: null };
  const trimestral = { dataReferencia: '2026-09-30', versao: 1, posicoes: 5, valorTotal: 1000 };
  const resumo = metricasDoFundo({ ticker: 'ABCD11', nome: 'X', mensal, trimestral });
  assert.equal(resumo.mensal.patrimonioPorCotista, 20);
  assert.equal(resumo.mensal.ativoSobrePatrimonio, 1.1);
  assert.equal(resumo.mensal.valorPatrimonialCota, null);
  assert.equal(resumo.trimestral.posicoes, 5);
  for (const k of ['posicoesCredito', 'fracaoCredito', 'fracaoCreditoSemCodigo', 'maiorPosicao', 'cincoMaiores', 'dezMaiores'])
    assert.equal(resumo.trimestral[k], null, k);
  const ficha = metricasDoFundo({ ticker: 'ABCD11', mensal, trimestral, ativos: carteira });
  assert.equal(ficha.trimestral.posicoesCredito, 3);
  assert.equal(ficha.trimestral.fracaoCredito, 0.8);
  assert.equal(ficha.trimestral.fracaoCreditoSemCodigo, 0.625);
  assert.equal(ficha.trimestral.maiorPosicao, 0.5);
  assert.equal(ficha.trimestral.cincoMaiores, 1);
  assert.equal(ficha.trimestral.dezMaiores, null);
  const vazio = metricasDoFundo({ ticker: 'ABCD11', mensal: null, trimestral: null, ativos: [] });
  assert.equal(vazio.mensal, null); assert.equal(vazio.trimestral, null);
  // carteira sem CRI/CRA: não existe "fração sem código" de um total zero
  assert.equal(metricasDoFundo({ mensal, trimestral, ativos: [a(1, 'FII', 10)] }).trimestral.fracaoCreditoSemCodigo, null);
  assert.equal(metricasDoFundo({ mensal: { ...mensal, numeroCotistas: 0 }, trimestral }).mensal.patrimonioPorCotista, null);
});

test('competências do grupo: iguais só quando todos têm o informe e na mesma data', () => {
  const f = (m, t) => ({ mensal: m && { competencia: m }, trimestral: t && { dataReferencia: t } });
  const g = competenciasDoGrupo([f('2026-11-01', '2026-09-30'), f('2026-10-01', '2026-09-30'), f('2026-11-01', null)]);
  assert.deepEqual(g.mensal, { datas: ['2026-11-01', '2026-10-01'], ausentes: 0, iguais: false });
  assert.deepEqual(g.trimestral, { datas: ['2026-09-30'], ausentes: 1, iguais: false });
  assert.equal(competenciasDoGrupo([f('2026-11-01', '2026-09-30'), f('2026-11-01', '2026-09-30')]).mensal.iguais, true);
  assert.equal(competenciasDoGrupo([]).mensal.iguais, false);
});

test('seleção do comparador: só fundos do catálogo recebido, sem repetição, até quatro, sem ticker fixo no código', () => {
  const catalogo = ['AAAA11', 'BBBB11', 'CCCC11', 'DDDD11', 'EEEE11'].map(ticker => ({ ticker }));
  assert.equal(MAXIMO_COMPARADOS, 4);
  assert.deepEqual(selecaoDoComparador('bbbb11, AAAA11,bbbb11', catalogo), { escolhidos: ['BBBB11', 'AAAA11'], recusados: [], excedentes: [] });
  assert.deepEqual(selecaoDoComparador(['AAAA11', 'ZZZZ11,<script>'], catalogo).recusados, ['ZZZZ11', '<SCRIPT>']);
  const cinco = selecaoDoComparador('AAAA11,BBBB11,CCCC11,DDDD11,EEEE11', catalogo);
  assert.deepEqual(cinco.escolhidos, ['AAAA11', 'BBBB11', 'CCCC11', 'DDDD11']); assert.deepEqual(cinco.excedentes, ['EEEE11']);
  for (const vazio of [undefined, null, '', ' , ', 42, {}]) assert.deepEqual(selecaoDoComparador(vazio, catalogo).escolhidos, []);
  assert.deepEqual(selecaoDoComparador('KNCR11', catalogo).escolhidos, []);
  assert.equal(paginaComparador(['AAAA11', 'BBBB11']), '/fundos-papel/comparar?fundos=AAAA11,BBBB11');
  assert.equal(paginaComparador(), '/fundos-papel/comparar');
});

test('classificação do catálogo: quem não tem o número vai para o fim, sem virar zero', () => {
  const itens = [{ ticker: 'CCCC11', mensal: { patrimonioLiquido: 5, numeroCotistas: 9, competencia: '2026-10-01' }, trimestral: { posicoes: 3 } },
    { ticker: 'AAAA11', mensal: null, trimestral: { posicoes: 8 } },
    { ticker: 'BBBB11', mensal: { patrimonioLiquido: 7, numeroCotistas: 2, competencia: '2026-11-01' }, trimestral: null }];
  const ordem = (o, f) => classificarCatalogo(itens, { ordem: o, filtro: f }).map(i => i.ticker);
  assert.deepEqual(ordem('ticker'), ['AAAA11', 'BBBB11', 'CCCC11']);
  assert.deepEqual(ordem('patrimonio'), ['BBBB11', 'CCCC11', 'AAAA11']);
  assert.deepEqual(ordem('cotistas'), ['CCCC11', 'BBBB11', 'AAAA11']);
  assert.deepEqual(ordem('posicoes'), ['AAAA11', 'CCCC11', 'BBBB11']);
  assert.deepEqual(ordem('recente'), ['BBBB11', 'CCCC11', 'AAAA11']);
  assert.deepEqual(ordem('ordem-desconhecida', 'filtro-desconhecido'), ['AAAA11', 'BBBB11', 'CCCC11']);
  assert.deepEqual(ordem('ticker', 'com-carteira'), ['AAAA11', 'CCCC11']);
  assert.deepEqual(ordem('ticker', 'sem-carteira'), ['BBBB11']);
  assert.deepEqual(ordem('patrimonio', 'sem-mensal'), ['AAAA11']);
  assert.deepEqual(itens.map(i => i.ticker), ['CCCC11', 'AAAA11', 'BBBB11']);
  assert.ok(Object.keys(FILTROS_CATALOGO).includes('todos') && Object.keys(ORDENS_CATALOGO).includes('ticker'));
});

test('histórico: só série do próprio fundo, com competências válidas e sem repetição', () => {
  const p = (competencia, extra = {}) => ({ competencia, versao: 1, patrimonioLiquido: 10, ...extra });
  const ok = historicoPapel({ modo: 'api', dados: { ticker: 'AAAA11', pontos: [p('2026-11-01'), p('2026-09-01')] } }, 'AAAA11');
  assert.deepEqual(ok.map(x => x.competencia), ['2026-09-01', '2026-11-01']);
  for (const r of [{ modo: 'ausente' }, { modo: 'api', dados: { ticker: 'BBBB11', pontos: [] } },
    { modo: 'api', dados: { ticker: 'AAAA11', pontos: [p('2026-11-01'), p('2026-11-01')] } },
    { modo: 'api', dados: { ticker: 'AAAA11', pontos: [p('11/2026')] } }, { modo: 'api', dados: { ticker: 'AAAA11' } }])
    assert.equal(historicoPapel(r, 'AAAA11'), null);
});

test('as amostras de teste cobrem os estados que a tela precisa mostrar', () => {
  const lista = amostraFiisPapel('/api/fundos/papel');
  const fichas = lista.map(f => amostraFiisPapel('/api/fundos/papel/' + f.ticker));
  const m = Object.fromEntries(fichas.map(f => [f.ticker, metricasDoFundo(f)]));
  assert.equal(m.KNSC11.trimestral, null);                     // sem carteira importada
  assert.equal(m.MXRF11.trimestral.fracaoCreditoSemCodigo, 1); // CRI/CRA sem código
  assert.equal(m.KNCR11.trimestral.fracaoCreditoSemCodigo, 0);
  assert.equal(m.FICT11.mensal.valorAtivo, null);              // campo não divulgado (o único que o banco aceita nulo)
  assert.equal(m.FICT11.trimestral.dezMaiores, null);          // carteira menor que a faixa
  assert.ok(m.KNCR11.trimestral.dezMaiores > 0.9);
  assert.equal(competenciasDoGrupo(fichas).mensal.iguais, false); // competências diferentes
  assert.ok(fichas.every(f => f.nome.startsWith('Amostra fictícia')));
});
