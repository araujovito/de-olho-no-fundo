// Peças comuns dos gráficos: a figura com duas versões do SVG (larga e compacta, trocadas por container query, sem
// JS), title/desc, a tabela equivalente num <details> e o lugar da linha de fonte. Cores e fontes só por variável
// CSS do design system; nenhum valor fixo de cor aqui.
//
// Dica (valor no hover e no foco): o SVG sai do servidor com tudo marcado em data-atributos, e um único componente
// de cliente (componentes/DicasDosGraficos.jsx → dicas.mjs) mostra a caixa por delegação. Sem JS, o gráfico fica
// como antes: as áreas de acerto são transparentes e a mira nasce com visibility="hidden".
import { createElement as h, Fragment, useId } from 'react';

export { h, Fragment };

/** Larguras de desenho (unidades do viewBox, ≈ px): a compacta cabe em 360 px de tela sem reduzir o texto. */
export const LARGO = 720;
export const COMPACTO = 340;
/** Abaixo disto (largura do contêiner da figura) entra a versão compacta. */
export const PONTO_DE_TROCA = 560;

// Uma regra por figura, repetida em cada uma (o componente não depende do CSS global). Seletores com prefixo gf-.
const CSS = `.gf{container-type:inline-size;margin:0;color:var(--cor-texto);font-family:var(--fonte-sans)}
.gf .gf-c{display:none}
@container (max-width:${PONTO_DE_TROCA - 1}px){.gf .gf-l{display:none}.gf .gf-c{display:block}}
.gf svg{display:block;width:100%;height:auto;overflow:visible}
.gf text{font-family:var(--fonte-sans);font-variant-numeric:tabular-nums lining-nums;fill:var(--cor-texto)}
.gf .gf-t2{fill:var(--cor-texto-2)}
.gf .gf-cab{font-size:var(--tam-13);color:var(--cor-texto-2);margin:0 0 8px;font-variant-numeric:tabular-nums lining-nums}
.gf .gf-tit{font-size:var(--tam-15);font-weight:600;margin:0 0 4px;color:var(--cor-texto)}
.gf details{margin-top:8px;font-size:var(--tam-13)}
.gf summary{cursor:pointer;color:var(--cor-texto-2);min-height:24px}
.gf details .table-wrap{margin-top:8px}
.gf a:focus-visible{outline:2px solid var(--cor-marca);outline-offset:2px}
.gf .gf-nota{font-size:var(--tam-12);color:var(--cor-texto-2);margin:8px 0 0}
@media (forced-colors:active){.gf svg [data-marca]{forced-color-adjust:none}}`;

/**
 * O <svg> que tem dicas: recebe o foco pelo Tab (um ponto de parada por gráfico; as setas andam entre os alvos) e é
 * onde o cliente procura os alvos.
 */
export const ATRIBUTOS_COM_DICA = { tabIndex: 0, 'data-dicas': '' };

/** Lado mínimo da área de acerto de um alvo, em unidades do viewBox (≈ px na versão que está na tela). */
export const ACERTO_MINIMO = 24;

/**
 * Data-atributos de uma dica: o grupo (liga a área de acerto, as marcas que se destacam e a mira), o título (a
 * categoria ou o mês, em segundo plano na caixa) e as linhas [valor, rótulo, cor?]. O valor vem primeiro e em
 * destaque; a cor, só quando a linha é de uma série (o cliente aceita só var(--cor-…)). Os textos já vêm
 * formatados em pt-BR, como no gráfico e na tabela.
 */
export function dica(grupo, titulo, linhas) {
  return { 'data-dica-grupo': grupo, 'data-dica-titulo': titulo,
    'data-dica-linhas': JSON.stringify(linhas.filter(Boolean).map(([valor, rotulo = '', cor]) =>
      cor ? [valor, rotulo, cor] : [valor, rotulo])) };
}

/**
 * Área de acerto transparente de um alvo, por cima das marcas. Cresce em volta do centro até o mínimo de 24 nas
 * duas direções; `minLargura` menor serve onde crescer cobriria o vizinho (segmento de barra empilhada, coluna de
 * mês, que já ladrilham o gráfico inteiro).
 */
export function Acerto({ x, y, largura, altura, dados, minLargura = ACERTO_MINIMO, minAltura = ACERTO_MINIMO }) {
  const w = Math.max(largura, minLargura), a = Math.max(altura, minAltura);
  return h('rect', { className: 'gf-alvo', x: x - (w - largura) / 2, y: y - (a - altura) / 2, width: w, height: a,
    fill: 'none', pointerEvents: 'all', ...dados });
}

/** Propriedades de um elemento da mira (fio, ponto): invisível até o grupo ficar ativo, e sem roubar o ponteiro. */
export function mira(grupo) {
  return { className: 'gf-mira', visibility: 'hidden', pointerEvents: 'none', 'data-dica-grupo': grupo };
}

/** Id estável e válido em url(#…) a partir do useId do React. */
export function useIdGrafico(prefixo) {
  return prefixo + '-' + useId().replace(/[^a-zA-Z0-9_-]/g, '');
}

/**
 * Figura: título opcional, cabeçalho (competência, versão), as duas versões do SVG, nota, tabela equivalente e a
 * linha de fonte (o nó que o cargo de Páginas passa, ex.: <LinhaDeFonte …/>).
 *
 * desenho(largura, ids) → { altura, conteudo } desenha uma versão; ids.titulo e ids.desc já estão no <svg>.
 */
export function Figura({ id, titulo, mostrarTitulo = true, cabecalho, descricao, desenho, tabela, nota, fonte,
  compacto = true, rotuloTabela = 'Ver os números em tabela' }) {
  const versoes = compacto ? [['l', LARGO], ['c', COMPACTO]] : [['l', LARGO]];
  return h('figure', { className: 'gf', 'data-grafico': id.split('-')[0] },
    h('style', null, CSS),
    mostrarTitulo && titulo ? h('p', { className: 'gf-tit' }, titulo) : null,
    cabecalho ? h('p', { className: 'gf-cab' }, cabecalho) : null,
    versoes.map(([sufixo, largura]) => {
      const ids = { titulo: `${id}-${sufixo}-t`, desc: `${id}-${sufixo}-d`, padrao: `${id}-${sufixo}` };
      const { altura, conteudo } = desenho(largura, ids);
      return h('svg', {
        key: sufixo, className: compacto ? 'gf-' + sufixo : undefined, viewBox: `0 0 ${largura} ${altura}`,
        width: largura, height: altura, role: 'img', 'aria-labelledby': ids.titulo + ' ' + ids.desc,
        xmlns: 'http://www.w3.org/2000/svg', ...ATRIBUTOS_COM_DICA,
      },
      h('title', { id: ids.titulo }, titulo),
      h('desc', { id: ids.desc }, descricao),
      conteudo);
    }),
    nota ? h('p', { className: 'gf-nota' }, nota) : null,
    tabela ? h('details', null, h('summary', null, rotuloTabela), h('div', { className: 'gf-tab' }, tabela)) : null,
    fonte ?? null);
}

/**
 * Tabela equivalente, com a mesma marcação do TabelaDados do design system (componentes/TabelaDados.jsx): região
 * rolável com rótulo e foco por teclado, caption, th com scope, primeira coluna fixa e números com a classe "numero"
 * (à direita, algarismos tabulares). O estilo vem do site.css. Não importa o componente porque ele é JSX e os
 * gráficos são .mjs, para rodarem em node:test sem transpilar.
 *
 * colunas: [{ titulo, numero?, unidade? }]; linhas: listas de células (a primeira é o cabeçalho da linha).
 * papeis: role explícito em tabela, grupos, linhas e células e o título da coluna em data-rotulo, para quem a transforma
 * em blocos no celular (a direção Z): o Safari tira o papel de tabela de quem perde display:table, e o CSS põe o
 * rótulo na própria célula. Sem papeis, a marcação é a de sempre.
 */
export function Tabela({ legenda, colunas, linhas, papeis = false }) {
  const p = papeis ? { tabela: 'table', grupo: 'rowgroup', linha: 'row', col: 'columnheader', lin: 'rowheader', cel: 'cell' } : {};
  return h('div', { className: 'table-wrap', tabIndex: 0, role: 'region', 'aria-label': legenda },
    h('table', { className: 'densa', role: p.tabela },
      h('caption', null, legenda),
      h('thead', { role: p.grupo }, h('tr', { role: p.linha }, colunas.map((c, i) => h('th', { key: i, scope: 'col', role: p.col,
        className: [i === 0 ? 'fixa' : null, c.numero ? 'numero' : null].filter(Boolean).join(' ') || undefined },
      c.titulo, c.unidade ? h(Fragment, null, ' ', h('span', { className: 'unidade-inline' }, `(${c.unidade})`)) : null)))),
      h('tbody', { role: p.grupo }, linhas.map((l, r) => h('tr', { key: r, role: p.linha }, l.map((cel, i) => i === 0
        ? h('th', { key: i, scope: 'row', className: 'fixa', role: p.lin }, cel)
        : h('td', { key: i, className: colunas[i]?.numero ? 'numero' : undefined, role: p.cel,
          'data-rotulo': papeis ? colunas[i]?.titulo : undefined }, cel)))))));
}

/**
 * Hachura (textura, não cor) a 45° ou 135°, traço na cor de texto secundária sobre um fundo de dado. Usada para o
 * que não foi detalhado e para confiança média/baixa.
 */
export function Hachura({ id, angulo = 45, fundo = 'var(--cor-dado-fundo)', traco = 'var(--cor-texto-2)', passo = 6,
  espessura = 1.25 }) {
  return h('pattern', { id, patternUnits: 'userSpaceOnUse', width: passo, height: passo,
    patternTransform: `rotate(${angulo})` },
  h('rect', { width: passo, height: passo, fill: fundo }),
  h('line', { x1: 0, y1: 0, x2: 0, y2: passo, stroke: traco, strokeWidth: espessura }));
}

/**
 * Texto do SVG em variável de tamanho do design system. --gf-tam-N é o token do gráfico: sem ele, vale o tamanho da
 * página (--tam-N); a direção Z sobe o gráfico um degrau sem mexer no resto da página. `fixo` ignora o token, para o
 * rótulo cortado em espaço apertado: ele foi medido no tamanho da página e precisa ficar nele.
 */
export function Texto({ x, y, tam = 12, peso, ancora, classe, base = 'middle', halo, fill, fixo = false, children, ...resto }) {
  const estilo = { fontSize: fixo ? `var(--tam-${tam})` : `var(--gf-tam-${tam}, var(--tam-${tam}))` };
  if (fill) estilo.fill = fill; // no style, porque a regra .gf text da figura venceria o atributo
  if (peso) estilo.fontWeight = peso;
  if (halo) Object.assign(estilo, { paintOrder: 'stroke', stroke: halo, strokeWidth: 3, strokeLinejoin: 'round' });
  return h('text', { x, y, textAnchor: ancora, dominantBaseline: base, className: classe, style: estilo, ...resto },
    children);
}

/**
 * Barra horizontal com a ponta de dados arredondada (4 px) e a base reta, crescendo do zero. Largura ≤ 0 não
 * desenha nada (zero é zero, não uma barra mínima).
 */
export function caminhoBarra(x, y, largura, altura, raio = 4) {
  if (!(largura > 0)) return null;
  const r = Math.min(raio, largura, altura / 2);
  const x1 = x + largura;
  return `M${x} ${y}H${x1 - r}Q${x1} ${y} ${x1} ${y + r}V${y + altura - r}Q${x1} ${y + altura} ${x1 - r} ${y + altura}H${x}Z`;
}

/** Coluna vertical com a ponta de cima arredondada e a base reta. */
export function caminhoColuna(x, base, largura, altura, raio = 4) {
  if (!(altura > 0)) return null;
  const r = Math.min(raio, altura, largura / 2);
  const y = base - altura;
  return `M${x} ${base}V${y + r}Q${x} ${y} ${x + r} ${y}H${x + largura - r}Q${x + largura} ${y} ${x + largura} ${y + r}V${base}Z`;
}
