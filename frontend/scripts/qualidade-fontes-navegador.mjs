// Teste de página HTTP real do Next buildado, com fonte sintética,
// somente loopback. Rodar após npm run build, sem dados reais.
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { spawn } from 'node:child_process';
import { setTimeout as esperar } from 'node:timers/promises';
import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import puppeteer from 'puppeteer-core';
import { ROTA_QUALIDADE_FONTES } from '../app/qualidade-fontes.mjs';
import { amostraQualidadeFontes } from './amostras-qualidade-fontes.mjs';
import { amostraEvidenciasLocais } from './amostras-evidencias-locais.mjs';
import { amostraFiisPapel } from './amostras-fiis-papel.mjs';

const require = createRequire(import.meta.url);
const axe = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8');
const chamadas = [];
let estado = 'mista';
const api = createServer((req, res) => {
  chamadas.push(req.url);
  res.setHeader('Content-Type', 'application/json');
  if (req.url === ROTA_QUALIDADE_FONTES) {
    if (estado === 'falha') {
      res.writeHead(503);
      return res.end(JSON.stringify({ estado: 'INDISPONIVEL', erro: 'ficticio-interno' }));
    }
    const d = estado.startsWith('inventario-')
      ? amostraEvidenciasLocais(estado.slice('inventario-'.length)) : amostraQualidadeFontes(estado);
    if (estado === 'inventario-invalido') {
      d.evidenciasLocais.eventos.eventosRegistrados = '12';
      d.evidenciasLocais.eventos.interno = 'ficticio-interno';
    }
    if (estado === 'invalida') d.fundos[0].mensal.estado = 'DESCONHECIDO';
    return res.end(JSON.stringify(d));
  }
  if (req.url === '/api/fundos/papel') return res.end(JSON.stringify(amostraFiisPapel(req.url)));
  res.writeHead(404);
  res.end('{}');
});
await new Promise(r => api.listen(0, '127.0.0.1', r));
const reserva = createServer();
await new Promise(r => reserva.listen(0, '127.0.0.1', r));
const porta = reserva.address().port;
await new Promise(r => reserva.close(r));
const base = 'http://127.0.0.1:' + porta;
const next = spawn(process.execPath, [require.resolve('next/dist/bin/next'), 'start', '--hostname', '127.0.0.1', '--port', String(porta)],
  { env: { ...process.env, FUNDO_API_URL: 'http://127.0.0.1:' + api.address().port }, stdio: 'inherit' });
let navegador;
try {
  for (let i = 0; i < 80; i++) {
    try { if ((await fetch(base + '/fundos-papel')).ok) break; } catch { /* inicialização */ }
    if (i === 79) throw new Error('Next não respondeu');
    await esperar(250);
  }
  navegador = await puppeteer.launch({ executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium',
    args: ['--no-sandbox', '--disable-gpu'] });
  for (const [width, height] of [[1366, 900], [375, 812]]) {
    const p = await navegador.newPage();
    await p.setViewport({ width, height });
    const ir = async rota => {
      assert.equal((await p.goto(base + rota, { waitUntil: 'load' })).status(), 200);
      assert.ok(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), 'sem transbordamento de página');
    };
    chamadas.length = 0;
    await ir('/fundos-papel');
    assert.equal(chamadas.filter(c => c === ROTA_QUALIDADE_FONTES).length, 0);
    assert.ok(await p.$('main header a[href="/atualizacao-fontes"]'));
    estado = 'mista';
    chamadas.length = 0;
    await p.click('main header a[href="/atualizacao-fontes"]');
    await p.waitForFunction(() => location.pathname === '/atualizacao-fontes' && document.readyState === 'complete');
    assert.equal(chamadas.filter(c => c === ROTA_QUALIDADE_FONTES).length, 1);
    assert.equal(await p.$('a[href="/fundos-papel"][aria-current="page"]'), null);
    const txt = () => p.$eval('main', e => e.innerText);
    const t = await txt();
    for (const rotulo of ['Atualização das fontes', 'Recortes exigem atenção', 'Sem dados importados', 'Informe sem posições',
      'Data de referência futura', 'Fonte contestada', 'Competência anterior à meta', 'Competência na meta',
      'Também está anterior à meta', 'Data de referência', 'Coleta registrada', 'Competência-alvo',
      '31/08/2026', '28/12/2026', 'Cobertura de eventos de crédito: não medida',
      'Cobertura de dividendos gerenciais: não medida', 'não verificada']) assert.ok(t.includes(rotulo), rotulo);
    assert.equal(await p.$$eval('#fontes-fiis li', els => els.length), 9);
    assert.ok(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), 'sem transbordamento');
    await p.addScriptTag({ content: axe });
    const violacoes = await p.evaluate(async () => (await window.axe.run(document, { runOnly: {
      type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'] } })).violations
      .map(v => ({ id: v.id, impacto: v.impact, alvos: v.nodes.map(n => n.target) })));
    console.log(JSON.stringify({ width, estado: 'mista', violacoes }));
    assert.deepEqual(violacoes.filter(v => ['serious', 'critical'].includes(v.impacto)), []);
    await p.keyboard.press('Tab');
    assert.ok(await p.evaluate(() => document.activeElement !== document.body));
    estado = 'vazia';
    await ir('/atualizacao-fontes');
    assert.ok((await txt()).includes('Recortes sem dados'));
    assert.equal(await p.$$eval('.recorte-fonte time', els => els.length), 0);
    estado = 'meta';
    await ir('/atualizacao-fontes');
    assert.ok((await txt()).includes('Recortes na meta de competência'));
    assert.ok((await txt()).includes('não verificada'));
    assert.ok((await txt()).includes('A API não informou o inventário adicional.'));
    assert.equal(await p.$('.contagens-inventario'), null);
    estado = 'inventario-mista';
    await ir('/atualizacao-fontes');
    const inventario = await txt();
    for (const rotulo of ['Inventário do lote local', 'Registros locais inconsistentes', 'Leitura do arquivo pendente',
      'Eventos registrados', 'PDFs no cache de alertas', 'Falhas ocorridas antes de um registro não são medidas',
      'não do universo de publicações externas', 'Não identificam ativos ou devedores',
      'Zero registros não significa que nenhum evento ocorreu', 'Cobertura de eventos de crédito: não medida',
      'Cobertura de dividendos gerenciais: não medida']) assert.ok(inventario.includes(rotulo), rotulo);
    assert.deepEqual(await p.$$eval('#fontes-credito .inventario-radar dd', els => els.map(e => e.innerText)),
      ['150','148','5','7','225','225','8','150','150','5','7','225','225','8']);
    assert.deepEqual(await p.$$eval('#inventario-local .contagens-inventario dd', els => els.map(e => e.innerText)),
      ['12','1','2','3','2','1','18','1','24','2','3','5']);
    await p.addScriptTag({ content: axe });
    const violacoesInventario = await p.evaluate(async () => (await window.axe.run(document, { runOnly: {
      type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'] } })).violations
      .map(v => ({ id: v.id, impacto: v.impact, alvos: v.nodes.map(n => n.target) })));
    console.log(JSON.stringify({ width, estado: 'inventario-mista', violacoes: violacoesInventario }));
    assert.deepEqual(violacoesInventario.filter(v => ['serious','critical'].includes(v.impacto)), []);
    estado = 'inventario-vazia';
    await ir('/atualizacao-fontes');
    assert.ok((await txt()).includes('Sem registro local'));
    assert.equal(await p.$('#fontes-credito .contagens-inventario'), null);
    assert.ok((await p.$$eval('#inventario-local .contagens-inventario dd', els => els.map(e => e.innerText))).every(n => n === '0'));
    estado = 'inventario-invalido';
    await ir('/atualizacao-fontes');
    assert.ok((await txt()).includes('A resposta adicional tem campos incompatíveis.'));
    assert.ok(!(await txt()).includes('ficticio-interno'));
    assert.equal(await p.$('.contagens-inventario'), null);
    assert.ok(await p.$('.recorte-fonte'));
    for (const falha of ['falha', 'invalida']) {
      estado = falha;
      await ir('/atualizacao-fontes');
      const erro = await txt();
      assert.ok(erro.includes('Não foi possível confirmar a atualização das fontes agora'));
      assert.ok(!/ficticio-interno|DESCONHECIDO|29\/12\/2026/.test(erro));
      assert.equal(await p.$('.recorte-fonte'), null);
    }
    await p.close();
  }
  console.log('Página real: desktop e celular; contratos legados e inventário válido/vazio/inválido, falha e uma consulta por visita.');
} finally {
  await navegador?.close();
  next.kill();
  await new Promise(r => api.close(r));
}
