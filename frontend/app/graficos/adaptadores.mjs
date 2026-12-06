// Das respostas da API para as props dos gráficos. Só renomeia, junta e filtra: nenhum valor é estimado, e o que a
// resposta não traz fica null (o gráfico mostra a falta).

/**
 * Nomes curtos das cinco partes de /lookthrough/{AAAA-MM}/devedores, na ordem da barra: primeiro o que chega ao
 * devedor (direta e indireta), depois o que não chega, do que vai mais longe (até o emissor) ao que não foi aberto.
 * Com as cores do design system, a série 1 (azul) e o neutro (cinza) só se encostam se a parte "até o emissor" (série
 * 2, laranja) for zero: o par azul × cinza fica abaixo do piso de distância em visão normal do validador de paleta, e
 * nesse caso o vão de 2 px e o nome no painel A são o que os separa.
 */
export const PARTES_DO_PL = [
  ['diretaPorDevedor', 'Direta, com devedor'],
  ['indiretaPorDevedor', 'Indireta, com devedor'],
  ['indiretaAteEmissor', 'Indireta, só até o emissor'],
  ['diretaSemDevedor', 'Direta, sem devedor'],
  ['naoDetalhada', 'Não detalhada'],
];

/** GET /api/fundos/rura11/lookthrough/{AAAA-MM}/devedores → um item de `competencias` do DecomposicaoPl. */
export function decomposicaoDoLookThrough(r) {
  if (!r || !Number.isFinite(r.patrimonioLiquido)) return null;
  const partes = PARTES_DO_PL.map(([chave, nome]) => ({ chave, nome,
    valor: Number.isFinite(r[chave]?.valor) ? r[chave].valor : null }));
  if (partes.some(p => p.valor === null)) return null;
  return { competencia: r.competencia, versao: r.versao?.versao ?? null, patrimonioLiquido: r.patrimonioLiquido,
    somaIgualAoPl: r.somaIgualAoPl === true, partes };
}

const ORDEM_CONFIANCA = { BAIXA: 0, MEDIA: 1, ALTA: 2 };

/** A confiança mais baixa entre os ativos ligados ao devedor (null se não há ligação). */
export function confiancaMaisBaixa(devedor) {
  let pior = null;
  for (const a of devedor?.ativosNaCda ?? []) {
    if (!(a?.confianca in ORDEM_CONFIANCA)) continue;
    if (pior === null || ORDEM_CONFIANCA[a.confianca] < ORDEM_CONFIANCA[pior]) pior = a.confianca;
  }
  return pior;
}

const TIPOS = {
  VALOR_DIVERGE: 'valor diferente',
  TAXA_DIVERGE: 'taxa diferente',
  PERCENTUAL_INCOERENTE: '%PL ≠ R$ ÷ total',
  LINHAS_SOMADAS: 'várias linhas, uma posição',
  NOME_TROCADO_ENTRE_TRIMESTRES: 'nome trocado',
  PAR_MUDOU_POR_DESEMPATE_HISTORICO: 'par pelo histórico',
};

export function tipoCurto(tipo) {
  return TIPOS[tipo] ?? String(tipo ?? 'divergência').toLowerCase().replaceAll('_', ' ');
}

/**
 * GET /exposicao/{AAAA-MM} (+ GET /divergencias/{AAAA-MM} da mesma competência, opcional) → `itens` do
 * DevedoresMaiores e do OQueMudou. A divergência é a do livro que cita uma linha do relatório do devedor.
 */
export function devedoresDaExposicao(exposicao, livro) {
  const porOrdem = new Map();
  if (livro && livro.competencia === exposicao?.competencia) {
    for (const d of livro.divergencias ?? []) for (const l of d.relatorio?.linhas ?? []) {
      const lista = porOrdem.get(l.ordem) ?? [];
      lista.push(d.tipo);
      porOrdem.set(l.ordem, lista);
    }
  }
  return (exposicao?.devedores ?? []).filter(d => d && Number.isFinite(d.percentualPl)).map(d => {
    const tipos = [...new Set((d.linhas ?? []).flatMap(l => porOrdem.get(l.ordem) ?? []))];
    return { chave: d.chave, nome: d.nome, valorMilhoes: d.valorMilhoes, percentualPl: d.percentualPl,
      divergencia: tipos.length ? tipos.map(tipoCurto).join(', ') : null, confianca: confiancaMaisBaixa(d) };
  });
}

/** GET /lookthrough/{AAAA-MM}/devedores → `itens` do DevedoresMaiores (total direta + indireta, R$ → R$ mi). */
export function devedoresDoLookThrough(r) {
  return (r?.devedores ?? []).filter(d => d && Number.isFinite(d.total) && Number.isFinite(d.percentualDoPl))
    .map(d => ({ chave: d.chave, nome: d.nome, valorMilhoes: d.total / 1e6, percentualPl: d.percentualDoPl,
      divergencia: null, confianca: null }));
}

/**
 * GET /divergencias/{AAAA-MM} → `itens` do gráfico de Divergencias. Só VALOR_DIVERGE tem os dois valores: o do
 * relatório (soma das linhas citadas, R$ mi como impresso) e o da CDA (posição, R$ → R$ mi).
 */
export function divergenciasDeValor(livro) {
  return (livro?.divergencias ?? []).filter(d => d?.tipo === 'VALOR_DIVERGE').map(d => {
    const linhas = d.relatorio?.linhas ?? [];
    const pos = d.cda?.posicao;
    const somaRel = linhas.every(l => Number.isFinite(l.valorMilhoes))
      ? Math.round(linhas.reduce((s, l) => s + l.valorMilhoes, 0) * 10) / 10 : null;
    const paginas = [...new Set(linhas.map(l => l.origem?.pagina).filter(Number.isFinite))];
    return {
      chave: `${d.ordem}`,
      nome: linhas[0]?.devedor ?? 'Devedor não informado',
      tipo: d.tipo,
      relatorio: { valorMilhoes: linhas.length ? somaRel : null,
        fonte: `Relatório Gerencial, doc. ${d.relatorio?.fonte?.documentoId ?? '–'}${paginas.length ? ', p. ' + paginas.join(', ') : ''}`,
        onde: paginas.length ? 'p. ' + paginas.join(', ') : 'página não informada',
        url: d.relatorio?.fonte?.url ?? null },
      cda: { valorMilhoes: Number.isFinite(pos?.valor) ? pos.valor / 1e6 : null,
        fonte: `CDA, doc. ${d.cda?.fonte?.documentoId ?? '–'}, ${pos?.caminhoXml ?? 'nó não informado'}`,
        onde: pos?.caminhoXml ?? 'nó não informado',
        url: d.cda?.fonte?.url ?? null },
    };
  });
}

/**
 * Várias GET /exposicao/{AAAA-MM} (uma por trimestre, em ordem) → para cada chave de devedor, os pontos da sparkline
 * ({competencia, valor}); trimestre em que o devedor não aparece fica null.
 */
export function sparklinesPorDevedor(exposicoes) {
  const lista = (exposicoes ?? []).filter(e => e && typeof e.competencia === 'string')
    .sort((a, b) => a.competencia.localeCompare(b.competencia));
  const chaves = new Set(lista.flatMap(e => (e.devedores ?? []).map(d => d.chave)));
  const mapa = new Map();
  for (const chave of chaves) mapa.set(chave, lista.map(e => {
    const d = (e.devedores ?? []).find(x => x.chave === chave);
    return { competencia: e.competencia, valor: Number.isFinite(d?.percentualPl) ? d.percentualPl : null };
  }));
  return mapa;
}

/** Linha do tempo (GET /devedores/{chave}/linha-do-tempo) → props do LinhaDoTempoDevedor. */
export function linhaDoTempo(r) {
  return { nome: r?.nome ?? 'Devedor', pontos: (r?.pontos ?? []).map(p => ({ competencia: p.competencia,
    situacao: p.situacao, percentualPl: p.percentualPl, valorMilhoes: p.valorMilhoes, motivo: p.motivo ?? null })) };
}
