// Aceite do recorte de dezembro: use a API de amostras e o build Next local.
// CHROME_PATH=/usr/bin/chromium node scripts/painel-evidencias-navegador.mjs http://127.0.0.1:3000
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import puppeteer from 'puppeteer-core';

const base = new URL(process.argv[2] ?? 'http://127.0.0.1:3000');
const require = createRequire(import.meta.url);
const axe = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8');
const browser = await puppeteer.launch({
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium-browser',
  args: ['--no-sandbox', '--disable-gpu'],
});

async function abrir(p, rota) {
  const r = await p.goto(new URL(rota, base).href, { waitUntil: 'networkidle0' });
  assert(r?.ok(), rota + ': status ' + r?.status());
}

async function abrirDetalhe(p, seletor) {
  assert.equal(await p.$eval(seletor, e => e.open), false);
  await p.focus(seletor + ' > summary');
  await p.keyboard.press('Enter');
  assert.equal(await p.$eval(seletor, e => e.open), true);
}

// O foco nos summaries dispara a rolagem suave do documento. Durante a animação, um controle que está
// saindo da tela pode ficar atrás da faixa sticky. Audite o estado estável, não um quadro intermediário.
async function estabilizarRolagem(p) {
  await p.evaluate(async () => {
    await document.fonts.ready;
    await new Promise((resolve, reject) => {
      let x = window.scrollX, y = window.scrollY;
      const inicio = performance.now();
      let estavelDesde = inicio;
      function quadro(agora) {
        if (x !== window.scrollX || y !== window.scrollY) {
          x = window.scrollX;
          y = window.scrollY;
          estavelDesde = agora;
        }
        if (agora - estavelDesde >= 150) return resolve();
        if (agora - inicio >= 3000) return reject(new Error('A rolagem não estabilizou para a auditoria'));
        requestAnimationFrame(quadro);
      }
      requestAnimationFrame(quadro);
    });
  });
}

async function conferirLayout(p, contexto) {
  await estabilizarRolagem(p);
  const foco = await p.evaluate(() => {
    const ativo = document.activeElement;
    const caixa = ativo?.getBoundingClientRect();
    const faixa = document.querySelector('.topo')?.getBoundingClientRect().bottom ?? 0;
    const visivel = caixa ? Math.min(caixa.bottom, innerHeight) - Math.max(caixa.top, faixa) : 0;
    return { summary: ativo?.tagName === 'SUMMARY', visivel, altura: caixa?.height ?? 0 };
  });
  assert(foco.summary && foco.altura > 0 && foco.visivel >= Math.min(24, foco.altura),
    contexto + ': o summary focado precisa estar visível abaixo da faixa fixa');
  const larguras = await p.evaluate(() => ({
    tela: document.documentElement.clientWidth, pagina: document.documentElement.scrollWidth,
  }));
  assert(larguras.pagina <= larguras.tela, contexto + ': rolagem horizontal da página');
  await p.addScriptTag({ content: axe });
  const violacoes = await p.evaluate(async () =>
    (await window.axe.run(document, { runOnly: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'] }))
      .violations.map(v => ({ id: v.id, alvos: v.nodes.map(n => ({ alvo: n.target, detalhe: n.failureSummary })) })));
  assert.deepEqual(violacoes, [], contexto);
}

try {
  for (const width of [375, 1366]) for (const z of [false, true]) {
    // O site guarda a direção em cookie; uma iteração não deve herdar a de outra.
    const sessao = await browser.createBrowserContext();
    const p = await sessao.newPage();
    const direcao = z ? 'z' : 'atual';
    const contexto = (z ? 'Z' : 'atual') + ', ' + width + ' px';
    await p.setViewport({ width, height: 900, isMobile: width === 375 });
    await abrir(p, '/risco?direcao=' + direcao);
    // As fontes podem ser uma lista aninhada. Identifique o evento, não o primeiro li ancestral do link.
    const eventoCocari = '#agenda-credito [data-agenda-evento="cocari-cra021005l2-vencimento-informado"]';
    assert.equal(await p.$$eval(eventoCocari, els => els.length), 1, 'um único evento documental Cocari');
    assert(await p.$(eventoCocari + ' a[href$="/CRA021005L2"]'));
    const cocari = await p.$eval(eventoCocari, evento => ({
      texto: evento.innerText.replace(/\s+/g, ' '),
      data: evento.querySelector('time')?.dateTime ?? null,
    }));
    assert.equal(cocari.data, '2026-12-17');
    assert.match(cocari.texto, /Cocari.*CRA021005L2.*Vencimento informado para a 5ª série/);
    assert.match(cocari.texto, /provavelmente é da mesma série, mas o CDA não traz o código/);
    assert.match(cocari.texto, /Não há confirmação de posição em dezembro, liquidação da 5ª série ou recebimento pelo fundo/);
    assert.match(cocari.texto, /novembro mostra R\$ 2,0 mi em Cocari.*sem identificar a série/);
    assert(await p.$(eventoCocari + ' a[href$="id=1407698#page=12"]'));
    assert.match(cocari.texto, /23\/12\/2026.*Iniciado.*R\$ 320,24867389/);
    const cartaoCocari = '[data-radar-caso="cocari"]';
    assert.equal(await p.$eval(cartaoCocari, e => e.dataset.estado), 'evento-iniciado');
    assert.match(await p.$eval(cartaoCocari, e => e.innerText), /liquidação não confirmada/);
    assert(await p.$(cartaoCocari + ' a[href$="/CRA021005L2"]'));
    const historico = '#historico-desfechos';
    assert.equal(await p.$$eval(historico, els => els.length), 1);
    const detalhe = await p.$eval(historico, e => e.matches('details') ? '' : ' details');
    await abrirDetalhe(p, historico + detalhe);
    assert.equal(await p.$$eval(historico + ' [data-historico-caso]', els => els.length), 3);
    assert.equal(await p.$$eval(historico + ' [data-historico-evento]', els => els.length), 12);
    const radar = await p.$eval(historico, e => e.innerText);
    for (const codigo of ['CRA023006BT', 'CRA02200AYH', 'CRA02200BKP']) assert(radar.includes(codigo), codigo);
    assert.match(radar, /Ainda não há uma comparação válida/);
    assert.match(radar, /Captura com prova: 0 de 12 eventos\. Comparação com a carta: 0 de 12\./);
    assert.match(radar, /Essas medidas não são previsões/);
    assert.doesNotMatch(radar, /antecedência/i);
    assert.equal(await p.$$eval(historico + ' [data-medida]', els => els.length), 0);
    const cartaoLot = '[data-radar-caso="lot"]';
    assert.equal(await p.$eval(cartaoLot, e => e.dataset.estado), 'repasse-nao-realizado');
    assert.match(await p.$eval(cartaoLot, e => e.innerText), /Repasse de 15\/12 não realizado/);
    assert(await p.$(cartaoLot + ' a[href*="id=1414580"]'));
    for (const [id, escopo, fato] of [
      ['lot-devedor-nao-pagou-prorrogacao', 'Devedor à securitizadora', '2026-12-11'],
      ['lot-repasse-nao-realizado', 'Repasse aos titulares', '2026-12-15'],
    ]) {
      const linha = historico + ' [data-historico-evento="' + id + '"]';
      assert.deepEqual(await p.$eval(linha, e => [e.dataset.escopo, e.querySelector('time').dateTime]), [escopo, fato]);
      assert(await p.$(linha + ' a[href*="id=1414580"]'));
    }
    const lot = await p.$eval("#comparativo-mensal [data-posicao-mensal='lot']", e => e.innerText);
    assert.match(lot, /Motivo não informado/i);
    assert.match(lot, /\+R\$\s*0,3 mi/);
    for (const [chave, documento] of [['integrada', '1407698'], ['dacalda', '1407698']]) {
      const id = "#comparativo-mensal [data-posicao-mensal='" + chave + "']";
      assert(await p.$(id + ' a[href*="id=' + documento + '#page=4"]'));
    }
    await abrirDetalhe(p, '#saldos-informes');
    const saldos = await p.$eval('#saldos-informes', e => e.innerText.replace(/\s+/g, ' '));
    assert.match(saldos, /CRA \+ CRI diretos.*843,69 mi.*51,52% do PL.*831,00 mi.*50,61% do PL/);
    assert.match(saldos, /não são caixa livre/);
    for (const id of ['1379676', '1413105']) assert(await p.$('#saldos-informes a[href$="id=' + id + '"]'));
    const grafico = '#diferenca-dividendo';
    assert.equal(await p.$eval(grafico, e => !!e.closest('[data-direcao="z"]')), z,
      'a variante solicitada precisa ter sido aplicada');
    assert.equal(await p.$$eval(grafico + ' li', els => els.length), 12);
    const contagem = await p.$eval(grafico, e => e.textContent);
    assert.match(contagem, /4 acima · 8 abaixo · 0 iguais/);
    assert.match(await p.$eval('#qualidade-dividendo > dl', e => e.innerText), /95,8%/);
    for (const [mes, lado, valor] of [
      ['2026-08', 'acima', '+0,061'], ['2026-09', 'abaixo', '-0,047'], ['2026-11', 'acima', '+0,036'],
    ]) {
      const dados = await p.$eval(grafico + ' li[data-mes="' + mes + '"]', e => ({
        mes: e.querySelector('time').dateTime,
        lado: e.querySelector('[data-lado]').dataset.lado,
        valor: e.querySelector('span:last-child > [aria-hidden]').textContent,
        semSobrepor: (() => {
          const [rotulo, trilho, valor] = [...e.children].map(n => n.getBoundingClientRect());
          return rotulo.right <= trilho.left && trilho.right <= valor.left;
        })(),
      }));
      assert.deepEqual(dados, { mes, lado, valor, semSobrepor: true });
    }
    await abrirDetalhe(p, '#qualidade-dividendo > details:first-of-type');
    assert.equal(await p.$$eval('#qualidade-dividendo > details:first-of-type tbody tr', els => els.length), 12);
    await abrirDetalhe(p, '#qualidade-dividendo > details:last-child');
    const caixa = await p.$eval('#qualidade-dividendo > details:last-child', e => e.innerText);
    assert.match(caixa, /214,713/);
    assert.match(caixa, /não mostra o caixa operacional do mês/);
    await abrirDetalhe(p, '#irrf-carteira');
    const irrf = await p.$eval('#irrf-carteira', e => ({
      texto: e.innerText.replace(/\s+/g, ' '),
      datas: [...e.querySelectorAll('time')].map(t => t.dateTime),
      fonte: e.querySelector('a').href,
    }));
    assert.deepEqual(irrf.datas, ['2027-01-01', '2026-12-31']);
    assert.match(irrf.texto, /emitidos e integralizados.*mercado secundário/);
    assert.match(irrf.texto, /não significa desconto de 5% no dividendo/);
    assert.match(irrf.texto, /Impacto no RURA11: não apurado/);
    assert.match(irrf.fonte, /l15588\.htm#art36$/);
    await conferirLayout(p, 'risco ' + contexto);
    await abrir(p, '/lookthrough?competencia=2026-09&direcao=' + direcao);
    if (!z) {
      const altura = await p.$eval('a[href="/#pl"]', e => e.getBoundingClientRect().height);
      assert(altura >= 24, 'voltar à ficha precisa de um alvo clicável de pelo menos 24 px');
    }
    const cadeia = await p.$eval('#cadeia-indireta', e => e.textContent);
    assert.match(cadeia, /CRA02300F4I/);
    assert.match(cadeia, /Agrosepac Serrados/i);
    assert.match(cadeia, /valor(?:es)? a receber/i);
    assert.match(cadeia, /CRA02300GIH/);
    assert.match(cadeia, /Nooa/i);
    assert.match(cadeia, /candidat[oa]|não confirmad[oa]/i);
    assert(await p.$('#cadeia-indireta a[href*="id=1348746"]'));
    assert(await p.$('#cadeia-indireta a[href*="canalsecuritizadora.com.br"]'));
    for (const seletor of ['#cadeia-agrosepac', '#cadeia-itauba', '#santa-colomba-dois-cras'])
      await abrirDetalhe(p, seletor);
    const origem = '#origem-cota-agrosepac';
    const dacao = await p.$eval(origem, e => e.innerText);
    assert.match(dacao, /30\/06\/2026:.*34,241 mi/);
    assert.match(dacao, /07\/08\/2026:.*aprovou/);
    assert.match(dacao, /31\/08\/2026:.*38,5 mi/);
    assert.match(dacao, /30\/11\/2026:.*40,2 mi/);
    assert.match(dacao, /em vez de dinheiro/);
    assert.match(dacao, /Não some os saldos/);
    assert.match(dacao, /CRA02300VY2.*sem comprovar a quitação do CRA02300F4I/s);
    for (const href of ['id=1329258#page=22', '/16935/', 'id=1316908#page=11', 'id=1407698#page=11', '/17534/'])
      assert(await p.$(origem + ' a[href*="' + href + '"]'), href);
    const pos = await p.$eval('#posicao-itauba-setembro', e => e.innerText);
    assert.match(pos, /30\/09\/2026/);
    assert.match(pos, /250\.000 cotas/);
    assert.match(pos, /254\.008\.918,75/);
    assert.match(pos, /15,44% do patrimônio do RURA11/);
    assert.match(pos, /Série, ISIN e prazo da posição não divulgados/);
    assert.doesNotMatch(pos, /251,8|70\.000|48 meses|60 meses/);
    assert(await p.$('#posicao-itauba-setembro a[href*="id=1348746"]'));
    const cota = await p.$eval('#contexto-cota-itauba', e => e.innerText);
    assert.match(cota, /30\/11\/2026/);
    assert.match(cota, /Caixa Fiagro Itaúba/);
    assert.match(cota, /cota de Fiagro fechado/);
    assert.match(cota, /não saldo bancário/);
    assert.match(cota, /não identifica a série/);
    assert.match(cota, /251,8 mi, ou 15,3%/);
    assert.match(cota, /48 meses na 3ª série/);
    assert.match(cota, /60 meses na 4ª série/);
    assert.match(cota, /não prazos confirmados para o RURA11/);
    assert.doesNotMatch(cota, /250\.000|254\.008\.918,75/);
    assert(await p.$('#contexto-cota-itauba a[href*="id=1407698#page=12"]'));
    const santa = '#santa-colomba-dois-cras';
    const recorte = await p.$eval(santa, e => e.innerText);
    assert.match(recorte, /CRA025001JM.*30\/06\/2026/s);
    assert.match(recorte, /120\.000 certificados da Opea, sem código/);
    assert.match(recorte, /119\.999\.997,82 na carteira do Itaúba, não na do RURA11/);
    assert.match(recorte, /CRA025001JL.*compatível, não confirmado/s);
    assert.match(recorte, /Não somamos a hipótese à exposição por devedor/);
    for (const href of ['id=1329258#page=23', 'id=1407698#page=11', 'id=1348748', 'id=1179098#page=173'])
      assert(await p.$(santa + ' a[href*="' + href + '"]'), href);
    await conferirLayout(p, 'look-through ' + contexto);
    await abrir(p, '/lookthrough?competencia=2026-06&direcao=' + direcao);
    assert.equal(await p.$$eval('#cadeia-indireta', els => els.length), 0, 'recorte não pode aparecer em junho');
    console.log(contexto + ': painel de crédito e exposição indireta passaram.');
    await sessao.close();
  }
} finally {
  await browser.close();
}
