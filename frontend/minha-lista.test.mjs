import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import {
  CHAVE, FUNDOS_COBERTOS, MAXIMO_ITENS, alternarItem, apagarLista, carregarLista, chaveDoItem, cnpjValido, estaNaLista,
  guardarLista, importarLista, lerLista, montarPaineis, normalizarItem, serializarLista,
} from './app/minha-lista.mjs';
import { paineisDeCompanhias, rotuloDaCompanhia } from './app/companhias.mjs';

// Itens dos testes: os fundos que o site já cobre, sem dizer que alguém os tem, e uma companhia fictícia com CNPJ
// alfanumérico inventado ("FICT..."), com dígitos verificadores calculados. Nenhuma carteira real entra aqui.
const [RURA, KNCA, XPAG] = FUNDOS_COBERTOS.map(({ tipo, cnpj, rotulo }) => ({ tipo, cnpj, rotulo }));
const FICTICIA = { tipo: 'companhia', cnpj: 'FICT1C1A000155', rotulo: 'Companhia Fictícia S.A.' };

function armazenamentoSimulado() {
  const dados = new Map();
  return { dados, getItem: k => dados.has(k) ? dados.get(k) : null, setItem: (k, v) => dados.set(k, String(v)),
    removeItem: k => dados.delete(k) };
}
const amostra = nome => JSON.parse(readFileSync(new URL('./scripts/amostras/' + nome + '.json', import.meta.url), 'utf8'));

test('CNPJ: dígitos verificadores, numérico e alfanumérico; o resto é recusado', () => {
  for (const f of FUNDOS_COBERTOS) assert.ok(cnpjValido(f.cnpj), f.rotulo);
  assert.ok(cnpjValido('12ABC34501DE35'), 'exemplo alfanumérico da Receita Federal');
  assert.ok(cnpjValido(FICTICIA.cnpj));
  for (const ruim of ['42479593000161', '4247959300016', '00000000000000', '12abc34501de35', '12ABC34501DE3X', '', null, 42479593000160])
    assert.equal(cnpjValido(ruim), false, String(ruim));
});

test('item: tipo fundo ou companhia, CNPJ válido (com ou sem pontuação), rótulo curto e sem marcação', () => {
  assert.deepEqual(normalizarItem({ ...RURA, cnpj: '42.479.593/0001-60', extra: 'x' }), RURA, 'campo a mais não é guardado');
  assert.deepEqual(normalizarItem({ ...FICTICIA, cnpj: 'fict.1c1/a0001-55', rotulo: '  Companhia Fictícia S.A. ' }), FICTICIA);
  for (const ruim of [null, [], 'RURA11', { ...RURA, tipo: 'acao' }, { ...RURA, cnpj: '42479593000161' }, { ...RURA, rotulo: '' },
    { ...RURA, rotulo: 'x'.repeat(81) }, { ...RURA, rotulo: '<img src=x onerror=alert(1)>' }, { ...RURA, rotulo: 'a\u0000b' },
    { tipo: 'fundo', cnpj: RURA.cnpj }])
    assert.equal(normalizarItem(ruim), null, JSON.stringify(ruim));
});

test('marcar e desmarcar guardam só tipo, CNPJ e rótulo, numa chave só; lista vazia remove a chave', () => {
  const a = armazenamentoSimulado();
  assert.deepEqual(carregarLista(a), []);
  let r = alternarItem(a, RURA);
  assert.deepEqual([r.marcado, r.guardado], [true, true]);
  alternarItem(a, FICTICIA);
  assert.deepEqual([...a.dados.keys()], [CHAVE]);
  assert.deepEqual(JSON.parse(a.dados.get(CHAVE)), { versao: 1, itens: [RURA, FICTICIA] });
  r = alternarItem(a, RURA);
  assert.equal(r.marcado, false);
  assert.deepEqual(carregarLista(a), [FICTICIA]);
  alternarItem(a, FICTICIA);
  assert.equal(a.dados.size, 0, 'lista vazia não deixa resto');
});

test('dois botões na mesma página não apagam o que o outro marcou (relê antes de gravar)', () => {
  const a = armazenamentoSimulado();
  alternarItem(a, KNCA);
  alternarItem(a, XPAG);
  assert.deepEqual(carregarLista(a).map(i => i.rotulo), ['KNCA11', 'XPAG11']);
  assert.ok(estaNaLista(carregarLista(a), KNCA));
});

test('apagar tudo limpa o armazenamento', () => {
  const a = armazenamentoSimulado();
  a.setItem('outra-chave-do-site', '1');
  guardarLista(a, [RURA, KNCA, FICTICIA]);
  assert.ok(apagarLista(a));
  assert.equal(a.getItem(CHAVE), null);
  assert.deepEqual(carregarLista(a), []);
  assert.equal(a.getItem('outra-chave-do-site'), '1', 'só a chave da lista é removida');
});

test('localStorage corrompido, adulterado ou indisponível: descartado com segurança, sem quebrar a tela', () => {
  const a = armazenamentoSimulado();
  for (const lixo of ['{', 'null', '[]', '"texto"', '42', JSON.stringify({ versao: 2, itens: [RURA] }),
    JSON.stringify({ versao: 1, itens: 'RURA11' }), JSON.stringify({ versao: 1 }), 'x'.repeat(70 * 1024)]) {
    a.setItem(CHAVE, lixo);
    assert.deepEqual(carregarLista(a), [], lixo.slice(0, 40));
  }
  // item inválido no meio é descartado; os válidos ficam; repetido fica uma vez
  a.setItem(CHAVE, JSON.stringify({ versao: 1, itens: [RURA, { tipo: 'fundo', cnpj: '123', rotulo: 'X' }, { __proto__: null, tipo: 'fundo' },
    { ...RURA, rotulo: '<script>' }, RURA, null, 7, KNCA] }));
  assert.deepEqual(carregarLista(a), [RURA, KNCA]);
  assert.equal(lerLista(a.getItem(CHAVE)).descartados, 6);
  // marcar sobre conteúdo corrompido grava uma lista limpa
  a.setItem(CHAVE, '{corrompido');
  alternarItem(a, XPAG);
  assert.deepEqual(JSON.parse(a.getItem(CHAVE)), { versao: 1, itens: [XPAG] });
  // navegador que recusa o acesso
  const recusa = { getItem() { throw new Error('bloqueado'); }, setItem() { throw new Error('cheio'); }, removeItem() { throw new Error('x'); } };
  assert.deepEqual(carregarLista(recusa), []);
  assert.equal(guardarLista(recusa, [RURA]), false);
  assert.equal(alternarItem(recusa, RURA).guardado, false);
  assert.equal(apagarLista(recusa), false);
  assert.deepEqual(carregarLista(null), []);
  // teto de itens
  const muitos = { versao: 1, itens: Array.from({ length: MAXIMO_ITENS + 5 }, () => RURA) };
  assert.equal(lerLista(JSON.stringify(muitos)).itens.length, 1);
});

test('exportar e importar: o arquivo é o mesmo formato, a importação junta sem duplicar e descarta o inválido', () => {
  const texto = serializarLista([RURA, FICTICIA]);
  assert.deepEqual(lerLista(texto).itens, [RURA, FICTICIA]);
  const r = importarLista(JSON.stringify({ versao: 1, itens: [FICTICIA, KNCA, { tipo: 'fundo', cnpj: '1', rotulo: 'X' }] }), [RURA, FICTICIA]);
  assert.deepEqual(r.itens.map(chaveDoItem), [RURA, FICTICIA, KNCA].map(chaveDoItem));
  assert.equal(r.aceitos, 1);
  assert.equal(r.descartados, 1);
  assert.deepEqual(importarLista('não é json', [RURA]), { itens: [RURA], aceitos: 0, descartados: 0 });
});

// Regra 9: a lista nunca vai para requisição, URL, cookie, log ou análise de uso. O navegador é simulado com tudo
// que poderia levar a lista para fora interceptado; marcar, listar, apagar, exportar e importar não podem tocar em nada.
test('privacidade: marcar, listar e apagar não geram requisição, não mudam a URL, não gravam cookie nem log', async () => {
  const saidas = [];
  const espiao = nome => (...args) => { saidas.push([nome, args]); };
  const originais = { fetch: globalThis.fetch, XMLHttpRequest: globalThis.XMLHttpRequest, navigator: globalThis.navigator,
    location: globalThis.location, history: globalThis.history, document: globalThis.document, console: globalThis.console };
  const endereco = 'https://site.exemplo/minha-lista';
  const location = { href: endereco, search: '', hash: '', assign: espiao('location.assign'), replace: espiao('location.replace') };
  const document = {};
  Object.defineProperty(document, 'cookie', { get: () => '', set: v => saidas.push(['cookie', [v]]) });
  const restaurar = [];
  const trocar = (nome, valor) => {
    const d = Object.getOwnPropertyDescriptor(globalThis, nome);
    Object.defineProperty(globalThis, nome, { value: valor, configurable: true, writable: true });
    restaurar.push(() => d ? Object.defineProperty(globalThis, nome, d) : delete globalThis[nome]);
  };
  trocar('fetch', async (...args) => { saidas.push(['fetch', args]); return new Response('{}'); });
  trocar('XMLHttpRequest', function () { saidas.push(['XMLHttpRequest', []]); });
  trocar('navigator', { sendBeacon: espiao('sendBeacon') });
  trocar('location', location);
  trocar('history', { pushState: espiao('pushState'), replaceState: espiao('replaceState') });
  trocar('document', document);
  trocar('console', Object.fromEntries(['log', 'info', 'warn', 'error', 'debug'].map(n => [n, espiao('console.' + n)])));
  try {
    const a = armazenamentoSimulado();
    for (const item of [RURA, KNCA, XPAG, FICTICIA]) alternarItem(a, item);
    const lista = carregarLista(a);
    assert.equal(lista.length, 4);
    montarPaineis({ informes: [], comparador: amostra('comparador') });
    paineisDeCompanhias(amostra('companhias'));
    const exportado = serializarLista(lista);
    importarLista(exportado, []);
    alternarItem(a, KNCA);
    apagarLista(a);
    assert.deepEqual(carregarLista(a), []);
    assert.deepEqual(saidas, [], 'nada pode sair do navegador');
    assert.equal(globalThis.location.href, endereco, 'a URL não muda');
  } finally {
    restaurar.reverse().forEach(f => f());
    assert.equal(globalThis.fetch, originais.fetch);
  }
});

// Os componentes de cliente não são importáveis no Node (JSX); a garantia sobre eles é estática: nenhum caminho de
// saída no código da lista, nenhum campo com name, nenhum formulário. O caminho real no navegador é conferido no CI
// por scripts/privacidade-lista.mjs, com as requisições interceptadas.
test('privacidade: o código da lista não tem fetch, beacon, cookie, mudança de URL, log, formulário nem name', () => {
  for (const arquivo of ['app/minha-lista.mjs', 'app/minha-lista/lista.jsx', 'app/componentes/BotaoLista.jsx', 'app/companhias.mjs']) {
    const codigo = readFileSync(new URL('./' + arquivo, import.meta.url), 'utf8').replace(/^\s*\/\/.*$/gm, '');
    for (const proibido of [/\bfetch\s*\(/, /sendBeacon/, /XMLHttpRequest/, /WebSocket/, /EventSource/, /document\.cookie/,
      /\bhistory\./, /location\.(href|assign|replace|search|hash)\s*=?/, /\brouter\b/, /useRouter|useSearchParams/,
      /\bconsole\./, /<form\b/, /\bname=/, /\baction=/])
      assert.doesNotMatch(codigo, proibido, arquivo + ': ' + proibido);
  }
});

test('painéis: montados para todos os itens cobertos, sem depender da lista, cada dado com competência e documento', () => {
  const informes = [{ competencia: '2026-10-01', patrimonioLiquido: 1637532924.2, valorPatrimonialCota: 10.23,
    fonteUrl: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1379676' }];
  const p = montarPaineis({ informes, comparador: amostra('comparador') });
  assert.deepEqual(Object.keys(p), FUNDOS_COBERTOS.map(chaveDoItem));
  assert.deepEqual(p[chaveDoItem(RURA)].dados.map(d => [d.rotulo, d.valor, d.competencia]), [
    ['Patrimônio líquido', 1637532924.2, '2026-10'], ['Cota patrimonial', 10.23, '2026-10'],
    ['Patrimônio líquido na CDA', 1645.13, '2026-09'], ['% do PL rastreável até o devedor', 80.56, '2026-09']]);
  assert.deepEqual(p[chaveDoItem(KNCA)].dados.map(d => [d.rotulo, d.valor, d.competencia]), [
    ['Patrimônio líquido na CDA', 2164.73, '2026-09'], ['% do PL rastreável até o devedor', 85.98, '2026-09']]);
  assert.equal(p[chaveDoItem(KNCA)].pagina, '/comparador');
  for (const painel of Object.values(p)) for (const d of painel.dados) {
    assert.ok(d.documento && /^\d{4}-\d{2}$/.test(d.competencia), painel.rotulo + ' ' + d.rotulo);
    assert.ok(d.url === null || d.url.startsWith('https://'), 'só link oficial');
  }
  // sem API: painéis existem e ficam vazios, sem estimar nada
  const vazio = montarPaineis();
  assert.deepEqual(Object.values(vazio).map(x => x.dados), [[], [], []]);
  // link que não é de fonte oficial não vira href
  const torto = montarPaineis({ informes: [{ ...informes[0], fonteUrl: 'javascript:alert(1)' }] });
  assert.equal(torto[chaveDoItem(RURA)].dados[0].url, null);
});

// Companhia: o mesmo caminho dos fundos. O botão da página da companhia grava { tipo: 'companhia', cnpj, rotulo } com a
// denominação como rótulo; a página /minha-lista recebe o painel de TODAS as companhias do universo e mostra só o das
// marcadas. A companhia usada é a primeira da amostra com DFP, na ordem em que a API devolve (alfabética).
test('companhia: o item do botão é válido, entra e sai da lista, e o painel dela existe sem depender da lista', () => {
  const lista = amostra('companhias');
  const { companhia } = lista.companhias.find(i => i.ultimoExercicio);
  const item = { tipo: 'companhia', cnpj: companhia.cnpj, rotulo: rotuloDaCompanhia(companhia) };
  assert.deepEqual(normalizarItem(item), item);
  const antes = paineisDeCompanhias(lista);
  const a = armazenamentoSimulado();
  alternarItem(a, RURA);
  assert.equal(alternarItem(a, item).marcado, true);
  assert.deepEqual(JSON.parse(a.getItem(CHAVE)), { versao: 1, itens: [RURA, item] }, 'só tipo, CNPJ e rótulo');
  const paineis = { ...montarPaineis({ comparador: amostra('comparador') }), ...paineisDeCompanhias(lista) };
  assert.equal(Object.keys(paineis).length, FUNDOS_COBERTOS.length + lista.companhias.length, 'nenhuma chave se sobrepõe');
  assert.ok(carregarLista(a).every(i => paineis[chaveDoItem(i)]), 'cada item marcado tem painel');
  assert.equal(paineis[chaveDoItem(FICTICIA)], undefined, 'companhia fora do universo não ganha painel');
  // com a companhia na lista, os painéis são os mesmos de antes: a montagem não depende do que foi marcado
  assert.deepEqual(paineisDeCompanhias(lista), antes);
  apagarLista(a);
  assert.equal(alternarItem(a, item).marcado, true);
  assert.equal(alternarItem(a, item).marcado, false);
  assert.equal(a.getItem(CHAVE), null);
});
