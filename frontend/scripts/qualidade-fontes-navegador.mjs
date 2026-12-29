// Teste de página HTTP real do Next buildado, com fonte sintética,
// somente loopback. Rodar após npm run build, sem dados reais.
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { spawn } from 'node:child_process';
import { setTimeout as esperar } from 'node:timers/promises';
import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import puppeteer from 'puppeteer-core';
import { ROTA_QUALIDADE_FONTES } from '../app/qualidade-fontes.mjs';
import { amostraQualidadeFontes } from './amostras-qualidade-fontes.mjs';
import { amostraFiisPapel } from './amostras-fiis-papel.mjs';

const require = createRequire(import.meta.url);
const axe = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8');
const chamadas = [];
let estado = 'mista';
const api = createServer((req, res) => {
  chamadas.push(req.url);
  res.setHeader('Content-Type', 'application/json');
  if (req.url === ROTA_QUALIDADE_FONTES) {
    if (estado === 'falha') {
      res.writeHead(503);
      return res.end(JSON.stringify({ estado: 'INDISPONIVEL', erro: 'ficticio-interno' }));
    }
    const d = amostraQualidadeFontes(estado);
    if (estado === 'invalida') d.fundos[0].mensal.estado = 'DESCONHECIDO';
    return res.end(JSON.stringify(d));
  }
  if (req.url === '/api/fundos/papel') return res.end(JSON.stringify(amostraFiisPapel(req.url)));
  res.writeHead(404);
  res.end('{}');
});
await new Promise(r => api.listen(0, '127.0.0.1', r));
const reserva = createServer();
await new Promise(r => reserva.listen(0, '127.0.0.1', r));
const porta = reserva.address().port;
await new Promise(r => reserva.close(r));
const base = 'http://127.0.0.1:' + porta;
const next = spawn(process.execPath, [require.resolve('next/dist/bin/next'), 'start', '--hostname', '127.0.0.1', '--port', String(porta)],
  { env: { ...process.env, FUNDO_API_URL: 'http://127.0.0.1:' + api.address().port }, stdio: 'inherit' });
let navegador;
try {
  for (let i = 0; i < 80; i++) {
    try { if ((await fetch(base + '/fundos-papel')).ok) break; } catch { /* inicialização */ }
    if (i === 79) throw new Error('Next não respondeu');
    await esperar(250);
  }
  navegador = await puppeteer.launch({ executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium',
    args: ['--no-sandbox', '--disable-gpu'] });
  for (const [width, height] of [[1366, 900], [375, 812]]) {
    const p = await navegador.newPage();
    await p.setViewport({ width, height });
    const ir = async rota => {
      assert.equal((await p.goto(base + rota, { waitUntil: 'load' })).status(), 200);
      assert.ok(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), 'sem transbordamento de página');
    };
    chamadas.length = 0;
    await ir('/fundos-papel');
    assert.equal(chamadas.filter(c => c === ROTA_QUALIDADE_FONTES).length, 0);
    assert.ok(await p.$('main header a[href="/atualizacao-fontes"]'));
    estado = 'mista';
    chamadas.length = 0;
    await p.click('main header a[href="/atualizacao-fontes"]');
    await p.waitForFunction(() => location.pathname === '/atualizacao-fontes' && document.readyState === 'complete');
    assert.equal(chamadas.filter(c => c === ROTA_QUALIDADE_FONTES).length, 1);
    assert.equal(await p.$('a[href="/fundos-papel"][aria-current="page"]'), null);
    const txt = () => p.$eval('main', e => e.innerText);
    const t = await txt();
    for (const rotulo of ['Atualização das fontes', 'Recortes exigem atenção', 'Sem dados importados', 'Informe sem posições',
      'Data de referência futura', 'Fonte contestada', 'Competência anterior à meta', 'Competência na meta',
      'Também está anterior à meta', 'Data de referência', 'Coleta registrada', 'Competência-alvo',
      '31/08/2026', '28/12/2026', 'Cobertura de eventos de crédito: não medida',
      'Cobertura de dividendos gerenciais: não medida', 'não verificada']) assert.ok(t.includes(rotulo), rotulo);
    assert.equal(await p.$$eval('#fontes-fiis li', els => els.length), 9);
    assert.ok(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), 'sem transbordamento');
    await p.addScriptTag({ content: axe });
    const violacoes = await p.evaluate(async () => (await window.axe.run(document, { runOnly: {
      type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'] } })).violations
      .map(v => ({ id: v.id, impacto: v.impact, alvos: v.nodes.map(n => n.target) })));
    console.log(JSON.stringify({ width, estado: 'mista', violacoes }));
    assert.deepEqual(violacoes.filter(v => ['serious', 'critical'].includes(v.impacto)), []);
    await p.keyboard.press('Tab');
    assert.ok(await p.evaluate(() => document.activeElement !== document.body));
    estado = 'vazia';
    await ir('/atualizacao-fontes');
    assert.ok((await txt()).includes('Recortes sem dados'));
    assert.equal(await p.$$eval('.recorte-fonte time', els => els.length), 0);
    estado = 'meta';
    await ir('/atualizacao-fontes');
    assert.ok((await txt()).includes('Recortes na meta de competência'));
    assert.ok((await txt()).includes('não verificada'));
    for (const falha of ['falha', 'invalida']) {
      estado = falha;
      await ir('/atualizacao-fontes');
      const erro = await txt();
      assert.ok(erro.includes('Não foi possível confirmar a atualização das fontes agora'));
      assert.ok(!/ficticio-interno|DESCONHECIDO|29\/12\/2026/.test(erro));
      assert.equal(await p.$('.recorte-fonte'), null);
    }
    await p.close();
  }
  console.log('Página real: desktop e celular; contratos válido, vazio, na meta, falha e inválido; uma consulta por visita.');
} finally {
  await navegador?.close();
  next.kill();
  await new Promise(r => api.close(r));
}
