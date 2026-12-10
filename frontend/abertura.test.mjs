import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { Analise, DF_JUNHO, FontesDaAnalise, NOTA_21, NotaAuditoria, RESSALVA, notaDaAuditoria, numerosDaAnalise, textosDaNota }
  from './app/abertura.mjs';
import { normalizarExposicao } from './app/devedores.mjs';
import { amostra as informes } from './app/dados.mjs';

const exposicaoDe = c => normalizarExposicao(JSON.parse(readFileSync(
  new URL('./scripts/amostras/exposicao-' + c + '.json', import.meta.url), 'utf8')));
const outubro = exposicaoDe('2026-10');
const informe = informes[0];
const texto = html => html.replace(/<[^>]+>/g, ' ').replace(/&quot;/g, '"').replace(/&amp;/g, '&').replace(/\s+/g, ' ');
const PERDA = /perda|preju[ií]zo|calote|inadimpl|default|calot/i;

test('amostra: o relatório mais recente é de 10/2026 e a CDA ligada, de 09/2026', () => {
  assert.equal(outubro.competencia, '2026-10');
  assert.equal(outubro.relatorio.documentoId, 1385016);
  assert.equal(outubro.ligacao.competenciaCda, '2026-09');
  assert.equal(informe.competencia, '2026-10-01');
});

test('nota cita duas fontes distintas, com documentos, links e datas-base diferentes', () => {
  const nota = notaDaAuditoria(outubro);
  assert.equal(nota.fontes.length, 2);
  const [pos, df] = nota.fontes;
  assert.notEqual(pos.documentoId, df.documentoId);
  assert.notEqual(pos.url, df.url);
  assert.notEqual(pos.dataBase, df.dataBase.slice(0, 7));
  assert.equal(pos.dataBaseTexto, '10/2026');
  assert.equal(df.dataBaseTexto, '30/06/2026');
  assert.equal(df.documentoId, DF_JUNHO.documentoId);
  assert.equal(nota.mesmoMes, false);

  const html = renderToStaticMarkup(h(NotaAuditoria, { exposicao: outubro }));
  const fontes = [...html.matchAll(/<li data-fonte="(\w+)">(.*?)<\/li>/g)];
  assert.deepEqual(fontes.map(m => m[1]), ['posicoes', 'auditoria'], 'as duas fontes em itens separados');
  assert.match(fontes[0][2], /href="https:\/\/fnet\.bmfbovespa\.com\.br\/fnet\/publico\/exibirDocumento\?id=1385016"/);
  assert.match(fontes[0][2], /data-base <strong>10\/2026<\/strong>/);
  assert.match(fontes[0][2], /<code>1385016<\/code>/);
  assert.match(fontes[1][2], /href="https:\/\/fnet\.bmfbovespa\.com\.br\/fnet\/publico\/downloadDocumento\?id=1329258"/);
  assert.match(fontes[1][2], /data-base <strong>30\/06\/2026<\/strong>/);
  assert.match(fontes[1][2], /<code>1329258<\/code>/);
  assert.doesNotMatch(fontes[0][2], /1329258/, 'cada fonte no seu item');
  assert.doesNotMatch(fontes[1][2], /1385016/);
});

test('nota diz que as datas são diferentes e não estende a DF de junho ao mês do relatório', () => {
  const t = texto(renderToStaticMarkup(h(NotaAuditoria, { exposicao: outubro })));
  assert.match(t, /datas diferentes/);
  assert.match(t, /não informam a situação dessas posições em 10\/2026/);
  assert.match(t, /não presume que as provisões de junho continuavam valendo em 10\/2026/);
  assert.match(t, /exposição que a gestora informa/);
});

test('nota não usa termos de perda (texto renderizado e textos de cada caso)', () => {
  for (const c of ['2026-10', '2026-09', '2026-06']) {
    const t = texto(renderToStaticMarkup(h(NotaAuditoria, { exposicao: exposicaoDe(c) })));
    assert.doesNotMatch(t, PERDA, c);
  }
  for (const c of NOTA_21) assert.doesNotMatch(c.comoLiga, PERDA, c.chave);
  const t = textosDaNota(notaDaAuditoria(outubro));
  assert.doesNotMatch([t.titulo, t.abertura, t.nota21, ...t.limites].join(' '), PERDA);
});

const parte = (html, nome) => html.match(new RegExp(`<div data-parte="${nome}">(.*?)</div>`))[1];

test('ressalva: o teor do relatório do auditor (limitação de escopo em cotas de fundos), com a página', () => {
  const html = renderToStaticMarkup(h(NotaAuditoria, { exposicao: outubro }));
  const r = parte(html, 'ressalva');
  const t = texto(r);
  assert.match(t, /opinião com ressalva/);
  assert.match(t, /10 fundos, R\$ 230\.797 mil, 13,98% do PL/);
  assert.match(t, /3 fundos, R\$ 85\.484 mil, 5,18% do PL/);
  assert.match(t, /"não foi praticável determinar a necessidade de eventuais ajustes"/);
  assert.match(t, /não tem parágrafo de ênfase nem outro principal assunto de auditoria/);
  assert.match(r, /href="https:\/\/fnet\.bmfbovespa\.com\.br\/fnet\/publico\/downloadDocumento\?id=1329258#page=2"/);
  assert.match(t, /Este site não presume que a ressalva continuava valendo em 10\/2026/);
  assert.match(t, /não diz que o valor estava errado/);
});

test('ressalva não é ligada a CRA nem a provisão: ficam em partes separadas da nota', () => {
  const html = renderToStaticMarkup(h(NotaAuditoria, { exposicao: outubro }));
  const r = texto(parte(html, 'ressalva'));
  // a única menção a CRA e provisão na parte da ressalva é a frase que diz que ela não trata deles
  assert.equal((r.match(/CRA|provis/gi) ?? []).length, 2);
  assert.match(r, /não trata dos CRAs \(certificados de recebíveis do agronegócio\) nem das provisões da nota 21/);
  for (const c of NOTA_21.filter(c => c.chave !== 'portalagro')) assert.doesNotMatch(r, new RegExp(c.nome), c.chave);
  const n21 = texto(parte(html, 'nota21'));
  assert.doesNotMatch(n21, /ressalva/i);
  assert.match(parte(html, 'nota21'), /downloadDocumento\?id=1329258#page=61/);
});

test('cotas da ressalva no relatório de 10/2026: vínculo da DF por nome; Biotrop e Maqcampo como prováveis', () => {
  const nota = notaDaAuditoria(outubro);
  const [g1, g2] = nota.ressalva;
  assert.deepEqual(g1.cotas.map(c => c.chave), ['fiagroquatrogeracoes', 'fiagrofiicapsicum', 'portalagro', 'fiagrobiotrop',
    'fiagropontorural', 'fiagrodcmav', 'fiagronagro', 'fiagrolavoro'], 'TerraMagna não está no relatório de 10/2026');
  assert.deepEqual(g2.cotas.map(c => c.chave), ['fiagroseteaguasnhagro', 'fiagromaqcampo', 'fiagrobbm']);
  assert.equal(RESSALVA.grupos[0].chaves.fiagrobiotrop, 'provavel');
  assert.equal(RESSALVA.grupos[1].chaves.fiagromaqcampo, 'provavel');
  const html = renderToStaticMarkup(h(NotaAuditoria, { exposicao: outubro }));
  assert.match(texto(parte(html, 'ressalva')), /Um nome de junho não aparece no relatório de 10\/2026/);
  assert.match(parte(html, 'ressalva'), /Fiagro Biotrop <a[^>]+><strong>1,0%<\/strong><\/a> <span class="selo selo-ausente">Vínculo provável<\/span>/);
});

test('vínculo provável nunca aparece como confirmado', () => {
  const html = renderToStaticMarkup(h(NotaAuditoria, { exposicao: outubro }));
  for (const c of NOTA_21) {
    const li = html.match(new RegExp(`<li data-caso="${c.chave}">(.*?)</li>`))[1];
    if (c.vinculo === 'provavel') {
      assert.match(li, /<span class="selo selo-ausente">Vínculo provável<\/span>/, c.chave);
      assert.doesNotMatch(li, /Confirmado/, c.chave);
    } else assert.match(li, /<span class="selo">Confirmado na DF<\/span>/, c.chave);
  }
  // os casos em que a DF só diz "pessoa física" são os prováveis
  assert.deepEqual(NOTA_21.filter(c => c.vinculo === 'provavel').map(c => c.chave), ['josedomingoslot', 'consentini', 'lermen']);
});

test('caso ausente do relatório aparece como ausente, nunca como 0%; outro instrumento com nome parecido não é somado', () => {
  const nota = notaDaAuditoria(outubro);
  const consentini = nota.casos.find(c => c.chave === 'consentini');
  assert.equal(consentini.noRelatorio, null);
  assert.equal(consentini.outro.nome, 'Fiagro Consentini');
  const li = renderToStaticMarkup(h(NotaAuditoria, { exposicao: outubro })).match(/<li data-caso="consentini">(.*?)<\/li>/)[1];
  assert.match(li, /não aparece com esse nome/);
  assert.match(li, /outro instrumento/);
  assert.doesNotMatch(texto(li), /\b0(,0)?%|R\$ 0/);
  const copagri = nota.casos.find(c => c.chave === 'copagri');
  assert.equal(copagri.noRelatorio.pl.texto, '0,8%');
  assert.match(copagri.noRelatorio.pl.href, /downloadDocumento\?id=1385016#page=11$/);
});

test('ausente ≠ 0 no parágrafo de análise: sem top 10, sem informe e sem linha de caixa, "não informado"', () => {
  const sem = { ...outubro, top10: null, linhasSemDevedor: [] };
  const n = numerosDaAnalise(sem, null);
  assert.equal(n.top10.texto, 'não informado');
  assert.equal(n.top10.href, null);
  assert.equal(n.pl.texto, 'não informado');
  assert.equal(n.caixa, null);
  const t = texto(renderToStaticMarkup(h(Analise, { exposicao: sem, informe: null })));
  assert.match(t, /somam não informado do patrimônio líquido \( PL \)/);
  assert.match(t, /é de não informado/);
  assert.doesNotMatch(t, /\b0(,0)?%|R\$ 0/);
  // zero de verdade continua zero: só o que falta vira "não informado"
  const zero = numerosDaAnalise({ ...outubro, top10: { ...outubro.top10, percentualPl: 0 } }, informe);
  assert.equal(zero.top10.texto, '0,0%');
  // informe com PL ausente
  assert.equal(numerosDaAnalise(outubro, { ...informe, patrimonioLiquido: null }).pl.texto, 'não informado');
});

test('cada número do topo tem link para o documento, com id e data-base no nome acessível', () => {
  const html = renderToStaticMarkup(h(Analise, { exposicao: outubro, informe }));
  const numeros = [...html.matchAll(/<(a|span) [^>]*data-numero="(\w+)"[^>]*>/g)];
  assert.equal(numeros.length, 5, '57 nomes, top 10, maior exposição, linha de caixa e PL');
  for (const [tag, el, tipo] of numeros) {
    assert.equal(tipo, 'fonte', tag);
    assert.equal(el, 'a', tag);
    assert.match(tag, /href="https:\/\/fnet\.bmfbovespa\.com\.br\/fnet\/publico\/(exibir|download)Documento\?id=\d+/, tag);
    assert.match(tag, /aria-label="[^"]+(Relatório Gerencial 10\/2026 \(Fundos\.NET, documento 1385016\)|Informe Mensal 10\/2026 \(Fundos\.NET, documento 1379676\))/, tag);
  }
  const t = texto(html);
  assert.match(t, /lista 57 nomes, entre devedores e fundos investidos, no quadro de exposição \(quanto o fundo tem aplicado\)/);
  assert.match(t, /somam 33,8% do patrimônio líquido \( PL \)/);
  assert.match(t, /Fiagro Quatro Gerações , tem 5,1%/);
  assert.match(t, /Caixa Fiagro Itaúba, com 15,45% do PL/);
  assert.match(t, /R\$ 1\.637,5 mi/);
  assert.match(t, /mais recente é de 09\/2026; 10\/2026 não tem CDA/);
  assert.doesNotMatch(t, PERDA);
});

test('linhas de fonte do parágrafo: relatório e informe, cada um com id e competência', () => {
  const html = renderToStaticMarkup(h(FontesDaAnalise, { exposicao: outubro, informe, modoInforme: 'amostra' }));
  const linhas = html.match(/<p class="linha-fonte fonte-completa">.*?<\/p>/g);
  assert.equal(linhas.length, 2);
  assert.match(linhas[0], /Relatório Gerencial 10\/2026.*<code>1385016<\/code>/);
  assert.match(linhas[1], /Informe Mensal FIAGRO \(amostra\) 10\/2026.*<code>1379676<\/code>/);
});

test('fonte compacta do celular: uma linha, um link por documento, id e data-base no nome acessível', () => {
  const html = renderToStaticMarkup(h(FontesDaAnalise, { exposicao: outubro, informe, modoInforme: 'amostra' }));
  const compactas = html.match(/<p class="linha-fonte fonte-compacta">.*?<\/p>/g);
  assert.equal(compactas.length, 1, 'uma linha só');
  const links = [...compactas[0].matchAll(/<a href="([^"]+)"[^>]*>(.*?)<\/a>/g)].map(m => ({ href: m[1], nome: texto(m[2]).trim() }));
  assert.equal(links.length, 2);
  // o nome acessível (texto do link, com a parte só para leitor de tela) traz documento, competência, id e coleta
  assert.match(links[0].href, /exibirDocumento\?id=1385016/);
  assert.match(links[0].nome, /^Relatório Gerencial 10\/2026 \(Fundos\.NET, documento 1385016; coletado em \d{2}\/\d{2}\/\d{4}\)$/);
  assert.match(links[1].nome, /^Informe Mensal FIAGRO \(amostra\) 10\/2026 \(CVM, documento 1379676(; coletado em \d{2}\/\d{2}\/\d{4})?\)$/);
  // à vista: os dois documentos com a competência de cada um
  const visivel = texto(compactas[0].replace(/<span class="so-leitor">.*?<\/span>/g, ''));
  assert.match(visivel, /Fontes: Relatório Gerencial 10\/2026 · Informe Mensal FIAGRO \(amostra\) 10\/2026/);
});

test('números da nota também levam à página do relatório', () => {
  const html = renderToStaticMarkup(h(NotaAuditoria, { exposicao: outubro }));
  const links = [...html.matchAll(/<a [^>]*data-numero="fonte"[^>]*>/g)].map(m => m[0]);
  assert.equal(links.length, 11 + 8, '11 cotas da ressalva (%PL) e quatro casos da nota 21 (%PL e R$)');
  for (const a of links) assert.match(a, /href="https:\/\/fnet\.bmfbovespa\.com\.br\/fnet\/publico\/downloadDocumento\?id=1385016#page=\d+"/);
  // Portal Agro tem duas linhas em 10/2026 (p. 11, R$ 5,9 mi; p. 12, R$ 0,8 mi): o R$ 6,7 mi diz que é a soma
  const portal = notaDaAuditoria(outubro).casos.find(c => c.chave === 'portalagro').noRelatorio.valor;
  assert.equal(portal.texto, 'R$ 6,7 mi');
  assert.match(portal.rotulo, /soma das linhas nas páginas 11 e 12$/);
});

test('relatório de 06/2026: mesma data-base da DF, o texto não diz "datas diferentes"', () => {
  const junho = exposicaoDe('2026-06');
  const nota = notaDaAuditoria(junho);
  assert.equal(nota.mesmoMes, true);
  const t = textosDaNota(nota);
  assert.match(t.titulo, /documentos diferentes/);
  assert.doesNotMatch([t.titulo, t.abertura].join(' '), /datas diferentes/);
});

test('sem exposição, nada é desenhado', () => {
  assert.equal(notaDaAuditoria(null), null);
  assert.equal(renderToStaticMarkup(h(NotaAuditoria, { exposicao: null })), '');
  assert.equal(renderToStaticMarkup(h(Analise, { exposicao: null, informe })), '');
});

// Nota recolhível (docs/ROTEIRO-leitura.md, Etapa 1): o que fica à vista com o <details> fechado.
const foraDoDetalhe = html => html.replace(/<details[\s\S]*<\/details>/, '');
const frases = t => t.trim().split(/(?<=[.!?])\s+(?=[A-ZÁÉÍÓÚÂÊÔ])/).filter(Boolean);

test('nota recolhível: resumo de até três frases curtas sempre à vista, com as duas datas, sem termos de perda', () => {
  for (const c of ['2026-10', '2026-09', '2026-06']) {
    const html = renderToStaticMarkup(h(NotaAuditoria, { exposicao: exposicaoDe(c) }));
    const visivel = foraDoDetalhe(html);
    const resumo = visivel.match(/<p class="nota-resumo" data-parte="resumo">(.*?)<\/p>/);
    assert.ok(resumo, c + ': resumo fora do <details>');
    const t = texto(resumo[1]);
    const n = frases(t).length;
    assert.ok(n >= 1 && n <= 3, `${c}: ${n} frases`);
    for (const f of frases(t)) assert.ok(f.split(' ').length <= 30, `${c}: frase longa: ${f}`);
    assert.match(t, /provisões para o que o fundo pode não receber/, 'provisão explicada para o leigo');
    assert.doesNotMatch(texto(visivel), PERDA, c);
    assert.match(t, /cotas de fundos investidos/, 'a ressalva é sobre cotas de fundos investidos');
    assert.match(t, /faltou evidência para conferir o valor/, 'limitação de escopo, não valor errado');
    assert.match(t, /nota 21 registra provisões/);
    const comp = c.slice(5) + '\\/' + c.slice(0, 4);
    assert.match(t, new RegExp(comp), 'data das posições');
    if (c === '2026-06') {
      assert.match(t, /mesma data-base/);
      assert.match(t, /documentos diferentes/);
      assert.doesNotMatch(t, /datas e documentos diferentes/);
    } else {
      assert.match(t, /30\/06\/2026/, 'data da auditoria');
      assert.match(t, /datas e documentos diferentes/);
      assert.match(t, new RegExp('não presume que a ressalva e as provisões continuavam valendo em ' + comp));
    }
  }
});

test('nota recolhível: exposição à vista; texto completo, fontes e partes dentro do <details> fechado', () => {
  const html = renderToStaticMarkup(h(NotaAuditoria, { exposicao: outubro }));
  const visivel = foraDoDetalhe(html);
  assert.match(texto(visivel), /exposição que a gestora informa, isto é, quanto o fundo tem aplicado; não é uma estimativa do que o fundo vai receber/);
  const detalhe = html.match(/<details class="nota-detalhe">([\s\S]*)<\/details>/);
  assert.ok(detalhe, 'há <details>');
  assert.doesNotMatch(html, /<details[^>]* open/, 'começa fechado');
  assert.match(detalhe[1], /^<summary>Ler a nota completa[^<]*<\/summary>/, 'o summary é o primeiro filho');
  // o texto completo continua igual e inteiro dentro do detalhe
  const t = textosDaNota(notaDaAuditoria(outubro));
  const td = texto(detalhe[1]);
  for (const trecho of [t.abertura, t.limiteRessalva, t.limites[0]]) assert.ok(td.includes(trecho), trecho.slice(0, 40));
  for (const marca of ['data-fonte="posicoes"', 'data-fonte="auditoria"', 'data-parte="ressalva"', 'data-parte="nota21"'])
    assert.ok(detalhe[1].includes(marca) && !visivel.includes(marca), marca);
});
