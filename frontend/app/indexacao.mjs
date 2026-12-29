// Indexação é opção explícita de publicação, não controle de acesso.
import { FUNDOS_PAPEL, paginaFundoPapel } from './fundos-papel.mjs';

const ROTAS_EDITORIAIS = Object.freeze([
  '/', '/fundos-papel', '/fundos-papel/comparar', '/atualizacao-fontes', '/sobre', '/en/about',
]);

/** Exige a origem HTTPS pública configurada, sem inferir domínio pelo Host da requisição. */
export function origemIndexavel(env = process.env) {
  if (env.FUNDO_INDEXACAO_PUBLICA !== 'true') return null;
  try {
    const u = new URL(env.FUNDO_SITE_URL ?? '');
    const h = u.hostname;
    // Não indexar IPs, localhost, nomes internos ou URLs com credenciais/fragmentos.
    if (u.protocol !== 'https:' || u.username || u.password || u.pathname !== '/' ||
        u.search || u.hash || u.port || !h.includes('.') || /^[\d.]+$/.test(h) ||
        /(^|\.)(localhost|local|internal|test|invalid|example)$/.test(h)) return null;
    return u.origin;
  } catch { return null; }
}

export function regrasRobots(env = process.env) {
  const origem = origemIndexavel(env);
  if (!origem) return { rules: { userAgent: '*', disallow: '/' } };
  return {
    rules: { userAgent: '*', allow: '/', disallow: ['/api/', '/minha-lista', '/devedor/', '/devedores', '/companhias/', '/credito/'] },
    sitemap: origem + '/sitemap.xml',
  };
}

export function mapaPublico(env = process.env) {
  const origem = origemIndexavel(env);
  if (!origem) return [];
  // Só páginas canônicas/editoriais e fundos conferidos: não URLs de pesquisa,
  // aliases históricos, códigos de títulos, dossiês ou timestamps fabricados.
  return [...ROTAS_EDITORIAIS, ...FUNDOS_PAPEL.map(f => paginaFundoPapel(f.ticker))]
    .map(caminho => ({ url: origem + caminho }));
}
