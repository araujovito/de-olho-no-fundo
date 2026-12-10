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
      const historico = await pag.$eval('#historico', e => e.innerText);
      assert.ok(historico.includes('3T25') && historico.includes('3T26'), url);
      assert.ok((await pag.$$('#historico a[href^="https://"]')).length >= 2, url);
      const menu = width === 375 ? '.nesta-pagina-celular' : '.nesta-pagina-lateral';
      if (width === 375) {
        await pag.waitForSelector(`${menu} button[aria-controls="indice-painel"]`, { visible: true });
        await pag.focus(`${menu} button`);
        await pag.keyboard.press('Enter');
      }
      const salto = await pag.waitForSelector(`${menu} a[href="#historico"]`, { visible: true });
      await salto.focus();
      await pag.keyboard.press('Enter');
      await pag.waitForFunction(() => location.hash === '#historico');
      if (url === ROTA) {
        const corpo = await pag.$eval('main', e => e.innerText);
        assert.match(historico, /4\.207/);
        assert.match(historico, /4\.145/);
        const estrategia = await pag.$eval('#estrategia', e => e.innerText);
        assert.match(estrategia, /Vendas da XP quitaram a 5ª emissão/);
        for (const num of ['5.062', '4.955', '4.835', '17,87%', '20,15%']) assert.ok(corpo.includes(num), num);
        assert.equal((await pag.$$('.ita-investidas a')).length, 7);
        await pag.focus('.ita-ponte summary');
        await pag.keyboard.press('Enter');
        assert.ok(await pag.$eval('.ita-ponte', d => d.open));
        await pag.keyboard.press('Enter');
      }
      if (url.endsWith('/copa-energia')) {
        assert.ok((await pag.$eval('#balanco', e => e.innerText)).includes('Não localizado'));
        assert.match(historico, /Gerencial não auditado, divulgado pela Itaúsa/);
      }
      if (url.endsWith('/aegea')) {
        for (const n of ['R$ 244,403 mi', '−R$ 140,405 mi', '−R$ 246,441 mi']) assert.ok(historico.includes(n), n);
        assert.equal((await pag.$$('#historico a[href$="152721"]')).length, 2);
        const anual = await pag.$eval('#exercicios', e => e.innerText);
        for (const parte of ['1.803,468', '1.280,1', '2.396,851', '104,025', '712,952', '773,875',
          '−29,02%', '+585,37%', 'DFP 2024 v3', 'DFP 2025 v2', 'Enviado à CVM em 13/04/2026']) {
          assert.ok(anual.includes(parte), parte);
        }
        assert.equal((await pag.$$('#exercicios a[href$="156163"]')).length, 4);
        if (width === 375) await pag.click(`${menu} button`);
        const irAnual = await pag.waitForSelector(`${menu} a[href="#exercicios"]`, { visible: true });
        await irAnual.focus();
        await pag.keyboard.press('Enter');
        await pag.waitForFunction(() => location.hash === '#exercicios');
        if (capturas) {
          await pag.$eval('#exercicios', e => e.scrollIntoView({ behavior: 'instant', block: 'start' }));
          await pag.screenshot({ path: join(capturas, `aegea-anual-${width}.png`) });
        }
        if (capturas) {
          await pag.$eval('#historico', e => e.scrollIntoView({ behavior: 'instant', block: 'start' }));
          await pag.screenshot({ path: join(capturas, `aegea-historico-${width}.png`) });
        }
      }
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
