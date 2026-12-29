// Smoke opt-in do piloto carregado, apenas HTTP GET no loopback. Não é deploy nem aprovação documental.
// Uso: node scripts/smoke-piloto-fiis.mjs http://127.0.0.1:3000 2026-09-30 2026-09
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
const [arg, data, mes] = process.argv.slice(2);
const url = new URL(arg);
assert.ok(url.protocol === 'http:' && url.hostname === '127.0.0.1' && url.port && url.pathname === '/'
  && !url.username && !url.password && !url.search && !url.hash, 'Somente piloto local, http://127.0.0.1:PORTA');
assert.match(data, /^\d{4}-\d{2}-\d{2}$/);
assert.match(mes, /^\d{4}-\d{2}$/);
const site = url.origin;
const saude = await fetch(site + '/api/saude', { redirect: 'error', signal: AbortSignal.timeout(10000) });
assert.equal(saude.status, 200);
assert.equal((await saude.json()).api, 'ok');
const tickers = ['HCTR11','IRIM11','KNCR11','KNSC11','KNUQ11','MCCI11','MXRF11','PCIP11','RECR11'];
const browser = await puppeteer.launch({ executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium',
  args: ['--no-sandbox','--disable-gpu'], headless: true });
try {
  const page = await browser.newPage(), erros = [];
  // Bloquear todo acesso de rede que não seja do site local (nenhum link externo é aberto pelo teste).
  await page.setRequestInterception(true);
  page.on('request', req => { const u = new URL(req.url());
    if (u.origin === site || u.protocol === 'data:') void req.continue();
    else void req.abort();
  });
  page.on('pageerror', e => erros.push(String(e)));
  await page.setViewport({ width: 390, height: 844 });
  async function ir(path, status=200) {
    const r = await page.goto(site + path, { waitUntil: 'domcontentloaded', timeout: 45000 });
    assert.equal(r.status(), status, path);
    assert.equal(new URL(page.url()).origin, site, 'Redirecionamento fora do piloto');
  }
  await ir('/fundos-papel');
  const opcoes = await page.$$eval('.verbete input[name="fundos"]', els => els.map(e => e.value));
  for (const t of tickers) assert.ok(opcoes.includes(t), t + ': catálogo não confirmou fonte');
  for (const t of ['KNIP11','KNHY11','RURA11','CVBI11']) assert.ok(!opcoes.includes(t), t + ': fora do catálogo');
  await ir('/fundos-papel/KNCR11');
  for (const id of ['#patrimonio','#carteira','#credito','#dividendos','#historico']) {
    assert.ok(await page.$(id), id + ' ausente (página de contingência?)');
  }
  assert.ok((await page.$$('#carteira table tbody tr')).length > 0, 'Carteira sem posições');
  for (const seletor of ['.peca-radar','.peca-historico','.peca-dividendo','.peca-trimestral']) {
    assert.equal(await page.$eval(seletor, e => e.dataset.estado), 'com-dados', seletor);
  }
  const eventos = await page.$eval('.peca-eventos', e => e.dataset.estado);
  assert.ok(['com-dados','sem-eventos'].includes(eventos), 'Consulta de eventos inválida');
  // Usa recortes esperados informados pelo operador; não adivinha datas ou promove documentos.
  await ir('/fundos-papel/comparar?fundos=KNCR11,KNUQ11&data=' + data + '&mes=' + mes);
  assert.ok(await page.$('#data-base table tbody tr'), 'Comparador sem carteira comparável na data escolhida');
  assert.ok(await page.$('#mesmo-mes'), 'Comparador mensal ausente');
  assert.deepEqual(erros, []);
  console.log('Piloto: saúde, nove fundos, carteira/radar/dividendos/eventos/histórico e comparação renderizados.');
  console.log('Smoke de recorte, não verificação de mercado, de produção ou autorização de publicação.');
} finally { await browser.close(); }
