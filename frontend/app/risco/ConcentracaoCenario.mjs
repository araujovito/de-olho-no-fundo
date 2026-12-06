// Concentração das posições de um cenário: barras horizontais de % do PL, do zero, na mesma escala em todos os
// cenários (o leitor compara tamanhos entre quadros sem reler o eixo). A barra mede o impacto potencial no fundo se a
// posição deixar de pagar, não a chance de isso acontecer. Não há total: a mesma posição aparece em mais de um
// cenário, e um total por quadro convidaria a somar os quadros.
import { h, Acerto, Figura, Tabela, Texto, caminhoBarra, dica, useIdGrafico } from '../graficos/figura.mjs';
import { casasDoPasso, competencia, encurtar, linear, milhoes, numero, pct, ticks } from '../graficos/base.mjs';

/** Maior % do PL primeiro; empate pelo nome. Posição sem % do PL fica fora do desenho, mas a lacuna é contada. */
export function barrasDoCenario(posicoes) {
  const validas = (posicoes ?? []).filter(p => Number.isFinite(p?.pl));
  return {
    barras: [...validas].sort((a, b) => b.pl - a.pl || String(a.nome).localeCompare(String(b.nome), 'pt-BR')),
    semValor: (posicoes ?? []).length - validas.length,
  };
}

/**
 * @param {object} props
 * @param {string} props.titulo
 * @param {Array<{id: string, nome: string, valor: number, pl: number, setor?: string, uf?: string}>} props.posicoes
 * @param {string} props.competencia "AAAA-MM"
 * @param {number} [props.maximo] fim da escala em % do PL, comum a todos os cenários
 * @param {object} [props.fonte] nó com a linha de fonte
 */
export function ConcentracaoCenario({ titulo, posicoes, competencia: comp, maximo, fonte }) {
  const id = useIdGrafico('concentracao');
  const { barras, semValor } = barrasDoCenario(posicoes);
  if (barras.length === 0) return null;
  const descricao = `${titulo}: ${barras.length} posições, por % do PL em ${competencia(comp)}: `
    + barras.map(p => `${p.nome} ${pct(p.pl, 1)} (${milhoes(p.valor, 1)})`).join('; ')
    + '. Impacto potencial no fundo, não probabilidade de atraso.';

  const desenho = (largura) => {
    const compacto = largura < 500;
    const colNome = compacto ? 0 : 176;
    const colValor = compacto ? 0 : 92;
    const altBarra = compacto ? 12 : 16;
    const linha = compacto ? 38 : 30;
    const t = ticks(0, maximo ?? barras[0].pl, compacto ? 3 : 4);
    const s = linear([0, t.at(-1)], [colNome, largura - colValor - 48]);
    const topo = 4, base = topo + barras.length * linha;
    const conteudo = t.map((v, k) => h('line', { key: 'g' + k, x1: s(v), x2: s(v), y1: topo, y2: base,
      stroke: 'var(--cor-filete)', strokeWidth: 1 }));
    const acertos = [];
    barras.forEach((p, i) => {
      const yl = topo + i * linha;
      const yb = compacto ? yl + 20 : yl + (linha - altBarra) / 2;
      const meio = yb + altBarra / 2;
      const yNome = compacto ? yl + 9 : meio;
      conteudo.push(h(Texto, { key: 'n' + i, x: compacto ? 0 : colNome - 12, y: yNome, tam: 13,
        ancora: compacto ? undefined : 'end' }, encurtar(p.nome, compacto ? largura - 90 : colNome - 16, 13)));
      conteudo.push(h(Texto, { key: 'v' + i, x: largura, y: yNome, tam: compacto ? 12 : 13, ancora: 'end',
        classe: 'gf-t2' }, milhoes(p.valor, 1)));
      const fim = s(Math.max(0, p.pl));
      const caminho = caminhoBarra(s(0), yb, fim - s(0), altBarra);
      const grupo = 'p' + i;
      if (caminho) conteudo.push(h('path', { key: 'b' + i, d: caminho, fill: 'var(--cor-dado-1)', 'data-marca': 'posicao',
        'data-dica-grupo': grupo }));
      acertos.push(h(Acerto, { key: 'a' + i, x: 0, y: yl, largura, altura: linha, dados: dica(grupo, p.nome, [
        [pct(p.pl, 1), 'do PL (impacto potencial, não probabilidade)'],
        Number.isFinite(p.valor) ? [milhoes(p.valor, 1), 'na carta da gestora'] : null,
        [p.setor, p.uf].filter(Boolean).length ? [[p.setor, p.uf].filter(Boolean).join(' · '), 'setor · região na carta'] : null,
      ]) }));
      conteudo.push(h(Texto, { key: 'p' + i, x: fim + 6, y: meio + 1, tam: 13, peso: 600 }, pct(p.pl, 1)));
    });
    t.forEach((v, k) => conteudo.push(h(Texto, { key: 'x' + k, x: s(v), y: base + 12, tam: 12, classe: 'gf-t2',
      ancora: k === 0 ? 'start' : 'middle' }, numero(v, casasDoPasso(t[1] - t[0])) + '%')));
    // áreas de acerto por cima das marcas: a linha inteira é o alvo da dica
    conteudo.push(...acertos);
    return { altura: base + 24, conteudo };
  };

  const linhas = barras.map(p => [p.nome, pct(p.pl, 1), numero(p.valor, 1), [p.setor, p.uf].filter(Boolean).join(' · ') || '–']);
  const nota = 'Concentração: quanto do fundo está na posição, ou seja, o impacto potencial se ela deixar de pagar. '
    + 'Não é probabilidade de atraso. Não some os cenários: a mesma posição aparece em mais de um.'
    + (semValor > 0 ? ` ${semValor} posição(ões) sem % do PL na fonte ficaram fora do desenho.` : '');
  return h(Figura, { id, titulo, mostrarTitulo: false, descricao, desenho, fonte, nota,
    cabecalho: `Carta de ${competencia(comp)}, p. 11 · % do PL e R$ como impressos`,
    rotuloTabela: 'Ver as posições em tabela',
    tabela: h(Tabela, { legenda: titulo + ': posições por % do PL',
      colunas: [{ titulo: 'Posição' }, { titulo: '% do PL', numero: true }, { titulo: 'R$ mi', numero: true },
        { titulo: 'Setor · região na carta' }], linhas }) });
}
