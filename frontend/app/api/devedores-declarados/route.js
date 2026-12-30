import {respostaBuscaDevedores} from '../../fundos-papel/devedores-cvm.mjs';
export const dynamic='force-dynamic';
export function GET(request){return respostaBuscaDevedores(request)}
