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

const amostra = nome => JSON.parse(readFileSync(new URL('./scripts/amostras/' + nome + '.json', import.meta.url), 'utf8'));
const nomes = readdirSync(new URL('./scripts/amostras/', import.meta.url)).filter(n => n.endsWith('.json'))
  .map(n => n.slice(0, -5));
const RURA = '/api/fundos/rura11/';

let servidor;
before(async () => {
  servidor = createServer((req, res) => {
    const url = new URL(req.url, 'http://x');
    const texto = corpo(url.pathname, url.search);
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

// Amostras da Itaúsa: cada uma vale para uma combinação de parâmetros, e algumas guardam várias respostas (I1: as três
// rotas societárias; I3: o arquivo indexado pelo caminho com a consulta). Devolve [caminho, consulta] de cada resposta.
const CNPJ_ITAUSA = /^itausa-(i1-fre|i2-demonstracoes|i3-motor|i5-governanca)-(\d{14})$/;
function rotasItausa(n) {
  const [, fase, cnpj] = CNPJ_ITAUSA.exec(n);
  const base = '/api/companhias/' + cnpj;
  if (fase === 'i1-fre') return Object.keys(amostra(n)).map(k => [base + '/' + k, '']);
  if (fase === 'i5-governanca') return [[base + '/governanca', '']];
  if (fase === 'i3-motor') return Object.keys(amostra(n)).map(k => [k.split('?')[0], '?' + k.split('?')[1]]);
  const a = amostra(n);
  return [[base + '/demonstracoes', `?demonstracao=${a.demonstracao}&escopo=${a.escopo}&periodo=${a.periodo}`]];
}

test('cada rota servida aponta para uma amostra que existe, e toda amostra é servida', () => {
  const servidos = new Set();
  for (const n of nomes.filter(n => CNPJ_ITAUSA.test(n))) {
    for (const [caminho, busca] of rotasItausa(n)) {
      assert.equal(responder(caminho, busca)?.split('#')[0], n, caminho + busca);
      assert.ok(corpo(caminho, busca), caminho + busca);
    }
    servidos.add(n);
  }
  for (const n of nomes.filter(n => !CNPJ_ITAUSA.test(n))) {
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

// Fora da combinação gravada a amostra não responde (a API daria outra resposta), e o padrão de cada rota é o da API.
test('amostras da Itaúsa: padrões da API e 404 fora da combinação gravada', () => {
  const itausa = '61532644000115';
  assert.equal(responder(`/api/companhias/${itausa}/cadeia`, '?profundidade=5'), null);
  assert.equal(responder(`/api/companhias/${itausa}/demonstracoes`, '?demonstracao=DRE&escopo=ind').split('#')[0],
    'itausa-i2-demonstracoes-' + itausa, 'sem período, o mais recente');
  assert.equal(responder(`/api/companhias/${itausa}/demonstracoes`, '?demonstracao=BPA&escopo=ind'), null);
  assert.equal(responder(`/api/companhias/${itausa}/demonstracoes`,
    '?demonstracao=DRE&escopo=ind&corte=2026-01-01'), null);
  const soma = JSON.parse(corpo(`/api/holdings/${itausa}/soma-das-partes`));
  assert.equal(soma.data, '2026-10-30', 'sem data, a mais recente');
  assert.equal(corpo(`/api/holdings/${itausa}/soma-das-partes`, '?data=2026-10-30&dataValorDeMercado=2026-09-30'),
    null);
  assert.equal(JSON.parse(corpo(`/api/holdings/${itausa}/conciliacoes`)).periodo, '2026-09-30');
  assert.equal(responder(`/api/companhias/${itausa}/governanca`, '?meses=12'), null);
  for (const rota of ['participacoes', 'cadeia', 'controle'])
    assert.ok(JSON.parse(corpo(`/api/companhias/${itausa}/${rota}`)).companhia, rota);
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
