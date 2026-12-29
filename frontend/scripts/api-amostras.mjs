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
import { amostraFiisPapel } from './amostras-fiis-papel.mjs';
import { amostraPecasPapel } from './amostras-fiis-papel-pecas.mjs';
import { amostraPapelComparar } from './amostras-papel-comparar.mjs';
import { amostraPecas2 } from './amostras-papel-pecas2.mjs';
import { amostraHistoricoPapel } from './amostras-papel-historico.mjs';
import { amostraEvidenciasLocais } from './amostras-evidencias-locais.mjs';
import { ROTA_QUALIDADE_FONTES } from '../app/qualidade-fontes.mjs';

const aqui = dirname(fileURLToPath(import.meta.url));
const arquivo = nome => join(aqui, 'amostras', nome + '.json');

/** Nome da amostra (ou o objeto pronto) que responde a cada caminho da API; null é 404. Exportada para o teste. */
export function responder(caminho, consulta = '') {
  if (caminho === ROTA_QUALIDADE_FONTES) return amostraEvidenciasLocais();
  // carteira trimestral por data dos FIIs de papel: a resposta depende da consulta (?dataReferencia=...)
  const historico = amostraHistoricoPapel(caminho + consulta);
  if (historico !== undefined) return historico;
  // radar de crédito e conciliação dos FIIs de papel: null é o 404 do contrato; undefined é "não é rota destas"
  const peca2 = amostraPecas2(caminho); if (peca2 !== undefined) return peca2;
  const peca = amostraPecasPapel(caminho);
  if (peca !== undefined) return peca;
  if (caminho === '/api/fundos/papel' || caminho.startsWith('/api/fundos/papel/')) return amostraFiisPapel(caminho);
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
  return null;
}

/** Corpo da resposta (texto JSON) ou null para 404. */
export function corpo(caminho, consulta = '') {
  const r = responder(caminho, consulta);
  if (typeof r !== 'string') return r ? JSON.stringify(r) : null;
  return existsSync(arquivo(r)) ? readFileSync(arquivo(r), 'utf8') : null;
}

// Só sobe o servidor quando rodado como script; o teste importa as funções acima.
if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) {
  const porta = Number(process.argv[2] ?? 8797);
  createServer((req, res) => {
    // comparações alinhadas dos FIIs de papel: dependem da busca (?tickers=, ?dataReferencia=) e respondem 400
    // A lista de datas (/carteira/competencias) tem DUAS amostras ainda não unificadas, com datas diferentes: a do
    // comparador (três datas iguais para todos, coerentes com comparacao-carteira) e a da ficha (histórico de cada
    // fundo). O pedido da ficha traz `pagina=`; o do comparador, não: é por aí que o servidor de teste separa os dois.
    const url = new URL(req.url, 'http://x'), daFicha = url.pathname.endsWith('/carteira/competencias') && url.searchParams.has('pagina');
    const comparar = daFicha ? null : amostraPapelComparar(url.pathname, url.searchParams);
    if (comparar) return res.writeHead(comparar.status, { 'content-type': 'application/json' }).end(JSON.stringify(comparar.corpo));
    const texto = corpo(url.pathname, url.search);
    res.writeHead(texto ? 200 : 404, { 'content-type': 'application/json' });
    res.end(texto ?? '{}');
  }).listen(porta, '127.0.0.1', () => console.log('API de amostras em http://127.0.0.1:' + porta));
}
