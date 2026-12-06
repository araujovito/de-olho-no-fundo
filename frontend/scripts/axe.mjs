// axe-core nas rotas do site rodando, em computador (1366 px) e celular (390 px), com o Chromium do sistema. Falha
// (código 1) se houver violação séria ou crítica; as moderadas e menores são listadas sem falhar. Regras: WCAG 2.0,
// 2.1 e 2.2 níveis A e AA, mais as boas práticas do axe.
//
// Uso (da pasta frontend/): CHROME_PATH=/usr/bin/google-chrome node scripts/axe.mjs http://127.0.0.1:3000 [rotas]
//   rotas: separadas por vírgula; padrão, todas as do site. "/minha-lista+itens" é /minha-lista com uma lista fictícia
//   já guardada no localStorage (os três fundos cobertos e uma companhia inventada), para o axe ver os painéis e não só
//   o estado vazio. Sem Chromium, NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox usa o Firefox (WebDriver BiDi).
import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import puppeteer from 'puppeteer-core';

const require = createRequire(import.meta.url);
const axe = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8');
const [base = 'http://127.0.0.1:3000', lista] = process.argv.slice(2);
const ROTAS = lista ? lista.split(',') : ['/', '/devedores', '/devedor/hohl', '/divergencias', '/carteira', '/historico',
  '/lookthrough', '/comparador', '/risco', '/minha-lista', '/minha-lista+itens', '/sobre', '/en/about', '/pagina-que-nao-existe'];
// Companhias: a lista e, do recorte de teste, a de maior ativo total no plano de empresas e no de instituição financeira.
if (!lista) ROTAS.push('/companhias', '/companhias/33000167000101', '/companhias/60746948000112');
const LISTA_FICTICIA = JSON.stringify({ versao: 1, itens: [
  { tipo: 'fundo', cnpj: '42479593000160', rotulo: 'RURA11' }, { tipo: 'fundo', cnpj: '41745701000137', rotulo: 'KNCA11' },
  { tipo: 'fundo', cnpj: '43741189000186', rotulo: 'XPAG11' },
  { tipo: 'companhia', cnpj: 'FICT1C1A000155', rotulo: 'Companhia Fictícia S.A.' }] });
const TELAS = [['computador', 1366, 900, false], ['celular', 390, 844, true]];
const TAGS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'];

const firefox = process.env.NAVEGADOR === 'firefox';
const navegador = await puppeteer.launch({ browser: firefox ? 'firefox' : 'chrome',
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium-browser', args: firefox ? [] : ['--no-sandbox', '--disable-gpu'] });
let graves = 0;
try {
  for (const rota of ROTAS) {
    for (const [tela, largura, altura, movel] of TELAS) {
      const pagina = await navegador.newPage();
      await pagina.setViewport({ width: largura, height: altura, isMobile: movel });
      if (rota.endsWith('+itens')) await pagina.evaluateOnNewDocument(v => localStorage.setItem('deolho-fundo:minha-lista', v), LISTA_FICTICIA);
      await pagina.goto(base + rota.replace(/\+itens$/, ''), { waitUntil: 'networkidle0' });
      // a lista só existe no navegador: espera o componente ler o localStorage antes do axe
      if (rota.startsWith('/minha-lista')) await pagina.waitForSelector('[data-lista=pronta]');
      await pagina.addScriptTag({ content: axe });
      const violacoes = await pagina.evaluate(async tags => (await window.axe.run(document,
        { runOnly: { type: 'tag', values: tags } })).violations
        .map(v => ({ id: v.id, impacto: v.impact, alvos: v.nodes.map(n => n.target.join(' ')) })), TAGS);
      const serias = violacoes.filter(v => v.impacto === 'serious' || v.impacto === 'critical');
      graves += serias.length;
      console.log(`${rota} (${tela}): ${violacoes.length ? violacoes.map(v => `${v.id} [${v.impacto}] ×${v.alvos.length}`).join('; ') : 'sem violações'}`);
      for (const v of serias) console.log('  ' + v.id + ': ' + v.alvos.slice(0, 5).join(' | '));
      await pagina.close();
    }
  }
} finally {
  await navegador.close();
}
if (graves) { console.error(graves + ' violação(ões) séria(s) ou crítica(s).'); process.exit(1); }
