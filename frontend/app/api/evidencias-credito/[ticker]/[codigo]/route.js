import { respostaEvidencias } from '../../../../fundos-papel/rastreio.mjs';
export const dynamic = 'force-dynamic';
export async function GET(request,{params}) {
  const {ticker,codigo}=await params;
  return respostaEvidencias(request,ticker,codigo);
}
