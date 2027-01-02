// Regras de leitura no navegador (docs/ROTEIRO-leitura.md, Etapas 1, 2, 4 e 8), no computador (1366 px) e no celular
// (375 × 812), contra o site rodando com a API de amostras, como o axe. Falha (código 1) se:
// - em qualquer rota, uma sigla ou termo do glossário (app/glossario.mjs, a mesma função do teste) aparece sem
//   explicação na primeira vez, com os <details> fechados ou abertos (Etapas 2 e 8);
// - em qualquer rota, uma frase do texto corrido (p, li, dd, figcaption, summary) passa de 30 palavras (Etapa 4).
//   Texto que vem pronto da API (marcado com data-origem="api", como as notas da conciliação e o fato relevante
//   citado) não conta: é do documento ou do backend, não da página;
// - na home, o resumo da nota da auditoria não está à vista, ou a nota não começa recolhida;
// - na home, no celular, o gráfico principal não começa na primeira tela;
// - navegação, na home (docs/ROTEIRO-leitura.md, seção 7; docs/design/sistema.md, "Navegação"): no celular, o
//   cabeçalho passa de 64 px ou não é uma linha só; "Menu" (celular), "Mais" (computador) e "Nesta página" (celular)
//   não abrem com aria-expanded, não mostram a lista inteira, ou o Escape não fecha e devolve o foco ao botão; no
//   computador, o índice lateral não fica à vista abaixo da faixa ao rolar ou não marca a seção em leitura
//   (aria-current="location"); a página rola na horizontal.
// Também imprime as medidas da home (altura da página, topo do conteúdo e do gráfico, altura da nota, altura do
// cabeçalho, paradas de Tab antes do conteúdo) e, por rota, o número de frases, a média de palavras e a maior frase.
//
// Uso (da pasta frontend/): CHROME_PATH=/usr/bin/google-chrome node scripts/leitura.mjs http://127.0.0.1:3000 [rotas]
//   rotas: separadas por vírgula; padrão, todas as abaixo. Sem Chromium: NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox.
import puppeteer from 'puppeteer-core';
import { CONFERIDOS, siglasSemExplicacao } from '../app/glossario.mjs';
import { LIMITE_PALAVRAS, frases, palavras } from '../app/frases.mjs';
import { PAGINAS, todasAsPaginas } from '../app/navegacao.mjs';

const [base = 'http://127.0.0.1:3000', lista] = process.argv.slice(2);
const TELAS = [['computador', 1366, 900, false], ['celular', 375, 812, true]];
// As rotas do axe com texto em português; /en/about só entra na regra das frases.
const ROTAS = lista ? lista.split(',') : ['/', '/devedores', '/devedor/hohl', '/divergencias', '/carteira', '/historico',
  '/lookthrough', '/comparador', '/risco', '/credito', '/credito/CRA022007KK', '/minha-lista', '/sobre', '/en/about',
  '/companhias', '/companhias/33000167000101', '/companhias/60746948000112',
  '/fundos-papel', '/fundos-papel/devedores-declarados', '/fundos-papel/devedores-declarados?periodo=2026-11&codigo=26C4369733', '/fundos-papel/devedores-declarados?periodo=2026-10&codigo=23H1250138', '/fundos-papel/inventario?codigo=23H1250138', '/fundos-papel/inventario?codigo=AAAAAAAAAA', '/fundos-papel/inventario?ticker=MCCI11&codigo=23L1538459', '/fundos-papel/inventario?ticker=IRIM11&codigo=26G3705653', '/fundos-papel/raio-x', '/fundos-papel/raio-x?codigo=19E0322333', '/fundos-papel/raio-x?codigo=26E4046156', '/fundos-papel/ranking', '/atualizacao-fontes', '/fundos-papel/KNCR11', '/fundos-papel/KNCR11/rastreio', '/fundos-papel/KNCR11/rastreio?codigo=19E0322333', '/fundos-papel/KNSC11', '/fundos-papel/MXRF11', '/fundos-papel/FICT11',
  // comparador de FIIs de papel: estado inicial e quatro fundos (um sem carteira e um fora do cadastro do frontend)
  '/fundos-papel/comparar', '/fundos-papel/comparar?fundos=KNCR11,MXRF11,KNSC11,FICT11', '/fundos-papel/comparar?fundos=HCTR11,KNCR11,MXRF11&data=2026-06-30&mes=2026-09'];
const firefox = process.env.NAVEGADOR === 'firefox';
const navegador = await puppeteer.launch({ browser: firefox ? 'firefox' : 'chrome',
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium-browser', args: firefox ? [] : ['--no-sandbox', '--disable-gpu'] });

// Texto conferido pela regra das siglas e termos: o main inteiro (títulos, texto, tabelas, legendas), menos as linhas de
// data e de fonte, que são metadado repetido em todo bloco no mesmo formato ("Fonte: Relatório Gerencial 10/2026
// (Fundos.NET, documento N) · Competência: 10/2026 · Coletado em…"; "Competência 10/2026 · % do PL…"). O termo é
// conferido no texto corrido em volta, e o glossário de /sobre explica cada um. A linha "Dados: CDA 09/2026 · …"
// (.datas-pagina, da Moldura) entra pela mesma razão: é a data das bases, igual em várias páginas, com a sigla em
// <abbr> que leva o nome oficial; a explicação de leigo vem na legenda logo abaixo do título.
export const METADADO = '.linha-fonte, .data-base, .gf-cab, .datas-pagina';
const textoDaPagina = pagina => pagina.evaluate(seletor => {
  const fora = [...document.querySelectorAll(`main :is(${seletor})`)].filter(e => e.style.display !== 'none');
  fora.forEach(e => { e.dataset.leituraDisplay = e.style.display; e.style.display = 'none'; });
  const texto = document.querySelector('main').innerText;
  fora.forEach(e => { e.style.display = e.dataset.leituraDisplay; delete e.dataset.leituraDisplay; });
  return texto;
}, METADADO);
const abrirTudo = pagina => pagina.evaluate(() => document.querySelectorAll('main details').forEach(d => { d.open = true; }));
// Blocos de texto corrido: os mais internos (um <li> com <p> dentro conta pelo <p>), sem o texto da API (o bloco que
// tem um trecho da API dentro conta pelo resto).
const blocosDeTexto = pagina => pagina.evaluate(() => {
  const sel = 'p, li, dd, figcaption, summary', api = '[data-origem="api"]';
  return [...document.querySelectorAll(`main :is(${sel})`)]
    .filter(e => !e.querySelector(sel) && !e.closest(api)).map(e => {
      if (!e.querySelector(api)) return e.innerText;
      const copia = e.cloneNode(true);
      copia.querySelectorAll(api).forEach(x => x.remove());
      return copia.textContent;
    });
});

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

// Medidas e regras só da home: nota da auditoria, gráfico na primeira tela, cabeçalho, painéis da navegação, índice
// lateral e paradas de Tab. Termina com a página recarregada, para as regras de texto lerem o estado inicial.
async function home(pagina, tela, largura, altura, movel) {
  const m = await pagina.evaluate(() => {
    const visivel = e => !!e && e.getBoundingClientRect().height > 0;
    const grafico = [...document.querySelectorAll('main svg[role="img"]')].find(visivel);
    const nota = document.querySelector('#auditoria');
    const main = document.querySelector('main');
    const atalho = main.querySelector('.calc-atalho');
    const editorial = main.querySelector('.navegacao-editorial');
    return {
      cabecalho: Math.round(document.querySelector('header.topo').getBoundingClientRect().height),
      conteudo: Math.round(main.getBoundingClientRect().top + scrollY),
      largura: document.documentElement.scrollWidth,
      altura: document.documentElement.scrollHeight,
      grafico: grafico ? Math.round(grafico.getBoundingClientRect().top + scrollY) : null,
      atalho: atalho && { topo: atalho.getBoundingClientRect().top, fim: atalho.getBoundingClientRect().bottom, altura: atalho.getBoundingClientRect().height },
      editorial: editorial ? Math.round(editorial.getBoundingClientRect().top + scrollY) : null,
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
  const paineis = movel ? [['.menu-celular', todasAsPaginas().length], ['.nesta-pagina-celular', secoes]] : [['.menu-mais', PAGINAS.pt.mais.length]];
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
  if (movel && !(m.atalho && m.atalho.topo >= 0 && m.atalho.fim <= altura && m.atalho.altura >= 44))
    falhar(`/ (${tela}): o atalho da calculadora precisa ficar visível na primeira tela e medir ao menos 44 px`);
  if (m.grafico !== null && !(m.editorial !== null && m.editorial > m.grafico))
    falhar(`/ (${tela}): os links editoriais secundários devem seguir o gráfico principal`);
  await pagina.goto(base + '/', { waitUntil: 'networkidle0' });
}

try {
  for (const rota of ROTAS) {
    const ingles = rota.startsWith('/en/');
    for (const [tela, largura, altura, movel] of TELAS) {
      const pagina = await navegador.newPage();
      await pagina.setViewport({ width: largura, height: altura, isMobile: movel });
      await pagina.goto(base + rota, { waitUntil: 'networkidle0' });
      if (rota === '/') await home(pagina, tela, largura, altura, movel);
      for (const estado of ['fechados', 'abertos']) {
        if (estado === 'abertos') await abrirTudo(pagina);
        if (ingles) continue;
        for (const f of siglasSemExplicacao(await textoDaPagina(pagina), CONFERIDOS))
          falhar(`${rota} (${tela}, <details> ${estado}): ${f.sigla} sem explicação na primeira vez: "…${f.trecho}…"`);
      }
      // Frases: com tudo aberto, uma vez por rota (o texto é o mesmo nas duas telas, só muda o que fica escondido).
      if (!movel) {
        const ns = [];
        for (const bloco of await blocosDeTexto(pagina)) for (const f of frases(bloco)) {
          const n = palavras(f);
          ns.push(n);
          if (n > LIMITE_PALAVRAS) falhar(`${rota}: frase de ${n} palavras (limite ${LIMITE_PALAVRAS}): "${f}"`);
        }
        const media = ns.length ? ns.reduce((a, b) => a + b, 0) / ns.length : 0;
        console.log(`${rota}: ${ns.length} frases, média ${media.toFixed(1)} palavras, maior ${Math.max(0, ...ns)}`);
      }
      await pagina.close();
    }
  }
} finally {
  await navegador.close();
}
console.log(falhas ? `${falhas} falha(s) de leitura` : 'Regras de leitura: ok');
process.exit(falhas ? 1 : 0);
