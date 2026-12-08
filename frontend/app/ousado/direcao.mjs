// Direções visuais da segunda rodada (docs/design/direcoes-2026-12.md, "Rodada 2"), em avaliação pelo dono. Mudam a
// estrutura da home, de /devedores e da ficha de crédito, não só os tokens; por isso o servidor precisa saber qual
// está ativa. Ordem: ?direcao= na URL (só na requisição), o cookie "direcao" (gravado pelo script do <head> quando a
// URL traz ?direcao=, para os links do site seguirem na mesma direção) e a variável FUNDO_DIRECAO (fixa no servidor,
// também sem JavaScript). "?direcao=atual" desliga: o site de sempre.
import { cookies } from 'next/headers.js';

export const DIRECOES = Object.freeze({ x: 'Manchete', y: 'Dossiê', z: 'Relatório' });

/** 'x' | 'y' | 'z' | null a partir dos valores crus; exportada para o teste. */
export function escolherDirecao(daUrl, doCookie, doAmbiente) {
  const valida = v => (typeof v === 'string' && Object.hasOwn(DIRECOES, v) ? v : null);
  if (daUrl === 'atual') return null;
  return valida(daUrl) ?? (daUrl ? null : valida(doCookie) ?? valida(doAmbiente));
}

/** A direção desta requisição. searchParams: o objeto já resolvido da página. */
export async function direcaoDaPagina(searchParams) {
  const daUrl = typeof searchParams?.direcao === 'string' ? searchParams.direcao : null;
  let doCookie = null;
  try { doCookie = (await cookies()).get('direcao')?.value ?? null; } catch { doCookie = null; }
  return escolherDirecao(daUrl, doCookie, process.env.FUNDO_DIRECAO);
}
