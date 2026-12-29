// Peças comuns dos gráficos do comparador de FIIs de papel: texto em monoespaçada para o código do fundo, texto de
// estado sem número (palavra, nunca barra) e a marca de "outra competência" (hachura + a data escrita no rótulo).
// Nenhum fundo é citado aqui: os gráficos desenham os itens que recebem.
import { h, Hachura, Texto, tamanhoMaximo } from '../figura.mjs';
import { larguraTexto } from '../base.mjs';

/** Largura aproximada de um texto em monoespaçada (0,6 em por caractere). */
export const larguraMono = (texto, tamanho = 13) => String(texto).length * 0.6 * tamanho;

/** Código do fundo, em monoespaçada (a classe gf-mono troca a família no comparar.css). */
export function Codigo({ x, y, children, ancora }) {
  return h(Texto, { x, y, tam: 13, classe: 'gf-mono', ancora }, children);
}

/** Estado sem número ("não divulgado", "sem informe mensal"): palavra em itálico, no lugar da barra. */
export function SemNumero({ x, y, children }) {
  return h(Texto, { x, y, tam: 13, classe: 'gf-t2 gf-nd' }, children);
}

/** O que o rótulo diz de um fundo fora da data de referência: a data e a palavra, nunca só a textura. */
export const textoOutraData = item => (item.outra && item.data ? item.data + ', outra competência' : null);

/** Hachura de "outra competência": o tom da série com traço claro. O id é `${padrao}-o`. */
export function HachuraOutraData({ padrao }) {
  return h(Hachura, { id: padrao + '-o', angulo: 45, fundo: 'var(--cor-dado-1)', traco: 'var(--cor-superficie)', passo: 5, espessura: 1.5 });
}
export const preenchimento = (item, padrao) => (item.outra ? `url(#${padrao}-o)` : 'var(--cor-dado-1)');

/** Frase de estado para a descrição e a tabela: "sem informe trimestral", "não se aplica (motivo)". */
export const estadoPorExtenso = item => item.texto + (item.motivo ? ' (' + item.motivo + ')' : '');

export { larguraTexto, tamanhoMaximo };
