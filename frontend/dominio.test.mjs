// Proteção do domínio: o canonical, o og:url e a imagem de compartilhamento da home e de /sobre seguem FUNDO_SITE_URL
// (que o Terraform preenche com https://<dominio> ou com o *.cloudfront.net), nunca em http e nunca com barra dupla.
// Também exercita a CloudFront Function que redireciona o *.cloudfront.net para o domínio (infra/endereco-canonico.js).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { baseDoSite, enderecoAbsoluto, metadados } from './app/metadados.mjs';

const CLOUDFRONT = { FUNDO_SITE_URL: 'https://dtzljvdhpfcyx.cloudfront.net' };
const DOMINIO = { FUNDO_SITE_URL: 'https://exemplo-carteira-aberta.com.br' };

// O caminho que cada página passa a metadados(), lido do próprio arquivo (as páginas são JSX e não carregam no node).
function caminhoDaPagina(arquivo) {
  const fonte = readFileSync(new URL(arquivo, import.meta.url), 'utf8');
  const m = fonte.match(/export const metadata = metadados\(\{[\s\S]*?caminho: '([^']*)'/);
  assert.ok(m, arquivo + ' declara metadata com metadados({ caminho })');
  return m[1];
}

const PAGINAS = { home: caminhoDaPagina('./app/page.jsx'), sobre: caminhoDaPagina('./app/sobre/page.jsx') };

// Como o Next resolve os campos relativos a partir do metadataBase (layout.jsx usa baseDoSite()).
function resolvidos(caminho, env) {
  const m = metadados({ titulo: 'T', descricao: 'D', caminho, imagem: 'sobre' });
  const base = baseDoSite(env);
  return [m.alternates.canonical, m.openGraph.url, m.openGraph.images[0].url, m.twitter.images[0].url]
    .map(u => new URL(u, base).href);
}

test('home e /sobre declaram os caminhos / e /sobre', () => {
  assert.deepEqual(PAGINAS, { home: '/', sobre: '/sobre' });
});

test('sem domínio próprio: canonical e Open Graph seguem no endereço atual do CloudFront', () => {
  assert.deepEqual(resolvidos(PAGINAS.home, CLOUDFRONT).slice(0, 2),
    ['https://dtzljvdhpfcyx.cloudfront.net/', 'https://dtzljvdhpfcyx.cloudfront.net/']);
  assert.equal(enderecoAbsoluto(PAGINAS.sobre, CLOUDFRONT), 'https://dtzljvdhpfcyx.cloudfront.net/sobre');
});

test('com domínio: canonical, og:url e imagens da home e de /sobre usam https://domínio', () => {
  for (const [nome, caminho] of Object.entries(PAGINAS)) {
    for (const url of resolvidos(caminho, DOMINIO)) {
      assert.ok(url.startsWith('https://exemplo-carteira-aberta.com.br/'), nome + ': ' + url);
    }
  }
  assert.deepEqual(resolvidos('/sobre', DOMINIO), [
    'https://exemplo-carteira-aberta.com.br/sobre', 'https://exemplo-carteira-aberta.com.br/sobre',
    'https://exemplo-carteira-aberta.com.br/og/sobre.png', 'https://exemplo-carteira-aberta.com.br/og/sobre.png']);
});

test('nunca http no endereço público, mesmo se FUNDO_SITE_URL vier com http', () => {
  for (const valor of ['http://exemplo-carteira-aberta.com.br', 'HTTP://exemplo-carteira-aberta.com.br/', 'http://dtzljvdhpfcyx.cloudfront.net']) {
    assert.equal(baseDoSite({ FUNDO_SITE_URL: valor }).protocol, 'https:', valor);
  }
  // O servidor local continua em http (não tem certificado).
  assert.equal(baseDoSite({}).href, 'http://127.0.0.1:3000/');
  assert.equal(baseDoSite({ FUNDO_SITE_URL: 'http://localhost:3000' }).href, 'http://localhost:3000/');
});

test('nunca barra dupla: barra no fim, caminho no endereço ou caminho com duas barras', () => {
  const variacoes = ['https://exemplo-carteira-aberta.com.br/', 'https://exemplo-carteira-aberta.com.br//',
    'https://exemplo-carteira-aberta.com.br/algum/caminho/', '  https://exemplo-carteira-aberta.com.br  '];
  for (const valor of variacoes) {
    for (const caminho of ['/', '/sobre', '//sobre', 'sobre']) {
      const env = { FUNDO_SITE_URL: valor };
      for (const url of [enderecoAbsoluto(caminho, env), ...resolvidos(caminho, env)]) {
        assert.ok(url.startsWith('https://exemplo-carteira-aberta.com.br/'), valor + ' + ' + caminho + ' → ' + url);
        assert.doesNotMatch(url.slice('https://'.length), /\/\//, valor + ' + ' + caminho + ' → ' + url);
      }
    }
  }
});

test('Terraform: com domínio, o endereço do site é https://<dominio>', () => {
  const tf = readFileSync(new URL('../infra/main.tf', import.meta.url), 'utf8');
  assert.match(tf, /var\.dominio != "" \? "https:\/\/\$\{var\.dominio\}"/);
});

// ---------- CloudFront Function ----------

function funcao(dominio) {
  const fonte = readFileSync(new URL('../infra/endereco-canonico.js', import.meta.url), 'utf8')
    .replaceAll('__DOMINIO__', dominio); // o mesmo replace do infra/dominio.tf
  return new Function(fonte + '\nreturn handler;')();
}

const pedido = (host, uri, querystring = {}) => ({ request: { method: 'GET', uri, querystring, headers: { host: { value: host } } } });

test('redirecionamento: o domínio canônico passa direto', () => {
  const h = funcao('exemplo-carteira-aberta.com.br');
  const p = pedido('exemplo-carteira-aberta.com.br', '/sobre');
  assert.equal(h(p), p.request);
  const maiusculas = pedido('Exemplo-Carteira-Aberta.com.br', '/');
  assert.equal(h(maiusculas), maiusculas.request);
});

test('redirecionamento: *.cloudfront.net recebe 301 para https://domínio com caminho e query string', () => {
  const h = funcao('exemplo-carteira-aberta.com.br');
  const r = h(pedido('dtzljvdhpfcyx.cloudfront.net', '/sobre'));
  assert.equal(r.statusCode, 301);
  assert.equal(r.headers.location.value, 'https://exemplo-carteira-aberta.com.br/sobre');
  assert.equal(h(pedido('dtzljvdhpfcyx.cloudfront.net', '/')).headers.location.value, 'https://exemplo-carteira-aberta.com.br/');
  const comQs = h(pedido('dtzljvdhpfcyx.cloudfront.net', '/', {
    competencia: { value: '2026-09' },
    busca: { value: 'a%20b&c' },
    x: { value: 'um', multiValue: [{ value: 'um' }, { value: 'dois' }] },
  }));
  assert.equal(comQs.headers.location.value, 'https://exemplo-carteira-aberta.com.br/?competencia=2026-09&busca=a%20b%26c&x=um&x=dois');
});

test('redirecionamento: nunca http e nunca barra dupla, nem com "//outro-site" no caminho', () => {
  const h = funcao('exemplo-carteira-aberta.com.br');
  for (const uri of ['//outro-site.com/x', '///sobre', '/sobre']) {
    const destino = h(pedido('dtzljvdhpfcyx.cloudfront.net', uri)).headers.location.value;
    assert.ok(destino.startsWith('https://exemplo-carteira-aberta.com.br/'), destino);
    assert.doesNotMatch(destino.slice('https://'.length), /\/\//, destino);
  }
});
