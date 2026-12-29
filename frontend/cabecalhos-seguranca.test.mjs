import test from 'node:test';
import assert from 'node:assert/strict';
import config from './next.config.mjs';

test('proteções do navegador aplicam-se às páginas e rotas da API do frontend', async () => {
  assert.equal(config.poweredByHeader,false);
  const [regra] = await config.headers();
  assert.equal(regra.source,'/:path*');
  const headers = Object.fromEntries(regra.headers.map(({key,value})=>[key.toLowerCase(),value]));
  assert.equal(headers['x-content-type-options'],'nosniff');
  assert.equal(headers['x-frame-options'],'DENY');
  assert.match(headers['content-security-policy'],/frame-ancestors 'none'/);
  assert.match(headers['content-security-policy'],/object-src 'none'/);
  assert.match(headers['content-security-policy'],/base-uri 'self'/);
  assert.equal(headers['referrer-policy'],'strict-origin-when-cross-origin');
  assert.match(headers['permissions-policy'],/camera=\(\)/);
  // Não publicar HSTS em homologação HTTP; TLS e política HSTS são da borda.
  assert.equal(headers['strict-transport-security'],undefined);
});
