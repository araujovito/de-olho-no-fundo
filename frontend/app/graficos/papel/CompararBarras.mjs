// Comparador de FIIs de papel: barras horizontais na mesma escala, uma por fundo, para uma métrica (um gráfico por
// métrica, "small multiples"). O valor fica escrito na ponta da barra. Fundo sem o dado continua na lista, com a
// palavra ("não divulgado", "sem informe mensal") e sem barra: ausência não é zero. Fundo com informe de outra data
// leva hachura e a data no rótulo. Não há ordem de mérito: a ordem é a que o leitor escolheu.
import { h, Acerto, Figura, useIdGrafico, Tabela, Texto, dica } from '../figura.mjs';
import { linear, ticks } from '../base.mjs';
import { Codigo, SemNumero, HachuraOutraData, estadoPorExtenso, larguraMono, larguraTexto, preenchimento, tamanhoMaximo, textoOutraData } from './CompararBase.mjs';

/**
 * @param {object} props
 * @param {string} props.titulo
 * @param {string} props.metrica nome da métrica, em minúsculas, para a descrição ("patrimônio líquido")
 * @param {Array<{ticker: string, estado: string, texto: string, valor: number|null, data: string|null, outra: boolean}>} props.itens
 * @param {(v: number) => string} props.eixo formata o tick do eixo
 * @param {string} props.unidadeEixo o que o eixo mede ("R$ milhões")
 */
export function CompararBarras({ titulo, metrica, itens, eixo, unidadeEixo, cabecalho, fonte, nota, mostrarTitulo = true }) {
  const id = useIdGrafico('compararbarras');
  if (!itens?.length) return null;
  const com = itens.filter(i => i.estado === 'valor' && Number.isFinite(i.valor));
  const maximo = Math.max(0, ...com.map(i => i.valor));
  const descricao = `${titulo}. Barras na mesma escala, uma por fundo, na ordem escolhida: `
    + itens.map(i => `${i.ticker} ${i.estado === 'valor' ? i.texto : estadoPorExtenso(i)}`
      + (textoOutraData(i) ? ` (${textoOutraData(i)})` : '')).join('; ')
    + '. Sem ordem de mérito.';

  const desenho = (largura, ids) => {
    const compacto = largura < 500;
    const t = ticks(0, maximo || 1, compacto ? 2 : 4);
    const T = tam => tamanhoMaximo(tam, largura);
    const colTicker = compacto ? 0 : Math.max(...itens.map(i => larguraMono(i.ticker, T(13)))) + 20;
    const reserva = compacto ? 0 : Math.max(...itens.map(i => larguraTexto(i.texto, T(15) + 1)
      + (textoOutraData(i) ? larguraTexto(textoOutraData(i), T(13) + 1) + 16 : 0))) + 24;
    const s = linear([0, t.at(-1)], [colTicker, Math.max(colTicker + 120, largura - reserva)]);
    const altBarra = compacto ? 12 : 14, topo = 4;
    // na versão compacta o código e o valor ficam numa linha, a barra na seguinte e, para o fundo de outra data, a
    // data e a palavra numa terceira linha: ao lado do código não cabem com o texto no tamanho mínimo de leitura
    const altura = it => (compacto ? 48 + (textoOutraData(it) ? 18 : 0) : 32);
    const tops = itens.reduce((l, it) => [...l, l.at(-1) + altura(it)], [topo]);
    const base = tops.at(-1);
    const conteudo = [h('defs', { key: 'd' }, h(HachuraOutraData, { padrao: ids.padrao }))];
    const acertos = [];
    // só a linha do zero e pequenas marcas no eixo: o valor está escrito na ponta de cada barra, e uma grade cruzaria o texto
    if (com.length) t.forEach((v, k) => (compacto && k === 0) || conteudo.push(h('line', { key: 'g' + k, x1: s(v), x2: s(v), y1: k === 0 ? topo : base, y2: base + (k === 0 ? 0 : 4),
      stroke: 'var(--cor-texto)', strokeWidth: 1 })));
    itens.forEach((it, i) => {
      const yl = tops[i], linha = altura(it);
      const yb = compacto ? yl + 26 : yl + (linha - altBarra) / 2;
      const meio = yb + altBarra / 2;
      const outra = textoOutraData(it);
      const temValor = it.estado === 'valor' && Number.isFinite(it.valor);
      const fim = temValor ? s(Math.max(0, it.valor)) : s(0);
      const grupo = 'f' + i;
      if (compacto) {
        conteudo.push(h(Codigo, { key: 'n' + i, x: 0, y: yl + 12 }, it.ticker));
        if (outra) conteudo.push(h(Texto, { key: 'o' + i, x: 0, y: yb + altBarra + 13, tam: 12, classe: 'gf-t2' }, outra));
        if (temValor) conteudo.push(h(Texto, { key: 'v' + i, x: largura, y: yl + 12, tam: 13, ancora: 'end' }, it.texto));
        else conteudo.push(h(SemNumero, { key: 'v' + i, x: 0, y: meio }, estadoPorExtenso(it)));
      } else {
        conteudo.push(h(Codigo, { key: 'n' + i, x: 0, y: meio + 1 }, it.ticker));
        if (temValor) {
          conteudo.push(h(Texto, { key: 'v' + i, x: fim + 8, y: meio + 1, tam: 15 }, it.texto));
          if (outra) conteudo.push(h(Texto, { key: 'o' + i, x: fim + 8 + larguraTexto(it.texto, T(15) + 1) + 16, y: meio + 1, tam: 13, classe: 'gf-t2' }, outra));
        } else conteudo.push(h(SemNumero, { key: 'v' + i, x: s(0) + 8, y: meio + 1 }, estadoPorExtenso(it)));
      }
      if (temValor && fim > s(0)) conteudo.push(h('rect', { key: 'b' + i, x: s(0), y: yb, width: fim - s(0), height: altBarra,
        fill: preenchimento(it, ids.padrao), 'data-marca': 'fundo', 'data-dica-grupo': grupo }));
      acertos.push(h(Acerto, { key: 'a' + i, x: 0, y: yl, largura, altura: linha, dados: dica(grupo, it.ticker, [
        [temValor ? it.texto : estadoPorExtenso(it), metrica],
        it.data ? [it.data, it.outra ? 'data do informe: outra competência' : 'data do informe'] : null,
      ]) }));
    });
    if (com.length) t.forEach((v, k) => conteudo.push(h(Texto, { key: 'x' + k, x: s(v), y: base + 16, tam: 12, classe: 'gf-t2',
      ancora: k === 0 ? 'start' : k === t.length - 1 && compacto ? 'end' : 'middle' }, eixo(v))));
    conteudo.push(...acertos);
    let y = base + (com.length ? 36 : 8);
    if (com.length) { conteudo.push(h(Texto, { key: 'u', x: s(0), y, tam: 12, classe: 'gf-t2' }, unidadeEixo)); y += 12; }
    return { altura: Math.ceil(y), conteudo };
  };

  const linhas = itens.map(i => [i.ticker, i.estado === 'valor' ? i.texto : estadoPorExtenso(i), i.data ?? 'sem informe',
    i.outra ? 'outra competência' : i.data ? 'data de referência do grupo' : 'sem data']);
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, estreito: true, fonte, nota, cabecalho,
    tabela: h(Tabela, { legenda: titulo, linhas,
      colunas: [{ titulo: 'Fundo' }, { titulo: 'Valor', numero: true }, { titulo: 'Data do informe' }, { titulo: 'Situação da data' }] }) });
}
