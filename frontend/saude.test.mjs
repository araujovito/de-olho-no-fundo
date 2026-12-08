import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { saudeDaApi } from './app/saude.mjs';
import { GET } from './app/api/saude/route.js';

const lista = { demonstracoes: [], titulos: [] };

test('a API está saudável só com /api/credito respondendo a lista, mesmo vazia (sem depender da DF)', () => {
  assert.deepEqual(saudeDaApi({ modo: 'api', dados: lista }), { status: 200, corpo: { api: 'ok', titulos: 0 } });
  assert.deepEqual(saudeDaApi({ modo: 'ausente' }), { status: 503, corpo: { api: 'ausente' } });
  assert.deepEqual(saudeDaApi({ modo: 'erro' }), { status: 503, corpo: { api: 'erro' } });
  assert.deepEqual(saudeDaApi({ modo: 'sem-api' }), { status: 503, corpo: { api: 'sem-api' } });
  assert.deepEqual(saudeDaApi({ modo: 'api', dados: { titulos: 'x' } }), { status: 503, corpo: { api: 'fora-do-formato' } });
  assert.deepEqual(saudeDaApi(undefined), { status: 503, corpo: { api: 'erro' } });
});

/** Uma API falsa que responde /api/credito com o código e o corpo dados. */
async function comApi(codigo, corpo, f) {
  const servidor = createServer((req, res) => {
    res.writeHead(req.url === '/api/credito' ? codigo : 404, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify(corpo));
  });
  await new Promise(r => servidor.listen(0, '127.0.0.1', r));
  const antes = process.env.FUNDO_API_URL;
  process.env.FUNDO_API_URL = `http://127.0.0.1:${servidor.address().port}`;
  try {
    return await f();
  } finally {
    if (antes === undefined) delete process.env.FUNDO_API_URL; else process.env.FUNDO_API_URL = antes;
    await new Promise(r => servidor.close(r));
  }
}

test('GET /api/saude: 200 com a API no ar, 503 com ela quebrada ou fora, sempre sem cache', async () => {
  const ok = await comApi(200, lista, () => GET());
  assert.equal(ok.status, 200);
  assert.equal(ok.headers.get('cache-control'), 'no-store');
  assert.deepEqual(await ok.json(), { api: 'ok', titulos: 0 });
  const quebrada = await comApi(500, { erro: 'banco' }, () => GET());
  assert.equal(quebrada.status, 503);
  assert.deepEqual(await quebrada.json(), { api: 'erro' });
  const antes = process.env.FUNDO_API_URL;
  delete process.env.FUNDO_API_URL;
  try {
    const semApi = await GET();
    assert.equal(semApi.status, 503);
    assert.equal(semApi.headers.get('cache-control'), 'no-store');
  } finally {
    if (antes !== undefined) process.env.FUNDO_API_URL = antes;
  }
});
