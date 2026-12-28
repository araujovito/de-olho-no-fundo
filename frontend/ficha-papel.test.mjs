// Ficha de um FII de papel: lógica pura (app/fundos-papel/ficha.mjs) e os quatro gráficos da ficha renderizados em
// node, como graficos-render.test.mjs. Todos os tickers e valores daqui são fictícios e só existem neste teste.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { cnpjFormatado, cotasEmitidas, decimalEmTexto, estadoDaCarteira, faixasDeConcentracao, filtrosDaCarteira, historicoDaFicha,
  historicoHabilitado, identidadeDaFicha, identificacaoDaPosicao, linkHttps, mesesDaSerie, percentual, rotuloDaFaixa, secoesDaFicha,
  serieDesenhavel, valorDoMes } from './app/fundos-papel/ficha.mjs';
import { composicaoPorTipo, concentracaoPorPosicao, historicoPapel, vencimentosPorAno } from './app/papel-metricas.mjs';
import { ComposicaoDaCarteira, estilosDaComposicao, letraDoGrupo } from './app/graficos/papel/ComposicaoDaCarteira.mjs';
import { ConcentracaoPorPosicao } from './app/graficos/papel/ConcentracaoPorPosicao.mjs';
import { VencimentosPorAno, anosContinuos } from './app/graficos/papel/VencimentosPorAno.mjs';
import { SerieMensal, dominioDaSerie } from './app/graficos/papel/SerieMensal.mjs';

const ativo = (ordem, tipo, valor, extra = {}) => ({ ordem, tipo, valor, codigoTitulo: null, dataVencimento: null, ...extra });
const CARTEIRA = [ativo(1, 'CRI/CRA', 500, { codigoTitulo: '26A0000001', dataVencimento: '2029-05-10' }),
  ativo(2, 'CRI/CRA', 300, { dataVencimento: '2031-01-15' }), ativo(3, 'FII', 150, { nomeAtivo: 'Cotas fictícias' }), ativo(4, null, 50)];

test('CNPJ formatado; o que não tem 14 algarismos volta como veio', () => {
  assert.equal(cnpjFormatado('16706958000132'), '16.706.958/0001-32');
  assert.equal(cnpjFormatado('123'), '123');
  assert.equal(cnpjFormatado(null), '');
});

test('filtros da carteira: valores da URL conferidos, padrão quando estranhos', () => {
  assert.deepEqual(filtrosDaCarteira(undefined), { busca: '', recorte: 'todos', ordem: 'declarada', ativos: false });
  assert.deepEqual(filtrosDaCarteira({ busca: ['a', 'b'], recorte: 'x', ordem: 'y' }), { busca: '', recorte: 'todos', ordem: 'declarada', ativos: false });
  const f = filtrosDaCarteira({ busca: 'z'.repeat(300), recorte: 'sem-codigo', ordem: 'valor' });
  assert.equal(f.busca.length, 100);
  assert.deepEqual([f.recorte, f.ordem, f.ativos], ['sem-codigo', 'valor', true]);
  assert.equal(filtrosDaCarteira({ busca: '   ' }).ativos, false);
});

test('identificação: código do título, "Código não identificado" só para CRI/CRA sem código, nome nos demais', () => {
  assert.deepEqual(identificacaoDaPosicao(CARTEIRA[0]), { texto: '26A0000001', semCodigo: false, codigo: true });
  assert.deepEqual(identificacaoDaPosicao(CARTEIRA[1]), { texto: 'Código não identificado', semCodigo: true, codigo: false });
  assert.deepEqual(identificacaoDaPosicao(CARTEIRA[2]), { texto: 'Cotas fictícias', semCodigo: false, codigo: false });
  assert.deepEqual(identificacaoDaPosicao(CARTEIRA[3]), { texto: 'Sem código individual', semCodigo: false, codigo: false });
  assert.equal(identificacaoDaPosicao(ativo(5, 'Ações', 1, { codigoAcao: 'ABCD3', nomeAtivo: 'Outra' })).texto, 'ABCD3');
});

test('estado da carteira e índice da página: só as seções que existem', () => {
  const t = { dataReferencia: '2026-09-30' };
  assert.equal(estadoDaCarteira('erro', { ticker: 'AAAA11' }), 'indisponivel');
  assert.equal(estadoDaCarteira('api', { trimestral: null, ativos: [] }), 'sem-trimestral');
  assert.equal(estadoDaCarteira('api', { trimestral: t, ativos: [] }), 'sem-posicoes');
  assert.equal(estadoDaCarteira('api', { trimestral: t, ativos: CARTEIRA }), 'com-posicoes');
  const ancoras = o => secoesDaFicha(o).map(([href]) => href);
  assert.deepEqual(ancoras({ carteira: 'indisponivel' }), []);
  assert.deepEqual(ancoras({ carteira: 'sem-trimestral', vencimentos: true }), ['#patrimonio', '#historico', '#carteira']);
  assert.deepEqual(ancoras({ carteira: 'com-posicoes' }), ['#patrimonio', '#composicao', '#concentracao', '#principais', '#historico', '#carteira']);
  assert.deepEqual(ancoras({ carteira: 'com-posicoes', vencimentos: true, identidade: true }),
    ['#patrimonio', '#composicao', '#concentracao', '#principais', '#vencimentos', '#historico', '#carteira', '#identidade']);
  // os cadernos de crédito, dividendos e conciliação são de outra área e ainda não entram no índice
  for (const a of ['#credito', '#dividendos', '#conciliacao']) assert.ok(!ancoras({ carteira: 'com-posicoes', vencimentos: true }).includes(a));
});

test('concentração: faixa maior que a carteira não tem número, tem motivo', () => {
  const faixas = faixasDeConcentracao(concentracaoPorPosicao(CARTEIRA));
  assert.deepEqual(faixas.map(f => f.rotulo), ['Maior posição', '5 maiores posições', '10 maiores posições']);
  assert.equal(faixas[0].aplica, true);
  assert.equal(faixas[0].fracao, 0.5);
  assert.deepEqual([faixas[1].aplica, faixas[1].valor, faixas[1].fracao, faixas[1].motivo], [false, null, null, 'não se aplica (carteira com 4 posições)']);
  assert.equal(faixasDeConcentracao(concentracaoPorPosicao([CARTEIRA[0]]))[1].motivo, 'não se aplica (carteira com 1 posição)');
  assert.deepEqual(faixasDeConcentracao(null), []);
  assert.equal(rotuloDaFaixa(3), '3 maiores posições');
});

test('percentual: fração vira texto; sem fração não vira zero', () => {
  assert.equal(percentual(0.1234), '12,3%');
  assert.equal(percentual(1, 0), '100%');
  assert.equal(percentual(null), null);
  assert.equal(percentual(NaN), null);
});

test('cotas emitidas: usa o decimal exato em texto, sem passar por Number', () => {
  assert.equal(decimalEmTexto('76160759.0000'), '76.160.759');
  assert.equal(decimalEmTexto('9007199254740993123.2500'), '9.007.199.254.740.993.123,25');
  assert.equal(decimalEmTexto('0.5'), '0,5');
  for (const ruim of ['1e9', '-5', '1,5', '', null, 12]) assert.equal(decimalEmTexto(ruim), null);
  assert.equal(cotasEmitidas({ cotasEmitidasTexto: '1000.0', cotasEmitidas: 999 }), '1.000');
  assert.equal(cotasEmitidas({ cotasEmitidas: 1234567 }), (1234567).toLocaleString('pt-BR'));
  assert.equal(cotasEmitidas({}), null);
  assert.equal(cotasEmitidas(null), null);
});

test('identidade: campo opcional; links só https; ordem da triagem não sai', () => {
  assert.equal(identidadeDaFicha(undefined), null);
  assert.equal(identidadeDaFicha([]), null);
  const i = identidadeDaFicha({ fonteTicker: 'http://inseguro.example/x', competenciaTriagem: '2026-11-01', publicoAlvoNaTriagem: ' INVESTIDORES EM GERAL ',
    fonteTriagem: 'https://dados.cvm.gov.br/a.zip', ordemTriagem: 1, isinNegociacaoConfirmado: null, observacao: '',
    aliases: [{ ticker: 'ZZZZ11', fimExclusivo: '2025-03-10', fonteUrl: 'javascript:alert(1)' }, { ticker: 'ruim' }, null] });
  assert.deepEqual(i, { fonteTicker: null, competenciaTriagem: '2026-11-01', publicoAlvo: 'INVESTIDORES EM GERAL',
    fonteTriagem: 'https://dados.cvm.gov.br/a.zip', aliases: [{ ticker: 'ZZZZ11', fimExclusivo: '2025-03-10', fonteUrl: null }], isin: null, observacao: null });
  assert.ok(!('ordemTriagem' in i));
  assert.equal(linkHttps('https://usuario:senha@exemplo.com/'), null);
  assert.equal(linkHttps('nada'), null);
  assert.deepEqual(identidadeDaFicha({}).aliases, []);
});

test('histórico: só com a variável ligada, e só com dois meses de algum campo', () => {
  assert.equal(historicoHabilitado({}), false);
  assert.equal(historicoHabilitado({ FUNDO_PAPEL_HISTORICO: 'true' }), false);
  assert.equal(historicoHabilitado({ FUNDO_PAPEL_HISTORICO: '1' }), true);
  const p = (competencia, pl, cotistas) => ({ competencia, versao: 1, patrimonioLiquido: pl, numeroCotistas: cotistas });
  assert.equal(historicoDaFicha(null), null);
  assert.equal(historicoDaFicha([p('2026-11-01', 10, 5)]), null, 'um ponto só não é série');
  assert.equal(historicoDaFicha([p('2026-10-01', null, 5), p('2026-11-01', 10, null)]), null, 'nenhum campo com dois meses');
  const h1 = historicoDaFicha([p('2026-08-01', 8, null), p('2026-11-01', 10, 5)]);
  assert.deepEqual(h1.campos, ['patrimonioLiquido']);
  assert.deepEqual(h1.meses.map(m => m.mes), ['2026-08', '2026-09', '2026-10', '2026-11']);
  assert.deepEqual(h1.meses.map(m => valorDoMes(m, 'patrimonioLiquido')), [8, null, null, 10], 'mês sem informe é lacuna, não interpolação');
  // encadeado com a conferência do contrato (papel-metricas): resposta de outro fundo não vira série
  const resposta = { modo: 'api', dados: { ticker: 'BBBB11', pontos: [p('2026-10-01', 1, 1), p('2026-11-01', 2, 2)] } };
  assert.equal(historicoDaFicha(historicoPapel(resposta, 'AAAA11')), null);
  assert.deepEqual(historicoDaFicha(historicoPapel(resposta, 'BBBB11')).campos, ['patrimonioLiquido', 'numeroCotistas']);
});

test('meses da série: contínuos, virando o ano; entrada ruim ou longa demais não desenha', () => {
  const meses = mesesDaSerie([{ competencia: '2025-11-01', v: 1 }, { competencia: '2026-02-01', v: 2 }]);
  assert.deepEqual(meses.map(m => m.mes), ['2025-11', '2025-12', '2026-01', '2026-02']);
  assert.deepEqual(meses.map(m => m.ponto?.v ?? null), [1, null, null, 2]);
  assert.deepEqual(mesesDaSerie([]), []);
  assert.deepEqual(mesesDaSerie([{ competencia: '11/2026' }, { competencia: '2026-11-01' }]), []);
  assert.deepEqual(mesesDaSerie([{ competencia: '1980-01-01' }, { competencia: '2026-11-01' }]), []);
  assert.equal(serieDesenhavel(meses, 'v'), true);
  assert.equal(serieDesenhavel(meses.slice(0, 3), 'v'), false);
  assert.equal(valorDoMes({ ponto: { v: '10' } }, 'v'), null);
});

// ------------------------------------------------------------------ gráficos, renderizados em node

const fonte = h('p', { className: 'linha-fonte' }, 'Fonte de teste');
const render = el => renderToStaticMarkup(el);

function conferirFigura(html, { tabela = true } = {}) {
  assert.match(html, /^<figure class="gf"/);
  const svgs = html.match(/<svg [^>]*>/g) ?? [];
  assert.equal(svgs.length, 2, 'versão larga e compacta');
  for (const svg of svgs) {
    assert.match(svg, /role="img"/);
    const [, t, d] = svg.match(/aria-labelledby="([^" ]+) ([^"]+)"/);
    assert.match(html, new RegExp(`<title id="${t}">[^<]+</title>`));
    assert.match(html, new RegExp(`<desc id="${d}">[^<]{20,}</desc>`));
  }
  if (tabela) {
    assert.match(html, /<details><summary>Ver os números em tabela<\/summary>/);
    assert.match(html, /<th scope="row" class="fixa">/);
  }
  // só tokens do design system; nada de cor fixa, gradiente, sombra, animação ou verde/vermelho
  const semEstilo = html.replace(/<style>[\s\S]*?<\/style>/g, '');
  assert.doesNotMatch(semEstilo, /#[0-9a-f]{3,8}\b(?![^"]*\))|rgb\(|hsl\(|gradient|shadow|animat|transition/i);
  for (const cor of html.match(/var\(--cor-[a-z0-9-]+\)/g) ?? [])
    assert.match(cor, /--cor-(superficie|texto|texto-2|filete|dado-1|dado-2|neutro|dado-fundo|marca)\)/);
  // alvos de dica: cada um com título e linhas em JSON
  const alvos = html.match(/<rect class="gf-alvo"[^>]*>/g) ?? [];
  assert.ok(alvos.length > 0);
  for (const a of alvos) assert.doesNotThrow(() => JSON.parse(a.match(/data-dica-linhas="([^"]*)"/)[1].replaceAll('&quot;', '"').replaceAll('&amp;', '&')));
}

test('ComposicaoDaCarteira: barra de 100% com letra por tipo e hachura no tipo não informado', () => {
  const grupos = composicaoPorTipo(CARTEIRA);
  assert.deepEqual(estilosDaComposicao(grupos).map(e => e.letra + ':' + e.tipo), ['A:cheia', 'B:cheia', 'C:nao-informado']);
  const html = render(h(ComposicaoDaCarteira, { grupos, dataReferencia: '2026-09-30', titulo: 'Carteira por tipo', fonte }));
  conferirFigura(html, { tabela: false }); // a tabela equivalente é a que a página mostra logo abaixo, com as mesmas letras
  assert.doesNotMatch(html, /<details>/);
  assert.match(html, /<desc[^>]*>Soma das posições declaradas em 30\/09\/2026: R\$ 0,00 mi\. Por tipo de ativo: A, CRI\/CRA, 80,0%/);
  assert.match(html, /C, Tipo não informado, 5,0% \([^)]*1 posição\)/);
  assert.equal((html.match(/data-marca="tipo"/g) ?? []).length, 6, 'três tipos nas duas versões');
  assert.match(html, /fill="url\(#composicao-[^"]*-n\)"/, 'tipo não informado é hachura');
  assert.match(html, /Fonte de teste/);
  assert.equal(letraDoGrupo(25), 'Z');
  assert.equal(letraDoGrupo(26), '27');
  // sete tipos: as três tintas cheias e depois as mesmas com hachura, sem repetir estilo
  const sete = estilosDaComposicao(Array.from({ length: 7 }, (_, i) => ({ tipo: 'T' + i })));
  assert.deepEqual(sete.map(e => e.tipo + e.indice), ['cheia0', 'cheia1', 'cheia2', 'hachura3', 'hachura4', 'hachura5', 'cheia0']);
  assert.equal(render(h(ComposicaoDaCarteira, { grupos: [], dataReferencia: '2026-09-30', titulo: 'x' })), '');
  assert.equal(render(h(ComposicaoDaCarteira, { grupos: composicaoPorTipo([ativo(1, 'CRI', 0)]), dataReferencia: '2026-09-30', titulo: 'x' })), '',
    'soma zero não vira barra');
});

test('ConcentracaoPorPosicao: barra para a faixa que existe, "não se aplica" para a que não existe', () => {
  const html = render(h(ConcentracaoPorPosicao, { concentracao: concentracaoPorPosicao(CARTEIRA), dataReferencia: '2026-09-30',
    titulo: 'Peso das maiores posições', fonte }));
  conferirFigura(html);
  assert.equal((html.match(/data-marca="faixa"/g) ?? []).length, 2, 'só a maior posição tem barra, nas duas versões');
  assert.equal((html.match(/stroke-dasharray/g) ?? []).length, 4, 'duas faixas sem número, nas duas versões');
  assert.match(html, /Maior posição: 50,0% da soma/);
  assert.match(html, /10 maiores posições: não se aplica \(carteira com 4 posições\)/);
  assert.match(html, /<td class="numero">não se aplica<\/td>/);
  assert.doesNotMatch(html, />0,0%</, 'faixa sem número nunca vira zero');
  assert.equal(render(h(ConcentracaoPorPosicao, { concentracao: concentracaoPorPosicao([]), dataReferencia: '2026-09-30', titulo: 'x' })), '');
});

test('VencimentosPorAno: uma coluna por ano com data; ano do meio sem coluna; sem data fica na tabela, fora do desenho', () => {
  const v = vencimentosPorAno(CARTEIRA);
  assert.deepEqual(anosContinuos(v.anos).map(a => a.ano + (a.vazio ? '-' : '')), ['2029', '2030-', '2031']);
  const html = render(h(VencimentosPorAno, { vencimentos: v, dataReferencia: '2026-09-30', titulo: 'Vencimentos por ano', fonte }));
  conferirFigura(html);
  assert.equal((html.match(/data-marca="ano"/g) ?? []).length, 4, 'dois anos com valor, nas duas versões');
  assert.match(html, /nenhuma posição/);
  assert.match(html, /<th scope="row" class="fixa">Sem data declarada<\/th><td class="numero">2<\/td>/);
  assert.match(html, /Posições com data: 2 posições; sem data declarada: 2 posições\./);
  assert.equal(render(h(VencimentosPorAno, { vencimentos: vencimentosPorAno([CARTEIRA[2]]), dataReferencia: '2026-09-30', titulo: 'x' })), '');
  assert.deepEqual(anosContinuos([{ ano: '1990', valor: 1 }, { ano: '2090', valor: 2 }]).length, 2, 'intervalo absurdo não gera cem colunas vazias');
});

test('SerieMensal: lacuna quebra a linha e nunca é interpolada; um ponto só não desenha', () => {
  // série fictícia de jan a dez: sem informe em mai, jun e ago; jul fica isolado entre duas lacunas e não traz cotistas
  const pontos = ['01', '02', '03', '04', '07', '09', '10', '11', '12'].map((m, i) => ({ competencia: '2026-' + m + '-01', versao: m === '07' ? 2 : 1,
    patrimonioLiquido: 1000e6 + i * 10e6, numeroCotistas: m === '07' ? null : 5000 + i * 100 }));
  const meses = mesesDaSerie(pontos);
  assert.equal(meses.length, 12);
  const html = render(h(SerieMensal, { meses, campo: 'patrimonioLiquido', formato: 'reais', rotulo: 'patrimônio líquido', titulo: 'PL mês a mês', fonte }));
  conferirFigura(html);
  const larga = html.slice(html.indexOf('<svg'), html.indexOf('</svg>'));
  const linhas = larga.match(/<path d="[^"]+"[^>]*data-marca="serie"/g) ?? [];
  assert.equal(linhas.length, 2, 'dois trechos contínuos: jan a abr e set a dez');
  assert.equal(linhas[0].match(/[ML]/g).length, 4);
  assert.equal(linhas[1].match(/[ML]/g).length, 4);
  assert.equal((larga.match(/<circle[^>]*data-marca="serie"/g) ?? []).length, 1, 'jul, isolado, é um ponto');
  assert.equal((larga.match(/data-marca="lacuna"/g) ?? []).length, 2);
  assert.match(html, /Meses sem informe na série: 05\/2026 a 06\/2026, 08\/2026; a linha é interrompida neles\./);
  assert.match(html, /<th scope="row" class="fixa">05\/2026<\/th><td class="numero">sem informe<\/td>/);
  assert.match(html, /o eixo vertical não começa no zero/);
  assert.match(html, /A linha não é interpolada/);
  const cotistas = render(h(SerieMensal, { meses, campo: 'numeroCotistas', formato: 'contagem', rotulo: 'cotistas', titulo: 'Cotistas mês a mês' }));
  assert.match(cotistas, /<th scope="row" class="fixa">07\/2026<\/th><td class="numero">não divulgado<\/td><td class="numero">2<\/td>/,
    'informe entregue sem o campo é "não divulgado", diferente de mês sem informe');
  assert.equal(render(h(SerieMensal, { meses: meses.slice(0, 1), campo: 'patrimonioLiquido', rotulo: 'patrimônio líquido', titulo: 'x' })), '');
  assert.equal(render(h(SerieMensal, { meses: [], campo: 'patrimonioLiquido', rotulo: 'patrimônio líquido', titulo: 'x' })), '');
  assert.deepEqual(dominioDaSerie([1000, 1090]), [1000, 1100, 50]);
  assert.equal(dominioDaSerie([3, 40])[0], 0);
  assert.deepEqual(dominioDaSerie([5, 5]).slice(0, 2), [4, 6]);
});

test('gráficos e lógica da ficha não citam ticker nem cor fixa', () => {
  const pasta = new URL('./app/graficos/papel/', import.meta.url);
  const arquivos = [...readdirSync(pasta).filter(n => /^(Composicao|Concentracao|Vencimentos|SerieMensal)/.test(n)).map(n => new URL(n, pasta)),
    new URL('./app/fundos-papel/ficha.mjs', import.meta.url), new URL('./app/fundos-papel/%5Bticker%5D/page.jsx', import.meta.url)];
  assert.ok(arquivos.length >= 6);
  for (const a of arquivos) {
    const texto = readFileSync(a, 'utf8');
    assert.doesNotMatch(texto, /['"`][A-Z]{4}11['"`]/, a.pathname + ': ticker fixo');
    assert.doesNotMatch(texto, /#[0-9a-fA-F]{6}\b|rgb\(|hsl\(/, a.pathname + ': cor fora dos tokens');
  }
});
