// Regressão #9: começa as duas travessias nas extremidades opostas da rolagem horizontal.
// A interação é Tab/Shift+Tab real, com o foco inicial na região ou no primeiro/último controle da tabela.
import puppeteer from 'puppeteer-core';
const base = process.argv[2] ?? 'http://127.0.0.1:3000';
const rotas = ['/lookthrough', '/devedor/hohl', '/devedor/dacalda', '/comparador'];
const browser = await puppeteer.launch({ executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium-browser', args: ['--no-sandbox', '--disable-gpu'] });
let falhas = 0;
try {
  for (const direcao of ['atual', 'z']) for (const largura of [375, 390, 1366]) for (const rota of rotas) {
    const p = await browser.newPage();
    await p.setViewport({ width: largura, height: 900, isMobile: largura < 600 });
    await p.goto(base + rota + '?direcao=' + direcao, { waitUntil: 'networkidle0' });
    await p.evaluate(() => { document.documentElement.style.scrollBehavior = 'auto'; });
    const tabelas = await p.$$('.table-wrap');
    let total = 0;
    for (const tabela of tabelas) {
      const controles = await tabela.evaluate(t => {
        if (!t.checkVisibility() || t.scrollWidth <= t.clientWidth || !t.querySelector('.fixa')) return 0;
        return [...t.querySelectorAll('a[href],summary,button:not([disabled]),[tabindex="0"]')]
          .filter(e => e.checkVisibility() && e.getClientRects().length && e.closest('.table-wrap') === t).length;
      });
      if (!controles) continue;
      for (const reverso of [false, true]) {
        await tabela.evaluate((t, r) => {
          const els = [...t.querySelectorAll('a[href],summary,button:not([disabled]),[tabindex="0"]')]
            .filter(e => e.checkVisibility() && e.getClientRects().length && e.closest('.table-wrap') === t);
          (r ? els.at(-1) : t).focus();
          t.scrollLeft = r ? 0 : t.scrollWidth;
        }, reverso);
        for (let i = 0; i < controles; i++) {
          if (reverso) await p.keyboard.down('Shift');
          try { await p.keyboard.press('Tab'); } finally { if (reverso) await p.keyboard.up('Shift'); }
          await p.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))));
          const resultado = await tabela.evaluate(t => {
            const e = document.activeElement;
            if (!t.contains(e) || e === t) return null;
            const r = t.getBoundingClientRect();
            const temPonto = [...e.getClientRects()].some(c => {
              const a = Math.max(c.left, r.left, 0), b = Math.min(c.right, r.right, innerWidth);
              const y = c.top + c.height / 2;
              if (b <= a + 2 || y < 0 || y >= innerHeight) return false;
              return [a + 1, (a + b) / 2, b - 1].some(x => e.contains(document.elementFromPoint(x, y)));
            });
            const s = getComputedStyle(e);
            return { texto: e.textContent.trim().slice(0, 50), visivel: temPonto,
              contorno: s.outlineStyle !== 'none' && parseFloat(s.outlineWidth) > 0 || s.boxShadow !== 'none' };
          });
          if (!resultado) break;
          total++;
          if (!resultado.visivel || !resultado.contorno) {
            falhas++;
            console.log(`FALHA ${rota} ${direcao} ${largura} ${reverso ? 'Shift+Tab' : 'Tab'} ${resultado.texto}: ${JSON.stringify(resultado)}`);
          }
        }
      }
    }
    if (direcao === 'atual' && largura < 600 && total === 0) {
      falhas++;
      console.log(`FALHA ${rota} ${direcao} ${largura}: nenhuma tabela rolável com controles; conferir API de amostras`);
    }
    console.log(`${rota} ${direcao} ${largura}: ${total} controles em tabelas roláveis, Tab/Shift+Tab`);
    await p.close();
  }
} finally { await browser.close(); }
process.exitCode = falhas ? 1 : 0;
