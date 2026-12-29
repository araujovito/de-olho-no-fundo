// Peças reutilizáveis dos FIIs de papel (app/componentes/papel): lógica dos estados e render no Node.
//
// TODOS OS DADOS DESTE ARQUIVO SÃO FICTÍCIOS, criados só para o teste: valores, códigos, emissores, documentos, datas e
// hashes não existem (os do radar e da conciliação vêm de scripts/amostras-fiis-papel-pecas.mjs, no FORMATO real da
// API; os do dividendo, que ainda não tem endpoint, vêm do mesmo arquivo, no formato PROPOSTO). Nenhum deles pode ir para código de produção
// nem para uma rota do site. Os endereços usam os domínios oficiais apenas porque a validação de fonte os exige.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { conferirConsulta, conferirEnvelope, fonteOficial, numeroComFonte, urlDe, urlOficial, DOMINIOS_OFICIAIS } from './app/componentes/papel/fontes.mjs';
import { validarRadar, textosDoRadar, VINCULOS, ESTADOS_DA_CLASSE, ESTADOS_DO_LASTRO } from './app/componentes/papel/radar.mjs';
import { validarDividendo, textosDoDividendo, serieGeradoDistribuido } from './app/componentes/papel/dividendo.mjs';
import { validarConciliacao, textosDaConciliacao, LIMITE_DA_LIGACAO, SITUACOES_DA_CONCILIACAO } from './app/componentes/papel/conciliacao.mjs';
import RadarCredito from './app/componentes/papel/RadarCredito.mjs';
import QualidadeDividendo from './app/componentes/papel/QualidadeDividendo.mjs';
import ConciliacaoCarteira from './app/componentes/papel/ConciliacaoCarteira.mjs';
import { amostraPecasPapel, AVISO_CONCILIACAO, AVISO_RADAR, DIVIDENDO_FICTICIO, ENVELOPE_FICTICIO } from './scripts/amostras-fiis-papel-pecas.mjs';
import { FUNDOS_PAPEL } from './app/fundos-papel.mjs';
import { CONFERIDOS, siglasSemExplicacao } from './app/glossario.mjs';
import { frasesLongas } from './app/frases.mjs';

/* ------------------------------------------------------------------ dados FICTÍCIOS de teste */
const TICKER_FICTICIO = DIVIDENDO_FICTICIO.ticker, envelope = ENVELOPE_FICTICIO;
const fnet = id => 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=' + id;
const cvm = 'https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip';
const doc = (titulo, id, extra = {}) => ({ titulo, url: fnet(id), ...extra });

const api = (ticker, rota) => structuredClone(amostraPecasPapel(`/api/fundos/papel/${ticker}/${rota}`));
/** Radar fictício com mistura de vínculos e estados (40 posições), sem informe, sem código e sem lote de CRI. */
const RADAR = { misto: ['KNCR11', api('KNCR11', 'radar-credito')], semInforme: ['KNSC11', api('KNSC11', 'radar-credito')],
  semCodigo: ['MXRF11', api('MXRF11', 'radar-credito')] };
const CONCILIACAO = { revisada: ['KNCR11', api('KNCR11', 'conciliacao')], pendente: ['KNSC11', api('KNSC11', 'conciliacao')] };
// O mesmo radar misto como a API o serviria sem os informes de CRI do mês: nenhuma posição ligada, todas SEM_LOTE_CRI.
const RADAR_SEM_LOTE = (() => {
  const d = api('KNCR11', 'radar-credito');
  d.fonteCri = null;
  d.posicoes = d.posicoes.slice(0, 3).map(p => ({ ...p, vinculo: 'SEM_LOTE_CRI', evidencia: null }));
  d.cobertura = { posicoesCriCra: 3, posicoesLigadas: 0, valorCriCra: d.posicoes[0].valorFii + d.posicoes[1].valorFii + d.posicoes[2].valorFii, valorLigado: 0, fracaoValorLigado: 0 };
  d.lacunas = ['SEM_LOTE_CRI_MES_CORRESPONDENTE', 'POSICOES_SEM_VINCULO_CONFIRMADO'];
  return d;
})();
const mudar = (dados, mudanca) => { const copia = structuredClone(dados); mudanca(copia); return copia; };

const texto = html => html.replace(/<style>[\s\S]*?<\/style>/g, ' ').replace(/<\/?(time|span|a|code|i)\b[^>]*>/g, '').replace(/<[^>]+>/g, ' ').replace(/&[a-z]+;|&#x?[0-9a-f]+;/gi, ' ').replace(/\s+/g, ' ').trim();
const render = (Peca, dados, ticker = TICKER_FICTICIO, modo) => renderToStaticMarkup(h(Peca, { ticker, dados, modo }));
/** Como scripts/leitura.mjs: sem o texto pronto da API (data-origem="api") e sem as linhas de fonte e de cabeçalho de figura. */
function leitura(html) {
  const limpo = html.replace(/<p[^>]*data-origem="api"[^>]*>[^<]*<\/p>/g, '').replace(/<(title|desc)[^>]*>[^<]*<\/\1>/g, '')
    .replace(/<(span|li) class="linha-fonte[^"]*">[\s\S]*?<\/\1>/g, '').replace(/<p class="gf-cab">[^<]*<\/p>/g, '');
  const blocos = [...limpo.matchAll(/<(p|li|dd|summary|figcaption)\b[^>]*>([\s\S]*?)<\/\1>/g)].map(m => texto(m[2]));
  return { longas: frasesLongas(blocos), siglas: siglasSemExplicacao(texto(limpo), CONFERIDOS) };
}
const ALARME = /alerta|inadimpl|calote|default|risco alto|risco baixo|saudável|seguro|sem problemas|tudo certo|nota de risco/i;
/* ------------------------------------------------------------------ fontes e consulta */
test('fonte oficial: só https, sem credencial, nos domínios aceitos', () => {
  assert.deepEqual([...DOMINIOS_OFICIAIS], ['dados.cvm.gov.br', 'fnet.bmfbovespa.com.br']);
  assert.ok(urlOficial(cvm));
  assert.ok(urlOficial(fnet(1)));
  for (const ruim of ['http://dados.cvm.gov.br/x', 'https://usuario:senha@dados.cvm.gov.br/x', 'https://dados.cvm.gov.br.exemplo.invalid/x',
    'https://exemplo.invalid/fnet.bmfbovespa.com.br', 'javascript:alert(1)', '', null, undefined, 42]) assert.equal(urlOficial(ruim), null, String(ruim));
  assert.equal(urlDe(cvm, 'fnet.bmfbovespa.com.br'), null, 'o domínio certo para cada documento');
  assert.equal(fonteOficial({ titulo: '  ', url: cvm }), null, 'sem título não é fonte');
  assert.equal(fonteOficial({ titulo: 'x', url: fnet(1), dataDocumento: '2026-02-30', pagina: 0 }).dataDocumento, null);
  assert.equal(fonteOficial({ titulo: 'x', url: fnet(1) }).origem, 'Fundos.NET');
});

test('número com fonte: ausente é diferente de sem fonte, e nenhum dos dois vira zero', () => {
  assert.deepEqual(numeroComFonte(null), { ausente: true });
  assert.deepEqual(numeroComFonte(undefined), { ausente: true });
  assert.deepEqual(numeroComFonte({ valor: 1, fonte: { titulo: 'x', url: 'https://exemplo.invalid' } }), { semFonte: true });
  assert.deepEqual(numeroComFonte({ valor: '1', fonte: doc('x', 1) }), { semFonte: true });
  assert.deepEqual(numeroComFonte({ valor: -1, fonte: doc('x', 1) }, { minimo: 0 }), { semFonte: true });
  assert.equal(numeroComFonte({ valor: 0, fonte: doc('x', 1) }).valor, 0, 'zero declarado com fonte é zero');
});

test('consulta: 404 é "não disponível", falha é "erro", e resposta de outro fundo nunca passa', () => {
  const ok = { ticker: TICKER_FICTICIO };
  assert.equal(conferirConsulta(ok, TICKER_FICTICIO, 'api'), null);
  assert.equal(conferirConsulta(ok, TICKER_FICTICIO), null, 'sem modo, vale o que os dados dizem');
  assert.deepEqual(conferirConsulta(null, TICKER_FICTICIO), { estado: 'nao-disponivel' });
  assert.deepEqual(conferirConsulta(undefined, TICKER_FICTICIO, 'ausente'), { estado: 'nao-disponivel' });
  assert.deepEqual(conferirConsulta(ok, TICKER_FICTICIO, 'ausente'), { estado: 'nao-disponivel' }, 'o modo manda: 404 não desenha dado que veio junto');
  assert.deepEqual(conferirConsulta(ok, TICKER_FICTICIO, 'erro'), { estado: 'erro-consulta' });
  assert.deepEqual(conferirConsulta(undefined, TICKER_FICTICIO, 'sem-api'), { estado: 'sem-api' });
  assert.deepEqual(conferirConsulta(null, TICKER_FICTICIO, 'api'), { estado: 'nao-disponivel' });
  assert.equal(conferirConsulta(ok, 'OUTR11', 'api').motivo, 'outro-fundo');
  assert.equal(conferirConsulta(ok, 'tste11', 'api').motivo, 'ticker-malformado');
  assert.equal(conferirConsulta(ok, TICKER_FICTICIO, 'amostra').motivo, 'modo-desconhecido');
  assert.equal(conferirConsulta([ok], TICKER_FICTICIO, 'api').estado, 'invalido');
});

test('envelope (peça sem endpoint): nulo é sem-fonte; outro fundo e leitura sem data ou sem documento são inválidos', () => {
  assert.deepEqual(conferirEnvelope(null, TICKER_FICTICIO), { estado: 'sem-fonte' });
  assert.equal(conferirEnvelope(envelope, 'OUTR11').motivo, 'outro-fundo');
  assert.equal(conferirEnvelope(envelope, 'tste11').motivo, 'ticker-malformado');
  assert.equal(conferirEnvelope([], TICKER_FICTICIO).estado, 'invalido');
  assert.equal(conferirEnvelope({ ...envelope, publicado: false }, TICKER_FICTICIO).estado, 'nao-publicado');
  assert.equal(conferirEnvelope({ ...envelope, publicado: 'true' }, TICKER_FICTICIO).estado, 'nao-publicado');
  assert.equal(conferirEnvelope({ ...envelope, lidoAte: '15/12/2026' }, TICKER_FICTICIO).estado, 'invalido');
  assert.equal(conferirEnvelope({ ...envelope, fontesLidas: [{ titulo: 'x', url: 'https://exemplo.invalid' }] }, TICKER_FICTICIO).estado, 'invalido');
  assert.equal(conferirEnvelope(envelope, TICKER_FICTICIO).lidoAte, '2026-12-15');
});

/* ------------------------------------------------------------------ o que vale para as três peças */
// Títulos sugeridos para o Caderno de cada peça: entram na conferência de siglas, porque na página vêm antes do conteúdo.
const TITULOS = { radar: 'Radar de crédito', 'conciliação': 'Conciliação de carteira', dividendo: 'Qualidade do dividendo' };
// [nome, componente, ticker dos dados com números, dados com números, estados sem dados: [rótulo, dados, modo, data-estado]]
const PECAS = [
  ['radar', RadarCredito, ...RADAR.misto, [['404', null, 'ausente', 'nao-disponivel'], ['dados nulos', null, undefined, 'nao-disponivel'],
    ['falha', null, 'erro', 'erro-consulta'], ['sem API', null, 'sem-api', 'sem-api'], ['404 com dados', RADAR.misto[1], 'ausente', 'nao-disponivel']]],
  ['conciliação', ConciliacaoCarteira, ...CONCILIACAO.revisada, [['404', null, 'ausente', 'nao-disponivel'], ['dados nulos', null, undefined, 'nao-disponivel'],
    ['falha', null, 'erro', 'erro-consulta'], ['sem API', null, 'sem-api', 'sem-api'], ['404 com dados', CONCILIACAO.revisada[1], 'ausente', 'nao-disponivel']]],
  ['dividendo', QualidadeDividendo, TICKER_FICTICIO, DIVIDENDO_FICTICIO, [['dados nulos', null, undefined, 'sem-fonte'],
    ['não publicado', { ...DIVIDENDO_FICTICIO, publicado: false }, undefined, 'nao-publicado']]],
];

for (const [nome, Peca, ticker, dados, semDados] of PECAS) {
  test(`${nome}: sem dados não há número, nome, link nem palavra de alarme`, () => {
    assert.ok(texto(render(Peca, dados, ticker)).match(/\d+(?:[.,]\d+)+/g).length > 2, 'o caso com dados tem números para procurar');
    for (const [rotulo, d, modo, estado] of semDados) {
      const html = render(Peca, d, ticker, modo), t = texto(html);
      assert.match(html, new RegExp(`data-estado="${estado}"`), rotulo);
      assert.doesNotMatch(t, /\d|R\$|%/, `${rotulo}: nenhum algarismo: ${t}`);
      assert.doesNotMatch(t, ALARME, rotulo);
      assert.doesNotMatch(t, /fict[íi]ci/i, `${rotulo}: nenhum nome dos dados`);
      assert.doesNotMatch(html, /href=|<svg|<table|<details/, rotulo);
    }
    if (semDados.some(([, , modo]) => modo === 'erro')) assert.notEqual(texto(render(Peca, null, ticker)), texto(render(Peca, null, ticker, 'erro')),
      '"não disponível" e "erro de consulta" têm textos diferentes');
  });

  test(`${nome}: dados de outro fundo nunca são desenhados`, () => {
    const html = render(Peca, dados, 'OUTR11'), t = texto(html);
    assert.match(html, /data-estado="invalido"/);
    assert.doesNotMatch(t, /\d|fict[íi]ci/i);
    assert.doesNotMatch(html, /href=|<table/);
  });

  test(`${nome}: frases de até 30 palavras e siglas explicadas, em todos os estados`, () => {
    const casos = [[dados, ticker], [dados, 'OUTR11'], ...semDados.map(([, d, modo]) => [d, ticker, modo])];
    for (const [d, t, modo] of casos) assert.deepEqual(leitura(`<h2>${TITULOS[nome]}</h2>` + render(Peca, d, t, modo)), { longas: [], siglas: [] });
  });

  test(`${nome}: sem cartão, cor fixa, semáforo, ícone, seção ou h2 próprios; links só para domínio oficial`, () => {
    const html = render(Peca, dados, ticker);
    assert.doesNotMatch(html, /#[0-9a-fA-F]{3,8}\b(?![-\w])|rgb\(|hsl\(|\b(red|green|yellow|crimson|tomato)\b/i);
    assert.doesNotMatch(html, /box-shadow|border-radius|<img|⚠|✓|✔|●/);
    assert.doesNotMatch(html, /<section|<h2|<h1/, 'a peça devolve o conteúdo: seção e h2 são de quem usa (Caderno)');
    assert.match(html, /<h3>/);
    assert.doesNotMatch(texto(html), /yield|cotação|recomenda|nota de risco|score/i);
    const links = html.match(/href="[^"]+"/g);
    assert.ok(links.length >= 2);
    for (const href of links) assert.match(href, /^href="https:\/\/(dados\.cvm\.gov\.br|fnet\.bmfbovespa\.com\.br)\//);
  });
}

/* ------------------------------------------------------------------ radar (contrato de /radar-credito) */
test('radar: resposta fictícia no formato da API vira resumo, com as contagens por vínculo, classe e lastro', () => {
  const [ticker, dados] = RADAR.misto, r = validarRadar(dados, ticker, 'api');
  assert.equal(r.estado, 'com-dados');
  assert.deepEqual([r.fonteFii.dataReferencia, r.fonteCri.competencia], ['2026-09-30', '2026-09'], 'as duas datas saem juntas');
  assert.equal(r.aviso, AVISO_RADAR);
  assert.deepEqual(r.cobertura, { posicoes: 40, ligadas: 20, valorCriCra: dados.cobertura.valorCriCra, valorLigado: dados.cobertura.valorLigado, fracao: dados.cobertura.fracaoValorLigado });
  assert.deepEqual(r.porVinculo.map(l => [l.chave, l.posicoes]), [['CONFIRMADO_CODIGO_CHAVE', 20], ['SEM_CODIGO_DIRETO', 4],
    ['SEM_REGISTRO_CRI', 4], ['SEM_LOTE_CRA', 4], ['CODIGO_AMBIGUO', 4], ['IDENTIDADE_DIVERGENTE', 4]]);
  assert.deepEqual(r.porClasse.map(l => [l.chave, l.posicoes]), [['ADIMPLENTE_DECLARADO', 12], ['EM_ATRASO_DECLARADO', 4], ['NAO_VERIFICADO', 4]]);
  assert.deepEqual(r.porLastro.map(l => [l.chave, l.posicoes]), [['SINAL_DECLARADO', 4], ['SEM_SINAL_NOS_CAMPOS', 8], ['NAO_VERIFICADO', 4], ['NAO_VERIFICADO_DIVERGENCIA', 4]]);
  assert.equal(r.ligadas.length + r.semVinculo.length, 40);
  assert.ok(r.semVinculo.every(p => p.evidencia === null));
  assert.deepEqual(r.lacunas.map(l => l.codigo), ['SEM_LOTE_CRA_MES_CORRESPONDENTE', 'POSICOES_SEM_VINCULO_CONFIRMADO', 'DECLARACOES_COM_DADOS_LIMITADOS_OU_DIVERGENTES']);
});

test('radar: sem informe, sem código direto e sem informes de CRI do mês são estados diferentes', () => {
  const semInforme = validarRadar(RADAR.semInforme[1], RADAR.semInforme[0]);
  assert.deepEqual([semInforme.estado, semInforme.aviso, semInforme.lacunas[0].codigo], ['sem-informe', AVISO_RADAR, 'SEM_INFORME_TRIMESTRAL_NA_REFERENCIA']);
  const semCodigo = validarRadar(RADAR.semCodigo[1], RADAR.semCodigo[0]);
  assert.deepEqual([semCodigo.estado, semCodigo.cobertura.ligadas, semCodigo.cobertura.fracao, semCodigo.porClasse.length], ['com-dados', 0, 0, 0]);
  const semLote = validarRadar(RADAR_SEM_LOTE, 'KNCR11');
  assert.deepEqual([semLote.estado, semLote.fonteCri, semLote.porVinculo.map(l => l.chave)], ['com-dados', null, ['SEM_LOTE_CRI']]);
  // Os demais fundos do cadastro recebem esse mesmo estado na amostra (o cadastro tem mais de três fundos na integração).
  for (const f of FUNDOS_PAPEL.filter(f => !['KNCR11', 'KNSC11', 'MXRF11'].includes(f.ticker)))
    assert.deepEqual(validarRadar(api(f.ticker, 'radar-credito'), f.ticker).porVinculo.map(l => l.chave), ['SEM_LOTE_CRI'], f.ticker);
  assert.equal(amostraPecasPapel('/api/fundos/papel/FICT11/radar-credito'), null, 'fundo fora do catálogo: 404');
  assert.equal(amostraPecasPapel('/api/fundos/papel/KNCR11'), undefined, 'a ficha não é rota deste arquivo');
});

test('radar: enum desconhecido vira "não verificado" ou "não reconhecido", nunca um estado bom', () => {
  const [ticker, dados] = RADAR.misto;
  const r = validarRadar(mudar(dados, d => {
    d.posicoes[0].evidencia.classe.estado = 'OTIMO'; d.posicoes[0].evidencia.lastro.estado = 'TUDO_PAGO';
    d.posicoes[2].vinculo = 'VINCULO_NOVO'; d.posicoes[2].evidencia = d.posicoes[0].evidencia;
    d.situacaoFundo = 'ADIMPLENTE'; d.lacunas.push('LACUNA_NOVA');
  }), ticker);
  assert.equal(r.estado, 'com-dados');
  assert.deepEqual([r.posicoes[0].evidencia.classe.estado, r.posicoes[0].evidencia.lastro.estado], ['NAO_VERIFICADO', 'NAO_VERIFICADO']);
  assert.deepEqual([r.posicoes[2].vinculo, r.posicoes[2].evidencia], [null, null], 'evidência de posição não ligada é descartada');
  assert.deepEqual(r.porVinculo.at(-1), { chave: null, rotulo: 'Vínculo não reconhecido', textura: 'tracejada', posicoes: 1 });
  assert.match(r.lacunas.at(-1).frase, /não reconhecida/);
  const t = texto(render(RadarCredito, mudar(dados, d => { d.situacaoFundo = 'ADIMPLENTE'; }), ticker));
  // valor fora do contrato não é repetido na tela nem vira estado bom: é dito como não reconhecido
  assert.match(t, /Situação do fundo Situação não reconhecida pela tela/);
  assert.doesNotMatch(t, /ADIMPLENTE/);
  assert.doesNotMatch(t, /ADIMPLENTE(?!_)/, 'a situação do fundo é sempre "não verificado"');
  const palavras = [...Object.values(VINCULOS), ...Object.values(ESTADOS_DA_CLASSE), ...Object.values(ESTADOS_DO_LASTRO)];
  assert.ok(palavras.every(s => ['cheia', 'tracejada', 'hachura'].includes(s.textura) && !ALARME.test(s.rotulo)));
});

test('radar: resposta malformada é recusada sem desenhar número', () => {
  const [ticker, dados] = RADAR.misto;
  const ruins = {
    'sem aviso': d => { d.aviso = ' '; },
    'fonte do FII fora do domínio oficial': d => { d.fonteFii.fonteUrl = 'https://exemplo.invalid/informe.zip'; },
    'fonte do CRI em http': d => { d.fonteCri.fonteUrl = d.fonteCri.fonteUrl.replace('https', 'http'); },
    'competência do CRI de outro mês': d => { d.fonteCri.competencia = '2026-08-01'; },
    'cobertura que não bate com a lista': d => { d.cobertura.posicoesLigadas = 39; },
    'fração fora de 0 a 1': d => { d.cobertura.fracaoValorLigado = 79.4; },
    'posição sem valor': d => { d.posicoes[3].valorFii = null; },
    'ordem repetida': d => { d.posicoes[1].ordem = 1; },
    'posições que não são lista': d => { d.posicoes = {}; },
    'ligada sem informes de CRI': d => { d.fonteCri = null; },
    'sem informe mas com posições': d => { d.fonteFii = null; },
  };
  for (const [nome, mudanca] of Object.entries(ruins)) {
    const ruim = mudar(dados, mudanca);
    assert.equal(validarRadar(ruim, ticker).estado, 'invalido', nome);
    assert.doesNotMatch(texto(render(RadarCredito, ruim, ticker)), /\d/, nome);
  }
  const semFracao = validarRadar(mudar(dados, d => { d.cobertura.fracaoValorLigado = null; }), ticker);
  assert.deepEqual([semFracao.estado, semFracao.cobertura.fracao], ['com-dados', null], 'fração nula é do contrato: não vira zero');
  assert.match(texto(render(RadarCredito, mudar(dados, d => { d.cobertura.fracaoValorLigado = null; }), ticker)), /fração não calculada pela fonte/);
});

test('radar: a tela cumpre as regras do contrato', () => {
  const [ticker, dados] = RADAR.misto, html = render(RadarCredito, dados, ticker, 'api'), t = texto(html);
  for (const trecho of ['Carteira do fundo Informe trimestral de 30/09/2026, versão 1', 'Declarações dos CRI Informes mensais de CRI de 09/2026', 'Declarações dos CRA informes de CRA do mês não importados',
    'não são uma medição simultânea', AVISO_RADAR, 'Situação do fundo Não verificado', '79,42%', 'não medida de risco',
    'Posições em CRI e CRA 40', 'Posições com vínculo confirmado 20', 'R$ 2.885.416.666,66', 'R$ 2.291.666.666,66',
    'Ligada por código e chave 20', 'Identidade divergente entre os documentos 4', 'Declarada adimplente 12', 'Declarada em atraso 4',
    'Sinal declarado no lastro 4', 'Sem sinal nos campos consultados 8', 'Não verificado: campos divergentes 4',
    'A declaração não prova pagamento ao fundo', 'Sem sinal nos campos não significa adimplência', 'não de títulos únicos nem de devedores',
    'Ver as 20 posições com vínculo confirmado', 'Ver as 20 posições sem vínculo confirmado', 'Ver os montantes declarados do lastro, por emissão',
    'Montantes da emissão inteira, em reais: não são do fundo nem da posição', 'nenhum percentual é calculado', 'Emissor informado não é devedor',
    'R$ 97.330.081,40', 'R$ 420.000.000,00', 'Há posições sem vínculo confirmado']) assert.ok(t.includes(trecho), 'falta: ' + trecho);
  assert.match(html, new RegExp(`<p class="peca-aviso" data-origem="api">${AVISO_RADAR.slice(0, 30)}`));
  assert.equal((html.match(/<details/g) ?? []).length, 3, 'as três tabelas ficam recolhidas');
  assert.doesNotMatch(html, /<details[^>]* open/, 'nenhuma tabela nasce aberta');
  assert.equal((html.match(/<tbody>[\s\S]*?<\/tbody>/g) ?? []).map(b => b.split('<tr>').length - 1).join(), '20,20,20');
  assert.match(html, /role="img" aria-label="Barra de proporção: 79,42% do valor com vínculo confirmado, 20,58% sem vínculo confirmado\."/);
  // Montantes do lastro só aparecem na tabela da emissão: nenhuma soma nem percentual deles fora dela.
  const fora = texto(html.replace(/<details[\s\S]*?<\/details>/g, ''));
  assert.doesNotMatch(fora, /97\.330\.081|24\.601\.326|314\.637\.432/);
  assert.equal((t.match(/%/g) ?? []).length, 3, 'só a fração de cobertura (número e dois rótulos da barra) é percentual');
  // Sem agregação por emissor: o nome do emissor só aparece nas linhas das posições.
  assert.doesNotMatch(fora, /Securitizadora Fictícia/);
});

test('radar: sem informe mostra o aviso e a lacuna, sem tabela; sem ligadas não mostra tabela de declarações', () => {
  const semInforme = render(RadarCredito, RADAR.semInforme[1], RADAR.semInforme[0]), t = texto(semInforme);
  assert.match(semInforme, /data-estado="sem-informe"/);
  assert.ok(t.includes(AVISO_RADAR) && t.includes('Sem informe trimestral importado') && t.includes('Não há informe trimestral importado para a data consultada.'));
  assert.doesNotMatch(semInforme, /<table|<details|href=/);
  assert.deepEqual(leitura('<h2>Radar de crédito</h2>' + semInforme), { longas: [], siglas: [] });
  assert.doesNotMatch(texto(semInforme.replace(/<p class="peca-aviso"[^>]*>[^<]*<\/p>/, '')), /\d/);
  const semCodigo = render(RadarCredito, RADAR.semCodigo[1], RADAR.semCodigo[0]), u = texto(semCodigo);
  assert.equal((semCodigo.match(/<details/g) ?? []).length, 1);
  for (const trecho of ['0,00%', 'Posições com vínculo confirmado 0', 'Sem código direto no informe 6', 'nenhuma posição com vínculo confirmado', 'Ver as 6 posições sem vínculo confirmado'])
    assert.ok(u.includes(trecho), 'falta: ' + trecho);
  const semLote = texto(render(RadarCredito, RADAR_SEM_LOTE, 'KNCR11'));
  assert.ok(semLote.includes('informes de CRI do mês não importados') && semLote.includes('Sem informes de CRI importados no mês 3'));
});

/* ------------------------------------------------------------------ conciliação (contrato de /conciliacao) */
test('conciliação: cada situação do contrato tem a sua mensagem, e só REVISADO tem número', () => {
  const [ticker, revisada] = CONCILIACAO.revisada;
  assert.deepEqual(Object.keys(SITUACOES_DA_CONCILIACAO), ['SEM_INFORME', 'SEM_CONCILIACAO', 'PENDENTE_REVISAO', 'REVOGADO', 'FONTES_DIVERGENTES_OU_DESATUALIZADAS', 'REVISADO']);
  const mensagens = { SEM_INFORME: 'Sem informe trimestral importado', SEM_CONCILIACAO: 'Conciliação ainda não importada para esta data',
    PENDENTE_REVISAO: 'Conciliação aguardando revisão explícita', REVOGADO: 'Revisão revogada; resumo indisponível',
    FONTES_DIVERGENTES_OU_DESATUALIZADAS: 'Fontes ou resultado alterados; nova verificação necessária' };
  for (const [situacao, mensagem] of Object.entries(mensagens)) {
    // De propósito com o resumo junto: fora de REVISADO ele é ignorado, e nenhum zero aparece no lugar.
    const dados = { ...revisada, situacao, dataReferencia: situacao === 'SEM_INFORME' ? null : revisada.dataReferencia };
    const r = validarConciliacao(dados, ticker, 'api');
    assert.deepEqual([r.estado, r.situacao, r.rotulo, r.resumo], ['sem-resumo', situacao, mensagem, undefined]);
    const html = render(ConciliacaoCarteira, dados, ticker), t = texto(html);
    assert.match(html, /data-estado="sem-resumo"/);
    assert.ok(t.includes(mensagem), t);
    assert.doesNotMatch(t.replace('30/09/2026', ''), /\d|R\$|%/, 'nenhum número além da data de referência: ' + t);
    assert.doesNotMatch(html, /href=|<table/);
    assert.doesNotMatch(t, ALARME);
    assert.deepEqual(leitura('<h2>Conciliação de carteira</h2>' + html), { longas: [], siglas: [] }, situacao);
  }
  assert.equal(validarConciliacao(CONCILIACAO.pendente[1], CONCILIACAO.pendente[0]).situacao, 'SEM_INFORME');
  const nova = validarConciliacao({ ...revisada, situacao: 'APROVADO_AUTOMATICO' }, ticker);
  assert.deepEqual([nova.estado, nova.rotulo, nova.resumo], ['sem-resumo', 'Situação não reconhecida; resumo não exibido', undefined], 'situação desconhecida nunca é tratada como revisada');
  assert.notDeepEqual(textosDaConciliacao({ estado: 'nao-disponivel' }), textosDaConciliacao({ estado: 'erro-consulta' }));
});

test('conciliação: resumo fora do contrato é recusado inteiro', () => {
  const [ticker, dados] = CONCILIACAO.revisada;
  const ruins = {
    'REVISADO sem resumo': d => { d.resumo = null; },
    'resumo de outro fundo': d => { d.resumo.ticker = 'OUTR11'; },
    'resumo de outra data': d => { d.resumo.dataReferencia = '2026-06-30'; },
    'sem aviso': d => { delete d.resumo.aviso; },
    'informe fora do portal da CVM': d => { d.resumo.informe.url = d.resumo.relatorio.url; },
    'relatório fora do Fundos.NET': d => { d.resumo.relatorio.url = 'https://exemplo.invalid/relatorio.pdf'; },
    'hash malformado': d => { d.resumo.relatorio.sha256 = 'abc'; },
    'fração em percentual': d => { d.resumo.fracaoInformeLigada = 82; },
    'fração que não bate com os valores': d => { d.resumo.fracaoInformeLigada = 0.9; },
    'partes que não fecham o total': d => { d.resumo.valorInformeNaoLigadoReais = 1; },
    'valor negativo': d => { d.resumo.totalRelatorioMilhoes = -1; },
    'contagem que não é inteiro': d => { d.resumo.lotesSemLinha = '5'; },
    'divergência sem código': d => { d.resumo.divergencias[0].codigo = ''; },
    'lista de divergências diferente da contagem DIVERGE': d => { d.resumo.divergencias.pop(); },
  };
  for (const [nome, mudanca] of Object.entries(ruins)) {
    const ruim = mudar(dados, mudanca);
    assert.equal(validarConciliacao(ruim, ticker).estado, 'invalido', nome);
    assert.doesNotMatch(texto(render(ConciliacaoCarteira, ruim, ticker)), /\d/, nome);
  }
  const outraClasse = validarConciliacao(mudar(dados, d => { d.resumo.tranchesPorClasse.CLASSE_NOVA = 2; }), ticker);
  assert.deepEqual(outraClasse.resumo.tranches.at(-1), { classe: null, rotulo: 'Classe não reconhecida', tranches: 2 });
});

test('conciliação: com resumo revisado, métricas, unidades separadas, divergências, fontes e avisos aparecem', () => {
  const [ticker, dados] = CONCILIACAO.revisada, html = render(ConciliacaoCarteira, dados, ticker, 'api'), t = texto(html);
  for (const trecho of ['Resumo revisado das fontes coletadas', 'Data de referência: 30/09/2026. Revisado em 20/12/2026.', '82,00%',
    'No informe trimestral, em reais', 'Total em CRI e CRA R$ 1.500.000.000,00', 'Valor ligado por código R$ 1.230.000.000,00', 'Valor não ligado R$ 270.000.000,00',
    'Lotes ligados 31', 'Lotes sem chave (sem código para ligar) 4', 'Lotes sem linha (código fora do relatório) 5', 'No relatório do gestor, em milhões de reais', 'Total em CRI e CRA R$ 1.498,70 mi',
    'Linhas agrupadas (vários títulos numa só) 2', 'Valor das linhas agrupadas R$ 61,25 mi', 'Os totais não são somados nem comparados aqui',
    AVISO_CONCILIACAO, LIMITE_DA_LIGACAO, 'Cobertura não é medida de risco', 'Valor igual no arredondamento 14',
    'Deslocamento comum (descrição, não prova de causa) 6', 'Diverge 3', 'Não repartida (comparada só pela soma) 1',
    '7 99A0000101 R$ 104,50 mi R$ 103.650.000,00', '8 99A0000101 R$ 22,30 mi R$ 20.100.000,00', '12 99A0000102 R$ 41,70 mi R$ 39.900.000,55',
    'Informe trimestral: arquivo de 2026 (Portal de Dados Abertos da CVM, versão 1, coletado em 28/12/2026) SHA-256 ' + 'a'.repeat(64),
    'Relatório do gestor: documento de 30/09/2026 (Fundos.NET, documento 9000001, versão 1, coletado em 18/12/2026) SHA-256 ' + 'd'.repeat(64),
    'Conciliação: versão 2 SHA-256 ' + 'c'.repeat(64), 'que não é o patrimônio líquido']) assert.ok(t.includes(trecho), 'falta: ' + trecho);
  assert.equal(LIMITE_DA_LIGACAO, 'Ligação por código não confirma igualdade de valor nem ausência de risco.');
  assert.match(html, /role="img" aria-label="Barra de proporção: 82,00% do valor ligado por código, 18,00% sem ligação\."/);
  assert.match(html, /class="peca-proporcao-ligada" style="width:82\.0000%"/);
  assert.match(html, /<p class="peca-aviso" data-origem="api">Ligação por código não comprova/);
  assert.ok(html.indexOf('peca-aviso') < html.indexOf('Tranches divergentes') && html.indexOf('peca-numero-grande') < html.indexOf('peca-aviso'), 'o aviso fica junto das métricas');
  assert.match(html, /href="https:\/\/fnet\.bmfbovespa\.com\.br\/fnet\/publico\/visualizarDocumento\?id=9000001"/);
  // Nenhuma diferença entre relatório (milhões) e informe (reais) é calculada.
  assert.doesNotMatch(t, /0,85|850\.000|diferença de/i);
  const semDivergencia = texto(render(ConciliacaoCarteira, mudar(dados, d => { d.resumo.divergencias = []; d.resumo.tranchesPorClasse.DIVERGE = 0; }), ticker));
  assert.match(semDivergencia, /Nenhuma tranche classificada como divergente neste resumo\. Isso não confirma igualdade de valor nas demais\./);
  const muitas = mudar(dados, d => { d.resumo.divergencias = Array.from({ length: 13 }, (_, i) => ({ codigo: '99A00002' + i, ordemRelatorio: i + 1, relatorioMilhoes: 1, informeReais: 2 })); d.resumo.tranchesPorClasse.DIVERGE = 13; });
  assert.match(render(ConciliacaoCarteira, muitas, ticker), /<details><summary>Ver as 13 tranches divergentes<\/summary>/);
});

/* ------------------------------------------------------------------ dividendo */
test('dividendo: os cinco estados, e vazio conferido não soa como "sem problemas"', () => {
  const vazio = { ...DIVIDENDO_FICTICIO, competencias: [] };
  assert.equal(validarDividendo(null, TICKER_FICTICIO).estado, 'sem-fonte');
  assert.equal(validarDividendo({ ...DIVIDENDO_FICTICIO, publicado: false }, TICKER_FICTICIO).estado, 'nao-publicado');
  assert.equal(validarDividendo(vazio, TICKER_FICTICIO).estado, 'vazio-conferido');
  assert.equal(validarDividendo(DIVIDENDO_FICTICIO, TICKER_FICTICIO).estado, 'com-dados');
  assert.equal(validarDividendo(DIVIDENDO_FICTICIO, 'OUTR11').estado, 'invalido');
  assert.equal(validarDividendo({ ...DIVIDENDO_FICTICIO, competencias: 'x' }, TICKER_FICTICIO).estado, 'invalido');
  assert.equal(validarDividendo({ ...DIVIDENDO_FICTICIO, lidoAte: null }, TICKER_FICTICIO).estado, 'invalido');
  const html = render(QualidadeDividendo, vazio), t = texto(html);
  assert.match(html, /data-estado="vazio-conferido"/);
  assert.match(t, /nas fontes lidas até 15\/12\/2026/);
  assert.match(t, /Isso não significa que o fundo deixou de gerar resultado nem que deixou de distribuir/);
  assert.match(html, /href="https:\/\/fnet\.bmfbovespa\.com\.br[^"]+id=9000001"/, 'o documento lido tem link');
  assert.doesNotMatch(t, ALARME);
  assert.deepEqual(leitura(html), { longas: [], siglas: [] });
  assert.notDeepEqual(textosDoDividendo(validarDividendo(vazio, TICKER_FICTICIO)), textosDoDividendo({ estado: 'sem-fonte' }));
  const semFonte = texto(render(QualidadeDividendo, null));
  assert.match(semFonte, /ainda não existe para este fundo/);
  assert.match(semFonte, /As fontes seriam/);
  assert.doesNotMatch(render(QualidadeDividendo, DIVIDENDO_FICTICIO), /exemplo\.invalid/, 'endereço não oficial nunca vira link nem texto');
});

test('dividendo: três medidas separadas, número sem fonte descartado, competência sem número com fonte descartada', () => {
  const r = validarDividendo(DIVIDENDO_FICTICIO, TICKER_FICTICIO);
  assert.deepEqual(r.competencias.map(c => c.competencia), ['2026-11', '2026-10', '2026-09']);
  const [nov, out, set] = r.competencias;
  assert.deepEqual([nov.resultadoContabil.valor, nov.caixa, nov.proventoDeclarado], [-0.12, null, null]);
  assert.deepEqual([out.resultadoContabil.valor, out.caixa, out.proventoDeclarado.valor], [1.1234, null, 1.05]);
  assert.deepEqual([set.resultadoContabil.valor, set.caixa.valor, set.proventoDeclarado.valor], [0.95, 0.91, 1]);
  assert.deepEqual(r.descartados, { semFonte: 1, malformados: 0, numerosSemFonte: 1 });
  assert.deepEqual(serieGeradoDistribuido(r.competencias), [
    { competencia: '2026-09', resultado: 0.95, provento: 1 }, { competencia: '2026-10', resultado: 1.1234, provento: 1.05 },
    { competencia: '2026-11', resultado: -0.12, provento: null }]);
});

test('dividendo: competência repetida ou malformada e provento negativo não são exibidos', () => {
  const f = doc('x', 1), c = (competencia, valor = 1) => ({ competencia, proventoDeclarado: { valor, fonte: f } });
  const r = validarDividendo({ ...DIVIDENDO_FICTICIO, competencias: [c('2026-01'), c('2026-02'), c('2026-02', 2), c('2026-13'), c('2026-03', -1), null] }, TICKER_FICTICIO);
  assert.deepEqual(r.competencias.map(x => x.competencia), ['2026-01']);
  assert.deepEqual(r.descartados, { semFonte: 1, malformados: 4, numerosSemFonte: 0 });
});

test('dividendo: com dados fictícios, cada número aparece com a fonte, sem yield, preço ou projeção', () => {
  const html = render(QualidadeDividendo, DIVIDENDO_FICTICIO), t = texto(html);
  for (const trecho of ['3 competências com número e fonte, nas fontes lidas até 15/12/2026', 'R$ 0,95', 'R$ 0,91', 'R$ 1,00', 'R$ 1,1234', 'R$ 1,05',
    'R$ -0,12', '09/2026', '10/2026', '11/2026', 'Resultado contábil: Demonstração fictícia de setembro (Fundos.NET, p. 8)',
    'Caixa gerado: Demonstração fictícia de setembro (Fundos.NET, p. 9)', 'Provento declarado: Aviso de rendimentos fictício de setembro (Fundos.NET)',
    '1 competência sem fonte oficial não exibida', '1 número sem fonte oficial não exibido', 'nunca como zero']) {
    assert.ok(t.includes(trecho), 'falta: ' + trecho);
  }
  assert.doesNotMatch(t, /yield|cotação|projeç|previsto para|08\/2026|R\$ 0,40|R\$ 0,98/i, 'sem yield, preço, projeção ou número sem fonte');
  assert.match(html, /<figure class="gf"/);
  assert.equal((html.match(/<svg /g) ?? []).length, 2, 'versão larga e compacta');
  assert.match(html, /<details><summary>Ver os números em tabela<\/summary>/);
  assert.match(html, /<desc[^>]*>[^<]*11\/2026: resultado contábil R\$ -0,120, provento declarado não divulgado/);
  assert.match(html, /<h3>/);
  const variaveis = new Set(html.match(/var\(--[a-z0-9-]+\)/g));
  const permitidas = ['--cor-superficie', '--cor-texto', '--cor-texto-2', '--cor-filete', '--cor-dado-1', '--cor-dado-fundo', '--cor-marca',
    '--fonte-sans', '--tam-12', '--tam-13', '--tam-15', '--gf-tam-12'];
  for (const v of variaveis) assert.ok(permitidas.includes(v.slice(4, -1)), `variável fora da lista: ${v}`);
});

/* ------------------------------------------------------------------ código */
test('nenhum ticker literal nas peças nem no gráfico delas', () => {
  const pastas = ['./app/componentes/papel/', './app/graficos/papel/'];
  let arquivos = 0;
  for (const pasta of pastas) for (const nome of readdirSync(new URL(pasta, import.meta.url))) {
    arquivos++;
    const codigo = readFileSync(new URL(pasta + nome, import.meta.url), 'utf8');
    assert.doesNotMatch(codigo, /\b[A-Z]{4}1[1-9]\b/, nome);
  }
  assert.ok(arquivos >= 9);
  assert.doesNotMatch(readFileSync(new URL('./app/componentes/papel/radar.mjs', import.meta.url), 'utf8') + readFileSync(new URL('./app/componentes/papel/RadarCredito.mjs', import.meta.url), 'utf8'),
    /reduce\(|percentualAtraso|porEmissor|porDevedor/, 'o radar não soma valores nem agrega por emissor ou devedor');
  const css = readFileSync(new URL('./app/fundos-papel/pecas.css', import.meta.url), 'utf8');
  assert.doesNotMatch(css, /\b[A-Z]{4}1[1-9]\b/);
  assert.doesNotMatch(css.replace(/\/\*[\s\S]*?\*\//g, ''), /#[0-9a-fA-F]{3,8}\b|rgb\(|hsl\(|box-shadow|gradient\(|border-radius/, 'CSS só com tokens, sem sombra nem canto redondo');
  for (const linha of css.replace(/\/\*[\s\S]*?\*\//g, '').split('\n').filter(l => l.includes('{') && !l.trim().startsWith('@')))
    assert.match(linha.trim(), /^\.papel /, 'seletor fora de .papel: ' + linha);
});
