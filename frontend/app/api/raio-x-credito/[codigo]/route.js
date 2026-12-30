import {respostaRaioX} from '../../../fundos-papel/raio-x.mjs';
export const dynamic='force-dynamic';
export async function GET(request,{params}){return respostaRaioX(request,(await params).codigo)}
