// Ficha de FII de papel: valor total declarado em cada informe trimestral importado, uma coluna por data de
// referência, do zero. É a soma das posições que o fundo declarou naquele informe, não o patrimônio líquido, e não
// mede resultado: a carteira muda de tamanho por compra, venda, vencimento e emissão de cotas. Trimestre do
// intervalo sem informe importado fica sem coluna, com faixa hachurada; nada é interpolado. Com uma data só, não há
// gráfico. Quando a data tem mais de uma versão, a coluna é a da maior versão importada.
import { h, Acerto, Figura, Hachura, Tabela, Texto, dica, tamanhoMaximo, useIdGrafico } from '../figura.mjs';
import { arred, casasDoPasso, larguraTexto, linear, numero, reaisEmMilhoes, ticks } from '../base.mjs';
import { dataCurta } from '../../componentes/formato.mjs';

const posicoes = n => numero(n, 0) + (n === 1 ? ' posição' : ' posições');
/** "2026-09-30" → "09/2026" ou, sem espaço, "09/26". */
const rotuloDaData = (data, curto) => data.slice(5, 7) + '/' + (curto ? data.slice(2, 4) : data.slice(0, 4));

/**
 * @param {object} props
 * @param {Array<{dataReferencia: string, informe: object|null, versoes?: number}>} props.pontos pontosDoHistorico()
 *   de componentes/papel/historicoCarteira.mjs, do mais antigo para o mais recente
 */
export function ValorDeclaradoPorData({ pontos, titulo, fonte, nota, mostrarTitulo = true }) {
  const id = useIdGrafico('valordeclarado');
  const lista = pontos ?? [];
  const comInforme = lista.filter(p => p.informe);
  // um ponto só não é série; valor negativo não cabe em coluna que parte do zero
  if (comInforme.length < 2 || comInforme.some(p => !(p.informe.valorTotal >= 0))) return null;
  const comColuna = comInforme.filter(p => p.informe.posicoes > 0 && !p.informe.fonteContestada);
  const vazios = lista.filter(p => !p.informe);
  const semPosicoes = comInforme.filter(p => p.informe.posicoes === 0);
  if (comColuna.length === 0) return null;
  const estado = p => (!p.informe ? 'sem informe importado' : p.informe.fonteContestada ? 'fonte contestada' : p.informe.posicoes === 0 ? 'informe sem posições' : null);
  const descricao = `Valor total declarado por ${comInforme.length} informes trimestrais, de ${dataCurta(lista[0].dataReferencia)} a `
    + `${dataCurta(lista.at(-1).dataReferencia)}: `
    + lista.map(p => `${dataCurta(p.dataReferencia)}, ` + (estado(p) ?? `${reaisEmMilhoes(p.informe.valorTotal)} em ${posicoes(p.informe.posicoes)}`)).join('; ')
    + '. É a soma das posições declaradas em cada informe, não o patrimônio líquido.';

  const desenho = (largura, ids) => {
    const compacto = largura < 500;
    // T12: o maior tamanho com que o texto de 12 aparece nesta versão; as folgas de rótulo são medidas com ele
    const T12 = tamanhoMaximo(12, largura), folga = T12 / 12;
    const topo = compacto ? 26 : 22, altura = compacto ? 130 : 160, base = topo + altura;
    const t = ticks(0, Math.max(...comColuna.map(p => p.informe.valorTotal)) / 1e6, 3);
    const casas = casasDoPasso(t[1] - t[0]);
    const esquerda = Math.max(compacto ? 44 : 54, Math.ceil(Math.max(...t.map(v => larguraTexto(numero(v, casas), T12)))) + 10);
    const sy = linear([0, t.at(-1)], [base, topo]);
    const passo = (largura - esquerda) / lista.length;
    const largCol = Math.min(64, passo * 0.62);
    const conteudo = [h('defs', { key: 'd' }, h(Hachura, { id: ids.padrao + '-h', angulo: 45 }))];
    t.forEach((v, k) => {
      conteudo.push(h('line', { key: 'g' + k, x1: esquerda, x2: largura, y1: arred(sy(v)), y2: arred(sy(v)),
        stroke: k === 0 ? 'var(--cor-texto-2)' : 'var(--cor-filete)', strokeWidth: 1 }));
      conteudo.push(h(Texto, { key: 'y' + k, x: esquerda - 6, y: arred(sy(v)), tam: 12, ancora: 'end', classe: 'gf-t2' }, numero(v, casas)));
    });
    conteudo.push(h(Texto, { key: 'u', x: 0, y: 7, tam: 12, classe: 'gf-t2' }, 'R$ mi'));
    const curto = passo < 66 * folga, salto = passo < 44 * folga ? Math.ceil(44 * folga / passo) : 1;
    const acertos = [];
    lista.forEach((p, i) => {
      const x0 = esquerda + i * passo, cx = x0 + passo / 2, grupo = 'd' + i;
      if (!p.informe || p.informe.fonteContestada) {
        conteudo.push(h('rect', { key: 'l' + i, x: arred(x0 + passo * 0.12), y: topo, width: arred(passo * 0.76), height: altura,
          fill: `url(#${ids.padrao}-h)`, opacity: 0.7, 'data-marca': 'lacuna' }));
      } else if (p.informe.posicoes > 0) {
        const y = sy(p.informe.valorTotal / 1e6);
        conteudo.push(h('rect', { key: 'c' + i, x: arred(cx - largCol / 2), y: arred(y), width: arred(largCol), height: arred(base - y),
          fill: 'var(--cor-dado-1)', 'data-marca': 'informe', 'data-dica-grupo': grupo }));
        if (passo >= 60 * folga) conteudo.push(h(Texto, { key: 'r' + i, x: arred(cx), y: arred(y - 8), tam: 12, ancora: 'middle' },
          numero(p.informe.valorTotal / 1e6, 0)));
      }
      // a última data sempre tem rótulo; as outras, uma sim e outras não quando o espaço aperta
      if ((lista.length - 1 - i) % salto === 0) conteudo.push(h(Texto, { key: 'a' + i, x: arred(cx), y: base + 15, tam: 12, ancora: 'middle', classe: 'gf-t2' },
        rotuloDaData(p.dataReferencia, curto)));
      acertos.push(h(Acerto, { key: 'h' + i, x: x0, y: topo - 12, largura: passo, altura: altura + 34, minLargura: 0,
        dados: dica(grupo, 'Informe de ' + dataCurta(p.dataReferencia), estado(p) ? [[estado(p), !p.informe ? 'nenhum valor é estimado' : p.informe.fonteContestada ? 'comparação suspensa' : 'não prova carteira vazia']]
          : [[reaisEmMilhoes(p.informe.valorTotal), 'valor total declarado'], [posicoes(p.informe.posicoes), 'no informe'],
            ['versão ' + p.informe.versao, (p.versoes ?? 1) > 1 ? 'a maior das ' + p.versoes + ' importadas' : 'única importada']]) }));
    });
    conteudo.push(...acertos);
    return { altura: base + 27, conteudo };
  };

  const notas = [nota,
    vazios.length ? 'Faixa hachurada: trimestre sem informe importado. Nenhum valor é estimado ali.' : null,
    comInforme.some(p => p.informe.fonteContestada) ? 'Faixa hachurada: fonte contestada, sem coluna de valor comparável.' : null,
    semPosicoes.length ? 'Data sem coluna e sem hachura: informe importado sem posições, o que não prova carteira vazia.' : null];
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, estreito: true, fonte, nota: notas.filter(Boolean).join(' ') || null,
    cabecalho: `Informes trimestrais de ${dataCurta(lista[0].dataReferencia)} a ${dataCurta(lista.at(-1).dataReferencia)} · soma das posições declaradas, não é o patrimônio líquido`,
    tabela: h(Tabela, { legenda: titulo,
      colunas: [{ titulo: 'Data de referência' }, { titulo: 'Versão', numero: true }, { titulo: 'Posições declaradas', numero: true },
        { titulo: 'Valor total declarado', unidade: 'R$ mi', numero: true }],
      linhas: lista.map(p => (p.informe
        ? [dataCurta(p.dataReferencia), String(p.informe.versao), numero(p.informe.posicoes, 0),
          p.informe.fonteContestada ? 'fonte contestada' : p.informe.posicoes === 0 ? 'informe sem posições' : numero(p.informe.valorTotal / 1e6, 2)]
        : [dataCurta(p.dataReferencia), 'sem informe', 'sem informe', 'sem informe'])) }) });
}
