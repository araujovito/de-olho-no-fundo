// Smoke do build real contra API sintética, sem acesso a fontes externas ou banco.
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { setTimeout as esperar } from 'node:timers/promises';
import puppeteer from 'puppeteer-core';

const http = 'http://127.0.0.1:8878';
const api = 'http://127.0.0.1:8877';
const mock = spawn(process.execPath, ['scripts/api-amostras.mjs', '8877'], {
  stdio: 'inherit', env: { ...process.env, FUNDO_CENARIO_REGRESSAO: '1' },
});
const next = spawn(process.execPath, ['--import', './scripts/relogio-regressao.mjs',
  'node_modules/next/dist/bin/next', 'start', '--hostname', '127.0.0.1', '--port', '8878'], {
  stdio: 'inherit', env: { ...process.env, FUNDO_API_URL: api },
});

async function aguardar(origem, caminho, processo) {
  for (let i = 0; i < 40; i++) {
    if (processo.exitCode !== null) throw new Error('Servidor local encerrou: ' + origem);
    try {
      if ((await fetch(origem + caminho, { signal: AbortSignal.timeout(1000) })).ok) return;
    } catch { /* O processo ainda pode estar subindo. */ }
    await esperar(250);
  }
  throw new Error('Servidor local não respondeu: ' + origem);
}

let navegador;
try {
  await Promise.all([aguardar(http, '/sobre', next), aguardar(api, '/api/companhias', mock)]);
  navegador = await puppeteer.launch({ executablePath: process.env.CHROME_PATH ?? '/usr/bin/google-chrome',
    args: ['--no-sandbox', '--disable-gpu'] });
  const pagina = await navegador.newPage();
  await pagina.setRequestInterception(true);
  pagina.on('request', r => new URL(r.url()).origin === http ? r.continue() : r.abort());
  const abrir = async rota => assert.equal((await pagina.goto(http + rota, { waitUntil: 'domcontentloaded' })).status(), 200);
  const texto = seletor => pagina.$eval(seletor, el => el.textContent.replace(/\s+/g, ' ').trim());

  for (const largura of [1366, 390]) {
    await pagina.setViewport({ width: largura, height: 860 });
    await abrir('/lookthrough?competencia=2026-09');
    const linhas = await pagina.$$eval('#divisao tbody tr', trs => trs.map(tr => tr.textContent.replace(/\s+/g, ' ').trim()));
    assert.ok(linhas.some(l => l.startsWith('Diferença não conciliada') && l.endsWith('10,0010,00%')), JSON.stringify(linhas));
    assert.ok(linhas.some(l => l.startsWith('Soma das partes informadas') && l.endsWith('90,0090,00%')));
    assert.ok(await pagina.$('#divisao [data-marca="diferencaNaoConciliada"]'));

    await abrir('/companhias?q=11.111.111%2F0001-11');
    await Promise.all([pagina.waitForNavigation({ waitUntil: 'domcontentloaded' }),
      pagina.click('main a[href="/companhias/11111111000111"]')]);
    assert.match(await texto('main dl'), /DFP de 30\/06\/2026.*Origem dos números.*DFP de 31\/12\/2025/);
    assert.match(await texto('main'), /Há uma DFP mais nova no índice/);

    await abrir('/risco');
    const agenda = await texto('#agenda-credito');
    assert.match(agenda, /Datas informadas já passadas.*30\/12\/2026.*cronograma vigente não confirmado/);
    assert.match(agenda, /passagem da data não é prova de atraso/);
    assert.match(agenda, /Sem nova data confirmada/);
    console.log(`${largura}px: PL, ficha e agenda verificados.`);
  }
} finally {
  try { await navegador?.close(); } finally { next.kill(); mock.kill(); }
}
