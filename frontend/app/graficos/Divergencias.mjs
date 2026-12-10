// 5. Onde as fontes divergem: dumbbell relatório × CDA por devedor, os dois valores com a fonte de cada um e a
// diferença escrita sem sinal de "certo/errado". Formas diferentes (círculo e quadrado) para não depender de cor.
import { h, Acerto, Figura, Tabela, Texto, dica, useIdGrafico } from './figura.mjs';
import { casasDoPasso, competencia, encurtar, linear, milhoes, numero, ticks } from './base.mjs';

/** Diferença absoluta em R$ mi e em pontos do PL (quando o PL é dado); nenhuma das fontes é a referência. */
export function diferenca(relatorio, cda, plMilhoes) {
  if (!Number.isFinite(relatorio) || !Number.isFinite(cda)) return null;
  const abs = Math.abs(relatorio - cda);
  return { milhoes: abs, pontosDoPl: Number.isFinite(plMilhoes) && plMilhoes > 0 ? (abs / plMilhoes) * 100 : null };
}

/**
 * @param {object} props
 * @param {Array<{chave: string, nome: string, tipo?: string,
 *   relatorio: {valorMilhoes: number, fonte: string}, cda: {valorMilhoes: number, fonte: string}}>} props.itens
 *   fonte = descrição do documento de cada lado; onde (opcional) = o trecho curto escrito no gráfico ("p. 11",
 *   "LISTA_ATIV/COTAS[9]"); o par de linhas de um mesmo devedor se distingue por ele
 * @param {string} props.competencia
 * @param {number} [props.plMilhoes] PL para escrever a diferença em pontos do PL
 * @param {number} [props.limite=5]
 */
export function Divergencias({ itens, competencia: comp, plMilhoes, limite = 5, titulo, fonte, nota, mostrarTitulo = true, papeis }) {
  const id = useIdGrafico('divergencias');
  const lista = (itens ?? []).filter(d => d && Number.isFinite(d.relatorio?.valorMilhoes) && Number.isFinite(d.cda?.valorMilhoes))
    .map(d => ({ ...d, dif: diferenca(d.relatorio.valorMilhoes, d.cda.valorMilhoes, plMilhoes) }))
    .sort((a, b) => b.dif.milhoes - a.dif.milhoes || String(a.nome).localeCompare(String(b.nome), 'pt-BR'))
    .slice(0, limite);
  if (lista.length === 0) return null;
  const textoDif = d => `diferença de ${milhoes(d.dif.milhoes)}`
    + (d.dif.pontosDoPl !== null ? ` (${numero(d.dif.pontosDoPl, 2)} p.p. do PL)` : '');
  const descricao = `${lista.length} maiores diferenças de valor entre o Relatório Gerencial e a CDA em ${competencia(comp)}: `
    + lista.map(d => `${d.nome}: relatório ${milhoes(d.relatorio.valorMilhoes)}, CDA ${milhoes(d.cda.valorMilhoes)}, ${textoDif(d)}`)
      .join('; ') + '. Os dois valores são mostrados; nenhum é tratado como o certo.';

  const desenho = (largura) => {
    const compacto = largura < 500;
    const colNome = compacto ? 0 : 196;
    const linha = compacto ? 80 : 66;
    const topo = 34;
    const maior = Math.max(...lista.flatMap(d => [d.relatorio.valorMilhoes, d.cda.valorMilhoes]));
    const t = ticks(0, maior, compacto ? 3 : 4);
    const s = linear([0, t.at(-1)], [colNome + 4, largura - (compacto ? 64 : 80)]);
    const conteudo = [];
    // legenda das formas, no topo
    conteudo.push(h('circle', { key: 'lc', cx: 6, cy: 10, r: 5, fill: 'var(--cor-dado-2)' }));
    conteudo.push(h(Texto, { key: 'lct', x: 16, y: 10, tam: 12 }, 'Relatório Gerencial (gestora)'));
    const xq = compacto ? 186 : 210;
    conteudo.push(h('rect', { key: 'lq', x: xq, y: 5, width: 10, height: 10, fill: 'var(--cor-superficie)', stroke: 'var(--cor-dado-1)', strokeWidth: 2 }));
    conteudo.push(h(Texto, { key: 'lqt', x: xq + 16, y: 10, tam: 12 }, 'CDA (XML)'));
    const base = topo + lista.length * linha;
    t.forEach((v, k) => {
      conteudo.push(h('line', { key: 'g' + k, x1: s(v), x2: s(v), y1: topo, y2: base, stroke: 'var(--cor-filete)', strokeWidth: 1 }));
      conteudo.push(h(Texto, { key: 'gt' + k, x: s(v), y: base + 10, tam: 12, classe: 'gf-t2', ancora: k === 0 ? 'start' : 'middle' },
        numero(v, casasDoPasso(t[1] - t[0]))));
    });
    conteudo.push(h(Texto, { key: 'un', x: largura, y: base + 28, tam: 12, classe: 'gf-t2', ancora: 'end' }, 'eixo em R$ milhões, a partir de zero'));
    const acertos = [];
    lista.forEach((d, i) => {
      const yl = topo + i * linha;
      const grupo = 'v' + i;
      const y = compacto ? yl + 30 : yl + 18;
      const xr = s(d.relatorio.valorMilhoes), xc = s(d.cda.valorMilhoes);
      const esquerda = Math.min(xr, xc), direita = Math.max(xr, xc);
      if (compacto) conteudo.push(h(Texto, { key: 'n' + i, x: 0, y: yl + 10, tam: 13 }, encurtar(d.nome, largura, 13)));
      else conteudo.push(h(Texto, { key: 'n' + i, x: colNome - 12, y, tam: 13, ancora: 'end' }, encurtar(d.nome, colNome - 16, 13)));
      conteudo.push(h('line', { key: 'h' + i, x1: esquerda, x2: direita, y1: y, y2: y, stroke: 'var(--cor-texto-2)', strokeWidth: 2,
        'data-marca': 'ligacao', 'data-dica-grupo': grupo }));
      // quadrado antes, círculo por cima: quando os valores quase coincidem, os dois continuam visíveis
      conteudo.push(h('rect', { key: 'c' + i, x: xc - 5, y: y - 5, width: 10, height: 10, fill: 'var(--cor-superficie)',
        stroke: 'var(--cor-dado-1)', strokeWidth: 2, 'data-marca': 'cda', 'data-dica-grupo': grupo }));
      conteudo.push(h('circle', { key: 'r' + i, cx: xr, cy: y, r: 4, fill: 'var(--cor-dado-2)', stroke: 'var(--cor-superficie)',
        strokeWidth: 2, 'data-marca': 'relatorio', 'data-dica-grupo': grupo }));
      // valores fora do intervalo, cada um do seu lado; diferença escrita embaixo
      const [vEsq, vDir] = xr <= xc ? [d.relatorio.valorMilhoes, d.cda.valorMilhoes] : [d.cda.valorMilhoes, d.relatorio.valorMilhoes];
      conteudo.push(h(Texto, { key: 've' + i, x: esquerda - 10, y, tam: 12, ancora: 'end', classe: 'gf-t2' }, numero(vEsq, 2)));
      conteudo.push(h(Texto, { key: 'vd' + i, x: direita + 10, y, tam: 12 }, numero(vDir, 2)));
      conteudo.push(h(Texto, { key: 'df' + i, x: compacto ? 0 : colNome + 4, y: y + 17, tam: 12, classe: 'gf-t2' }, textoDif(d)));
      conteudo.push(h(Texto, { key: 'fo' + i, x: compacto ? 0 : colNome + 4, y: y + 33, tam: 12, classe: 'gf-t2' },
        encurtar(`relatório ${d.relatorio.onde ?? d.relatorio.fonte} · CDA ${d.cda.onde ?? d.cda.fonte}`, largura - (compacto ? 0 : colNome + 4), 12)));
      // a linha inteira do devedor é o alvo; a caixa traz os dois lados com a fonte de cada um, sem dizer qual vale
      acertos.push(h(Acerto, { key: 'a' + i, x: 0, y: yl, largura, altura: linha, dados: dica(grupo, d.nome, [
        [milhoes(d.relatorio.valorMilhoes), `Relatório Gerencial, ${d.relatorio.onde ?? d.relatorio.fonte}`, 'var(--cor-dado-2)'],
        [milhoes(d.cda.valorMilhoes), `CDA, ${d.cda.onde ?? d.cda.fonte}`, 'var(--cor-dado-1)'],
        [milhoes(d.dif.milhoes), 'de diferença' + (d.dif.pontosDoPl !== null ? ` (${numero(d.dif.pontosDoPl, 2)} p.p. do PL)` : '')],
      ]) }));
    });
    conteudo.push(...acertos);
    return { altura: base + 38, conteudo };
  };

  const tabela = h(Tabela, { legenda: `${titulo} (R$ milhões)`, papeis,
    colunas: [{ titulo: 'Devedor' }, { titulo: 'Relatório Gerencial', numero: true }, { titulo: 'Fonte do relatório' },
      { titulo: 'CDA', numero: true }, { titulo: 'Fonte da CDA' }, { titulo: 'Diferença', numero: true }],
    linhas: lista.map(d => [d.nome, numero(d.relatorio.valorMilhoes, 2), d.relatorio.fonte, numero(d.cda.valorMilhoes, 2),
      d.cda.fonte, numero(d.dif.milhoes, 2) + (d.dif.pontosDoPl !== null ? ` (${numero(d.dif.pontosDoPl, 2)} p.p.)` : '')]) });
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, fonte, tabela,
    cabecalho: `Competência ${competencia(comp)} · relatório em R$ mi com uma casa, como impresso; CDA em R$ mi com duas casas`,
    nota: [nota, 'O site não escolhe um dos lados: os dois valores aparecem com a fonte de cada um.'].filter(Boolean).join(' ') });
}
