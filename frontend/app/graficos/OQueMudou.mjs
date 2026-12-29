// 3. O que mudou entre dois trimestres: slope dos maiores devedores, com quem entrou, saiu, subiu ou caiu escrito
// em palavra. Quem não está num dos lados não ganha ponto nesse lado (ausência não é zero).
import { h, Acerto, Figura, Tabela, Texto, dica, useIdGrafico } from './figura.mjs';
import { devedoresDaExposicao } from './adaptadores.mjs';
import { afastarRotulos, competencia, encurtar, larguraTexto, linear, passoRedondo, pct, pp } from './base.mjs';

/** Um valor ausente, inválido ou negativo não significa que o devedor saiu.
 * Zero explícito é válido. A seleção dos maiores exige todos os percentuais.
 */
export function contarLacunasPercentual(itens) {
  return (itens ?? []).filter(d => !Number.isFinite(d?.percentualPl) || d.percentualPl < 0).length;
}

/** Validar antes do adaptador, que filtra linhas sem percentual para desenhar outros gráficos. */
export function prepararComparacaoExposicoes(antes, depois) {
  if (!Array.isArray(antes?.devedores) || !Array.isArray(depois?.devedores)) {
    return { estado: 'ausente', lacunas: [], itensA: [], itensD: [], linhas: [] };
  }
  const lacunas = [antes, depois].map(e => ({ competencia: e.competencia,
    quantidade: contarLacunasPercentual(e.devedores) })).filter(l => l.quantidade > 0);
  if (lacunas.length) return { estado: 'incompleta', lacunas, itensA: [], itensD: [], linhas: [] };
  const itensA = devedoresDaExposicao(antes), itensD = devedoresDaExposicao(depois);
  return { estado: 'completa', lacunas: [], itensA, itensD, linhas: compararTrimestres(itensA, itensD) };
}

/**
 * Junta os dois lados pela chave: os `limite` maiores de cada lado, com a classe da mudança. Diferença menor que
 * `empate` p.p. (o arredondamento do relatório, uma casa) é "igual".
 */
export function compararTrimestres(antes, depois, limite = 10, empate = 0.05) {
  if (contarLacunasPercentual(antes) || contarLacunasPercentual(depois)) return [];
  const top = l => [...(l ?? [])].filter(d => d && Number.isFinite(d.percentualPl))
    .sort((a, b) => b.percentualPl - a.percentualPl || String(a.nome).localeCompare(String(b.nome), 'pt-BR'));
  const mapa = l => new Map(top(l).map(d => [d.chave, d]));
  const A = mapa(antes), D = mapa(depois);
  const chaves = new Set([...top(antes).slice(0, limite), ...top(depois).slice(0, limite)].map(d => d.chave));
  return [...chaves].map(chave => {
    const a = A.get(chave) ?? null, d = D.get(chave) ?? null;
    const delta = a && d ? d.percentualPl - a.percentualPl : null;
    const classe = !a ? 'entrou' : !d ? 'saiu' : Math.abs(delta) < empate ? 'igual' : delta > 0 ? 'subiu' : 'caiu';
    return { chave, nome: (d ?? a).nome, antes: a?.percentualPl ?? null, depois: d?.percentualPl ?? null,
      antesMilhoes: a?.valorMilhoes ?? null, depoisMilhoes: d?.valorMilhoes ?? null, delta, classe };
  }).sort((x, y) => (y.depois ?? -1) - (x.depois ?? -1) || (y.antes ?? -1) - (x.antes ?? -1));
}

/**
 * Domínio do eixo do slope: de um valor redondo abaixo do menor a um acima do maior. Linha não é barra; o eixo não
 * começa no zero para os pontos não se amontoarem, e o cabeçalho da figura diz isso.
 */
export function dominioDoSlope(linhas) {
  const valores = linhas.flatMap(l => [l.antes, l.depois]).filter(Number.isFinite);
  const min = Math.min(...valores), max = Math.max(...valores);
  const passo = passoRedondo(max - min || 1, 4);
  return { lo: Math.max(0, Math.floor(min / passo) * passo), hi: Math.ceil(max / passo) * passo || passo };
}

const PALAVRA = { entrou: 'entrou', saiu: 'saiu', subiu: 'subiu', caiu: 'caiu', igual: 'igual' };

/**
 * @param {object} props
 * @param {{competencia: string, itens: Array<{chave, nome, percentualPl, valorMilhoes}>}} props.antes
 * @param {{competencia: string, itens: Array<{chave, nome, percentualPl, valorMilhoes}>}} props.depois
 * @param {number} [props.limite=10] quantos maiores de cada lado entram
 */
export function OQueMudou({ antes, depois, limite = 10, titulo, fonte, nota, mostrarTitulo = true, papeis }) {
  const id = useIdGrafico('mudou');
  const linhas = compararTrimestres(antes?.itens, depois?.itens, limite);
  if (linhas.length === 0) return null;
  const ca = competencia(antes.competencia), cd = competencia(depois.competencia);
  const conta = c => linhas.filter(l => l.classe === c);
  const descricao = `Maiores devedores em ${ca} e ${cd}, em % do PL. `
    + ['entrou', 'saiu', 'subiu', 'caiu'].map(c => {
      const l = conta(c);
      return l.length ? `${PALAVRA[c]}: ${l.map(x => x.classe === 'entrou' ? `${x.nome} (${pct(x.depois, 1)})`
        : x.classe === 'saiu' ? `${x.nome} (${pct(x.antes, 1)})` : `${x.nome} (${pct(x.antes, 1)} → ${pct(x.depois, 1)})`).join(', ')}`
        : `${PALAVRA[c]}: nenhum`;
    }).join('; ') + '.';

  const desenho = (largura) => {
    const compacto = largura < 500;
    const ALT_ROT = compacto ? 17 : 18;
    const topo = 30, alturaPlot = Math.max(260, linhas.length * (ALT_ROT + 6));
    const { lo, hi } = dominioDoSlope(linhas);
    const sy = linear([lo, hi], [topo + alturaPlot, topo]);
    const larguraRotDir = compacto ? 150 : 250;
    const larguraRotEsq = compacto ? 70 : 200;
    const x1 = larguraRotEsq + 12, x2 = largura - larguraRotDir - 12;
    const conteudo = [];
    conteudo.push(h(Texto, { key: 'ca', x: x1, y: 10, tam: 13, peso: 600, ancora: 'middle' }, ca));
    conteudo.push(h(Texto, { key: 'cd', x: x2, y: 10, tam: 13, peso: 600, ancora: 'middle' }, cd));
    [x1, x2].forEach((x, k) => conteudo.push(h('line', { key: 'e' + k, x1: x, x2: x, y1: topo - 6, y2: topo + alturaPlot,
      stroke: 'var(--cor-filete)', strokeWidth: 1 })));
    // sem grade nem ticks: todo ponto tem o valor escrito ao lado

    // rótulos: à esquerda os que existem antes; à direita os que existem depois; afastados sem sobrepor
    const esq = linhas.filter(l => l.antes !== null), dir = linhas.filter(l => l.depois !== null);
    const yEsq = afastarRotulos(esq.map(l => sy(l.antes)), ALT_ROT, topo, topo + alturaPlot);
    const yDir = afastarRotulos(dir.map(l => sy(l.depois)), ALT_ROT, topo, topo + alturaPlot);

    // dica: um grupo por devedor; os alvos são os dois pontos (24 × 24) e os rótulos, por cima de tudo
    const grupo = new Map(linhas.map((l, i) => [l.chave, 'm' + i]));
    const dados = new Map(linhas.map(l => [l.chave, dica(grupo.get(l.chave), l.nome, [
      [l.antes === null ? 'não consta' : pct(l.antes, 1), ca],
      [l.depois === null ? 'não consta' : pct(l.depois, 1), cd],
      l.delta === null ? [PALAVRA[l.classe], ''] : [pp(l.delta), PALAVRA[l.classe]],
    ])]));
    const acertos = [];
    const alvoDoPonto = (l, x, y, k) => acertos.push(h(Acerto, { key: k, x, y, largura: 0, altura: 0, dados: dados.get(l.chave) }));
    const alvoDoRotulo = (l, x, y, largura, k) => acertos.push(h(Acerto, { key: k, x, y: y - ALT_ROT / 2, largura,
      altura: ALT_ROT, minAltura: ALT_ROT, dados: dados.get(l.chave) }));

    for (const l of linhas) {
      const g = grupo.get(l.chave);
      if (l.antes !== null && l.depois !== null) conteudo.push(h('line', { key: 'l' + l.chave, x1, x2, y1: sy(l.antes),
        y2: sy(l.depois), stroke: 'var(--cor-dado-1)', strokeWidth: 2, strokeLinecap: 'round', 'data-marca': l.classe,
        'data-dica-grupo': g }));
      // quem entrou ou saiu: um traço curto do lado que existe, sem ligar a zero
      if (l.antes === null) conteudo.push(h('line', { key: 'se' + l.chave, x1: x2 - 22, x2, y1: sy(l.depois), y2: sy(l.depois),
        stroke: 'var(--cor-dado-2)', strokeWidth: 2, strokeLinecap: 'round', 'data-marca': l.classe, 'data-dica-grupo': g }));
      if (l.depois === null) conteudo.push(h('line', { key: 'ss' + l.chave, x1, x2: x1 + 22, y1: sy(l.antes), y2: sy(l.antes),
        stroke: 'var(--cor-dado-2)', strokeWidth: 2, strokeLinecap: 'round', 'data-marca': l.classe, 'data-dica-grupo': g }));
    }
    const ponto = (x, y, k, cor, l) => h('circle', { key: k, cx: x, cy: y, r: 4, fill: cor, stroke: 'var(--cor-superficie)',
      strokeWidth: 2, 'data-marca': 'ponto', 'data-dica-grupo': grupo.get(l.chave) });
    esq.forEach((l, i) => {
      const y = sy(l.antes), yr = yEsq[i];
      conteudo.push(ponto(x1, y, 'pe' + l.chave, l.depois === null ? 'var(--cor-dado-2)' : 'var(--cor-dado-1)', l));
      alvoDoPonto(l, x1, y, 'ae' + l.chave);
      if (Math.abs(yr - y) > 2) conteudo.push(h('line', { key: 'le' + l.chave, x1: x1 - 6, x2: x1 - 12, y1: y, y2: yr,
        stroke: 'var(--cor-texto-2)', strokeWidth: 1 }));
      const texto = l.classe === 'saiu'
        ? `${encurtar(l.nome, larguraRotEsq - (compacto ? 40 : 90), 12)} ${pct(l.antes, 1)}${compacto ? '' : ' · saiu'}`
        : pct(l.antes, 1);
      conteudo.push(h(Texto, { key: 're' + l.chave, x: x1 - 14, y: yr, tam: 12, ancora: 'end', fixo: compacto && l.classe === 'saiu',
        classe: l.classe === 'saiu' ? undefined : 'gf-t2' }, texto));
      const w = larguraTexto(texto, 12);
      alvoDoRotulo(l, x1 - 14 - w, yr, w, 'are' + l.chave);
    });
    dir.forEach((l, i) => {
      const y = sy(l.depois), yr = yDir[i];
      conteudo.push(ponto(x2, y, 'pd' + l.chave, l.antes === null ? 'var(--cor-dado-2)' : 'var(--cor-dado-1)', l));
      alvoDoPonto(l, x2, y, 'ad' + l.chave);
      if (Math.abs(yr - y) > 2) conteudo.push(h('line', { key: 'ld' + l.chave, x1: x2 + 6, x2: x2 + 12, y1: y, y2: yr,
        stroke: 'var(--cor-texto-2)', strokeWidth: 1 }));
      const sufixo = l.classe === 'entrou' ? ' · entrou' : '';
      const nome = encurtar(l.nome, larguraRotDir - 44 - (sufixo ? 46 : 0), 12);
      const texto = `${pct(l.depois, 1)} ${nome}${sufixo}`;
      conteudo.push(h(Texto, { key: 'rd' + l.chave, x: x2 + 14, y: yr, tam: 12 }, texto));
      alvoDoRotulo(l, x2 + 14, yr, larguraTexto(texto, 12), 'ard' + l.chave);
    });
    let fim = topo + alturaPlot;
    if (compacto && conta('saiu').length) {
      conteudo.push(h(Texto, { key: 'ns', x: 0, y: fim + 16, tam: 12, classe: 'gf-t2' }, 'Nomes à esquerda: saíram da lista.'));
      fim += 14;
    }
    // legenda das duas séries (as duas cores), com a chave em traço como a marca: só quando as duas aparecem
    const comPar = linhas.some(l => l.antes !== null && l.depois !== null);
    const semPar = linhas.some(l => l.antes === null || l.depois === null);
    if (comPar && semPar) {
      const itens = [['var(--cor-dado-1)', 'nos dois trimestres'], ['var(--cor-dado-2)', 'só num deles (entrou ou saiu)']];
      let x = 0, y = fim + 22;
      itens.forEach(([cor, texto], k) => {
        const w = 22 + larguraTexto(texto, 12);
        if (k > 0 && x + w > largura) { x = 0; y += 18; }
        conteudo.push(h('line', { key: 'lg' + k, x1: x, x2: x + 16, y1: y, y2: y, stroke: cor, strokeWidth: 2, strokeLinecap: 'round' }));
        conteudo.push(h(Texto, { key: 'lgt' + k, x: x + 22, y, tam: 12, classe: 'gf-t2' }, texto));
        x += w + 20;
      });
      fim = y + 8;
    }
    // na ordem das linhas (do maior para o menor depois), que é a ordem das setas do teclado
    const ordem = el => Number(el.props.dados['data-dica-grupo'].slice(1));
    conteudo.push(...acertos.sort((a, b) => ordem(a) - ordem(b)));
    return { altura: Math.max(fim + (compacto ? 4 : 0), topo + alturaPlot + (compacto ? 26 : 12)), conteudo };
  };

  const tabela = h(Tabela, { legenda: `${titulo} (% do PL)`, papeis,
    colunas: [{ titulo: 'Devedor' }, { titulo: ca, numero: true }, { titulo: cd, numero: true },
      { titulo: 'Diferença', numero: true }, { titulo: 'Mudança' }],
    linhas: linhas.map(l => [l.nome, l.antes === null ? 'não consta' : pct(l.antes, 1),
      l.depois === null ? 'não consta' : pct(l.depois, 1), l.delta === null ? '–' : pp(l.delta), PALAVRA[l.classe]]) });
  return h(Figura, { id, titulo, mostrarTitulo, descricao, desenho, fonte, tabela,
    cabecalho: `${ca} → ${cd} · % do PL como impresso no Relatório Gerencial · os ${limite} maiores de cada trimestre · eixo de ${pct(dominioDoSlope(linhas).lo, 1)} a ${pct(dominioDoSlope(linhas).hi, 1)}, não começa no zero`,
    nota: [nota, 'Traço curto, sem linha até o outro lado: o devedor está só num dos trimestres (entrou ou saiu); ausência não é desenhada como zero.']
      .filter(Boolean).join(' ') });
}
