import { test } from 'node:test';
import assert from 'node:assert/strict';
import { origemIndexavel, regrasRobots, mapaPublico } from './app/indexacao.mjs';
import { FUNDOS_PAPEL } from './app/fundos-papel.mjs';

const publico = { FUNDO_INDEXACAO_PUBLICA: 'true', FUNDO_SITE_URL: 'https://carteira.exemplo.com.br' };

test('homologação e configuração incompleta não anunciam rastreamento', () => {
  for (const env of [{}, { FUNDO_SITE_URL: publico.FUNDO_SITE_URL },
    { ...publico, FUNDO_INDEXACAO_PUBLICA: 'false' }, { FUNDO_INDEXACAO_PUBLICA: 'true' }]) {
    assert.equal(origemIndexavel(env), null);
    assert.deepEqual(regrasRobots(env), { rules: { userAgent: '*', disallow: '/' } });
    assert.deepEqual(mapaPublico(env), []);
  }
});

test('origem pública rejeita protocolos, IPs, nomes internos e caminhos', () => {
  for (const url of ['http://publico.com', 'https://localhost', 'https://host.internal', 'https://127.0.0.1',
    'https://[::1]', 'https://192.168.1.20', 'https://a.b.local', 'https://x.com:8443',
    'https://x.com/pasta', 'https://user:senha@x.com', 'https://x.com/?q=1', 'https://x.com/#a']) {
    assert.equal(origemIndexavel({ ...publico, FUNDO_SITE_URL: url }), null, url);
  }
  assert.equal(origemIndexavel(publico), publico.FUNDO_SITE_URL);
});

test('robots inclui sitemap e desestimula rastreamento de rotas de detalhe/pessoais', () => {
  const r = regrasRobots(publico);
  assert.equal(r.sitemap, publico.FUNDO_SITE_URL + '/sitemap.xml');
  assert.equal(r.rules.allow, '/');
  for (const path of ['/api/', '/minha-lista', '/devedor/', '/devedores', '/credito/']) {
    assert.ok(r.rules.disallow.includes(path));
  }
});

test('sitemap somente URLs públicas canônicas, sem filtros nem datas inventadas', () => {
  const mapa = mapaPublico(publico);
  const urls = mapa.map(v => v.url);
  assert.equal(urls.length, 6 + FUNDOS_PAPEL.length);
  assert.equal(new Set(urls).size, urls.length);
  assert.ok(urls.includes(publico.FUNDO_SITE_URL + '/atualizacao-fontes'));
  for (const { ticker } of FUNDOS_PAPEL) assert.ok(urls.includes(publico.FUNDO_SITE_URL + '/fundos-papel/' + ticker));
  for (const e of mapa) {
    assert.deepEqual(Object.keys(e), ['url']);
    assert.equal(new URL(e.url).origin, publico.FUNDO_SITE_URL);
    assert.equal(new URL(e.url).search, '');
    assert.ok(!/CVBI11|KNIP11|KNHY11|\/devedor|\/credito\/|\/minha-lista/.test(e.url));
  }
});
