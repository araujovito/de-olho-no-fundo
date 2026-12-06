import test from 'node:test';
import assert from 'node:assert/strict';
import { classificar, esperaPdf, fontes, urlPermitida } from './scripts/verificar-fontes.mjs';

test('auditoria não segue hosts arbitrários nem trata erro de acesso como link quebrado', () => {
  assert.equal(urlPermitida('https://www.rad.cvm.gov.br/ENET/').hostname, 'www.rad.cvm.gov.br');
  for (const url of ['http://ecoagro.agr.br', 'https://127.0.0.1', 'https://ecoagro.agr.br@127.0.0.1',
    'https://ecoagro.agr.br.exemplo.com', 'javascript:alert(1)']) assert.equal(urlPermitida(url), null);
  assert.ok(fontes.every(x => urlPermitida(x)));
  assert.equal(classificar(403, 'text/html', true), 'não verificado');
  assert.equal(classificar(404, 'text/html', true), 'não encontrado (requer revisão)');
  assert.equal(classificar(200, 'text/html', true), 'respondeu sem confirmar PDF');
  assert.equal(classificar(206, 'application/pdf', true), 'respondeu');
});

test('visualizador HTML e documentos estruturados não exigem PDF; link direto exige', () => {
  const base = 'https://fnet.bmfbovespa.com.br/fnet/publico/';
  const viewer = new URL(base + 'exibirDocumento?id=1385016#page=11');
  const estruturado = new URL(base + 'exibirDocumento?id=1379676');
  const pdf = new URL(base + 'downloadDocumento?id=1385016#page=11');
  assert.equal(classificar(200, 'text/html', esperaPdf(viewer)), 'respondeu');
  assert.equal(classificar(200, 'text/html', esperaPdf(estruturado)), 'respondeu');
  assert.equal(classificar(200, 'text/html', esperaPdf(pdf)), 'respondeu sem confirmar PDF');
  assert.equal(classificar(200, 'application/pdf', esperaPdf(pdf)), 'respondeu');
});
