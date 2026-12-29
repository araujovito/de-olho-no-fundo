// Auditoria manual de uma lista pequena de fontes públicas. Não roda na CI, não altera links ou dados.
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { pathToFileURL } from 'node:url';
import { casos, fonteDaPosicao } from '../app/risco.mjs';
import { cenarios } from '../app/risco-cenarios.mjs';
import { eventosPiloto } from '../app/risco-agenda.mjs';

const curl = promisify(execFile);
const hosts = new Set(['fnet.bmfbovespa.com.br', 'dados.cvm.gov.br', 'www.rad.cvm.gov.br', 'rad.cvm.gov.br',
  'ecoagro.agr.br', 'app.opea.com.br', 'portal.inmet.gov.br', 'www.gov.br', 'thedocs.worldbank.org', 'fertz.com.br', 'www.fertz.com.br']);

export const fontes = [
  ...casos.flatMap(c => [...c.fatos.map(f => f.fonte), c.notaPosicao?.fonte]),
  fonteDaPosicao,
  ...cenarios.flatMap(c => c.fontes.map(([, u]) => u)),
  ...eventosPiloto.flatMap(e => e.fontes.map(f => f.url)),
  'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1385016#page=11',
  'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1379676',
  'https://www.rad.cvm.gov.br/ENET/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=155122',
  'https://dados.cvm.gov.br/dataset/cia_aberta-doc-dfp',
  'https://www.rad.cvm.gov.br/ENET/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=161221',
  'https://www.rad.cvm.gov.br/ENET/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=154614',
].filter(Boolean);

export function urlPermitida(texto) {
  try {
    const u = new URL(texto);
    return u.protocol === 'https:' && !u.username && !u.password && !u.port && hosts.has(u.hostname) ? u : null;
  } catch { return null; }
}

export function esperaPdf(u) {
  // #page é indicação ao navegador, não prova do tipo do recurso (um visualizador é HTML).
  return /\.pdf$/i.test(u.pathname)
    || (u.hostname === 'fnet.bmfbovespa.com.br' && /\/downloadDocumento$/i.test(u.pathname));
}

export function classificar(codigo, tipo, pdf) {
  if (codigo === 404 || codigo === 410) return 'não encontrado (requer revisão)';
  if (codigo >= 200 && codigo < 300) {
    return pdf && !/^(application\/pdf|application\/octet-stream)\b/i.test(tipo)
      ? 'respondeu sem confirmar PDF' : 'respondeu';
  }
  return 'não verificado';
}

async function requisicao(u, somenteCabecalho) {
  const opcoes = somenteCabecalho ? ['--head'] : ['--range', '0-1023', '--max-filesize', '1048576'];
  const args = [...opcoes, '--silent', '--show-error', '--proto', '=https', '--max-time', '8',
    '--output', '/dev/null', '--write-out', '%{http_code}\t%{content_type}\t%{redirect_url}', '--url', u.href];
  let saida;
  try { ({ stdout: saida } = await curl('curl', args, { timeout: 9500 })); }
  catch (e) { saida = e.stdout ?? ''; }
  const [codigo, tipo = '', redirecionamento] = saida.split('\t');
  return { codigo: Number(codigo) || 0, tipo, redirecionamento };
}

async function verificar(link) {
  let u = urlPermitida(link);
  if (!u) return { link, codigo: 0, estado: 'fora das fontes permitidas', tipo: '' };
  const pdf = esperaPdf(u);
  for (let salto = 0; salto < 4; salto++) {
    let r = await requisicao(u, true);
    if ([400, 401, 403, 404, 405, 501].includes(r.codigo) || (r.codigo >= 200 && r.codigo < 300 && !r.tipo)) {
      r = await requisicao(u, false);
    }
    if (r.codigo >= 300 && r.codigo < 400 && r.redirecionamento) {
      u = urlPermitida(r.redirecionamento);
      if (!u) return { link, codigo: r.codigo, estado: 'redirecionamento fora das fontes permitidas', tipo: r.tipo };
      continue;
    }
    return { link, codigo: r.codigo, estado: classificar(r.codigo, r.tipo, pdf), tipo: r.tipo };
  }
  return { link, codigo: 0, estado: 'redirecionamentos demais', tipo: '' };
}

export async function relatorio(links = fontes) {
  const grupos = new Map();
  for (const link of new Set(links)) {
    const u = urlPermitida(link);
    if (u) u.hash = '';
    const chave = u?.href ?? link;
    const grupo = grupos.get(chave) ?? [];
    grupo.push(link);
    grupos.set(chave, grupo);
  }
  const resultados = [];
  const fila = [...grupos.values()];
  // No máximo três requisições simultâneas e uma checagem por documento, mesmo citado em várias páginas.
  while (fila.length) resultados.push(...await Promise.all(fila.splice(0, 3).map(async linksDoDocumento => {
    const r = await verificar(linksDoDocumento[0]);
    return { ...r, links: linksDoDocumento };
  })));
  return { verificadoEm: new Date().toISOString(), resultados };
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  console.log(JSON.stringify(await relatorio(), null, 2));
}
