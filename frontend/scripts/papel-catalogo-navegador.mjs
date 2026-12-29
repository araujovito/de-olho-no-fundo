// E2E do catálogo de FIIs de papel (/fundos-papel), no computador e no celular, contra a API de amostras
// (scripts/api-amostras.mjs). O esperado é derivado da própria amostra: vale com qualquer número de fundos.
// Uso (da pasta frontend/): node scripts/papel-catalogo-navegador.mjs http://127.0.0.1:3000
//   Sem Chromium: NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox.
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
import { amostraFiisPapel } from './amostras-fiis-papel.mjs';
import { FUNDOS_PAPEL } from '../app/fundos-papel.mjs';

const base = process.argv[2] ?? 'http://127.0.0.1:3000';
const firefox = process.env.NAVEGADOR === 'firefox';
const navegador = await puppeteer.launch({ browser: firefox ? 'firefox' : 'chrome',
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium', args: firefox ? [] : ['--no-sandbox', '--disable-gpu'] });

const amostra = amostraFiisPapel('/api/fundos/papel');
const esperados = amostra.map(f => f.ticker).sort();
const semCarteira = amostra.filter(f => f.trimestral === null).map(f => f.ticker).sort();
const porPatrimonio = [...amostra].sort((a, b) => b.mensal.patrimonioLiquido - a.mensal.patrimonioLiquido).map(f => f.ticker);
const foraDoCadastro = esperados.filter(t => !FUNDOS_PAPEL.some(f => f.ticker === t));
const [primeiro, segundo] = esperados;
assert.ok(esperados.length >= 2 && semCarteira.length >= 1 && foraDoCadastro.length >= 1, 'a amostra cobre os estados do teste');

let passo = 'início';
try {
  for (const [width, height] of [[1366, 900], [390, 844]]) {
    const contexto = await navegador.createBrowserContext();
    const p = await contexto.newPage();
    await p.setViewport({ width, height });
    // máquina de CI carregada: folga nas esperas, em vez de falhar por lentidão
    p.setDefaultTimeout(90_000); p.setDefaultNavigationTimeout(90_000);
    // o Firefox às vezes devolve a navegação sem resposta logo depois de outra navegação: tenta de novo uma vez
    const ir = async caminho => {
      const ida = () => p.goto(base + caminho, { waitUntil: 'load' });
      return ((await ida()) ?? (await ida()))?.status() ?? null;
    };
    const listados = () => p.$$eval('.verbetes .verbete h3 a', as => as.map(a => a.textContent.trim()));
    const semRolagem = () => p.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1);
    // a página rola com suavidade (scroll-behavior) e o clique do Firefox não espera a rolagem: traz o alvo antes
    const clicar = async seletor => {
      await p.$eval(seletor, e => e.scrollIntoView({ block: 'center', behavior: 'instant' }));
      await p.click(seletor);
    };
    // envio de formulário: espera o endereço mudar e a página nova terminar de carregar (mais estável no Firefox do
    // que esperar o evento de navegação, que às vezes se resolve com a navegação anterior)
    const enviar = async seletor => {
      const antes = p.url();
      await clicar(seletor);
      await p.waitForFunction(a => location.href !== a && document.readyState === 'complete', {}, antes);
    };

    // lista inteira, vinda da API (inclusive o fundo que o cadastro do frontend não conhece), na ordem do ticker
    passo = `${width} px: lista inteira`;
    assert.equal(await ir('/fundos-papel'), 200);
    assert.equal(await p.$$eval('h1', hs => hs.length), 1);
    assert.ok(await p.$eval('h1', e => e.textContent.includes('FIIs de papel')));
    assert.deepEqual(await listados(), esperados);
    for (const t of foraDoCadastro) assert.ok(await p.$(`.verbete a[href="/fundos-papel/${t}"]`), t + ' tem link para a ficha');
    assert.ok(await p.$eval('#fundos .data-base', (e, n) => e.textContent.trim() === n + ' fundos', esperados.length));
    assert.ok(!(await p.$eval('main', e => /pilotos?/i.test(e.textContent))), 'a página não fala em pilotos');
    assert.ok(await p.$('main a[href="/"]'), 'link para o RURA11 preservado');
    assert.equal(await semRolagem(), true, 'sem rolagem horizontal');

    // verbete: cada número sob o carimbo do seu informe; o que falta é dito, nunca zero
    passo = `${width} px: verbete`;
    const verbete = t => p.$$eval('.verbete', (vs, tk) => vs.find(v => v.querySelector('h3').textContent.trim() === tk)?.innerText ?? '', t);
    for (const f of amostra) {
      const txt = (await verbete(f.ticker)).toUpperCase();
      assert.ok(txt.includes('PATRIMÔNIO LÍQUIDO') && txt.includes('COTISTAS') && txt.includes('SOMA DAS POSIÇÕES'), f.ticker);
      const [ano, mes] = f.mensal.competencia.split('-');
      assert.ok(txt.includes(`MENSAL ${mes}/${ano}`), f.ticker + ': carimbo do informe mensal');
      if (f.trimestral) assert.ok(txt.includes('CARTEIRA ' + f.trimestral.dataReferencia.split('-').reverse().join('/')), f.ticker);
      else {
        assert.ok(txt.includes('SEM INFORME TRIMESTRAL'), f.ticker + ': carimbo tracejado');
        assert.equal((txt.match(/NÃO DIVULGADO/g) ?? []).length, 2, f.ticker + ': posições e soma não divulgadas');
      }
    }
    for (const t of semCarteira) assert.ok(await p.$$eval('.verbete', (vs, tk) => {
      const v = vs.find(x => x.querySelector('h3').textContent.trim() === tk);
      return v.querySelectorAll('.nd').length === 2 && !!v.querySelector('.carimbo-ausente');
    }, t));

    // gráfico: uma barra por fundo na versão visível, e os meses diferentes ditos
    passo = `${width} px: gráfico`;
    const meses = new Set(amostra.map(f => f.mensal.competencia));
    assert.equal(await p.$$eval('#patrimonio svg', ss => ss.filter(s => getComputedStyle(s).display !== 'none')
      .map(s => s.querySelectorAll('[data-marca="patrimonio"]').length)).then(n => n.join()), String(esperados.length));
    assert.equal(await p.$eval('#patrimonio', e => /meses diferentes/i.test(e.textContent)), meses.size > 1);

    // busca
    passo = `${width} px: busca`;
    await p.type('#busca-papel', primeiro.toLowerCase());
    await enviar('form.recorte button[type=submit]');
    assert.deepEqual(await listados(), [primeiro]);
    assert.ok(await p.$eval('#fundos .data-base', (e, n) => e.textContent.trim() === `1 de ${n} fundos`, esperados.length));
    assert.ok(await p.$('form.recorte a.limpar[href="/fundos-papel"]'), 'link para limpar o recorte');
    assert.equal(await ir('/fundos-papel?busca=NENHUM_FUNDO_ASSIM'), 200);
    assert.deepEqual(await listados(), []);
    assert.ok(await p.$eval('#fundos', e => e.textContent.includes('Nenhum fundo corresponde a este recorte')));

    // filtro e classificação pelos controles; valor inválido na URL cai no padrão
    passo = `${width} px: filtro e classificação`;
    assert.equal(await ir('/fundos-papel'), 200);
    await p.select('#filtro-papel', 'sem-carteira');
    await enviar('form.recorte button[type=submit]');
    assert.match(p.url(), /filtro=sem-carteira/);
    assert.deepEqual(await listados(), semCarteira);
    assert.equal(await ir('/fundos-papel'), 200);
    await p.select('#ordem-papel', 'patrimonio');
    await enviar('form.recorte button[type=submit]');
    assert.match(p.url(), /ordem=patrimonio/);
    assert.deepEqual(await listados(), porPatrimonio);
    assert.equal(await p.$eval('#ordem-papel', e => e.value), 'patrimonio');
    assert.equal(await ir('/fundos-papel?filtro=inexistente&ordem=__proto__'), 200);
    assert.deepEqual(await listados(), esperados);
    assert.equal(await p.$('form.recorte a.limpar'), null);
    assert.equal(await semRolagem(), true);

    // limite: no quinto fundo as caixas livres ficam indisponíveis (só quando a amostra tem mais de quatro)
    passo = `${width} px: limite`;
    if (esperados.length > 4) {
      for (const t of esperados.slice(0, 4)) await clicar(`input[name="fundos"][value="${t}"]`);
      await p.waitForFunction(t => document.querySelector(`input[name="fundos"][value="${t}"]`).disabled, {}, esperados[4]);
      assert.ok(await p.$eval('.comparar-estado', e => e.textContent.includes('até 4 fundos')));
    }

    // seleção para o comparador: formulário GET próprio, sem aninhar no da busca
    passo = `${width} px: seleção para o comparador`;
    assert.equal(await ir('/fundos-papel'), 200);
    assert.equal(await p.$$eval('form form', fs => fs.length), 0);
    assert.equal(await p.$eval(`input[name="fundos"][value="${primeiro}"]`, e => e.labels[0].textContent.replace(/\s+/g, ' ').trim()), 'Comparar ' + primeiro);
    // com JavaScript, o botão espera dois fundos (a espera cobre o tempo de o componente de cliente assumir)
    await p.waitForFunction(() => document.querySelector('#comparar-fundos button[type=submit]').disabled);
    await clicar(`input[name="fundos"][value="${primeiro}"]`);
    await clicar(`input[name="fundos"][value="${segundo}"]`);
    await p.waitForFunction(() => !document.querySelector('#comparar-fundos button[type=submit]').disabled);
    assert.ok(await p.$eval('.comparar-estado', e => e.textContent.startsWith('2 de 4 marcados')));
    // a rota do comparador é de outra área: confere-se só o endereço de destino
    await enviar('#comparar-fundos button[type=submit]');
    const destino = new URL(p.url());
    assert.equal(destino.pathname, '/fundos-papel/comparar');
    assert.deepEqual(destino.searchParams.getAll('fundos'), [primeiro, segundo]);

    // sem JavaScript: o HTML que sai do servidor já é o formulário GET inteiro, com as caixas e o botão liberado
    passo = `${width} px: sem JavaScript`;
    const html = await (await fetch(base + '/fundos-papel')).text();
    const form = /<form id="comparar-fundos"[^>]*>([\s\S]*?)<\/form>/.exec(html);
    assert.ok(form && /action="\/fundos-papel\/comparar"/.test(form[0]) && /method="get"/i.test(form[0]));
    assert.deepEqual([...form[1].matchAll(/<input type="checkbox"[^>]*name="fundos"[^>]*value="([A-Z0-9]+)"/g)].map(m => m[1]), esperados);
    const botao = /<button type="submit"[^>]*>Comparar selecionados<\/button>/.exec(form[1]);
    assert.ok(botao && !/\bdisabled\b/.test(botao[0]) && !/<input[^>]*\bdisabled\b/.test(form[1]));

    await contexto.close();
    console.log(`${width} px: ${esperados.length} fundos, busca, filtro, classificação, ausências, gráfico e seleção conferidos.`);
  }
} catch (erro) {
  console.error('Falhou em: ' + passo);
  throw erro;
} finally { await navegador.close(); }
