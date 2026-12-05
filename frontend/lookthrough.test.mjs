import { test } from 'node:test';
import assert from 'node:assert/strict';
import { cnpjFormatado, descreverCaminho, detalheLegivel, motivoCurto, devedoresLookThroughValidos, emMilhoes, escolherCompetencia, evidencias,
  linhasDeEmissores, linhasNaoDetalhadas, partesDoResumo, pct, resumoValido, situacaoDoVeiculo, somaConfere,
  totalPorMotivo } from './app/lookthrough.mjs';

// Forma das respostas de LookThroughGravado, com números redondos (não são os do RURA11).
const fonte = (...documentos) => ({ descricao: 'CDA', documentos, coletadoEmDe: '2026-12-05T11:54:38Z', coletadoEmAte: '2026-12-05T11:54:38Z' });
const resumo = (extra = {}) => ({
  competencia: '2026-09', versao: { versao: 1 }, patrimonioLiquido: 1000,
  direta: { valor: 600, percentualDoPl: 60, fonte: fonte(1) }, diretaDiferencaSaldoPl: -0.2,
  indiretaDetalhada: { valor: 250.12345678, percentualDoPl: 25.01, fonte: fonte(2, 3) },
  indiretaNaoDetalhada: { valor: 149.87654322, percentualDoPl: 14.99, fonte: fonte(1, 4) },
  soma: 1000, somaIgualAoPl: true, naoDetalhadoPorMotivo: [], foraDoPatrimonio: 0, ...extra,
});

test('formata R$ mi com duas casas e %PL da API, sem inventar zero', () => {
  assert.equal(emMilhoes(1645126021.13), '1.645,13');
  assert.equal(emMilhoes(-10710000), '-10,71');
  assert.equal(emMilhoes(null), '–');
  assert.equal(pct(26.29), '26,29%');
  assert.equal(pct(undefined), '–');
  assert.equal(cnpjFormatado('61080311000100'), '61.080.311/0001-00');
  assert.equal(cnpjFormatado('123'), '123');
});

test('o resumo tem três parcelas com fonte e só diz "igual ao PL" se a soma fecha nas duas contas', () => {
  const r = resumo();
  assert.ok(resumoValido(r));
  assert.deepEqual(partesDoResumo(r).map(p => [p.campo, p.valor, p.documentos]),
    [['direta', 600, [1]], ['indiretaDetalhada', 250.12345678, [2, 3]], ['indiretaNaoDetalhada', 149.87654322, [1, 4]]]);
  assert.ok(somaConfere(r));
  assert.equal(somaConfere(resumo({ somaIgualAoPl: false })), false);
  assert.equal(somaConfere(resumo({ patrimonioLiquido: 1000.5 })), false);
  assert.equal(resumoValido(resumo({ competencia: '2026-13' })), false);
  assert.equal(resumoValido(resumo({ direta: { valor: 600 } })), false, 'número sem fonte não entra');
});

test('emissores: uma linha por emissor e, abaixo, a indireta aberta por fundo, conferida com o total', () => {
  const linhas = linhasDeEmissores({ emissores: [
    { emissorDeclaradoCnpj: '02773542000122', emissorDeclaradoNome: 'SECURITIZADORA A', direta: 265, indireta: 57.5,
      total: 322.5, percentualDoPl: 19.6, fonte: fonte(1, 2),
      indiretaPorFundo: [{ cnpjFundo: '68164780000149', nomeFundo: 'FUNDO X', valor: 56.5 }, { cnpjFundo: '11111111000111', nomeFundo: null, valor: 1 }] },
    { emissorDeclaradoCnpj: '62232889000190', emissorDeclaradoNome: '', direta: 0, indireta: 55, total: 55,
      percentualDoPl: 3.3, fonte: fonte(3), indiretaPorFundo: [{ cnpjFundo: '51550112000157', nomeFundo: 'FUNDO Y', valor: 54 }] },
    { emissorDeclaradoCnpj: '10753164000143', emissorDeclaradoNome: 'SÓ DIRETA', direta: 10, indireta: 0, total: 10,
      percentualDoPl: 0.6, fonte: fonte(1), indiretaPorFundo: [] },
  ] });
  assert.deepEqual(linhas.map(l => [l.tipo, l.nome]), [['emissor', 'SECURITIZADORA A'], ['via', 'FUNDO X'],
    ['via', 'Fundo CNPJ 11.111.111/0001-11'], ['emissor', 'Nome não declarado'], ['via', 'FUNDO Y'], ['emissor', 'SÓ DIRETA']]);
  assert.deepEqual(linhas.filter(l => l.tipo === 'emissor').map(l => l.viaConfere), [true, false, true]);
  assert.deepEqual(linhasDeEmissores(null), []);
});

test('não detalhado: maior primeiro, com o link da CDA do nó e da CDA do investido, e soma por motivo', () => {
  const linhas = linhasNaoDetalhadas({ parcelas: [
    { ordem: 1, motivo: 'CARTEIRA_NAO_DIVULGADA', valor: 15.7, cnpjFundo: '57131490000182', nomeFundo: 'PONTO',
      documentoId: 1348746, caminhoXml: 'LISTA_ATIV/COTAS[4]', documentoInvestidoId: null, caminho: [] },
    { ordem: 2, motivo: 'PL_INCOERENTE', valor: 79.2, cnpjFundo: '59521704000152', nomeFundo: null,
      documentoId: 1348746, caminhoXml: 'LISTA_ATIV/COTAS[9]', documentoInvestidoId: 1386424, caminho: [] },
    { ordem: 3, motivo: 'PL_INCOERENTE', valor: 20.8, cnpjFundo: null, nomeFundo: null, documentoId: 1348746,
      caminhoXml: 'LISTA_ATIV', documentoInvestidoId: null, caminho: [] },
    { ordem: 4, motivo: 'PL_INCOERENTE', valor: null },
  ] });
  assert.deepEqual(linhas.map(l => l.ordem), [2, 3, 1]);
  assert.equal(linhas[0].fundo, 'CNPJ 59.521.704/0001-52');
  assert.equal(linhas[0].linkInvestido, 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1386424');
  assert.equal(linhas[1].fundo, 'Fundo não identificado');
  assert.equal(linhas[2].linkInvestido, null);
  const porMotivo = totalPorMotivo(linhas);
  assert.equal(Math.round(porMotivo.get('PL_INCOERENTE') * 10), 1000);
  assert.equal(porMotivo.get('CARTEIRA_NAO_DIVULGADA'), 15.7);
});

test('caminho de cotas em nomes, com CNPJ quando o nome não veio', () => {
  const caminho = [{ detentor: '42479593000160', caminhoXml: 'LISTA_ATIV/COTAS[3]', investido: '51550112000157' },
    { detentor: '51550112000157', caminhoXml: 'LISTA_ATIV/COTAS[1]', investido: '62161600000199' }];
  assert.equal(descreverCaminho(caminho, { '51550112000157': 'GOPLAN' }), 'GOPLAN → CNPJ 62.161.600/0001-99');
  assert.equal(descreverCaminho([], {}), 'Na própria CDA do RURA11');
});

test('ligações: evidência com documento abre a página; cadastro sem documento diz isso', () => {
  const lista = evidencias({ evidencias: [
    { fonte: 'Relatório Gerencial out/2026', documentoId: 1385016, pagina: 4, trecho: 'texto', documental: true },
    { fonte: 'Cadastro do Fundos.NET', documentoId: null, pagina: null, trecho: null, documental: true },
  ] });
  assert.equal(lista[0].link, 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1385016#page=4');
  assert.equal(lista[0].onde, 'documento 1385016, p. 4');
  assert.equal(lista[1].link, null);
  assert.equal(lista[1].onde, 'sem documento (cadastro)');
  assert.match(situacaoDoVeiculo('ABERTO'), /^Aberto/);
  assert.match(situacaoDoVeiculo('PL_INCOERENTE'), /PL do veículo/);
  assert.equal(situacaoDoVeiculo('LIMITE_DE_NIVEIS'), 'Não detalhado: limite de niveis');
});

test('competência pedida só vale se estiver publicada; senão, a mais recente', () => {
  const lista = [{ competencia: '2025-12' }, { competencia: '2026-09' }, { competencia: '2026-06' }];
  assert.deepEqual(escolherCompetencia(lista, '2026-06'), { meses: ['2026-09', '2026-06', '2025-12'], selecionada: '2026-06' });
  assert.equal(escolherCompetencia(lista, '2026-03').selecionada, '2026-09');
  assert.equal(escolherCompetencia(lista, '../x').selecionada, '2026-09');
  assert.equal(escolherCompetencia(undefined, null).selecionada, null);
});

test('exposição por devedor do look-through: só aparece com lista de nome e valor; outra forma é ausência', () => {
  assert.ok(devedoresLookThroughValidos({ devedores: [{ nome: 'DEVEDOR A', total: 10 }] }));
  assert.equal(devedoresLookThroughValidos(null), false);
  assert.equal(devedoresLookThroughValidos({ devedores: [] }), false);
  assert.equal(devedoresLookThroughValidos({ devedores: [{ nome: 'DEVEDOR A' }] }), false);
  assert.equal(devedoresLookThroughValidos({ itens: [{ nome: 'DEVEDOR A', total: 10 }] }), false);
});

test('detalhe: só os valores em reais viram pt-BR; percentual, CNPJ e competência ficam como vieram', () => {
  assert.equal(detalheLegivel('PL declarado 152333764.44; posições declaradas somam 197936907.79 (29.9% do PL)'),
    'PL declarado R$ 152.333.764,44; posições declaradas somam R$ 197.936.907,79 (29.9% do PL)');
  assert.equal(detalheLegivel('PL declarado 0.00'), 'PL declarado R$ 0,00');
  assert.equal(detalheLegivel('a listagem guardada de 57131490000182 não tem CDA ativa de 2026-09'),
    'a listagem guardada de 57131490000182 não tem CDA ativa de 2026-09');
  assert.equal(detalheLegivel(null), '–');
  assert.equal(motivoCurto('PL_INCOERENTE', 'descrição longa'), 'PL do investido incoerente');
  assert.equal(motivoCurto('MOTIVO_NOVO', 'descrição da API'), 'descrição da API');
});
