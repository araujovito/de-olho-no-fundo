// Ficha de FII de papel: quanto da soma das posições está na maior linha do informe, nas 5 e nas 10 maiores. Barras
// horizontais do zero a 100%, com o percentual na ponta. É concentração por POSIÇÃO DECLARADA (linha do informe
// trimestral), não por devedor: o informe não diz quem deve. A faixa maior que a carteira não tem barra: fica o trilho
// tracejado com "não se aplica", nunca um zero nem a repetição do total.
import { h, Acerto, Figura, Tabela, Texto, dica, tamanhoMaximo, useIdGrafico } from '../figura.mjs';
import { arred, larguraTexto, linear, numero, reaisEmMilhoes } from '../base.mjs';
import { dataCurta } from '../../componentes/formato.mjs';
import { faixasDeConcentracao } from '../../fundos-papel/ficha.mjs';

const pct = fracao => numero(fracao * 100, 1) + '%';

/**
 * @param {object} props
 * @param {{posicoes: number, total: number, faixas: Array<{n: number, valor: number|null, fracao: number|null}>}} props.concentracao
 *   concentracaoPorPosicao()
 * @param {string} props.dataReferencia data do informe trimestral (AAAA-MM-DD)
 */
export function ConcentracaoPorPosicao({ concentracao, dataReferencia, titulo, fonte, nota, mostrarTitulo = true }) {
  const id = useIdGrafico('concentracao');
  const faixas = faixasDeConcentracao(concentracao);
  if (faixas.length === 0 || !faixas.some(f => f.aplica)) return null;
  const descricao = `Carteira com ${concentracao.posicoes} posições declaradas em ${dataCurta(dataReferencia)}, que somam ${reaisEmMilhoes(concentracao.total)}. `
    + faixas.map(f => f.aplica ? `${f.rotulo}: ${pct(f.fracao)} da soma (${reaisEmMilhoes(f.valor)})` : `${f.rotulo}: ${f.motivo}`).join('. ') + '.';

  const desenho = largura => {
    const compacto = largura < 500;
    const colNome = compacto ? 0 : 172, colValor = compacto ? 0 : 128;
    const altBarra = compacto ? 14 : 16, linha = compacto ? 50 : 36, topo = 2;
    const s = linear([0, 1], [colNome, largura - colValor]);
    const base = topo + faixas.length * linha;
    const conteudo = [];
    [0, 0.25, 0.5, 0.75, 1].forEach((v, k) => {
      conteudo.push(h('line', { key: 'g' + k, x1: arred(s(v)), x2: arred(s(v)), y1: topo, y2: base + 5, stroke: 'var(--cor-filete)', strokeWidth: 1 }));
      conteudo.push(h(Texto, { key: 'x' + k, x: arred(s(v)), y: base + 17, tam: 12, classe: 'gf-t2',
        ancora: k === 0 ? 'start' : k === 4 ? 'end' : 'middle' }, v * 100 + '%'));
    });
    const acertos = [];
    faixas.forEach((f, i) => {
      const yl = topo + i * linha, yb = compacto ? yl + 24 : yl + (linha - altBarra) / 2, meio = yb + altBarra / 2, grupo = 'f' + i;
      conteudo.push(h(Texto, compacto ? { key: 'n' + i, x: 0, y: yl + 10, tam: 13 } : { key: 'n' + i, x: colNome - 12, y: meio + 1, tam: 13, ancora: 'end' }, f.rotulo));
      if (f.aplica) {
        const fim = s(Math.min(1, Math.max(0, f.fracao)));
        conteudo.push(h('rect', { key: 't' + i, x: s(0), y: yb, width: s(1) - s(0), height: altBarra, fill: 'var(--cor-dado-fundo)' }));
        if (fim > s(0)) conteudo.push(h('rect', { key: 'b' + i, x: s(0), y: yb, width: arred(fim - s(0)), height: altBarra,
          fill: 'var(--cor-dado-1)', 'data-marca': 'faixa', 'data-dica-grupo': grupo }));
        // o percentual fica depois da ponta; perto dos 100%, dentro da barra, em tinta clara
        const dentro = s(1) - fim < larguraTexto(pct(f.fracao), tamanhoMaximo(13, largura) * 1.08) + 14;
        conteudo.push(h(Texto, { key: 'p' + i, x: arred(dentro ? fim - 6 : fim + 6), y: meio + 1, tam: 13, peso: 600,
          ancora: dentro ? 'end' : 'start', fill: dentro ? 'var(--cor-superficie)' : undefined }, pct(f.fracao)));
        conteudo.push(h(Texto, compacto ? { key: 'v' + i, x: largura, y: yl + 10, tam: 12, ancora: 'end', classe: 'gf-t2' }
          : { key: 'v' + i, x: largura, y: meio + 1, tam: 13, ancora: 'end', classe: 'gf-t2' }, reaisEmMilhoes(f.valor, 1)));
      } else {
        // o motivo vai dentro do trilho tracejado (um pouco mais alto na versão compacta, para o texto caber)
        const folga = compacto ? 3 : 1;
        conteudo.push(h('rect', { key: 't' + i, x: s(0) + 0.5, y: yb - folga + 0.5, width: s(1) - s(0) - 1, height: altBarra + 2 * folga - 1, fill: 'none',
          stroke: 'var(--cor-texto-2)', strokeWidth: 1, strokeDasharray: '4 3' }));
        conteudo.push(h(Texto, { key: 'm' + i, x: s(0) + 8, y: meio + 1, tam: 12, classe: 'gf-t2' }, f.motivo));
      }
      acertos.push(h(Acerto, { key: 'a' + i, x: 0, y: yl, largura, altura: linha, dados: dica(grupo, f.rotulo, f.aplica
        ? [[pct(f.fracao), 'da soma das posições'], [reaisEmMilhoes(f.valor), 'em valor declarado']]
        : [[f.motivo, '']]) }));
    });
    conteudo.push(...acertos);
    return { altura: base + 27, conteudo };
  };

  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, estreito: true, fonte, nota: nota ?? null,
    cabecalho: `Informe trimestral de ${dataCurta(dataReferencia)} · % da soma das ${concentracao.posicoes} posições declaradas, ${reaisEmMilhoes(concentracao.total)}`,
    tabela: h(Tabela, { legenda: titulo,
      colunas: [{ titulo: 'Faixa' }, { titulo: '% da soma das posições', numero: true }, { titulo: 'Valor', unidade: 'R$ mi', numero: true }],
      linhas: faixas.map(f => [f.rotulo, f.aplica ? pct(f.fracao) : f.motivo, f.aplica ? numero(f.valor / 1e6, 2) : 'não se aplica']) }) });
}
