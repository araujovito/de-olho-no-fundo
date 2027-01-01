import { configuracao, validar, gravar } from './piloto.mjs';

export const runtime = 'nodejs';
export const dynamic = 'force-dynamic';
const resposta = status => new Response(null,{status,headers:{'Cache-Control':'no-store'}});

export async function POST(req) {
  const config = configuracao();
  if (!config) return resposta(503);
  // Proteção de entrada também quando não há CloudFront/proxy (teste local).
  const url = new URL(req.url);
  if (url.pathname !== '/participar' || url.search) return resposta(400);
  if (req.headers.get('origin') !== config.origem) return resposta(403);
  if (req.headers.get('content-type')?.split(';')[0].trim() !== 'application/json') return resposta(415);
  const anunciado = req.headers.get('content-length');
  if (anunciado !== null && (!/^\d+$/.test(anunciado) || Number(anunciado)>1024)) return resposta(413);
  if (!req.body) return resposta(400);
  const leitor = req.body.getReader();
  let total=0;
  const partes=[];
  try {
    for (;;) {
      const {done,value}=await leitor.read();
      if (done) break;
      total += value.byteLength;
      if (total>1024) { await leitor.cancel(); return resposta(413); }
      partes.push(Buffer.from(value));
    }
    const dados=validar(JSON.parse(Buffer.concat(partes).toString('utf8')));
    if (!dados) return resposta(400);
    await gravar(config,dados);
    return resposta(204); // mesma resposta para duplicatas ou exclusões inexistentes
  } catch (erro) {
    if (erro instanceof SyntaxError) return resposta(400);
    return resposta(503); // sem registrar corpo, e-mail, segredo ou SQL com parâmetros
  } finally { leitor.releaseLock(); }
}
