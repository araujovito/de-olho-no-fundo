// E2E da ficha de um FII de papel (/fundos-papel/[ticker]), em 1366 e 390 px, contra o site rodando com a API de
// amostras (scripts/api-amostras.mjs) e SEM FUNDO_PAPEL_HISTORICO: o histórico tem de mostrar o estado honesto.
// O caderno "Histórico" tem duas partes: a carteira trimestral por data e versão (scripts/amostras-papel-historico.mjs),
// que existe, e a série mensal de patrimônio e cotistas, que não é servida.
// Os tickers daqui são os da amostra fictícia: KNCR11 (completo), MXRF11 (CRI/CRA sem código), KNSC11 (sem carteira),
// FICT11 (fora do cadastro conferido). Além deles, percorre todas as fichas que a amostra serve, quantas forem.
//
// Uso (da pasta frontend/): node scripts/papel-ficha-navegador.mjs http://127.0.0.1:3000
//   Sem Chromium: NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox.
import assert from 'node:assert/strict';
import puppeteer from 'puppeteer-core';
import { amostraFiisPapel } from './amostras-fiis-papel.mjs';

const base = process.argv[2] ?? 'http://127.0.0.1:3000';
const firefox = process.env.NAVEGADOR === 'firefox';
const navegador = await puppeteer.launch({ browser: firefox ? 'firefox' : 'chrome',
  executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium', args: firefox ? [] : ['--no-sandbox', '--disable-gpu'] });
const TODOS = amostraFiisPapel('/api/fundos/papel').map(f => f.ticker);
const INEXISTENTES = ['KNIP11', 'KNHY11', 'CVBI11'];

try {
  for (const [width, height] of [[1366, 900], [390, 844]]) {
    const p = await navegador.newPage();
    await p.setViewport({ width, height });
    p.setDefaultTimeout(120000); // máquina de CI carregada: a navegação pode passar dos 30 s padrão
    // O Firefox às vezes devolve a navegação sem a resposta; aí o status vem de uma nova consulta ao mesmo endereço.
    const ir = async caminho => {
      const resposta = await p.goto(base + caminho, { waitUntil: 'networkidle0' });
      return resposta ? resposta.status() : p.evaluate(() => fetch(location.href).then(r => r.status));
    };
    const texto = seletor => p.$eval(seletor, e => e.textContent);
    const existe = async seletor => (await p.$(seletor)) !== null;
    const semRolagem = async onde => assert.equal(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), true,
      onde + ': a página rola na horizontal em ' + width + ' px');
    const cadernos = () => p.$$eval('.papel section.caderno', s => s.map(e => e.id));
    // a versão do gráfico que está à vista (larga ou compacta) de cada figura da seção
    const figurasVisiveis = seletor => p.$$eval(seletor + ' figure.gf', fs => fs.map(f => ({ grafico: f.dataset.grafico,
      visiveis: [...f.querySelectorAll(':scope > svg')].filter(s => getComputedStyle(s).display !== 'none').length })));

    // ---- KNCR11: ficha completa
    assert.equal(await ir('/fundos-papel/KNCR11'), 200);
    assert.equal((await p.$$('h1')).length, 1, 'um único h1');
    assert.match(await texto('h1'), /KNCR11/);
    assert.equal(await p.title().then(t => t.startsWith('KNCR11: dados e carteira')), true);
    assert.deepEqual(await cadernos(), ['patrimonio', 'composicao', 'concentracao', 'principais', 'vencimentos',
      'credito', 'conciliacao', 'dividendos', 'historico', 'carteira', 'identidade']);
    // as três peças de acompanhamento: a amostra traz radar e conciliação revisada para este fundo; dividendo não tem
    // endpoint e só pode dizer que não há acompanhamento
    assert.match(await texto('#credito'), /Não verificado/i);
    assert.match(await texto('#credito'), /não conclui nada sobre o fundo/);
    assert.match(await texto('#conciliacao'), /Resumo revisado das fontes coletadas/);
    // resultado e distribuição: este fundo tem série por cota na amostra; a base e os meses sem fonte ficam escritos
    assert.match(await texto('#dividendos'), /resultado por cota publicado na tabela da gestora/);
    assert.match(await texto('#dividendos'), /Meses do intervalo sem fonte validada: 06\/2026/);
    assert.equal(await p.$$eval('#dividendos .peca-dividendo table tbody tr', l => l.length), 3);
    // peças novas nos cadernos: resultado trimestral, eventos com documento; cada uma diz o próprio estado
    assert.equal(await p.$eval('#dividendos .peca-trimestral', e => e.dataset.estado), 'com-dados');
    assert.equal(await p.$eval('#credito .peca-eventos', e => e.dataset.estado), 'com-dados');
    assert.ok(await p.$$eval('#credito [data-evento]', l => l.length) > 0, 'eventos listados com documento');
    assert.match(await texto('.boletim-cab'), /16\.706\.958\/0001-32/);
    assert.match(await texto('.boletim-cab'), /não demonstram pagamento nem risco de calote/);
    assert.match(await texto('.boletim-cab'), /Emissor não é necessariamente o devedor/);
    assert.deepEqual(await p.$$eval('.boletim-cab .carimbo', c => c.map(e => e.textContent)), ['Mensal 11/2026 · v1', 'Carteira 30/09/2026 · v1']);
    assert.equal(await p.$eval('.acoes-ficha a', a => a.getAttribute('href')), '/fundos-papel/comparar?fundos=KNCR11');
    assert.equal(await p.$eval('.expediente a', a => a.getAttribute('href')), '/fundos-papel');
    assert.match(await texto('#patrimonio'), /11\/2026/);
    assert.match(await texto('#patrimonio .destaques'), /Patrimônio líquido.*1\.685,00.*Ativo total.*1\.702,00.*Cota patrimonial.*101,37.*não é preço de bolsa.*Cotistas.*60\.350/s);
    assert.equal(await p.$$eval('#patrimonio .pontilhada .calculo', l => l.length), 2, 'PL por cotista e ativo sobre PL marcados como cálculo');
    assert.match(await texto('#patrimonio .calculo'), /PL por cotista.*27\.920,46/s);
    for (const [secao, grafico] of [['#composicao', 'composicao'], ['#concentracao', 'concentracao'], ['#vencimentos', 'vencimentos']])
      assert.deepEqual(await figurasVisiveis(secao), [{ grafico, visiveis: 1 }], secao + ': uma figura, uma versão à vista');
    assert.match(await texto('#composicao'), /Essa soma não é o PL/);
    assert.equal(await p.$$eval('#composicao table tbody tr', l => l.length), 4);
    assert.match(await texto('#composicao table'), /CRI\/CRA.*9.*1\.573,00.*93,4%/s);
    assert.match(await texto('#concentracao'), /por posição declarada, não por devedor/);
    assert.match(await texto('#concentracao figure desc'), /Maior posição: 24,9% da soma.*10 maiores posições: 96,9% da soma/s);
    assert.equal(await p.$$eval('#principais tbody tr', l => l.length), 10);
    assert.match(await p.$eval('#principais tbody tr', l => l.textContent), /26A1007919.*CRI\/CRA.*Emissor fictício B.*20\/08\/2029.*420,00.*24,9%/s);
    assert.equal(await p.$$eval('#principais .barra .hachurada', l => l.length), 0, 'todos os CRI/CRA do KNCR11 têm código');
    assert.match(await texto('#vencimentos'), /Sem data declarada.*147,00.*3 posições/s);
    assert.match(await texto('#vencimentos'), /Ausência de data não é prazo desconhecido de crédito/);
    // histórico: sem série servida, o estado honesto e nenhum gráfico
    assert.match(await texto('#historico'), /A série mês a mês ainda não é servida/);
    assert.match(await texto('#historico'), /11\/2026 · v1.*30\/09\/2026 · v1.*ainda não servida/s);
    assert.equal(await existe('#historico .historico-mensal figure'), false, 'não se desenha gráfico de série mensal com um ponto');
    // histórico trimestral: datas e versões importadas, gráfico do valor declarado e o informe mais recente aberto
    assert.match(await texto('#historico'), /O que existe aqui: os totais da carteira.*O que não existe: a série mês a mês de patrimônio e de cotistas/s);
    assert.equal(await texto('#historico .caderno-cab .carimbo'), '4 datas trimestrais');
    assert.equal(await p.$$eval('#historico .historico-informes tbody tr', l => l.length), 5, 'quatro datas, uma delas com duas versões');
    assert.deepEqual(await p.$$eval('#historico .historico-informes tbody a[href^="/fundos-papel/"]', l => l.map(a => a.getAttribute('href'))),
      ['2026-09-30', '2026-06-30', '2026-03-31', '2025-09-30'].map(d => '/fundos-papel/KNCR11?historico=' + d + '#historico-informe'));
    assert.match(await texto('#historico .historico-informes'), /mais recente das 2.*substituída pela versão 2/s);
    assert.equal(await p.$eval('#historico .historico-informes a[aria-current]', a => a.textContent), '30/09/2026');
    assert.deepEqual(await figurasVisiveis('#historico'), [{ grafico: 'valordeclarado', visiveis: 1 }], 'uma figura, uma versão à vista');
    assert.match(await texto('#historico figure desc'), /31\/12\/2025, sem informe importado.*não o patrimônio líquido/s);
    assert.match(await texto('#historico-informe'), /Informe de 30\/09\/2026/);
    // a data mais recente do histórico é a carteira dos outros cadernos: mesmos totais
    assert.match(await texto('#historico .historico-informe'), /Total gravado no informe.*12.*1\.685,00/s);
    assert.match(await texto('#historico .historico-informe'), /Nenhuma lacuna informada para este informe/);
    assert.equal(await existe('#historico [data-aviso]'), false);
    assert.match(await texto('#carteira'), /30\/09\/2026/);
    assert.equal(await p.$$eval('#carteira table tbody tr', l => l.length), 12);
    assert.deepEqual(await p.$$eval('nav.nesta-pagina a', l => [...new Set(l.map(a => a.getAttribute('href')))]),
      ['#patrimonio', '#composicao', '#concentracao', '#principais', '#vencimentos', '#credito', '#conciliacao', '#dividendos',
        '#historico', '#carteira', '#identidade']);
    await semRolagem('KNCR11');
    if (width < 500) assert.equal(await p.$eval('#carteira .table-wrap', e => e.scrollWidth > e.clientWidth && getComputedStyle(e).overflowX === 'auto'), true,
      'no celular é a região da tabela que rola');

    // ---- histórico: a data se troca por link, sem JavaScript, e a página volta para o informe aberto
    await p.click('#historico .historico-informes a[href*="historico=2026-06-30"]');
    await p.waitForFunction(() => location.search.includes('historico=2026-06-30') && document.readyState === 'complete');
    assert.equal(await p.evaluate(() => location.hash), '#historico-informe');
    assert.match(await texto('#historico-informe'), /Informe de 30\/06\/2026/);
    assert.match(await texto('#historico .historico-informe'), /Versão 2, a mais recente das 2 importadas desta data.*Total gravado no informe.*11.*1\.606,08/s);
    assert.equal(await p.$eval('#historico .historico-informes a[aria-current]', a => a.textContent), '30/06/2026');
    assert.equal(await p.$eval('#historico .historico-informe', e => e.dataset.referencia + ' v' + e.dataset.versao), '2026-06-30 v2');
    // os outros cadernos continuam no informe mais recente
    assert.deepEqual(await p.$$eval('.boletim-cab .carimbo', c => c.map(e => e.textContent)), ['Mensal 11/2026 · v1', 'Carteira 30/09/2026 · v1']);
    assert.equal(await p.$$eval('#carteira table tbody tr', l => l.length), 12);
    assert.match(await texto('#composicao table'), /CRI\/CRA.*9.*1\.573,00.*93,4%/s);
    await semRolagem('KNCR11 em 30/06/2026');
    // pedido de data sem informe, texto que não é data e parâmetro repetido: a página não quebra e cai na mais recente
    assert.equal(await ir('/fundos-papel/KNCR11?historico=2025-12-31'), 200);
    assert.match(await texto('#historico [data-aviso="inexistente"]'), /pediu 31\/12\/2025.*informe mais recente, de 30\/09\/2026/s);
    assert.match(await texto('#historico-informe'), /Informe de 30\/09\/2026/);
    for (const ruim of ['?historico=ontem', '?historico=2026-06-31', '?historico=2026-06-30&historico=2026-03-31', '?historico=%3Cb%3E']) {
      assert.equal(await ir('/fundos-papel/KNCR11' + ruim), 200, ruim);
      assert.match(await texto('#historico [data-aviso="invalido"]'), /data que não foi reconhecida/, ruim);
      assert.match(await texto('#historico .historico-informe'), /Total gravado no informe.*12.*1\.685,00/s, ruim);
    }
    assert.equal(await ir('/fundos-papel/KNCR11?historico='), 200);
    assert.equal(await existe('#historico [data-aviso]'), false, 'parâmetro vazio é como não pedir');

    // ---- histórico: lacunas que a API informa, ditas por extenso
    assert.equal(await ir('/fundos-papel/MXRF11?historico=2026-06-30'), 200);
    assert.match(await texto('#historico .historico-informe'), /Sem código identificado.*313,50.*2 posições/s);
    assert.match(await texto('#historico .peca-lacunas'), /Ao menos uma linha de CRI ou CRA está sem código identificado no informe/);
    await semRolagem('MXRF11 em 30/06/2026');
    const comSemPosicoes = 'HCTR11', comDivergencia = 'IRIM11'; // fundos da amostra com esses dois casos em 30/06/2026
    assert.equal(await ir('/fundos-papel/' + comSemPosicoes + '?historico=2026-06-30'), 200);
    assert.match(await texto('#historico .historico-informe'), /importado sem linhas de posições\. Isso não prova que a carteira estivesse vazia/);
    assert.equal(await existe('#historico .historico-informe table'), false, 'sem posições, nenhuma tabela de totais');
    assert.match(await texto('#historico figure desc'), /30\/06\/2026, informe sem posições/);
    assert.equal(await ir('/fundos-papel/' + comDivergencia + '?historico=2026-06-30'), 200);
    assert.match(await texto('#historico .historico-informe'), /Total gravado no informe.*8.*Soma das linhas disponíveis \(cálculo\).*7/s);
    assert.match(await texto('#historico .peca-lacunas'), /difere do total gravado no informe.*sem o número de registro do arquivo de origem/s);
    await semRolagem(comDivergencia + ' em 30/06/2026');

    // ---- carteira: ordenação, recortes e busca (mesma semântica de URL de antes)
    assert.equal(await ir('/fundos-papel/KNCR11?ordem=valor'), 200);
    assert.match(await p.$eval('#carteira table tbody tr', l => l.textContent), /26A1007919/);
    assert.equal(await p.$eval('#ordem-titulo', e => e.value), 'valor');
    assert.equal(await ir('/fundos-papel/KNCR11?recorte=credito'), 200);
    assert.equal(await p.$$eval('#carteira table tbody tr', l => l.length), 9);
    assert.match(await texto('#carteira'), /9 de 12 posições/);
    assert.equal(await ir('/fundos-papel/KNCR11?busca=fict%C3%ADcio%20sem%20classe'), 200);
    assert.equal(await p.$$eval('#carteira table tbody tr', l => l.length), 1);
    assert.equal(await p.$$eval('#principais tbody tr', l => l.length), 10, 'o filtro não muda os outros cadernos');
    // o formulário filtra e volta para a seção da carteira
    await p.select('#recorte-titulo', 'sem-codigo');
    await p.click('#carteira form button[type=submit]');
    await p.waitForFunction(() => location.search.includes('recorte=sem-codigo') && document.readyState === 'complete');
    assert.equal(await p.evaluate(() => location.hash), '#carteira');
    assert.match(p.url(), /recorte=sem-codigo/);
    assert.match(await texto('#carteira'), /Nenhuma posição corresponde ao filtro/);

    // ---- MXRF11: CRI/CRA sem código reconhecido
    assert.equal(await ir('/fundos-papel/MXRF11'), 200);
    assert.match(await texto('#carteira'), /Código não identificado/);
    assert.match(await texto('#principais'), /Código não identificado/);
    assert.equal(await p.$$eval('#principais .barra .hachurada', l => l.length), 4, 'quatro CRI/CRA sem código entre os maiores');
    assert.notEqual(await p.$eval('#principais .barra .hachurada', e => getComputedStyle(e).backgroundImage), 'none', 'hachura desenhada');
    assert.match(await texto('#composicao'), /CRI\/CRA sem código reconhecido.*484,00.*4 posições/s);
    assert.match(await texto('#composicao table'), /Outros/);
    assert.match(await texto('#concentracao figure desc'), /10 maiores posições: não se aplica \(carteira com 8 posições\)/);
    await semRolagem('MXRF11');
    assert.equal(await ir('/fundos-papel/MXRF11?recorte=sem-codigo'), 200);
    assert.match(await texto('#carteira'), /carteira completa/);
    assert.equal(await p.$$eval('#carteira table tbody tr', l => l.length), 4);
    assert.equal(await ir('/fundos-papel/MXRF11?busca=POSICAO_INEXISTENTE'), 200);
    assert.match(await texto('#carteira'), /Nenhuma posição corresponde ao filtro/);
    assert.equal(await existe('#carteira table'), false);

    // ---- KNSC11: sem informe trimestral; um aviso só, e nada de seção vazia
    assert.equal(await ir('/fundos-papel/KNSC11'), 200);
    assert.deepEqual(await cadernos(), ['patrimonio', 'credito', 'conciliacao', 'dividendos', 'historico', 'carteira', 'identidade']);
    assert.match(await texto('#credito'), /Sem informe trimestral importado.*nada foi estimado/s);
    assert.match(await texto('#conciliacao'), /Sem informe trimestral importado/);
    assert.match(await texto('#dividendos'), /Sem série validada.*nada foi estimado/s);
    assert.equal(await existe('#dividendos .peca-dividendo'), false, 'sem série mensal, nenhuma tabela mensal');
    assert.equal(await existe('#credito svg, #conciliacao svg'), false, 'estado sem dado não desenha barra');
    assert.match(await texto('#carteira'), /Sem informe trimestral importado.*Não é possível afirmar que a carteira esteja vazia/s);
    assert.equal(await p.$$eval('.papel .aviso', l => l.length), 1, 'um aviso, não cinco');
    assert.equal(await existe('.papel figure'), false);
    assert.match(await texto('#patrimonio .destaques'), /512,00/);
    assert.match(await texto('#historico'), /Informe trimestral disponível.*nenhum importado/s);
    // histórico trimestral sem informes: estado por extenso, sem tabela, sem gráfico e sem número inventado
    assert.equal(await texto('#historico .caderno-cab .carimbo'), 'Sem histórico trimestral');
    assert.match(await texto('#historico [data-estado="sem-informes"]'), /Sem informes trimestrais.*Nenhum informe trimestral deste fundo foi importado.*Nada foi estimado/s);
    assert.equal(await existe('#historico table, #historico figure, #historico-informe'), false);
    assert.equal(await ir('/fundos-papel/KNSC11?historico=2026-06-30'), 200);
    assert.match(await texto('#historico [data-estado="sem-informes"]'), /Sem informes trimestrais/);
    assert.equal(await p.$$eval('.papel .aviso', l => l.length), 1, 'o pedido de data não cria aviso novo');
    assert.deepEqual(await p.$$eval('.boletim-cab .carimbo', c => c.map(e => e.textContent)), ['Mensal 11/2026 · v1', 'Sem informe trimestral']);
    await semRolagem('KNSC11');

    // ---- FICT11: fundo fora do cadastro conferido, servido pela API
    assert.equal(await ir('/fundos-papel/FICT11'), 200);
    assert.match(await texto('h1'), /FICT11/);
    assert.match(await texto('#patrimonio'), /10\/2026/);
    assert.equal(await p.$$eval('#patrimonio .destaques > div', ds => ds.find(d => d.querySelector('dt').textContent === 'Ativo total').querySelector('dd .nd')?.textContent),
      'não divulgado');
    assert.match(await texto('#concentracao figure desc'), /5 maiores posições: não se aplica \(carteira com 4 posições\).*10 maiores posições: não se aplica/s);
    assert.match(await p.$eval('#concentracao figure details', e => e.textContent), /10 maiores posições.*não se aplica/s);
    assert.equal(await p.$$eval('#principais tbody tr', l => l.length), 4);
    assert.equal(await p.$$eval('#principais .barra .hachurada', l => l.length), 1);
    // a API não serve histórico para fundo fora do cadastro dela (404): a ficha diz isso e segue com o resto
    assert.match(await texto('#historico [data-estado="nao-disponivel"]'), /Histórico não disponível.*Nada foi estimado/s);
    assert.equal(await existe('#historico .historico-informes'), false);
    assert.equal(await p.$$eval('#carteira table tbody tr', l => l.length), 4);
    await semRolagem('FICT11');

    // ---- rota: minúsculas valem; ticker que a API não conhece é 404
    assert.equal(await ir('/fundos-papel/kncr11'), 200);
    assert.match(await texto('h1'), /KNCR11/);
    assert.equal(await p.$$eval('#carteira table tbody tr', l => l.length), 12);
    for (const t of INEXISTENTES) assert.equal(await ir('/fundos-papel/' + t), 404, t + ' não tem ficha');

    // ---- identidade: só o fundo cuja resposta traz o campo ganha o caderno e a entrada no índice
    const comIdentidade = TODOS.filter(t => amostraFiisPapel('/api/fundos/papel/' + t)?.identidade);
    const comAlias = comIdentidade.find(t => amostraFiisPapel('/api/fundos/papel/' + t).identidade.aliases.length > 0);
    assert.ok(comIdentidade.length > 0 && comIdentidade.length < TODOS.length, 'a amostra precisa dos dois casos');
    for (const t of TODOS) {
      assert.equal(await ir('/fundos-papel/' + t), 200, t);
      assert.equal(await existe('#identidade'), comIdentidade.includes(t), t + ': caderno de identidade');
    }
    assert.equal(await ir('/fundos-papel/' + comAlias), 200);
    assert.match(await texto('#identidade'), /não verificação permanente/);
    assert.match(await texto('#identidade'), /Antes negociado como [A-Z]{4}\d{2}/);
    assert.match(await texto('#patrimonio'), /Cotas emitidas[\s.]*[\d.]+,\d{3}/, 'cotas emitidas com as três casas do texto exato');
    assert.match(await texto('#identidade'), /BRFICTCTF000/);

    // ---- todas as fichas que a amostra serve, quantas forem
    for (const t of TODOS) {
      assert.equal(await ir('/fundos-papel/' + t), 200, t);
      assert.equal((await p.$$('h1')).length, 1, t + ': um único h1');
      assert.match(await texto('h1'), new RegExp(t), t);
      assert.equal(await existe('#patrimonio'), true, t);
      await semRolagem(t);
      assert.equal(await ir('/fundos-papel/' + t + '?direcao=z'), 200, t + ' em Z');
      await semRolagem(t + ' (direção Z)');
      await ir('/fundos-papel/' + t + '?direcao=atual');
    }
    await p.close();
    console.log(width + ' px: ' + TODOS.length + ' fichas; cadernos, figuras, lacunas, histórico trimestral, filtros da carteira, direção Z e 404 conferidos.');
  }
} finally { await navegador.close(); }
