// As amostras da API (scripts/amostras/) passam pelo mesmo caminho que a página: a mesma carga (carga.mjs) e os mesmos
// validadores, consultando a API de amostras de verdade, por HTTP. Se uma amostra sair do formato que a página valida
// (foi o caso de exposicao-*.json sem linhas[].origem), a página mostra "Não foi possível consultar…" e o axe do CI
// deixa de ver os gráficos sem ninguém perceber; este teste falha antes.
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { readdirSync, readFileSync } from 'node:fs';
import { corpo, responder } from './scripts/api-amostras.mjs';
import { consultar } from './app/api.mjs';
import { carregarCarteira, carregarDevedores, carregarExposicao, carregarInformes } from './app/carga.mjs';
import { competenciaValida, exposicaoValida, linkPagina } from './app/devedores.mjs';
import { decomposicaoDoLookThrough, divergenciasDeValor } from './app/graficos/index.mjs';
import { devedoresLookThroughValidos, escolherCompetencia, resumoValido, somaConfere } from './app/lookthrough.mjs';
import { linhasDoPainel } from './app/risco.mjs';
import { fichaValida, historico, listaValida, montarFicha } from './app/ficha-credito.mjs';
import { dossieValido } from './app/dossie.mjs';
import { catalogoPapel, fichaPapel } from './app/fundos-papel.mjs';
import { qualidadeDasFontes, ROTA_QUALIDADE_FONTES } from './app/qualidade-fontes.mjs';

const amostra = nome => JSON.parse(readFileSync(new URL('./scripts/amostras/' + nome + '.json', import.meta.url), 'utf8'));
const nomes = readdirSync(new URL('./scripts/amostras/', import.meta.url)).filter(n => n.endsWith('.json'))
  .map(n => n.slice(0, -5));
const RURA = '/api/fundos/rura11/';

let servidor;
before(async () => {
  servidor = createServer((req, res) => {
    const texto = corpo(new URL(req.url, 'http://x').pathname);
    res.writeHead(texto ? 200 : 404, { 'content-type': 'application/json' });
    res.end(texto ?? '{}');
  });
  await new Promise(ok => servidor.listen(0, '127.0.0.1', ok));
  process.env.FUNDO_API_URL = 'http://127.0.0.1:' + servidor.address().port;
});
after(() => { delete process.env.FUNDO_API_URL; servidor.close(); });

test('toda exposição de amostra passa no validador da página, com a origem de cada linha', () => {
  const exposicoes = nomes.filter(n => n.startsWith('exposicao-'));
  assert.ok(exposicoes.length >= 4);
  for (const n of exposicoes) {
    const e = amostra(n);
    assert.ok(exposicaoValida(e), n);
    assert.ok(e.ligacao && competenciaValida(e.ligacao.competenciaCda), n + ': ligação à CDA');
    assert.ok(e.top5?.maiores === 5 && e.top10?.maiores === 10, n + ': concentração');
    for (const d of e.devedores) for (const l of d.linhas) assert.ok(linkPagina(l.origem), n + ': ' + d.chave);
  }
});

test('livro de divergências de amostra traz os dois lados com documento, página e nó', () => {
  for (const n of nomes.filter(n => n.startsWith('divergencias-'))) {
    const livro = amostra(n);
    assert.ok(competenciaValida(livro.competencia) && livro.divergencias.length > 0, n);
    for (const d of livro.divergencias) {
      for (const l of d.relatorio?.linhas ?? []) assert.ok(linkPagina(l.origem), n + ' #' + d.ordem);
      if (d.cda?.posicao) assert.ok(d.cda.posicao.url && d.cda.posicao.caminhoXml, n + ' #' + d.ordem);
    }
    assert.ok(divergenciasDeValor(livro).length > 0, n + ': o gráfico tem o que mostrar');
  }
});

test('look-through de amostra passa nos validadores da página e fecha o PL', () => {
  for (const n of nomes.filter(n => n.startsWith('lookthrough-devedores-'))) {
    assert.ok(devedoresLookThroughValidos(amostra(n)), n);
    assert.ok(decomposicaoDoLookThrough(amostra(n))?.somaIgualAoPl, n);
  }
  const { selecionada } = escolherCompetencia(amostra('lookthrough'), null);
  const resumo = amostra('lookthrough-' + selecionada);
  assert.ok(resumoValido(resumo) && somaConfere(resumo));
});

test('cada rota servida aponta para uma amostra que existe, e toda amostra é servida', () => {
  const servidos = new Set();
  for (const n of nomes) {
    const caminho = n === 'comparador' ? '/api/comparador/rastreabilidade'
      : n === 'companhias' ? '/api/companhias'
      : n.startsWith('companhia-') ? '/api/companhias/' + n.slice('companhia-'.length)
      : n === 'credito' ? '/api/credito'
      : n.startsWith('credito-') ? '/api/credito/' + n.slice('credito-'.length)
      : n === 'dossie-devedores' ? '/api/devedores'
      : n.startsWith('dossie-') ? '/api/devedores/' + n.slice('dossie-'.length)
      : RURA + n
      .replace(/^carteira-atual$/, 'carteiras/atual')
      .replace(/^(exposicao|divergencias)-/, '$1/')
      .replace(/^linha-do-tempo-(.+)$/, 'devedores/$1/linha-do-tempo')
      .replace(/^lookthrough-(devedores|emissores|nao-detalhado|ligacoes-de-recuperacao)-(.+)$/, 'lookthrough/$2/$1')
      .replace(/^lookthrough-(\d{4}-\d{2})$/, 'lookthrough/$1');
    assert.equal(responder(caminho), n, caminho);
    assert.ok(corpo(caminho), caminho);
    servidos.add(n);
  }
  assert.equal(servidos.size, nomes.length);
});

// O caminho da página, de ponta a ponta: nenhum bloco pode cair em 'erro' (a mensagem "Não foi possível consultar…").
test('home, /devedores e /divergencias carregam tudo da API de amostras', async () => {
  const d = await carregarDevedores(null);
  assert.equal(d.estado, 'api');
  for (const bloco of ['livro', 'lookthrough', 'ltDevedores']) assert.equal(d[bloco].modo, 'api', bloco);
  assert.ok(d.comparar?.antes && d.comparar?.depois, 'o que mudou: dois trimestres');
  assert.ok(d.spark.length >= 2, 'sparklines');
  // cada relatório aceito do seletor abre sem erro
  for (const m of d.meses) assert.equal((await carregarExposicao(m.competencia)).estado, 'api', m.competencia);
  const informes = await carregarInformes();
  assert.equal(informes.modo, 'api');
  assert.equal((await carregarCarteira()).modo, 'api');
  assert.equal((await consultar(RURA + 'serie-longa')).modo, 'api');
});

test('/lookthrough carrega a lista e todos os blocos da competência mais recente', async () => {
  const lista = await consultar(RURA + 'lookthrough');
  assert.equal(lista.modo, 'api');
  const { meses, selecionada } = escolherCompetencia(lista.dados, null);
  assert.ok(selecionada);
  const base = RURA + 'lookthrough/' + selecionada;
  for (const sufixo of ['', '/emissores?ordem=total&limite=20', '/nao-detalhado', '/ligacoes-de-recuperacao', '/devedores'])
    assert.equal((await consultar(base + sufixo)).modo, 'api', sufixo);
  for (const m of meses) {
    const r = await consultar(RURA + 'lookthrough/' + m + '/devedores');
    assert.ok(r.modo === 'api' && decomposicaoDoLookThrough(r.dados), m);
  }
});

// /risco usa o relatório aceito mais recente (out/2026, mês sem CDA): cada linha da tabela precisa da página da fonte,
// e o emissor do trimestre anterior não pode aparecer como o do mês.
test('/risco monta a tabela de exposição com a fonte de cada linha', async () => {
  const { estado, selecionada, exposicao } = await carregarExposicao();
  assert.equal(estado, 'api');
  assert.equal(selecionada, '2026-10');
  const linhas = linhasDoPainel(exposicao);
  assert.equal(linhas.length, exposicao.devedores.length);
  for (const l of linhas) assert.ok(l.fontes.length > 0 && l.fontes.every(f => f.url && f.pagina), l.chave);
  assert.equal(exposicao.ligacao.mesmoMes, false);
  assert.ok(linhas.every(l => l.ativosDoMes.length === 0), 'sem CDA no mês, nenhum emissor do mês');
});

test('/devedor/hohl e /comparador carregam da API de amostras', async () => {
  assert.equal((await consultar(RURA + 'devedores/hohl/linha-do-tempo')).modo, 'api');
  assert.equal((await consultar('/api/comparador/rastreabilidade')).modo, 'api');
});

// /devedor/{chave}: o dossiê de cada amostra passa no validador da página e está na lista de /api/devedores.
test('dossiês de amostra passam no validador e estão na lista', async () => {
  const lista = await consultar('/api/devedores');
  assert.equal(lista.modo, 'api');
  assert.equal(lista.dados.devedores.length, 57);
  const dossies = nomes.filter(n => n.startsWith('dossie-') && n !== 'dossie-devedores');
  assert.ok(dossies.length >= 3);
  for (const n of dossies) {
    const r = await consultar('/api/devedores/' + n.slice('dossie-'.length));
    assert.equal(r.modo, 'api', n);
    assert.ok(dossieValido(r.dados), n);
    assert.ok(lista.dados.devedores.some(d => d.chave === r.dados.chave), n);
  }
  assert.equal((await consultar('/api/devedores/naoexiste')).modo, 'ausente');
});

// /credito e /credito/{codigo}: a lista traz todo título da DF, e cada ficha de amostra passa no validador da página,
// com documento e página em cada linha do histórico que vem da DF.
test('/credito e as fichas de amostra carregam da API de amostras', async () => {
  const lista = await consultar('/api/credito');
  assert.equal(lista.modo, 'api');
  assert.ok(listaValida(lista.dados));
  assert.equal(lista.dados.titulos.length, 69);
  const fichas = nomes.filter(n => n.startsWith('credito-'));
  assert.ok(fichas.length >= 4);
  for (const n of fichas) {
    const r = await consultar('/api/credito/' + n.slice('credito-'.length));
    assert.equal(r.modo, 'api', n);
    assert.ok(fichaValida(r.dados), n);
    assert.ok(lista.dados.titulos.some(t => t.codigo === r.dados.codigo), n + ' está na lista');
    for (const l of historico(montarFicha(r.dados)).filter(l => l.origem === 'DF')) assert.match(l.fonte, /#page=\d+$/, n);
  }
  assert.equal((await consultar('/api/credito/CRA0000000X')).modo, 'ausente');
});

test('exposição: o par cujo título mudou entre trimestres vem com o estado e o motivo que a tabela mostra', () => {
  const mudaram = [];
  for (const mes of ['2025-12', '2026-03', '2026-06', '2026-09']) {
    const e = amostra('exposicao-' + mes);
    assert.ok(exposicaoValida(e), mes);
    for (const d of e.devedores) for (const a of d.ativosNaCda) {
      if (a.concordanciaHistorico === 'ATRIBUTOS_MUDARAM') mudaram.push({ mes, nome: d.nome, a });
      else assert.equal(a.motivoHistorico, null, mes + ' ' + d.nome);
    }
  }
  assert.equal(mudaram.length, 1);
  const [{ mes, nome, a }] = mudaram;
  assert.equal(mes, '2026-09');
  assert.equal(nome, 'Copagri');
  assert.equal(a.confianca, 'MEDIA');
  assert.match(a.motivoHistorico, /quantidade 20\.885 → 102\.119/);
});

test('a API de amostras dos FIIs serve o catálogo, fichas e lacunas sem inventar preenchimento', async () => {
  const c = catalogoPapel(await consultar('/api/fundos/papel'));
  assert.equal(c.modo, 'api');
  // os nove do cadastro conferido e um fundo novo, que só a API conhece: o catálogo não tem lista fixa
  assert.deepEqual(c.itens.map(f => f.ticker), ['FICT11', 'HCTR11', 'IRIM11', 'KNCR11', 'KNSC11', 'KNUQ11', 'MCCI11', 'MXRF11', 'PCIP11', 'RECR11']);
  for (const {ticker} of c.itens) {
    const f = fichaPapel(ticker, await consultar('/api/fundos/papel/' + ticker));
    assert.equal(f.modo, 'api');
    assert.ok(f.ficha.nome.startsWith('Amostra fictícia'));
    if (ticker === 'KNSC11') assert.equal(f.ficha.trimestral, null);
    else assert.equal(f.ficha.trimestral.valorTotal, f.ficha.ativos.reduce((s, a) => s + a.valor, 0));
  }
  assert.equal((await consultar('/api/fundos/papel/KNIP11')).modo, 'ausente');
});

// As suítes de leitura/axe/teclado precisam renderizar os indicadores, não apenas o aviso de falha.
test('amostra HTTP de qualidade renderiza recortes de fontes na página pública', async () => {
  const r = qualidadeDasFontes(await consultar(ROTA_QUALIDADE_FONTES));
  assert.equal(r.modo, 'api');
  assert.equal(r.dados.situacao, 'ATENCAO');
  assert.equal(r.dados.fundos.length, 9);
  assert.equal(r.dados.evidenciasLocais.modo, 'api');
});
