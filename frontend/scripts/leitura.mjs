// Regras de leitura da home no navegador (docs/ROTEIRO-leitura.md, Etapa 1), no computador (1366 px) e no celular
// (375 × 812), contra o site rodando com a API de amostras, como o axe. Falha (código 1) se:
// - alguma sigla da home aparece sem explicação na primeira vez, com os <details> fechados ou abertos
//   (app/glossario.mjs, a mesma função do teste);
// - o resumo da nota da auditoria não está à vista, ou a nota não começa recolhida;
// - no celular, o gráfico principal não começa na primeira tela;
// - navegação (docs/ROTEIRO-leitura.md, seção 7; docs/design/sistema.md, "Navegação"): no celular, o cabeçalho passa
//   de 64 px ou não é uma linha só; "Menu" (celular), "Mais" (computador) e "Nesta página" (celular) não abrem com
//   aria-expanded, não mostram a lista inteira, ou o Escape não fecha e devolve o foco ao botão; no computador, o índice
//   lateral não fica à vista abaixo da faixa ao rolar ou não marca a seção em leitura (aria-current="location");
//   a página rola na horizontal.
// Também imprime as medidas (altura da página, topo do conteúdo e do gráfico, altura da nota, altura do cabeçalho,
// paradas de Tab antes do conteúdo) e, só como relatório para a Etapa 2, as siglas sem explicação nas outras rotas.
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
const esperar = ms => new Promise(r => setTimeout(r, ms));

// Paradas de Tab antes do conteúdo: o pular, a marca, a navegação do site e o índice "Nesta página".
async function paradasAntesDoConteudo(pagina) {
  for (let i = 0; i < 60; i++) {
    await pagina.keyboard.press('Tab');
    const fora = await pagina.evaluate(() => !document.activeElement.closest('.skip, header, nav.nesta-pagina'));
    if (fora) return i;
  }
  return null;
}

// Abre o painel pelo teclado (Enter no botão), confere aria-expanded e os links à vista, fecha com Escape e confere o
// foco de volta no botão. Devolve a lista de problemas.
async function conferirPainel(pagina, seletor, links) {
  const problemas = [];
  const estado = () => pagina.evaluate(s => {
    const b = document.querySelector(s + ' > .revelar-botao');
    const painel = b && document.getElementById(b.getAttribute('aria-controls'));
    return { botao: !!b && b.tagName === 'BUTTON' && b.getBoundingClientRect().height > 0, expandido: b?.getAttribute('aria-expanded'),
      links: painel ? [...painel.querySelectorAll('a')].filter(a => a.getBoundingClientRect().height > 0).length : 0,
      foco: document.activeElement === b };
  }, seletor);
  const antes = await estado();
  if (!antes.botao) return [`${seletor}: sem botão à vista depois do JavaScript`];
  if (antes.expandido !== 'false' || antes.links) problemas.push(`${seletor}: não começa fechado`);
  await pagina.focus(seletor + ' > .revelar-botao');
  await pagina.keyboard.press('Enter');
  await esperar(100);
  const aberto = await estado();
  if (aberto.expandido !== 'true') problemas.push(`${seletor}: aria-expanded não vira true`);
  if (aberto.links !== links) problemas.push(`${seletor}: ${aberto.links} links à vista, esperado ${links}`);
  await pagina.keyboard.press('Escape');
  await esperar(100);
  const fechado = await estado();
  if (fechado.expandido !== 'false' || fechado.links) problemas.push(`${seletor}: Escape não fecha`);
  if (!fechado.foco) problemas.push(`${seletor}: depois do Escape o foco não volta ao botão`);
  return problemas;
}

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
      const main = document.querySelector('main');
      return {
        cabecalho: Math.round(document.querySelector('header.topo').getBoundingClientRect().height),
        conteudo: Math.round(main.getBoundingClientRect().top + scrollY),
        largura: document.documentElement.scrollWidth,
        altura: document.documentElement.scrollHeight,
        grafico: grafico ? Math.round(grafico.getBoundingClientRect().top + scrollY) : null,
        nota: nota ? Math.round(nota.getBoundingClientRect().height) : null,
        resumo: visivel(document.querySelector('#auditoria .nota-resumo')),
        recolhida: !!document.querySelector('#auditoria details') && !document.querySelector('#auditoria details[open]'),
      };
    });
    const secoes = await pagina.$$eval('nav.nesta-pagina-lateral a, .nesta-pagina-lateral a', l => l.length);
    console.log(`/ (${tela}): altura ${m.altura} px; cabeçalho ${m.cabecalho} px; topo do conteúdo ${m.conteudo} px; `
      + `topo do gráfico ${m.grafico} px; nota da auditoria ${m.nota} px`);
    if (m.largura > largura) falhar(`/ (${tela}): a página rola na horizontal (${m.largura} px)`);
    if (movel && m.cabecalho > 64) falhar(`/ (${tela}): cabeçalho de ${m.cabecalho} px, acima de 64 px`);
    if (!movel && m.cabecalho > 48) falhar(`/ (${tela}): cabeçalho de ${m.cabecalho} px: a navegação não está numa linha só`);
    const paineis = movel ? [['.menu-celular', 9], ['.nesta-pagina-celular', secoes]] : [['.menu-mais', 4]];
    for (const [seletor, links] of paineis) for (const p of await conferirPainel(pagina, seletor, links)) falhar(`/ (${tela}): ${p}`);
    if (!movel) {
      // índice lateral: à vista, logo abaixo da faixa, com a seção em leitura marcada depois de rolar até ela
      await pagina.evaluate(() => { document.documentElement.style.scrollBehavior = 'auto'; document.querySelector('#divergencias').scrollIntoView(); });
      await esperar(300);
      const ind = await pagina.evaluate(() => {
        const n = document.querySelector('nav.nesta-pagina');
        const r = n.getBoundingClientRect();
        return { topo: Math.round(r.top), faixa: Math.round(document.querySelector('header.topo').getBoundingClientRect().bottom),
          visivel: r.height > 0 && r.bottom > 0, atual: n.querySelector('.nesta-pagina-lateral a[aria-current="location"]')?.getAttribute('href') };
      });
      console.log(`/ (${tela}): índice lateral a ${ind.topo} px do topo (faixa até ${ind.faixa} px); seção marcada ${ind.atual}`);
      if (!ind.visivel || ind.topo < ind.faixa) falhar(`/ (${tela}): o índice lateral não fica à vista abaixo da faixa ao rolar`);
      if (ind.atual !== '#divergencias') falhar(`/ (${tela}): o índice não marca a seção em leitura (${ind.atual})`);
    }
    await pagina.goto(base + '/', { waitUntil: 'networkidle0' });
    console.log(`/ (${tela}): ${await paradasAntesDoConteudo(pagina)} paradas de Tab antes do conteúdo`);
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
