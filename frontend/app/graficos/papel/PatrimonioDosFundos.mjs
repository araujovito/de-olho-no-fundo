// Patrimônio líquido dos fundos do catálogo de FIIs de papel: barras horizontais do zero, uma por fundo, com o ticker
// e o valor escritos na própria linha (sem legenda). Regras de honestidade do desenho:
// - fundo sem informe mensal, ou com informe sem o patrimônio, aparece na lista com a palavra e SEM barra (nunca zero);
// - cada barra é do informe mensal do seu fundo; quando os meses não são os mesmos, o cabeçalho e a nota dizem isso e
//   o mês vai escrito ao lado de cada valor;
// - a ordem é a recebida (a da lista da página): o gráfico não reclassifica por conta própria.
// Nenhum ticker fixo: serve para qualquer lista que a API passe a servir.
import { h, Acerto, Figura, Tabela, Texto, dica, tamanhoMaximo, useIdGrafico } from '../figura.mjs';
import { arred, competencia, encurtar, larguraTexto, linear, milhoes, numero } from '../base.mjs';

const finito = v => typeof v === 'number' && Number.isFinite(v);
/** Palavra que ocupa o lugar do número quando ele não existe. */
export const palavraDaAusencia = f => (f.contestada ? 'fonte contestada' : f.semInforme ? 'sem informe mensal' : 'patrimônio não divulgado');

/**
 * Meses dos informes das linhas: { datas: distintas (da mais recente para a mais antiga), iguais, semInforme,
 * semValor }. `iguais` só é verdadeiro quando todas as linhas têm valor e são do mesmo mês.
 */
export function mesesDasBarras(fundos) {
  const datas = [...new Set(fundos.map(f => f.competencia).filter(Boolean))].sort().reverse();
  const semInforme = fundos.filter(f => f.semInforme).length;
  const semValor = fundos.filter(f => !f.semInforme && !f.contestada && !finito(f.patrimonioLiquido)).length;
  return { datas, semInforme, semValor, iguais: datas.length === 1 && semInforme === 0 && semValor === 0 && fundos.every(f => !f.contestada) };
}

const plural = (n, um, varios) => `${n} ${n === 1 ? um : varios}`;

/**
 * @param {object} props
 * @param {Array<{ticker: string, nome?: string|null, competencia: string|null, patrimonioLiquido: number|null,
 *   semInforme: boolean}>} props.fundos linhas na ordem da página (patrimônio em reais, como a API serve)
 * @param {number} [props.limite=16] linhas desenhadas; a tabela traz todas
 */
export function PatrimonioDosFundos({ fundos, titulo, fonte, nota, limite = 16, mostrarTitulo = true }) {
  const id = useIdGrafico('patrimonio');
  const todos = fundos ?? [];
  if (!todos.some(f => finito(f.patrimonioLiquido))) return null;
  const lista = todos.slice(0, limite);
  const meses = mesesDasBarras(todos);
  const mesmoMes = meses.datas.length === 1;
  const valor = f => milhoes(f.patrimonioLiquido / 1e6);
  // o mês vai na linha só quando há mais de um: com um mês só, o cabeçalho já diz
  const rotulo = f => (finito(f.patrimonioLiquido) ? valor(f) + (mesmoMes ? '' : ' · ' + competencia(f.competencia)) : palavraDaAusencia(f));
  const descricao = `Patrimônio líquido de ${plural(todos.length, 'fundo', 'fundos')}, cada um no seu informe mensal: `
    + todos.map(f => `${f.ticker} ${finito(f.patrimonioLiquido) ? valor(f) + ' em ' + competencia(f.competencia) : palavraDaAusencia(f)}`).join('; ')
    + '.' + (mesmoMes ? '' : ' Os valores não são todos do mesmo mês.');

  const desenho = largura => {
    const compacto = largura < 500;
    const colTicker = compacto ? 0 : 84;
    const linha = compacto ? 44 : 30;
    const altBarra = compacto ? 10 : 12;
    const maior = Math.max(...lista.map(f => (finito(f.patrimonioLiquido) ? f.patrimonioLiquido : 0)), 0);
    // código e valor em monoespaçada (0,6 em por caractere), medidos no maior tamanho em que o texto aparece
    const mono = texto => String(texto).length * 0.6 * tamanhoMaximo(13, largura);
    const reserva = compacto ? 0 : Math.max(...lista.map(f => Math.max(mono(rotulo(f)), larguraTexto(rotulo(f), 13)))) + 16;
    const s = linear([0, maior || 1], [colTicker, largura - reserva]);
    const topo = 4, base = topo + lista.length * linha;
    const conteudo = [], acertos = [];
    lista.forEach((f, i) => {
      const yl = topo + i * linha;
      const yb = compacto ? yl + 26 : yl + (linha - altBarra) / 2;
      const meio = yb + altBarra / 2;
      const tem = finito(f.patrimonioLiquido);
      const grupo = 'f' + i;
      const fim = tem ? s(Math.max(0, f.patrimonioLiquido)) : s(0);
      if (compacto) {
        conteudo.push(h(Texto, { key: 't' + i, x: 0, y: yl + 12, tam: 13, classe: 'gf-mono' }, f.ticker));
        conteudo.push(h(Texto, { key: 'v' + i, x: largura, y: yl + 12, tam: 13, ancora: 'end', classe: tem ? 'gf-mono' : 'gf-t2' },
          encurtar(rotulo(f), largura - mono(f.ticker) - 12, tamanhoMaximo(13, largura) * 1.12)));
      } else {
        conteudo.push(h(Texto, { key: 't' + i, x: 0, y: meio + 1, tam: 13, classe: 'gf-mono' }, f.ticker));
        conteudo.push(h(Texto, { key: 'v' + i, x: fim + 8, y: meio + 1, tam: 13, classe: tem ? 'gf-mono' : 'gf-t2' }, rotulo(f)));
      }
      // barra de canto reto (boletim impresso), do zero; valor zero ou negativo não desenha barra mínima
      const caminho = tem && fim > s(0) ? `M${arred(s(0))} ${arred(yb)}H${arred(fim)}V${arred(yb + altBarra)}H${arred(s(0))}Z` : null;
      if (caminho) conteudo.push(h('path', { key: 'b' + i, d: caminho, fill: 'var(--cor-dado-1)', 'data-marca': 'patrimonio',
        'data-dica-grupo': grupo }));
      acertos.push(h(Acerto, { key: 'a' + i, x: 0, y: yl, largura, altura: linha, dados: dica(grupo, f.nome ? `${f.ticker} · ${f.nome}` : f.ticker,
        tem ? [[valor(f), 'patrimônio líquido'], [competencia(f.competencia), 'informe mensal']] : [[palavraDaAusencia(f), '']]) }));
    });
    // o zero: um fio na cor do texto, de cima a baixo, de onde todas as barras partem
    conteudo.push(h('line', { key: 'zero', x1: s(0), x2: s(0), y1: topo, y2: base, stroke: 'var(--cor-texto)', strokeWidth: 1 }));
    conteudo.push(...acertos);
    return { altura: base + 6, conteudo };
  };

  const faltas = [
    todos.some(f => f.contestada) ? 'Fonte contestada: comparação suspensa, sem barra de patrimônio.' : null,
    meses.semInforme ? plural(meses.semInforme, 'fundo sem informe mensal importado aparece', 'fundos sem informe mensal importado aparecem') + ' na lista sem barra.' : null,
    meses.semValor ? plural(meses.semValor, 'informe não traz', 'informes não trazem') + ' o patrimônio: o fundo fica na lista, sem barra.' : null,
  ];
  const notaFinal = [
    mesmoMes ? null : 'Os valores não são todos do mesmo mês: o mês de cada informe vai escrito ao lado do valor.',
    ...faltas,
    todos.length > lista.length ? `A figura desenha os ${lista.length} primeiros da lista; a tabela traz os ${todos.length}.` : null,
    nota,
  ].filter(Boolean).join(' ');
  const cabecalho = (mesmoMes ? `Informe mensal de ${competencia(meses.datas[0])}`
    : `Meses diferentes: ${meses.datas.map(d => competencia(d)).reverse().join(', ')}`) + ' · R$ milhões';
  const linhas = todos.map(f => [f.ticker, f.semInforme ? 'sem informe mensal' : competencia(f.competencia),
    finito(f.patrimonioLiquido) ? numero(f.patrimonioLiquido / 1e6, 2) : f.contestada ? 'fonte contestada' : 'não divulgado']);
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, estreito: true, fonte, nota: notaFinal || null, cabecalho,
    tabela: h(Tabela, { legenda: titulo, linhas,
      colunas: [{ titulo: 'Fundo' }, { titulo: 'Mês do informe' }, { titulo: 'Patrimônio líquido', numero: true, unidade: 'R$ mi' }] }) });
}
