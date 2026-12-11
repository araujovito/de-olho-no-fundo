// Geometria do diagrama da cadeia societária (/itausa/cadeia): uma árvore vertical, que cabe em 343 px de largura sem
// encolher o texto abaixo de 12 px. A Itaúsa no topo; um tronco à esquerda; cada sociedade de nível 1 num galho, com o
// percentual declarado e uma barra na mesma escala (0 a 100%); as sociedades alcançadas também por um caminho
// indireto aparecem logo abaixo da intermediária, com linha tracejada, o percentual do elo e a efetiva (cálculo).
// Só posições: o desenho (JSX) fica na página. Pura, para o teste.
import { linhasDoDiagrama, numero } from './holding-dados.mjs';

export const LARGURA = 360;
const TOPO = 44, DIRETA = 34, INDIRETA = 44, X_TRONCO = 14, X_NOME = 34, X_INDIRETA = 62, BARRA = 180;

const pct = n => (Number.isFinite(n?.valor) ? numero(n.valor, 3) + '%' : 'não localizado');
const pct2 = n => (Number.isFinite(n?.valor) ? numero(n.valor, 2) + '%' : 'não localizado');

/** Linhas com y, textos e barra; altura total do desenho; descrição em texto para o leitor de tela. */
export function geometriaDoDiagrama(cadeia) {
  const linhas = linhasDoDiagrama(cadeia);
  let y = TOPO;
  const itens = linhas.map(l => {
    const alto = l.tipo === 'direta' ? DIRETA : INDIRETA + (l.entregasDistintas ? 16 : 0);
    const item = l.tipo === 'direta'
      ? { ...l, y: y + 18, xNome: X_NOME, texto: l.nome, direita: pct(l.percentual),
        barra: Number.isFinite(l.percentual?.valor) ? Math.max(1, Math.min(100, l.percentual.valor)) / 100 * BARRA : null }
      : { ...l, y: y + 16, xNome: X_INDIRETA, texto: `${l.nome}, via ${l.via}`,
        detalhe: `${pct(l.percentual)} no elo · ${pct2(l.efetiva)} indireta`,
        ressalva: l.entregasDistintas ? 'Entregas distintas' : null };
    y += alto;
    return item;
  });
  const diretas = itens.filter(i => i.tipo === 'direta');
  return {
    largura: LARGURA, altura: y + 8, xTronco: X_TRONCO, xBarra: X_NOME, larguraBarra: BARRA,
    troncoAte: diretas.length ? diretas.at(-1).y - 5 : TOPO, itens,
    descricao: itens.map(i => (i.tipo === 'direta' ? `${i.nome}: ${i.direita} declarado pela Itaúsa`
      : `${i.nome} também por meio de ${i.via}: ${i.detalhe} (cálculo)${i.ressalva ? `. ${i.ressalva}; data-base comum não confirmada` : ''}`)).join('; ') + '.',
  };
}
