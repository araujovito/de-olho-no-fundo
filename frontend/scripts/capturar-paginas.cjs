// Captura em PNG (página inteira) das páginas do site rodando, em computador (1366 px) e celular (390 px), e mede o
// que o navegador baixou (JS e HTML, bytes transferidos) e se a página rola na horizontal. Roda dentro da imagem
// zenika/alpine-chrome:with-puppeteer (CommonJS para achar o puppeteer da imagem pelo NODE_PATH).
// Uso: node capturar-paginas.cjs <url-base> <pasta-dos-png> [prefixo=pag]
const puppeteer = require('puppeteer');
const path = require('node:path');

const [base, saida, prefixo = 'pag'] = process.argv.slice(2);
const PAGINAS = [['home', '/'], ['devedores', '/devedores'], ['devedor', '/devedor/hohl'], ['divergencias', '/divergencias'],
  ['carteira', '/carteira'], ['historico', '/historico'], ['lookthrough', '/lookthrough'], ['comparador', '/comparador'],
  ['sobre', '/sobre'], ['about', '/en/about'], ['404', '/pagina-que-nao-existe']];
const TAMANHOS = [['computador', 1366, 900, 1], ['celular', 390, 844, 2]];

(async () => {
  const navegador = await puppeteer.launch({ executablePath: '/usr/bin/chromium-browser',
    args: ['--no-sandbox', '--disable-gpu', '--force-prefers-reduced-motion'] });
  try {
    const erros = [];
    for (const [nome, caminho] of PAGINAS) {
      for (const [tela, largura, altura, escala] of TAMANHOS) {
        // Página nova e sem cache a cada captura: os bytes medidos são os de uma primeira visita.
        const pagina = await navegador.newPage();
        await pagina.setCacheEnabled(false);
        const cdp = await pagina.target().createCDPSession();
        await cdp.send('Network.enable');
        const bytes = {};
        const tipos = new Map();
        cdp.on('Network.responseReceived', e => tipos.set(e.requestId, e.type));
        cdp.on('Network.loadingFinished', e => {
          const t = tipos.get(e.requestId) ?? 'Other';
          bytes[t] = (bytes[t] ?? 0) + e.encodedDataLength;
        });
        pagina.on('console', m => { if (m.type() === 'error') erros.push(nome + ': ' + m.text()); });
        await pagina.setViewport({ width: largura, height: altura, deviceScaleFactor: escala, isMobile: tela === 'celular' });
        const r = await pagina.goto(base + caminho, { waitUntil: 'networkidle0' });
        await pagina.evaluate(() => document.fonts.ready);
        const rolagem = await pagina.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
        const alturaCss = await pagina.evaluate(() => document.documentElement.scrollHeight);
        const destino = path.join(saida, `${prefixo}-${nome}-${tela}.png`);
        await pagina.screenshot({ path: destino, fullPage: true });
        const kb = t => ((bytes[t] ?? 0) / 1024).toFixed(1);
        console.log(`${destino} status=${r.status()} js=${kb('Script')}KB html=${kb('Document')}KB rolagemHorizontal=${rolagem}px altura=${alturaCss}px`);
        await pagina.close();
      }
    }
    if (erros.length) console.log('Erros no console:\n' + [...new Set(erros)].join('\n'));
  } finally {
    await navegador.close();
  }
})().catch(e => { console.error(e); process.exit(1); });
