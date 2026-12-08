import { consultar } from '../../api.mjs';
import { saudeDaApi } from '../../saude.mjs';

// GET /api/saude: 200 só se a API responde /api/credito no formato esperado (ver saude.mjs). Sem cache, nem no
// CloudFront: a política da distribuição respeita o Cache-Control da origem.
export const dynamic = 'force-dynamic';

export async function GET() {
  const { status, corpo } = saudeDaApi(await consultar('/api/credito'));
  return Response.json(corpo, { status, headers: { 'Cache-Control': 'no-store' } });
}
