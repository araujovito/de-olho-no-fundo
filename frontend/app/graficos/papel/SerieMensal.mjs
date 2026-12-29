// Ficha de FII de papel: um número do informe mensal, mês a mês (patrimônio líquido ou cotistas; uma figura para cada,
// nunca eixo duplo). Mês sem informe quebra a linha e ganha faixa hachurada: nada é interpolado. Ponto isolado entre
// duas lacunas aparece como ponto. O eixo vertical pode não começar no zero, e o cabeçalho da figura diz quando.
// Depende do endpoint de série mensal, que a API ainda não serve: a página só desenha com ao menos dois meses.
import { h, Acerto, Figura, Tabela, Hachura, Texto, dica, mira, tamanhoMaximo, useIdGrafico } from '../figura.mjs';
import { arred, caminhoLinha, casasDoPasso, competencia, competenciaCurta, lacunas, larguraTexto, linear, numero, passoRedondo,
  reaisEmMilhoes, trechos } from '../base.mjs';
import { valorDoMes } from '../../fundos-papel/ficha.mjs';

const FORMATOS = {
  reais: { eixo: 'R$ mi', escala: 1e6, valor: v => reaisEmMilhoes(v), celula: v => numero(v / 1e6, 2), coluna: { titulo: 'Valor', unidade: 'R$ mi' } },
  contagem: { eixo: null, escala: 1, valor: v => numero(v, 0), celula: v => numero(v, 0), coluna: { titulo: 'Quantidade' } },
};

/** Domínio "redondo" que contém os valores, sem forçar o zero: [d0, d1, passo]. */
export function dominioDaSerie(valores) {
  const min = Math.min(...valores), max = Math.max(...valores);
  const passo = passoRedondo(max - min || Math.abs(max) || 1, 3);
  const d0 = Math.max(min >= 0 ? 0 : -Infinity, Math.floor(min / passo) * passo);
  const d1 = Math.max(d0 + passo, Math.ceil(max / passo) * passo);
  return [d0, d1, passo];
}

/**
 * @param {object} props
 * @param {Array<{mes: string, ponto: object|null}>} props.meses mesesDaSerie() de fundos-papel/ficha.mjs
 * @param {string} props.campo campo do ponto (ex.: 'patrimonioLiquido', 'numeroCotistas')
 * @param {'reais'|'contagem'} props.formato
 * @param {string} props.rotulo nome da grandeza para a dica e a tabela ("patrimônio líquido")
 */
export function SerieMensal({ meses, campo, formato = 'reais', rotulo, titulo, fonte, nota, mostrarTitulo = true }) {
  const id = useIdGrafico('seriemensal');
  const f = FORMATOS[formato] ?? FORMATOS.reais;
  const serie = (meses ?? []).map(m => ({ ...m, valor: valorDoMes(m, campo) }));
  const comValor = serie.filter(m => m.valor !== null);
  if (comValor.length < 2) return null; // um ponto só não é série
  const n = serie.length;
  const buracos = lacunas(serie);
  const [d0, d1, passo] = dominioDaSerie(comValor.map(m => m.valor / f.escala));
  const primeiro = comValor[0], ultimo = comValor.at(-1);
  const textoLacunas = buracos.map(b => competencia(serie[b.de].mes) + (b.ate > b.de ? ' a ' + competencia(serie[b.ate].mes) : '')).join(', ');
  const descricao = `${rotulo[0].toUpperCase() + rotulo.slice(1)} de ${competencia(serie[0].mes)} a ${competencia(serie.at(-1).mes)}: `
    + `${f.valor(primeiro.valor)} em ${competencia(primeiro.mes)} e ${f.valor(ultimo.valor)} em ${competencia(ultimo.mes)}. `
    + (buracos.length ? `Meses sem informe na série: ${textoLacunas}; a linha é interrompida neles.` : 'Nenhum mês sem informe no intervalo.');

  const desenho = (largura, ids) => {
    const compacto = largura < 500;
    // T12: o maior tamanho com que o texto de 12 aparece nesta versão; as folgas de rótulo são medidas com ele
    const T12 = tamanhoMaximo(12, largura), folga = T12 / 12;
    const casas = casasDoPasso(passo);
    const marcas = [];
    for (let v = d0; v <= d1 + passo / 1e6; v += passo) marcas.push(numero(v, casas));
    const esquerda = Math.max(compacto ? 44 : 54, Math.ceil(Math.max(...marcas.map(m => larguraTexto(m, T12)))) + 10);
    const direita = 10, topo = compacto ? 26 : 22, altura = compacto ? 130 : 170, base = topo + altura;
    const sx = linear([0, Math.max(1, n - 1)], [esquerda, largura - direita]);
    const sy = linear([d0, d1], [base, topo]);
    const conteudo = [h('defs', { key: 'd' }, h(Hachura, { id: ids.padrao + '-h', angulo: 45 }))];
    for (let v = d0, k = 0; v <= d1 + passo / 1e6; v += passo, k++) {
      conteudo.push(h('line', { key: 'g' + k, x1: esquerda, x2: largura - direita, y1: arred(sy(v)), y2: arred(sy(v)),
        stroke: k === 0 ? 'var(--cor-texto-2)' : 'var(--cor-filete)', strokeWidth: 1 }));
      conteudo.push(h(Texto, { key: 'y' + k, x: esquerda - 6, y: arred(sy(v)), tam: 12, ancora: 'end', classe: 'gf-t2' }, numero(v, casas)));
    }
    if (f.eixo) conteudo.push(h(Texto, { key: 'u', x: 0, y: 7, tam: 12, classe: 'gf-t2' }, f.eixo));
    const meioPasso = (sx(1) - sx(0)) / 2;
    buracos.forEach((b, k) => conteudo.push(h('rect', { key: 'l' + k, x: arred(sx(b.de) - meioPasso), y: topo,
      width: arred(sx(b.ate) - sx(b.de) + 2 * meioPasso), height: altura, fill: `url(#${ids.padrao}-h)`, opacity: 0.7, 'data-marca': 'lacuna' })));
    const y = m => sy(m.valor / f.escala);
    trechos(serie).forEach((t, k) => {
      if (t.length > 1) conteudo.push(h('path', { key: 't' + k, d: caminhoLinha(t.map(p => [sx(p.indice), y(p)])), fill: 'none',
        stroke: 'var(--cor-dado-1)', strokeWidth: 2, strokeLinejoin: 'round', 'data-marca': 'serie' }));
      else conteudo.push(h('circle', { key: 't' + k, cx: arred(sx(t[0].indice)), cy: arred(y(t[0])), r: 3, fill: 'var(--cor-dado-1)', 'data-marca': 'serie' }));
    });
    // rótulos diretos nas pontas; o do último fica acima do ponto
    conteudo.push(h('circle', { key: 'pu', cx: arred(sx(n - 1 - [...serie].reverse().findIndex(m => m.valor !== null))), cy: arred(y(ultimo)), r: 3.5,
      fill: 'var(--cor-dado-1)', stroke: 'var(--cor-superficie)', strokeWidth: 1.5 }));
    conteudo.push(h(Texto, { key: 'ru', x: largura - direita, y: Math.max(8, arred(y(ultimo) - 12)), tam: 12, ancora: 'end', peso: 600,
      halo: 'var(--cor-superficie)' }, f.valor(ultimo.valor)));
    // eixo do tempo: primeiro e último mês; janeiros no meio quando há espaço
    const rotulos = new Map([[0, 'start'], [n - 1, 'end']]);
    const minimo = (compacto ? 64 : 76) * folga;
    serie.forEach((m, i) => { if (m.mes.endsWith('-01') && sx(i) - sx(0) > minimo && sx(n - 1) - sx(i) > minimo
      && [...rotulos.keys()].every(j => Math.abs(sx(j) - sx(i)) > minimo)) rotulos.set(i, 'middle'); });
    for (const [i, ancora] of rotulos) {
      conteudo.push(h('line', { key: 'm' + i, x1: arred(sx(i)), x2: arred(sx(i)), y1: base, y2: base + 5, stroke: 'var(--cor-texto-2)', strokeWidth: 1 }));
      conteudo.push(h(Texto, { key: 'x' + i, x: arred(sx(i)), y: base + 17, tam: 12, ancora, classe: 'gf-t2' }, competenciaCurta(serie[i].mes)));
    }
    serie.forEach((m, i) => {
      const grupo = 'm' + i;
      conteudo.push(h('line', { key: 'f' + i, x1: arred(sx(i)), x2: arred(sx(i)), y1: topo, y2: base, stroke: 'var(--cor-texto-2)', strokeWidth: 1, ...mira(grupo) }));
      if (m.valor !== null) conteudo.push(h('circle', { key: 'o' + i, cx: arred(sx(i)), cy: arred(y(m)), r: 4, fill: 'var(--cor-dado-1)',
        stroke: 'var(--cor-superficie)', strokeWidth: 1.5, ...mira(grupo) }));
      conteudo.push(h(Acerto, { key: 'a' + i, x: sx(i) - meioPasso, y: topo - 10, largura: 2 * meioPasso, altura: altura + 32, minLargura: 0,
        dados: dica(grupo, competencia(m.mes), m.valor !== null
          ? [[f.valor(m.valor), rotulo], m.ponto?.versao ? ['versão ' + m.ponto.versao, 'do informe mensal'] : null]
          : [[m.ponto ? 'não divulgado' : 'sem informe', m.ponto ? rotulo + ' neste informe' : 'neste mês da série']]) }));
    });
    return { altura: base + 29, conteudo };
  };

  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, estreito: true, fonte,
    nota: [nota, buracos.length ? 'Faixa hachurada: mês sem informe na série. A linha não é interpolada.' : null].filter(Boolean).join(' ') || null,
    cabecalho: `Informe mensal, ${competencia(serie[0].mes)} a ${competencia(serie.at(-1).mes)}` + (d0 > 0 ? ' · o eixo vertical não começa no zero' : ''),
    tabela: h(Tabela, { legenda: titulo,
      colunas: [{ titulo: 'Competência' }, { ...f.coluna, numero: true }, { titulo: 'Versão do informe', numero: true }],
      linhas: serie.map(m => [competencia(m.mes), m.valor !== null ? f.celula(m.valor) : m.ponto ? 'não divulgado' : 'sem informe', m.ponto?.versao ? String(m.ponto.versao) : 'sem informe']) }) });
}
