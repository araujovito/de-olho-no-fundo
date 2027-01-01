// axe-core nas rotas do site rodando, em computador (1366 px) e celular (390 px), com o Chromium do sistema. Falha
// (código 1) se houver violação séria ou crítica; as moderadas e menores são listadas sem falhar. Regras: WCAG 2.0,
// 2.1 e 2.2 níveis A e AA, mais as boas práticas do axe.
//
// Também falha se uma rota com dado mostrar aviso de erro de consulta ("Não foi possível consultar…", API não
// configurada, carteira indisponível) ou não tiver as figuras esperadas: com a API de amostras, todas as consultas
// respondem, e um aviso desses quer dizer que a amostra saiu do formato que a página valida e o axe deixou de ver os
// gráficos (foi o que aconteceu com /, /devedores, /divergencias e /lookthrough até dezembro de 2026).
//
// Uso (da pasta frontend/): CHROME_PATH=/usr/bin/google-chrome node scripts/axe.mjs http://127.0.0.1:3000 [rotas]
//   rotas: separadas por vírgula; padrão, todas as do site. "/minha-lista+itens" é /minha-lista com uma lista fictícia
//   já guardada no localStorage (os três fundos cobertos e uma companhia do recorte de teste), para o axe ver os painéis e não só
//   o estado vazio. Sem Chromium, NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox usa o Firefox (WebDriver BiDi).
import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import puppeteer from 'puppeteer-core';

const require = createRequire(import.meta.url);
const axe = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8');
const [base = 'http://127.0.0.1:3000', lista] = process.argv.slice(2);
const ROTAS = lista ? lista.split(',') : ['/', '/devedores', '/devedor/hohl', '/devedor/dacalda', '/devedor/copagri', '/devedor/agronorte', '/divergencias', '/carteira', '/historico',
  '/lookthrough', '/comparador', '/risco', '/credito', '/credito/CRA022007KK', '/minha-lista', '/minha-lista+itens', '/sobre', '/en/about', '/pagina-que-nao-existe'];
// Companhias: a lista e, do recorte de teste, a de maior ativo total no plano de empresas e no de instituição financeira.
if (!lista) ROTAS.push('/fundos-papel', '/fundos-papel/devedores-declarados', '/fundos-papel/devedores-declarados?periodo=2026-11&codigo=26C4369733', '/fundos-papel/devedores-declarados?periodo=2026-10&codigo=23H1250138', '/fundos-papel/inventario?codigo=23H1250138', '/fundos-papel/inventario?codigo=AAAAAAAAAA', '/fundos-papel/inventario?ticker=MCCI11&codigo=23L1538459', '/fundos-papel/inventario?ticker=IRIM11&codigo=26G3705653', '/fundos-papel/raio-x', '/fundos-papel/raio-x?codigo=19E0322333', '/fundos-papel/raio-x?codigo=26E4046156', '/fundos-papel/ranking', '/atualizacao-fontes', '/fundos-papel/KNCR11', '/fundos-papel/KNCR11/rastreio', '/fundos-papel/KNCR11/rastreio?codigo=19E0322333', '/fundos-papel/KNSC11', '/fundos-papel/MXRF11', '/fundos-papel/FICT11', '/fundos-papel/HCTR11',
  '/fundos-papel/comparar', '/fundos-papel/comparar?fundos=KNCR11,MXRF11,KNSC11,FICT11', '/fundos-papel/comparar?fundos=HCTR11,KNCR11,MXRF11&data=2026-06-30&mes=2026-09', '/companhias', '/companhias/33000167000101', '/companhias/60746948000112');
const LISTA_FICTICIA = JSON.stringify({ versao: 1, itens: [
  { tipo: 'fundo', cnpj: '42479593000160', rotulo: 'RURA11' }, { tipo: 'fundo', cnpj: '41745701000137', rotulo: 'KNCA11' },
  { tipo: 'fundo', cnpj: '43741189000186', rotulo: 'XPAG11' },
  // companhia: a de maior ativo total do plano de empresas no recorte de teste da CVM (critério de docs/companhias.md)
  { tipo: 'companhia', cnpj: '33000167000101', rotulo: 'PETRÓLEO BRASILEIRO S.A. - PETROBRAS' }] });
// Figuras (svg role="img") que cada rota precisa ter com a API de amostras, em cada tela. Rota fora da lista: só o
// teste de aviso de erro.
const FIGURAS = { '/': 5, '/devedores': 10, '/devedor/hohl': 1, '/divergencias': 1, '/historico': 1, '/lookthrough': 1,
  '/comparador': 1, '/risco': 1,
  // comparador de FIIs de papel com quatro fundos: 4 figuras, cada uma em versão larga e compacta
  '/fundos-papel/comparar?fundos=KNCR11,MXRF11,KNSC11,FICT11': 8 };
const ERRO_DE_CONSULTA = /Não foi possível consultar|não está configurada aqui|não está disponível nesta conexão|Nenhuma CDA vigente/;
const TELAS = [['computador', 1366, 900, false], ['celular', 390, 844, true]];
const TAGS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'];

const firefox = process.env.NAVEGADOR === 'firefox';
const navegador = await puppeteer.launch({ browser: firefox ? 'firefox' : 'chrome',
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium-browser', args: firefox ? [] : ['--no-sandbox', '--disable-gpu'] });
let graves = 0, semDado = 0;
try {
  for (const rota of ROTAS) {
    for (const [tela, largura, altura, movel] of TELAS) {
      const pagina = await navegador.newPage();
      await pagina.setViewport({ width: largura, height: altura, isMobile: movel });
      if (rota.endsWith('+itens')) await pagina.evaluateOnNewDocument(v => localStorage.setItem('deolho-fundo:minha-lista', v), LISTA_FICTICIA);
      await pagina.goto(base + rota.replace(/\+itens$/, ''), { waitUntil: 'networkidle0' });
      // a lista só existe no navegador: espera o componente ler o localStorage antes do axe
      if (rota.startsWith('/minha-lista')) await pagina.waitForSelector('[data-lista=pronta]');
      if (rota !== '/pagina-que-nao-existe') {
        const { avisos, figuras } = await pagina.evaluate(() => ({
          avisos: [...document.querySelectorAll('.aviso')].map(a => a.textContent.trim()),
          figuras: document.querySelectorAll('svg[role="img"]').length }));
        const erros = avisos.filter(a => ERRO_DE_CONSULTA.test(a));
        const minimo = FIGURAS[rota.replace(/\+itens$/, '')] ?? 0;
        if (erros.length || figuras < minimo) {
          semDado++;
          console.log(`${rota} (${tela}): sem dado da API de amostras: ${figuras} figura(s), mínimo ${minimo}`
            + (erros.length ? '; avisos: ' + erros.map(e => '"' + e.slice(0, 90) + '"').join('; ') : ''));
        }
      }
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
if (semDado) console.error(semDado + ' página(s) sem o dado da API de amostras (aviso de erro ou figura faltando).');
if (graves) console.error(graves + ' violação(ões) séria(s) ou crítica(s).');
if (graves || semDado) process.exit(1);
