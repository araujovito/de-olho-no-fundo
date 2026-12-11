// API de mentira para testes de acessibilidade sem banco: serve as respostas reais da API guardadas em
// scripts/amostras/ (as mesmas dos gráficos e das imagens de compartilhamento) nas rotas que a página consulta.
// O que não tem amostra responde 404, e a página mostra o aviso neutro de cada bloco: os dois estados entram no teste.
// Só desenvolvimento e CI; não entra no build.
//
// De onde vêm as amostras: as respostas completas que os testes de integração com os documentos oficiais gravam em
// backend/target/ (DevedoresDocumentosOficiaisIT, LookThroughIT, LookThroughPorDevedorIT e CreditoDocumentosOficiaisIT, com COMPARADOR_FIXTURES e
// FUNDOSNET_LOOKTHROUGH), sem recorte: o validador de cada página recebe o formato que a API serve de verdade
// (amostras.test.mjs confere). Rotas que só existem para uma competência (o look-through detalhado, set/2026) dão
// 404 nas outras, como a API daria se não houvesse cálculo gravado.
//
// Uso (da pasta frontend/): node scripts/api-amostras.mjs [porta=8797]
import { createServer } from 'node:http';
import { existsSync, readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { amostra as informes } from '../app/dados.mjs';
import { amostraFatores } from './amostras-fatores.mjs';

const aqui = dirname(fileURLToPath(import.meta.url));
const arquivo = nome => join(aqui, 'amostras', nome + '.json');

/** Nome da amostra (ou o objeto pronto) que responde a cada caminho da API; null é 404. Exportada para o teste.
 * Algumas amostras guardam várias respostas num arquivo só; nesse caso o nome vem como 'arquivo#chave'. A consulta
 * (busca, o '?...' da URL) só pesa nas rotas da Itaúsa, cujas amostras valem para uma combinação de parâmetros. */
export function responder(caminho, busca = '') {
  if (caminho === '/api/fatores' || caminho.startsWith('/api/fatores/')) return amostraFatores(caminho);
  const p = caminho.replace(/^\/api\/fundos\/rura11\//, '');
  if (p === 'informes-mensais') return informes.map(i => ({ ...i, coletadoEm: '2026-12-05T12:00:00Z' }));
  if (p === 'relatorios-gerenciais') return 'relatorios-gerenciais';
  if (p === 'carteiras/atual') return 'carteira-atual';
  if (caminho === '/api/comparador/rastreabilidade') return 'comparador';
  if (p === 'lookthrough') return 'lookthrough';
  // companhias: respostas da API sobre o recorte de teste da CVM (CompanhiasApiIT confere que são iguais)
  if (caminho === '/api/companhias') return 'companhias';
  let m;
  if ((m = /^\/api\/companhias\/([0-9A-Z]{14})$/.exec(caminho))) return 'companhia-' + m[1];
  // crédito por código: respostas da API sobre a DF de jun/2026 e as conciliações (CreditoDocumentosOficiaisIT)
  if (caminho === '/api/credito') return 'credito';
  if ((m = /^\/api\/credito\/([0-9A-Z]{8,14})$/.exec(caminho))) return 'credito-' + m[1];
  // dossiê de devedores: respostas da API sobre o levantamento completo de 07/12/2026 com os recortes de teste dos
  // fatores externos (DossieDevedoresIT.levantamentoCompleto, com DEVEDORES_DADOS)
  if (caminho === '/api/devedores') return 'dossie-devedores';
  if ((m = /^\/api\/devedores\/([a-z0-9]{1,200})$/.exec(caminho))) return 'dossie-' + m[1];
  if ((m = /^exposicao\/(\d{4}-\d{2})$/.exec(p))) return 'exposicao-' + m[1];
  if ((m = /^divergencias\/(\d{4}-\d{2})$/.exec(p))) return 'divergencias-' + m[1];
  if ((m = /^lookthrough\/(\d{4}-\d{2})$/.exec(p))) return 'lookthrough-' + m[1];
  if ((m = /^lookthrough\/(\d{4}-\d{2})\/(devedores|emissores|nao-detalhado|ligacoes-de-recuperacao)$/.exec(p)))
    return 'lookthrough-' + m[2] + '-' + m[1];
  if ((m = /^devedores\/([a-z0-9-]+)\/linha-do-tempo$/.exec(p))) return 'linha-do-tempo-' + m[1];
  if (p === 'serie-longa') return 'serie-longa';
  return itausa(caminho, new URLSearchParams(busca));
}

// Itaúsa e investidas (docs/ROTEIRO-itausa.md, seção 3): respostas da API sobre os documentos oficiais completos.
// Cada fase gravou as amostras pelo próprio teste de integração (FreSocietarioApiIT, DemonstracoesDocumentosOficiaisIT,
// HoldingsApiIT, GovernancaApiIT). Fora da combinação gravada, 404, como a API daria sem dado; nunca outra resposta.
const SOMA_PADRAO = '2026-10-30';
const PERIODO_CONCILIACOES = '2026-09-30';
function itausa(caminho, q) {
  let m;
  // I1: participacoes, cadeia (profundidade padrão, 3) e controle, num arquivo por companhia
  if ((m = /^\/api\/companhias\/(\d{14})\/(participacoes|cadeia|controle)$/.exec(caminho))) {
    if (m[2] === 'cadeia' && (q.get('profundidade') ?? '3') !== '3') return null;
    return 'itausa-i1-fre-' + m[1] + '#' + m[2];
  }
  // I2: uma demonstração por amostra; só responde se os parâmetros forem os da própria amostra
  if ((m = /^\/api\/companhias\/(\d{14})\/demonstracoes$/.exec(caminho))) {
    const nome = 'itausa-i2-demonstracoes-' + m[1];
    if (!existsSync(arquivo(nome))) return null;
    const a = JSON.parse(readFileSync(arquivo(nome), 'utf8'));
    const ok = (q.get('demonstracao') ?? '').toUpperCase() === a.demonstracao
      && (q.get('escopo') ?? '').toLowerCase() === a.escopo
      && (q.get('periodo') ?? a.periodosDisponiveis.at(-1)) === a.periodo
      && (q.get('corte') ?? null) === a.corte;
    return ok ? nome : null;
  }
  // I3/I4: o arquivo é indexado pelo caminho com a consulta; sem parâmetro, a data padrão da API (a mais recente)
  if ((m = /^\/api\/holdings\/(\d{14})\/conciliacoes$/.exec(caminho)))
    return 'itausa-i3-motor-' + m[1] + '#' + caminho + '?periodo=' + (q.get('periodo') ?? PERIODO_CONCILIACOES);
  if ((m = /^\/api\/holdings\/(\d{14})\/soma-das-partes$/.exec(caminho))) {
    const data = q.get('data') ?? SOMA_PADRAO;
    // datas diferentes dão 422 na API; a amostra não reproduz o erro, só não responde
    if ((q.get('dataValorDeMercado') ?? data) !== data) return null;
    return 'itausa-i3-motor-' + m[1] + '#' + caminho + '?data=' + data;
  }
  // I5: governança com a janela padrão do VLMO (3 meses)
  if ((m = /^\/api\/companhias\/(\d{14})\/governanca$/.exec(caminho)))
    return (q.get('meses') ?? '3') === '3' ? 'itausa-i5-governanca-' + m[1] : null;
  return null;
}

/** Corpo da resposta (texto JSON) ou null para 404. */
export function corpo(caminho, busca = '') {
  const r = responder(caminho, busca);
  if (typeof r !== 'string') return r ? JSON.stringify(r) : null;
  const [nome, chave] = r.split('#');
  if (!existsSync(arquivo(nome))) return null;
  const texto = readFileSync(arquivo(nome), 'utf8');
  if (chave === undefined) return texto;
  const parte = JSON.parse(texto)[chave];
  return parte === undefined ? null : JSON.stringify(parte);
}

// Só sobe o servidor quando rodado como script; o teste importa as funções acima.
if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) {
  const porta = Number(process.argv[2] ?? 8797);
  createServer((req, res) => {
    const url = new URL(req.url, 'http://x');
    const texto = corpo(url.pathname, url.search);
    res.writeHead(texto ? 200 : 404, { 'content-type': 'application/json' });
    res.end(texto ?? '{}');
  }).listen(porta, '127.0.0.1', () => console.log('API de amostras em http://127.0.0.1:' + porta));
}
