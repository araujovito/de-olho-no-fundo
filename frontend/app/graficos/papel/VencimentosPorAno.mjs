// Ficha de FII de papel: valor das posições por ano de vencimento DECLARADO no informe trimestral. Colunas do zero, um
// ano por coluna, sem pular ano (ano sem vencimento declarado fica sem coluna, só com a linha de base). As posições
// sem data ficam fora do desenho e são contadas à parte pela página: muitos tipos de ativo não têm vencimento, e a
// falta da data não é um prazo desconhecido de crédito.
import { h, Acerto, Figura, Tabela, Texto, dica, tamanhoMaximo, useIdGrafico } from '../figura.mjs';
import { arred, casasDoPasso, larguraTexto, linear, numero, reaisEmMilhoes, ticks } from '../base.mjs';
import { dataCurta } from '../../componentes/formato.mjs';

const pct = fracao => (Number.isFinite(fracao) ? numero(fracao * 100, 1) + '%' : 'não calculado');
const LIMITE_ANOS = 60;

/** Anos contínuos do primeiro ao último vencimento declarado: [{ ano, valor, posicoes, fracao } | { ano, vazio: true }]. */
export function anosContinuos(anos) {
  const lista = (anos ?? []).filter(a => /^\d{4}$/.test(a?.ano ?? '') && Number.isFinite(a.valor));
  if (lista.length === 0) return [];
  const porAno = new Map(lista.map(a => [Number(a.ano), a]));
  const inicio = Math.min(...porAno.keys()), fim = Math.max(...porAno.keys());
  if (fim - inicio >= LIMITE_ANOS) return [...lista].sort((a, b) => a.ano.localeCompare(b.ano));
  const saida = [];
  for (let a = inicio; a <= fim; a++) saida.push(porAno.get(a) ?? { ano: String(a), vazio: true });
  return saida;
}

/**
 * @param {object} props
 * @param {{anos: Array, comData: {valor: number, posicoes: number}, semData: {valor: number, posicoes: number, fracao: number|null}}} props.vencimentos
 *   vencimentosPorAno()
 * @param {string} props.dataReferencia data do informe trimestral (AAAA-MM-DD)
 */
export function VencimentosPorAno({ vencimentos, dataReferencia, titulo, fonte, nota, mostrarTitulo = true }) {
  const id = useIdGrafico('vencimentos');
  const anos = anosContinuos(vencimentos?.anos);
  if (anos.length === 0) return null;
  const comValor = anos.filter(a => !a.vazio);
  const posicoes = n => n + (n === 1 ? ' posição' : ' posições');
  const descricao = `Vencimentos declarados no informe trimestral de ${dataCurta(dataReferencia)}, por ano: `
    + comValor.map(a => `${a.ano}, ${reaisEmMilhoes(a.valor, 1)} em ${posicoes(a.posicoes)}`).join('; ')
    + `. Posições com data: ${posicoes(vencimentos.comData.posicoes)}; sem data declarada: ${posicoes(vencimentos.semData.posicoes)}.`;

  const desenho = largura => {
    const compacto = largura < 500;
    // T12: o maior tamanho com que o texto de 12 aparece nesta versão; as folgas de rótulo são medidas com ele
    const T12 = tamanhoMaximo(12, largura), folga = T12 / 12;
    const topo = compacto ? 26 : 22, altura = compacto ? 130 : 160, base = topo + altura;
    const t = ticks(0, Math.max(...comValor.map(a => a.valor)) / 1e6, 3);
    const casas = casasDoPasso(t[1] - t[0]);
    const esquerda = Math.max(compacto ? 38 : 46, Math.ceil(Math.max(...t.map(v => larguraTexto(numero(v, casas), T12)))) + 10);
    const sy = linear([0, t.at(-1)], [base, topo]);
    const passo = (largura - esquerda) / anos.length;
    const largCol = Math.min(56, passo * 0.68);
    const conteudo = [];
    t.forEach((v, k) => {
      conteudo.push(h('line', { key: 'g' + k, x1: esquerda, x2: largura, y1: arred(sy(v)), y2: arred(sy(v)),
        stroke: k === 0 ? 'var(--cor-texto-2)' : 'var(--cor-filete)', strokeWidth: 1 }));
      conteudo.push(h(Texto, { key: 'y' + k, x: esquerda - 6, y: arred(sy(v)), tam: 12, ancora: 'end', classe: 'gf-t2' }, numero(v, casas)));
    });
    conteudo.push(h(Texto, { key: 'u', x: 0, y: 7, tam: 12, classe: 'gf-t2' }, 'R$ mi'));
    // rótulo do ano: inteiro se couber; senão dois algarismos; com muitos anos, um sim e outro não (o primeiro sempre)
    const curto = passo < 36 * folga, salto = passo < 22 * folga ? Math.ceil(22 * folga / passo) : 1;
    const acertos = [];
    anos.forEach((a, i) => {
      const x0 = esquerda + i * passo, cx = x0 + passo / 2, grupo = 'v' + i;
      if (!a.vazio) {
        const y = sy(a.valor / 1e6);
        conteudo.push(h('rect', { key: 'c' + i, x: arred(cx - largCol / 2), y: arred(y), width: arred(largCol), height: arred(base - y),
          fill: 'var(--cor-dado-1)', 'data-marca': 'ano', 'data-dica-grupo': grupo }));
        if (passo >= 44 * folga) conteudo.push(h(Texto, { key: 'r' + i, x: arred(cx), y: arred(y - 8), tam: 12, ancora: 'middle' }, numero(a.valor / 1e6, 0)));
      }
      if (i % salto === 0) conteudo.push(h(Texto, { key: 'a' + i, x: arred(cx), y: base + 15, tam: 12, ancora: 'middle', classe: 'gf-t2' },
        curto ? '’' + a.ano.slice(2) : a.ano));
      acertos.push(h(Acerto, { key: 'h' + i, x: x0, y: topo - 12, largura: passo, altura: altura + 34, minLargura: 0, dados: dica(grupo, 'Vencimento em ' + a.ano,
        a.vazio ? [['nenhuma posição', 'com vencimento declarado neste ano']]
          : [[reaisEmMilhoes(a.valor), posicoes(a.posicoes)], [pct(a.fracao), 'da soma das posições']]) }));
    });
    conteudo.push(...acertos);
    return { altura: base + 27, conteudo };
  };

  const linhas = comValor.map(a => [a.ano, String(a.posicoes), numero(a.valor / 1e6, 2), pct(a.fracao)]);
  linhas.push(['Sem data declarada', String(vencimentos.semData.posicoes), numero(vencimentos.semData.valor / 1e6, 2), pct(vencimentos.semData.fracao)]);
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, estreito: true, fonte, nota: nota ?? null,
    cabecalho: `Informe trimestral de ${dataCurta(dataReferencia)} · valor declarado das posições com data de vencimento, por ano`,
    tabela: h(Tabela, { legenda: titulo, linhas,
      colunas: [{ titulo: 'Ano de vencimento' }, { titulo: 'Posições', numero: true }, { titulo: 'Valor', unidade: 'R$ mi', numero: true },
        { titulo: '% da soma das posições', numero: true }] }) });
}
