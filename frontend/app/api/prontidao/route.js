import { consultar } from '../../api.mjs';
import { prontidaoDaApi } from '../../prontidao.mjs';

export const dynamic = 'force-dynamic';

// Preserve /api/saude legado; esta sonda inclui a leitura operacional dos novos serviços.
export async function GET() {
  const { status, corpo } = prontidaoDaApi(await consultar('/api/v1/operacao/prontidao'));
  return Response.json(corpo, { status, headers: { 'Cache-Control': 'no-store' } });
}
