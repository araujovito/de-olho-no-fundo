import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import {
  INDICADORES, calculoDe, cnpjDaRota, cnpjFormatado, comoVeio, emMilhoes, entregaDoExercicio, entregaSemNumeros, filtrarUniverso, linkCvm,
  numeroDe, paineisDeCompanhias, reaisExatos, rotuloDaCompanhia, setoresDoUniverso,
} from './app/companhias.mjs';

// Amostras: respostas da API sobre o recorte de teste da CVM (backend/src/test/resources/cvm-cia), geradas e conferidas
// por CompanhiasApiIT. As companhias são as do recorte, escolhidas lá para cobrir cada plano de contas e cada exceção.
const amostra = nome => JSON.parse(readFileSync(new URL('./scripts/amostras/' + nome + '.json', import.meta.url), 'utf8'));
const lista = amostra('companhias');
const porPlano = plano => lista.companhias.find(i => i.ultimoExercicio?.plano === plano);

test('CNPJ do endereço: com ou sem pontuação; inválido ou estranho → null', () => {
  assert.equal(cnpjDaRota('33000167000101'), '33000167000101');
  assert.equal(cnpjDaRota('33.000.167-0001-01'), '33000167000101');
  assert.equal(cnpjDaRota('12abc34501de35'), '12ABC34501DE35', 'alfanumérico');
  for (const ruim of ['33000167000102', '3300016700010', '', 'x'.repeat(40), '../../api', undefined, null])
    assert.equal(cnpjDaRota(ruim), null, String(ruim));
  assert.equal(cnpjFormatado('33000167000101'), '33.000.167/0001-01');
  assert.equal(cnpjFormatado('12ABC34501DE35'), '12.ABC.345/01DE-35');
});

test('lista: o critério e os totais vêm da API; a amostra tem uma companhia sem DFP', () => {
  assert.match(lista.criterio, /ATIVO.*Categoria A.*BOLSA/);
  assert.equal(lista.total, lista.companhias.length);
  assert.equal(lista.comDfp, lista.companhias.filter(i => i.ultimoExercicio).length);
  assert.ok(lista.companhias.some(i => i.ultimoExercicio === null));
});

test('busca por nome sem acento e sem diferença de maiúscula, por CNPJ com ou sem pontuação, e filtro por setor', () => {
  const nomes = r => r.map(i => i.companhia.cnpj);
  const petroleo = lista.companhias.find(i => i.companhia.denominacaoSocial.includes('PETRÓLEO'));
  assert.deepEqual(nomes(filtrarUniverso(lista.companhias, { busca: 'petroleo' })), [petroleo.companhia.cnpj]);
  assert.deepEqual(nomes(filtrarUniverso(lista.companhias, { busca: '33.000.167/0001-01' })), [petroleo.companhia.cnpj]);
  assert.equal(filtrarUniverso(lista.companhias, {}).length, lista.companhias.length);
  const bancos = filtrarUniverso(lista.companhias, { setor: 'Bancos' });
  assert.ok(bancos.length >= 2 && bancos.every(i => i.companhia.setorAtividade === 'Bancos'));
  assert.equal(filtrarUniverso(lista.companhias, { busca: 'banco', setor: 'Petróleo e Gás' }).length, 0);
  assert.equal(filtrarUniverso(lista.companhias, { busca: 'nada parecido' }).length, 0);
  // a busca é texto, não expressão regular
  assert.equal(filtrarUniverso(lista.companhias, { busca: '.*' }).length, 0);
});

test('setores: os declarados no cadastro, em ordem alfabética, com a contagem', () => {
  const s = setoresDoUniverso(lista.companhias);
  assert.equal(s.reduce((t, x) => t + x.total, 0), lista.companhias.filter(i => i.companhia.setorAtividade).length);
  assert.deepEqual(s.map(x => x.setor), [...s.map(x => x.setor)].sort((a, b) => a.localeCompare(b, 'pt-BR')));
  assert.equal(s.find(x => x.setor === 'Bancos').total, 2);
});

test('valores: lista em R$ milhões com uma casa; página com o valor exato e como veio; ausente nunca vira zero', () => {
  const e = porPlano('EMPRESAS').ultimoExercicio;
  const ativo = numeroDe(e, 'ATIVO_TOTAL');
  assert.equal(emMilhoes(ativo).texto, new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 })
    .format(ativo.valorReais / 1e6));
  assert.equal(reaisExatos(ativo), new Intl.NumberFormat('pt-BR').format(ativo.valorReais));
  assert.match(comoVeio(ativo), /^como veio: [\d.]+ em R\$( mil)?$/);
  for (const situacao of ['NAO_SE_APLICA', 'NAO_LOCALIZADO', 'INCOMPLETO']) {
    const n = { situacao, valorReais: null };
    assert.equal(emMilhoes(n).valor, null);
    assert.equal(emMilhoes(n).texto, { NAO_SE_APLICA: 'não se aplica', NAO_LOCALIZADO: 'não localizado', INCOMPLETO: 'incompleto' }[situacao]);
    assert.equal(reaisExatos(n), null);
    assert.equal(comoVeio(n), null);
  }
  // zero declarado é 0,0; valor pequeno não vira zero
  assert.equal(emMilhoes({ situacao: 'INFORMADO', valorReais: 0 }).texto, '0,0');
  assert.equal(emMilhoes({ situacao: 'INFORMADO', valorReais: 12345 }).texto, 'menos de 0,1');
  assert.equal(emMilhoes({ situacao: 'INFORMADO', valorReais: -12345 }).texto, 'menos de 0,1, negativo');
  assert.equal(emMilhoes({ situacao: 'INFORMADO', valorReais: -3425000 }).texto, '-3,4');
  // valor presente com situação de ausência não é mostrado
  assert.equal(reaisExatos({ situacao: 'NAO_LOCALIZADO', valorReais: 10 }), null);
  assert.equal(entregaDoExercicio(e), `DFP versão ${e.versao}, entregue em ${e.dataEntrega.split('-').reverse().join('/')}`);
});

test('bancos e seguradoras: receita e empréstimos "não se aplica", dívida em cálculo também; ativo e lucro informados', () => {
  for (const plano of ['INSTITUICAO_FINANCEIRA', 'SEGURADORA']) {
    const e = porPlano(plano).ultimoExercicio;
    for (const i of ['RECEITA', 'EMPRESTIMOS_CIRCULANTE', 'EMPRESTIMOS_NAO_CIRCULANTE'])
      assert.equal(numeroDe(e, i).situacao, 'NAO_SE_APLICA', plano + ' ' + i);
    for (const i of ['DIVIDA_BRUTA', 'DIVIDA_LIQUIDA']) assert.equal(calculoDe(e, i).situacao, 'NAO_SE_APLICA');
    for (const i of ['ATIVO_TOTAL', 'LUCRO_LIQUIDO']) assert.equal(numeroDe(e, i).situacao, 'INFORMADO');
  }
});

test('página da companhia: cada número informado tem arquivo, linha, conta, versão e data de entrega', () => {
  for (const { companhia } of lista.companhias) {
    const d = amostra('companhia-' + companhia.cnpj);
    assert.equal(d.companhia.cnpj, companhia.cnpj);
    for (const e of d.exercicios) {
      assert.ok(Number.isSafeInteger(e.versao) && /^\d{4}-\d{2}-\d{2}$/.test(e.dataEntrega), companhia.cnpj);
      assert.ok(linkCvm(e.linkDocumento) && linkCvm(e.fonteUrl));
      assert.deepEqual(e.numeros.map(n => n.indicador), INDICADORES);
      for (const n of e.numeros.filter(x => x.situacao === 'INFORMADO')) {
        assert.ok(n.arquivo && Number.isSafeInteger(n.linha) && n.codigoConta && n.descricaoConta, n.indicador);
        assert.ok(Number.isFinite(n.valorReais));
      }
      for (const n of e.numeros.filter(x => x.situacao !== 'INFORMADO')) assert.ok(n.motivo, 'ausência com motivo');
      for (const c of e.calculos) assert.equal(c.calculo, true, 'cálculo rotulado');
    }
  }
});

test('entrega indexada mais nova que os números: a página avisa; a mesma entrega não gera aviso', () => {
  for (const { companhia } of lista.companhias) {
    const d = amostra('companhia-' + companhia.cnpj);
    assert.ok('ultimaEntregaIndexada' in d, 'a amostra traz o campo da API: ' + companhia.cnpj);
    if (d.exercicios.length > 0) assert.equal(entregaSemNumeros(d), null, 'no recorte, a última entrega é a dos números');
  }
  const exercicios = [{ dataReferencia: '2025-12-31', versao: 2 }];
  const entrega = (dataReferencia, versao) => ({ dataReferencia, versao, dataEntrega: '2026-09-03', idDocumento: 1 });
  assert.equal(entregaSemNumeros({ exercicios, ultimaEntregaIndexada: entrega('2025-12-31', 2) }), null);
  assert.equal(entregaSemNumeros({ exercicios, ultimaEntregaIndexada: entrega('2025-12-31', 1) }), null);
  assert.equal(entregaSemNumeros({ exercicios, ultimaEntregaIndexada: entrega('2025-12-31', 3) }).versao, 3);
  assert.equal(entregaSemNumeros({ exercicios, ultimaEntregaIndexada: entrega('2026-06-30', 1) }).dataReferencia, '2026-06-30');
  assert.equal(entregaSemNumeros({ exercicios: [], ultimaEntregaIndexada: entrega('2026-06-30', 1) }).versao, 1);
  assert.equal(entregaSemNumeros({ exercicios, ultimaEntregaIndexada: null }), null, 'sem entrega indexada, sem aviso');
  assert.equal(entregaSemNumeros(undefined), null);
});

test('links: só documentos da CVM viram href, sempre HTTPS', () => {
  const dados = 'https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/DFP/DADOS/dfp_cia_aberta_2025.zip';
  const documento = 'www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?NumeroSequencialDocumento=1';
  assert.equal(linkCvm(dados), dados);
  assert.equal(linkCvm('http://' + documento), 'https://' + documento);
  assert.equal(linkCvm('http://rad.cvm.gov.br/documento'), 'https://rad.cvm.gov.br/documento');
  for (const ruim of ['javascript:alert(1)', 'https://dados.cvm.gov.br.exemplo.com/x', 'https://exemplo.com/',
    'https://dados.cvm.gov.br@exemplo.com/x', 'https://usuario:senha@dados.cvm.gov.br/x',
    'https://dados.cvm.gov.br:443/x', 'http://www.rad.cvm.gov.br:8080/x', null])
    assert.equal(linkCvm(ruim), null, String(ruim));
});

test('rótulo da Minha lista: denominação em texto simples, até 80 caracteres', () => {
  assert.equal(rotuloDaCompanhia({ denominacaoSocial: '  Companhia  <b>Fictícia</b> S.A. ' }), 'Companhia b Fictícia /b S.A.');
  assert.equal(rotuloDaCompanhia({ denominacaoSocial: 'x'.repeat(120) }).length, 80);
  assert.equal(rotuloDaCompanhia({ cnpj: '33000167000101' }), 'CNPJ 33.000.167/0001-01');
});

test('painéis da Minha lista: um por companhia do universo, mesma entrega citada uma vez, dívida líquida como cálculo', () => {
  const p = paineisDeCompanhias(lista);
  assert.deepEqual(Object.keys(p), lista.companhias.map(i => 'companhia:' + i.companhia.cnpj));
  for (const { companhia: c, ultimoExercicio: e } of lista.companhias) {
    const painel = p['companhia:' + c.cnpj];
    assert.equal(painel.pagina, '/companhias/' + c.cnpj);
    if (!e) { assert.deepEqual(painel.dados, []); assert.equal(painel.fonte, null); continue; }
    assert.deepEqual(painel.dados.map(d => d.rotulo), ['Ativo total', 'Caixa e equivalentes', 'Patrimônio líquido', 'Receita',
      'Lucro ou prejuízo', 'Dívida líquida (cálculo)']);
    assert.equal(painel.fonte.url, e.linkDocumento.replace(/^http:/, 'https:'));
    assert.match(painel.fonte.data, /^Exercício encerrado em \d{2}\/\d{2}\/\d{4}$/);
    for (const d of painel.dados) assert.ok(d.tipo === 'milhoes' ? Number.isFinite(d.valor) : typeof d.valor === 'string');
  }
  const banco = p['companhia:' + porPlano('INSTITUICAO_FINANCEIRA').companhia.cnpj];
  assert.deepEqual(banco.dados.filter(d => d.tipo === 'texto').map(d => [d.rotulo, d.valor]),
    [['Receita', 'Não se aplica'], ['Dívida líquida (cálculo)', 'Não se aplica']]);
  assert.deepEqual(paineisDeCompanhias(null), {});
  assert.deepEqual(paineisDeCompanhias({ companhias: [{ companhia: { cnpj: '123' }, ultimoExercicio: null }] }), {});
});
