// Comparador de FIIs de papel: concentração por posição declarada, lado a lado. Para cada fundo, três barras na mesma
// escala de 0 a 100% da soma das posições do informe trimestral: a maior posição, as 5 maiores e as 10 maiores.
// É concentração por linha do informe, não por devedor. Faixa maior que a carteira aparece como "não se aplica", com
// o motivo; fundo sem informe trimestral aparece com a palavra e sem barra.
import { h, Acerto, Figura, useIdGrafico, Tabela, Texto, dica } from '../figura.mjs';
import { larguraTexto, linear } from '../base.mjs';
import { Codigo, SemNumero, HachuraOutraData, estadoPorExtenso, larguraMono, preenchimento, tamanhoMaximo, textoOutraData } from './CompararBase.mjs';

const CURTO = { 1: 'maior', 5: '5 maiores', 10: '10 maiores' };
const curto = f => CURTO[f.n] ?? f.n + ' maiores';

/**
 * @param {object} props
 * @param {Array<{ticker: string, estado: string, texto: string|null, data: string|null, outra: boolean,
 *   faixas: Array<{n: number, rotulo: string, estado: string, texto: string, motivo: string|null, valor: number|null}>}>} props.itens
 */
export function CompararConcentracao({ titulo, itens, cabecalho, fonte, nota, mostrarTitulo = true }) {
  const id = useIdGrafico('compararconcentracao');
  if (!itens?.length) return null;
  const descricao = `${titulo}. Para cada fundo, a parte da soma das posições que está na maior posição, nas 5 maiores e nas 10 maiores: `
    + itens.map(i => i.ticker + ' ' + (i.estado !== 'valor' ? i.texto
      : i.faixas.map(f => `${curto(f)} ${f.estado === 'valor' ? f.texto : estadoPorExtenso(f)}`).join(', '))
      + (textoOutraData(i) ? ` (${textoOutraData(i)})` : '')).join('; ')
    + '. Concentração por posição declarada, não por devedor.';

  const desenho = (largura, ids) => {
    const compacto = largura < 500;
    const T = tam => tamanhoMaximo(tam, largura);
    // colunas medidas pelo texto no maior tamanho em que ele aparece: o rótulo mais longo e "100,0%"
    const colRotulo = Math.ceil(Math.max(...Object.values(CURTO).map(r => larguraTexto(r, T(12))))) + 12;
    const reserva = Math.ceil(larguraTexto('100,0%', T(13))) + 14;
    const s = linear([0, 1], [colRotulo, largura - reserva]);
    const marcas = compacto ? [0, 0.5, 1] : [0, 0.25, 0.5, 0.75, 1];
    const linha = 22, altBarra = 12, cab = 22, vao = 12;
    const conteudo = [h('defs', { key: 'd' }, h(HachuraOutraData, { padrao: ids.padrao }))];
    const acertos = [], grades = [];
    let y = 2;
    itens.forEach((it, i) => {
      const outra = textoOutraData(it);
      conteudo.push(h(Codigo, { key: 'n' + i, x: 0, y: y + 10 }, it.ticker));
      if (outra) conteudo.push(h(Texto, { key: 'o' + i, x: larguraMono(it.ticker, T(13)) + 10, y: y + 10, tam: 12, classe: 'gf-t2' },
        compacto ? outra : 'carteira de ' + outra));
      y += cab;
      if (it.estado !== 'valor') {
        conteudo.push(h(SemNumero, { key: 's' + i, x: colRotulo, y: y + linha / 2 }, it.texto));
        y += linha + vao;
        return;
      }
      const y0 = y;
      it.faixas.forEach((f, k) => {
        const meio = y + linha / 2, grupo = `c${i}-${k}`;
        conteudo.push(h(Texto, { key: `r${i}-${k}`, x: colRotulo - 8, y: meio + 1, tam: 12, ancora: 'end', classe: 'gf-t2' }, curto(f)));
        if (f.estado === 'valor' && Number.isFinite(f.valor)) {
          const fim = s(Math.min(1, Math.max(0, f.valor)));
          if (fim > s(0)) conteudo.push(h('rect', { key: `b${i}-${k}`, x: s(0), y: meio - altBarra / 2, width: fim - s(0),
            height: altBarra, fill: preenchimento(it, ids.padrao), 'data-marca': 'faixa', 'data-dica-grupo': grupo }));
          conteudo.push(h(Texto, { key: `v${i}-${k}`, x: fim + 6, y: meio + 1, tam: 13 }, f.texto));
        } else conteudo.push(h(SemNumero, { key: `v${i}-${k}`, x: s(0) + 6, y: meio + 1 },
          compacto ? f.texto : estadoPorExtenso(f)));
        acertos.push(h(Acerto, { key: `a${i}-${k}`, x: 0, y, largura, altura: linha, dados: dica(grupo, it.ticker, [
          [f.estado === 'valor' ? f.texto : estadoPorExtenso(f), f.rotulo + ', da soma das posições'],
          it.data ? [it.data, it.outra ? 'data da carteira: outra competência' : 'data da carteira'] : null]) }));
        y += linha;
      });
      grades.push([y0, y]);
      y += vao;
    });
    // linha do zero e marcas curtas da régua de 0 a 100% sob cada fundo: sem grade, que cruzaria os percentuais escritos
    const regua = grades.flatMap(([a, b], g) => marcas.map((m, k) => h('line', { key: `g${g}-${k}`, x1: s(m), x2: s(m), y1: k === 0 ? a : b - 4, y2: b,
      stroke: 'var(--cor-texto)', strokeWidth: 1 })));
    conteudo.splice(1, 0, ...regua);
    if (grades.length) {
      marcas.forEach((m, k) => conteudo.push(h(Texto, { key: 'x' + k, x: s(m), y: y + 4, tam: 12, classe: 'gf-t2',
        ancora: k === 0 ? 'start' : 'middle' }, Math.round(m * 100) + '%')));
      conteudo.push(h(Texto, { key: 'u', x: compacto ? 0 : s(0), y: y + 23, tam: 12, classe: 'gf-t2' }, '% da soma das posições declaradas'));
      y += 32;
    }
    conteudo.push(...acertos);
    return { altura: Math.ceil(y), conteudo };
  };

  const faixas = itens.find(i => i.faixas.length)?.faixas ?? [];
  const linhas = itens.map(i => [i.ticker, ...(i.estado === 'valor' ? i.faixas.map(f => (f.estado === 'valor' ? f.texto : estadoPorExtenso(f)))
    : faixas.map(() => i.texto)), i.data ? i.data + (i.outra ? ' (outra competência)' : '') : 'sem informe']);
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, estreito: true, fonte, nota, cabecalho,
    tabela: h(Tabela, { legenda: titulo, linhas,
      colunas: [{ titulo: 'Fundo' }, ...faixas.map(f => ({ titulo: f.rotulo, numero: true })), { titulo: 'Data da carteira' }] }) });
}
