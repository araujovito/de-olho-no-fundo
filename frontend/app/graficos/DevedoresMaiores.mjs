// 2. Quem deve mais: barras horizontais ordenadas do zero, %PL na ponta e R$ ao lado. Divergência entre as fontes
// aparece como palavra; confiança média ou baixa da ligação CDA × relatório, como textura (nunca como cor).
import { h, Acerto, Figura, Tabela, Hachura, Texto, caminhoBarra, dica, useIdGrafico } from './figura.mjs';
import { casasDoPasso, competencia, encurtar, larguraTexto, linear, milhoes, numero, pct, ticks } from './base.mjs';

const CONFIANCA = { ALTA: 'alta', MEDIA: 'média', BAIXA: 'baixa' };

/** Maior primeiro; empate pelo nome, para a ordem não depender da resposta. */
export function ordenarDevedores(itens) {
  return [...(itens ?? [])].filter(d => d && Number.isFinite(d.percentualPl))
    .sort((a, b) => b.percentualPl - a.percentualPl || (b.valorMilhoes ?? 0) - (a.valorMilhoes ?? 0)
      || String(a.nome).localeCompare(String(b.nome), 'pt-BR'));
}

/**
 * @param {object} props
 * @param {Array<{chave: string, nome: string, valorMilhoes: number, percentualPl: number,
 *   divergencia?: string|null, confianca?: 'ALTA'|'MEDIA'|'BAIXA'|null}>} props.itens
 * @param {string} props.competencia "AAAA-MM"
 * @param {number} [props.limite=10]
 * @param {number} [props.maximo] fim da escala em %PL (para várias figuras na mesma escala)
 */
export function DevedoresMaiores({ itens, competencia: comp, limite = 10, maximo, titulo, fonte, nota,
  mostrarTitulo = true }) {
  const id = useIdGrafico('devedores');
  const lista = ordenarDevedores(itens).slice(0, limite);
  if (lista.length === 0) return null;
  const temTextura = lista.some(d => d.confianca === 'MEDIA' || d.confianca === 'BAIXA');
  const temDivergencia = lista.some(d => d.divergencia);
  const soma = lista.reduce((s, d) => s + d.percentualPl, 0);
  const descricao = `${lista.length} maiores devedores em ${competencia(comp)}, por % do PL: `
    + lista.map(d => `${d.nome} ${pct(d.percentualPl, 1)} (${milhoes(d.valorMilhoes, 1)})`
      + (d.divergencia ? `, ${d.divergencia}` : '')
      + (d.confianca && d.confianca !== 'ALTA' ? `, ligação de confiança ${CONFIANCA[d.confianca]}` : '')).join('; ')
    + `. Somam ${pct(soma, 1)} do PL.`;

  const desenho = (largura, ids) => {
    const compacto = largura < 500;
    const colNome = compacto ? 0 : 196;
    const colValor = compacto ? 0 : 92;
    const altBarra = compacto ? 12 : 16;
    const linha = compacto ? 38 : 30;
    const reservaPonta = 104; // "4,5%" + "divergência"
    const t = ticks(0, maximo ?? Math.max(...lista.map(d => d.percentualPl)), compacto ? 3 : 4);
    const s = linear([0, t.at(-1)], [colNome, largura - colValor - reservaPonta]);
    const conteudo = [h('defs', { key: 'd' },
      h(Hachura, { id: ids.padrao + '-m', angulo: 45, fundo: 'var(--cor-dado-1)', traco: 'var(--cor-superficie)', passo: 5 }),
      h(Hachura, { id: ids.padrao + '-b', angulo: 135, fundo: 'var(--cor-dado-1)', traco: 'var(--cor-superficie)', passo: 4, espessura: 1.75 }))];
    const topo = 4, base = topo + lista.length * linha;
    const acertos = []; // por cima de tudo, no fim: a linha inteira do devedor é o alvo
    t.forEach((v, k) => conteudo.push(h('line', { key: 'g' + k, x1: s(v), x2: s(v), y1: topo, y2: base,
      stroke: 'var(--cor-filete)', strokeWidth: 1 })));
    lista.forEach((d, i) => {
      const yl = topo + i * linha;
      const yb = compacto ? yl + 20 : yl + (linha - altBarra) / 2;
      const meio = yb + altBarra / 2;
      const nome = compacto ? encurtar(d.nome, largura - 90, 13) : encurtar(d.nome, colNome - 16, 13);
      if (compacto) {
        conteudo.push(h(Texto, { key: 'n' + i, x: 0, y: yl + 9, tam: 13 }, nome));
        conteudo.push(h(Texto, { key: 'v' + i, x: largura, y: yl + 9, tam: 12, ancora: 'end', classe: 'gf-t2' },
          milhoes(d.valorMilhoes, 1)));
      } else {
        conteudo.push(h(Texto, { key: 'n' + i, x: colNome - 12, y: meio, tam: 13, ancora: 'end' }, nome));
        conteudo.push(h(Texto, { key: 'v' + i, x: largura, y: meio, tam: 13, ancora: 'end', classe: 'gf-t2' },
          milhoes(d.valorMilhoes, 1)));
      }
      const fim = s(Math.max(0, d.percentualPl));
      const fill = d.confianca === 'MEDIA' ? `url(#${ids.padrao}-m)` : d.confianca === 'BAIXA' ? `url(#${ids.padrao}-b)`
        : 'var(--cor-dado-1)';
      const caminho = caminhoBarra(s(0), yb, fim - s(0), altBarra);
      const grupo = 'd' + i;
      if (caminho) conteudo.push(h('path', { key: 'b' + i, d: caminho, fill, 'data-marca': 'devedor', 'data-dica-grupo': grupo }));
      acertos.push(h(Acerto, { key: 'a' + i, x: 0, y: yl, largura, altura: linha, dados: dica(grupo, d.nome, [
        [pct(d.percentualPl, 1), 'do PL'],
        [milhoes(d.valorMilhoes, 1), 'no Relatório Gerencial'],
        d.divergencia ? ['divergência', `entre relatório e CDA: ${d.divergencia}`] : null,
        d.confianca && d.confianca !== 'ALTA' ? [`confiança ${CONFIANCA[d.confianca]}`, 'da ligação CDA × relatório'] : null,
      ]) }));
      const rotulo = pct(d.percentualPl, 1);
      conteudo.push(h(Texto, { key: 'p' + i, x: fim + 6, y: meio + 1, tam: 13, peso: 600 }, rotulo));
      if (d.divergencia) {
        const x = fim + 6 + larguraTexto(rotulo, 13) + 10;
        conteudo.push(h('rect', { key: 'm' + i, x, y: meio - 4, width: 7, height: 7, fill: 'none',
          stroke: 'var(--cor-texto-2)', strokeWidth: 1.25, transform: `rotate(45 ${x + 3.5} ${meio - 0.5})` }));
        conteudo.push(h(Texto, { key: 'w' + i, x: x + 12, y: meio + 1, tam: 12, classe: 'gf-t2' }, 'divergência'));
      }
    });
    t.forEach((v, k) => conteudo.push(h(Texto, { key: 'x' + k, x: s(v), y: base + 12, tam: 12, classe: 'gf-t2',
      ancora: k === 0 ? 'start' : 'middle' }, numero(v, casasDoPasso(t[1] - t[0])) + '%')));
    conteudo.push(...acertos);
    let y = base + 30;
    if (temTextura) {
      const amostra = (x, padrao, texto, k) => [
        h('rect', { key: 'la' + k, x, y: y - 6, width: 16, height: 12, rx: 2, fill: `url(#${ids.padrao}-${padrao})` }),
        h(Texto, { key: 'lt' + k, x: x + 22, y, tam: 12, classe: 'gf-t2' }, texto)];
      conteudo.push(...amostra(0, 'm', 'ligação CDA × relatório de confiança média', 0));
      if (lista.some(d => d.confianca === 'BAIXA')) { y += 20; conteudo.push(...amostra(0, 'b', 'confiança baixa', 1)); }
      y += 14;
    }
    return { altura: Math.ceil(y), conteudo };
  };

  const linhas = lista.map((d, i) => [`${i + 1}. ${d.nome}`, pct(d.percentualPl, 1), numero(d.valorMilhoes, 1),
    d.divergencia ?? '–', d.confianca ? CONFIANCA[d.confianca] : '–']);
  const notaFinal = [nota, temDivergencia ? '◇ divergência: relatório e CDA informam valores diferentes; os dois estão no livro de divergências.' : null]
    .filter(Boolean).join(' ');
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, fonte, nota: notaFinal || null,
    cabecalho: `Competência ${competencia(comp)} · % do PL e R$ como impressos no Relatório Gerencial`,
    tabela: h(Tabela, { legenda: titulo, linhas,
      colunas: [{ titulo: 'Devedor' }, { titulo: '% do PL', numero: true }, { titulo: 'R$ mi', numero: true },
        { titulo: 'Divergência' }, { titulo: 'Confiança da ligação' }] }) });
}
