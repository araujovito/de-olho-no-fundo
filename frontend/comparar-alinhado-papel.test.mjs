// Comparações alinhadas do comparador de FIIs de papel (app/fundos-papel/comparar-alinhado.mjs): mesma data-base e
// mesmo mês, sobre as respostas de comparacao-carteira e comparacao-dividendos (amostra fictícia no formato do contrato).
// Tickers fixos só existem aqui e na amostra: o código da tela não cita fundo nenhum (último teste).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { DATAS_DA_AMOSTRA, amostraPapelComparar, comparacaoCarteira, comparacaoDividendos } from './scripts/amostras-papel-comparar.mjs';
import { amostraDistribuicao } from './scripts/amostras-fiis-papel-pecas.mjs';
import { MAXIMO_DE_MESES, barrasDaDataBase, dataDaUrl, datasDosFundos, enderecoDoComparador, linhasDaCarteira, mesDaUrl, mesesDosFundos, rotaComparacaoCarteira,
  rotaComparacaoDividendos, rotaDatasDaCarteira, rotuloDaData, textosDaConsulta, textosDoMes, validarComparacaoCarteira,
  validarComparacaoDividendos } from './app/fundos-papel/comparar-alinhado.mjs';
import { enderecoDoInformeNaFicha } from './app/fundos-papel/comparar-alinhado.mjs';

// A amostra respondendo como consultar() devolve: 200 → api, 404 → ausente, 400 → erro (consultar não distingue).
function consulta(rota) {
  const u = new URL(rota, 'http://x'), r = amostraPapelComparar(u.pathname, u.searchParams);
  return r.status === 200 ? { modo: 'api', dados: structuredClone(r.corpo) } : r.status === 404 ? { modo: 'ausente' } : { modo: 'erro' };
}
const api = dados => ({ modo: 'api', dados });
const [SET, JUN, MAR] = DATAS_DA_AMOSTRA;
const TRES = ['KNCR11', 'MXRF11', 'HCTR11'];
const naData = (tickers, data) => validarComparacaoCarteira(consulta(rotaComparacaoCarteira(tickers, data)), tickers, data);
const noMes = (tickers, mes) => validarComparacaoDividendos(consulta(rotaComparacaoDividendos(tickers, mes)), tickers, mes);
const semNumero = texto => assert.doesNotMatch(texto, /\d/, 'número onde só cabe palavra: ' + texto);

test('parâmetros da URL: data e mês válidos passam; o resto é recusado sem quebrar', () => {
  assert.deepEqual(dataDaUrl('2026-09-30'), { valor: '2026-09-30', recusado: null });
  assert.deepEqual(dataDaUrl(' 2026-09-30 '), { valor: '2026-09-30', recusado: null });
  assert.deepEqual(dataDaUrl(['2026-06-30', '2026-09-30']), { valor: '2026-06-30', recusado: null });
  assert.deepEqual(dataDaUrl(undefined), { valor: null, recusado: null });
  assert.deepEqual(dataDaUrl(''), { valor: null, recusado: null });
  assert.deepEqual(dataDaUrl('2026-02-30'), { valor: null, recusado: '2026-02-30' }, 'dia que não existe');
  assert.deepEqual(dataDaUrl('<script>alert(1)</script>'), { valor: null, recusado: '<script>aler' });
  assert.deepEqual(dataDaUrl({ a: 1 }), { valor: null, recusado: null });
  assert.deepEqual(mesDaUrl('2026-09'), { valor: '2026-09', recusado: null });
  assert.deepEqual(mesDaUrl('2026-13'), { valor: null, recusado: '2026-13' });
  assert.deepEqual(mesDaUrl('2026-09-30'), { valor: null, recusado: '2026-09-30' });
});

test('endereço do comparador: a data e o mês convivem com os fundos, e sem eles o endereço é o de sempre', () => {
  assert.equal(enderecoDoComparador(['KNCR11', 'MXRF11']), '/fundos-papel/comparar?fundos=KNCR11,MXRF11');
  assert.equal(enderecoDoComparador(['KNCR11', 'MXRF11'], { data: SET, mes: '2026-09' }), '/fundos-papel/comparar?fundos=KNCR11,MXRF11&data=2026-09-30&mes=2026-09');
  assert.equal(enderecoDoComparador([], { data: null, mes: null }), '/fundos-papel/comparar');
  assert.equal(rotaComparacaoCarteira(['KNCR11', 'MXRF11'], SET), '/api/v1/fundos/papel/comparacao-carteira?dataReferencia=2026-09-30&tickers=KNCR11,MXRF11');
  assert.equal(rotaComparacaoDividendos(['KNCR11', 'MXRF11'], '2026-09'), '/api/v1/fundos/papel/comparacao-dividendos?competencia=2026-09&tickers=KNCR11,MXRF11');
});

test('endereço do informe de uma data na ficha: o caderno Histórico aberto nessa data, e não a ficha do informe mais recente', () => {
  assert.equal(enderecoDoInformeNaFicha('KNCR11', '2026-06-30'), '/fundos-papel/KNCR11?historico=2026-06-30#historico-informe');
  const tela = readFileSync(new URL('./app/fundos-papel/comparar/alinhado.jsx', import.meta.url), 'utf8');
  assert.match(tela, /enderecoDoInformeNaFicha\(f\.ticker, r\.data\)/);
  assert.doesNotMatch(tela, /estão na ficha/, 'a tela não promete números que a ficha pode não mostrar');
});

test('datas disponíveis: união das datas dos fundos, marcando em quais todos têm informe', () => {
  const tickers = [...TRES, 'KNSC11', 'FICT11'];
  const d = datasDosFundos(tickers, tickers.map(t => consulta(rotaDatasDaCarteira(t))));
  assert.deepEqual(d.fundos.map(f => f.estado), ['com-datas', 'com-datas', 'com-datas', 'sem-informes', 'fora-do-catalogo']);
  assert.deepEqual(d.foraDoCatalogo, ['FICT11'], 'o fundo que a API de carteira histórica não conhece fica de fora do pedido');
  assert.deepEqual(d.participantes, [...TRES, 'KNSC11']);
  assert.deepEqual(d.fundos[0].datas, [SET, JUN, MAR], 'duas versões da mesma data viram uma data só');
  assert.deepEqual(d.opcoes.map(o => o.data), [SET, JUN, MAR]);
  assert.equal(d.opcoes.some(o => o.todos), false, 'um fundo sem informe nenhum: nenhuma data é de todos');
  assert.equal(rotuloDaData(d.opcoes[0]), '30/09/2026 · sem informe: KNSC11');
  assert.equal(rotuloDaData(d.opcoes[1]), '30/06/2026 · sem informe: MXRF11 e KNSC11');

  const dois = datasDosFundos(['KNCR11', 'MXRF11'], ['KNCR11', 'MXRF11'].map(t => consulta(rotaDatasDaCarteira(t))));
  assert.deepEqual(dois.opcoes.map(o => o.todos), [true, false, false]);
  assert.equal(rotuloDaData(dois.opcoes[0]), '30/09/2026 · todos os 2 têm informe');
});

test('datas disponíveis: lista que não pôde ser lida nunca conta como "tem" nem como "não tem"', () => {
  const ok = consulta(rotaDatasDaCarteira('KNCR11'));
  const d = datasDosFundos(['KNCR11', 'MXRF11', 'HCTR11'], [ok, { modo: 'erro' }, api({ ticker: 'KNCR11', informes: { itens: [] } })]);
  assert.deepEqual(d.fundos.map(f => f.estado), ['com-datas', 'erro-consulta', 'invalido'], 'resposta de outro fundo é recusada');
  assert.deepEqual(d.participantes, ['KNCR11', 'MXRF11', 'HCTR11']);
  assert.equal(d.opcoes[0].todos, false);
  assert.deepEqual(d.opcoes[0].incertos, ['MXRF11', 'HCTR11']);
  assert.equal(rotuloDaData(d.opcoes[0]), '30/09/2026 · não confirmado: MXRF11 e HCTR11');
  const ruim = structuredClone(ok); ruim.dados.informes.itens[0].dataReferencia = '30/09/2026';
  assert.equal(datasDosFundos(['KNCR11'], [ruim]).fundos[0].estado, 'invalido');
  const parcial = structuredClone(ok); parcial.dados.informes.temProxima = true;
  assert.equal(datasDosFundos(['KNCR11'], [parcial]).fundos[0].parcial, true);
  assert.equal(datasDosFundos(['KNCR11'], [{ modo: 'sem-api' }]).fundos[0].estado, 'sem-api');
  assert.equal(datasDosFundos(['KNCR11'], [undefined]).fundos[0].estado, 'invalido');
});

test('mesma data-base: todos com informe saem em ordem alfabética, com a fonte e os números da API', () => {
  const r = naData(TRES, SET);
  assert.equal(r.estado, 'com-resposta');
  assert.equal(r.disponivel, true);
  assert.equal(r.comparaveis, 3);
  assert.deepEqual(r.fundos.map(f => f.ticker), ['HCTR11', 'KNCR11', 'MXRF11']);
  const bruto = comparacaoCarteira(TRES, SET);
  r.fundos.forEach((f, i) => {
    const m = bruto.fundos[i].metricas;
    assert.equal(f.metricas.posicoes, m.posicoesDeclaradas);
    assert.equal(f.metricas.valor, m.valorDeclaradoReais);
    assert.deepEqual(f.metricas.credito, { posicoes: m.coberturaCriCra.posicoes, comCodigo: m.coberturaCriCra.posicoesComCodigo,
      semCodigo: m.coberturaCriCra.posicoesSemCodigo, valor: m.coberturaCriCra.valorReais, valorComCodigo: m.coberturaCriCra.valorComCodigoReais,
      valorSemCodigo: m.coberturaCriCra.valorSemCodigoReais }, 'cobertura de código como a API mandou');
    assert.equal(f.informe.dataReferencia, SET);
    assert.equal(new URL(f.informe.url).hostname, 'dados.cvm.gov.br');
    assert.equal(f.motivo, null);
  });
  assert.equal(r.fundos[1].informe.versao, 2, 'a maior versão da data');
  assert.deepEqual(r.fundos[2].lacunas.map(l => l.codigo), ['CRI_CRA_SEM_CODIGO_IDENTIFICADO'], 'lacuna que não impede fica junto das métricas');
  assert.deepEqual(r.tipos, ['CRI/CRA', 'FII', 'LCI', 'Outros', 'Ações']);
});

test('mesma data-base: fundo sem informe na data tem o motivo por extenso, nunca zero', () => {
  const r = naData(TRES, JUN);
  assert.equal(r.disponivel, true);
  assert.equal(r.comparaveis, 2);
  const mx = r.fundos.find(f => f.ticker === 'MXRF11');
  assert.equal(mx.metricas, null);
  assert.equal(mx.informe, null);
  assert.equal(mx.curto, 'sem informe nesta data');
  assert.match(mx.motivo, /não há informe trimestral importado exatamente nesta data/);
  const linhas = linhasDaCarteira(r);
  assert.deepEqual(linhas.slice(0, 2).map(l => l.chave), ['posicoes', 'valor']);
  for (const l of linhas) {
    const c = l.celulas.find(x => x.ticker === 'MXRF11');
    assert.deepEqual(c, { ticker: 'MXRF11', estado: 'lacuna', texto: 'sem informe nesta data', detalhe: null });
  }
  for (const chave of ['valor', 'posicoes']) {
    const barra = barrasDaDataBase(r, chave).find(b => b.ticker === 'MXRF11');
    assert.deepEqual(barra, { ticker: 'MXRF11', estado: 'nao-se-aplica', texto: 'sem informe nesta data', motivo: null, valor: null, data: null, outra: false });
  }
  const k = barrasDaDataBase(r, 'valor').find(b => b.ticker === 'KNCR11');
  assert.deepEqual([k.estado, k.texto, k.data, k.outra], ['valor', 'R$ 1.505,70 mi', '30/06/2026', false]);
});

test('mesma data-base: linhas da tabela dizem o tipo que o fundo não declarou, sem inventar zero', () => {
  const linhas = linhasDaCarteira(naData(TRES, SET));
  const de = (rotulo, ticker) => linhas.find(l => l.rotulo === rotulo).celulas.find(c => c.ticker === ticker);
  assert.deepEqual(de('Tipo: LCI', 'MXRF11'), { ticker: 'MXRF11', estado: 'sem-tipo', texto: 'nenhuma posição deste tipo', detalhe: null });
  assert.deepEqual(de('Tipo: LCI', 'KNCR11'), { ticker: 'KNCR11', estado: 'valor', texto: 'R$ 40,00 mi', detalhe: '1 posição' });
  assert.deepEqual(de('Posições declaradas', 'KNCR11'), { ticker: 'KNCR11', estado: 'valor', texto: '12', detalhe: null });
  assert.deepEqual(de('CRI/CRA sem código', 'MXRF11'), { ticker: 'MXRF11', estado: 'valor', texto: 'R$ 484,00 mi', detalhe: '4 posições' });
  assert.deepEqual(de('CRI/CRA com código', 'KNCR11'), { ticker: 'KNCR11', estado: 'valor', texto: 'R$ 1.573,00 mi', detalhe: '9 posições' });
  assert.ok(linhas.every(l => l.nota), 'toda linha diz de onde sai');
});

test('mesma data-base: sem dois fundos aptos a API diz que não há comparação, e cada fundo tem o seu motivo', () => {
  const r = naData(['KNCR11', 'HCTR11', 'IRIM11', 'MXRF11'], MAR);
  assert.equal(r.estado, 'com-resposta');
  assert.equal(r.disponivel, false);
  assert.equal(r.comparaveis, 1);
  const motivo = t => r.fundos.find(f => f.ticker === t);
  assert.equal(motivo('HCTR11').curto, 'informe sem posições');
  assert.match(motivo('HCTR11').motivo, /não prova carteira vazia/);
  assert.ok(motivo('HCTR11').informe.url, 'a fonte continua à vista quando existe');
  assert.equal(motivo('IRIM11').curto, 'posições divergem do informe');
  assert.equal(motivo('MXRF11').curto, 'sem informe nesta data');
  assert.equal(motivo('KNCR11').motivo, null);
  for (const f of r.fundos.filter(x => !x.metricas)) semNumero(f.curto);
});

test('mesma data-base: resposta que não bate com o pedido ou se contradiz é recusada inteira', () => {
  const boa = () => consulta(rotaComparacaoCarteira(TRES, JUN));
  const recusa = (mexer, motivo, tickers = TRES, data = JUN) => {
    const r = boa(); mexer(r.dados);
    assert.deepEqual(validarComparacaoCarteira(r, tickers, data), { estado: 'invalido', motivo });
  };
  recusa(() => {}, 'outra-data', TRES, SET);
  recusa(() => {}, 'outros-fundos', ['KNCR11', 'MXRF11']);
  recusa(d => { d.fundos[0].ticker = 'RECR11'; }, 'outros-fundos');
  recusa(d => { d.moeda = 'USD'; }, 'moeda');
  recusa(d => { d.comparacaoDisponivel = false; }, 'contagem');
  recusa(d => { d.fundosComparaveis = 3; }, 'contagem');
  recusa(d => { d.fundos[0].informe.dataReferencia = SET; }, 'formato');
  recusa(d => { d.fundos[0].metricas.valorDeclaradoReais = null; }, 'formato');
  recusa(d => { d.fundos[0].metricas.coberturaCriCra = null; }, 'formato');
  recusa(d => { d.fundos[0].metricas.posicoesDeclaradas = 0; }, 'formato');
  recusa(d => { d.fundos[0].informe = null; }, 'numero-sem-fonte');
  recusa(d => { d.fundos[0].informe.fonteUrl = 'https://exemplo.invalid/x.zip'; }, 'numero-sem-fonte');
  recusa(d => { delete d.fundos[0].informe.arquivoSha256; }, 'numero-sem-fonte');
  recusa(d => { d.fundos[0].informe.conteudoSha256 = 'x'; }, 'numero-sem-fonte');
  recusa(d => { delete d.fundos[0].lacunas; }, 'formato');
  recusa(d => { delete d.fundos; }, 'formato');
  assert.equal(validarComparacaoCarteira(api(null), TRES, JUN).estado, 'invalido');
  assert.equal(validarComparacaoCarteira(api([]), TRES, JUN).estado, 'invalido');
});

test('mesma data-base: lacuna desconhecida é dita como não reconhecida; métricas nulas sem motivo também', () => {
  const r = consulta(rotaComparacaoCarteira(TRES, JUN));
  const mx = r.dados.fundos.find(f => f.ticker === 'MXRF11');
  mx.lacunas = ['LACUNA_NOVA_DO_BACKEND'];
  const v = validarComparacaoCarteira(r, TRES, JUN).fundos.find(f => f.ticker === 'MXRF11');
  assert.equal(v.lacunas[0].frase, 'lacuna não reconhecida pela tela (LACUNA_NOVA_DO_BACKEND)');
  assert.equal(v.curto, 'métricas não enviadas');
  assert.match(v.motivo, /não mandou as métricas deste fundo nem o motivo/);
});

test('mesma data-base: tipos são comparados pelo texto cru, como o backend agrupa; só o tipo repetido é recusado', () => {
  const com = mexer => { const r = consulta(rotaComparacaoCarteira(TRES, JUN)); mexer(r.dados.fundos.find(f => f.metricas).metricas.totaisPorTipo); return validarComparacaoCarteira(r, TRES, JUN); };
  const original = com(() => {});
  // "CRI" e "CRI " são dois grupos do GROUP BY do backend: a resposta é legítima e os dois ficam, cada um na sua linha
  const dividir = (t, tipo) => { const g = t.find(t => t.posicoes > 1); const valor = g.valorReais / 2; g.posicoes--; g.valorReais -= valor; t.push({ tipo: tipo(g.tipo), posicoes: 1, valorReais: valor }); };
  const comEspaco = com(t => dividir(t, tipo => tipo + ' '));
  assert.equal(comEspaco.estado, 'com-resposta');
  assert.equal(comEspaco.tipos.length, original.tipos.length + 1);
  // tipo em branco também é um grupo; a linha diz que está em branco, em vez de ficar sem nome
  const emBranco = com(t => dividir(t, () => ''));
  assert.equal(emBranco.estado, 'com-resposta');
  assert.ok(linhasDaCarteira(emBranco).some(l => l.rotulo === 'Tipo: em branco no informe'));
  // o mesmo texto duas vezes não sai de um GROUP BY, e tipo que não é texto não é do contrato
  assert.equal(com(t => { t.push({ ...t[0] }); }).estado, 'invalido');
  assert.equal(com(t => { t[0].tipo = null; }).estado, 'invalido');
});

test('consultas que não respondem: 400 da API (um fundo só, fundo fora do catálogo) vira texto, não número', () => {
  for (const tickers of [['KNCR11'], ['KNCR11', 'FICT11'], ['KNCR11', 'KNCR11']]) {
    assert.equal(amostraPapelComparar('/api/v1/fundos/papel/comparacao-carteira', new URLSearchParams({ tickers: tickers.join(','), dataReferencia: SET })).status, 400);
    assert.equal(amostraPapelComparar('/api/v1/fundos/papel/comparacao-dividendos', new URLSearchParams({ tickers: tickers.join(','), competencia: '2026-09' })).status, 400);
    assert.deepEqual(naData(tickers, SET), { estado: 'erro-consulta' });
    assert.deepEqual(noMes(tickers, '2026-09'), { estado: 'erro-consulta' });
  }
  assert.equal(amostraPapelComparar('/api/v1/fundos/papel/comparacao-carteira', new URLSearchParams({ tickers: 'KNCR11,MXRF11', dataReferencia: 'ontem' })).status, 400);
  assert.equal(amostraPapelComparar('/api/v1/fundos/papel/FICT11/carteira/competencias').status, 404);
  assert.equal(amostraPapelComparar('/api/fundos/papel'), undefined, 'rota de outra amostra passa adiante');
  for (const [modo, estado] of [['erro', 'erro-consulta'], ['sem-api', 'sem-api'], ['ausente', 'nao-disponivel'], ['outro', 'invalido']]) {
    assert.equal(validarComparacaoCarteira({ modo }, TRES, SET).estado, estado);
    assert.equal(validarComparacaoDividendos({ modo }, TRES, '2026-09').estado, estado);
    for (const qual of ['carteira', 'mensal']) {
      const t = textosDaConsulta(estado, qual);
      assert.ok(t.carimbo && t.paragrafos.length >= 2);
      semNumero(t.paragrafos.join(' '));
    }
  }
  assert.match(textosDaConsulta('erro-consulta', 'carteira').paragrafos.join(' '), /recusa a seleção inteira quando um dos fundos não está no catálogo dela/);
});

test('mesmo mês: COMPARAVEL traz os números de cada fundo na base comum, com a cobertura que a API calculou', () => {
  const tickers = ['KNUQ11', 'KNCR11'];
  const r = noMes(tickers, '2026-09');
  assert.equal(r.estado, 'comparavel');
  assert.equal(r.base, 'cota');
  assert.equal(r.rotuloDaBase, 'resultado por cota publicado na tabela da gestora');
  assert.deepEqual(r.fundos.map(f => f.ticker), tickers, 'a ordem é a do pedido');
  const bruto = comparacaoDividendos(tickers, '2026-09');
  r.fundos.forEach((f, i) => {
    const k = bruto.fundos[i].mes.porCotaKinea;
    assert.equal(f.mes.cobertura, k.coberturaPorCotaPublicada);
    assert.equal(f.mes.resultado, k.publicado.resultadoPublicadoPorCota);
    assert.equal(f.mes.distribuicao, k.publicado.distribuicaoPublicadaPorCota);
    assert.equal(new URL(f.mes.fonte.url).hostname, 'fnet.bmfbovespa.com.br');
  });
  // nada é recalculado: uma cobertura "estranha" da API aparece como veio
  const mexida = api(structuredClone(bruto));
  mexida.dados.fundos[0].mes.porCotaKinea.coberturaPorCotaPublicada = 0.5;
  assert.equal(validarComparacaoDividendos(mexida, tickers, '2026-09').fundos[0].mes.cobertura, 0.5);
});

test('mesmo mês: BASES_INCOMPATIVEIS e DADOS_INSUFICIENTES explicam a recusa, sem número', () => {
  const bases = noMes(['KNCR11', 'MXRF11'], '2026-09');
  assert.equal(bases.estado, 'bases-incompativeis');
  assert.deepEqual(bases.fundos.map(f => f.base), ['cota', 'reais']);
  assert.match(textosDoMes(bases).paragrafos[0], /^Não há comparação em 09\/2026: os fundos publicam o resultado em bases diferentes\.$/);

  const grupo = noMes(['KNCR11', 'KNUQ11'], '2026-07');
  assert.equal(grupo.estado, 'dados-insuficientes');
  assert.deepEqual(grupo.fundos.map(f => f.estado), ['com-cobertura', 'sem-cobertura']);
  assert.equal(grupo.fundos[1].fato, 'a fonte não calculou a cobertura: a distribuição publicada vale só para um grupo de cotistas');
  assert.equal(grupo.rotuloDaBase, 'resultado por cota publicado na tabela da gestora', 'a base comum pode existir mesmo sem comparação');

  const semSerie = noMes(['KNCR11', 'HCTR11'], '2026-09');
  assert.equal(semSerie.estado, 'dados-insuficientes');
  assert.equal(semSerie.fundos[1].estado, 'sem-mes');
  assert.equal(semSerie.fundos[1].fato, 'sem resultado e distribuição validados neste mês');

  const divergente = noMes(['MXRF11', 'RECR11'], '2026-07');
  assert.equal(divergente.estado, 'dados-insuficientes');
  assert.match(divergente.fundos[0].fato, /não calculou a cobertura: o total distribuído da tabela não bate com o pagamento descrito/);

  for (const r of [bases, grupo, semSerie, divergente]) {
    for (const f of r.fundos) semNumero(f.fato);
    const t = textosDoMes(r);
    assert.match(t.paragrafos[0], /^Não há comparação em \d{2}\/\d{4}: /);
    semNumero(t.paragrafos.slice(1).join(' '));
  }
});

test('mesmo mês: situação desconhecida não vira estado bom; resposta contraditória é recusada', () => {
  const tickers = ['KNCR11', 'KNUQ11'];
  const boa = () => api(structuredClone(comparacaoDividendos(tickers, '2026-09')));
  const com = mexer => { const r = boa(); mexer(r.dados); return validarComparacaoDividendos(r, tickers, '2026-09'); };
  const nova = com(d => { d.situacao = 'COMPARAVEL_COM_RESSALVA'; });
  assert.deepEqual(nova, { estado: 'nao-reconhecida', situacao: 'COMPARAVEL_COM_RESSALVA' });
  assert.equal(textosDoMes(nova).carimbo, 'Situação não reconhecida');
  assert.deepEqual(com(d => { d.competencia = '2026-08'; }), { estado: 'invalido', motivo: 'outro-mes' });
  assert.deepEqual(com(d => { d.fundos.pop(); }), { estado: 'invalido', motivo: 'outros-fundos' });
  assert.deepEqual(com(d => { d.fundos[1].mes = null; }), { estado: 'invalido', motivo: 'comparavel-sem-numeros' });
  assert.deepEqual(com(d => { d.fundos[1].mes.porCotaKinea.coberturaPorCotaPublicada = null; }), { estado: 'invalido', motivo: 'comparavel-sem-numeros' });
  assert.deepEqual(com(d => { d.fundos[1].mes.porCotaKinea.fonte.url = 'https://exemplo.invalid/r.pdf'; }), { estado: 'invalido', motivo: 'comparavel-sem-numeros' },
    'número sem documento oficial não entra na comparação');
  assert.deepEqual(com(d => { d.baseComum = null; }), { estado: 'invalido', motivo: 'comparavel-sem-numeros' });
  assert.deepEqual(com(d => { d.baseComum = 'BASE_NOVA'; }), { estado: 'invalido', motivo: 'base' });
  for (const base of ['constructor', 'toString', '__proto__']) {
    assert.deepEqual(com(d => { d.baseComum = base; }), { estado: 'invalido', motivo: 'base' });
    assert.deepEqual(com(d => { d.fundos[0].baseResultado = base; }), { estado: 'invalido', motivo: 'mes-de-fundo' });
  }
  assert.deepEqual(com(d => { d.fundos[0].mes.competencia = '2026-08'; }), { estado: 'invalido', motivo: 'mes-de-fundo' });
  assert.deepEqual(com(d => { d.situacao = 'BASES_INCOMPATIVEIS'; d.baseComum = null; }), { estado: 'invalido', motivo: 'bases' });
  assert.deepEqual(com(d => { d.situacao = 'DADOS_INSUFICIENTES'; }), { estado: 'invalido', motivo: 'insuficiente-com-tudo' });
  assert.equal(com(d => { d.situacao = 7; }).estado, 'invalido');
});

test('meses para escolher: o intervalo que a série de cada fundo cobre, do mais recente para o mais antigo', () => {
  const tickers = ['KNCR11', 'HCTR11', 'FICT11'];
  const respostas = tickers.map(t => { const d = amostraDistribuicao(t); return d ? api(d) : { modo: 'ausente' }; });
  assert.deepEqual(mesesDosFundos(tickers, respostas), ['2026-09', '2026-08', '2026-07', '2026-06']);
  assert.deepEqual(mesesDosFundos(['KNCR11'], [{ modo: 'erro' }]), []);
  assert.deepEqual(mesesDosFundos(['KNCR11'], [undefined]), []);
  // intervalo maior que o máximo: a lista não cresce sem fim e ficam os meses MAIS RECENTES, que são os que o leitor procura
  const longos = mesesDosFundos(['KNCR11'], [api({ ticker: 'KNCR11', de: '2020-01', ate: '2026-12', meses: [], competenciasSemDados: [] })]);
  assert.equal(MAXIMO_DE_MESES, 36);
  assert.equal(longos.length, 36, 'intervalo absurdo não vira lista sem fim');
  assert.equal(longos[0], '2026-12');
  assert.equal(longos.at(-1), '2024-01');
  assert.deepEqual(longos.slice(11, 14), ['2026-01', '2025-12', '2025-11'], 'a virada de ano não pula nem repete mês');
  // intervalo que cabe: do primeiro ao último mês, os dois inclusive
  assert.deepEqual(mesesDosFundos(['KNCR11'], [api({ ticker: 'KNCR11', de: '2025-11', ate: '2026-02', meses: [], competenciasSemDados: [] })]),
    ['2026-02', '2026-01', '2025-12', '2025-11']);
  assert.deepEqual(mesesDosFundos(['KNCR11'], [api({ ticker: 'KNCR11', de: '2026-05', ate: '2026-05', meses: [], competenciasSemDados: [] })]), ['2026-05']);
});

test('nenhum ticker literal nas comparações alinhadas, e nenhuma palavra de mérito', () => {
  for (const nome of ['./app/fundos-papel/comparar-alinhado.mjs', './app/fundos-papel/comparar/alinhado.jsx']) {
    const fonte = readFileSync(new URL(nome, import.meta.url), 'utf8');
    // o formato geral de ticker do projeto (tickerBemFormado de app/componentes/papel/fontes.mjs), e não só os terminados em 11
    assert.doesNotMatch(fonte, /\b[A-Z]{4}\d{2}\b/, 'ticker literal em ' + nome);
    assert.doesNotMatch(fonte, /melhor|pior|ranking|rentabilidade|recomendad/i, 'palavra de mérito em ' + nome);
  }
});

test('comparador com fontes contestadas mantém a fonte e não coloca valor lado a lado; recusa resposta contraditória', () => {
  const bruto = comparacaoCarteira(TRES, SET);
  const f = bruto.fundos[0];
  f.lacunas.push('FONTE_TRIMESTRAL_CONTESTADA');
  f.informe.fonteContestada = true;
  assert.equal(validarComparacaoCarteira(api(bruto), TRES, SET).motivo, 'metricas-contestadas');
  f.metricas = null;
  bruto.fundosComparaveis--;
  const r = validarComparacaoCarteira(api(bruto), TRES, SET);
  assert.equal(r.estado, 'com-resposta');
  assert.equal(r.fundos[0].curto, 'fonte contestada');
  assert.equal(r.fundos[0].metricas, null);
  assert.ok(r.fundos[0].informe.url);
  assert.equal(barrasDaDataBase(r, 'valor')[0].valor, null);
});

test('comparador rejeita métricas de outra classe e agregações incoerentes', () => {
  let bruto = comparacaoCarteira(TRES, SET);
  bruto.fundos[0].cnpjClasse = bruto.fundos[1].cnpjClasse;
  assert.equal(validarComparacaoCarteira(api(bruto), TRES, SET).motivo, 'outra-classe');
  bruto = comparacaoCarteira(TRES, SET);
  bruto.fundos[0].metricas.totaisPorTipo[0].valorReais += 1;
  assert.equal(validarComparacaoCarteira(api(bruto), TRES, SET).motivo, 'totais-incoerentes');
  bruto = comparacaoCarteira(TRES, SET);
  bruto.fundos[0].metricas.coberturaCriCra.posicoesSemCodigo++;
  assert.equal(validarComparacaoCarteira(api(bruto), TRES, SET).motivo, 'totais-incoerentes');
});
