// 6. Quanto de cada Fiagro é rastreável até o devedor: small multiples, um painel por fundo, mesma escala (0 a
// 100% do PL) e mesmas competências. Coluna = % do PL rastreável; a parte de crédito embaixo, a de cotas em cima.
import { h, Acerto, Figura, Tabela, Texto, caminhoColuna, dica, useIdGrafico } from './figura.mjs';
import { competencia, competenciaCurta, linear, numero, pct } from './base.mjs';

const SEM_NUMERO = { LEITURA_RECUSADA: 'leitura recusada', DOCUMENTO_AUSENTE: 'sem documento', AUSENTE: 'sem número' };

/** Células por fundo, na ordem das competências; sem número fica null (a coluna não é desenhada). */
export function porFundo(fundos, competencias) {
  return (fundos ?? []).map(f => ({
    ...f,
    celulas: (competencias ?? []).map(c => {
      const cel = (c.fundos ?? []).find(x => x.ticker === f.ticker) ?? null;
      const total = Number.isFinite(cel?.percentualDoPl) ? cel.percentualDoPl : null;
      const credito = Number.isFinite(cel?.percentualCreditoDoPl) ? cel.percentualCreditoDoPl : null;
      return { competencia: c.competencia, comparavel: c.comparavel, total, credito,
        cotas: total !== null && credito !== null ? Math.max(0, total - credito) : null,
        situacao: cel?.situacao ?? 'AUSENTE', motivo: cel?.motivo ?? null };
    }),
  }));
}

/**
 * @param {object} props
 * @param {Array<{ticker: string, nome?: string, gestora?: string}>} props.fundos como /api/comparador/rastreabilidade
 * @param {Array<{competencia: string, comparavel: boolean, fundos: Array<{ticker, percentualDoPl, percentualCreditoDoPl,
 *   situacao, motivo}>}>} props.competencias idem
 */
export function ComparadorRastreabilidade({ fundos, competencias, titulo, fonte, nota, mostrarTitulo = true, papeis }) {
  const id = useIdGrafico('comparador');
  const comps = [...(competencias ?? [])].sort((a, b) => a.competencia.localeCompare(b.competencia));
  const paineis = porFundo(fundos, comps);
  if (paineis.length === 0 || comps.length === 0) return null;
  const descricao = `% do PL rastreável até o devedor, por fundo e competência, na mesma escala de 0% a 100%: `
    + paineis.map(p => `${p.ticker}: ` + p.celulas.map(c => `${competencia(c.competencia)} ${c.total === null ? 'sem número'
      : `${pct(c.total)} (crédito ${c.credito === null ? 'não informado' : pct(c.credito)})`}`).join(', ')).join('; ') + '.';
  const semDivisao = paineis.some(p => p.celulas.some(c => c.total !== null && c.credito === null));

  const desenho = (largura) => {
    const compacto = largura < 500;
    const porLinha = compacto ? 1 : paineis.length;
    const vao = 24;
    const larguraPainel = (largura - vao * (porLinha - 1)) / porLinha;
    const alturaPlot = compacto ? 120 : 160;
    const cab = 40, rodape = 36;
    const alturaPainel = cab + alturaPlot + rodape;
    const conteudo = [];
    const acertos = [];
    // legenda única para os painéis; o segundo item cabe nos 340 da versão compacta
    conteudo.push(h('rect', { key: 'l1', x: 0, y: 4, width: 12, height: 12, rx: 2, fill: 'var(--cor-dado-1)' }));
    conteudo.push(h(Texto, { key: 'l1t', x: 18, y: 10, tam: 12 }, 'crédito com devedor'));
    conteudo.push(h('rect', { key: 'l2', x: 144, y: 4, width: 12, height: 12, rx: 2, fill: 'var(--cor-dado-2)' }));
    conteudo.push(h(Texto, { key: 'l2t', x: 162, y: 10, tam: 12 }, 'cotas de FIDC/Fiagro com nome'));
    const y0 = 30;
    // margem do eixo: "100%" mede ~33 px em IBM Plex Sans a 12 px (larguraTexto estima 28, o % é mais largo que a
    // média), mais o recuo de 4 px. Com 30 o rótulo do primeiro painel passava da borda do desenho.
    const eixo = 40;
    paineis.forEach((p, k) => {
      const px = (k % porLinha) * (larguraPainel + vao);
      const py = y0 + Math.floor(k / porLinha) * (alturaPainel + 12);
      const base = py + cab + alturaPlot;
      const sy = linear([0, 100], [base, py + cab]);
      const esquerda = px + eixo;
      const sx = i => esquerda + (i + 0.5) * ((larguraPainel - eixo) / comps.length);
      const larguraColuna = Math.min(24, ((larguraPainel - eixo) / comps.length) * 0.55);
      // com colunas estreitas o rótulo vai sem casa decimal (a tabela tem duas casas)
      const apertado = (larguraPainel - eixo) / comps.length < 46;
      conteudo.push(h(Texto, { key: 'tt' + k, x: px, y: py + 10, tam: 15, peso: 600 }, p.ticker));
      if (p.gestora) conteudo.push(h(Texto, { key: 'tg' + k, x: px + 64, y: py + 10, tam: 12, classe: 'gf-t2' }, p.gestora));
      [0, 50, 100].forEach(v => {
        conteudo.push(h('line', { key: `g${k}-${v}`, x1: esquerda, x2: px + larguraPainel, y1: sy(v), y2: sy(v),
          stroke: v === 0 ? 'var(--cor-texto-2)' : 'var(--cor-filete)', strokeWidth: 1 }));
        conteudo.push(h(Texto, { key: `gt${k}-${v}`, x: esquerda - 4, y: sy(v), tam: 12, ancora: 'end', classe: 'gf-t2' }, v + '%'));
      });
      const passo = (larguraPainel - eixo) / comps.length;
      p.celulas.forEach((c, i) => {
        const x = sx(i) - larguraColuna / 2;
        const grupo = `c${k}-${i}`;
        // alvo: a faixa inteira da competência no painel, do topo ao rótulo do mês (as faixas ladrilham o painel)
        acertos.push(h(Acerto, { key: `a${k}-${i}`, x: sx(i) - passo / 2, y: py + cab, largura: passo, altura: alturaPlot + 30,
          minLargura: 0, dados: dica(grupo, `${p.ticker} · ${competencia(c.competencia)}`, c.total === null
            ? [[SEM_NUMERO[c.situacao] ?? 'sem número', c.motivo ?? '']]
            : c.credito === null
              ? [[pct(c.total), 'rastreável até o devedor'], ['não informado', 'divisão entre crédito e cotas']]
              : [[pct(c.total), 'rastreável até o devedor'], [pct(c.credito), 'crédito com devedor', 'var(--cor-dado-1)'],
                [pct(c.cotas), 'cotas de FIDC/Fiagro com nome', 'var(--cor-dado-2)']]) }));
        const [mes, ano] = competenciaCurta(c.competencia).split('/');
        conteudo.push(h(Texto, { key: `x${k}-${i}`, x: sx(i), y: base + 12, tam: 12, ancora: 'middle', classe: 'gf-t2' }, mes));
        if (i === 0 || p.celulas[i - 1].competencia.slice(0, 4) !== c.competencia.slice(0, 4))
          conteudo.push(h(Texto, { key: `a${k}-${i}`, x: sx(i), y: base + 27, tam: 12, ancora: 'middle', classe: 'gf-t2' }, ano));
        if (c.total === null) {
          // falta escrita em pé, para caber na coluna; o motivo inteiro está na tabela
          const texto = SEM_NUMERO[c.situacao] ?? 'sem número';
          conteudo.push(h(Texto, { key: `s${k}-${i}`, x: sx(i), y: base - 6, tam: 12, ancora: 'start', classe: 'gf-t2', base: 'central',
            transform: `rotate(-90 ${sx(i)} ${base - 6})` }, texto));
          return;
        }
        const hTot = sy(0) - sy(c.total);
        if (c.credito === null) {
          // sem o número do crédito a divisão é desconhecida: só o contorno do total, sem pintar crédito como zero
          const dTot = caminhoColuna(x, base, larguraColuna, hTot, 4);
          if (dTot) conteudo.push(h('path', { key: `n${k}-${i}`, d: dTot, fill: 'none', stroke: 'var(--cor-texto-2)',
            strokeWidth: 1.5, strokeDasharray: '4 3', 'data-marca': 'sem-divisao', 'data-dica-grupo': grupo }));
          conteudo.push(h(Texto, { key: `v${k}-${i}`, x: sx(i), y: sy(c.total) - 9, tam: 12, peso: 600, ancora: 'middle' },
            numero(c.total, apertado ? 0 : 1) + '%'));
          return;
        }
        const hCred = sy(0) - sy(c.credito);
        const dCred = caminhoColuna(x, base, larguraColuna, hCred, c.cotas > 0 ? 0 : 4);
        if (dCred) conteudo.push(h('path', { key: `c${k}-${i}`, d: dCred, fill: 'var(--cor-dado-1)', 'data-marca': 'credito',
          'data-dica-grupo': grupo }));
        if (c.cotas > 0) {
          const dCot = caminhoColuna(x, base - hCred - 2, larguraColuna, hTot - hCred - 2);
          if (dCot) conteudo.push(h('path', { key: `q${k}-${i}`, d: dCot, fill: 'var(--cor-dado-2)', 'data-marca': 'cotas',
            'data-dica-grupo': grupo }));
        }
        conteudo.push(h(Texto, { key: `v${k}-${i}`, x: sx(i), y: sy(c.total) - 9, tam: 12, peso: 600, ancora: 'middle' },
          numero(c.total, apertado ? 0 : 1) + '%'));
      });
    });
    conteudo.push(...acertos);
    const linhasDePaineis = Math.ceil(paineis.length / porLinha);
    return { altura: Math.ceil(y0 + linhasDePaineis * (alturaPainel + 12)), conteudo };
  };

  const linhas = paineis.flatMap(p => p.celulas.map(c => [`${p.ticker} · ${competencia(c.competencia)}`,
    c.total === null ? '–' : pct(c.total), c.credito === null ? '–' : pct(c.credito),
    c.cotas === null ? '–' : pct(c.cotas), c.comparavel ? 'sim' : 'não',
    c.total === null ? (c.motivo ?? c.situacao) : '–']));
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, fonte,
    cabecalho: `${comps.map(c => competenciaCurta(c.competencia)).join(', ')} · mesma escala nos ${paineis.length} painéis · CDA e Relatório Gerencial ativos de cada fundo`,
    nota: [nota, 'Cotas = rastreável total menos crédito. Sem preço de bolsa, rentabilidade ou retorno.',
      semDivisao ? 'Coluna só com contorno tracejado: total rastreável sem a divisão entre crédito e cotas (crédito não informado).' : null]
      .filter(Boolean).join(' '),
    tabela: h(Tabela, { legenda: `${titulo} (% do PL)`, linhas, papeis,
      colunas: [{ titulo: 'Fundo e competência' }, { titulo: 'Rastreável', numero: true }, { titulo: 'Crédito', numero: true },
        { titulo: 'Cotas', numero: true }, { titulo: 'Comparável' }, { titulo: 'Motivo sem número' }] }) });
}
