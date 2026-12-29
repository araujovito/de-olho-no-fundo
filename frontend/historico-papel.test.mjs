// Histórico da carteira trimestral na ficha de um FII de papel: conferência das respostas de
// /api/v1/fundos/papel/{ticker}/carteira/competencias e /carteira (app/componentes/papel/historicoCarteira.mjs), a
// peça renderizada (HistoricoCarteira.mjs) e a amostra de teste (scripts/amostras-papel-historico.mjs).
import test from 'node:test';
import assert from 'node:assert/strict';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { corpo, responder } from './scripts/api-amostras.mjs';
import { amostraFiisPapel } from './scripts/amostras-fiis-papel.mjs';
import { amostraHistoricoPapel } from './scripts/amostras-papel-historico.mjs';
import { FUNDOS_PAPEL } from './app/fundos-papel.mjs';
import { LACUNAS_DO_HISTORICO, conferirInforme, dataDoParametro, escolherData, pontosDoHistorico, rotaDaData, rotaDasDatas, trimestreDe,
  validarCarteiraDaData, validarCompetencias } from './app/componentes/papel/historicoCarteira.mjs';
import HistoricoCarteira, { ANCORA_DO_INFORME } from './app/componentes/papel/HistoricoCarteira.mjs';
import { ValorDeclaradoPorData } from './app/graficos/papel/ValorDeclaradoPorData.mjs';

const texto = html => html.replace(/<style>.*?<\/style>/gs, ' ').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ');
const datas = ticker => structuredClone(amostraHistoricoPapel(rotaDasDatas(ticker)));
const informe = (ticker, data) => structuredClone(amostraHistoricoPapel(rotaDaData(ticker, data)));
const pagina = ticker => '/fundos-papel/' + ticker;
/** A peça como a ficha a monta: a lista, a data escolhida pela regra e o informe dessa data. */
function peca(ticker, parametro) {
  const lista = datas(ticker);
  const r = validarCompetencias(lista, ticker, 'api');
  const data = r.estado === 'com-dados' ? escolherData(parametro, r.datas).data : null;
  return renderToStaticMarkup(h(HistoricoCarteira, { ticker, parametro, pagina: pagina(ticker), competencias: { modo: 'api', dados: lista },
    carteira: data ? { modo: 'api', dados: informe(ticker, data) } : null }));
}

test('amostra: formato do contrato, ligada na API de teste com a consulta', () => {
  const lista = datas('KNCR11');
  assert.deepEqual(Object.keys(lista), ['ticker', 'cnpjClasse', 'informes', 'lacunas']);
  assert.deepEqual(Object.keys(lista.informes), ['pagina', 'tamanho', 'totalItens', 'temProxima', 'itens']);
  // campos de CatalogoFiiPapel.Trimestral, todos NOT NULL no banco
  for (const i of lista.informes.itens) assert.deepEqual(Object.keys(i).sort(), ['arquivoSha256', 'arquivosCsv', 'coletadoEm', 'conteudoSha256',
    'dataEntrega', 'dataReferencia', 'fonteUrl', 'nomeInformado', 'posicoes', 'valorTotal', 'versao']);
  const c = informe('KNCR11', '2026-06-30');
  assert.deepEqual(Object.keys(c), ['ticker', 'cnpjClasse', 'dataReferenciaSolicitada', 'versaoSolicitada', 'tipoSolicitado', 'moeda', 'informe',
    'totaisPorTipo', 'coberturaCriCra', 'ativos', 'lacunas']);
  assert.deepEqual(Object.keys(c.coberturaCriCra), ['posicoes', 'posicoesComCodigo', 'posicoesSemCodigo', 'valorReais', 'valorComCodigoReais', 'valorSemCodigoReais']);
  assert.deepEqual([c.ativos.tamanho, c.ativos.itens.length, c.ativos.totalItens, c.ativos.temProxima], [1, 1, 11, true], 'a ficha pede uma posição por página');
  // a API de teste passa a consulta adiante; rota de outra peça não é tocada
  assert.deepEqual(responder('/api/v1/fundos/papel/KNCR11/carteira', '?dataReferencia=2026-06-30&pagina=0&tamanho=1'), c);
  assert.deepEqual(JSON.parse(corpo('/api/v1/fundos/papel/kncr11/carteira/competencias', '?pagina=0&tamanho=200')), lista);
  assert.equal(amostraHistoricoPapel('/api/v1/fundos/papel/KNCR11/dividendos'), undefined);
  assert.equal(amostraHistoricoPapel('/api/fundos/papel/KNCR11'), undefined);
  // fora do cadastro e pedidos que o backend recusa: sem resposta
  assert.equal(amostraHistoricoPapel(rotaDasDatas('FICT11')), null);
  assert.equal(corpo('/api/v1/fundos/papel/FICT11/carteira', '?dataReferencia=2026-09-30'), null);
  assert.equal(amostraHistoricoPapel('/api/v1/fundos/papel/KNCR11/carteira'), null, 'dataReferencia é obrigatória');
  assert.equal(amostraHistoricoPapel('/api/v1/fundos/papel/KNCR11/carteira/competencias?tamanho=201'), null);
  // versão exata e filtro de tipo, como no contrato: os totais cobrem o informe inteiro, o filtro só muda os ativos
  const v1 = amostraHistoricoPapel('/api/v1/fundos/papel/KNCR11/carteira?dataReferencia=2026-06-30&versao=1&tipo=FII');
  assert.deepEqual([v1.informe.versao, v1.versaoSolicitada, v1.tipoSolicitado, v1.ativos.totalItens, v1.totaisPorTipo.length], [1, 1, 'FII', 1, 3]);
  assert.deepEqual(amostraHistoricoPapel('/api/v1/fundos/papel/KNCR11/carteira?dataReferencia=2026-06-30&versao=9').lacunas, ['SEM_INFORME_TRIMESTRAL_NO_RECORTE']);
});

test('amostra: a data mais recente é a carteira que a ficha já mostra, em todos os fundos', () => {
  for (const { ticker } of FUNDOS_PAPEL) {
    const ficha = amostraFiisPapel('/api/fundos/papel/' + ticker), lista = datas(ticker);
    if (!ficha.trimestral) { assert.deepEqual(lista.lacunas, ['SEM_INFORMES_TRIMESTRAIS'], ticker); assert.equal(lista.informes.totalItens, 0); continue; }
    const recente = lista.informes.itens[0], t = ficha.trimestral;
    assert.deepEqual([recente.dataReferencia, recente.versao, recente.dataEntrega, recente.posicoes, recente.valorTotal, recente.fonteUrl],
      [t.dataReferencia, t.versao, t.dataEntrega, t.posicoes, t.valorTotal, t.fonteUrl], ticker);
    const c = informe(ticker, t.dataReferencia);
    assert.equal(c.totaisPorTipo.reduce((s, x) => s + x.posicoes, 0), ficha.ativos.length, ticker);
    assert.equal(c.totaisPorTipo.reduce((s, x) => s + x.valorReais, 0), t.valorTotal, ticker);
    assert.equal(c.lacunas.includes('POSICOES_DIVERGENTES_DO_INFORME'), false, ticker);
  }
  assert.deepEqual(datas('KNCR11').informes.itens.map(i => i.dataReferencia + ' v' + i.versao),
    ['2026-09-30 v1', '2026-06-30 v2', '2026-06-30 v1', '2026-03-31 v1', '2025-09-30 v1']);
});

test('lista de datas: versões da mesma data, a vigente e os estados sem lista', () => {
  const r = validarCompetencias(datas('KNCR11'), 'KNCR11', 'api');
  assert.equal(r.estado, 'com-dados');
  assert.deepEqual(r.datas.map(d => [d.dataReferencia, d.versoes, d.vigente.versao]),
    [['2026-09-30', 1, 1], ['2026-06-30', 2, 2], ['2026-03-31', 1, 1], ['2025-09-30', 1, 1]]);
  assert.deepEqual(r.informes.map(i => [i.versao, i.vigente, i.substituidaPor, i.versoesDaData]),
    [[1, true, null, 1], [2, true, null, 2], [1, false, 2, 2], [1, true, null, 1], [1, true, null, 1]]);
  assert.deepEqual([r.totalItens, r.temMais, r.descartados], [5, false, 0]);

  const semInformes = validarCompetencias(datas('KNSC11'), 'KNSC11', 'api');
  assert.equal(semInformes.estado, 'sem-informes');
  assert.deepEqual(semInformes.lacunas.map(l => l.codigo), ['SEM_INFORMES_TRIMESTRAIS']);
  assert.equal(validarCompetencias(null, 'FICT11', 'ausente').estado, 'nao-disponivel', '404 da API');
  assert.equal(validarCompetencias(null, 'KNCR11', 'erro').estado, 'erro-consulta');
  assert.equal(validarCompetencias(null, 'KNCR11', 'sem-api').estado, 'sem-api');
  assert.equal(validarCompetencias(datas('MXRF11'), 'KNCR11', 'api').estado, 'invalido', 'resposta de outro fundo');
  assert.equal(validarCompetencias({ ticker: 'KNCR11' }, 'KNCR11', 'api').estado, 'invalido');
});

test('lista de datas: resposta fora do contrato não vira número', () => {
  const semFonte = datas('KNCR11');
  semFonte.informes.itens[3].fonteUrl = 'https://exemplo.com/informe.zip';
  const r = validarCompetencias(semFonte, 'KNCR11', 'api');
  assert.deepEqual([r.estado, r.descartados, r.datas.length], ['com-dados', 1, 3], 'informe sem arquivo oficial não é mostrado, e é contado');
  const repetida = datas('KNCR11');
  repetida.informes.itens[2].versao = 2;
  assert.equal(validarCompetencias(repetida, 'KNCR11', 'api').estado, 'invalido');
  const paginaVazia = datas('KNCR11');
  paginaVazia.informes.itens = [];
  assert.equal(validarCompetencias(paginaVazia, 'KNCR11', 'api').estado, 'invalido', 'total positivo sem itens não é "sem informes"');
  const cortada = datas('KNCR11');
  cortada.informes.temProxima = true; cortada.informes.totalItens = 41;
  assert.equal(validarCompetencias(cortada, 'KNCR11', 'api').temMais, true);
  for (const estrago of [{ valorTotal: null }, { valorTotal: '1' }, { posicoes: -1 }, { versao: 0 }, { dataReferencia: '2026-02-30' }, { dataEntrega: null }])
    assert.equal(conferirInforme({ ...datas('KNCR11').informes.itens[0], ...estrago }), null, JSON.stringify(estrago));
});

test('data escolhida pela URL: pedido inválido ou de data sem informe cai na mais recente e diz por quê', () => {
  const { datas: lista } = validarCompetencias(datas('KNCR11'), 'KNCR11', 'api');
  assert.deepEqual(escolherData(undefined, lista), { data: '2026-09-30', aviso: null, pedido: null });
  assert.deepEqual(escolherData('', lista), { data: '2026-09-30', aviso: null, pedido: null });
  assert.deepEqual(escolherData('2026-06-30', lista), { data: '2026-06-30', aviso: null, pedido: '2026-06-30' });
  assert.deepEqual(escolherData('2025-12-31', lista), { data: '2026-09-30', aviso: 'inexistente', pedido: '2025-12-31' });
  for (const ruim of ['ontem', '2026-13-01', '2026-06-31', '30/06/2026', ['2026-06-30', '2026-03-31'], '<script>', '2026-06-30&versao=1'])
    assert.deepEqual(escolherData(ruim, lista), { data: '2026-09-30', aviso: 'invalido', pedido: null }, String(ruim));
  assert.equal(dataDoParametro('2026-06-30'), '2026-06-30');
  for (const ruim of [undefined, '', 'x', ['2026-06-30'], '2026-06-31']) assert.equal(dataDoParametro(ruim), null);
  assert.equal(rotaDaData('KNCR11', '2026-06-30'), '/api/v1/fundos/papel/KNCR11/carteira?dataReferencia=2026-06-30&pagina=0&tamanho=1');
});

test('informe de uma data: totais, cobertura e lacunas como a API mandou', () => {
  const r = validarCarteiraDaData(informe('KNCR11', '2026-09-30'), 'KNCR11', 'api', '2026-09-30');
  assert.equal(r.estado, 'com-dados');
  assert.deepEqual([r.informe.posicoes, r.informe.valorTotal, r.divergente, r.semPosicoes, r.lacunas.length], [12, 1685e6, false, false, 0]);
  assert.deepEqual(r.totais.map(t => [t.tipo, t.posicoes, t.valor]), [['CRI/CRA', 9, 1573e6], ['FII', 1, 60e6], ['LCI', 1, 40e6], ['Outros', 1, 12e6]]);
  assert.deepEqual(r.cobertura, { posicoes: 9, comCodigo: 9, semCodigo: 0, valor: 1573e6, valorComCodigo: 1573e6, valorSemCodigo: 0 });

  const mxrf = validarCarteiraDaData(informe('MXRF11', '2026-06-30'), 'MXRF11', 'api', '2026-06-30');
  assert.deepEqual(mxrf.lacunas.map(l => l.codigo), ['CRI_CRA_SEM_CODIGO_IDENTIFICADO']);
  assert.deepEqual([mxrf.cobertura.posicoes, mxrf.cobertura.comCodigo, mxrf.cobertura.semCodigo], [4, 2, 2]);

  const semPosicoes = validarCarteiraDaData(informe('HCTR11', '2026-06-30'), 'HCTR11', 'api', '2026-06-30');
  assert.deepEqual([semPosicoes.estado, semPosicoes.semPosicoes, semPosicoes.totais.length], ['com-dados', true, 0]);

  const divergente = validarCarteiraDaData(informe('IRIM11', '2026-06-30'), 'IRIM11', 'api', '2026-06-30');
  assert.deepEqual(divergente.lacunas.map(l => l.codigo), ['POSICOES_DIVERGENTES_DO_INFORME', 'POSICOES_SEM_REGISTRO_CSV']);
  assert.deepEqual([divergente.divergente, divergente.informe.posicoes, divergente.linhas.posicoes], [true, 8, 7]);
  assert.equal(divergente.informe.valorTotal - divergente.linhas.valor, 1500000, 'os dois totais ficam disponíveis, sem um corrigir o outro');

  const semInforme = validarCarteiraDaData(informe('KNSC11', '2026-06-30'), 'KNSC11', 'api', '2026-06-30');
  assert.deepEqual([semInforme.estado, semInforme.lacunas[0].codigo], ['sem-informe-na-data', 'SEM_INFORME_TRIMESTRAL_NO_RECORTE']);
});

test('informe de uma data: outra data, outra moeda ou contagem que não fecha é recusado', () => {
  const de = (mudar, data = '2026-06-30') => { const c = informe('KNCR11', '2026-06-30'); mudar(c); return validarCarteiraDaData(c, 'KNCR11', 'api', data).estado; };
  assert.equal(de(() => {}), 'com-dados');
  assert.equal(de(() => {}, '2026-03-31'), 'invalido', 'informe de uma data nunca é mostrado sob outra');
  assert.equal(de(c => { c.informe.dataReferencia = '2026-03-31'; }), 'invalido');
  assert.equal(de(c => { c.moeda = 'USD'; }), 'invalido');
  assert.equal(de(c => { c.informe = null; }), 'invalido', 'informe nulo sem a lacuna que o explica');
  assert.equal(de(c => { c.coberturaCriCra = null; }), 'invalido');
  assert.equal(de(c => { c.coberturaCriCra.posicoesSemCodigo = 3; }), 'invalido');
  assert.equal(de(c => { c.totaisPorTipo[0].valorReais = null; }), 'invalido', 'valor nulo não vira zero');
  assert.equal(de(c => { c.totaisPorTipo.push({ ...c.totaisPorTipo[0] }); }), 'invalido');
  assert.equal(de(c => { c.totaisPorTipo.pop(); }), 'invalido', 'linhas a menos sem a lacuna de divergência');
  assert.equal(de(c => { c.totaisPorTipo.pop(); c.lacunas.push('POSICOES_DIVERGENTES_DO_INFORME'); }), 'com-dados');
  assert.equal(de(c => { c.informe.fonteUrl = 'http://dados.cvm.gov.br/x.zip'; }), 'invalido');
  assert.equal(validarCarteiraDaData(null, 'KNCR11', 'erro', '2026-06-30').estado, 'erro-consulta');
  assert.equal(validarCarteiraDaData(null, 'KNCR11', undefined, '2026-06-30').estado, 'nao-disponivel');
  // lacuna nova no backend: aparece dita como não reconhecida, nunca some nem vira estado bom
  const nova = informe('KNCR11', '2026-06-30');
  nova.lacunas.push('LACUNA_AINDA_SEM_TEXTO');
  assert.match(validarCarteiraDaData(nova, 'KNCR11', 'api', '2026-06-30').lacunas[0].frase, /não reconhecida pela tela \(LACUNA_AINDA_SEM_TEXTO\)/);
  assert.deepEqual(Object.keys(LACUNAS_DO_HISTORICO), ['SEM_INFORMES_TRIMESTRAIS', 'SEM_INFORME_TRIMESTRAL_NO_RECORTE', 'INFORME_TRIMESTRAL_SEM_POSICOES',
    'POSICOES_DIVERGENTES_DO_INFORME', 'CRI_CRA_SEM_CODIGO_IDENTIFICADO', 'FONTE_TRIMESTRAL_CONTESTADA', 'POSICOES_SEM_REGISTRO_CSV'], 'os sete valores do enum Lacuna do backend');
});

test('gráfico: trimestre sem informe fica vazio, e uma data só não é série', () => {
  assert.deepEqual(['2026-09-30', '2026-12-31', '2026-03-31', '2026-06-29', '2026-05-31', 'x'].map(trimestreDe), [8106, 8107, 8104, null, null, null]);
  const { datas: lista } = validarCompetencias(datas('KNCR11'), 'KNCR11', 'api');
  const pontos = pontosDoHistorico(lista);
  assert.deepEqual(pontos.map(p => [p.dataReferencia, p.informe?.valorTotal ?? null]),
    [['2025-09-30', 1104600000], ['2025-12-31', null], ['2026-03-31', 1478750000], ['2026-06-30', 1606080000], ['2026-09-30', 1685000000]]);
  assert.equal(pontos[3].informe.versao, 2, 'a coluna da data retificada é a da maior versão');
  assert.deepEqual(pontosDoHistorico(lista.slice(0, 1)), []);
  assert.deepEqual(pontosDoHistorico([]), []);
  // data fora de fim de trimestre: só as datas que existem, sem inventar lugares
  const fora = [{ ...lista[0] }, { ...lista[1], dataReferencia: '2026-05-15' }];
  assert.deepEqual(pontosDoHistorico(fora).map(p => p.dataReferencia), ['2026-05-15', '2026-09-30']);

  const html = renderToStaticMarkup(h(ValorDeclaradoPorData, { pontos, titulo: 'Valor total declarado' }));
  assert.equal(html.match(/data-marca="informe"/g).length, 8, 'quatro colunas em cada uma das duas versões do desenho');
  assert.equal(html.match(/data-marca="lacuna"/g).length, 2, 'o trimestre sem informe é hachura, não coluna');
  assert.match(texto(html), /31\/12\/2025, sem informe importado/);
  assert.match(texto(html), /não o patrimônio líquido/);
  assert.match(texto(html), /31\/12\/2025 sem informe sem informe sem informe/, 'na tabela alternativa também');
  assert.doesNotMatch(texto(html), /31\/12\/2025 \d/, 'nenhum número para o trimestre sem informe');
  assert.equal(renderToStaticMarkup(h(ValorDeclaradoPorData, { pontos: pontos.slice(-1), titulo: 'x' })), '');
  const semPosicoes = validarCompetencias(datas('HCTR11'), 'HCTR11', 'api');
  const htmlSem = renderToStaticMarkup(h(ValorDeclaradoPorData, { pontos: pontosDoHistorico(semPosicoes.datas), titulo: 'x' }));
  assert.match(texto(htmlSem), /30\/06\/2026, informe sem posições/);
  assert.match(texto(htmlSem), /não prova carteira vazia/);
});

test('peça: lista com retificação, data aberta pela URL e texto das lacunas', () => {
  const html = peca('KNCR11');
  const t = texto(html);
  assert.match(t, /4 datas de referência em 5 informes\. 1 data tem mais de uma versão/);
  assert.match(t, /30\/06\/2026 2 mais recente das 2 20\/08\/2026 11 1\.606,08/);
  assert.match(t, /30\/06\/2026 1 substituída pela versão 2 14\/08\/2026 10 1\.542,00/);
  assert.match(t, /30\/09\/2026 aberto abaixo 1 única versão 01\/10\/2026 12 1\.685,00/);
  // só a versão vigente de cada data é link; a substituída fica na lista como texto
  assert.deepEqual([...html.matchAll(/href="(\/fundos-papel\/KNCR11\?historico=[^"]+)"/g)].map(m => m[1]),
    ['2026-09-30', '2026-06-30', '2026-03-31', '2025-09-30'].map(d => '/fundos-papel/KNCR11?historico=' + d + '#' + ANCORA_DO_INFORME));
  assert.equal(html.match(/aria-current="true"/g).length, 1);
  assert.match(html, /<figure class="gf" data-grafico="valordeclarado"/);
  assert.match(html, new RegExp('<h3 id="' + ANCORA_DO_INFORME + '"[^>]*>Informe de <time dateTime="2026-09-30">30/09/2026</time></h3>'));
  assert.match(t, /Versão 1, a única importada desta data\. Entregue em 01\/10\/2026/);
  assert.match(t, /CRI\/CRA 9 1\.573,00 FII 1 60,00 LCI 1 40,00 Outros 1 12,00 Total gravado no informe 12 1\.685,00/);
  assert.doesNotMatch(t, /Soma das linhas disponíveis/, 'sem divergência, nenhuma conta do site');
  assert.match(t, /Com código identificado R\$ 1\.573,00 mi 9 posições Sem código identificado nenhuma linha/);
  assert.match(t, /Nenhuma lacuna informada para este informe/);
  assert.match(html, /href="https:\/\/dados\.cvm\.gov\.br\/dados\/FII\/DOC\/INF_TRIMESTRAL\/DADOS\/inf_trimestral_fii_2025\.zip"/);
  assert.doesNotMatch(html, /data-aviso/);

  const junho = texto(peca('KNCR11', '2026-06-30'));
  assert.match(junho, /Informe de 30\/06\/2026 Versão 2, a mais recente das 2 importadas desta data\. Entregue em 20\/08\/2026/);
  assert.match(junho, /Total gravado no informe 11 1\.606,08/);
  assert.match(junho, /30\/06\/2026 aberto abaixo 2 mais recente das 2/);
});

test('peça: pedido inválido ou sem informe não quebra, cai na mais recente e avisa', () => {
  const inexistente = peca('KNCR11', '2025-12-31');
  assert.match(inexistente, /data-aviso="inexistente"/);
  assert.match(texto(inexistente), /O endereço pediu 31\/12\/2025, e não há informe trimestral importado nessa data\. Por isso aparece abaixo o informe mais recente, de 30\/09\/2026/);
  assert.match(texto(inexistente), /Informe de 30\/09\/2026/);
  const invalido = peca('KNCR11', '<b>ontem</b>');
  assert.match(invalido, /data-aviso="invalido"/);
  assert.match(texto(invalido), /O endereço pediu uma data que não foi reconhecida/);
  assert.doesNotMatch(invalido, /ontem/, 'o texto do endereço não é repetido na página');
  assert.match(texto(invalido), /Total gravado no informe 12 1\.685,00/);
  // informe de outra data entregue à peça: recusado, não desenhado sob a data errada
  const trocado = renderToStaticMarkup(h(HistoricoCarteira, { ticker: 'KNCR11', pagina: pagina('KNCR11'), parametro: '2026-06-30',
    competencias: { modo: 'api', dados: datas('KNCR11') }, carteira: { modo: 'api', dados: informe('KNCR11', '2026-03-31') } }));
  assert.match(texto(trocado), /Informe de 30\/06\/2026 Dados recusados/);
  assert.doesNotMatch(texto(trocado), /Total gravado no informe/);
  // a lista respondeu e o informe não: a lista continua, e o informe diz que a consulta falhou
  const semDetalhe = renderToStaticMarkup(h(HistoricoCarteira, { ticker: 'KNCR11', pagina: pagina('KNCR11'),
    competencias: { modo: 'api', dados: datas('KNCR11') }, carteira: { modo: 'erro' } }));
  assert.match(texto(semDetalhe), /4 datas de referência.*Consulta não respondeu/);
});

test('peça: lacunas por extenso (sem código, sem posições, divergência) e estados sem lista', () => {
  const mxrf = texto(peca('MXRF11', '2026-06-30'));
  assert.match(mxrf, /Sem código identificado R\$ 313,50 mi 2 posições/);
  assert.match(mxrf, /Ao menos uma linha de CRI ou CRA está sem código identificado no informe\./);
  assert.match(mxrf, /Linha sem código não é título sem código/);

  const semPosicoes = texto(peca('HCTR11', '2026-06-30'));
  assert.match(semPosicoes, /30\/06\/2026 aberto abaixo 1 única versão 14\/08\/2026 0 informe sem posições/);
  assert.match(semPosicoes, /Este informe foi importado sem linhas de posições\. Isso não prova que a carteira estivesse vazia/);
  assert.match(semPosicoes, /O informe foi importado, mas não traz linhas de posições; isso não prova carteira vazia\./);
  assert.doesNotMatch(semPosicoes, /Total gravado no informe|0,00/, 'zero que não é medida não aparece como valor');

  const divergente = texto(peca('IRIM11', '2026-06-30'));
  assert.match(divergente, /Total gravado no informe 8 335,18 Soma das linhas disponíveis \(cálculo\) 7 333,68/);
  assert.match(divergente, /A soma das linhas é conta do site e difere do total do informe; os dois ficam à vista/);
  assert.match(divergente, /Ao menos uma linha está sem o número de registro do arquivo de origem\./);

  const semInformes = peca('KNSC11');
  assert.match(texto(semInformes), /Sem informes trimestrais Nenhum informe trimestral deste fundo foi importado.*Nada foi estimado/);
  assert.doesNotMatch(semInformes, /<figure|<table|<svg/);
  assert.doesNotMatch(texto(semInformes), /\d/, 'sem informe, nenhum número');
  const fora = renderToStaticMarkup(h(HistoricoCarteira, { ticker: 'FICT11', pagina: pagina('FICT11'), competencias: { modo: 'ausente' }, carteira: null }));
  assert.match(texto(fora), /Histórico não disponível/);
  const recusado = renderToStaticMarkup(h(HistoricoCarteira, { ticker: 'KNCR11', pagina: pagina('KNCR11'), competencias: { modo: 'api', dados: datas('MXRF11') } }));
  assert.match(texto(recusado), /Dados recusados/);
  // uma data só: lista e informe, sem gráfico
  const umaData = peca('KNUQ11');
  assert.doesNotMatch(umaData, /<figure/);
  assert.match(texto(umaData), /1 data de referência em 1 informe\. Nenhuma data tem mais de uma versão.*Com uma data só não há gráfico/);
});

test('histórico mantém declaração antiga mas identifica fonte contestada na lista e no recorte', () => {
  const bruto = datas('KNCR11');
  bruto.informes.itens[0].fonteContestada = true;
  const lista = validarCompetencias(bruto, 'KNCR11', 'api');
  assert.equal(lista.informes[0].fonteContestada, true);
  const r = informe('KNCR11', '2026-06-30');
  r.informe.fonteContestada = true;
  const resposta = validarCarteiraDaData(r, 'KNCR11', 'api', '2026-06-30');
  assert.equal(resposta.estado, 'com-dados');
  assert.ok(resposta.lacunas.some(l => l.codigo === 'FONTE_TRIMESTRAL_CONTESTADA'));
  assert.equal(resposta.informe.valorTotal, r.informe.valorTotal);
});
