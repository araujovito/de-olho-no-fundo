// Página de conferência visual das peças dos FIIs de papel (app/componentes/papel), FORA do site: renderiza os três
// componentes em todos os estados num HTML estático, com o CSS do site embutido e a faixa "DADOS FICTÍCIOS DE TESTE".
// Os dados vêm de scripts/amostras-fiis-papel-pecas.mjs (inventados). Não existe rota pública com isto, de propósito.
//
// Com --navegador, abre o HTML no Firefox ou no Chromium (puppeteer-core), tira capturas de página inteira em
// 1366 e 390 px, no layout atual e no Z, confere que a página não rola na horizontal e roda o axe-core (falha com
// violação séria ou crítica, como scripts/axe.mjs).
//
// Uso (da pasta frontend/): node scripts/papel-pecas-estatico.mjs <pasta-de-saída> [--navegador] [--so=radar,eventos]
//   NAVEGADOR=firefox CHROME_PATH=/usr/bin/firefox para usar o Firefox.
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import RadarCredito from '../app/componentes/papel/RadarCredito.mjs';
import QualidadeDividendo from '../app/componentes/papel/QualidadeDividendo.mjs';
import ConciliacaoCarteira from '../app/componentes/papel/ConciliacaoCarteira.mjs';
import ResultadoTrimestral from '../app/componentes/papel/ResultadoTrimestral.mjs';
import EventosCredito from '../app/componentes/papel/EventosCredito.mjs';
import ConciliacaoCompetencia from '../app/componentes/papel/ConciliacaoCompetencia.mjs';
import { amostraPecasPapel, DIVIDENDO_FICTICIO } from './amostras-fiis-papel-pecas.mjs';
import { amostraPecas2 } from './amostras-papel-pecas2.mjs';

const aqui = dirname(fileURLToPath(import.meta.url)), app = join(aqui, '..', 'app');
const [saida, ...opcoes] = process.argv.slice(2);
if (!saida) { console.error('Uso: node scripts/papel-pecas-estatico.mjs <pasta-de-saída> [--navegador]'); process.exit(2); }
mkdirSync(saida, { recursive: true });

const api = (ticker, rota) => structuredClone(amostraPecasPapel(`/api/fundos/papel/${ticker}/${rota}`));
const radarMisto = api('KNCR11', 'radar-credito'), revisada = api('KNCR11', 'conciliacao');
const radarSemLote = (() => {
  const d = structuredClone(radarMisto);
  d.fonteCri = null;
  d.posicoes = d.posicoes.slice(0, 3).map(p => ({ ...p, vinculo: 'SEM_LOTE_CRI', evidencia: null }));
  d.cobertura = { posicoesCriCra: 3, posicoesLigadas: 0, valorCriCra: d.posicoes.reduce((s, p) => s + p.valorFii, 0), valorLigado: 0, fracaoValorLigado: 0 };
  d.lacunas = ['SEM_LOTE_CRI_MES_CORRESPONDENTE', 'POSICOES_SEM_VINCULO_CONFIRMADO'];
  return d;
})();
const T = DIVIDENDO_FICTICIO.ticker;
// Peças sobre os contratos de resultado trimestral, eventos de crédito e conciliação por competência.
const trimestral = t => structuredClone(amostraPecas2(`/api/v1/fundos/papel/${t}/dividendos/trimestral`));
const eventos = t => structuredClone(amostraPecas2(`/api/fundos/papel/${t}/radar-credito/eventos`));
const doMes = (t, mes) => structuredClone(amostraPecas2(`/api/fundos/papel/${t}/conciliacao/${mes}`));
const CASOS_2 = [
  ['trimestral-dados', 'Resultado trimestral: três trimestres declarados e um sem informe', ResultadoTrimestral, { ticker: 'MXRF11', dados: trimestral('MXRF11'), modo: 'api' }],
  ['trimestral-versao', 'Resultado trimestral: versão vigente sem resultado', ResultadoTrimestral, { ticker: 'KNCR11', dados: trimestral('KNCR11'), modo: 'api' }],
  ['trimestral-lacunas', 'Resultado trimestral: nenhum trimestre declarado', ResultadoTrimestral, { ticker: 'HCTR11', dados: trimestral('HCTR11'), modo: 'api' }],
  ['trimestral-404', 'Resultado trimestral: fundo fora do catálogo (404)', ResultadoTrimestral, { ticker: T, dados: null, modo: 'ausente' }],
  ['trimestral-invalido', 'Resultado trimestral: resposta de outro fundo (recusada)', ResultadoTrimestral, { ticker: T, dados: trimestral('MXRF11'), modo: 'api' }],
  ['eventos-dados', 'Eventos de crédito: previsto, retificado, cancelado e fonte divergente', EventosCredito, { ticker: 'KNCR11', dados: eventos('KNCR11'), modo: 'api' }],
  ['eventos-vazio', 'Eventos de crédito: informe lido, nenhum evento cadastrado', EventosCredito, { ticker: 'HCTR11', dados: eventos('HCTR11'), modo: 'api' }],
  ['eventos-sem-informe', 'Eventos de crédito: sem informe trimestral', EventosCredito, { ticker: 'KNSC11', dados: eventos('KNSC11'), modo: 'api' }],
  ['eventos-404', 'Eventos de crédito: fundo fora do catálogo (404)', EventosCredito, { ticker: T, dados: null, modo: 'ausente' }],
  ['eventos-erro', 'Eventos de crédito: consulta falhou', EventosCredito, { ticker: T, dados: null, modo: 'erro' }],
  ['mes-revisada', 'Conciliação no mês: resumo revisado', ConciliacaoCompetencia, { ticker: 'MXRF11', competencia: '2026-06', dados: doMes('MXRF11', '2026-06'), modo: 'api' }],
  ...[['PENDENTE_REVISAO', 'revisão pendente'], ['REVOGADO', 'revisão revogada'], ['FONTES_DIVERGENTES_OU_DESATUALIZADAS', 'fontes alteradas']].map(([s, nome]) =>
    ['mes-' + s.toLowerCase(), 'Conciliação no mês: ' + nome, ConciliacaoCompetencia,
      { ticker: 'MXRF11', competencia: '2026-09', dados: { ...doMes('MXRF11', '2026-09'), situacao: s }, modo: 'api' }]),
  ['mes-404', 'Conciliação no mês: mês ou fundo fora do contrato (404)', ConciliacaoCompetencia, { ticker: 'MXRF11', competencia: '2026-03', dados: null, modo: 'ausente' }],
];

// [id, título do caderno, componente, props]
const CASOS = [
  ['radar-misto', 'Radar de crédito: vínculos e estados misturados', RadarCredito, { ticker: 'KNCR11', dados: radarMisto, modo: 'api' }],
  ['radar-sem-codigo', 'Radar de crédito: nenhuma posição com código direto', RadarCredito, { ticker: 'MXRF11', dados: api('MXRF11', 'radar-credito'), modo: 'api' }],
  ['radar-sem-lote', 'Radar de crédito: informes de CRI do mês não importados', RadarCredito, { ticker: 'KNCR11', dados: radarSemLote, modo: 'api' }],
  ['radar-sem-informe', 'Radar de crédito: sem informe trimestral', RadarCredito, { ticker: 'KNSC11', dados: api('KNSC11', 'radar-credito'), modo: 'api' }],
  ['radar-404', 'Radar de crédito: fundo fora do catálogo (404)', RadarCredito, { ticker: T, dados: null, modo: 'ausente' }],
  ['radar-erro', 'Radar de crédito: consulta falhou', RadarCredito, { ticker: T, dados: null, modo: 'erro' }],
  ['radar-invalido', 'Radar de crédito: resposta de outro fundo (recusada)', RadarCredito, { ticker: T, dados: radarMisto, modo: 'api' }],
  ['conciliacao-revisada', 'Conciliação de carteira: resumo revisado', ConciliacaoCarteira, { ticker: 'KNCR11', dados: revisada, modo: 'api' }],
  ...[['PENDENTE_REVISAO', 'revisão pendente'], ['SEM_CONCILIACAO', 'ainda não importada'], ['REVOGADO', 'revisão revogada'],
    ['FONTES_DIVERGENTES_OU_DESATUALIZADAS', 'fontes alteradas']].map(([s, nome]) =>
    ['conciliacao-' + s.toLowerCase(), 'Conciliação de carteira: ' + nome, ConciliacaoCarteira,
      { ticker: 'KNSC11', dados: { ...api('KNSC11', 'conciliacao'), situacao: s }, modo: 'api' }]),
  ['conciliacao-sem-informe', 'Conciliação de carteira: sem informe trimestral', ConciliacaoCarteira,
    { ticker: 'KNSC11', dados: { ticker: 'KNSC11', dataReferencia: null, situacao: 'SEM_INFORME', resumo: null }, modo: 'api' }],
  ['conciliacao-404', 'Conciliação de carteira: fundo fora do conjunto conciliável (404)', ConciliacaoCarteira, { ticker: 'MXRF11', dados: null, modo: 'ausente' }],
  ['conciliacao-erro', 'Conciliação de carteira: consulta falhou', ConciliacaoCarteira, { ticker: 'MXRF11', dados: null, modo: 'erro' }],
  ['dividendo-dados', 'Qualidade do dividendo: com dados (formato proposto)', QualidadeDividendo, { ticker: T, dados: DIVIDENDO_FICTICIO }],
  ['dividendo-vazio', 'Qualidade do dividendo: fontes lidas, sem números', QualidadeDividendo, { ticker: T, dados: { ...DIVIDENDO_FICTICIO, competencias: [] } }],
  ['dividendo-nao-publicado', 'Qualidade do dividendo: não publicado', QualidadeDividendo, { ticker: T, dados: { ...DIVIDENDO_FICTICIO, publicado: false } }],
  ['dividendo-sem-fonte', 'Qualidade do dividendo: sem acompanhamento (a situação de hoje)', QualidadeDividendo, { ticker: T, dados: null }],
  ...CASOS_2,
];

// O mesmo CSS do layout do site (app/layout.jsx), na mesma ordem; as fontes são lidas da pasta public/.
const folhas = ['site.css', 'ousado/ousado.css', 'ousado/relatorio.css', 'ousado/relatorio-risco.css', 'ousado/relatorio-lookthrough.css',
  'ousado/relatorio-devedor.css', 'ousado/relatorio-tabela-celular.css', 'ousado/relatorio-risco-celular.css', 'ousado/relatorio-tabelas-restantes.css',
  'ousado/relatorio-teclado.css', 'fundos-papel/papel.css', 'fundos-papel/pecas.css', 'fundos-papel/acabamento.css'];
const fontes = pathToFileURL(resolve(aqui, '..', 'public', 'fonts')).href;
const css = folhas.map(f => readFileSync(join(app, f), 'utf8')).join('\n').replaceAll("url('/fonts/", `url('${fontes}/`).replaceAll('url(/fonts/', `url(${fontes}/`);

// A marcação da seção é a do Caderno (app/fundos-papel/pecas.jsx), que é JSX e não roda no Node.
const caderno = ([id, titulo, Peca, props]) => `<section class="caderno" id="${id}" aria-labelledby="titulo-${id}">
<div class="caderno-cab"><h2 id="titulo-${id}">${titulo}</h2></div>${renderToStaticMarkup(h(Peca, props))}</section>`;
const FAIXA = 'margin:0;padding:8px 16px;background:var(--cor-texto);color:var(--cor-superficie);'
  + 'font-family:var(--fonte-mono);letter-spacing:.08em;text-align:center';
const pagina = direcao => `<!DOCTYPE html>
<html lang="pt-BR"${direcao ? ` data-direcao="${direcao}"` : ''}><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex">
<title>Peças dos FIIs de papel: conferência visual (dados fictícios)</title><style>${css}</style></head>
<body><header style="position:sticky;top:0;z-index:30"><p style="${FAIXA}">DADOS FICTÍCIOS DE TESTE</p></header>
<main class="shell conteudo" id="conteudo"><div class="papel">
<header class="boletim-cab"><p class="expediente"><span>Conferência visual</span><span>Dados fictícios de teste</span></p>
<h1>Peças reutilizáveis dos fundos de papel<small>Radar de crédito, conciliação de carteira e qualidade do dividendo, em todos os estados</small></h1></header>
${CASOS.map(caderno).join('\n')}</div></main></body></html>`;

// --so=prefixo1,prefixo2 limita a página aos casos cujo id começa por um dos prefixos (capturas menores).
const so = opcoes.find(o => o.startsWith('--so='))?.slice(5).split(',');
if (so) CASOS.splice(0, CASOS.length, ...CASOS.filter(([id]) => so.some(p => id.startsWith(p))));
const arquivos = [['atual', join(saida, 'pecas.html'), pagina(null)], ['z', join(saida, 'pecas-z.html'), pagina('z')]];
for (const [, caminho, html] of arquivos) writeFileSync(caminho, html);
console.log('HTML:', arquivos.map(a => a[1]).join(' e '), `(${CASOS.length} casos)`);

if (opcoes.includes('--navegador')) {
  const { default: puppeteer } = await import('puppeteer-core');
  const axe = readFileSync(createRequire(import.meta.url).resolve('axe-core/axe.min.js'), 'utf8');
  const firefox = process.env.NAVEGADOR === 'firefox';
  const navegador = await puppeteer.launch({ browser: firefox ? 'firefox' : 'chrome',
    executablePath: process.env.CHROME_PATH ?? '/usr/bin/chromium-browser', args: firefox ? [] : ['--no-sandbox', '--disable-gpu'] });
  const TAGS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'];
  let falhas = 0;
  try {
    for (const [direcao, caminho] of arquivos) for (const [tela, largura, altura] of [['1366', 1366, 900], ['390', 390, 844]]) {
      const p = await navegador.newPage();
      await p.setViewport({ width: largura, height: altura });
      await p.goto(pathToFileURL(resolve(caminho)).href, { waitUntil: 'load' });
      await p.evaluate(() => document.fonts.ready);
      // Fechado (como a página nasce) e aberto (todas as tabelas): as duas capturas e o axe com tudo aberto.
      await p.screenshot({ path: join(saida, `pecas-${direcao}-${tela}.png`), fullPage: true });
      await p.evaluate(() => document.querySelectorAll('details').forEach(d => { d.open = true; }));
      await p.screenshot({ path: join(saida, `pecas-${direcao}-${tela}-aberto.png`), fullPage: true });
      const medidas = await p.evaluate(() => ({
        rolagem: document.documentElement.scrollWidth - document.documentElement.clientWidth,
        textoPequeno: [...document.querySelectorAll('main *')].filter(e => e.children.length === 0 && e.textContent.trim()
          && !e.closest('svg') && parseFloat(getComputedStyle(e).fontSize) < 12).length,
        alvosPequenos: [...document.querySelectorAll('main a, main summary')].filter(e => { const r = e.getBoundingClientRect(); return r.height < 24 || r.width < 24; }).length,
        h1: document.querySelectorAll('h1').length }));
      await p.addScriptTag({ content: axe });
      const violacoes = await p.evaluate(async tags => (await window.axe.run(document, { runOnly: { type: 'tag', values: tags } })).violations
        .map(v => ({ id: v.id, impacto: v.impact, alvos: v.nodes.map(n => n.target.join(' ')) })), TAGS);
      const graves = violacoes.filter(v => v.impacto === 'serious' || v.impacto === 'critical');
      const ruim = graves.length || medidas.rolagem > 0 || medidas.textoPequeno || medidas.alvosPequenos;
      if (ruim) falhas++;
      console.log(`${direcao} ${tela}px: axe ${violacoes.length ? violacoes.map(v => `${v.id} [${v.impacto}] ×${v.alvos.length}`).join('; ') : 'sem violações'}`
        + ` · rolagem horizontal ${medidas.rolagem}px · texto < 12px: ${medidas.textoPequeno} · alvos < 24px: ${medidas.alvosPequenos} · h1: ${medidas.h1}`);
      for (const v of violacoes) console.log('  ' + v.id + ': ' + v.alvos.slice(0, 4).join(' | '));
      await p.close();
    }
  } finally { await navegador.close(); }
  if (falhas) { console.error(falhas + ' tela(s) com violação séria, rolagem horizontal, texto pequeno ou alvo pequeno.'); process.exit(1); }
}
