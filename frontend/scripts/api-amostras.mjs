// API de mentira para testes de acessibilidade sem banco: serve as respostas reais da API guardadas em
// scripts/amostras/ (as mesmas dos gráficos e das imagens de compartilhamento) nas rotas que a página consulta.
// O que não tem amostra responde 404, e a página mostra o aviso neutro de cada bloco: os dois estados entram no teste.
// Só desenvolvimento e CI; não entra no build.
//
// Uso (da pasta frontend/): node scripts/api-amostras.mjs [porta=8797]
import { createServer } from 'node:http';
import { existsSync, readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { amostra as informes } from '../app/dados.mjs';

const aqui = dirname(fileURLToPath(import.meta.url));
const porta = Number(process.argv[2] ?? 8797);
const arquivo = nome => join(aqui, 'amostras', nome + '.json');
const TRIMESTRES = ['2025-12', '2026-03', '2026-06', '2026-09'];

function responder(caminho) {
  const p = caminho.replace(/^\/api\/fundos\/rura11\//, '');
  if (p === 'informes-mensais') return informes.map(i => ({ ...i, coletadoEm: '2026-12-05T12:00:00Z' }));
  if (p === 'relatorios-gerenciais') return TRIMESTRES.map(c => ({ competencia: c, situacao: 'ACEITO', temCda: true }));
  if (caminho === '/api/comparador/rastreabilidade') return 'comparador';
  // companhias: respostas da API sobre o recorte de teste da CVM (CompanhiasApiIT confere que são iguais)
  if (caminho === '/api/companhias') return 'companhias';
  let m;
  if ((m = /^\/api\/companhias\/([0-9A-Z]{14})$/.exec(caminho))) return 'companhia-' + m[1];
  if ((m = /^exposicao\/(\d{4}-\d{2})$/.exec(p))) return 'exposicao-' + m[1];
  if ((m = /^divergencias\/(\d{4}-\d{2})$/.exec(p))) return 'divergencias-' + m[1];
  if ((m = /^lookthrough\/(\d{4}-\d{2})\/devedores$/.exec(p))) return 'lookthrough-devedores-' + m[1];
  if ((m = /^devedores\/([a-z0-9-]+)\/linha-do-tempo$/.exec(p))) return 'linha-do-tempo-' + m[1];
  if (p === 'serie-longa') return 'serie-longa';
  return null;
}

createServer((req, res) => {
  const r = responder(new URL(req.url, 'http://x').pathname);
  const corpo = typeof r === 'string' ? (existsSync(arquivo(r)) ? readFileSync(arquivo(r), 'utf8') : null)
    : r ? JSON.stringify(r) : null;
  res.writeHead(corpo ? 200 : 404, { 'content-type': 'application/json' });
  res.end(corpo ?? '{}');
}).listen(porta, '127.0.0.1', () => console.log('API de amostras em http://127.0.0.1:' + porta));
