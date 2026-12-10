// 1. Como o PL se divide: painel A em R$ (uma barra por parte, do zero) e painel B em participação (barra 100% por
// competência). As partes vêm prontas da API (/lookthrough/{AAAA-MM}/devedores) e precisam somar o PL.
import { h, Acerto, Figura, Tabela, Hachura, Texto, caminhoBarra, dica, useIdGrafico } from './figura.mjs';
import { barra100, competencia, linear, milhoes, numero, pct, ticks, casasDoPasso, larguraTexto } from './base.mjs';

/** Aparência de cada parte: preenchimento, textura e tinta do rótulo dentro da barra. */
export const ESTILO_DAS_PARTES = {
  // tinta: texto dentro do segmento com contraste ≥ 4,5:1 pela WCAG (superfície sobre dado-1 5,26:1; texto sobre
  // dado-2 5,31:1 e sobre o neutro 4,71:1), pelos valores de docs/design/sistema.md. A série 2 (laranja) é a parte
  // indireta que para no emissor; o neutro é o que fica fora do foco da pergunta (direta, sem devedor).
  diretaSemDevedor: { cor: 'var(--cor-neutro)', tinta: 'var(--cor-texto)' },
  diretaPorDevedor: { cor: 'var(--cor-dado-1)', tinta: 'var(--cor-superficie)' },
  indiretaPorDevedor: { cor: 'var(--cor-dado-1)', textura: 'listra', tinta: 'var(--cor-superficie)' },
  indiretaAteEmissor: { cor: 'var(--cor-dado-2)', tinta: 'var(--cor-texto)' },
  naoDetalhada: { cor: 'var(--cor-dado-fundo)', textura: 'hachura', tinta: 'var(--cor-texto)', rotulo: 'não detalhado' },
};

const VAO = 2; // espaço da cor do fundo entre segmentos vizinhos

function preenchimento(chave, ids) {
  const e = ESTILO_DAS_PARTES[chave] ?? { cor: 'var(--cor-neutro)' };
  if (e.textura === 'hachura') return `url(#${ids.padrao}-h)`;
  if (e.textura === 'listra') return `url(#${ids.padrao}-l)`;
  return e.cor;
}

function Padroes({ ids }) {
  return h('defs', null,
    h(Hachura, { id: ids.padrao + '-h', angulo: 45 }),
    h(Hachura, { id: ids.padrao + '-l', angulo: 135, fundo: 'var(--cor-dado-1)', traco: 'var(--cor-superficie)', passo: 5 }));
}

/**
 * @param {object} props
 * @param {Array<{competencia: string, versao?: number, patrimonioLiquido: number,
 *   partes: Array<{chave: string, nome: string, valor: number}>}>} props.competencias valores em R$ (reais), na
 *   ordem em que as barras do painel B aparecem
 * @param {string} [props.destaque] competência do painel A (padrão: a última da lista)
 * @param {string} props.titulo o que o gráfico mostra, sem adjetivo
 * @param {import('react').ReactNode} [props.fonte] linha de fonte (LinhaDeFonte)
 * @param {boolean} [props.painelB=true] false desenha só o painel A (a home, com uma competência só: a barra 100% repetiria
 *   o painel A; a hachura continua nomeada no rótulo "Não detalhada"). Aí o painel A mede em % do PL, a pergunta da
 *   home, e o R$ fica na dica e na tabela: a ponta da barra leva um número só
 * @param {boolean} [props.papeis=false] tabela equivalente com role explícito, para virar blocos no celular (Tabela)
 */
export function DecomposicaoPl({ competencias, destaque, titulo, fonte, nota, mostrarTitulo = true, painelB = true, papeis = false }) {
  const id = useIdGrafico('decomposicao');
  const lista = (competencias ?? []).filter(c => c && Number.isFinite(c.patrimonioLiquido) && Array.isArray(c.partes));
  if (lista.length === 0) return null;
  const a = lista.find(c => c.competencia === destaque) ?? lista.at(-1);
  const linhasB = lista.map(c => ({ ...c, barra: barra100(c.partes, c.patrimonioLiquido, 1) }));
  const barraA = linhasB.find(c => c.competencia === a.competencia).barra;
  const naoFecha = linhasB.filter(c => !c.barra.somaConfere || !c.barra.exibivel);
  const nomeDiferenca = 'Diferença não conciliada';
  const pctDiferenca = c => 100 * (c.barra.diferenca / c.patrimonioLiquido);

  const cabecalho = `Competência ${competencia(a.competencia)}` + (a.versao ? ` · versão ${a.versao} do cálculo` : '')
    + ` · PL ${milhoes(a.patrimonioLiquido / 1e6)}`;
  const descricao = `Patrimônio líquido de ${milhoes(a.patrimonioLiquido / 1e6)} em ${competencia(a.competencia)}, dividido em `
    + barraA.partes.map(p => `${p.nome}: ${milhoes(Number.isFinite(p.valor) ? p.valor / 1e6 : null)} (${pct(p.percentual)})`).join('; ')
    + (barraA.somaConfere ? '. As partes somam exatamente o PL.' : '. As partes não somam o PL.')
    + (painelB && lista.length > 1 ? ` O painel B repete a divisão em % do PL para ${lista.map(c => competencia(c.competencia)).join(', ')}.` : '');

  const desenho = (largura, ids) => {
    const compacto = largura < 500;
    const colNome = compacto ? 0 : 184;
    const fimBarra = largura - (compacto ? 0 : 96);
    const conteudo = [h(Padroes, { key: 'p', ids })];
    const acertos = []; // áreas de acerto, desenhadas por último para ficar por cima das marcas e dos rótulos
    let y = 0;

    // ---------------- painel A: R$ por parte, do zero
    conteudo.push(h(Texto, { key: 'ta', x: 0, y: y + 8, tam: 13, peso: 600 }, `${painelB ? 'A. Em R$ milhões' : 'Em % do PL'} · ${competencia(a.competencia)}`));
    y += 26;
    if (!barraA.exibivel) conteudo.push(h(Texto, { key: 'sem-a', x: 0, y: y + 8, tam: 13 },
      'Composição não desenhada: confira os valores na tabela.'));
    const partesA = barraA.exibivel ? barraA.partes : [];
    const medida = p => (painelB ? p.valor / 1e6 : p.percentual);
    const maxA = Math.max(...partesA.map(medida), 0);
    const tA = ticks(0, maxA, compacto ? 3 : 4);
    const sA = linear([0, tA.at(-1)], [colNome, compacto ? fimBarra - 92 : fimBarra]);
    const passoA = tA[1] - tA[0];
    const linhaA = compacto ? 40 : 28;
    const topoA = y;
    if (barraA.exibivel) tA.forEach((t, k) => conteudo.push(h('line', { key: 'ga' + k, x1: sA(t), x2: sA(t), y1: topoA - 4,
      y2: topoA + (partesA.length || 1) * linhaA, stroke: 'var(--cor-filete)', strokeWidth: 1 })));
    partesA.forEach((p, i) => {
      const yl = topoA + i * linhaA;
      const yb = compacto ? yl + 18 : yl + 5;
      const fim = sA(Math.max(0, medida(p)));
      const valor = painelB ? milhoes(p.valor / 1e6) : pct(p.percentual);
      if (compacto) conteudo.push(h(Texto, { key: 'na' + i, x: 0, y: yl + 8, tam: 13 }, p.nome));
      else conteudo.push(h(Texto, { key: 'na' + i, x: colNome - 12, y: yb + 9, tam: 13, ancora: 'end' }, p.nome));
      const d = caminhoBarra(sA(0), yb, fim - sA(0), 18);
      if (d) conteudo.push(h('path', { key: 'ba' + i, d, fill: preenchimento(p.chave, ids), 'data-marca': p.chave,
        'data-dica-grupo': 'a' + i }));
      acertos.push(h(Acerto, { key: 'aa' + i, x: 0, y: yl, largura, altura: linhaA, dados: dica('a' + i,
        `${p.nome} · ${competencia(a.competencia)}`, [[milhoes(p.valor / 1e6), ''], [pct(p.percentual), 'do PL']]) }));
      conteudo.push(h(Texto, { key: 'va' + i, x: Math.max(fim, sA(0)) + 6, y: yb + 9, tam: 13 }, valor));
    });
    y = topoA + (partesA.length || 1) * linhaA + 4;
    if (barraA.exibivel) tA.forEach((t, k) => conteudo.push(h(Texto, { key: 'xa' + k, x: sA(t), y: y + 8, tam: 12, classe: 'gf-t2',
      ancora: k === 0 ? 'start' : 'middle' }, numero(t, casasDoPasso(passoA)) + (painelB ? '' : '%'))));
    y += 34;
    if (!painelB) return { altura: Math.ceil(y - 12), conteudo: [...conteudo, ...acertos] };

    // ---------------- painel B: % do PL, barra 100% por competência
    conteudo.push(h(Texto, { key: 'tb', x: 0, y: y + 8, tam: 13, peso: 600 }, 'B. Em % do PL por competência'));
    y += 26;
    const colComp = compacto ? 0 : colNome;
    const sB = linear([0, 1], [colComp, largura - (compacto ? 0 : 16)]);
    const altB = 28, linhaB = compacto ? 52 : 40;
    linhasB.forEach((c, r) => {
      const yl = y + r * linhaB;
      const yb = compacto ? yl + 18 : yl + 4;
      const rotulo = competencia(c.competencia) + (c.versao ? ` · v${c.versao}` : '');
      if (compacto) conteudo.push(h(Texto, { key: 'cb' + r, x: 0, y: yl + 8, tam: 13 }, rotulo));
      else conteudo.push(h(Texto, { key: 'cb' + r, x: colComp - 12, y: yb + altB / 2, tam: 13, ancora: 'end' }, rotulo));
      if (!c.barra.exibivel) {
        conteudo.push(h(Texto, { key: 'sem-b' + r, x: colComp, y: yb + altB / 2, tam: 12 },
          'Composição não desenhada; veja a tabela.'));
        return;
      }
      if (c.barra.diferenca !== null) {
        const x = sB(Math.min(1, c.barra.soma / c.patrimonioLiquido));
        conteudo.push(h('rect', { key: 'dif-b' + r, x, y: yb, width: sB(1) - x, height: altB, rx: 2,
          fill: 'none', stroke: 'var(--cor-texto-2)', strokeDasharray: '3 2', 'data-marca': 'diferencaNaoConciliada' }));
      }
      const visiveis = c.barra.partes.filter(p => p.largura > 0);
      visiveis.forEach((p, k) => {
        const x0 = sB(p.x) + (k > 0 ? VAO / 2 : 0);
        const x1 = sB(p.x + p.largura) - (k < visiveis.length - 1 ? VAO / 2 : 0);
        const w = Math.max(0.5, x1 - x0);
        const e = ESTILO_DAS_PARTES[p.chave] ?? {};
        const grupo = `b${r}-${k}`;
        conteudo.push(h('rect', { key: `sb${r}-${k}`, x: x0, y: yb, width: w, height: altB, rx: 2,
          fill: preenchimento(p.chave, ids), 'data-marca': p.chave, 'data-dica-grupo': grupo }));
        // o alvo inclui o vão até o vizinho e não cresce além disso (cobriria o vizinho); a altura é a da linha inteira
        acertos.push(h(Acerto, { key: `ab${r}-${k}`, x: sB(p.x), y: yl, largura: sB(p.x + p.largura) - sB(p.x),
          altura: linhaB, minLargura: 0,
          dados: dica(grupo, `${p.nome} · ${rotulo}`, [[pct(p.percentual), 'do PL'], [milhoes(p.valor / 1e6), '']]) }));
        // rótulo dentro do segmento só se couber com folga; senão a tabela e o painel A carregam o número
        const porcento = pct(p.percentual, 1);
        const longo = e.rotulo ? `${e.rotulo} ${porcento}` : null;
        const texto = longo && larguraTexto(longo, 12) + 12 <= w ? longo
          : larguraTexto(porcento, 12) + 10 <= w ? porcento : null;
        if (texto) conteudo.push(h(Texto, { key: `rb${r}-${k}`, x: x0 + 5, y: yb + altB / 2 + 1, tam: 12, peso: 600,
          halo: e.textura === 'hachura' ? 'var(--cor-superficie)' : undefined,
          fill: e.tinta ?? 'var(--cor-texto)' }, texto));
      });
    });
    y += linhasB.length * linhaB;
    [0, 0.25, 0.5, 0.75, 1].forEach((t, k) => conteudo.push(h(Texto, { key: 'xb' + k, x: sB(t), y: y + 6, tam: 12,
      classe: 'gf-t2', ancora: k === 0 ? 'start' : k === 4 ? 'end' : 'middle' }, numero(t * 100, 0) + '%')));
    y += 18;
    if (linhasB.some(c => c.barra.partes.some(p => p.chave === 'naoDetalhada' && p.largura > 0))) {
      // a hachura tem nome escrito mesmo quando o segmento é estreito demais para o rótulo
      y += 14;
      conteudo.push(h('rect', { key: 'lh', x: colComp, y: y - 7, width: 18, height: 14, rx: 2, fill: `url(#${ids.padrao}-h)` }));
      conteudo.push(h(Texto, { key: 'lht', x: colComp + 24, y, tam: 12, classe: 'gf-t2', fixo: true },
        compacto ? 'hachura: não detalhado (motivo na tabela)' : 'hachura: não detalhado, cota que não pôde ser aberta (o motivo está na tabela da página)'));
      y += 12;
    }
    if (linhasB.some(c => c.barra.exibivel && c.barra.diferenca !== null)) {
      y += 14;
      conteudo.push(h(Texto, { key: 'legenda-diferenca', x: colComp, y, tam: 12, classe: 'gf-t2' },
        'Contorno pontilhado: diferença não conciliada'));
      y += 12;
    }
    return { altura: Math.ceil(y), conteudo: [...conteudo, ...acertos] };
  };

  const colunas = [{ titulo: 'Parte' }, ...lista.flatMap(c => [
    { titulo: `${competencia(c.competencia)} R$ mi`, numero: true }, { titulo: `${competencia(c.competencia)} % do PL`, numero: true }])];
  const chaves = lista[0].partes.map(p => p.chave);
  const linhas = chaves.map(chave => [lista[0].partes.find(p => p.chave === chave).nome,
    ...linhasB.flatMap(c => { const p = c.barra.partes.find(q => q.chave === chave);
      return Number.isFinite(p?.valor) ? [numero(p.valor / 1e6, 2), pct(p.percentual)] : ['–', '–']; })]);
  if (linhasB.some(c => c.barra.diferenca !== null)) {
    linhas.push([nomeDiferenca, ...linhasB.flatMap(c => c.barra.diferenca !== null
      ? [numero(c.barra.diferenca / 1e6, 2), pct(pctDiferenca(c))] : ['–', '–'])]);
  }
  linhas.push([naoFecha.length ? 'Soma das partes informadas' : 'Soma (PL)', ...linhasB.flatMap(c =>
    c.barra.soma === null ? ['–', '–'] : [numero(c.barra.soma / 1e6, 2), pct(c.barra.percentualSomado)])]);

  const avisos = naoFecha.map(c => {
    const quando = `Em ${competencia(c.competencia)}`;
    if (!c.barra.exibivel) return `${quando}, os dados não permitem desenhar a composição sem distorção. Veja a tabela.`;
    return `${quando} as partes somam ${milhoes(c.barra.soma / 1e6)} e o PL é `
      + `${milhoes(c.patrimonioLiquido / 1e6)}. A diferença não foi atribuída a nenhuma categoria.`;
  }).join(' ');
  const notaFinal = [nota, avisos, 'O denominador dos percentuais é sempre o PL declarado.']
    .filter(Boolean).join(' ');

  return h(Figura, { id, titulo, mostrarTitulo, cabecalho, descricao, desenho, fonte, nota: notaFinal,
    tabela: h(Tabela, { legenda: `${titulo} (R$ milhões e % do PL)`, colunas, linhas, papeis }) });
}
