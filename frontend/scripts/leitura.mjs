// Regras de leitura da home no navegador (docs/ROTEIRO-leitura.md, Etapa 1), no computador (1366 px) e no celular
// (375 × 812), contra o site rodando com a API de amostras, como o axe. Falha (código 1) se:
// - alguma sigla da home aparece sem explicação na primeira vez, com os <details> fechados ou abertos
//   (app/glossario.mjs, a mesma função do teste);
// - o resumo da nota da auditoria não está à vista, ou a nota não começa recolhida;
// - no celular, o gráfico principal não começa na primeira tela.
// Também imprime as medidas (altura da página, topo do gráfico, altura da nota, largura da barra de âncoras) e, só
// como relatório para a Etapa 2, as siglas sem explicação nas outras rotas.
//
// Uso (da pasta frontend/): CHROME_PATH=/usr/bin/google-chrome node scripts/leitura.mjs http://127.0.0.1:3000
//   Sem Chromium: NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox.
import puppeteer from 'puppeteer-core';
import { SIGLAS, SIGLAS_DA_HOME, siglasSemExplicacao } from '../app/glossario.mjs';

const [base = 'http://127.0.0.1:3000'] = process.argv.slice(2);
const TELAS = [['computador', 1366, 900, false], ['celular', 375, 812, true]];
const OUTRAS = ['/devedores', '/divergencias', '/carteira', '/lookthrough', '/comparador', '/companhias', '/credito/CRA022007KK',
  '/risco', '/sobre'];
const firefox = process.env.NAVEGADOR === 'firefox';
const navegador = await puppeteer.launch({ browser: firefox ? 'firefox' : 'chrome',
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium-browser', args: firefox ? [] : ['--no-sandbox', '--disable-gpu'] });

const textoDaPagina = pagina => pagina.evaluate(() => document.querySelector('main').innerText);
const abrirTudo = pagina => pagina.evaluate(() => document.querySelectorAll('main details').forEach(d => { d.open = true; }));

let falhas = 0;
const falhar = msg => { falhas++; console.log('FALHA ' + msg); };
try {
  for (const [tela, largura, altura, movel] of TELAS) {
    const pagina = await navegador.newPage();
    await pagina.setViewport({ width: largura, height: altura, isMobile: movel });
    await pagina.goto(base + '/', { waitUntil: 'networkidle0' });
    const m = await pagina.evaluate(() => {
      const visivel = e => !!e && e.getBoundingClientRect().height > 0;
      const grafico = [...document.querySelectorAll('main svg[role="img"]')].find(visivel);
      const nota = document.querySelector('#auditoria');
      const ul = document.querySelector('nav.ancoras ul');
      return {
        altura: document.documentElement.scrollHeight,
        grafico: grafico ? Math.round(grafico.getBoundingClientRect().top + scrollY) : null,
        nota: nota ? Math.round(nota.getBoundingClientRect().height) : null,
        resumo: visivel(document.querySelector('#auditoria .nota-resumo')),
        recolhida: !!document.querySelector('#auditoria details') && !document.querySelector('#auditoria details[open]'),
        barra: ul ? ul.scrollWidth : null,
      };
    });
    console.log(`/ (${tela}): altura ${m.altura} px; topo do gráfico ${m.grafico} px; nota da auditoria ${m.nota} px; `
      + `barra de âncoras ${m.barra} px`);
    if (!m.resumo) falhar(`/ (${tela}): o resumo da nota da auditoria não está à vista`);
    if (!m.recolhida) falhar(`/ (${tela}): a nota da auditoria não começa recolhida`);
    if (movel && !(m.grafico !== null && m.grafico < altura)) falhar(`/ (${tela}): o gráfico principal não começa na primeira tela`);
    for (const estado of ['fechados', 'abertos']) {
      if (estado === 'abertos') await abrirTudo(pagina);
      for (const f of siglasSemExplicacao(await textoDaPagina(pagina), SIGLAS_DA_HOME))
        falhar(`/ (${tela}, <details> ${estado}): ${f.sigla} sem explicação na primeira vez: "…${f.trecho}…"`);
    }
    await pagina.close();
  }
  // Etapa 2: só relatório, sem falhar
  const todas = Object.keys(SIGLAS);
  for (const rota of OUTRAS) {
    const pagina = await navegador.newPage();
    await pagina.setViewport({ width: 1366, height: 900 });
    await pagina.goto(base + rota, { waitUntil: 'networkidle0' });
    await abrirTudo(pagina);
    const faltando = siglasSemExplicacao(await textoDaPagina(pagina), todas).map(f => f.sigla);
    console.log(`${rota}: ${faltando.length ? 'siglas sem explicação na primeira vez: ' + faltando.join(', ') : 'siglas explicadas'}`);
    await pagina.close();
  }
} finally {
  await navegador.close();
}
console.log(falhas ? `${falhas} falha(s) de leitura na home` : 'Regras de leitura da home: ok');
process.exit(falhas ? 1 : 0);
