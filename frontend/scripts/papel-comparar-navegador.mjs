// E2E do comparador de FIIs de papel (/fundos-papel/comparar), em 1366 e 390 px, contra o site rodando com a API de
// amostras (scripts/api-amostras.mjs). Os fundos saem da própria amostra: o teste não depende de quantos ela tem.
// Uso (da pasta frontend/): CHROME_PATH=/usr/bin/chromium node scripts/papel-comparar-navegador.mjs http://127.0.0.1:3000
//   Sem Chromium: NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox.
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
import { amostraFiisPapel } from './amostras-fiis-papel.mjs';
import { fundoPapel } from '../app/fundos-papel.mjs';
import { MAXIMO_COMPARADOS } from '../app/papel-metricas.mjs';

const base = process.argv[2] ?? 'http://127.0.0.1:3000';
const ROTA = '/fundos-papel/comparar';
const firefox = process.env.NAVEGADOR === 'firefox';
const navegador = await puppeteer.launch({ browser: firefox ? 'firefox' : 'chrome',
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium', args: firefox ? [] : ['--no-sandbox', '--disable-gpu'] });

// Papéis na amostra, pelo que cada fundo tem (e não pelo nome): completo, sem carteira, fora do cadastro do frontend.
const catalogo = amostraFiisPapel('/api/fundos/papel');
const tickers = catalogo.map(f => f.ticker).sort();
const comum = catalogo.filter(f => f.mensal && f.trimestral && fundoPapel(f.ticker)).map(f => f.ticker).sort();
const semCarteira = catalogo.find(f => !f.trimestral)?.ticker;
const novo = catalogo.find(f => !fundoPapel(f.ticker));
assert.ok(comum.length >= 2 && semCarteira && novo, 'a amostra precisa de dois fundos completos, um sem carteira e um fora do cadastro');
const [a, b] = comum;
const mesDe = f => f.mensal.competencia.slice(5, 7) + '/' + f.mensal.competencia.slice(0, 4);
const mesComum = mesDe(catalogo.find(f => f.ticker === a)), mesNovo = mesDe(novo);
assert.notEqual(mesComum, mesNovo, 'o fundo fora do cadastro precisa ter outra competência mensal');
const inexistente = ['ZZZZ11', 'QQQQ11'].find(t => !tickers.includes(t));

try {
  for (const direcao of ['atual', 'z']) for (const [width, height] of [[1366, 900], [390, 844]]) {
    const p = await navegador.newPage();
    await p.setViewport({ width, height });
    const erros = [];
    p.on('pageerror', e => erros.push(String(e)));
    let dialogo = false;
    p.on('dialog', async d => { dialogo = true; await d.dismiss(); });
    // o Firefox (WebDriver BiDi) às vezes devolve a navegação sem a resposta: repete uma vez antes de falhar
    const ir = async caminho => {
      for (let tentativa = 0; ; tentativa++) {
        const resposta = await p.goto(base + caminho, { waitUntil: 'networkidle0' });
        if (resposta || tentativa) return resposta?.status() ?? null;
      }
    };
    const texto = seletor => p.$eval(seletor, e => e.textContent.replace(/\s+/g, ' ').trim());
    const conta = seletor => p.$$eval(seletor, l => l.length);
    const semRolagem = async onde => assert.equal(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), true,
      `${onde}: a página rola na horizontal em ${width} px`);
    const colunas = () => p.$$eval('#mensal thead th a', l => l.map(e => e.textContent));
    // fixa a direção pelo cookie, como o site faz; ?direcao=atual apaga
    assert.equal(await ir('/fundos-papel?direcao=' + direcao), 200);

    // 1. Estado inicial: explicação, formulário com todo o catálogo, nenhuma tabela nem figura.
    assert.equal(await ir(ROTA), 200);
    assert.equal(await p.title().then(t => t.includes('Comparar FIIs de papel')), true);
    assert.equal(await conta('h1'), 1);
    assert.match(await texto('#selecao .aviso'), /Nenhum fundo escolhido ainda/);
    assert.deepEqual(await p.$$eval('#selecao input[name=fundos]', l => l.map(e => e.value)), tickers, 'uma caixa por fundo da API');
    assert.equal(await conta('#selecao input[name=fundos]:checked'), 0);
    assert.equal(await conta('.comparar table'), 0);
    assert.equal(await conta('svg[role=img]'), 0);
    assert.match(await texto('.boletim-cab'), /Não é recomendação de investimento/);
    await semRolagem('estado inicial');
    // alvo de toque das caixas no celular
    if (width < 500) assert.ok(await p.$$eval('#selecao .comparar-opcoes label', l => l.every(e => e.getBoundingClientRect().height >= 44)));

    // 2. Dois fundos pelo formulário (sem depender de JavaScript: é um GET com caixas de seleção).
    for (const t of [a, b]) await p.click(`#selecao input[name=fundos][value=${t}]`);
    await Promise.all([p.waitForNavigation({ waitUntil: 'networkidle0' }), p.click('#selecao button[type=submit]')]);
    assert.deepEqual(new URL(p.url()).searchParams.getAll('fundos'), [a, b]);
    assert.deepEqual(await colunas(), [a, b]);
    assert.match(await texto('#mensal .comparar-datas'), new RegExp('^Mesma competência: ' + mesComum));
    assert.match(await texto('#carteira .comparar-datas'), /^Mesma competência: \d{2}\/\d{2}\/\d{4}\.$/);
    assert.equal(await conta('.outra-comp, .selo-outra'), 0);
    assert.equal(await conta('.gf'), 4);
    assert.equal(await conta('svg[role=img]'), 8, 'quatro figuras, cada uma com a versão larga e a compacta');
    assert.equal(await p.$$eval('svg[role=img]', l => l.filter(e => e.getBoundingClientRect().width > 0).length), 4, 'uma versão à vista por figura');
    assert.equal(await conta('#selecao input[name=fundos]:checked'), 2);
    assert.equal(await p.$eval('#mensal thead th a', e => e.getAttribute('href')), '/fundos-papel/' + a);
    await semRolagem('dois fundos');
    assert.equal(await ir(`${ROTA}?fundos=${a},${b}`), 200, 'forma com vírgula');
    assert.deepEqual(await colunas(), [a, b]);

    // 3. Quatro fundos, com o sem carteira e o que está fora do cadastro do frontend (outra competência mensal).
    const quatro = [a, b, semCarteira, novo.ticker];
    assert.equal(await ir(`${ROTA}?fundos=${quatro.join(',')}`), 200);
    assert.deepEqual(await colunas(), quatro);
    const avisoMensal = await texto('#mensal .comparar-datas');
    assert.match(avisoMensal, /^Competências diferentes: /);
    assert.ok(avisoMensal.includes(`${a} ${mesComum}`) && avisoMensal.includes(`${novo.ticker} ${mesNovo}`), avisoMensal);
    assert.match(avisoMensal, /Os valores não são do mesmo mês\.$/);
    assert.equal(await p.$eval('#mensal .comparar-datas', e => e.classList.contains('diferentes') && e.getBoundingClientRect().height > 0), true);
    assert.equal(await conta('#mensal .selo-outra'), 1);
    assert.match(await texto('#mensal .selo-outra'), /outra competência/i);
    // só a coluna do fundo de outra competência é marcada, em todas as células com valor
    const marcadas = await p.$$eval('#mensal tbody tr', l => l.map(tr => [...tr.children].map(c => c.classList.contains('outra-comp'))));
    for (const linha of marcadas) assert.deepEqual(linha.slice(0, 4), [false, false, false, false]);
    assert.ok(marcadas.filter(l => l[4]).length >= 5);
    assert.match(await texto('#mensal tbody'), /não divulgado/, 'cota patrimonial ausente dita por palavra');
    assert.equal(await texto('#carteira .comparar-datas'),
      `${semCarteira} sem informe trimestral importado. Os demais são da mesma competência: 30/09/2026.`);
    assert.match(await texto('#carteira tbody'), /sem informe trimestral/);
    assert.match(await texto('#carteira tbody'), /não se aplica/);
    assert.equal(await conta('#carteira .outra-comp'), 0);
    assert.equal(await conta('.gf'), 4);
    assert.doesNotMatch(await texto('.comparar'), /melhor|pior|recomendad[oa]\b|ranking/i);
    assert.equal(await conta('#fontes tbody tr'), 4);
    assert.ok(await p.$$eval('#fontes a[href^="https://"]', l => l.length > 0 && l.every(e => new URL(e.href).hostname === 'dados.cvm.gov.br')));
    await semRolagem('quatro fundos');
    // no celular, a tabela rola dentro da própria região e a coluna da métrica fica fixa
    if (width < 500) {
      const r = await p.$eval('#mensal .table-wrap', e => { e.scrollLeft = 200; const th = e.querySelector('tbody th');
        return { rola: e.scrollWidth > e.clientWidth, fixa: Math.round(th.getBoundingClientRect().left - e.getBoundingClientRect().left) }; });
      assert.equal(r.rola, true);
      assert.ok(r.fixa <= 1, 'a coluna da métrica fica presa à esquerda');
    }
    // textos do SVG à vista com pelo menos 11 px
    const menor = await p.$$eval('svg[role=img] text', l => Math.min(...l.filter(e => e.getBoundingClientRect().width > 0)
      .map(e => parseFloat(getComputedStyle(e).fontSize) * (e.ownerSVGElement.getBoundingClientRect().width / e.ownerSVGElement.viewBox.baseVal.width))));
    assert.ok(menor >= 11, `texto de gráfico com ${menor.toFixed(1)} px em ${width} px`);

    // 4. Remover um fundo pelo link: os demais continuam, na mesma ordem.
    await Promise.all([p.waitForNavigation({ waitUntil: 'networkidle0' }),
      p.click(`#selecao .comparar-escolhidos a[href="${ROTA}?fundos=${[a, semCarteira, novo.ticker].join(',')}"]`)]);
    assert.deepEqual(await colunas(), [a, semCarteira, novo.ticker]);

    // 5. Mais pedidos que o limite: compara os primeiros e diz quem ficou de fora (só com amostra de 5 ou mais).
    if (tickers.length > MAXIMO_COMPARADOS) {
      const pedidos = tickers.slice(0, MAXIMO_COMPARADOS + 1);
      assert.equal(await ir(ROTA + '?' + pedidos.map(t => 'fundos=' + t).join('&')), 200);
      assert.deepEqual(await colunas(), pedidos.slice(0, MAXIMO_COMPARADOS));
      const aviso = await p.$$eval('#selecao .aviso', l => l.map(e => e.textContent.replace(/\s+/g, ' ')).join(' | '));
      assert.match(aviso, new RegExp(`aceita até ${MAXIMO_COMPARADOS} fundos\\. Ficou de fora: ${pedidos.at(-1)}\\.`));
      await semRolagem('cinco pedidos');
    } else console.log(`(amostra com ${tickers.length} fundos: caso do excedente coberto só no teste unitário)`);

    // 6. Código que não está no catálogo: avisado, sem coluna.
    assert.equal(await ir(`${ROTA}?fundos=${a},${inexistente},${b}`), 200);
    assert.deepEqual(await colunas(), [a, b]);
    assert.match(await texto('#selecao'), new RegExp(`Este código não está no catálogo: ${inexistente}\\.`));

    // 7. Marcação na URL não vira HTML nem script.
    assert.equal(await ir(ROTA + '?fundos=' + encodeURIComponent('<script>alert(1)</script>') + '&fundos=' + encodeURIComponent('<img src=x onerror=alert(2)>')), 200);
    assert.equal(dialogo, false);
    assert.equal(await conta('.comparar script, .comparar img'), 0);
    assert.match(await texto('#selecao'), /<SCRIPT>ALER/);
    assert.equal(await conta('.comparar table'), 0);

    // 8. Um fundo só: ainda não é comparação.
    assert.equal(await ir(`${ROTA}?fundos=${a}`), 200);
    assert.match(await texto('#selecao'), /Só um fundo está escolhido/);
    assert.equal(await conta('.comparar table'), 0);

    assert.deepEqual(erros, []);
    await p.close();
    console.log(`${width} px, direção ${direcao}: estado inicial, 2 e 4 fundos, competências, remoção, limite, recusa e URL hostil conferidos.`);
  }
} finally { await navegador.close(); }
