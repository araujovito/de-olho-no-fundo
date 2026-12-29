// Ficha de FII de papel: a carteira declarada por tipo de ativo, numa barra de 100%. O todo é a soma das posições do
// informe trimestral (não é o patrimônio líquido). Cada segmento leva uma letra, a mesma da tabela que a página mostra
// logo abaixo: a identidade nunca depende só da cor. "Tipo não informado" é hachura sobre o fundo de dado, como todo
// "não detalhado" do site. Cantos retos e régua de dez em dez por cento: é figura de boletim impresso.
import { h, Acerto, Figura, Hachura, Texto, dica, tamanhoMaximo, useIdGrafico } from '../figura.mjs';
import { afastarRotulos, arred, larguraTexto, numero, reaisEmMilhoes } from '../base.mjs';
import { dataCurta } from '../../componentes/formato.mjs';
import { rotuloTipo } from '../../papel-metricas.mjs';

const NAO_INFORMADO = rotuloTipo(null);
const pct = fracao => numero(fracao * 100, 1) + '%';

/** Letra de referência do grupo (A, B, C…); depois do Z, o número de ordem. */
export const letraDoGrupo = i => (i < 26 ? String.fromCharCode(65 + i) : String(i + 1));

// Preenchimentos em rodízio: três tintas cheias e as mesmas três com hachura. `tinta` é a cor do texto que cabe
// dentro (só nas cheias; contraste conferido em docs/design/graficos.md).
const CHEIAS = [
  { cor: 'var(--cor-dado-1)', tinta: 'var(--cor-superficie)' },
  { cor: 'var(--cor-dado-2)', tinta: 'var(--cor-texto)' },
  { cor: 'var(--cor-neutro)', tinta: 'var(--cor-texto)' },
];

/** Estilo de cada grupo, na ordem recebida: { letra, tipo: 'cheia' | 'hachura' | 'nao-informado', indice }. */
export function estilosDaComposicao(grupos) {
  let k = 0;
  return grupos.map((g, i) => {
    if (g.tipo === NAO_INFORMADO) return { letra: letraDoGrupo(i), tipo: 'nao-informado', indice: null };
    const indice = k++ % 6;
    return { letra: letraDoGrupo(i), tipo: indice < 3 ? 'cheia' : 'hachura', indice };
  });
}

/**
 * @param {object} props
 * @param {Array<{tipo: string, valor: number, posicoes: number, fracao: number|null}>} props.grupos composicaoPorTipo()
 * @param {string} props.dataReferencia data do informe trimestral (AAAA-MM-DD)
 */
export function ComposicaoDaCarteira({ grupos, dataReferencia, titulo, fonte, nota, mostrarTitulo = true }) {
  const id = useIdGrafico('composicao');
  const lista = (grupos ?? []).filter(g => Number.isFinite(g?.fracao) && g.valor > 0);
  if (lista.length === 0) return null;
  const estilos = estilosDaComposicao(lista);
  const total = lista.reduce((s, g) => s + g.valor, 0);
  const posicoes = g => g.posicoes + (g.posicoes === 1 ? ' posição' : ' posições');
  const descricao = `Soma das posições declaradas em ${dataCurta(dataReferencia)}: ${reaisEmMilhoes(total)}. Por tipo de ativo: `
    + lista.map((g, i) => `${estilos[i].letra}, ${g.tipo}, ${pct(g.fracao)} (${reaisEmMilhoes(g.valor)}, ${posicoes(g)})`).join('; ') + '.';

  const desenho = (largura, ids) => {
    const altBarra = largura < 500 ? 28 : 34;
    const yLetra = 9, yBarra = 26, base = yBarra + altBarra;
    const fill = e => e.tipo === 'nao-informado' ? `url(#${ids.padrao}-n)` : e.tipo === 'hachura' ? `url(#${ids.padrao}-${e.indice})`
      : CHEIAS[e.indice].cor;
    const conteudo = [h('defs', { key: 'd' },
      h(Hachura, { id: ids.padrao + '-n', angulo: 45 }),
      CHEIAS.map((c, k) => h(Hachura, { key: k, id: `${ids.padrao}-${k + 3}`, angulo: k % 2 ? 135 : 45, fundo: c.cor,
        traco: 'var(--cor-superficie)', passo: 5, espessura: 1.5 })))];
    let acumulado = 0;
    const segmentos = lista.map(g => {
      const x0 = acumulado * largura;
      acumulado += g.fracao;
      return { x0, x1: Math.min(largura, acumulado * largura) };
    });
    const centros = segmentos.map(s => (s.x0 + s.x1) / 2);
    const T12 = tamanhoMaximo(12, largura);
    const xLetras = afastarRotulos(centros, Math.ceil(T12 * 1.1), 6, largura - 6);
    const acertos = [];
    lista.forEach((g, i) => {
      const { x0, x1 } = segmentos[i], e = estilos[i], w = x1 - x0, grupo = 'c' + i;
      // vão de 1,5 px entre vizinhos na cor da superfície; segmento mínimo de 1 px para nenhum tipo sumir
      conteudo.push(h('rect', { key: 'b' + i, x: arred(x0), y: yBarra, width: arred(Math.max(1, w - (i < lista.length - 1 ? 1.5 : 0))),
        height: altBarra, fill: fill(e), 'data-marca': 'tipo', 'data-dica-grupo': grupo }));
      conteudo.push(h('path', { key: 'l' + i, d: `M${arred(centros[i])} ${yBarra - 2}V${yBarra - 6}L${arred(xLetras[i])} ${yLetra + 7}`,
        fill: 'none', stroke: 'var(--cor-texto-2)', strokeWidth: 1 }));
      conteudo.push(h(Texto, { key: 't' + i, x: arred(xLetras[i]), y: yLetra, tam: 12, ancora: 'middle', peso: 600 }, e.letra));
      const dentro = `${g.tipo} ${pct(g.fracao)}`;
      if (e.tipo === 'cheia' && larguraTexto(dentro, T12 + 2) + 16 <= w)
        conteudo.push(h(Texto, { key: 'd' + i, x: arred(x0 + 8), y: yBarra + altBarra / 2 + 1, tam: 12, fill: CHEIAS[e.indice].tinta }, dentro));
      acertos.push(h(Acerto, { key: 'a' + i, x: x0, y: 0, largura: w, altura: base + 6, minLargura: 0, dados: dica(grupo, `${e.letra} · ${g.tipo}`, [
        [pct(g.fracao), 'da soma das posições'], [reaisEmMilhoes(g.valor), posicoes(g)]]) }));
    });
    // régua: marca a cada 10%, número em 0, 50 e 100
    for (let k = 0; k <= 10; k++) {
      const x = arred(Math.min(largura - 0.5, Math.max(0.5, (k / 10) * largura)));
      conteudo.push(h('line', { key: 'r' + k, x1: x, x2: x, y1: base + 3, y2: base + (k % 5 === 0 ? 10 : 7), stroke: 'var(--cor-texto-2)', strokeWidth: 1 }));
      if (k % 5 === 0) conteudo.push(h(Texto, { key: 'n' + k, x: k === 0 ? 0 : k === 10 ? largura : x, y: base + 20, tam: 12, classe: 'gf-t2',
        ancora: k === 0 ? 'start' : k === 10 ? 'end' : 'middle' }, k * 10 + '%'));
    }
    conteudo.push(...acertos);
    return { altura: base + 28, conteudo };
  };

  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, estreito: true, fonte, nota: nota ?? null,
    cabecalho: `Informe trimestral de ${dataCurta(dataReferencia)} · 100% = soma das posições declaradas, ${reaisEmMilhoes(total)}` });
}
