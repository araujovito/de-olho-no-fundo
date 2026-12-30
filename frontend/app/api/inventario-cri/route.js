import {respostaInventario} from '../../fundos-papel/inventario-cri.mjs';
export const dynamic='force-dynamic';
export function GET(request){return respostaInventario(request)}
