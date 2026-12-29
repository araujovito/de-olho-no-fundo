// Gerado × distribuído por competência (peça "qualidade do dividendo" dos FIIs de papel): duas barras horizontais por
// competência, na mesma escala em reais por cota. Resultado contábil em barra cheia; provento declarado em hachura.
// Valor na ponta da barra; competência sem um dos números traz "não divulgado" no lugar da barra, nunca barra zero.
// Barras de canto reto (boletim impresso). O caixa gerado fica só na tabela da peça: é outra medida.
import { h, Figura, Tabela, Hachura, Texto, tamanhoMaximo, useIdGrafico } from '../figura.mjs';
import { casasDoPasso, competencia, linear, numero, ticks } from '../base.mjs';

const porCota = v => 'R$ ' + numero(v, 3);
const SERIES = [['resultado', 'resultado contábil'], ['provento', 'provento declarado']];

/**
 * @param {object} props
 * @param {Array<{competencia: string, resultado: number|null, provento: number|null}>} props.serie da mais antiga
 *   para a mais recente; null é "não divulgado"
 */
export function PecasGeradoDistribuido({ serie, titulo = 'Gerado e distribuído por competência', fonte, mostrarTitulo = true }) {
  const id = useIdGrafico('pecasgerado');
  const linhas = (serie ?? []).filter(p => Number.isFinite(p.resultado) || Number.isFinite(p.provento));
  if (linhas.length === 0) return null;
  const valores = linhas.flatMap(p => [p.resultado, p.provento]).filter(Number.isFinite);
  const dizer = v => Number.isFinite(v) ? porCota(v) : 'não divulgado';
  const descricao = 'Reais por cota em cada competência. ' + linhas.map(p =>
    `${competencia(p.competencia)}: resultado contábil ${dizer(p.resultado)}, provento declarado ${dizer(p.provento)}`).join('; ') + '.';

  const desenho = (largura, ids) => {
    const compacto = largura < 500;
    // texto em monoespaçada (pecas.css): 0,6 em por caractere, medido no maior tamanho em que aparece nesta versão
    const mono = texto => String(texto).length * 0.6 * tamanhoMaximo(12, largura);
    const colRotulo = Math.max(compacto ? 64 : 84, Math.ceil(mono('00/0000')) + 8), reserva = Math.max(78, Math.ceil(mono(porCota(0))) + 12);
    const altBarra = 13, vao = compacto ? 5 : 3, linha = 2 * altBarra + vao + 16;
    const t = ticks(Math.min(0, ...valores), Math.max(0, ...valores), compacto ? 3 : 4);
    const s = linear([t[0], t.at(-1)], [colRotulo, largura - reserva]);
    // chave: uma entrada ao lado da outra quando cabem; senão, uma por linha
    const larguraDaChave = nome => 24 + mono(nome) + 20;
    const emLinha = colRotulo + SERIES.reduce((soma, [, nome]) => soma + larguraDaChave(nome), 0) - 20 <= largura;
    const chave = emLinha ? 22 : 20 * SERIES.length + 2, topo = chave + 6, base = topo + linhas.length * linha;
    const conteudo = [h('defs', { key: 'd' }, h(Hachura, { id: ids.padrao + '-h', angulo: 45, passo: 5 }))];
    const pintura = k => k === 'resultado' ? { fill: 'var(--cor-dado-1)' }
      : { fill: `url(#${ids.padrao}-h)`, stroke: 'var(--cor-texto-2)', strokeWidth: 1 };
    // Chave dentro do gráfico, alinhada ao início das barras: amostra e nome de cada série.
    let x = emLinha ? colRotulo : 0;
    SERIES.forEach(([k, nome], j) => {
      const y = emLinha ? 4 : 4 + 20 * j;
      conteudo.push(h('rect', { key: 'c' + k, x, y, width: 18, height: 10, ...pintura(k) }));
      conteudo.push(h(Texto, { key: 'cn' + k, x: x + 24, y: y + 6, tam: 12 }, nome));
      if (emLinha) x += larguraDaChave(nome);
    });
    t.forEach((v, k) => conteudo.push(h('line', { key: 'g' + k, x1: s(v), x2: s(v), y1: topo, y2: base,
      stroke: v === 0 ? 'var(--cor-texto-2)' : 'var(--cor-filete)', strokeWidth: 1 })));
    linhas.forEach((p, i) => {
      const yl = topo + i * linha + 8;
      conteudo.push(h(Texto, { key: 'r' + i, x: 0, y: yl + altBarra + vao / 2, tam: 12 }, competencia(p.competencia)));
      SERIES.forEach(([k], j) => {
        const v = p[k], y = yl + j * (altBarra + vao), meio = y + altBarra / 2 + 1;
        if (!Number.isFinite(v)) {
          conteudo.push(h(Texto, { key: k + i, x: s(0) + 6, y: meio, tam: 12, classe: 'gf-t2', fontStyle: 'italic' }, 'não divulgado'));
          return;
        }
        const x0 = Math.min(s(0), s(v)), w = Math.abs(s(v) - s(0));
        if (w > 0) conteudo.push(h('rect', { key: k + i, x: x0, y, width: w, height: altBarra, ...pintura(k), 'data-marca': k }));
        conteudo.push(h(Texto, { key: 'v' + k + i, x: Math.max(s(0), s(v)) + 6, y: meio, tam: 12 }, porCota(v)));
      });
    });
    t.forEach((v, k) => conteudo.push(h(Texto, { key: 'x' + k, x: s(v), y: base + 14, tam: 12, classe: 'gf-t2',
      ancora: k === 0 ? 'start' : 'middle' }, numero(v, Math.max(2, casasDoPasso(t[1] - t[0]))))));
    return { altura: base + 26, conteudo };
  };

  const tabela = h(Tabela, { legenda: 'Resultado contábil e provento declarado por competência',
    colunas: [{ titulo: 'Competência' }, { titulo: 'Resultado contábil', numero: true, unidade: 'R$ por cota' },
      { titulo: 'Provento declarado', numero: true, unidade: 'R$ por cota' }],
    linhas: linhas.map(p => [competencia(p.competencia), dizer(p.resultado), dizer(p.provento)]) });
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, estreito: true, tabela, fonte,
    cabecalho: 'Reais por cota, como publicados. O caixa gerado não entra neste gráfico.' });
}
