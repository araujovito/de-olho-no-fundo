// Teclado e leitor de tela no navegador, no computador (1366 × 900) e no celular (375 × 812), contra o site rodando
// com a API de amostras, como o axe. Não há leitor de tela aqui: o que se confere é a árvore de acessibilidade do
// Chromium (page.accessibility.snapshot), que é o que o leitor recebe. Falha (código 1) se, numa rota:
// - o primeiro Tab não cai no "pular para o conteúdo", ou o Enter nele não leva o foco ao <main>;
// - percorrendo a página com Tab, a ordem volta para cima (um elemento inteiro acima do anterior e não à direita
//   dele, que é a próxima coluna), fora a navegação do topo e o índice "Nesta página"; um elemento focado fica sem
//   contorno (outline ou box-shadow), fora da tela ou inteiro escondido (sob a faixa fixa ou outra coisa); ou um
//   elemento invisível recebe foco (opacidade 0, tamanho zero, recorte de só-leitor), fora o "pular";
// - um <summary> à vista não abre o <details> com Enter e com Espaço;
// - uma tabela que vira blocos no celular (z-blocos, as do Z em /, /devedores, /risco, /lookthrough, /devedor e as do
//   comparador de FIIs de papel, nas duas direções) deixa
//   de ser table/row/cell com columnheader (e rowheader, se tem th de linha) na árvore, ou uma célula leva no nome o
//   rótulo do CSS (content: "Fonte" / "" não deve ser lido: o cabeçalho da coluna já diz);
// - não há exatamente um h1, um título pula nível (h2 → h4) ou um título leva, no nome ou na leitura corrida, texto do
//   CSS que não está no HTML (a numeração das seções do Z, por exemplo);
// - duas regiões do mesmo papel têm o mesmo nome (landmark-unique do axe).
// Imprime, por rota, as paradas de Tab e os títulos h2 como chegam ao leitor.
//
// Exceção (só avisa, não falha), fora da direção Z: (1) no celular, o link de uma tabela do site padrão que rola de
// lado pode ficar inteiro sob a primeira coluna, fixa (th.fixa), quando o navegador rola a tabela até ele. Sob Z essas
// tabelas viram blocos e a regra vale inteira.
//
// Uso (da pasta frontend/): CHROME_PATH=/usr/bin/google-chrome node scripts/teclado.mjs http://127.0.0.1:3000 [rotas]
//   rotas: separadas por vírgula; padrão, as abaixo. Só Chromium (a árvore vem do CDP).
import puppeteer from 'puppeteer-core';

const [base = 'http://127.0.0.1:3000', lista] = process.argv.slice(2);
const ROTAS = lista ? lista.split(',') : ['/', '/devedores', '/risco', '/lookthrough', '/devedor/hohl', '/devedor/dacalda',
  '/credito/CRA022007KK', '/historico', '/divergencias', '/comparador', '/carteira',
  '/fundos-papel', '/atualizacao-fontes', '/fundos-papel/KNCR11', '/fundos-papel/KNSC11', '/fundos-papel/MXRF11', '/fundos-papel/FICT11',
  // comparador de FIIs de papel: estado inicial e quatro fundos (um sem carteira e um fora do cadastro do frontend)
  '/fundos-papel/comparar', '/fundos-papel/comparar?fundos=KNCR11,MXRF11,KNSC11,FICT11', '/fundos-papel/comparar?fundos=HCTR11,KNCR11,MXRF11&data=2026-06-30&mes=2026-09'];
const TELAS = [['computador', 1366, 900, false], ['celular', 375, 812, true]];
const TABELAS_EM_BLOCOS = ['.z-blocos', '.z-tabela-devedores', '.z-quebra', '.z-matriz', '[class*="z-risco-"]', '[class*="z-lt-"]',
  '.z-devedor-meses', '.comparar-tabela'].map(c => `table${c}, ${c} table`).join(', ');
const LIMITE_DE_TABS = 1500;
const navegador = await puppeteer.launch({ executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium-browser',
  args: ['--no-sandbox', '--disable-gpu'] });

let falhas = 0;
const falhar = msg => { falhas++; console.log('FALHA ' + msg); };
const esperar = ms => new Promise(r => setTimeout(r, ms));
const limpo = s => (s ?? '').replace(/\s+/g, ' ').trim();

// Estado do elemento em foco depois de um Tab. Medido no navegador: o Chromium já rolou a página até ele.
const focado = () => {
  const e = document.activeElement;
  if (!e || e === document.body) return null;
  // marca o elemento: quando o Tab volta a um já marcado, a página deu a volta
  const visto = e.hasAttribute('data-teclado');
  e.setAttribute('data-teclado', '');
  const r = e.getBoundingClientRect(), s = getComputedStyle(e);
  const classe = x => x.className && typeof x.className === 'string' ? '.' + x.className.trim().split(/\s+/).slice(0, 2).join('.') : '';
  const desc = e.tagName.toLowerCase() + (e.id ? '#' + e.id : '') + classe(e)
    + ` "${(e.textContent || e.getAttribute('aria-label') || '').replace(/\s+/g, ' ').trim().slice(0, 40)}"`;
  // invisível: opacidade 0 ou recorte de só-leitor no próprio elemento ou num ancestral (o thead escondido no celular)
  let opaco = true, soLeitor = false;
  for (let p = e; p && p.nodeType === 1; p = p.parentElement) {
    const a = getComputedStyle(p);
    if (a.opacity === '0') opaco = false;
    if (/rect\(0(px)?,? 0(px)?,? 0(px)?,? 0(px)?\)/.test(a.clip) || /inset\(50%\)/.test(a.clipPath)) soLeitor = true;
  }
  const contorno = (s.outlineStyle !== 'none' && parseFloat(s.outlineWidth) > 0) || (s.boxShadow && s.boxShadow !== 'none');
  // escondido: em alguma linha do elemento (um link quebrado em duas tem duas caixas), o meio e as duas pontas caem
  // noutro elemento, como a faixa fixa ou a coluna fixa de uma tabela que rola de lado. Coberto só em parte passa
  // (WCAG 2.4.11 pede que o foco não fique inteiro escondido).
  let coberto = null;
  const fora = (x, y) => {
    const h = document.elementFromPoint(x, y);
    return h && !e.contains(h) && !h.contains(e) ? h : null;
  };
  for (const c of e.getClientRects()) {
    const y = c.top + c.height / 2, xs = [c.left + 2, c.left + c.width / 2, c.right - 2];
    if (y < 0 || y >= innerHeight || !c.width || xs.some(x => x < 0 || x >= innerWidth)) continue;
    const h = xs.map(x => fora(x, y));
    if (h.every(Boolean)) { coberto = h[1].tagName.toLowerCase() + classe(h[1]); break; }
  }
  // posição no conteúdo, sem a rolagem da página nem a de uma tabela que rola de lado (a ordem é a do texto)
  let dx = 0, dy = 0; // o laço chega ao <html>, que leva a rolagem da página
  for (let p = e.parentElement; p; p = p.parentElement) { dx += p.scrollLeft; dy += p.scrollTop; }
  return { desc, visto, topo: r.top + dy, base: r.bottom + dy, esquerda: r.left + dx, direita: r.right + dx,
    largura: r.width, altura: r.height, opaco, soLeitor, contorno, coberto,
    foraDaTela: r.bottom <= 0 || r.top >= innerHeight || r.right <= 0 || r.left >= innerWidth,
    pular: e.classList.contains('skip'), z: !!e.closest('[data-direcao="z"]'), main: e.tagName === 'MAIN',
    // a navegação do topo e o índice ficam fora da regra da ordem: são faixa fixa ou coluna lateral
    lateral: !!e.closest('header, nav.nesta-pagina'), noMain: !!e.closest('main') };
};

async function percorrer(pagina, rota, tela) {
  await pagina.keyboard.press('Tab');
  const primeiro = await pagina.evaluate(focado);
  if (!primeiro?.pular) falhar(`${rota} (${tela}): o primeiro Tab cai em ${primeiro?.desc ?? 'nada'}, não no "pular para o conteúdo"`);
  else {
    if (!primeiro.contorno || primeiro.foraDaTela) falhar(`${rota} (${tela}): o "pular" focado não fica à vista com contorno`);
    await pagina.keyboard.press('Enter');
    await esperar(100);
    const depois = await pagina.evaluate(focado);
    if (!depois?.main) falhar(`${rota} (${tela}): Enter no "pular" deixa o foco em ${depois?.desc ?? 'nada'}, não no <main>`);
    await pagina.keyboard.press('Tab');
    const seguinte = await pagina.evaluate(focado);
    if (seguinte && !seguinte.noMain) falhar(`${rota} (${tela}): depois do "pular", o Tab vai para ${seguinte.desc}, fora do <main>`);
  }
  // Volta ao topo e percorre a página inteira.
  await pagina.evaluate(() => { document.activeElement?.blur(); window.scrollTo(0, 0); });
  await pagina.reload({ waitUntil: 'networkidle0' });
  await pagina.evaluate(() => { document.documentElement.style.scrollBehavior = 'auto'; });
  let anterior = null, paradas = 0, avisos = 0;
  for (let i = 0; i < LIMITE_DE_TABS; i++) {
    await pagina.keyboard.press('Tab');
    const f = await pagina.evaluate(focado);
    if (!f || f.visto) break; // deu a volta
    paradas++;
    if (f.pular) continue;
    const onde = `${rota} (${tela}): ${f.desc}`;
    if (!f.opaco || f.largura <= 1 || f.altura <= 1 || f.soLeitor) falhar(`${onde} recebe foco sem estar visível`);
    else if (f.foraDaTela) falhar(`${onde} recebe foco fora da tela`);
    else if (f.coberto && !f.z && /^th\..*fixa/.test(f.coberto)) avisos++;
    else if (f.coberto) falhar(`${onde} fica escondido (sob ${f.coberto}) quando recebe foco`);
    if (!f.contorno) falhar(`${onde} recebe foco sem contorno visível`);
    if (anterior && !f.lateral && !anterior.lateral && f.base <= anterior.topo && f.esquerda < anterior.direita)
      falhar(`${onde} vem depois de ${anterior.desc} no Tab, mas está acima dele (${Math.round(f.topo)} < ${Math.round(anterior.topo)} px)`);
    anterior = f;
  }
  if (avisos) console.log(`${rota} (${tela}): AVISO ${avisos} elemento(s) focado(s) escondido(s) sob a coluna fixa de tabela do site padrão (exceção 1)`);
  return paradas;
}

// Cada <summary> à vista abre com Enter e com Espaço (e fecha de novo, para deixar a página como estava).
async function conferirDetalhes(pagina, rota, tela) {
  const n = await pagina.$$eval('details > summary', l => l.forEach((s, i) => { s.dataset.tecladoSummary = i; }) || l.length);
  let conferidos = 0;
  for (let i = 0; i < n; i++) {
    const sel = `[data-teclado-summary="${i}"]`;
    const visivel = await pagina.$eval(sel, s => s.checkVisibility() && !s.parentElement.open);
    if (!visivel) continue;
    conferidos++;
    for (const tecla of ['Enter', 'Space']) {
      await pagina.focus(sel);
      await pagina.keyboard.press(tecla);
      await esperar(30);
      const aberto = await pagina.$eval(sel, s => s.parentElement.open);
      if (!aberto) falhar(`${rota} (${tela}): o <details> de "${limpo(await pagina.$eval(sel, s => s.textContent)).slice(0, 50)}" não abre com ${tecla}`);
      await pagina.$eval(sel, s => { s.parentElement.open = false; });
    }
  }
  return conferidos;
}

// Nós da árvore de acessibilidade, em ordem, achatados.
const achatar = (no, saida = []) => { if (no) { saida.push(no); for (const c of no.children ?? []) achatar(c, saida); } return saida; };

async function conferirTabelas(pagina, rota, tela) {
  // a tabela dentro de um <details> fechado não está na árvore (o leitor só a vê aberta)
  await pagina.$$eval('details', l => l.forEach(d => { d.open = true; }));
  const tabelas = await pagina.$$(TABELAS_EM_BLOCOS);
  let conferidas = 0;
  const celulasDa = async t => achatar(await pagina.accessibility.snapshot({ root: t, interestingOnly: false }))
    .filter(n => ['cell', 'gridcell', 'columnheader', 'rowheader'].includes(n.role)).map(n => limpo(n.name));
  for (const t of tabelas) {
    const dom = await t.evaluate(tab => !tab.checkVisibility() ? null : {
      rotulo: tab.closest('[aria-label]')?.getAttribute('aria-label') ?? tab.className, linhaComTh: !!tab.querySelector('tbody th'),
      // células à vista da própria tabela (sem as de uma tabela dentro dela)
      celulas: [...tab.querySelectorAll('td, th')].filter(c => c.closest('table') === tab && c.checkVisibility()).length });
    if (!dom) continue;
    conferidas++;
    const nome = `${rota} (${tela}): tabela "${dom.rotulo}"`;
    const arvore = achatar(await pagina.accessibility.snapshot({ root: t, interestingOnly: false }));
    const papeis = new Set(arvore.map(n => n.role));
    if (!['table', 'grid'].includes(arvore[0]?.role)) { falhar(`${nome} chega ao leitor como ${arvore[0]?.role}, não como table`); continue; }
    if (!papeis.has('row') || !papeis.has('cell') && !papeis.has('gridcell')) falhar(`${nome} sem row/cell na árvore`);
    if (!papeis.has('columnheader')) falhar(`${nome} sem columnheader na árvore`);
    if (dom.linhaComTh && !papeis.has('rowheader')) falhar(`${nome} tem th de linha, mas sem rowheader na árvore`);
    // Rótulo do CSS no nome: o mesmo nome com os ::before/::after das células apagados tem de dar igual.
    const comRotulo = await celulasDa(t);
    if (comRotulo.length < dom.celulas) falhar(`${nome}: ${comRotulo.length} células na árvore, ${dom.celulas} à vista`);
    const estilo = await pagina.addStyleTag({ content: ':is(td,th)::before,:is(td,th)::after{content:none!important}' });
    const semRotulo = await celulasDa(t);
    await estilo.evaluate(e => e.remove());
    const diferentes = comRotulo.filter((n, i) => n !== semRotulo[i]);
    if (diferentes.length) falhar(`${nome}: ${diferentes.length} célula(s) com o rótulo do CSS no nome ("${diferentes[0].slice(0, 60)}")`);
  }
  return conferidas;
}

// Títulos e regiões, da árvore da página inteira.
async function conferirEstrutura(pagina, rota, tela, imprimir) {
  const nos = achatar(await pagina.accessibility.snapshot({ interestingOnly: false }));
  const titulos = nos.filter(n => n.role === 'heading');
  const h1 = titulos.filter(t => t.level === 1).length;
  if (h1 !== 1) falhar(`${rota} (${tela}): ${h1} h1 na página`);
  titulos.forEach((t, i) => { if (i && t.level > titulos[i - 1].level + 1)
    falhar(`${rota} (${tela}): h${titulos[i - 1].level} "${limpo(titulos[i - 1].name).slice(0, 40)}" seguido de h${t.level} "${limpo(t.name).slice(0, 40)}"`); });
  // Texto de CSS (::before/::after) no título: o leitor fala o nome (lista de títulos) ou o texto de dentro (leitura
  // corrida), e o Chromium deixa o número de um counter() fora do nome mas dentro do texto. Os dois têm de bater com o
  // HTML. Compara sem espaços, que o nome ganha entre blocos (<span> em linha própria) e o textContent não.
  const textos = await pagina.$$eval('h1, h2, h3, h4, h5, h6, [role="heading"]', l => l.filter(h => h.checkVisibility())
    .flatMap(h => [h.getAttribute('aria-label') ?? '', h.textContent].map(x => x.replace(/\s+/g, ''))));
  const lido = t => achatar(t).filter(n => n.role === 'StaticText').map(n => n.name).join('');
  for (const t of titulos) {
    const n = limpo(t.name), dentro = limpo(lido(t));
    if (n && !textos.includes(n.replace(/\s+/g, ''))) falhar(`${rota} (${tela}): o título "${n.slice(0, 60)}" chega ao leitor com texto que não está no HTML`);
    else if (dentro && !textos.includes(dentro.replace(/\s+/g, '')))
      falhar(`${rota} (${tela}): o título "${n.slice(0, 60)}" é lido como "${dentro.slice(0, 60)}" na leitura corrida`);
  }
  if (imprimir) console.log(`${rota}: h2 lidos assim (nome | leitura corrida): ${titulos.filter(t => t.level === 2)
    .map(t => limpo(t.name) === limpo(lido(t)) ? `"${limpo(t.name)}"` : `"${limpo(t.name)}" | "${limpo(lido(t))}"`).join(', ') || 'nenhum'}`);
  // form e region só contam como região com nome (como no axe)
  const regioes = nos.filter(n => ['banner', 'navigation', 'main', 'complementary', 'contentinfo', 'search'].includes(n.role)
    || ['region', 'form'].includes(n.role) && limpo(n.name));
  const contagem = new Map();
  for (const r of regioes) { const k = `${r.role} "${limpo(r.name)}"`; contagem.set(k, (contagem.get(k) ?? 0) + 1); }
  for (const [k, n] of contagem) if (n > 1) falhar(`${rota} (${tela}): ${n} regiões ${k} com o mesmo papel e nome`);
}

try {
  for (const rota of ROTAS) {
    for (const [tela, largura, altura, movel] of TELAS) {
      const pagina = await navegador.newPage();
      await pagina.setViewport({ width: largura, height: altura, isMobile: movel });
      await pagina.goto(base + rota, { waitUntil: 'networkidle0' });
      await pagina.evaluate(() => { document.documentElement.style.scrollBehavior = 'auto'; });
      const paradas = await percorrer(pagina, rota, tela);
      await pagina.evaluate(() => { document.documentElement.style.scrollBehavior = 'auto'; window.scrollTo(0, 0); });
      await conferirEstrutura(pagina, rota, tela, !movel);
      const detalhes = await conferirDetalhes(pagina, rota, tela);
      const tabelas = await conferirTabelas(pagina, rota, tela);
      console.log(`${rota} (${tela}): ${paradas} paradas de Tab; ${detalhes} <details> à vista; ${tabelas} tabela(s) em blocos`);
      await pagina.close();
    }
  }
} finally {
  await navegador.close();
}
console.log(falhas ? `${falhas} falha(s) de teclado ou leitor de tela` : 'Teclado e leitor de tela: ok');
process.exit(falhas ? 1 : 0);
