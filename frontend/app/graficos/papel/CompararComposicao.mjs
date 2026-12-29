// Comparador de FIIs de papel: composição da carteira declarada por tipo de ativo, uma barra de 100% por fundo.
// Os tipos saem dos dados (nenhuma lista fixa) e ficam na mesma ordem e com a mesma textura em todos os fundos. O
// sistema tem poucas cores de série, então a diferença entre tipos é de textura e tom (cheio, hachura, neutro, hachura
// invertida, tom claro), com a chave escrita acima das barras e o percentual sob cada segmento que comporta o número.
// A tabela equivalente traz todos os tipos, sem agrupar. Fundo sem carteira aparece com a palavra e sem barra.
import { h, Acerto, Figura, useIdGrafico, Tabela, Hachura, Texto, dica } from '../figura.mjs';
import { numero, pct, reaisEmMilhoes } from '../base.mjs';
import { Codigo, SemNumero, larguraMono, larguraTexto, tamanhoMaximo, textoOutraData } from './CompararBase.mjs';

// Textura de cada posição na ordem dos tipos; a última serve ao agrupamento "Demais tipos".
const TEXTURAS = [
  { nome: 'cheio', fill: () => 'var(--cor-dado-1)' },
  { nome: 'hachura', fill: p => `url(#${p}-t1)` },
  { nome: 'cinza', fill: () => 'var(--cor-neutro)' },
  { nome: 'hachura invertida', fill: p => `url(#${p}-t3)` },
  { nome: 'tom claro', fill: () => 'var(--cor-dado-1)', opacity: 0.35 },
  { nome: 'em branco', fill: () => 'var(--cor-superficie)' },
];
const textura = i => TEXTURAS[Math.min(i, TEXTURAS.length - 1)];
const fracao = v => pct(100 * v, 1);

/**
 * @param {object} props
 * @param {{tipos: string[], comTextura: string[], demais: string[], fundos: Array<{ticker: string, estado: string,
 *   texto: string|null, data: string|null, outra: boolean, partes: object[], barra: object[]}>}} props.dados
 *   saída de composicaoEntreFundos (app/fundos-papel/comparar.mjs)
 */
export function CompararComposicao({ titulo, dados, cabecalho, fonte, nota, mostrarTitulo = true }) {
  const id = useIdGrafico('compararcomposicao');
  const { tipos, comTextura, demais, fundos } = dados ?? {};
  if (!fundos?.length) return null;
  const chave = [...comTextura, ...(demais.length ? [`Demais tipos (${demais.length})`] : [])];
  const descricao = `${titulo}. Uma barra de 100% por fundo, com os mesmos tipos de ativo na mesma ordem: `
    + fundos.map(f => f.ticker + ' ' + (f.estado !== 'valor' ? f.texto
      : f.partes.filter(p => p.fracao > 0).map(p => `${p.tipo} ${fracao(p.fracao)}`).join(', '))
      + (textoOutraData(f) ? ` (${textoOutraData(f)})` : '')).join('; ')
    + '. Percentuais sobre a soma das posições declaradas, que não é o patrimônio líquido.';

  const desenho = (largura, ids) => {
    const altBarra = 20, T = tam => tamanhoMaximo(tam, largura);
    const conteudo = [h('defs', { key: 'd' },
      h(Hachura, { id: ids.padrao + '-t1', angulo: 45, fundo: 'var(--cor-superficie)', traco: 'var(--cor-dado-1)', passo: 5, espessura: 2 }),
      h(Hachura, { id: ids.padrao + '-t3', angulo: 135, fundo: 'var(--cor-superficie)', traco: 'var(--cor-texto-2)', passo: 6, espessura: 1.5 }))];
    const amostra = (k, i, x, y) => h('rect', { key: k, x, y: y - 6, width: 16, height: 12, fill: textura(i).fill(ids.padrao),
      opacity: textura(i).opacity, stroke: 'var(--cor-texto)', strokeWidth: 1, 'data-marca': 'chave' });
    // chave: uma entrada por tipo, na ordem da barra, quebrando a linha quando não cabe
    let x = 0, y = 10;
    chave.forEach((nome, i) => {
      const indice = i < comTextura.length ? i : TEXTURAS.length - 1;
      const w = 22 + larguraTexto(nome, T(13)) + 18;
      if (x > 0 && x + w - 18 > largura) { x = 0; y += 22; }
      conteudo.push(amostra('ka' + i, indice, x, y), h(Texto, { key: 'kt' + i, x: x + 22, y: y + 1, tam: 13 }, nome));
      x += w;
    });
    y += 24;
    const acertos = [];
    fundos.forEach((f, i) => {
      const outra = textoOutraData(f);
      conteudo.push(h(Codigo, { key: 'n' + i, x: 0, y: y + 8 }, f.ticker));
      if (outra) conteudo.push(h(Texto, { key: 'o' + i, x: larguraMono(f.ticker, T(13)) + 10, y: y + 8, tam: 12, classe: 'gf-t2' }, outra));
      y += 20;
      if (f.estado !== 'valor') {
        conteudo.push(h(SemNumero, { key: 's' + i, x: 0, y: y + 8 }, f.texto));
        y += 30;
        return;
      }
      let acumulado = 0;
      f.barra.forEach((p, k) => {
        const x0 = acumulado * largura;
        acumulado = Math.min(1, acumulado + p.fracao);
        const w = acumulado * largura - x0;
        if (!(w > 0)) return;
        const t = textura(p.indice >= comTextura.length ? TEXTURAS.length - 1 : p.indice), grupo = `s${i}-${k}`;
        conteudo.push(h('rect', { key: `b${i}-${k}`, x: x0, y, width: w, height: altBarra, fill: t.fill(ids.padrao), opacity: t.opacity,
          'data-marca': 'tipo', 'data-dica-grupo': grupo }),
        h('rect', { key: `c${i}-${k}`, x: x0, y, width: w, height: altBarra, fill: 'none', stroke: 'var(--cor-texto)', strokeWidth: 1,
          strokeDasharray: f.outra ? '4 3' : undefined }));
        const rotulo = fracao(p.fracao);
        // na versão larga a medida é a do texto normal: o aumento da coluna apertada é pequeno e o rótulo é centrado
        if (w >= larguraTexto(rotulo, largura < 500 ? T(12) : 12) + 8) conteudo.push(h(Texto, { key: `p${i}-${k}`, x: x0 + w / 2, y: y + altBarra + 11, tam: 12,
          ancora: 'middle', classe: 'gf-t2' }, rotulo));
        acertos.push(h(Acerto, { key: `a${i}-${k}`, x: x0, y, largura: w, altura: altBarra, minLargura: 0, dados: dica(grupo, f.ticker, [
          [rotulo, p.tipo + ', da soma das posições'], [reaisEmMilhoes(p.valor), numero(p.posicoes, 0) + (p.posicoes === 1 ? ' posição' : ' posições')],
          f.data ? [f.data, f.outra ? 'data da carteira: outra competência' : 'data da carteira'] : null]) }));
      });
      y += altBarra + 30;
    });
    conteudo.push(...acertos);
    return { altura: Math.ceil(y - 6), conteudo };
  };

  const celula = (f, tipo) => {
    if (f.estado !== 'valor') return f.texto;
    const p = f.partes.find(x => x.tipo === tipo);
    return p && p.posicoes > 0 ? `${fracao(p.fracao)} · ${reaisEmMilhoes(p.valor)} · ${numero(p.posicoes, 0)} ${p.posicoes === 1 ? 'posição' : 'posições'}`
      : 'sem posição deste tipo';
  };
  const linhas = [...tipos.map((tipo, i) => [`${tipo} (${i < comTextura.length ? textura(i).nome : 'em branco, em "Demais tipos"'})`,
    ...fundos.map(f => celula(f, tipo))]),
  ['Data da carteira', ...fundos.map(f => (f.data ? f.data + (f.outra ? ' (outra competência)' : '') : 'sem informe'))]];
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, estreito: true, fonte, nota, cabecalho,
    tabela: h(Tabela, { legenda: titulo + ': % da soma das posições, valor e número de posições', linhas,
      colunas: [{ titulo: 'Tipo de ativo (textura na barra)' }, ...fundos.map(f => ({ titulo: f.ticker }))] }) });
}
