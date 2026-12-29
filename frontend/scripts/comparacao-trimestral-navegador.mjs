// Aceite em build local, sem banco; resposta da API de amostras modificada só em memória.
// CHROME_PATH=/caminho/chrome node scripts/comparacao-trimestral-navegador.mjs
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { spawn } from 'node:child_process';
import puppeteer from 'puppeteer-core';
import { corpo } from './api-amostras.mjs';

const porta = Number(process.env.PORTA_TESTE ?? 3001);
let cenario = 'completa';
const api = createServer((req, res) => {
  const caminho = new URL(req.url, 'http://x').pathname;
  let texto = corpo(caminho);
  const mes = caminho.match(/^\/api\/fundos\/rura11\/exposicao\/(2026-06|2026-09)$/)?.[1];
  if (mes && texto && cenario !== 'completa') {
    const d = JSON.parse(texto);
    const chave = 'fiagroquatrogeracoes';
    const alvo = d.devedores.find(x => x.chave === chave);
    assert(alvo, chave);
    if ((cenario === 'lacuna-set' && mes === '2026-09') || cenario === 'lacunas-ambos') alvo.percentualPl = null;
    if (cenario === 'zero' && mes === '2026-09') alvo.percentualPl = 0;
    texto = JSON.stringify(d);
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
  for (const width of [375, 1366]) for (const dir of ['padrao', 'z']) {
    const sessao = await browser.createBrowserContext();
    const p = await sessao.newPage();
    await p.setViewport({ width, height: 900, isMobile: width === 375 });
    const abrir = async estado => {
      cenario = estado;
      const url = base + '/?competencia=2026-10' + (dir === 'z' ? '&direcao=z' : '');
      const r = await p.goto(url, { waitUntil: 'networkidle0' });
      assert(r?.ok(), url + ': ' + r?.status());
      await p.waitForSelector('#mudou');
      assert.equal(Boolean(await p.$('[data-direcao="z"]')), dir === 'z', 'direção efetiva');
      assert(await p.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth), 'largura em ' + estado);
      return p.$eval('#mudou', e => e.innerText.replace(/\s+/g, ' '));
    };
    let texto = await abrir('completa');
    assert(await p.$('#mudou [data-grafico="mudou"]'));
    assert.match(texto, /entrada[s]? e \d+ saída/);
    assert.doesNotMatch(texto, /Comparação indisponível/);
    texto = await abrir('lacuna-set');
    assert.match(texto, /Comparação indisponível: percentual do PL incompleto/);
    assert.match(texto, /09\/2026: 1 devedor sem percentual válido/);
    assert(!await p.$('#mudou [data-grafico="mudou"]'));
    assert(!await p.$('#mudou .num-resposta'));
    assert(await p.$('#mudou a[href="/devedores?competencia=2026-06"]'));
    assert(await p.$('#mudou a[href="/devedores?competencia=2026-09"]'));
    texto = await abrir('lacunas-ambos');
    assert.match(texto, /06\/2026: 1 devedor; 09\/2026: 1 devedor sem percentual válido/);
    assert(!await p.$('#mudou [data-grafico="mudou"]'));
    texto = await abrir('zero');
    assert(await p.$('#mudou [data-grafico="mudou"]'));
    assert.doesNotMatch(texto, /Comparação indisponível/);
    assert(await p.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth));
    console.log('OK', dir, width + 'px', 'completo, lacuna em 09, lacunas nos dois meses, zero explícito');
    await sessao.close();
  }
} finally {
  await browser?.close();
  next.kill();
  api.close();
}
