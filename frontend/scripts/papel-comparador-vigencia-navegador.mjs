// Teste sintético: documentos contestados não ganham números comparáveis nem rankings, mas a origem não desaparece.
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { spawn } from 'node:child_process';
import { once } from 'node:events';
import puppeteer from 'puppeteer-core';
import axe from 'axe-core';
import { corpo } from './api-amostras.mjs';
import { amostraPapelComparar } from './amostras-papel-comparar.mjs';

const apiPort = Number(process.env.VIGENCIA_COMPARADOR_API_PORT ?? 18796);
const webPort = Number(process.env.VIGENCIA_COMPARADOR_WEB_PORT ?? 13006);
const api = 'http://127.0.0.1:' + apiPort, web = 'http://127.0.0.1:' + webPort;
const rota = '/api/fundos/papel/KNCR11';
const data = '2026-09-30';
const marcarFicha = f => {
  f.lacunas = [...f.lacunas, 'FONTE_MENSAL_CONTESTADA', 'FONTE_TRIMESTRAL_CONTESTADA'];
  f.trimestral.fonteContestada = true;
};
const server = createServer((req, res) => {
  const u = new URL(req.url, api);
  const comparacao = amostraPapelComparar(u.pathname, u.searchParams);
  const value = u.pathname === '/api/v1/fundos/papel/comparacao-carteira' && comparacao.status === 200
    ? JSON.stringify(comparacao.corpo) : corpo(u.pathname, u.search);
  if (!value) return res.writeHead(404, { 'content-type': 'application/json' }).end('{}');
  const json = JSON.parse(value);
  if (u.pathname === '/api/fundos/papel') marcarFicha(json.find(f => f.ticker === 'KNCR11'));
  if (u.pathname === rota) marcarFicha(json);
  if (u.pathname === '/api/v1/fundos/papel/KNCR11/carteira/competencias')
    for (const i of json.informes.itens) if (i.dataReferencia === data) i.fonteContestada = true;
  if (u.pathname === '/api/v1/fundos/papel/KNCR11/carteira' && u.searchParams.get('dataReferencia') === data && json.informe) {
    json.informe.fonteContestada = true;
    json.lacunas.push('FONTE_TRIMESTRAL_CONTESTADA');
  }
  if (u.pathname === '/api/v1/fundos/papel/comparacao-carteira' && json.fundos) {
    const f = json.fundos.find(f => f.ticker === 'KNCR11');
    if (f?.informe && json.dataReferencia === data) {
      f.informe.fonteContestada = true; f.metricas = null;
      f.lacunas.push('FONTE_TRIMESTRAL_CONTESTADA');
      json.fundosComparaveis = json.fundos.filter(f => f.metricas).length;
      json.comparacaoDisponivel = json.fundosComparaveis >= 2;
    }
  }
  res.writeHead(200, { 'content-type': 'application/json' }).end(JSON.stringify(json));
}).listen(apiPort, '127.0.0.1');
await once(server, 'listening');
const site = spawn(process.execPath, ['node_modules/next/dist/bin/next', 'start', '--hostname', '127.0.0.1', '--port', String(webPort)],
  { env: { ...process.env, FUNDO_API_URL: api, NEXT_TELEMETRY_DISABLED: '1' }, stdio: 'inherit' });
let browser;
try {
  for (let i = 0; i < 30; i++) {
    try { if ((await fetch(web + '/sobre')).ok) break; } catch {}
    if (i === 29) throw Error('site não iniciou');
    await new Promise(r => setTimeout(r, 500));
  }
  browser = await puppeteer.launch({ executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium', args: ['--no-sandbox', '--disable-gpu'] });
  for (const width of [390, 1366]) {
    const page = await browser.newPage(), errors = [];
    page.on('pageerror', e => errors.push(String(e)));
    await page.setViewport({ width, height: 844 });
    const ir = async rota => {
      assert.equal((await page.goto(web + rota, { waitUntil: 'networkidle0' })).status(), 200);
      assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), true);
    };
    const texto = seletor => page.$eval(seletor, e => e.innerText);
    await ir('/fundos-papel');
    const catalogo = await texto('#fundos');
    assert.match(catalogo, /Fonte contestada; valores antigos preservados/);
    await ir('/fundos-papel/KNCR11?historico=' + data);
    assert.match(await texto('body'), /Fonte mensal contestada/);
    assert.match(await texto('body'), /Fonte trimestral contestada/);
    assert.equal(await page.$('#composicao'), null);
    assert.match(await texto('#carteira'), /Linhas históricas da fonte contestada/);
    assert.match(await texto('#historico'), /fonte contestada/i);
    await ir('/fundos-papel/comparar?fundos=KNCR11,MXRF11,HCTR11&data=' + data);
    assert.match(await texto('#mensal'), /fonte contestada/);
    assert.match(await texto('#carteira'), /fonte contestada/);
    const comparacao = await texto('#data-base');
    assert.match(comparacao, /2 de 3 fundos com carteira comparável/);
    assert.match(comparacao, /fonte contestada/);
    const linha = await page.$$eval('#data-base tbody tr', trs => [...trs].find(tr => tr.textContent.includes('Valor declarado'))?.innerText);
    assert.match(linha, /fonte contestada/);
    assert.deepEqual(errors, []);
    await page.evaluate(axe.source);
    assert.deepEqual(await page.evaluate(async () => (await window.axe.run('#data-base')).violations.map(v => v.id)), []);
    console.log('Catálogo, ficha e comparador: HTTP 200, histórico preservado, métricas suspensas, sem erros e axe ok em ' + width + 'px.');
    await page.close();
  }
} finally {
  if (browser) await browser.close();
  site.kill('SIGTERM'); server.close();
}
