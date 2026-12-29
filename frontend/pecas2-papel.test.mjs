// Peças dos FIIs de papel sobre três contratos reais do backend (app/componentes/papel): resultado trimestral oficial,
// eventos documentais de crédito e conciliação por competência. Lógica dos estados e render no Node.
//
// TODOS OS DADOS DESTE ARQUIVO SÃO FICTÍCIOS, criados só para o teste: valores, códigos, documentos, trechos, datas e
// hashes não existem (vêm de scripts/amostras-papel-pecas2.mjs, no FORMATO real da API). Nenhum deles pode ir para
// código de produção nem para uma rota do site. Os endereços usam os domínios oficiais apenas porque a validação de
// fonte os exige.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { DOMINIOS_OFICIAIS } from './app/componentes/papel/fontes.mjs';
import { CAMPOS_DO_TRIMESTRE, caminhoDoResultadoTrimestral, fimDeTrimestre, intervaloTrimestral, validarResultadoTrimestral } from './app/componentes/papel/resultado-trimestral.mjs';
import { ACOES, CATEGORIAS, NATUREZAS, conferirEvento, textosDosEventos, validarEventos } from './app/componentes/papel/eventos.mjs';
import { ESTADOS_DO_LOTE, caminhoDaConciliacaoDaCompetencia, textosDaConciliacaoDaCompetencia, validarConciliacaoDaCompetencia } from './app/componentes/papel/conciliacao-competencia.mjs';
import { SITUACOES_DA_CONCILIACAO, validarConciliacao } from './app/componentes/papel/conciliacao.mjs';
import ResultadoTrimestral from './app/componentes/papel/ResultadoTrimestral.mjs';
import EventosCredito from './app/componentes/papel/EventosCredito.mjs';
import ConciliacaoCompetencia from './app/componentes/papel/ConciliacaoCompetencia.mjs';
import { amostraPecas2, AVISO_EVENTOS } from './scripts/amostras-papel-pecas2.mjs';
import { amostraPecasPapel } from './scripts/amostras-fiis-papel-pecas.mjs';
import { responder } from './scripts/api-amostras.mjs';
import { CONFERIDOS, siglasSemExplicacao } from './app/glossario.mjs';
import { frasesLongas } from './app/frases.mjs';

/* ------------------------------------------------------------------ dados FICTÍCIOS de teste */
const trimestral = ticker => amostraPecas2(`/api/v1/fundos/papel/${ticker}/dividendos/trimestral`);
const eventos = ticker => amostraPecas2(`/api/fundos/papel/${ticker}/radar-credito/eventos`);
const conciliacao = (ticker, mes) => amostraPecas2(`/api/fundos/papel/${ticker}/conciliacao/${mes}`);
const mudar = (dados, mudanca) => { const copia = structuredClone(dados); mudanca(copia); return copia; };

const texto = html => html.replace(/<\/?(time|span|a|code|i|strong|small|abbr)\b[^>]*>/g, '').replace(/<[^>]+>/g, ' ').replace(/&[a-z]+;|&#x?[0-9a-f]+;/gi, ' ').replace(/\s+/g, ' ').trim();
const render = (Peca, props) => renderToStaticMarkup(h(Peca, props));
/**
 * Como scripts/leitura.mjs: frases sem o texto pronto da API (data-origem="api") e sem as linhas de fonte; siglas
 * sem as linhas de fonte (METADADO), mas COM o aviso da API, que o script do navegador também lê.
 */
function leitura(html) {
  const semFonte = html.replace(/<(span|li|p|dd) class="linha-fonte[^"]*"[^>]*>[\s\S]*?<\/\1>/g, '');
  const semApi = semFonte.replace(/<p[^>]*data-origem="api"[^>]*>[^<]*<\/p>/g, '');
  const blocos = [...semApi.matchAll(/<(p|li|dd|summary|figcaption)\b[^>]*>([\s\S]*?)<\/\1>/g)].map(m => texto(m[2]));
  return { longas: frasesLongas(blocos), siglas: siglasSemExplicacao(texto(semFonte), CONFERIDOS) };
}
const ALARME = /alerta|inadimpl|calote|default|risco alto|risco baixo|saudável|seguro|sem problemas|tudo certo|nota de risco/i;
const semDatas = t => t.replace(/\b\d{2}\/\d{2}\/\d{4}\b|\b\d{2}\/\d{4}\b/g, '');
const dominiosDosLinks = html => [...html.matchAll(/href="([^"]+)"/g)].map(m => new URL(m[1].replaceAll('&amp;', '&')).hostname);

/** Estados em que a peça não pode mostrar algarismo, link, tabela nem palavra de alarme. */
function semNada(html, rotulo) {
  const t = texto(html);
  assert.doesNotMatch(t, /\d|R\$|%/, `${rotulo}: nenhum algarismo: ${t}`);
  assert.doesNotMatch(t, ALARME, rotulo);
  assert.doesNotMatch(t, /fict[íi]ci/i, `${rotulo}: nenhum texto dos dados`);
  assert.doesNotMatch(html, /href=|<svg|<table|<details/, rotulo);
}
function semEnfeite(html) {
  assert.doesNotMatch(html, /#[0-9a-fA-F]{3,8}\b(?![-\w])|rgb\(|hsl\(|\b(red|green|yellow|crimson|tomato)\b/i);
  assert.doesNotMatch(html, /box-shadow|border-radius|<img|<svg|⚠|✓|✔|●/);
  assert.doesNotMatch(html, /<section|<h2|<h1/, 'a peça devolve o conteúdo: seção e h2 são de quem usa (Caderno)');
  for (const d of dominiosDosLinks(html)) assert.ok(DOMINIOS_OFICIAIS.includes(d), 'link fora dos domínios oficiais: ' + d);
}

/* ------------------------------------------------------------------ amostras e API de teste */
test('API de amostras: as três rotas novas respondem, 404 é null e as rotas antigas continuam iguais', () => {
  assert.equal(responder('/api/v1/fundos/papel/MXRF11/dividendos/trimestral').trimestres.length, 4);
  assert.equal(responder('/api/fundos/papel/KNCR11/radar-credito/eventos').eventos.length, 4);
  assert.equal(responder('/api/fundos/papel/MXRF11/conciliacao/2026-06').situacao, 'REVISADO');
  for (const c of ['/api/v1/fundos/papel/ZZZZ11/dividendos/trimestral', '/api/fundos/papel/ZZZZ11/radar-credito/eventos',
    '/api/fundos/papel/MXRF11/conciliacao/2026-03', '/api/fundos/papel/KNCR11/conciliacao/2026-06']) assert.equal(responder(c), null, c);
  // rotas das outras peças: não são destas amostras e seguem para quem já respondia
  for (const c of ['/api/fundos/papel/KNCR11/radar-credito', '/api/fundos/papel/KNCR11/conciliacao', '/api/v1/fundos/papel/MXRF11/dividendos', '/api/fundos/papel']) {
    assert.equal(amostraPecas2(c), undefined, c);
    assert.ok(responder(c), c);
  }
  assert.deepEqual(responder('/api/fundos/papel/KNCR11/conciliacao'), amostraPecasPapel('/api/fundos/papel/KNCR11/conciliacao'));
});

test('nenhuma das peças novas fixa ticker, cor ou ano na lógica ou no desenho', () => {
  for (const arquivo of ['resultado-trimestral.mjs', 'ResultadoTrimestral.mjs', 'eventos.mjs', 'EventosCredito.mjs', 'conciliacao-competencia.mjs', 'ConciliacaoCompetencia.mjs']) {
    const fonte = readFileSync(new URL('./app/componentes/papel/' + arquivo, import.meta.url), 'utf8').replace(/\/\/.*|\/\*[\s\S]*?\*\//g, '');
    assert.doesNotMatch(fonte, /\b[A-Z]{4}11\b/, arquivo + ': ticker literal');
    assert.doesNotMatch(fonte, /#[0-9a-fA-F]{3,8}\b|rgb\(|\b20\d\d\b/, arquivo);
  }
});

/* ------------------------------------------------------------------ resultado trimestral */
test('trimestral: contrato aceito, com declarados, lacunas por extenso e campo em branco que continua em branco', () => {
  const r = validarResultadoTrimestral(trimestral('MXRF11'), 'MXRF11', 'api');
  assert.equal(r.estado, 'com-dados');
  assert.deepEqual([r.de, r.ate], ['2026-03-31', '2026-12-31']);
  assert.deepEqual(r.declarados.map(t => [t.dataReferencia, t.versao]), [['2026-03-31', 2], ['2026-06-30', 1], ['2026-09-30', 1]]);
  assert.deepEqual(r.lacunas.map(t => [t.dataReferencia, t.situacao, t.versao]), [['2026-12-31', 'SEM_INFORME', null]]);
  assert.equal(r.declarados[1].valores.parcelaRendimentoRetidoReais, null, 'nulo não vira zero');
  assert.equal(r.declarados[2].valores.parcelaRendimentoRetidoReais, 0, 'zero publicado continua zero');
  assert.equal(r.declarados[1].valores.rendimentosPagosAntecipadamenteReais, -15400000, 'o sinal publicado é preservado');
  assert.equal(r.arquivos.length, 1);
  assert.deepEqual(Object.keys(r.declarados[0].valores), CAMPOS_DO_TRIMESTRE.map(([c]) => c));

  const html = render(ResultadoTrimestral, { ticker: 'MXRF11', dados: trimestral('MXRF11'), modo: 'api' }), t = texto(html);
  assert.match(html, /data-estado="com-dados"/);
  assert.equal((html.match(/<tbody>([\s\S]*?)<\/tbody>/)[1].match(/<tr>/g) ?? []).length, 3, 'uma linha por trimestre declarado');
  assert.match(t, /em branco no informe/);
  assert.match(t, / -15\.400\.000,00 /);
  assert.match(t, /Trimestre encerrado em 31\/12\/2026: sem informe trimestral importado\./);
  assert.match(t, /documentos diferentes/);
  assert.match(t, /não se somam nem se comparam/);
  assert.match(t, /nenhuma cobertura é calculada/);
  assert.match(t, /versão 2, registro 118/);
  assert.doesNotMatch(t, /%|por cota:|rendimento de|dividend yield/i, 'sem percentual, cobertura ou rendimento calculado');
  semEnfeite(html);
});

test('trimestral: versão vigente sem resultado não reaproveita número; situação desconhecida nunca é declarada', () => {
  const r = validarResultadoTrimestral(trimestral('KNCR11'), 'KNCR11', 'api');
  assert.equal(r.declarados.length, 1);
  assert.deepEqual(r.lacunas.map(t => t.situacao), ['SEM_INFORME', 'SEM_RESULTADO_NA_VERSAO_VIGENTE', 'SEM_INFORME']);
  assert.match(texto(render(ResultadoTrimestral, { ticker: 'KNCR11', dados: trimestral('KNCR11') })),
    /30\/09\/2026, versão 2: a versão vigente do informe não traz o resultado, e o de versão anterior não é reaproveitado\./);
  // situação sem resultado que traga valores: os valores são ignorados
  const comValores = mudar(trimestral('MXRF11'), d => { d.trimestres[0].situacao = 'SEM_RESULTADO_NA_VERSAO_VIGENTE'; });
  const s = validarResultadoTrimestral(comValores, 'MXRF11');
  assert.equal(s.declarados.length, 2);
  assert.equal(s.lacunas[0].valores, undefined);
  assert.doesNotMatch(texto(render(ResultadoTrimestral, { ticker: 'MXRF11', dados: comValores })), /9\.100\.000,55/);
  const nova = validarResultadoTrimestral(mudar(trimestral('MXRF11'), d => { d.trimestres[0].situacao = 'ESTIMADO'; }), 'MXRF11');
  assert.equal(nova.declarados.length, 2);
  assert.equal(nova.lacunas[0].situacao, null);
  assert.match(nova.lacunas[0].frase, /não reconhecida/);
});

test('trimestral: resposta malformada é recusada; trimestre sem arquivo oficial é descartado e contado', () => {
  const base = trimestral('MXRF11');
  const invalida = (mudanca, motivo) => assert.equal(validarResultadoTrimestral(mudar(base, mudanca), 'MXRF11').estado, 'invalido', motivo);
  invalida(d => { d.unidade = 'USD'; }, 'unidade desconhecida');
  invalida(d => { delete d.unidade; }, 'sem unidade');
  invalida(d => { d.trimestres = []; }, 'lista vazia');
  invalida(d => { d.trimestres = null; }, 'sem lista');
  invalida(d => { d.trimestres[0].dataReferencia = '2026-04-30'; }, 'mês que não fecha trimestre');
  invalida(d => { d.trimestres[0].dataReferencia = '2026-02-30'; }, 'data inválida');
  invalida(d => { d.trimestres[1].dataReferencia = d.trimestres[0].dataReferencia; }, 'trimestre repetido');
  assert.equal(validarResultadoTrimestral(base, 'KNCR11').estado, 'invalido', 'resposta de outro fundo');
  assert.equal(validarResultadoTrimestral([base], 'MXRF11').estado, 'invalido');

  for (const mudanca of [d => { d.trimestres[0].fonte.url = 'https://exemplo.invalid/a.zip'; }, d => { d.trimestres[0].fonte = null; },
    d => { d.trimestres[0].valores.rendimentosDeclaradosReais = '8550000.10'; }, d => { delete d.trimestres[0].valores.rendimentosDeclaradosReais; },
    d => { d.trimestres[0].versao = null; }]) {
    const r = validarResultadoTrimestral(mudar(base, mudanca), 'MXRF11');
    assert.equal(r.estado, 'com-dados');
    assert.equal(r.declarados.length, 2);
    assert.equal(r.descartados, 1);
  }
  const html = render(ResultadoTrimestral, { ticker: 'MXRF11', dados: mudar(base, d => { d.trimestres[0].fonte.url = 'http://dados.cvm.gov.br/a.zip'; }) });
  assert.match(texto(html), /1 trimestre veio sem arquivo oficial ou fora do formato e não é mostrado\./);
  assert.doesNotMatch(texto(html), /9\.100\.000,55/);
});

test('trimestral: data de referência literal, colisão no mês recusada e lacuna ambígua sem números', () => {
  const base = trimestral('MXRF11');
  const literal = mudar(base, d => { d.trimestres[0].dataReferencia = '2026-03-30'; });
  const r = validarResultadoTrimestral(literal, 'MXRF11');
  assert.equal(r.estado, 'com-dados');
  assert.equal(r.declarados[0].dataReferencia, '2026-03-30');
  assert.match(texto(render(ResultadoTrimestral, { ticker: 'MXRF11', dados: literal })), /30\/03\/2026/);
  const duplicado = mudar(literal, d => { d.trimestres[1].dataReferencia = '2026-03-31'; });
  assert.equal(validarResultadoTrimestral(duplicado, 'MXRF11').estado, 'invalido');
  const lacuna = mudar(base, d => { d.trimestres[0].situacao = 'DATAS_DIVERGENTES_NO_MES'; d.trimestres[0].versao = null; });
  const l = validarResultadoTrimestral(lacuna, 'MXRF11');
  assert.equal(l.lacunas[0].situacao, 'DATAS_DIVERGENTES_NO_MES');
  assert.equal(l.lacunas[0].valores, undefined);
  assert.match(l.lacunas[0].frase, /mais de uma data/);
  assert.doesNotMatch(texto(render(ResultadoTrimestral, { ticker: 'MXRF11', dados: lacuna })), /9\.100\.000,55/);
});

test('trimestral: sem dado, nenhum número (404, erro, recusa e série só com lacunas)', () => {
  const casos = [['404', null, 'ausente', 'nao-disponivel'], ['erro', null, 'erro', 'erro-consulta'], ['sem API', null, 'sem-api', 'sem-api'],
    ['outro fundo', trimestral('MXRF11'), 'api', 'invalido']];
  for (const [rotulo, dados, modo, estado] of casos) {
    const html = render(ResultadoTrimestral, { ticker: 'HCTR11', dados, modo });
    assert.match(html, new RegExp(`data-estado="${estado}"`), rotulo);
    semNada(html, rotulo);
  }
  assert.notEqual(texto(render(ResultadoTrimestral, { ticker: 'HCTR11', dados: null })), texto(render(ResultadoTrimestral, { ticker: 'HCTR11', dados: null, modo: 'erro' })));
  // série respondida sem nenhum trimestre declarado: datas das lacunas, e nada além delas
  const r = validarResultadoTrimestral(trimestral('HCTR11'), 'HCTR11', 'api');
  assert.equal(r.estado, 'sem-resultado');
  assert.equal(r.lacunas.length, 4);
  const html = render(ResultadoTrimestral, { ticker: 'HCTR11', dados: trimestral('HCTR11'), modo: 'api' }), t = texto(html);
  assert.match(html, /data-estado="sem-resultado"/);
  assert.doesNotMatch(semDatas(t), /\d|R\$|%/, t);
  assert.doesNotMatch(html, /<table|href=/);
  assert.doesNotMatch(t, ALARME);
  assert.match(t, /não diz que o fundo deixou de ter resultado/);
});

test('trimestral: intervalo da consulta sem relógio, só em meses de fechamento e até 12 trimestres', () => {
  assert.deepEqual(intervaloTrimestral('2026-09-30'), { de: '2024-12', ate: '2026-09' });
  assert.deepEqual(intervaloTrimestral('2026-12', 4), { de: '2026-03', ate: '2026-12' });
  assert.deepEqual(intervaloTrimestral('2026-11-15', 1), { de: '2026-09', ate: '2026-09' }, 'mês sem fechamento recua');
  assert.deepEqual(intervaloTrimestral('2026-02', 2), { de: '2025-09', ate: '2025-12' });
  assert.deepEqual(intervaloTrimestral('2026-03-31', 12), { de: '2023-06', ate: '2026-03' });
  for (const ruim of [['2026-13'], [null], ['2026-09', 0], ['2026-09', 13], ['2026-09', 2.5]]) assert.equal(intervaloTrimestral(...ruim), null);
  assert.equal(caminhoDoResultadoTrimestral('ABCD11', '2026-09-30', 4), '/api/v1/fundos/papel/ABCD11/dividendos/trimestral?de=2025-12&ate=2026-09');
  assert.ok(fimDeTrimestre('2024-12-31') && fimDeTrimestre('2024-12-30') && !fimDeTrimestre('2024-02-29'));
});

/* ------------------------------------------------------------------ eventos de crédito */
test('eventos: contrato aceito; ordem cronológica; revisão, natureza e fonte divergente ditas por palavra', () => {
  const r = validarEventos(eventos('KNCR11'), 'KNCR11', 'api');
  assert.equal(r.estado, 'com-dados');
  assert.equal(r.aviso, AVISO_EVENTOS);
  assert.deepEqual(r.datados.map(e => [e.id, e.declaracao.data, e.acao, e.declaracao.natureza]),
    [[4, '2026-12-16', 'REGISTRO', 'PREVISTO'], [3, '2026-11-05', 'RETIFICACAO', 'OCORRIDO'], [2, '2026-10-20', 'CANCELAMENTO', 'OCORRIDO']]);
  assert.deepEqual(r.ocultos.map(e => [e.id, e.motivoOculto, e.declaracao, e.trecho]), [[1, 'fonte-divergente', null, null]]);
  assert.deepEqual(r.cobertura, { posicoes: 40, ligadas: 20 });
  assert.equal(r.datados[1].posicoes.length, 2);

  const html = render(EventosCredito, { ticker: 'KNCR11', dados: eventos('KNCR11'), modo: 'api' }), t = texto(html);
  assert.equal((html.match(/role="listitem"/g) ?? []).length, 4);
  assert.ok(t.indexOf('16/12/2026') < t.indexOf('05/11/2026') && t.indexOf('05/11/2026') < t.indexOf('20/10/2026'), 'do mais recente para o mais antigo');
  for (const palavra of ['Previsto no documento', 'Ocorrido, segundo o documento', 'Registro original, versão 1', 'Retificado, versão 2', 'Cancelado, versão 2',
    'Fonte divergente: declaração oculta', 'Este registro foi cancelado', 'Resgate', 'Dispensa de obrigação contratual', 'a emissão inteira'])
    assert.ok(t.includes(palavra), palavra);
  assert.ok(html.includes(AVISO_EVENTOS), 'o aviso da API fica à vista, como veio');
  assert.match(html, /<p class="linha-fonte peca-trecho" data-origem="api">“Exemplo fictício: o resgate/);
  assert.match(t, /não é classificação de risco/);
  assert.match(t, /não quer dizer que nada ocorreu/);
  assert.match(t, /radar de crédito, que lê outra fonte/);
  assert.match(t, /Securitizadora não é devedor/);
  // o evento com fonte divergente não mostra data, categoria nem trecho
  const oculto = html.slice(html.indexOf('data-evento="1"'));
  assert.doesNotMatch(texto(oculto.slice(0, oculto.indexOf('peca-lacunas'))), /Atraso|Resgate|“/);
  // sem ordenação por gravidade, sem contagem por categoria, sem soma de posições
  assert.doesNotMatch(t, ALARME);
  assert.doesNotMatch(t, /total exposto|soma|eventos graves|grave/i);
  semEnfeite(html);
  assert.ok(dominiosDosLinks(html).includes('fnet.bmfbovespa.com.br'));
});

test('eventos: texturas e rótulos de todos os enums sem palavra de alarme; enum desconhecido vira "não reconhecido"', () => {
  for (const s of [...Object.values(ACOES), ...Object.values(NATUREZAS)]) assert.ok(['cheia', 'tracejada', 'hachura'].includes(s.textura) && !ALARME.test(s.rotulo));
  assert.equal(Object.keys(CATEGORIAS).length, 10);
  const d = mudar(eventos('KNCR11'), x => {
    x.eventos[0].evento.declaracao.categoria = 'PERDAO'; x.eventos[0].evento.declaracao.natureza = 'PROVAVEL';
    x.eventos[0].evento.declaracao.escopo = 'FUNDO'; x.eventos[0].evento.acao = 'ARQUIVAMENTO'; x.eventos[1].evento.verificabilidade = 'REVISADO_POR_IA'; });
  const r = validarEventos(d, 'KNCR11');
  assert.equal(r.datados[0].declaracao.rotuloDaCategoria, 'Categoria não reconhecida');
  assert.deepEqual([r.datados[0].declaracao.natureza, r.datados[0].declaracao.escopo, r.datados[0].acao], [null, null, null]);
  assert.deepEqual(r.ocultos.map(e => e.motivoOculto).sort(), ['fonte-divergente', 'nao-reconhecida'], 'verificação desconhecida esconde a declaração');
  const t = texto(render(EventosCredito, { ticker: 'KNCR11', dados: d }));
  for (const palavra of ['Categoria não reconhecida', 'Natureza não reconhecida', 'Revisão não reconhecida, versão 1', 'alcance não reconhecido',
    'Verificação não reconhecida: declaração oculta']) assert.ok(t.includes(palavra), palavra);
  assert.doesNotMatch(t, /Dispensa de obrigação|dispensa do índice/, 'declaração e trecho do evento não verificado ficam ocultos');
});

test('eventos: resposta malformada é recusada; evento sem documento oficial é descartado e contado', () => {
  const base = eventos('KNCR11');
  const invalida = (mudanca, motivo) => assert.equal(validarEventos(mudar(base, mudanca), 'KNCR11').estado, 'invalido', motivo);
  invalida(d => { d.aviso = ' '; }, 'sem aviso');
  invalida(d => { d.eventos = null; }, 'sem lista');
  invalida(d => { delete d.filtro; }, 'sem filtro');
  invalida(d => { d.totalEventos = 2; }, 'mais eventos que o total');
  invalida(d => { d.fontePosicoes.fonteUrl = 'https://exemplo.invalid/fii.zip'; }, 'informe fora do domínio oficial');
  invalida(d => { d.cobertura = null; }, 'com informe e sem cobertura');
  invalida(d => { d.fontePosicoes = null; }, 'eventos sem informe');
  invalida(d => { d.eventos[1].evento.id = d.eventos[0].evento.id; }, 'evento repetido');
  assert.equal(validarEventos(base, 'MXRF11').estado, 'invalido', 'resposta de outro fundo');

  for (const mudanca of [d => { d.eventos[0].evento.evidencia.url = 'https://exemplo.invalid/doc.pdf'; }, d => { d.eventos[0].evento.evidencia.trecho = null; },
    d => { d.eventos[0].evento.declaracao = null; }, d => { d.eventos[0].evento.declaracao.data = '16/12/2026'; }, d => { d.eventos[0].posicoesTrimestrais = []; },
    d => { d.eventos[0].evento.ativo.codigo = null; }, d => { d.eventos[0].evento.versao = 0; }]) {
    const r = validarEventos(mudar(base, mudanca), 'KNCR11');
    assert.deepEqual([r.estado, r.datados.length, r.descartados], ['com-dados', 2, 1]);
  }
  const t = texto(render(EventosCredito, { ticker: 'KNCR11', dados: mudar(base, d => { d.eventos[0].evento.evidencia.url = 'https://exemplo.invalid/doc.pdf'; }) }));
  assert.match(t, /1 evento veio sem documento oficial ou fora do formato e não é mostrado\./);
  assert.doesNotMatch(t, /16\/12\/2026|Resgate/);
  // declaração que venha junto de fonte divergente é ignorada
  const vazou = mudar(base, d => { d.eventos[3].evento.declaracao = { categoria: 'ATRASO', data: '2026-09-01', natureza: 'OCORRIDO', escopo: 'CLASSE', lastro: 'Devedor Fictício S.A.' };
    d.eventos[3].evento.evidencia.trecho = 'Exemplo fictício de trecho que não poderia aparecer nesta tela.'; });
  assert.equal(conferirEvento(vazou.eventos[3].evento).declaracao, null);
  assert.doesNotMatch(render(EventosCredito, { ticker: 'KNCR11', dados: vazou }), /Devedor Fictício|não poderia aparecer|01\/09\/2026/);
});

test('eventos: filtro e paginação da resposta são ditos; a peça não apresenta um recorte como a lista inteira', () => {
  const d = mudar(eventos('KNCR11'), x => { x.totalEventos = 120; x.totalPaginas = 3; x.filtro.categoria = 'RESGATE'; x.filtro.de = '2026-10-01'; });
  const t = texto(render(EventosCredito, { ticker: 'KNCR11', dados: d }));
  assert.match(t, /Consulta filtrada: categoria resgate, a partir de 01\/10\/2026\./);
  assert.match(t, /A consulta traz 4 eventos de 120 cadastrados/);
  assert.doesNotMatch(texto(render(EventosCredito, { ticker: 'KNCR11', dados: eventos('KNCR11') })), /Consulta filtrada|cadastrados, a partir/);
});

test('eventos: sem dado, nenhum número; lista vazia não é dita como ausência de problema', () => {
  for (const [rotulo, dados, modo, estado] of [['404', null, 'ausente', 'nao-disponivel'], ['erro', null, 'erro', 'erro-consulta'], ['sem API', null, 'sem-api', 'sem-api'],
    ['outro fundo', eventos('KNCR11'), 'api', 'invalido']]) {
    const html = render(EventosCredito, { ticker: 'HCTR11', dados, modo });
    assert.match(html, new RegExp(`data-estado="${estado}"`), rotulo);
    semNada(html, rotulo);
  }
  // sem informe trimestral: nenhuma posição, nenhum evento; só o aviso da API e as lacunas
  const semInforme = render(EventosCredito, { ticker: 'KNSC11', dados: eventos('KNSC11'), modo: 'api' });
  assert.match(semInforme, /data-estado="sem-informe"/);
  assert.doesNotMatch(texto(semInforme), /\d|R\$/);
  assert.doesNotMatch(semInforme, /href=|role="listitem"/);
  assert.ok(semInforme.includes(AVISO_EVENTOS));
  // com informe e nenhum evento: datas e contagem de posições, nenhum valor em reais, nenhum item de lista
  const r = validarEventos(eventos('HCTR11'), 'HCTR11', 'api');
  assert.equal(r.estado, 'sem-eventos');
  assert.deepEqual(textosDosEventos(r).carimbo, 'Nenhum evento cadastrado nesta consulta');
  const vazio = render(EventosCredito, { ticker: 'HCTR11', dados: eventos('HCTR11'), modo: 'api' }), t = texto(vazio);
  assert.match(vazio, /data-estado="sem-eventos"/);
  assert.doesNotMatch(vazio, /role="listitem"/);
  assert.doesNotMatch(t, /R\$|%/);
  assert.match(t, /Isso não quer dizer que nada ocorreu com os títulos\./);
  assert.match(t, /Não há evento vigente e verificado nesta consulta\./);
  assert.doesNotMatch(t.replace(AVISO_EVENTOS, ''), ALARME);
  assert.doesNotMatch(t, /em dia|adimplente|nenhum problema/i);
});

/* ------------------------------------------------------------------ conciliação por competência */
test('conciliação por competência: contrato aceito; revisado mostra o resumo com as três fontes', () => {
  const r = validarConciliacaoDaCompetencia(conciliacao('MXRF11', '2026-06'), 'MXRF11', '2026-06', 'api');
  assert.equal(r.estado, 'com-dados');
  assert.deepEqual([r.situacao, r.competencia, r.dataReferencia], ['REVISADO', '2026-06', '2026-06-30']);
  assert.deepEqual(r.resumo.estados.map(e => [e.estado, e.lotes]), [['associacao_inequivoca', 12], ['chave_fii_incompleta', 2], ['sem_linha_relatorio', 3],
    ['colisao_registro', 2], ['divergencia_registro', 1]]);
  assert.equal(r.resumo.fracaoInformeLigada, 0.65, 'a fração é a do backend');
  assert.deepEqual([r.resumo.informe.versao, r.resumo.relatorio.documentoId, r.resumo.cadastroCri.competencia], [1, 9000201, '2026-06-01']);

  const html = render(ConciliacaoCompetencia, { ticker: 'MXRF11', competencia: '2026-06', dados: conciliacao('MXRF11', '2026-06'), modo: 'api' }), t = texto(html);
  assert.match(html, /data-estado="com-dados"/);
  for (const trecho of ['Resumo revisado das fontes coletadas', '65,00%', 'R$ 800.000.000,00', 'R$ 799,40 mi', 'Competência (mês a que os números se referem): 06/2026',
    'Data de referência: 30/06/2026', 'Revisado em 01/12/2026', 'Ligado sem ambiguidade', 'Sem linha no relatório do gestor', 'R$ 110.000.000,25',
    'não são somados nem comparados', 'não confirma igualdade de valor', 'identificação documental, não risco']) assert.ok(t.includes(trecho), trecho);
  assert.equal((html.match(/class="linha-fonte peca-fonte peca-proveniencia"/g) ?? []).length, 3, 'informe, relatório e cadastro mensal');
  assert.doesNotMatch(t, ALARME);
  semEnfeite(html);
  // estado que a tela não conhece continua à vista, dito como não reconhecido
  const novo = mudar(conciliacao('MXRF11', '2026-06'), d => {
    d.resumo.lotesPorEstado.estado_novo = d.resumo.lotesPorEstado.divergencia_registro;
    d.resumo.valorInformePorEstadoReais.estado_novo = d.resumo.valorInformePorEstadoReais.divergencia_registro;
    delete d.resumo.lotesPorEstado.divergencia_registro; delete d.resumo.valorInformePorEstadoReais.divergencia_registro;
  });
  assert.deepEqual(validarConciliacaoDaCompetencia(novo, 'MXRF11', '2026-06').resumo.estados.at(-1), { estado: 'estado_novo', lotes: 1, valor: 25000000, rotulo: 'Estado não reconhecido pela tela' });
  assert.match(texto(render(ConciliacaoCompetencia, { ticker: 'MXRF11', competencia: '2026-06', dados: novo })), /Estado não reconhecido pela tela 1 R\$ 25\.000\.000,00/);
});

test('conciliação por competência: fora de "revisado", a situação por palavra e nenhum número além das datas', () => {
  assert.deepEqual(Object.keys(ESTADOS_DO_LOTE).length, 8);
  const pendente = conciliacao('MXRF11', '2026-09');
  for (const situacao of ['SEM_CONCILIACAO', 'PENDENTE_REVISAO', 'REVOGADO', 'FONTES_DIVERGENTES_OU_DESATUALIZADAS', 'SITUACAO_NOVA']) {
    // um resumo que venha junto de situação não revisada é ignorado
    const dados = { ...pendente, situacao, resumo: conciliacao('MXRF11', '2026-06').resumo };
    const r = validarConciliacaoDaCompetencia(dados, 'MXRF11', '2026-09', 'api');
    assert.equal(r.estado, 'sem-resumo', situacao);
    assert.equal(r.resumo, undefined);
    const html = render(ConciliacaoCompetencia, { ticker: 'MXRF11', competencia: '2026-09', dados, modo: 'api' }), t = texto(html);
    assert.ok(t.includes(SITUACOES_DA_CONCILIACAO[situacao]?.rotulo ?? 'Situação não reconhecida'), situacao);
    assert.doesNotMatch(semDatas(t), /\d|R\$|%/, situacao + ': ' + t);
    assert.doesNotMatch(html, /href=|<table|peca-numero-grande/, situacao);
    assert.match(t, /nenhum número é exibido nem estimado/);
    assert.doesNotMatch(t, ALARME);
  }
  assert.match(textosDaConciliacaoDaCompetencia(validarConciliacaoDaCompetencia({ ...pendente, situacao: 'REVOGADO' }, 'MXRF11', '2026-09')).paragrafos[1], /revogada/);
});

test('conciliação por competência: 404, erro e respostas malformadas não desenham número', () => {
  for (const [rotulo, dados, modo, estado] of [['404', null, 'ausente', 'nao-disponivel'], ['erro', null, 'erro', 'erro-consulta'], ['sem API', null, 'sem-api', 'sem-api'],
    ['outro fundo', conciliacao('MXRF11', '2026-06'), 'api', 'invalido']]) {
    const html = render(ConciliacaoCompetencia, { ticker: 'HCTR11', competencia: '2026-06', dados, modo });
    assert.match(html, new RegExp(`data-estado="${estado}"`), rotulo);
    semNada(html, rotulo);
  }
  const base = conciliacao('MXRF11', '2026-06');
  const invalida = (mudanca, motivo, mes = '2026-06') => {
    const dados = mudar(base, mudanca);
    assert.equal(validarConciliacaoDaCompetencia(dados, 'MXRF11', mes).estado, 'invalido', motivo);
    semNada(render(ConciliacaoCompetencia, { ticker: 'MXRF11', competencia: mes, dados }), motivo);
  };
  invalida(() => {}, 'resposta de outro mês', '2026-09');
  invalida(() => {}, 'competência pedida malformada', '2026-6');
  invalida(d => { d.resumo = null; }, 'revisado sem resumo');
  invalida(d => { d.dataReferencia = null; }, 'sem data de referência');
  invalida(d => { d.resumo.relatorio.url = 'https://exemplo.invalid/r.pdf'; }, 'relatório fora do Fundos.NET');
  invalida(d => { d.resumo.informe.url = d.resumo.relatorio.url; }, 'informe fora do portal da CVM');
  invalida(d => { d.resumo.cadastroCri.competencia = '2026-05-01'; }, 'cadastro de outro mês');
  invalida(d => { d.resumo.informe.competencia = '2026-03-31'; }, 'informe de outra data');
  invalida(d => { d.resumo.conteudoSha256 = 'abc'; }, 'hash malformado');
  invalida(d => { d.resumo.fracaoInformeLigada = 1.2; }, 'fração fora de 0 a 1');
  invalida(d => { d.resumo.fracaoInformeLigada = 0.9; }, 'fração que não bate com as parcelas');
  invalida(d => { d.resumo.valorInformeSemVinculoReais = 1; }, 'parcelas que não fecham o total');
  invalida(d => { d.resumo.lotesSemVinculo = 7; }, 'lotes que não fecham o total');
  invalida(d => { d.resumo.lotesPorEstado.sem_linha_relatorio = 9; }, 'estados que não fecham os lotes');
  invalida(d => { d.resumo.lotesPorEstado = null; }, 'sem lotes por estado');
  invalida(d => { d.resumo.totalInformeReais = '800000000'; }, 'número em texto');
  assert.equal(caminhoDaConciliacaoDaCompetencia('ABCD11', '2026-09'), '/api/fundos/papel/ABCD11/conciliacao/2026-09');
  assert.equal(caminhoDaConciliacaoDaCompetencia('ABCD11', 'setembro'), null);
});

test('conciliação por competência não muda a peça do resumo da maior data', () => {
  // a resposta da rota por competência tem outro formato: a peça antiga a recusa, em vez de desenhar metade
  assert.equal(validarConciliacao(conciliacao('MXRF11', '2026-06'), 'MXRF11', 'api').estado, 'invalido');
  assert.equal(validarConciliacao(amostraPecasPapel('/api/fundos/papel/KNCR11/conciliacao'), 'KNCR11', 'api').estado, 'com-dados');
});

/* ------------------------------------------------------------------ leitura */
test('as três peças: frases de até 30 palavras e termos do glossário explicados, em todos os estados', () => {
  const casos = [
    ['Resultado trimestral', ResultadoTrimestral, [{ ticker: 'MXRF11', dados: trimestral('MXRF11') }, { ticker: 'KNCR11', dados: trimestral('KNCR11') },
      { ticker: 'HCTR11', dados: trimestral('HCTR11') }, { ticker: 'HCTR11', dados: null }, { ticker: 'HCTR11', dados: null, modo: 'erro' },
      { ticker: 'HCTR11', dados: null, modo: 'sem-api' }, { ticker: 'HCTR11', dados: trimestral('MXRF11') }]],
    ['Eventos de crédito', EventosCredito, [{ ticker: 'KNCR11', dados: eventos('KNCR11') }, { ticker: 'KNSC11', dados: eventos('KNSC11') },
      { ticker: 'HCTR11', dados: eventos('HCTR11') }, { ticker: 'HCTR11', dados: null }, { ticker: 'HCTR11', dados: null, modo: 'erro' },
      { ticker: 'HCTR11', dados: eventos('KNCR11') },
      { ticker: 'KNCR11', dados: mudar(eventos('KNCR11'), d => { d.totalEventos = 120; d.filtro.codigo = 'CRA099000F4'; d.eventos[1].evento.verificabilidade = 'OUTRA';
        d.eventos[0].evento.evidencia.url = 'x'; }) }]],
    ['Conciliação da carteira no mês', ConciliacaoCompetencia, [{ ticker: 'MXRF11', competencia: '2026-06', dados: conciliacao('MXRF11', '2026-06') },
      ...Object.keys(SITUACOES_DA_CONCILIACAO).filter(s => s !== 'REVISADO').concat('NOVA')
        .map(situacao => ({ ticker: 'MXRF11', competencia: '2026-09', dados: { ...conciliacao('MXRF11', '2026-09'), situacao } })),
      { ticker: 'MXRF11', competencia: '2026-03', dados: null }, { ticker: 'MXRF11', competencia: '2026-03', dados: null, modo: 'erro' },
      { ticker: 'HCTR11', competencia: '2026-06', dados: conciliacao('MXRF11', '2026-06') }]],
  ];
  for (const [titulo, Peca, lista] of casos) for (const props of lista) for (const nivel of [3, 4])
    assert.deepEqual(leitura(`<h2>${titulo}</h2>` + render(Peca, { ...props, nivel })), { longas: [], siglas: [] }, titulo + ' ' + JSON.stringify(props).slice(0, 90));
});

test('as três peças: o subtítulo interno segue o nível pedido', () => {
  assert.match(render(ResultadoTrimestral, { ticker: 'MXRF11', dados: trimestral('MXRF11') }), /<h3>Trimestres sem resultado<\/h3>/);
  assert.match(render(ResultadoTrimestral, { ticker: 'MXRF11', dados: trimestral('MXRF11'), nivel: 4 }), /<h4>Trimestres sem resultado<\/h4>/);
  assert.match(render(EventosCredito, { ticker: 'KNCR11', dados: eventos('KNCR11'), nivel: 4 }), /<h4>Atos e comunicados/);
  assert.match(render(ConciliacaoCompetencia, { ticker: 'MXRF11', competencia: '2026-06', dados: conciliacao('MXRF11', '2026-06'), nivel: 4 }), /<h4>Lotes do informe/);
});
