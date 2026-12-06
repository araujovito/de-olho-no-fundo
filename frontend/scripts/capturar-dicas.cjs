// Captura da dica (valor no hover e no foco) de cada viz-*.html gerado por catalogo-graficos.mjs: um PNG com o
// ponteiro sobre um alvo e outro com o foco de teclado depois de duas setas, em computador e em celular. Roda na
// imagem zenika/alpine-chrome:with-puppeteer, como capturar-graficos.cjs.
// Uso: node capturar-dicas.cjs <pasta-dos-html> <pasta-dos-png>
const puppeteer = require('puppeteer');
const fs = require('node:fs');
const path = require('node:path');

const [entrada, saida] = process.argv.slice(2);
const TAMANHOS = [['desktop', 1280, 2], ['390', 390, 2]];

/** Centro do terceiro alvo (ou do último, se há menos) do primeiro SVG com dica visível na tela. */
function alvoNaTela() {
  const svg = [...document.querySelectorAll('svg[data-dicas]')].find(s => s.getBoundingClientRect().width > 0);
  const alvos = [...svg.querySelectorAll('.gf-alvo')];
  const r = alvos[Math.min(2, alvos.length - 1)].getBoundingClientRect();
  return { x: r.left + r.width / 2, y: r.top + r.height / 2 };
}

/** Recorte em volta do SVG e da caixa, os dois juntos. */
function recorte() {
  const svg = [...document.querySelectorAll('svg[data-dicas]')].find(s => s.getBoundingClientRect().width > 0);
  const rets = [svg.getBoundingClientRect()];
  const caixa = document.querySelector('.gf-dica');
  if (caixa && !caixa.hidden) rets.push(caixa.getBoundingClientRect());
  const x = Math.max(0, Math.min(...rets.map(r => r.left)) - 8), y = Math.max(0, Math.min(...rets.map(r => r.top)) - 8);
  return { x, y, width: Math.max(...rets.map(r => r.right)) + 8 - x, height: Math.max(...rets.map(r => r.bottom)) + 8 - y };
}

(async () => {
  const navegador = await puppeteer.launch({ executablePath: '/usr/bin/chromium-browser',
    args: ['--no-sandbox', '--disable-gpu', '--force-prefers-reduced-motion'] });
  try {
    const pagina = await navegador.newPage();
    for (const arquivo of fs.readdirSync(entrada).filter(f => /^viz-.*\.html$/.test(f)).sort()) {
      for (const [nome, largura, escala] of TAMANHOS) {
        await pagina.setViewport({ width: largura, height: 1400, deviceScaleFactor: escala });
        await pagina.goto('file://' + path.join(entrada, arquivo), { waitUntil: 'load' });
        await pagina.evaluate(() => document.fonts.ready);
        const base = path.join(saida, arquivo.replace(/\.html$/, `-${nome}`));
        // hover
        const { x, y } = await pagina.evaluate(alvoNaTela);
        await pagina.mouse.move(x, y);
        await pagina.screenshot({ path: base + '-hover.png', clip: await pagina.evaluate(recorte), captureBeyondViewport: false });
        console.log(base + '-hover.png', await pagina.evaluate(() => document.querySelector('.gf-dica')?.textContent));
        // teclado: tira o ponteiro, foca o SVG visível e anda duas setas
        await pagina.mouse.move(0, 0);
        await pagina.evaluate(() => [...document.querySelectorAll('svg[data-dicas]')]
          .find(s => s.getBoundingClientRect().width > 0).focus());
        await pagina.keyboard.press('ArrowRight');
        await pagina.keyboard.press('ArrowRight');
        await pagina.screenshot({ path: base + '-teclado.png', clip: await pagina.evaluate(recorte), captureBeyondViewport: false });
        console.log(base + '-teclado.png', await pagina.evaluate(() => document.querySelector('.gf-dica-voz')?.textContent));
      }
    }
  } finally {
    await navegador.close();
  }
})().catch(e => { console.error(e); process.exit(1); });
