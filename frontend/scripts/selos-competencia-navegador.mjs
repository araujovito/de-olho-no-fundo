// Aceite com a API de amostras e o build Next local.
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';

const base = new URL(process.argv[2] ?? 'http://127.0.0.1:3000');
const browser = await puppeteer.launch({
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium',
  args: ['--no-sandbox', '--disable-gpu'],
});
try {
  for (const width of [375, 1366]) {
    const sessao = await browser.createBrowserContext();
    const p = await sessao.newPage();
    await p.setViewport({ width, height: 900, isMobile: width === 375 });
    async function abrir(rota) {
      assert((await p.goto(new URL(rota, base).href))?.ok(), rota);
      assert(await p.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth), rota);
    }
    async function conferir(seletor, esperado, documento, vedado) {
      const links = await p.$$eval(seletor + ' a.zs', els => els.map(a => [a.innerText, a.href]));
      assert(links.some(([texto, href]) => texto.includes(esperado) && href.endsWith(`id=${documento}#page=4`)),
        JSON.stringify({ seletor, esperado, links }));
      assert(links.every(([texto]) => !texto.includes(vedado)), JSON.stringify(links));
    }
    const leal = 'tr:has(a[href="/devedor/leal"]) .z-sit';
    const dacalda = 'tr:has(a[href="/devedor/dacalda"]) .z-sit';
    await abrir('/devedores?direcao=z&competencia=2026-09');
    await conferir(leal, 'Atraso informado', 1350030, 'Execução informada');
    await conferir(dacalda, 'Atraso informado', 1350030, 'Encerrado');
    await abrir('/devedores?direcao=z&competencia=2026-10');
    await conferir(leal, 'Execução informada', 1385016, 'Atraso informado');
    await conferir(dacalda, 'Segue em acompanhamento', 1385016, 'Encerrado');
    await abrir('/?direcao=z&competencia=2026-09');
    await conferir('tr:has(a[href="/devedor/fiagroconsentini"]) .z-sit', 'Recuperação pela garantia', 1350030, '10/2026');
    await abrir('/devedor/dacalda?direcao=z');
    await conferir('.z-pares .z-sit', 'Segue em acompanhamento', 1385016, 'Encerrado');
    console.log(`Fotografias e fontes verificadas a ${width} px.`);
    await sessao.close();
  }
} finally {
  await browser.close();
}
