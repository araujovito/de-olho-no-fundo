// E2E do comparador de FIIs de papel (/fundos-papel/comparar), em 1366 e 390 px, contra o site rodando com a API de
// amostras (scripts/api-amostras.mjs). Os fundos saem da própria amostra: o teste não depende de quantos ela tem.
// Uso (da pasta frontend/): CHROME_PATH=/usr/bin/chromium node scripts/papel-comparar-navegador.mjs http://127.0.0.1:3000
//   Sem Chromium: NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox.
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
import { amostraFiisPapel } from './amostras-fiis-papel.mjs';
import { fundoPapel } from '../app/fundos-papel.mjs';
import { MAXIMO_COMPARADOS } from '../app/papel-metricas.mjs';
import { FUNDOS_PAPEL } from '../app/fundos-papel.mjs';
import { DATAS_DA_AMOSTRA, comparacaoCarteira, comparacaoDividendos } from './amostras-papel-comparar.mjs';
import { reaisEmMilhoes } from '../app/graficos/base.mjs';
import { porcento } from '../app/componentes/papel/fontes.mjs';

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

// Comparações alinhadas: os casos saem da amostra (scripts/amostras-papel-comparar.mjs), pelo que cada resposta diz.
const dia = d => d.split('-').reverse().join('/');
const mesCurto = c => c.slice(5) + '/' + c.slice(0, 4);
const dataDeTodos = DATAS_DA_AMOSTRA.find(d => comparacaoCarteira([a, b], d).fundosComparaveis === 2);
const dataSemComparacao = DATAS_DA_AMOSTRA.find(d => !comparacaoCarteira([a, b], d).comparacaoDisponivel);
// um terceiro fundo e uma data em que só ele fica sem informe
const comFalta = comum.filter(t => t !== a && t !== b).flatMap(t => DATAS_DA_AMOSTRA.map(d => [t, d]))
  .find(([t, d]) => { const r = comparacaoCarteira([a, b, t], d); return r.fundosComparaveis === 2 && r.fundos.find(f => f.ticker === t).informe === null; });
assert.ok(dataDeTodos && dataSemComparacao && comFalta, 'a amostra precisa de uma data com os dois fundos, uma sem comparação e uma em que um terceiro falta');
const MESES = ['2026-09', '2026-08', '2026-07', '2026-06'];
const cadastro = FUNDOS_PAPEL.map(f => f.ticker);
const pares = cadastro.flatMap(x => cadastro.filter(y => y !== x).flatMap(y => MESES.map(m => [x, y, m])));
const casoDoMes = situacao => pares.find(([x, y, m]) => comparacaoDividendos([x, y], m).situacao === situacao);
const comparavel = casoDoMes('COMPARAVEL'), incompativel = casoDoMes('BASES_INCOMPATIVEIS'), insuficiente = casoDoMes('DADOS_INSUFICIENTES');
assert.ok(comparavel && incompativel && insuficiente, 'a amostra precisa das três situações da comparação mensal');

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
    assert.match(await texto('#mensal tbody'), /não divulgado/, 'ativo total ausente dito por palavra');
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

    // 9. Comparações alinhadas, sem escolha: os dois formulários preservam os fundos e nenhuma delas mostra número.
    const dentro = (secao, seletor) => conta(`${secao} ${seletor}`);
    const colunasDe = secao => p.$$eval(`${secao} .comparar-tabela thead th a`, l => l.map(e => e.textContent));
    const escolher = async (secao, nome, valor) => {
      await p.select(`${secao} select[name=${nome}]`, valor);
      await Promise.all([p.waitForNavigation({ waitUntil: 'networkidle0' }), p.click(`${secao} .comparar-escolha button[type=submit]`)]);
    };
    assert.equal(await ir(`${ROTA}?fundos=${a},${b}`), 200);
    for (const secao of ['#data-base', '#mesmo-mes']) {
      assert.deepEqual(await p.$$eval(`${secao} form input[type=hidden][name=fundos]`, l => l.map(e => e.value)), [a, b], secao + ': o formulário leva os fundos');
      assert.equal(await dentro(secao, 'table'), 0);
      assert.equal(await dentro(secao, 'svg'), 0);
      assert.match(await texto(`${secao} .comparar-espera`), /não mostra número nenhum/);
      assert.match(await texto(`${secao} .carimbo-ausente`), /^Sem (data|mês) escolhid[ao]$/i);
      if (width < 500) assert.ok(await p.$$eval(`${secao} .comparar-escolha :is(select,button)`, l => l.every(e => e.getBoundingClientRect().height >= 44)));
    }
    assert.deepEqual(await p.$$eval('#data-base select[name=data] option', l => l.map(e => e.value).filter(Boolean)),
      DATAS_DA_AMOSTRA.filter(d => comparacaoCarteira([a, b], d).fundos.some(f => f.informe)), 'as datas que os fundos escolhidos têm');
    assert.match(await texto('#data-base select[name=data]'), new RegExp(dia(dataDeTodos) + ' · todos os 2 têm informe'));
    assert.match(await texto('#titulo-data-base'), /mesma data-base/);
    assert.match(await texto('#carteira'), /informe trimestral mais recente de cada fundo/);
    assert.match(await texto('#mensal'), /informe mensal mais recente de cada fundo/);
    assert.equal(await conta('.gf'), 4, 'sem data escolhida, só as figuras do informe mais recente');
    await semRolagem('alinhadas sem escolha');

    // 10. Mesma data-base pelo formulário (GET, sem depender de JavaScript): os dois fundos, em ordem alfabética.
    await escolher('#data-base', 'data', dataDeTodos);
    let url = new URL(p.url());
    assert.deepEqual(url.searchParams.getAll('fundos'), [a, b]);
    assert.equal(url.searchParams.get('data'), dataDeTodos);
    assert.equal(url.hash, '#data-base');
    const esperado = comparacaoCarteira([a, b], dataDeTodos);
    assert.deepEqual(await colunasDe('#data-base'), esperado.fundos.map(f => f.ticker));
    assert.match(await texto('#data-base .comparar-datas'), new RegExp('^Mesma data-base: ' + dia(dataDeTodos) + '\\. 2 de 2 fundos'));
    assert.match(await texto('#data-base .carimbo'), new RegExp('^Data-base ' + dia(dataDeTodos) + '$', 'i'));
    const corpoData = await p.$$eval('#data-base .comparar-tabela tbody tr', l => l.map(tr => [...tr.children].map(c => c.textContent.replace(/\s+/g, ' ').trim())));
    const linhaDe = rotulo => corpoData.find(l => l[0].startsWith(rotulo));
    assert.deepEqual(linhaDe('Posições declaradas').slice(1), esperado.fundos.map(f => String(f.metricas.posicoesDeclaradas)));
    assert.deepEqual(linhaDe('Valor declarado').slice(1), esperado.fundos.map(f => reaisEmMilhoes(f.metricas.valorDeclaradoReais)));
    assert.ok(linhaDe('CRI/CRA com código') && linhaDe('CRI/CRA sem código') && linhaDe('Tipo: '), 'totais por tipo e cobertura de código');
    for (const [i, f] of esperado.fundos.entries()) assert.match(linhaDe('Informe da data')[i + 1], new RegExp('Carteira ' + dia(dataDeTodos) + ' · v' + f.informe.versao));
    assert.ok(await p.$$eval('#data-base a[href^="https://"]', l => l.length >= 2 && l.every(e => new URL(e.href).hostname === 'dados.cvm.gov.br')));
    assert.equal(await dentro('#data-base', '.gf'), 2);
    assert.equal(await conta('.gf'), 6);
    assert.deepEqual(await colunas(), [a, b], 'as seções do informe mais recente continuam na ordem escolhida');
    assert.equal(await p.$eval('#selecao form input[type=hidden][name=data]', e => e.value), dataDeTodos, 'trocar os fundos preserva a data');
    assert.equal(await p.$eval('#mesmo-mes form input[type=hidden][name=data]', e => e.value), dataDeTodos);
    assert.doesNotMatch(await texto('.comparar'), /melhor|pior|recomendad[oa]\b|ranking/i);
    await semRolagem('mesma data-base');

    // 11. Um fundo sem informe na data: a coluna dele diz o motivo em toda linha, sem número; os demais seguem comparados.
    const [falta, dataFalta] = comFalta;
    assert.equal(await ir(`${ROTA}?fundos=${a},${b},${falta}&data=${dataFalta}`), 200);
    const ordem = await colunasDe('#data-base'), k = ordem.indexOf(falta) + 1;
    assert.deepEqual(ordem, [a, b, falta].sort());
    assert.match(await texto('#data-base .comparar-datas'), /2 de 3 fundos com carteira comparável nessa data\. A coluna de quem não tem diz o motivo\./);
    const colunaFalta = await p.$$eval('#data-base .comparar-tabela tbody tr', (l, n) => l.map(tr => tr.children[n].textContent.replace(/\s+/g, ' ').trim()), k);
    assert.match(colunaFalta[0], /^Sem informe nesta data$/i);
    for (const c of colunaFalta) { assert.doesNotMatch(c, /\d/, 'número na coluna do fundo sem informe: ' + c); assert.match(c, /informe/); }
    assert.equal(await p.$$eval('#data-base .comparar-tabela tbody tr', (l, n) => l.filter(tr => tr.children[n].querySelector('.nd')).length, k), colunaFalta.length - 2);
    assert.match(await texto('#data-base .gf'), new RegExp(falta + '\\s*sem informe nesta data'));
    assert.equal(await dentro('#data-base', 'svg [data-marca=fundo]'), 8, 'duas barras em cada versão de cada figura: o fundo sem informe não tem barra');
    await semRolagem('fundo sem informe na data');
    if (width < 500) assert.equal(await p.$eval('#data-base .table-wrap', e => e.scrollWidth > e.clientWidth), true, 'a região da tabela rola, a página não');

    // 12. Data em que a API diz que não há comparação: texto, motivo de cada fundo, nenhuma tabela e nenhum gráfico.
    assert.equal(await ir(`${ROTA}?fundos=${a},${b}&data=${dataSemComparacao}`), 200);
    assert.equal(await dentro('#data-base', '[data-estado=sem-comparacao]'), 1);
    assert.match(await texto('#data-base .peca-estado'), new RegExp('Sem comparação nesta data.*Não há comparação em ' + dia(dataSemComparacao)));
    assert.equal(await dentro('#data-base', 'table'), 0);
    assert.equal(await dentro('#data-base', 'svg'), 0);
    assert.equal(await dentro('#data-base', '.comparar-fatos li'), 2);
    assert.doesNotMatch(await texto('#data-base .comparar-fatos'), /R\$|%/);
    assert.equal(await conta('.gf'), 4);
    await semRolagem('sem comparação na data');

    // 13. Fundo que a API das comparações alinhadas não conhece: dito por escrito e deixado de fora do pedido.
    assert.equal(await ir(`${ROTA}?fundos=${novo.ticker},${b},${a}&data=${dataDeTodos}&mes=${comparavel[2]}`), 200);
    assert.match(await texto('#data-base .aviso'), new RegExp('^' + novo.ticker + ' não está no catálogo das comparações alinhadas'));
    assert.deepEqual(await colunasDe('#data-base'), [a, b].sort());
    assert.deepEqual(await colunas(), [novo.ticker, b, a]);
    await semRolagem('fundo fora do catálogo das alinhadas');

    // 14. Parâmetros inválidos e data que nenhum fundo tem: a página não quebra e não mostra número nessas seções.
    assert.equal(await ir(`${ROTA}?fundos=${a},${b}&data=2026-13-45&mes=${encodeURIComponent('<b>x</b>')}`), 200);
    assert.match(await texto('#data-base'), /A data pedida no endereço não é uma data válida: 2026-13-45\./);
    assert.match(await texto('#mesmo-mes'), /O mês pedido no endereço não é um mês válido: <b>x<\/b>\./);
    assert.equal(await conta('#data-base table, #mesmo-mes table, #data-base b, #mesmo-mes b'), 0);
    assert.equal(await ir(`${ROTA}?fundos=${a},${b}&data=2019-12-31&mes=2019-12`), 200);
    assert.equal(await dentro('#data-base', '[data-estado=sem-comparacao]'), 1);
    assert.match(await texto('#data-base select[name=data] option:checked'), /31\/12\/2019 · fora da lista/);
    assert.equal(await dentro('#mesmo-mes', '[data-estado=dados-insuficientes]'), 1);
    assert.equal(await conta('#data-base table, #mesmo-mes table'), 0);

    // 15. Mesmo mês, COMPARAVEL: números lado a lado na ordem escolhida, com a base comum e o documento de cada fundo.
    const [cx, cy, cm] = comparavel;
    assert.equal(await ir(`${ROTA}?fundos=${cx},${cy}&data=${dataDeTodos}`), 200);
    await escolher('#mesmo-mes', 'mes', cm);
    url = new URL(p.url());
    assert.deepEqual([url.searchParams.getAll('fundos'), url.searchParams.get('mes'), url.searchParams.get('data'), url.hash],
      [[cx, cy], cm, dataDeTodos, '#mesmo-mes'], 'o formulário do mês preserva os fundos e a data-base');
    const doMes = comparacaoDividendos([cx, cy], cm);
    assert.deepEqual(await colunasDe('#mesmo-mes'), [cx, cy]);
    assert.match(await texto('#mesmo-mes .comparar-datas'), new RegExp('^Mesmo mês: ' + mesCurto(cm) + '\\. Base comum: resultado '));
    const corpoMes = await p.$$eval('#mesmo-mes .comparar-tabela tbody tr', l => l.map(tr => [...tr.children].map(c => c.textContent.replace(/\s+/g, ' ').trim())));
    assert.deepEqual(corpoMes.find(l => l[0].startsWith('Cobertura')).slice(1),
      doMes.fundos.map(f => porcento(f.mes.coberturaFinanceira ?? f.mes.porCotaKinea.coberturaPorCotaPublicada)), 'a cobertura é a da API');
    assert.ok(await p.$$eval('#mesmo-mes a[href^="https://"]', l => l.length === 2 && l.every(e => new URL(e.href).hostname === 'fnet.bmfbovespa.com.br')));
    assert.equal(await dentro('#mesmo-mes', 'svg'), 0);
    await semRolagem('mesmo mês comparável');

    // 16. BASES_INCOMPATIVEIS e DADOS_INSUFICIENTES: o porquê, fundo a fundo, e nenhum número lado a lado.
    for (const [[x, y, m], estado, frase] of [[incompativel, 'bases-incompativeis', /os fundos publicam o resultado em bases diferentes/],
      [insuficiente, 'dados-insuficientes', /falta o mês validado ou a cobertura de pelo menos um fundo/]]) {
      assert.equal(await ir(`${ROTA}?fundos=${x},${y}&mes=${m}`), 200);
      assert.equal(await dentro('#mesmo-mes', `[data-estado=${estado}]`), 1);
      assert.match(await texto('#mesmo-mes .peca-estado'), new RegExp('Não há comparação em ' + mesCurto(m)));
      assert.match(await texto('#mesmo-mes .peca-estado'), frase);
      assert.equal(await dentro('#mesmo-mes', 'table'), 0);
      assert.deepEqual(await p.$$eval('#mesmo-mes .comparar-fatos li a', l => l.map(e => e.textContent)), [x, y]);
      assert.doesNotMatch(await texto('#mesmo-mes .comparar-fatos'), /R\$|%|\d,\d/);
      await semRolagem(estado);
    }

    assert.deepEqual(erros, []);
    await p.close();
    console.log(`${width} px, direção ${direcao}: estado inicial, 2 e 4 fundos, competências, remoção, limite, recusa, URL hostil, mesma data-base e mesmo mês conferidos.`);
  }
} finally { await navegador.close(); }
