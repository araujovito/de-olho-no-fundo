// /itausa/governanca (fase I9): pessoa física só agregada, remuneração por órgão, VLMO por cargo e classe e CGVN com a
// explicação, sobre as amostras reais das rotas de controle (I1) e governança (I5).
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import {
  ADOCAO, COMPANHIAS, caminhosGovernanca, lerFiltrosGovernanca, linhasDoControle, mesCurto, paragrafos,
  praticasComExplicacao, remuneracaoPorOrgao, texto, validarControle, validarGovernanca, vlmoPorCargo,
} from './app/itausa/governanca/modelo.mjs';
import { corpo } from './scripts/api-amostras.mjs';

const ler = nome => JSON.parse(readFileSync(new URL(`./scripts/amostras/${nome}.json`, import.meta.url), 'utf8'));
const governanca = ler('itausa-i5-governanca-61532644000115');
const dexco = ler('itausa-i5-governanca-97837181000147');
const controle = ler('itausa-i1-fre-61532644000115').controle;
const CPF = /(?<!\d)\d{3}\.\d{3}\.\d{3}-\d{2}(?!\d)/;

test('filtros: Itaúsa e 3 meses por padrão; companhia fora da camada funda e meses fora de 1..24 são ignorados', () => {
  const padrao = lerFiltrosGovernanca({});
  assert.equal(padrao.companhia.cnpj, '61532644000115');
  assert.equal(padrao.meses, 3);
  assert.deepEqual(padrao.ignorados, []);
  assert.equal(lerFiltrosGovernanca({ companhia: '97.837.181/0001-47' }).companhia.nome, 'Dexco');
  const ruim = lerFiltrosGovernanca({ companhia: '33000167000101', meses: '25' });
  assert.equal(ruim.companhia.cnpj, '61532644000115');
  assert.equal(ruim.meses, 3);
  assert.deepEqual(ruim.ignorados, ['companhia', 'meses']);
  assert.equal(lerFiltrosGovernanca({ meses: '0' }).meses, 3);
  assert.equal(lerFiltrosGovernanca({ meses: '12' }).meses, 12);
  assert.equal(COMPANHIAS.length, 7);
  // o caminho padrão é exatamente o que a API de amostras responde
  const c = caminhosGovernanca(padrao);
  assert.equal(c.governanca, '/api/companhias/61532644000115/governanca');
  assert.ok(corpo(c.governanca, ''));
  assert.ok(corpo(c.controle, ''));
  assert.equal(caminhosGovernanca({ ...padrao, meses: 6 }).governanca, '/api/companhias/61532644000115/governanca?meses=6');
});

test('as amostras têm o formato que a página lê', () => {
  assert.ok(validarGovernanca(governanca));
  assert.ok(validarGovernanca(dexco));
  assert.ok(validarControle(controle));
  assert.equal(validarGovernanca({}), false);
  assert.equal(validarControle(null), false);
});

test('controle: pessoas físicas só somadas, sem nome nem CPF; pessoa jurídica pelo nome; composição com nível', () => {
  const linhas = linhasDoControle(controle.acionistas);
  const pf = linhas.filter(l => l.pf);
  assert.ok(pf.length >= 1);
  for (const l of pf) {
    assert.equal(l.nome, 'Pessoas físicas (somadas)');
    assert.equal(l.cnpj, null);
    assert.ok(Number.isInteger(l.pessoas));
  }
  const topo = pf.find(l => l.nivel === 1);
  assert.equal(topo.pessoas, 29);
  assert.equal(topo.ordinarias.valor, 62.669);
  assert.equal(topo.preferenciais.valor, 17.74);
  const esa = linhas.find(l => l.nome === 'Companhia ESA' && l.nivel === 1);
  assert.equal(esa.cnpj, '52117397000108');
  assert.ok(linhas.some(l => l.nivel === 2 && l.de === 'Companhia ESA'));
  for (const l of linhas) assert.ok(l.cnpj === null || /^\d{14}$/.test(l.cnpj));
  assert.doesNotMatch(JSON.stringify(linhas), CPF);
  // um CPF que viesse no campo de CNPJ de um acionista não passa adiante
  const [falso] = linhasDoControle([{ tipo: 'pj', nome: 'X', cnpj: '123.456.789-09', composicao: [] }]);
  assert.equal(falso.cnpj, null);
  // a composição de uma pessoa física não é lida
  const sob = linhasDoControle([{ tipo: 'pessoas-fisicas', nome: 'Fulano', pessoas: 1,
    composicao: [{ tipo: 'pj', nome: 'Empresa do Fulano', cnpj: '11111111000111', composicao: [] }] }]);
  assert.equal(sob.length, 1);
  assert.equal(sob[0].nome, 'Pessoas físicas (somadas)');
});

test('remuneração por órgão: um exercício por coluna, a previsão marcada e a conferência da soma', () => {
  const r = remuneracaoPorOrgao(governanca.remuneracao);
  assert.deepEqual(r.exercicios.map(e => e.ano), ['2023', '2024', '2025', '2026']);
  assert.deepEqual(r.exercicios.map(e => e.previsao), [false, false, false, true]);
  assert.deepEqual(r.orgaos.map(o => o.orgao), ['Conselho de Administração', 'Diretoria Estatutária', 'Conselho Fiscal']);
  const conselho2023 = r.orgaos[0].celulas[0];
  assert.equal(conselho2023.total.valor, 10794366);
  assert.equal(conselho2023.membros.valor, 8.67);
  assert.equal(r.exercicios[0].totalDeclarado.valor, 46355136);
  assert.equal(r.exercicios[0].conferencia, 'CONFERE');
  for (const e of r.exercicios) {
    const somaDasCelulas = r.orgaos.map(o => o.celulas[r.exercicios.indexOf(e)]?.total?.valor ?? 0).reduce((a, b) => a + b, 0);
    assert.equal(Math.round(somaDasCelulas), Math.round(e.somaOrgaos.valor));
  }
});

test('VLMO: ITSA3 e ITSA4 separadas, por cargo, sem nome de pessoa; saldo inicial + entradas − saídas = final', () => {
  const [mes] = governanca.vlmo.meses;
  assert.equal(mesCurto(mes.mes), 'out/2026');
  const linhas = vlmoPorCargo(mes);
  assert.equal(linhas.length, mes.grupos.length);
  const itsa = linhas.filter(l => l.empresa === 'ITAÚSA S.A.' && l.cargo === 'Controlador ou Vinculado');
  assert.deepEqual(itsa.map(l => l.codigo), ['ITSA3', 'ITSA4']);
  const pn = itsa[1];
  assert.equal(pn.saldoInicial.valor, 1309436732);
  assert.equal(pn.entradas, 69100);
  assert.equal(pn.saidas, 123800);
  assert.equal(pn.saldoFinal.valor, 1309382032);
  assert.equal(pn.confere, true);
  for (const l of linhas) assert.notEqual(l.confere, false);
  // sem movimento, entradas e saídas são 0 por soma vazia (não há parcela ausente)
  assert.equal(itsa[0].entradas, 0);
  // parcela ausente deixa a soma ausente
  const [x] = vlmoPorCargo({ grupos: [{ ...mes.grupos[1], movimentos: [{ operacao: 'CREDITO', quantidade: { valor: null } }] }] });
  assert.equal(x.entradas, null);
  assert.equal(x.confere, null);
  const cargos = new Set(linhas.map(l => l.cargo));
  for (const c of cargos) assert.match(c, /ou Vinculado$/);
});

test('CGVN: práticas não adotadas ou em parte, com a explicação em parágrafos e o documento', () => {
  const p = praticasComExplicacao(governanca.cgvn.praticas);
  assert.deepEqual(p.map(x => x.item), ['1.1.1', '1.2.1', '1.5.1', '2.2.1', '3.3.1', '3.3.2', '3.4.1', '3.4.2']);
  const resumo = governanca.cgvn.resumo;
  assert.equal(p.length, resumo.PARCIAL + resumo.NAO_ADOTADA);
  const textoPrimeira = paragrafos(p[0].explicacao);
  assert.ok(textoPrimeira.length >= 3);
  assert.match(textoPrimeira[0], /^Somos uma holding constituída ao final de 1974/);
  for (const par of textoPrimeira) assert.doesNotMatch(par, /#/);
  assert.deepEqual(paragrafos('a.##b. # #c'), ['a.', 'b.', 'c']);
  assert.deepEqual(paragrafos(null), []);
  assert.deepEqual(paragrafos('deve estabelecer que: \\n\\n (i) um \\n(ii) dois'), ['deve estabelecer que:', '(i) um', '(ii) dois']);
  for (const x of p) for (const par of paragrafos(x.praticaRecomendada)) assert.doesNotMatch(par, /\\n/);
  assert.equal(ADOCAO.PARCIAL, 'Adotada em parte');
  assert.equal(governanca.cgvn.documento.idDocumento, '159892');
});

test('texto dos números: reais, percentual e quantidade; ausente é null', () => {
  assert.equal(texto({ valor: 4799169.26, unidade: 'BRL' }), 'R$ 4.799.169,26');
  assert.equal(texto({ valor: -10, unidade: 'BRL' }), '−R$ 10');
  assert.equal(texto({ valor: 62.669, unidade: '%' }), '62,669%');
  assert.equal(texto({ valor: 2453270164, unidade: 'unidades' }), '2.453.270.164');
  assert.equal(texto({ valor: null, unidade: 'ações', estado: 'nao-localizado' }), null);
  assert.equal(texto(null), null);
  assert.equal(texto(0, 'ações'), '0');
});

test('nenhum CPF nas respostas que a página lê', () => {
  for (const d of [governanca, dexco, controle]) assert.doesNotMatch(JSON.stringify(d), CPF);
});

test('controle na tabela: tesouraria e outros zerados das composições saem, e a repetição de quantidade vira nota', async () => {
  const { controleParaTabela, quantidadeRepetidaNaComposicao } = await import('./app/itausa/governanca/modelo.mjs');
  const todas = linhasDoControle(controle.acionistas);
  const { linhas, omitidas } = controleParaTabela(todas);
  assert.equal(linhas.length + omitidas, todas.length);
  assert.ok(omitidas > 0);
  assert.ok(linhas.every(l => l.nivel === 1 || !['tesouraria', 'outros'].includes(l.tipo)));
  // no primeiro nível ficam, mesmo zeradas
  assert.ok(linhas.some(l => l.nivel === 1 && l.tipo === 'outros'));
  assert.deepEqual(quantidadeRepetidaNaComposicao(controle.acionistas), { acionista: 'Companhia ESA', quantidade: 2415000221 });
  assert.equal(quantidadeRepetidaNaComposicao([]), null);
  assert.equal(texto({ valor: 2839788.6, unidade: 'BRL' }), 'R$ 2.839.788,60');
  assert.equal(texto({ valor: 3643921, unidade: 'BRL' }), 'R$ 3.643.921');
});
