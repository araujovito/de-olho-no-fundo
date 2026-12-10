// Smoke test em um Next já iniciado. Não precisa da API externa nem do GitHub.
// CHROME_PATH=/usr/bin/chromium node scripts/verificar-itausa.mjs http://127.0.0.1:3000
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import { mkdir } from 'node:fs/promises';
import { join } from 'node:path';
import puppeteer from 'puppeteer-core';
import { EMPRESAS } from '../app/itausa/dados.mjs';
import { ROTA, urlDaEmpresa } from '../app/itausa/modelo.mjs';

const require = createRequire(import.meta.url);
const base = process.argv[2] ?? 'http://127.0.0.1:3000';
const capturas = process.env.ITAUSA_CAPTURAS;
if (capturas) await mkdir(capturas, { recursive: true });

const browser = await puppeteer.launch({
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium',
  args: ['--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage'],
});

try {
  const pag = await browser.newPage();
  await pag.setCacheEnabled(false);
  const erros = [];
  pag.on('pageerror', erro => erros.push(erro.message));
  const rotas = [{ url: ROTA, titulo: 'Itaúsa e investidas' },
    ...EMPRESAS.map(e => ({ url: urlDaEmpresa(e.id), titulo: e.nome }))];
  for (const width of [375, 1366]) {
    await pag.setViewport({ width, height: width === 375 ? 812 : 900, isMobile: width === 375 });
    for (const { url, titulo } of rotas) {
      const resposta = await pag.goto(base + url, { waitUntil: 'networkidle0' });
      assert.equal(resposta.status(), 200, url);
      await pag.waitForSelector('.ita-piloto h1');
      assert.equal(await pag.$eval('h1', e => e.textContent), titulo, url);
      assert.equal(await pag.$$eval('h1', h => h.length), 1);
      assert.ok(await pag.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), `Estouro horizontal: ${url} (${width})`);
      await pag.addScriptTag({ path: require.resolve('axe-core/axe.min.js') });
      const violacoes = await pag.evaluate(async () => (await window.axe.run()).violations.map(v => ({
        id: v.id, seletores: v.nodes.map(n => n.target.join(' ')),
      })));
      assert.deepEqual(violacoes, [], `${url} (${width}): ${JSON.stringify(violacoes)}`);
      if (url === ROTA) {
        const corpo = await pag.$eval('main', e => e.innerText);
        for (const num of ['5.062', '4.955', '4.835', '17,87%', '20,15%']) assert.ok(corpo.includes(num), num);
        assert.equal((await pag.$$('.ita-investidas a')).length, 7);
        await pag.focus('.ita-ponte summary');
        await pag.keyboard.press('Enter');
        assert.ok(await pag.$eval('.ita-ponte', d => d.open));
        await pag.keyboard.press('Enter');
      }
      if (url.endsWith('/copa-energia')) assert.ok((await pag.$eval('#balanco', e => e.innerText)).includes('Não localizado'));
      if (capturas && (url === ROTA || url.endsWith('/aegea'))) {
        await pag.evaluate(() => window.scrollTo({ top: 0, behavior: 'instant' }));
        const nome = url === ROTA ? 'itausa' : 'aegea';
        await pag.screenshot({ path: join(capturas, `${nome}-${width}.png`) });
      }
      console.log(`OK ${width}px ${url}`);
    }
  }
  await pag.setViewport({ width: 1366, height: 900 });
  await pag.goto(base + '/companhias', { waitUntil: 'networkidle0' });
  await Promise.all([
    pag.waitForNavigation({ waitUntil: 'networkidle0' }),
    pag.click('main a[href="/itausa"]'),
  ]);
  assert.equal(new URL(pag.url()).pathname, ROTA);
  const ausente = await pag.goto(base + ROTA + '/inexistente');
  assert.equal(ausente.status(), 404);
  assert.deepEqual(erros, []);
} finally {
  await browser.close();
}
