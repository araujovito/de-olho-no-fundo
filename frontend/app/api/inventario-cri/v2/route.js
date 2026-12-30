import {respostaInventarioV2} from '../../../fundos-papel/inventario-cri-v2.mjs';
export const dynamic='force-dynamic';
export function GET(request){return respostaInventarioV2(request)}
