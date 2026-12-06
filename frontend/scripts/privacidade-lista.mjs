// Regra 9 no navegador de verdade, contra o build de produção: marcar itens na ficha e no comparador (com o mouse e
// pelo teclado), abrir /minha-lista, tirar um item e apagar tudo, registrando toda requisição que a página faz e toda
// chamada a fetch e sendBeacon. Falha (código 1) se a lista (CNPJ, código do item, chave ou conteúdo do localStorage)
// aparecer em URL, corpo ou cabeçalho de requisição, se a URL mudar com as ações ou se surgir cookie.
// Os itens marcados são os fundos que o site cobre, sem relação com a carteira de ninguém.
//
// Uso (da pasta frontend/): CHROME_PATH=/usr/bin/google-chrome node scripts/privacidade-lista.mjs http://127.0.0.1:3000
//   Sem Chromium: NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox.
import puppeteer from 'puppeteer-core';
import { CHAVE, FUNDOS_COBERTOS } from '../app/minha-lista.mjs';
import { cnpjFormatado } from '../app/lookthrough.mjs';

const [base = 'http://127.0.0.1:3000'] = process.argv.slice(2);
const firefox = process.env.NAVEGADOR === 'firefox';
const navegador = await puppeteer.launch({ browser: firefox ? 'firefox' : 'chrome',
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium-browser', args: firefox ? [] : ['--no-sandbox', '--disable-gpu'] });

const falhas = [];
const conferir = (ok, msg) => { if (!ok) falhas.push(msg); console.log((ok ? 'ok   ' : 'FALHA ') + msg); };
const requisicoes = [];
const [RURA, KNCA, XPAG] = FUNDOS_COBERTOS;
const marcados = [RURA, KNCA, XPAG];
// O que denunciaria a lista numa requisição. Os códigos (RURA11...) não entram: o nome do fundo aparece nas rotas
// públicas do site; o que não pode aparecer é o conteúdo guardado.
const sinais = [CHAVE, encodeURIComponent(CHAVE), ...marcados.flatMap(f => [f.cnpj, cnpjFormatado(f.cnpj),
  encodeURIComponent(cnpjFormatado(f.cnpj))]), '"itens"', '%22itens%22'];

try {
  const pagina = await navegador.newPage();
  // O Firefox (BiDi) não expõe o corpo da requisição; ali os corpos são vistos pelo registro de fetch/sendBeacon abaixo
  const corpo = r => { try { return r.postData() ?? ''; } catch { return ''; } };
  pagina.on('request', r => requisicoes.push({ url: r.url(), metodo: r.method(), corpo: corpo(r),
    cabecalhos: JSON.stringify(r.headers()) }));
  // registra no próprio documento qualquer chamada de saída feita por script
  await pagina.evaluateOnNewDocument(() => {
    window.__saidas = [];
    const f = window.fetch;
    window.fetch = (...a) => { window.__saidas.push(['fetch', String(a[0]), String(a[1]?.body ?? '')]); return f(...a); };
    const b = navigator.sendBeacon?.bind(navigator);
    if (b) navigator.sendBeacon = (u, d) => { window.__saidas.push(['beacon', String(u), String(d ?? '')]); return b(u, d); };
  });
  const saidas = async () => pagina.evaluate(() => window.__saidas);
  const pressionado = async seletor => pagina.$eval(seletor, b => b.getAttribute('aria-pressed'));
  const botao = f => `button[aria-describedby="lista-${f.cnpj}"]`;
  const semMudarUrl = async (rotulo, acao) => {
    const antes = pagina.url();
    await acao();
    conferir(pagina.url() === antes, `${rotulo}: a URL não muda (${pagina.url()})`);
  };
  const todasSaidas = [];

  // 1. Ficha: marca o RURA11 com o mouse
  await pagina.goto(base + '/', { waitUntil: 'networkidle0' });
  await pagina.waitForFunction(s => document.querySelector(s)?.getAttribute('aria-pressed') === 'false', {}, botao(RURA));
  await semMudarUrl('marcar na ficha', async () => {
    await pagina.click(botao(RURA));
    await pagina.waitForFunction(s => document.querySelector(s).getAttribute('aria-pressed') === 'true', {}, botao(RURA));
  });
  conferir(await pressionado(botao(RURA)) === 'true', 'RURA11 marcado (aria-pressed=true)');
  todasSaidas.push(...await saidas());

  // 2. Comparador: KNCA11 pelo teclado (foco + Enter) e XPAG11 pelo teclado (foco + Espaço)
  await pagina.goto(base + '/comparador', { waitUntil: 'networkidle0' });
  await pagina.waitForFunction(s => document.querySelector(s)?.getAttribute('aria-pressed') === 'true', {}, botao(RURA));
  await semMudarUrl('marcar no comparador pelo teclado', async () => {
    await pagina.focus(botao(KNCA)); await pagina.keyboard.press('Enter');
    await pagina.focus(botao(XPAG)); await pagina.keyboard.press(' ');
    await pagina.waitForFunction(s => document.querySelector(s).getAttribute('aria-pressed') === 'true', {}, botao(XPAG));
  });
  conferir(await pressionado(botao(KNCA)) === 'true' && await pressionado(botao(XPAG)) === 'true', 'KNCA11 e XPAG11 marcados pelo teclado');
  todasSaidas.push(...await saidas());

  // 3. Minha lista: os três aparecem; tira um; apaga tudo
  await pagina.goto(base + '/minha-lista', { waitUntil: 'networkidle0' });
  await pagina.waitForSelector('[data-lista=pronta]');
  const titulos = await pagina.$$eval('.item-lista h3', hs => hs.map(h => h.textContent));
  conferir(marcados.every(f => titulos.some(t => t.startsWith(f.rotulo))), 'a página lista os três: ' + titulos.join(' | '));
  const clicarTexto = texto => pagina.$$eval('button', (bs, t) => bs.find(b => b.textContent.trim() === t)?.click(), texto);
  await semMudarUrl('tirar um item', async () => {
    await clicarTexto('Tirar KNCA11 da lista');
    await pagina.waitForFunction(() => document.querySelectorAll('.item-lista').length === 2);
  });
  await semMudarUrl('apagar tudo', async () => {
    await clicarTexto('Apagar tudo');
    await pagina.waitForFunction(() => [...document.querySelectorAll('button')].some(b => b.textContent.trim() === 'Confirmar: apagar tudo'));
    await clicarTexto('Confirmar: apagar tudo');
    await pagina.waitForFunction(() => document.querySelectorAll('.item-lista').length === 0);
  });
  conferir(await pagina.evaluate(k => localStorage.getItem(k), CHAVE) === null, 'apagar tudo remove a chave do localStorage');
  conferir((await pagina.$eval('[data-lista=pronta]', s => s.textContent)).includes('Sua lista está vazia'), 'estado vazio aparece');
  todasSaidas.push(...await saidas());
  conferir(await pagina.evaluate(() => document.cookie) === '', 'nenhum cookie no site');

  // 4. Nada da lista em requisição nenhuma
  const vazou = requisicoes.filter(r => sinais.some(s => (r.url + ' ' + r.corpo + ' ' + r.cabecalhos).includes(s)));
  conferir(vazou.length === 0, `nenhuma das ${requisicoes.length} requisições leva a lista` +
    (vazou.length ? ': ' + vazou.map(r => r.metodo + ' ' + r.url).join(', ') : ''));
  const saidaComLista = todasSaidas.filter(s => sinais.some(x => s.join(' ').includes(x)));
  conferir(saidaComLista.length === 0, `nenhuma chamada de fetch/sendBeacon leva a lista (${todasSaidas.length} chamadas no total)`);
  conferir(requisicoes.every(r => r.metodo === 'GET'), 'só GET: nenhum envio de formulário ou POST');
} finally {
  await navegador.close();
}
if (falhas.length) { console.error(falhas.length + ' falha(s) de privacidade da lista.'); process.exit(1); }
