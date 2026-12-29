// Catálogo de FIIs de papel: leitura da URL, recorte, verbete e gráfico de patrimônio. Tickers fixos só aqui, no teste.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { recorteDaUrl, fundosExibidos, contagemDeFundos, cnpjDeLeitura, verbeteDoFundo, patrimoniosDosFundos, tickersAntigos,
  buscarFundos }
  from './app/fundos-papel/catalogo.mjs';
import { PatrimonioDosFundos, mesesDasBarras } from './app/graficos/papel/PatrimonioDosFundos.mjs';
import { catalogoPapel, FUNDOS_PAPEL } from './app/fundos-papel.mjs';
import { amostraFiisPapel } from './scripts/amostras-fiis-papel.mjs';

const { itens } = catalogoPapel({ modo: 'api', dados: amostraFiisPapel('/api/fundos/papel') });
const tickers = lista => lista.map(f => f.ticker);
const fonte = h('p', { className: 'linha-fonte' }, 'Fonte de teste');
const grafico = fundos => renderToStaticMarkup(h(PatrimonioDosFundos, { titulo: 'Patrimônio dos fundos', fonte, fundos }));

test('URL: valores válidos passam; desconhecidos, repetidos ou de outro tipo caem no padrão', () => {
  assert.deepEqual(recorteDaUrl({}), { busca: '', filtro: 'todos', ordem: 'ticker', recortado: false });
  assert.deepEqual(recorteDaUrl(undefined), { busca: '', filtro: 'todos', ordem: 'ticker', recortado: false });
  assert.deepEqual(recorteDaUrl({ busca: '  kncr ', filtro: 'sem-carteira', ordem: 'patrimonio' }),
    { busca: 'kncr', filtro: 'sem-carteira', ordem: 'patrimonio', recortado: true });
  assert.deepEqual(recorteDaUrl({ busca: ['a', 'b'], filtro: 'toString', ordem: ['patrimonio'] }),
    { busca: '', filtro: 'todos', ordem: 'ticker', recortado: false });
  assert.equal(recorteDaUrl({ filtro: '__proto__' }).filtro, 'todos');
  assert.equal(recorteDaUrl({ busca: 'x'.repeat(500) }).busca.length, 100);
  assert.equal(recorteDaUrl({ ordem: 'cotistas' }).recortado, true);
  assert.equal(recorteDaUrl({ busca: '   ' }).recortado, false);
});

test('recorte: a lista vem da API, inclusive o fundo que não está no cadastro do frontend', () => {
  // a amostra cresce com o catálogo: o esperado é derivado dela, não de uma lista escrita aqui
  assert.deepEqual(tickers(fundosExibidos(itens, recorteDaUrl({}))), tickers(itens));
  assert.ok(itens.length >= 4);
  assert.ok(tickers(itens).includes('FICT11') && !FUNDOS_PAPEL.some(f => f.ticker === 'FICT11'));
  assert.deepEqual(tickers(fundosExibidos(itens, recorteDaUrl({ filtro: 'sem-carteira' }))), tickers(itens.filter(f => f.trimestral === null)));
  assert.deepEqual(tickers(itens.filter(f => f.trimestral === null)), ['KNSC11']);
  const porPatrimonio = fundosExibidos(itens, recorteDaUrl({ ordem: 'patrimonio' })).map(f => f.mensal.patrimonioLiquido);
  assert.deepEqual(porPatrimonio, [...porPatrimonio].sort((a, b) => b - a));
  assert.equal(porPatrimonio.length, itens.length);
  const kn = fundosExibidos(itens, recorteDaUrl({ busca: 'kn', ordem: 'cotistas' }));
  assert.ok(kn.length >= 2 && kn.every(f => f.ticker.startsWith('KN')));
  assert.ok(kn.every((f, i) => i === 0 || kn[i - 1].mensal.numeroCotistas >= f.mensal.numeroCotistas));
  assert.deepEqual(tickers(fundosExibidos(itens, recorteDaUrl({ busca: '11222333000181' }))), ['FICT11']);
  assert.deepEqual(fundosExibidos(itens, recorteDaUrl({ busca: 'nenhum fundo assim' })), []);
});

test('recorte sem os números da API: só a busca vale, filtro e ordem não fingem saber dos informes', () => {
  const cadastro = catalogoPapel({ modo: 'erro' }).itens;
  const pedido = recorteDaUrl({ filtro: 'sem-carteira', ordem: 'patrimonio' });
  assert.deepEqual(tickers(fundosExibidos(cadastro, pedido, false)), tickers(cadastro));
  assert.equal(fundosExibidos(cadastro, recorteDaUrl({ busca: tickers(cadastro)[0] }), false).length, 1);
});

test('ticker antigo: a busca acha o fundo atual; identidade é opcional e alias malformado é ignorado', () => {
  const atual = { ticker: 'ABCD11', cnpjClasse: '11222333000181', nome: 'Fundo de teste',
    identidade: { aliases: [{ ticker: 'wxyz11', fimExclusivo: '2026-01-01', fonteUrl: null }, { ticker: 'ABCD11' }, { ticker: 'WXYZ11' },
      { ticker: 'ruim' }, null, 'WXYZ11'] } };
  const outro = { ticker: 'EFGH11', cnpjClasse: '16706958000132', nome: 'Outro fundo' };
  assert.deepEqual(tickersAntigos(atual), ['WXYZ11']);
  for (const f of [outro, { ticker: 'EFGH11', identidade: null }, { ticker: 'EFGH11', identidade: { aliases: 'WXYZ11' } }])
    assert.deepEqual(tickersAntigos(f), []);
  assert.deepEqual(tickers(buscarFundos([atual, outro], 'wxyz')), ['ABCD11']);
  assert.deepEqual(tickers(buscarFundos([outro, atual], '')), ['EFGH11', 'ABCD11']);
  assert.deepEqual(tickers(buscarFundos([outro, atual], 'fundo')), ['EFGH11', 'ABCD11']);
  assert.deepEqual(buscarFundos([atual, outro], 'QRST11'), []);
  assert.deepEqual(verbeteDoFundo(atual).antigos, ['WXYZ11']);
  assert.deepEqual(verbeteDoFundo(outro, false).antigos, []);
});

test('contagem: o total é o que a API serviu, com singular e plural', () => {
  assert.equal(contagemDeFundos(4, 4), '4 fundos');
  assert.equal(contagemDeFundos(1, 4), '1 de 4 fundos');
  assert.equal(contagemDeFundos(0, 7), '0 de 7 fundos');
  assert.equal(contagemDeFundos(1, 1), '1 fundo');
  assert.equal(contagemDeFundos(0, 0), '0 fundos');
});

test('CNPJ de leitura: pontuado; fora do formato não é escrito', () => {
  assert.equal(cnpjDeLeitura('16706958000132'), '16.706.958/0001-32');
  assert.equal(cnpjDeLeitura('12ABC34501DE35'), '12.ABC.345/01DE-35');
  for (const v of ['123', null, undefined, 16706958000132]) assert.equal(cnpjDeLeitura(v), null);
});

test('verbete: cada número sob o informe de onde saiu; ausência é null, nunca zero', () => {
  const por = t => verbeteDoFundo(itens.find(f => f.ticker === t));
  const kncr = por('KNCR11');
  assert.equal(kncr.cnpj, '16.706.958/0001-32');
  assert.deepEqual(kncr.grupos.map(g => [g.tipo, g.informe && (g.informe.competencia ?? g.informe.dataReferencia)]),
    [['mensal', '2026-11-01'], ['trimestral', '2026-09-30']]);
  assert.deepEqual(kncr.grupos.flatMap(g => g.itens), [
    { rotulo: 'Patrimônio líquido', valor: 'R$ 1.685,00 mi' }, { rotulo: 'Cotistas', valor: '60.350' },
    { rotulo: 'Posições declaradas', valor: '12' }, { rotulo: 'Soma das posições', valor: 'R$ 1.685,00 mi' }]);
  const knsc = por('KNSC11');
  assert.equal(knsc.grupos[1].informe, null);
  assert.deepEqual(knsc.grupos[1].itens.map(i => i.valor), [null, null]);
  assert.equal(por('FICT11').grupos[0].informe.competencia, '2026-10-01');
  // informe presente com campo vazio: só aquele campo fica sem número
  const parcial = verbeteDoFundo({ ticker: 'ABCD11', cnpjClasse: 'x', nome: '  ', mensal: { competencia: '2026-11-01', versao: 1,
    patrimonioLiquido: null, numeroCotistas: 0 }, trimestral: null });
  assert.equal(parcial.nome, null); assert.equal(parcial.cnpj, null);
  assert.deepEqual(parcial.grupos[0].itens.map(i => i.valor), [null, '0']);
});

test('verbete sem os números da API: só a identidade conferida', () => {
  const v = verbeteDoFundo(FUNDOS_PAPEL[0], false);
  assert.equal(v.grupos, null);
  assert.equal(v.ticker, FUNDOS_PAPEL[0].ticker);
  assert.equal(v.nome, null);
});

test('linhas do gráfico: sem informe mensal, competência e valor ficam nulos', () => {
  const linhas = patrimoniosDosFundos([...itens, { ticker: 'ABCD11', mensal: null, trimestral: null }]);
  assert.deepEqual(linhas.at(-1), { ticker: 'ABCD11', nome: null, competencia: null, patrimonioLiquido: null, semInforme: true });
  assert.deepEqual(linhas.find(l => l.ticker === 'FICT11'),
    { ticker: 'FICT11', nome: 'Amostra fictícia FICT11', competencia: '2026-10-01', patrimonioLiquido: 390e6, semInforme: false });
});

test('meses das barras: iguais só quando todos têm valor e são do mesmo mês', () => {
  const linhas = patrimoniosDosFundos(itens);
  assert.deepEqual(mesesDasBarras(linhas), { datas: ['2026-11-01', '2026-10-01'], semInforme: 0, semValor: 0, iguais: false });
  assert.ok(linhas.filter(l => l.competencia === '2026-10-01').every(l => l.ticker === 'FICT11'));
  const mesmos = linhas.filter(l => l.ticker !== 'FICT11');
  assert.equal(mesesDasBarras(mesmos).iguais, true);
  assert.equal(mesesDasBarras([...mesmos, { ticker: 'ABCD11', competencia: null, patrimonioLiquido: null, semInforme: true }]).iguais, false);
});

test('gráfico: figura com title, desc, duas versões, tabela equivalente e linha de fonte', () => {
  const html = grafico(patrimoniosDosFundos(itens));
  assert.match(html, /^<figure class="gf" data-grafico="patrimonio"/);
  const svgs = html.match(/<svg [^>]*>/g) ?? [];
  assert.equal(svgs.length, 2, 'versão larga e compacta');
  for (const svg of svgs) {
    assert.match(svg, /role="img"/);
    const [, t, d] = svg.match(/aria-labelledby="([^" ]+) ([^"]+)"/);
    assert.match(html, new RegExp(`<title id="${t}">[^<]+</title>`));
    assert.match(html, new RegExp(`<desc id="${d}">[^<]{20,}</desc>`));
  }
  assert.match(html, /<details><summary>Ver os números em tabela<\/summary>/);
  assert.match(html, /<table class="densa"><caption>Patrimônio dos fundos<\/caption><thead><tr><th scope="col"/);
  assert.match(html, /<th scope="row" class="fixa">KNCR11<\/th><td>11\/2026<\/td><td class="numero">1\.685,00<\/td>/);
  assert.match(html, /<p class="linha-fonte">Fonte de teste<\/p><\/figure>$/);
});

test('gráfico: meses diferentes ficam ditos no cabeçalho, na nota, na descrição e ao lado de cada valor', () => {
  const html = grafico(patrimoniosDosFundos(itens));
  assert.equal((html.match(/data-marca="patrimonio"/g) ?? []).length, 2 * itens.length, 'uma barra por fundo em cada versão');
  assert.match(html, /<p class="gf-cab">Meses diferentes: 10\/2026, 11\/2026 · R\$ milhões<\/p>/);
  assert.match(html, /Os valores não são todos do mesmo mês: o mês de cada informe vai escrito ao lado do valor\./);
  assert.match(html, />R\$ 390,00 mi · 10\/2026</);
  assert.match(html, />R\$ 1\.685,00 mi · 11\/2026</);
  assert.match(html, /<desc[^>]*>[^<]*FICT11 R\$ 390,00 mi em 10\/2026[^<]*Os valores não são todos do mesmo mês\./);
  // toda barra parte do mesmo x em cada versão (o zero da escala)
  const inicios = new Set([...html.matchAll(/<path d="M([\d.]+) [\d.]+H[^"]*" fill="[^"]*" data-marca="patrimonio"/g)].map(m => m[1]));
  assert.deepEqual([...inicios].sort(), ['0', '84']);
});

test('gráfico: mesmo mês em todos não repete o mês em cada linha', () => {
  const html = grafico(patrimoniosDosFundos(itens.filter(f => f.ticker !== 'FICT11')));
  assert.match(html, /<p class="gf-cab">Informe mensal de 11\/2026 · R\$ milhões<\/p>/);
  assert.doesNotMatch(html, /mi · 11\/2026/);
  assert.doesNotMatch(html, /class="gf-nota"/);
});

test('gráfico: fundo sem informe ou sem o número fica na lista, com a palavra e sem barra; nunca zero', () => {
  const linhas = [...patrimoniosDosFundos(itens.filter(f => f.ticker === 'KNCR11')),
    { ticker: 'ABCD11', nome: null, competencia: null, patrimonioLiquido: null, semInforme: true },
    { ticker: 'EFGH11', nome: null, competencia: '2026-11-01', patrimonioLiquido: null, semInforme: false }];
  const html = grafico(linhas);
  assert.equal((html.match(/data-marca="patrimonio"/g) ?? []).length, 2, 'só o fundo com número tem barra');
  assert.match(html, />sem informe mensal</);
  assert.match(html, />patrimônio não divulgado</);
  assert.match(html, /1 fundo sem informe mensal importado aparece na lista sem barra\./);
  assert.match(html, /1 informe não traz o patrimônio/);
  assert.match(html, /<th scope="row" class="fixa">ABCD11<\/th><td>sem informe mensal<\/td><td class="numero">não divulgado<\/td>/);
  assert.match(html, /<th scope="row" class="fixa">EFGH11<\/th><td>11\/2026<\/td><td class="numero">não divulgado<\/td>/);
  assert.doesNotMatch(html, /R\$ 0,00/);
});

test('gráfico: sem nenhum patrimônio não há figura; lista longa é cortada no desenho e inteira na tabela', () => {
  assert.equal(grafico([{ ticker: 'ABCD11', nome: null, competencia: null, patrimonioLiquido: null, semInforme: true }]), '');
  assert.equal(grafico([]), '');
  const muitos = Array.from({ length: 20 }, (_, i) => ({ ticker: 'AAA' + String.fromCharCode(65 + i) + '11', nome: null,
    competencia: '2026-11-01', patrimonioLiquido: (i + 1) * 1e6, semInforme: false }));
  const html = grafico(muitos);
  assert.equal((html.match(/data-marca="patrimonio"/g) ?? []).length, 32);
  assert.equal((html.match(/<th scope="row"/g) ?? []).length, 20);
  assert.match(html, /A figura desenha os 16 primeiros da lista; a tabela traz os 20\./);
});

test('gráfico: sem cor fixa, sem animação, sem canto arredondado e sem vermelho/verde', () => {
  const html = grafico(patrimoniosDosFundos(itens));
  assert.doesNotMatch(html, /#[0-9a-fA-F]{3,8}\b(?![-\w])/, 'cor só por variável CSS');
  assert.doesNotMatch(html, /rgb\(|hsl\(|\b(red|green|crimson|tomato)\b/i);
  assert.doesNotMatch(html, /animation|transition|@keyframes|<animate/i);
  assert.doesNotMatch(html, /gradient|filter=|drop-shadow|box-shadow/i);
  assert.doesNotMatch(html, /<path d="[^"]*Q/, 'barra de canto reto');
});

test('página e gráfico do catálogo não fixam ticker nem falam em quantidade de pilotos', () => {
  for (const arquivo of ['app/fundos-papel/page.jsx', 'app/fundos-papel/catalogo.mjs', 'app/fundos-papel/selecao.jsx',
    'app/graficos/papel/PatrimonioDosFundos.mjs']) {
    const fonteDoArquivo = readFileSync(new URL('./' + arquivo, import.meta.url), 'utf8');
    // RURA11 é o link de volta para o fundo de origem do site, não um item do catálogo
    assert.deepEqual((fonteDoArquivo.match(/\b[A-Z]{4}11\b/g) ?? []).filter(t => t !== 'RURA11'), [], arquivo);
    assert.doesNotMatch(fonteDoArquivo, /pilotos?|três fundos/i, arquivo);
  }
});

test('catálogo preserva declaração contestada em verbete, sem números comparáveis no gráfico ou ranking', () => {
  const todos = structuredClone(itens);
  const f = todos.find(f => f.ticker === 'KNCR11');
  f.lacunas.push('FONTE_MENSAL_CONTESTADA', 'FONTE_TRIMESTRAL_CONTESTADA');
  const verbete = verbeteDoFundo(f);
  assert.equal(verbete.grupos[0].contestada, true);
  assert.equal(verbete.grupos[1].contestada, true);
  assert.ok(verbete.grupos[0].itens[0].valor, 'a declaração histórica continua visível');
  const linhas = patrimoniosDosFundos(todos);
  const linha = linhas.find(l => l.ticker === f.ticker);
  assert.equal(linha.patrimonioLiquido, null);
  assert.equal(linha.contestada, true);
  assert.match(grafico(linhas), /fonte contestada/i);
});
