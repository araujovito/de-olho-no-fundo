// PNG de 1200 × 630 de cada og-*.html gerado por imagens-og.mjs. Roda na imagem zenika/alpine-chrome:with-puppeteer.
// Uso: node capturar-og.cjs <pasta-dos-html> <pasta-dos-png>
const puppeteer = require('puppeteer');
const fs = require('node:fs');
const path = require('node:path');

const [entrada, saida] = process.argv.slice(2);

(async () => {
  const navegador = await puppeteer.launch({ executablePath: '/usr/bin/chromium-browser',
    args: ['--no-sandbox', '--disable-gpu', '--force-prefers-reduced-motion'] });
  try {
    const pagina = await navegador.newPage();
    await pagina.setViewport({ width: 1200, height: 630, deviceScaleFactor: 1 });
    for (const arquivo of fs.readdirSync(entrada).filter(f => /^og-.*\.html$/.test(f)).sort()) {
      await pagina.goto('file://' + path.join(entrada, arquivo), { waitUntil: 'load' });
      await pagina.evaluate(() => document.fonts.ready);
      const destino = path.join(saida, arquivo.replace(/^og-/, '').replace(/\.html$/, '.png'));
      await pagina.screenshot({ path: destino, clip: { x: 0, y: 0, width: 1200, height: 630 } });
      console.log(destino);
    }
  } finally {
    await navegador.close();
  }
})().catch(e => { console.error(e); process.exit(1); });
