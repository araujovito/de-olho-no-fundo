// Fichas da camada funda (/itausa/[empresa], fase I9): filtros validados antes da API, tabela de contas por período e
// ponte entre versões, sobre as amostras reais da rota de demonstrações (scripts/amostras/itausa-i2-*).
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import {
  CNPJ_ITAUSA, DEMONSTRACOES, FICHAS, LACUNA_COPA, caminhoDemonstracoes, colunasDasContas, dataValida, emMil, lerFiltros,
  linhasDasContas, linkDaFicha, ponteDasVersoes, primeiraEntrega, procurarFicha, respostaDasDemonstracoes, validarDemonstracoes,
} from './app/itausa/ficha-modelo.mjs';
import { responder } from './scripts/api-amostras.mjs';

const amostra = cnpj => JSON.parse(readFileSync(new URL(`./scripts/amostras/itausa-i2-demonstracoes-${cnpj}.json`, import.meta.url), 'utf8'));

test('as oito fichas: a holding e as sete investidas, cada uma com CNPJ de 14 dígitos e escopo padrão', () => {
  assert.equal(FICHAS.length, 8);
  assert.deepEqual(FICHAS.map(f => f.id), ['holding', 'itau-unibanco', 'aegea', 'motiva', 'alpargatas', 'dexco',
    'copa-energia', 'nts']);
  for (const f of FICHAS) {
    assert.match(f.cnpj, /^\d{14}$/);
    assert.ok(['ind', 'con'].includes(f.escopo));
    assert.equal(procurarFicha(f.id), f);
  }
  assert.equal(procurarFicha('holding').cnpj, CNPJ_ITAUSA);
  assert.equal(procurarFicha('holding').escopo, 'ind');
  assert.equal(procurarFicha('nts').escopo, 'ind');
  assert.equal(procurarFicha('copa-energia').semRegistro, true);
  for (const x of ['__proto__', 'constructor', 'inexistente', '', null]) assert.equal(procurarFicha(x), null);
  assert.match(LACUNA_COPA.motivo, /Sem registro de companhia aberta na CVM/);
});

test('filtros: o que não vale volta ao padrão e é listado; nada inválido vai à API', () => {
  const holding = procurarFicha('holding');
  assert.deepEqual(lerFiltros({}, holding), { demonstracao: 'DRE', escopo: 'ind', periodo: null, corte: null, ignorados: [] });
  assert.deepEqual(lerFiltros({ demonstracao: 'bpa', escopo: 'CON', periodo: '2025-12-31', corte: '2026-01-15' }, holding),
    { demonstracao: 'BPA', escopo: 'con', periodo: '2025-12-31', corte: '2026-01-15', ignorados: [] });
  const ruim = lerFiltros({ demonstracao: 'XYZ', escopo: 'tudo', periodo: '2025-02-30', corte: "1' or 1=1" }, holding);
  assert.deepEqual(ruim, { demonstracao: 'DRE', escopo: 'ind', periodo: null, corte: null,
    ignorados: ['demonstração', 'escopo', 'período', 'data de corte'] });
  assert.equal(lerFiltros({ demonstracao: ['DVA', 'DRE'] }, holding).demonstracao, 'DVA');
  assert.equal(DEMONSTRACOES.length, 8);
  assert.equal(dataValida('2024-02-29'), '2024-02-29');
  assert.equal(dataValida('2025-02-29'), null);
  assert.equal(caminhoDemonstracoes(CNPJ_ITAUSA, lerFiltros({}, holding)),
    '/api/companhias/61532644000115/demonstracoes?demonstracao=DRE&escopo=ind');
  assert.equal(caminhoDemonstracoes('08827501000158', { demonstracao: 'DRE', escopo: 'con', periodo: '2024-12-31', corte: null }),
    '/api/companhias/08827501000158/demonstracoes?demonstracao=DRE&escopo=con&periodo=2024-12-31');
  assert.equal(linkDaFicha('aegea', { demonstracao: 'DRE', escopo: 'con', periodo: '2024-12-31', corte: '2025-03-19' }),
    '/itausa/aegea?demonstracao=DRE&escopo=con&periodo=2024-12-31&corte=2025-03-19#demonstracoes');
});

test('o padrão de cada ficha bate com a amostra gravada (a API de amostras responde à consulta da página)', () => {
  const holding = procurarFicha('holding');
  const [caminho, busca] = caminhoDemonstracoes(holding.cnpj, lerFiltros({}, holding)).split('?');
  assert.equal(responder(caminho, '?' + busca), 'itausa-i2-demonstracoes-' + CNPJ_ITAUSA);
  const aegea = procurarFicha('aegea');
  const [c2, b2] = caminhoDemonstracoes(aegea.cnpj, lerFiltros({ periodo: '2024-12-31' }, aegea)).split('?');
  assert.equal(responder(c2, '?' + b2), 'itausa-i2-demonstracoes-08827501000158');
});

test('DRE 3T26 individual da Itaúsa: equivalência de R$ 4.910 mi no trimestre, conta 3.04.06, com linha e versão', () => {
  const d = amostra(CNPJ_ITAUSA);
  assert.ok(validarDemonstracoes(d));
  const colunas = colunasDasContas(d.contas);
  assert.deepEqual(colunas.map(c => c.rotulo), ['01/07/2026 a 30/09/2026', '01/01/2026 a 30/09/2026']);
  const linhas = linhasDasContas(d.contas, colunas);
  assert.equal(linhas.length, d.contas.length / 2);
  const equivalencia = linhas.find(l => l.codigo === '3.04.06');
  assert.equal(equivalencia.nivel, 3);
  const trimestre = equivalencia.celulas[0];
  assert.equal(trimestre.valor, 4910000000);
  assert.equal(emMil(trimestre.valor), '4.910.000');
  assert.equal(trimestre.origem.linha, 184179);
  assert.equal(trimestre.origem.documento, 162174);
  assert.equal(trimestre.origem.versao, 1);
  // ordem do plano de contas: 3.01 antes de 3.02 … e 3.10 depois de 3.09
  const codigos = linhas.map(l => l.codigo);
  assert.equal(codigos[0], '3.01');
  assert.ok(codigos.indexOf('3.04.06') > codigos.indexOf('3.04'));
  assert.deepEqual(ponteDasVersoes(d.contas), []);
  assert.equal(primeiraEntrega(d.versoes, d.periodo), '2026-11-09');
});

test('Aegea 2024: a reapresentação aparece como duas publicações e a ponte calcula a diferença sem inventar valor', () => {
  const d = amostra('08827501000158');
  assert.ok(validarDemonstracoes(d));
  const doPeriodo = d.versoes.filter(v => v.dataReferenciaDocumento === '2024-12-31');
  assert.deepEqual(doPeriodo.map(v => v.versao), [1, 2, 3]);
  assert.equal(primeiraEntrega(d.versoes, '2024-12-31'), '2025-03-19');
  const ponte = ponteDasVersoes(d.contas);
  assert.ok(ponte.length > 0);
  const receita = ponte.find(p => p.codigo === '3.01');
  assert.equal(receita.leitura.valor, 14029309000);
  assert.equal(receita.outra.valor, 14212394000);
  assert.equal(receita.diferenca.valor, 14029309000 - 14212394000);
  assert.equal(receita.diferenca.estado, 'calculado');
  assert.equal(receita.leitura.origem.documento, 156163);
  assert.equal(receita.outra.origem.documento, 151964);
  // cada item da ponte é de fato uma diferença entre publicações
  for (const p of ponte) assert.notEqual(p.leitura.valor, p.outra.valor);
});

test('ausente nunca vira zero: valor null fica fora do cálculo e da escrita', () => {
  assert.equal(emMil(null), null);
  assert.equal(emMil(undefined), null);
  assert.equal(emMil(0), '0');
  assert.equal(emMil(-1500), '−1,5');
  const contas = [{ codigo: '3.01', descricao: 'Receita', inicio: '2025-01-01', fim: '2025-12-31', valor: null, origem: {},
    outrasVersoes: [{ valor: 10, origem: {} }] }];
  const [p] = ponteDasVersoes(contas);
  assert.equal(p.diferenca.valor, null);
  assert.equal(p.diferenca.estado, 'nao-localizado');
  assert.ok(validarDemonstracoes({ estado: 'nao-localizado', contas: [], versoes: [], periodosDisponiveis: [], companhia: {} }));
  assert.equal(validarDemonstracoes({ estado: 'informado', contas: [{ codigo: '1', valor: '10', origem: {} }],
    versoes: [], periodosDisponiveis: [], companhia: {} }), false);
  assert.equal(validarDemonstracoes(null), false);
});

test('balanço: coluna de saldo na data quando a conta não tem início', () => {
  const contas = [
    { codigo: '1', descricao: 'Ativo Total', inicio: null, fim: '2026-09-30', valor: 1, origem: {} },
    { codigo: '1', descricao: 'Ativo Total', inicio: null, fim: '2025-12-31', valor: 2, origem: {} },
  ];
  assert.deepEqual(colunasDasContas(contas).map(c => c.rotulo), ['Em 30/09/2026', 'Em 31/12/2025']);
});

test('rótulo curto do período, para o bloco do celular', async () => {
  const { intervaloCurto } = await import('./app/itausa/ficha-modelo.mjs');
  assert.equal(intervaloCurto('2026-07-01', '2026-09-30'), 'jul–set/2026');
  assert.equal(intervaloCurto('2025-10-01', '2026-09-30'), 'out/2025–set/2026');
  const [c] = colunasDasContas([{ codigo: '3.01', inicio: '2024-01-01', fim: '2024-12-31', valor: 1, origem: {} }]);
  assert.equal(c.curto, 'jan–dez/2024');
});

test('DMPL: a mesma conta e período preservam cada componente do patrimônio do CSV da CVM', () => {
  const recorte = new URL('../backend/src/test/resources/itausa/i2/itr_cia_aberta_DMPL_ind_2026.csv', import.meta.url);
  const contas = readFileSync(recorte, 'latin1').trim().split(/\r?\n/).slice(1).flatMap((linha, i) => {
    const [cnpj, , , , , , , , ordem, inicio, fim, colunaDf, codigo, descricao, valor] = linha.split(';');
    if (cnpj !== '61.532.644/0001-15' || ordem !== 'ÚLTIMO' || codigo !== '5.01') return [];
    return [{ codigo, descricao, colunaDf, inicio, fim, valor: Number(valor) * 1000, origem: { linha: i + 2 } }];
  });
  assert.ok(contas.length > 2);
  const linhas = linhasDasContas(contas);
  assert.deepEqual(new Set(linhas.map(l => l.colunaDf)), new Set(contas.map(c => c.colunaDf)));
  for (const c of contas) assert.deepEqual(linhas.find(l => l.colunaDf === c.colunaDf)?.celulas, [c]);
  assert.equal(new Set(linhas.map(l => l.chave)).size, linhas.length);
});

test('DMPL: a ponte distingue componentes, exercícios e versões do mesmo documento', () => {
  const origem = { documento: 162174, versao: 2 };
  const contas = [
    { inicio: '2026-01-01', colunaDf: 'Capital' },
    { inicio: '2026-01-01', colunaDf: 'Reservas' },
    { inicio: '2026-07-01', colunaDf: 'Capital' },
  ].map(c => ({ ...c, codigo: '5.01', fim: '2026-09-30', valor: 2, origem,
    outrasVersoes: [1, 3].map(versao => ({ valor: 1, origem: { ...origem, versao } })) }));
  const ponte = ponteDasVersoes(contas);
  assert.equal(ponte.length, 6);
  assert.equal(new Set(ponte.map(p => p.chave)).size, ponte.length);
  assert.equal(ponte.filter(p => p.colunaDf === 'Reservas').length, 2);
});

test('a ficha não exibe demonstração de outra empresa, escopo, período ou data de corte', () => {
  const ficha = procurarFicha('holding');
  const d = amostra(ficha.cnpj);
  const f = lerFiltros({ periodo: d.periodo }, ficha);
  const resolver = dados => respostaDasDemonstracoes({ modo: 'api', dados }, ficha, f);
  assert.equal(resolver(d).dados, d);
  for (const dados of [
    { ...d, companhia: { ...d.companhia, cnpj: '08827501000158' } },
    { ...d, demonstracao: 'BPA' }, { ...d, escopo: 'con' },
    { ...d, periodo: '2025-09-30' }, { ...d, corte: '2026-12-01' },
  ]) assert.deepEqual(resolver(dados), { modo: 'ausente' });
  assert.deepEqual(resolver({ ...d, contas: [null] }), { modo: 'erro' });
  assert.deepEqual(resolver({ ...d, contas: [{ ...d.contas[0], fim: '2026-02-30' }] }), { modo: 'erro' });
});
