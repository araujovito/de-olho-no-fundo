import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { prontidaoDaApi } from './app/prontidao.mjs';
import { GET } from './app/api/prontidao/route.js';

const pronta = { estado: 'PRONTO', leituraDisponivel: true };
const indisponivel = { estado: 'INDISPONIVEL', leituraDisponivel: false };

test('readiness exige a afirmação explícita da API nova e não divulga outros campos', () => {
  assert.deepEqual(prontidaoDaApi({ modo: 'api', dados: { ...pronta, detalhe: 'segredo-ficticio' } }),
    { status: 200, corpo: pronta });
  for (const r of [undefined, { modo: 'erro' }, { modo: 'ausente' }, { modo: 'sem-api' },
    { modo: 'api', dados: { api: 'ok', titulos: 1 } },
    { modo: 'api', dados: { estado: 'PRONTO', leituraDisponivel: 'true' } },
    { modo: 'api', dados: { estado: 'PRONTO', leituraDisponivel: false } }]) {
    assert.deepEqual(prontidaoDaApi(r), { status: 503, corpo: indisponivel });
  }
});

async function comApi(codigo, corpo, f) {
  const servidor = createServer((req, res) => {
    res.writeHead(req.url === '/api/v1/operacao/prontidao' ? codigo : 404, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify(corpo));
  });
  await new Promise(r => servidor.listen(0, '127.0.0.1', r));
  const antes = process.env.FUNDO_API_URL;
  process.env.FUNDO_API_URL = `http://127.0.0.1:${servidor.address().port}`;
  try { return await f(); }
  finally {
    if (antes === undefined) delete process.env.FUNDO_API_URL; else process.env.FUNDO_API_URL = antes;
    await new Promise(r => servidor.close(r));
  }
}

test('GET /api/prontidao não usa saúde legada e responde sem cache em caso feliz e 503', async () => {
  const ok = await comApi(200, pronta, GET);
  assert.equal(ok.status, 200);
  assert.equal(ok.headers.get('cache-control'), 'no-store');
  assert.deepEqual(await ok.json(), pronta);
  for (const codigo of [404, 503]) {
    const falha = await comApi(codigo, { erro: 'detalhe interno fictício' }, GET);
    assert.equal(falha.status, 503);
    assert.equal(falha.headers.get('cache-control'), 'no-store');
    assert.deepEqual(await falha.json(), indisponivel);
  }
});
