// Regras de leitura no navegador (docs/ROTEIRO-leitura.md, Etapas 1, 2, 4 e 8), no computador (1366 px) e no celular
// (375 × 812), contra o site rodando com a API de amostras, como o axe. Falha (código 1) se:
// - em qualquer rota, uma sigla ou termo do glossário (app/glossario.mjs, a mesma função do teste) aparece sem
//   explicação na primeira vez, com os <details> fechados ou abertos (Etapas 2 e 8);
// - em qualquer rota, uma frase do texto corrido (p, li, dd, figcaption, summary) passa de 30 palavras (Etapa 4).
//   Texto que vem pronto da API (marcado com data-origem="api", como as notas da conciliação e o fato relevante
//   citado) não conta: é do documento ou do backend, não da página;
// - na home, o resumo da nota da auditoria não está à vista, ou a nota não começa recolhida;
// - na home, no celular, o gráfico principal não começa na primeira tela.
// Também imprime as medidas da home (altura da página, topo do gráfico, altura da nota, largura da barra de âncoras)
// e, por rota, o número de frases, a média de palavras por frase e a maior frase.
//
// Uso (da pasta frontend/): CHROME_PATH=/usr/bin/google-chrome node scripts/leitura.mjs http://127.0.0.1:3000 [rotas]
//   rotas: separadas por vírgula; padrão, todas as abaixo. Sem Chromium: NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox.
import puppeteer from 'puppeteer-core';
import { CONFERIDOS, siglasSemExplicacao } from '../app/glossario.mjs';
import { LIMITE_PALAVRAS, frases, palavras } from '../app/frases.mjs';

const [base = 'http://127.0.0.1:3000', lista] = process.argv.slice(2);
const TELAS = [['computador', 1366, 900, false], ['celular', 375, 812, true]];
// As rotas do axe com texto em português; /en/about só entra na regra das frases.
const ROTAS = lista ? lista.split(',') : ['/', '/devedores', '/devedor/hohl', '/divergencias', '/carteira', '/historico',
  '/lookthrough', '/comparador', '/risco', '/credito', '/credito/CRA022007KK', '/minha-lista', '/sobre', '/en/about',
  '/companhias', '/companhias/33000167000101', '/companhias/60746948000112'];
const firefox = process.env.NAVEGADOR === 'firefox';
const navegador = await puppeteer.launch({ browser: firefox ? 'firefox' : 'chrome',
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium-browser', args: firefox ? [] : ['--no-sandbox', '--disable-gpu'] });

// Texto conferido pela regra das siglas e termos: o main inteiro (títulos, texto, tabelas, legendas), menos as linhas de
// data e de fonte, que são metadado repetido em todo bloco no mesmo formato ("Fonte: Relatório Gerencial 10/2026
// (Fundos.NET, documento N) · Competência: 10/2026 · Coletado em…"; "Competência 10/2026 · % do PL…"). O termo é
// conferido no texto corrido em volta, e o glossário de /sobre explica cada um.
export const METADADO = '.linha-fonte, .data-base, .gf-cab';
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

let falhas = 0;
const falhar = msg => { falhas++; console.log('FALHA ' + msg); };

async function home(pagina, tela, altura, movel) {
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
}

try {
  for (const rota of ROTAS) {
    const ingles = rota.startsWith('/en/');
    for (const [tela, largura, altura, movel] of TELAS) {
      const pagina = await navegador.newPage();
      await pagina.setViewport({ width: largura, height: altura, isMobile: movel });
      await pagina.goto(base + rota, { waitUntil: 'networkidle0' });
      if (rota === '/') await home(pagina, tela, altura, movel);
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
