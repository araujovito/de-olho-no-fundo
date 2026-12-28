// Aceite em build local, sem banco. A API de amostras é alterada só em memória.
// CHROME_PATH=/caminho/chrome node scripts/mapa-uf-navegador.mjs
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { spawn } from 'node:child_process';
import puppeteer from 'puppeteer-core';
import { corpo } from './api-amostras.mjs';

const porta = Number(process.env.PORTA_TESTE ?? 3001);
const rota = '/api/fundos/rura11/exposicao/2026-10';
let incompleta = false;
const api = createServer((req, res) => {
  const caminho = new URL(req.url, 'http://x').pathname;
  let texto = corpo(caminho);
  if (incompleta && caminho === rota && texto) {
    const dados = JSON.parse(texto);
    const mudar = (chave, campos) => {
      const d = dados.devedores.find(d => d.chave === chave);
      assert(d, chave);
      Object.assign(d, campos);
    };
    mudar('fiagroquatrogeracoes', { percentualPl: null }); // MG com 4 valores conhecidos e 1 ausente
    mudar('fiagroseteaguasnhagro', { percentualPl: null }); // MA só tem uma linha
    mudar('impactobioenergia', { percentualPl: 0 }); // zero explícito em AL
    mudar('fiagroconsentini', { percentualPl: null }); // grupo de múltiplas UFs
    mudar('santahelena', { regioes: [], percentualPl: null }); // sem UF e sem percentual
    texto = JSON.stringify(dados);
  }
  res.writeHead(texto ? 200 : 404, { 'content-type': 'application/json' });
  res.end(texto ?? '{}');
});
await new Promise(resolve => api.listen(0, '127.0.0.1', resolve));
const base = 'http://127.0.0.1:' + porta;
const next = spawn(process.execPath, ['node_modules/next/dist/bin/next', 'start', '--hostname', '127.0.0.1', '--port', String(porta)], {
  env: { ...process.env, FUNDO_API_URL: 'http://127.0.0.1:' + api.address().port }, stdio: 'inherit',
});
let browser;
try {
  let pronto = false;
  for (let i = 0; i < 50; i++) {
    try { pronto = (await fetch(base + '/api/saude')).ok; } catch {}
    if (pronto) break;
    await new Promise(r => setTimeout(r, 200));
  }
  assert(pronto, 'Next deve responder com a API sintética');
  browser = await puppeteer.launch({ executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium', args: ['--no-sandbox', '--disable-gpu'] });
  for (const width of [375, 1366]) for (const pagina of ['/', '/devedores']) {
    const sessao = await browser.createBrowserContext();
    const p = await sessao.newPage();
    await p.setViewport({ width, height: 900, isMobile: width === 375 });
    const abrir = async () => {
      const r = await p.goto(base + pagina + '?direcao=z&competencia=2026-10', { waitUntil: 'networkidle0' });
      assert(r?.ok(), pagina + ': ' + r?.status());
      await p.waitForSelector('.z-mapa');
    };
    const mapa = uf => p.$eval('.z-mapa [data-uf="' + uf + '"]', e => [e.dataset.estado, e.dataset.v]);
    const grupo = regiao => p.$eval('[data-regiao="' + regiao + '"]', e => e.innerText.replace(/\s+/g, ' '));
    incompleta = false;
    await abrir();
    assert.deepEqual(await mapa('MG'), ['informado', '12,9%']);
    assert.deepEqual(await mapa('AL'), ['informado', '2,1%']);
    incompleta = true;
    await abrir();
    assert.deepEqual(await mapa('MG'), ['incompleto', 'N/D']);
    assert.deepEqual(await mapa('MA'), ['incompleto', 'N/D']);
    assert.deepEqual(await mapa('AL'), ['informado', '0,0%']);
    assert.deepEqual(await mapa('RJ'), ['sem-devedor', '']);
    assert.match(await grupo('MG'), /MG N\/D 1 sem % do PL 5/);
    assert.match(await grupo('GO - TO'), /GO - TO N\/D 1 sem % do PL/);
    assert.match(await grupo('UF não informada'), /UF não informada N\/D 1 sem % do PL/);
    const scroll = await p.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth);
    assert(scroll, pagina + ', ' + width + ' px: largura');
    await sessao.close();
    console.log('OK', pagina, width + 'px', 'soma completa, parcial, ausente e zero');
  }
} finally {
  await browser?.close();
  next.kill();
  api.close();
}
