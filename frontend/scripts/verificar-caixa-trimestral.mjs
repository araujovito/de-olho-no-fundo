// Next iniciado com ou sem API local. Configure CHROME_PATH para uma instalação Chromium.
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import puppeteer from 'puppeteer-core';
import { procurarNoNavegador } from './numeros-sem-fonte.mjs';

const require = createRequire(import.meta.url);
const base = process.argv[2] ?? 'http://127.0.0.1:3000';
const browser = await puppeteer.launch({
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium',
  args: ['--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage'],
});
const expected = {
  '9M26': ['5.503', '15.039', 'Diferença não atribuída'],
  '1T26': ['1.499', '4.546', '157117'],
  '2T26': ['299', '5.583', '160385', 'versão 2', '851', 'Traço na fonte'],
  '3T26': ['3.705', '4.910', '160385', '911', 'Sem incremento'],
};

try {
  const page = await browser.newPage();
  for (const width of [375, 1366]) for (const modo of ['atual', 'z']) {
    await page.setViewport({ width, height: 880, isMobile: width === 375 });
    for (const [periodo, numeros] of Object.entries(expected)) {
      const url = `${base}/itausa/proventos?direcao=${modo}&periodoCaixa=${periodo}#caixa-investidas`;
      const response = await page.goto(url, { waitUntil: 'domcontentloaded' });
      assert.equal(response.status(), 200, url);
      const dados = await page.$eval('#caixa-investidas', t => ({
        texto: t.innerText, ativo: t.querySelector('nav a[aria-current="true"]')?.textContent,
        links: [...t.querySelectorAll('nav a')].map(a => a.href),
      }));
      assert.equal(dados.ativo, periodo);
      assert.equal(dados.links.length, 4);
      assert.ok(dados.links.every(l => new URL(l).searchParams.get('direcao') === modo));
      for (const valor of numeros) assert.ok(dados.texto.includes(valor), `${periodo}: ${valor}`);
      if (periodo !== '9M26') assert.doesNotMatch(dados.texto, /Diferença não atribuída|15\.039/);
      assert.match(await page.$eval('#competencia h2', x => x.textContent), /9M26/);
      assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), `${periodo} ${width}px ${modo}`);
      if (modo === 'z' && width === 375) assert.ok(await page.$eval('#caixa-investidas .table-wrap', e => e.scrollWidth <= e.clientWidth + 1));
      assert.deepEqual(await page.evaluate(procurarNoNavegador), []);
      await page.addScriptTag({ path: require.resolve('axe-core/axe.min.js') });
      assert.deepEqual(await page.evaluate(async () => (await window.axe.run()).violations.map(v => [v.id, v.nodes.map(x => x.target)])), []);
      console.log(`OK ${width}px ${modo} ${periodo}`);
    }
    await page.goto(`${base}/itausa/proventos?direcao=${modo}&periodoCaixa=4T26`, {waitUntil: 'domcontentloaded'});
    assert.equal(await page.$eval('#caixa-investidas nav a[aria-current="true"]', a => a.textContent), '9M26');
  }
  // Confere a navegação real separadamente, sem executar scripts da página.
  await page.setJavaScriptEnabled(false);
  await page.goto(`${base}/itausa/proventos?direcao=z`, {waitUntil: 'domcontentloaded'});
  await page.focus('#caixa-investidas nav a[href*="periodoCaixa=3T26"]');
  await Promise.all([
    page.waitForNavigation({ waitUntil: 'domcontentloaded' }),
    page.keyboard.press('Enter'),
  ]);
  assert.equal(await page.$eval('#caixa-investidas nav a[aria-current="true"]', a => a.textContent), '3T26');
  assert.equal(new URL(page.url()).hash, '#caixa-investidas');
  console.log('OK navegação por teclado sem JavaScript');
} finally {
  await browser.close();
}
