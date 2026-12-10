// 7. PL e cota patrimonial mês a mês, de fev/2022 em diante, em dois painéis com o mesmo eixo de tempo (nunca eixo
// duplo). A troca do informe FII para o informe Fiagro é anotada; cada regime é um traço próprio, mês sem informe é
// lacuna e cota declarada incoerente fica fora do desenho (está na tabela, como veio).
import { h, Acerto, Figura, Tabela, Hachura, Texto, dica, mira, useIdGrafico } from './figura.mjs';
import { caminhoLinha, casasDoPasso, competencia, competenciaCurta, linear, milhoes, numero, passoRedondo, reais,
  ticks, trechos, lacunas, proximoMes, larguraTexto } from './base.mjs';

const REGIMES = { FII: 'informe mensal FII', FIAGRO: 'informe mensal Fiagro' };

/**
 * Um item por mês contínuo do início ao fim, com o ponto de cada regime (FII, FIAGRO). Mês ausente da resposta ou
 * marcado LACUNA fica sem ponto. Cota com cotaCoerente === false não entra no desenho (valorCota = null) e é marcada.
 */
export function mesesDaSerie(resposta) {
  const lista = [...(resposta?.serie ?? [])].filter(m => m && typeof m.competencia === 'string')
    .sort((a, b) => a.competencia.localeCompare(b.competencia));
  if (lista.length === 0) return [];
  const porMes = new Map(lista.map(m => [m.competencia, m]));
  const saida = [];
  for (let c = lista[0].competencia; c <= lista.at(-1).competencia && saida.length < 600; c = proximoMes(c)) {
    const m = porMes.get(c);
    const pontos = m?.situacao === 'LACUNA' ? [] : (m?.pontos ?? []);
    const ponto = r => pontos.find(p => p.regime === r) ?? null;
    const item = { competencia: c, situacao: m?.situacao ?? 'LACUNA', regimes: {} };
    for (const r of Object.keys(REGIMES)) {
      const p = ponto(r);
      item.regimes[r] = p ? {
        pl: Number.isFinite(p.patrimonioLiquido) ? p.patrimonioLiquido : null,
        cota: p.cotaCoerente === false || !Number.isFinite(p.valorPatrimonialCota) ? null : p.valorPatrimonialCota,
        cotaDeclarada: p.valorPatrimonialCota, cotaIncoerente: p.cotaCoerente === false, cotistas: p.numeroCotistas,
        fonteUrl: p.fonteUrl, entrega: p.dataEntrega,
      } : null;
    }
    saida.push(item);
  }
  return saida;
}

/** Primeira competência em que o regime aparece (a troca FII → Fiagro). */
export function inicioDoRegime(meses, regime) {
  return meses.find(m => m.regimes[regime])?.competencia ?? null;
}

/**
 * @param {object} props
 * @param {object} props.serie resposta de /api/fundos/rura11/serie-longa (serie[].pontos[] com regime, PL, cota)
 */
export function SerieLonga({ serie, titulo, fonte, nota, mostrarTitulo = true, papeis }) {
  const id = useIdGrafico('serielonga');
  const meses = mesesDaSerie(serie);
  if (meses.length === 0) return null;
  const n = meses.length;
  const troca = inicioDoRegime(meses, 'FIAGRO');
  const incoerentes = meses.filter(m => Object.values(m.regimes).some(r => r?.cotaIncoerente));
  const semInforme = lacunas(meses, m => (Object.values(m.regimes).some(r => r?.pl !== null && r) ? 1 : null));
  const ultimo = [...meses].reverse().find(m => m.regimes.FIAGRO?.pl ?? m.regimes.FII?.pl);
  const rUltimo = ultimo ? (ultimo.regimes.FIAGRO ?? ultimo.regimes.FII) : null;
  const primeiro = meses.find(m => m.regimes.FII?.pl ?? m.regimes.FIAGRO?.pl);
  const rPrimeiro = primeiro ? (primeiro.regimes.FII ?? primeiro.regimes.FIAGRO) : null;
  const descricao = `PL e cota patrimonial do RURA11 de ${competencia(meses[0].competencia)} a ${competencia(meses.at(-1).competencia)}. `
    + (rPrimeiro ? `PL de ${milhoes(rPrimeiro.pl / 1e6)} em ${competencia(primeiro.competencia)}` : '')
    + (rUltimo ? ` e ${milhoes(rUltimo.pl / 1e6)} em ${competencia(ultimo.competencia)}; cota de ${reais(rUltimo.cota)} no último mês. ` : '. ')
    + (troca ? `Até ${competencia(meses[meses.findIndex(m => m.competencia === troca) - 1]?.competencia)} os números vêm do informe FII; a partir de ${competencia(troca)}, do informe Fiagro. ` : '')
    + (semInforme.length ? `Meses sem informe: ${semInforme.map(b => competencia(meses[b.de].competencia) + (b.ate > b.de ? ' a ' + competencia(meses[b.ate].competencia) : '')).join(', ')}. ` : 'Nenhum mês sem informe. ')
    + (incoerentes.length ? `Em ${incoerentes.map(m => competencia(m.competencia)).join(', ')} a cota declarada é igual ao PL e fica fora do desenho.` : '');

  const desenho = (largura, ids) => {
    const compacto = largura < 500;
    const esquerda = compacto ? 40 : 48, direita = compacto ? 6 : 12;
    const sx = linear([0, n - 1], [esquerda, largura - direita]);
    const conteudo = [h('defs', { key: 'd' }, h(Hachura, { id: ids.padrao + '-h', angulo: 45 }))];
    let y = 0;
    const plots = []; // { topo, base, sy, valorDe } de cada painel, para a mira cruzar os dois
    const xTroca = troca ? (sx(meses.findIndex(m => m.competencia === troca)) + sx(meses.findIndex(m => m.competencia === troca) - 1)) / 2 : null;

    const painel = ({ chave, rotulo, valorDe, dominio, formatoTick, altura, unidade }) => {
      conteudo.push(h(Texto, { key: 't' + chave, x: 0, y: y + 8, tam: 13, peso: 600 }, rotulo));
      const extra = compacto && unidade ? 18 : 0; // no celular a unidade desce para a linha de baixo do título
      const topo = y + 26 + extra, base = topo + altura;
      const t = dominio;
      const sy = linear([t[0], t.at(-1)], [base, topo]);
      t.forEach((v, k) => {
        conteudo.push(h('line', { key: `g${chave}${k}`, x1: esquerda, x2: largura - direita, y1: sy(v), y2: sy(v),
          stroke: k === 0 && v === 0 ? 'var(--cor-texto-2)' : 'var(--cor-filete)', strokeWidth: 1 }));
        conteudo.push(h(Texto, { key: `gt${chave}${k}`, x: esquerda - 6, y: sy(v), tam: 12, ancora: 'end', classe: 'gf-t2', fixo: compacto },
          formatoTick(v)));
      });
      if (unidade) conteudo.push(h(Texto, { key: 'u' + chave, x: compacto ? 0 : largura - direita, y: compacto ? y + 26 : y + 8, tam: 12,
        ancora: compacto ? 'start' : 'end', classe: 'gf-t2' }, unidade));
      // lacunas de informe e meses de cota incoerente: faixa hachurada com rótulo
      const faixas = lacunas(meses, m => { const v = valorDe(m); return v === null ? null : 1; });
      faixas.forEach((b, k) => {
        const x0 = b.de === 0 ? sx(0) : (sx(b.de) + sx(b.de - 1)) / 2;
        const x1 = b.ate === n - 1 ? sx(n - 1) : (sx(b.ate) + sx(b.ate + 1)) / 2;
        const incoer = meses.slice(b.de, b.ate + 1).every(m => Object.values(m.regimes).some(r => r?.cotaIncoerente));
        const texto = incoer ? 'cota declarada = PL' : 'sem informe';
        conteudo.push(h('rect', { key: `f${chave}${k}`, x: x0, y: topo, width: Math.max(2, x1 - x0), height: altura,
          fill: `url(#${ids.padrao}-h)`, fillOpacity: 0.6, 'data-marca': 'lacuna' }));
        const cabeDepois = x1 + 4 + larguraTexto(texto, 12) <= largura - direita;
        conteudo.push(h(Texto, { key: `ft${chave}${k}`, x: cabeDepois ? x1 + 4 : x0 - 4, y: topo + 10, tam: 12, classe: 'gf-t2',
          ancora: cabeDepois ? 'start' : 'end', halo: 'var(--cor-superficie)' }, texto));
      });
      for (const regime of Object.keys(REGIMES)) {
        trechos(meses, m => { const r = m.regimes[regime]; return r ? valorDe(m, regime) : null; }).forEach((tr, k) => {
          const pts = tr.map(p => [sx(p.indice), sy(p.valor)]);
          conteudo.push(pts.length > 1
            ? h('path', { key: `l${chave}${regime}${k}`, d: caminhoLinha(pts), fill: 'none', stroke: 'var(--cor-dado-1)',
              strokeWidth: 2, strokeLinejoin: 'round', strokeLinecap: 'round', 'data-marca': regime })
            : h('circle', { key: `l${chave}${regime}${k}`, cx: pts[0][0], cy: pts[0][1], r: 2.5, fill: 'var(--cor-dado-1)' }));
        });
      }
      if (xTroca !== null) conteudo.push(h('line', { key: 'tr' + chave, x1: xTroca, x2: xTroca, y1: topo - 4, y2: base,
        stroke: 'var(--cor-texto-2)', strokeWidth: 1 }));
      // valor final rotulado
      const iFim = [...meses.keys()].reverse().find(i => valorDe(meses[i]) !== null);
      if (iFim !== undefined) {
        const v = valorDe(meses[iFim]);
        conteudo.push(h('circle', { key: 'pf' + chave, cx: sx(iFim), cy: sy(v), r: 4, fill: 'var(--cor-dado-1)', stroke: 'var(--cor-superficie)', strokeWidth: 2 }));
      }
      plots.push({ topo, base, sy, valorDe });
      y = base;
      return sy;
    };

    const valorPl = (m, regime) => {
      const r = regime ? m.regimes[regime] : (m.regimes.FIAGRO ?? m.regimes.FII);
      return r?.pl != null ? r.pl / 1e6 : null;
    };
    const valorCota = (m, regime) => {
      const r = regime ? m.regimes[regime] : (m.regimes.FIAGRO ?? m.regimes.FII);
      return r?.cota ?? null;
    };
    const pls = meses.map(m => valorPl(m)).filter(v => v !== null);
    const cotas = meses.map(m => valorCota(m)).filter(v => v !== null);
    const tPl = ticks(0, Math.max(...pls, 1), compacto ? 3 : 4);
    const passoPl = tPl[1] - tPl[0];
    const syPl = painel({ chave: 'pl', rotulo: 'Patrimônio líquido', unidade: 'R$ milhões, eixo a partir de zero',
      valorDe: valorPl, dominio: tPl, formatoTick: v => numero(v, casasDoPasso(passoPl)), altura: compacto ? 130 : 150 });
    const iFimPl = [...meses.keys()].reverse().find(i => valorPl(meses[i]) !== null);
    if (iFimPl !== undefined) conteudo.push(h(Texto, { key: 'fpl', x: sx(iFimPl) - 6, y: syPl(valorPl(meses[iFimPl])) + 16,
      tam: 13, peso: 600, ancora: 'end', halo: 'var(--cor-superficie)' },
    `${milhoes(valorPl(meses[iFimPl]), 1)}${compacto ? '' : ' em ' + competenciaCurta(meses[iFimPl].competencia)}`));
    y += 34;
    if (cotas.length) {
      const min = Math.min(...cotas), max = Math.max(...cotas);
      const passo = passoRedondo(max - min || 0.1, 3);
      const lo = Math.floor(min / passo) * passo, hi = Math.ceil(max / passo) * passo;
      const tC = [];
      for (let v = lo; v <= hi + passo / 1e6; v += passo) tC.push(Number(v.toFixed(6)));
      const syC = painel({ chave: 'cota', rotulo: 'Cota patrimonial (não é preço de bolsa)',
        unidade: `R$ por cota, eixo de ${reais(tC[0])} a ${reais(tC.at(-1))}`,
        valorDe: valorCota, dominio: tC, formatoTick: v => numero(v, Math.max(2, casasDoPasso(passo))), altura: compacto ? 110 : 120 });
      const iFimC = [...meses.keys()].reverse().find(i => valorCota(meses[i]) !== null);
      if (iFimC !== undefined) conteudo.push(h(Texto, { key: 'fc', x: sx(iFimC) - 6, y: syC(valorCota(meses[iFimC])) + 16,
        tam: 13, peso: 600, ancora: 'end', halo: 'var(--cor-superficie)' },
      `${reais(valorCota(meses[iFimC]))}${compacto ? '' : ' em ' + competenciaCurta(meses[iFimC].competencia)}`));
    }
    // eixo do tempo: janeiros
    const baseEixo = y;
    meses.forEach((m, i) => {
      if (m.competencia.slice(5) !== '01' && i !== 0) return;
      // o primeiro mês só ganha rótulo se não encosta no primeiro janeiro
      const jan = meses.findIndex(x => x.competencia.slice(5) === '01');
      if (i === 0 && m.competencia.slice(5) !== '01' && jan > 0 && sx(jan) - sx(0) < 64) return;
      conteudo.push(h('line', { key: 'xt' + i, x1: sx(i), x2: sx(i), y1: baseEixo, y2: baseEixo + 4, stroke: 'var(--cor-texto-2)', strokeWidth: 1 }));
      conteudo.push(h(Texto, { key: 'x' + i, x: sx(i), y: baseEixo + 14, tam: 12, classe: 'gf-t2', ancora: i === 0 ? 'start' : 'middle' },
        i === 0 ? competenciaCurta(m.competencia) : m.competencia.slice(0, 4)));
    });
    y += 30;
    if (xTroca !== null) {
      // anotação da troca de regime, embaixo do eixo, com seta textual
      const ancoraDir = xTroca > largura * 0.6;
      conteudo.push(h('line', { key: 'an', x1: xTroca, x2: xTroca, y1: baseEixo + 20, y2: y, stroke: 'var(--cor-texto-2)', strokeWidth: 1 }));
      conteudo.push(h(Texto, { key: 'at1', x: xTroca + (ancoraDir ? -6 : 6), y: y + 4, tam: 12, ancora: ancoraDir ? 'end' : 'start' },
        `${competenciaCurta(troca)}: informe FII → informe Fiagro`));
      conteudo.push(h(Texto, { key: 'at2', x: xTroca + (ancoraDir ? -6 : 6), y: y + 20, tam: 12, classe: 'gf-t2', ancora: ancoraDir ? 'end' : 'start' },
        compacto ? 'mesma classe, outro formulário da CVM' : 'mesma classe (CNPJ), outro formulário da CVM; o traço recomeça'));
      y += 30;
    }
    // dica: uma faixa por mês do topo do PL ao fim da cota, ladrilhando o eixo de tempo; a mira é um fio em cada painel e
    // o ponto do valor desenhado. A caixa traz PL e cota do mês, com o informe de onde vêm.
    const passo = n > 1 ? sx(1) - sx(0) : largura - esquerda - direita;
    meses.forEach((m, i) => {
      const grupo = 's' + i;
      for (const [k, pl] of plots.entries()) {
        conteudo.push(h('line', { key: `mf${k}-${i}`, x1: sx(i), x2: sx(i), y1: pl.topo, y2: pl.base, stroke: 'var(--cor-texto-2)',
          strokeWidth: 1, ...mira(grupo) }));
        const v = pl.valorDe(m);
        if (v !== null) conteudo.push(h('circle', { key: `mp${k}-${i}`, cx: sx(i), cy: pl.sy(v), r: 4, fill: 'var(--cor-dado-1)',
          stroke: 'var(--cor-superficie)', strokeWidth: 2, ...mira(grupo) }));
      }
      const linhas = Object.entries(m.regimes).filter(([, r]) => r).flatMap(([reg, r]) => [
        [r.pl !== null ? milhoes(r.pl / 1e6) : 'sem PL', `PL, ${REGIMES[reg]}`],
        r.cotaIncoerente ? ['cota declarada = PL', 'fora do desenho; o valor está na tabela']
          : [r.cota !== null ? reais(r.cota) : 'sem cota', 'cota patrimonial'],
      ]);
      conteudo.push(h(Acerto, { key: 'a' + i, x: sx(i) - passo / 2, y: plots[0].topo, largura: passo,
        altura: plots.at(-1).base - plots[0].topo, minLargura: 0,
        dados: dica(grupo, competencia(m.competencia), linhas.length ? linhas : [['sem informe', 'em nenhuma fonte']]) }));
    });
    return { altura: Math.ceil(y), conteudo };
  };

  const tabela = h(Tabela, { legenda: `${titulo} (R$)`, papeis,
    colunas: [{ titulo: 'Mês' }, { titulo: 'Fonte' }, { titulo: 'PL (R$ mi)', numero: true }, { titulo: 'Cota (R$)', numero: true },
      { titulo: 'Cotistas', numero: true }],
    linhas: meses.flatMap(m => {
      const rs = Object.entries(m.regimes).filter(([, r]) => r);
      if (rs.length === 0) return [[competencia(m.competencia), 'sem informe', '–', '–', '–']];
      return rs.map(([reg, r]) => [competencia(m.competencia), REGIMES[reg], numero(r.pl / 1e6, 2),
        r.cotaIncoerente ? `${numero(r.cotaDeclarada, 2)} (declarada = PL, incoerente)` : numero(r.cotaDeclarada, 4),
        Number.isFinite(r.cotistas) ? numero(r.cotistas, 0) : '–']);
    }) });
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, fonte, tabela,
    cabecalho: `${competencia(meses[0].competencia)} a ${competencia(meses.at(-1).competencia)} · ${n} meses · informes mensais da CVM`,
    nota: [nota, 'Dois painéis com o mesmo eixo de tempo, cada um na sua escala; não há eixo duplo. Cota patrimonial é PL ÷ cotas, declarada pelo administrador.']
      .filter(Boolean).join(' ') });
}
