// Captura em PNG (página inteira) de cada viz-*.html gerado por catalogo-graficos.mjs, em computador e em celular.
// Roda dentro da imagem zenika/alpine-chrome:with-puppeteer (CommonJS para achar o puppeteer da imagem pelo
// NODE_PATH). Uso: node capturar-graficos.cjs <pasta-dos-html> <pasta-dos-png>
const puppeteer = require('puppeteer');
const fs = require('node:fs');
const path = require('node:path');

const [entrada, saida] = process.argv.slice(2);
const TAMANHOS = [['desktop', 1280, 2], ['390', 390, 2]];

(async () => {
  const navegador = await puppeteer.launch({ executablePath: '/usr/bin/chromium-browser',
    args: ['--no-sandbox', '--disable-gpu', '--force-prefers-reduced-motion'] });
  try {
    const pagina = await navegador.newPage();
    for (const arquivo of fs.readdirSync(entrada).filter(f => /^viz-.*\.html$/.test(f)).sort()) {
      for (const [nome, largura, escala] of TAMANHOS) {
        await pagina.setViewport({ width: largura, height: 200, deviceScaleFactor: escala });
        await pagina.goto('file://' + path.join(entrada, arquivo), { waitUntil: 'load' });
        await pagina.evaluate(() => document.fonts.ready);
        const destino = path.join(saida, arquivo.replace(/\.html$/, `-${nome}.png`));
        await pagina.screenshot({ path: destino, fullPage: true });
        console.log(destino);
      }
    }
  } finally {
    await navegador.close();
  }
})().catch(e => { console.error(e); process.exit(1); });
