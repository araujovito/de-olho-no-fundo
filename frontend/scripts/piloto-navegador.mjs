// Teste de navegação local ou de homologação: não altera dados nem abre sites externos.
// CHROME_PATH=/usr/bin/chromium node scripts/piloto-navegador.mjs http://127.0.0.1:3000
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
import { CASOS_PILOTO } from '../app/piloto-credito.mjs';

const base = new URL(process.argv[2] ?? 'http://127.0.0.1:3000');
const firefox = process.env.NAVEGADOR === 'firefox';
const browser = await puppeteer.launch({
  browser: firefox ? 'firefox' : 'chrome',
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium-browser',
  args: firefox ? [] : ['--no-sandbox', '--disable-gpu'],
});
async function abrir(pagina, caminho) {
  const r = await pagina.goto(new URL(caminho, base).href, { waitUntil: 'domcontentloaded' });
  assert(r?.ok(), `${caminho}: HTTP ${r?.status() ?? 'ausente'}`);
}
async function clicar(pagina, seletor, destino) {
  // O Next troca de página pelo history do navegador: esperar o endereço mudar, não um evento de carregamento.
  await pagina.click(seletor);
  await pagina.waitForFunction(d => location.pathname === d, { timeout: 15000 }, destino)
    .catch(() => assert.equal(new URL(pagina.url()).pathname, destino));
}
try {
  for (const [width, height] of [[390, 844], [1366, 900]]) {
    const p = await browser.newPage();
    await p.setViewport({ width, height, isMobile: width === 390 });
    await abrir(p, '/');
    await clicar(p, 'main a[href="/risco#piloto-credito"]', '/risco');
    assert.equal(await p.$$eval('#piloto-credito [data-caso-piloto]', e => e.length), CASOS_PILOTO.length);
    for (const { chave } of CASOS_PILOTO) {
      const card = `[data-caso-piloto="${chave}"][data-estado="disponivel"]`;
      await p.waitForSelector(card, { visible: true, timeout: 8000 });
      const { origem, larguraOk, texto } = await p.$eval(card, e => ({
        origem: [...e.querySelectorAll('a')].some(a => new URL(a.href).hostname === 'fnet.bmfbovespa.com.br'),
        larguraOk: e.getBoundingClientRect().right <= document.documentElement.clientWidth + 1,
        texto: e.innerText,
      }));
      assert(origem && larguraOk, `${chave}: falta fonte ou o cartão não cabe em ${width}px`);
      assert.match(texto, /O que checar/);
      if (process.env.PILOTO_AMOSTRA === '1' && chave === 'dacalda') {
        assert.match(texto, /efetivação não foi localizada/); // anúncio preservado
        assert.match(texto, /recebimento integral/); // carta exibida separadamente
        assert.ok(await p.$(card + ' a[href*="id=1407698#page=4"]'));
      }
      await clicar(p, `${card} a[href="/devedor/${chave}#titulo-dossie"]`, '/devedor/' + chave);
      await p.waitForSelector('[data-dossie="disponivel"] #dossie-eventos', { visible: true, timeout: 8000 });
      assert(await p.$('[data-dossie="disponivel"] a[href^="https://fnet.bmfbovespa.com.br/"]'),
        `${chave}: dossiê sem documento oficial`);
      await abrir(p, '/risco#piloto-credito');
    }
    await p.close();
    console.log(`${width}px: ficha → painel → três dossiês com fonte.`);
  }
} finally {
  await browser.close();
}
