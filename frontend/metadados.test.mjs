import { test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import { IMAGENS, baseDoSite, metadados } from './app/metadados.mjs';

test('metadados: título, descrição, Open Graph e Twitter com a imagem de 1200 × 630 da página', () => {
  const m = metadados({ titulo: 'Sobre o projeto', descricao: 'D', caminho: '/sobre', imagem: 'sobre' });
  assert.deepEqual(m.title, { absolute: 'Sobre o projeto | Carteira Aberta' });
  assert.equal(m.alternates.canonical, '/sobre');
  assert.equal(m.openGraph.title, 'Sobre o projeto | Carteira Aberta');
  assert.equal(m.openGraph.siteName, 'Carteira Aberta');
  assert.equal(m.twitter.title, 'Sobre o projeto | Carteira Aberta');
  assert.equal(m.openGraph.locale, 'pt_BR');
  assert.deepEqual(m.openGraph.images[0], { url: '/og/sobre.png', width: 1200, height: 630, alt: IMAGENS.sobre, type: 'image/png' });
  assert.equal(m.twitter.card, 'summary_large_image');
  assert.equal(metadados({ titulo: 'About', descricao: 'D', caminho: '/en/about', imagem: 'sobre', idioma: 'en' }).openGraph.locale, 'en_US');
});

test('cada imagem de compartilhamento citada existe em public/og e é PNG de 1200 × 630', () => {
  for (const nome of Object.keys(IMAGENS)) {
    const arquivo = new URL('./public/og/' + nome + '.png', import.meta.url);
    assert.ok(existsSync(arquivo), nome);
    const b = readFileSync(arquivo);
    assert.equal(b.subarray(1, 4).toString(), 'PNG');
    assert.deepEqual([b.readUInt32BE(16), b.readUInt32BE(20)], [1200, 630], nome);
  }
});

test('base do site: FUNDO_SITE_URL quando é http(s); senão, o servidor local', () => {
  assert.equal(baseDoSite({ FUNDO_SITE_URL: 'https://exemplo.cloudfront.net' }).href, 'https://exemplo.cloudfront.net/');
  assert.equal(baseDoSite({ FUNDO_SITE_URL: 'javascript:alert(1)' }).href, 'http://127.0.0.1:3000/');
  assert.equal(baseDoSite({}).href, 'http://127.0.0.1:3000/');
});
