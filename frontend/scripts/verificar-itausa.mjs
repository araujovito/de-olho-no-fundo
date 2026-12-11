// Smoke test em um Next já iniciado, com FUNDO_API_URL apontando para scripts/api-amostras.mjs (telas da holding,
// fichas e governança, fase I9). Não precisa do GitHub.
// CHROME_PATH=/usr/bin/chromium node scripts/verificar-itausa.mjs http://127.0.0.1:3000
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import { mkdir } from 'node:fs/promises';
import { join } from 'node:path';
import puppeteer from 'puppeteer-core';
import { EMPRESAS } from '../app/itausa/dados.mjs';
import { ROTA, urlDaEmpresa } from '../app/itausa/modelo.mjs';
import { procurarNoNavegador } from './numeros-sem-fonte.mjs';

const require = createRequire(import.meta.url);
const base = process.argv[2] ?? 'http://127.0.0.1:3000';
const capturas = process.env.ITAUSA_CAPTURAS;
if (capturas) await mkdir(capturas, { recursive: true });

const CPF = /(?<!\d)\d{3}\.\d{3}\.\d{3}-\d{2}(?!\d)/;
// Fase I10: nenhum valor em R$ ou % sem fonte, link ou fórmula por perto (scripts/numeros-sem-fonte.mjs).
const comFonte = async (pag, rotulo) => {
  const sem = await pag.evaluate(procurarNoNavegador);
  assert.deepEqual(sem, [], `${rotulo}: número sem fonte por perto: ${JSON.stringify(sem.slice(0, 5))}`);
};
const semAxe = async (pag, rotulo) => {
  await pag.addScriptTag({ path: require.resolve('axe-core/axe.min.js') });
  const violacoes = await pag.evaluate(async () => (await window.axe.run()).violations.map(v => ({
    id: v.id, seletores: v.nodes.map(n => n.target.join(' ')),
  })));
  assert.deepEqual(violacoes, [], `${rotulo}: ${JSON.stringify(violacoes)}`);
};

// Percorre cada rota a 375 e 1366 px, nos visuais atual e Z: status 200, um h1, nenhum estouro horizontal, nenhuma
// tabela rolando de lado na direção Z a 375 px, a conferência própria da rota e o axe sem violações.
async function percorrer(pag, rotas, prefixo) {
  for (const width of [375, 1366]) {
    await pag.setViewport({ width, height: width === 375 ? 812 : 900, isMobile: width === 375 });
    for (const [url, conferir] of rotas) for (const z of [false, true]) {
      const destino = url + (url.includes('?') ? '&' : '?') + 'direcao=' + (z ? 'z' : 'atual');
      const resposta = await pag.goto(base + destino, { waitUntil: 'networkidle0' });
      assert.equal(resposta.status(), 200, destino);
      assert.equal(await pag.$$eval('h1', h => h.length), 1, destino);
      assert.ok(await pag.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), `Estouro horizontal: ${destino} (${width})`);
      if (z && width === 375) {
        const rolam = await pag.$$eval('main .table-wrap', ts => ts.filter(t => t.scrollWidth > t.clientWidth + 1).map(t => t.getAttribute('aria-label')));
        assert.deepEqual(rolam, [], `Tabela rolando de lado na direção Z: ${destino}`);
      }
      await conferir();
      await semAxe(pag, `${destino} (${width})`);
      await comFonte(pag, `${destino} (${width})`);
      if (capturas) await pag.screenshot({ path: join(capturas, `${prefixo}${destino.replace(/[^a-z0-9]+/gi, '-')}-${width}.png`), fullPage: true });
      console.log(`OK ${width}px ${destino}`);
    }
  }
}

// Confere que o texto de main traz cada parte e nenhum CPF.
const traz = (pag, partes) => async () => {
  const t = await pag.$eval('main', e => e.innerText);
  for (const parte of partes) assert.ok(t.includes(parte), parte);
  assert.doesNotMatch(await pag.content(), CPF);
};

// Telas da holding (fase I9, parte da página da Itaúsa), com a API de amostras: os números que o roteiro fixa para a
// cadeia (I1), as conciliações de proventos (I3) e a soma das partes nas duas datas (I4).
async function telasDaHolding(pag) {
  await percorrer(pag, [
    ['/itausa/cadeia', async () => {
      await traz(pag, ['IUPAR', 'Águas do Rio', '13,27%', '17,53%', '6,61%', 'Entregas distintas'])();
      const linha = await pag.$$eval('#tabela tbody tr', rows => {
        const r = rows.find(x => x.textContent.includes('Águas do Rio Investimentos'));
        return r ? { texto: r.textContent, fontes: [...r.querySelectorAll('a')].map(a => a.href) } : null;
      });
      assert.ok(linha, 'linha da Águas do Rio');
      for (const texto of ['2,56%', '13,27% × 49,81%', '03/07/2026', '17/11/2026',
        'Data-base comum não confirmada']) assert.ok(linha.texto.includes(texto), texto);
      for (const doc of ['159348', '162748'])
        assert.ok(linha.fontes.some(a => new URL(a).searchParams.get('NumeroSequencialDocumento') === doc), doc);
      const semEstouro = await pag.$eval('#diagrama svg', svg =>
        [...svg.querySelectorAll('.z-itausa-dg-detalhe')].every(t =>
          Number(t.getAttribute('x')) + t.getComputedTextLength() <= svg.viewBox.baseVal.width));
      assert.ok(semEstouro, 'os rótulos do diagrama cabem na largura da imagem');
      const detalhes = await pag.$eval('#abaixo', e => e.textContent);
      assert.match(detalhes, /6,61%.*Entregas distintas/s);
    }],
    ['/itausa/conciliacoes', traz(pag, ['5.503', '5.564', '3.330'])],
    ['/itausa/soma-das-partes?data=2026-10-30', traz(pag, ['174.734', '20,15%'])],
    ['/itausa/soma-das-partes?data=2026-09-30', traz(pag, ['199.225', '17,87%'])],
    ['/itausa/proventos', async () => {
      await traz(pag, ['5.503', '5.564', '3.330', '4.345', '3.469'])();
      const quadro = await pag.$eval('#caixa-investidas', e => ({
        texto: e.innerText, links: [...e.querySelectorAll('a')].map(a => a.href),
      }));
      for (const termo of ['2.260', '1.809', '4.069', '15.039', 'Diferença não atribuída', 'Itautec', 'não calcula caixa recorrente'])
        assert.ok(quadro.texto.includes(termo), termo);
      for (const pagina of [15, 31, 35, 36, 61, 67])
        assert.ok(quadro.links.some(url => url.endsWith('#page=' + pagina)), 'Página de origem ' + pagina);
    }],
  ], 'holding');
}

// Fase I9 (fichas e governança), com a API de amostras: as demonstrações da holding e da Aegea, a lacuna da Copa, a
// governança da Itaúsa e, na direção Z a 375 px, nenhuma tabela rolando de lado. Precisa de FUNDO_API_URL no Next.
async function fichasEGovernanca(pag) {
  const rotas = [
    ['/itausa/holding', async () => {
      const t = await pag.$eval('#demonstracoes', e => e.innerText);
      for (const parte of ['3.04.06', '4.910.000', 'linha 184179', 'ITR 2026, versão 1']) assert.ok(t.includes(parte), parte);
    }],
    ['/itausa/aegea?periodo=2024-12-31', async () => {
      const t = await pag.$eval('#ponte', e => e.innerText);
      for (const parte of ['14.029.309', '14.212.394', '−183.085', 'DFP 2024 v3']) assert.ok(t.includes(parte), parte);
      const versoes = await pag.$eval('#demonstracoes', e => e.innerText);
      assert.ok(versoes.includes('DFP 2024, versão 1') && versoes.includes('DFP 2024, versão 3'));
      assert.ok(await pag.$('#demonstracoes a[href*="corte=2025-03-19"]'), 'link para como divulgado na época');
    }],
    ['/itausa/copa-energia', async () => {
      const t = await pag.$eval('#demonstracoes', e => e.innerText);
      assert.match(t, /Lacuna declarada/);
      assert.match(t, /Sem registro de companhia aberta na CVM/);
      assert.doesNotMatch(t, /R\$ mil/);
    }],
    ['/itausa/governanca', async () => {
      const t = await pag.$eval('main', e => e.innerText);
      for (const parte of ['ITSA3', 'ITSA4', 'Pessoas físicas (somadas)', '29 pessoas', 'Conselho Fiscal',
        'Explicação da companhia, item 1.1.1', 'Controlador ou Vinculado', 'Programa 1680']) assert.ok(t.includes(parte), parte);
      assert.doesNotMatch(await pag.content(), CPF);
    }],
  ];
  await percorrer(pag, rotas, 'i9');
  await pag.goto(base + '/itausa/governanca?direcao=atual', { waitUntil: 'networkidle0' });
}

const browser = await puppeteer.launch({
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium',
  args: ['--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage'],
});

try {
  const pag = await browser.newPage();
  await pag.setCacheEnabled(false);
  const erros = [];
  pag.on('pageerror', erro => erros.push(erro.message));
  const rotas = [{ url: ROTA, titulo: 'Itaúsa e investidas' },
    ...EMPRESAS.map(e => ({ url: urlDaEmpresa(e.id), titulo: e.nome }))];
  // nos dois visuais: o atual e a direção Z (antes este laço só rodava no visual padrão)
  for (const width of [375, 1366]) for (const direcao of ['atual', 'z']) {
    await pag.setViewport({ width, height: width === 375 ? 812 : 900, isMobile: width === 375 });
    for (const { url: caminho, titulo } of rotas) {
      const url = caminho + '?direcao=' + direcao;
      const resposta = await pag.goto(base + url, { waitUntil: 'networkidle0' });
      assert.equal(resposta.status(), 200, url);
      await pag.waitForSelector('.ita-piloto h1');
      assert.equal(await pag.$eval('h1', e => e.textContent), titulo, url);
      assert.equal(await pag.$$eval('h1', h => h.length), 1);
      assert.ok(await pag.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), `Estouro horizontal: ${url} (${width})`);
      await pag.addScriptTag({ path: require.resolve('axe-core/axe.min.js') });
      const violacoes = await pag.evaluate(async () => (await window.axe.run()).violations.map(v => ({
        id: v.id, seletores: v.nodes.map(n => n.target.join(' ')),
      })));
      assert.deepEqual(violacoes, [], `${url} (${width}): ${JSON.stringify(violacoes)}`);
      await comFonte(pag, `${url} (${width})`);
      const historico = await pag.$eval('#historico', e => e.innerText);
      assert.ok(historico.includes('3T25') && historico.includes('3T26'), url);
      assert.ok((await pag.$$('#historico a[href^="https://"]')).length >= 2, url);
      const menu = width === 375 ? '.nesta-pagina-celular' : '.nesta-pagina-lateral';
      if (width === 375) {
        await pag.waitForSelector(`${menu} button[aria-controls="indice-painel"]`, { visible: true });
        await pag.focus(`${menu} button`);
        await pag.keyboard.press('Enter');
      }
      const salto = await pag.waitForSelector(`${menu} a[href="#historico"]`, { visible: true });
      await salto.focus();
      await pag.keyboard.press('Enter');
      await pag.waitForFunction(() => location.hash === '#historico');
      if (caminho === ROTA) {
        const corpo = await pag.$eval('main', e => e.innerText);
        assert.match(historico, /4\.207/);
        assert.match(historico, /4\.145/);
        const estrategia = await pag.$eval('#estrategia', e => e.innerText);
        assert.match(estrategia, /Vendas da XP quitaram a 5ª emissão/);
        for (const num of ['5.062', '4.955', '4.835', '17,87%', '20,15%']) assert.ok(corpo.includes(num), num);
        assert.equal((await pag.$$('.ita-investidas a')).length, 7);
        await pag.focus('.ita-ponte summary');
        await pag.keyboard.press('Enter');
        assert.ok(await pag.$eval('.ita-ponte', d => d.open));
        await pag.keyboard.press('Enter');
      }
      if (caminho.endsWith('/copa-energia')) {
        assert.ok((await pag.$eval('#balanco', e => e.innerText)).includes('Não localizado'));
        assert.match(historico, /Gerencial não auditado, divulgado pela Itaúsa/);
      }
      if (caminho.endsWith('/aegea')) {
        for (const n of ['R$ 244,403 mi', '−R$ 140,405 mi', '−R$ 246,441 mi']) assert.ok(historico.includes(n), n);
        assert.equal((await pag.$$('#historico a[href$="152721"]')).length, 2);
        const anual = await pag.$eval('#exercicios', e => e.innerText);
        for (const parte of ['2.048,87', '483,199', '1.803,468', '1.280,1', '2.396,851', '104,025', '712,952', '773,875',
          '+R$ 347,981 mi', '+R$ 290,676 mi', '−R$ 593,383 mi', '−R$ 669,85 mi',
          '−29,02%', '+585,37%', 'DFP 2024 v1', 'DFP 2024 v3', 'DFP 2025 v2', 'Enviado à CVM em 13/04/2026']) {
          assert.ok(anual.includes(parte), parte);
        }
        assert.equal((await pag.$$('#exercicios a[href$="156163"]')).length, 6);
        assert.equal((await pag.$$('#exercicios a[href$="145563"]')).length, 2);
        if (width === 375) await pag.click(`${menu} button`);
        const irAnual = await pag.waitForSelector(`${menu} a[href="#exercicios"]`, { visible: true });
        await irAnual.focus();
        await pag.keyboard.press('Enter');
        await pag.waitForFunction(() => location.hash === '#exercicios');
        if (capturas) {
          await pag.$eval('#exercicios', e => e.scrollIntoView({ behavior: 'instant', block: 'start' }));
          await pag.screenshot({ path: join(capturas, `aegea-anual-${width}.png`) });
        }
        if (capturas) {
          await pag.$eval('#historico', e => e.scrollIntoView({ behavior: 'instant', block: 'start' }));
          await pag.screenshot({ path: join(capturas, `aegea-historico-${width}.png`) });
        }
      }
      if (capturas && (caminho === ROTA || caminho.endsWith('/aegea'))) {
        await pag.evaluate(() => window.scrollTo({ top: 0, behavior: 'instant' }));
        const nome = caminho === ROTA ? 'itausa' : 'aegea';
        await pag.screenshot({ path: join(capturas, `${nome}-${direcao}-${width}.png`) });
      }
      console.log(`OK ${width}px ${url}`);
    }
  }
  await telasDaHolding(pag);
  await fichasEGovernanca(pag);
  await pag.setViewport({ width: 1366, height: 900 });
  await pag.goto(base + '/companhias', { waitUntil: 'networkidle0' });
  await Promise.all([
    pag.waitForNavigation({ waitUntil: 'networkidle0' }),
    pag.click('main a[href="/itausa"]'),
  ]);
  assert.equal(new URL(pag.url()).pathname, ROTA);
  const ausente = await pag.goto(base + ROTA + '/inexistente');
  assert.equal(ausente.status(), 404);
  assert.deepEqual(erros, []);
} finally {
  await browser.close();
}
