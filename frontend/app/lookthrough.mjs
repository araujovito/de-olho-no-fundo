// Look-through como a API serve (docs/lookthrough.md, "Persistência e API"). Nada é recalculado para exibição:
// valores e %PL são os da resposta; as contas daqui só ordenam, agrupam e conferem. Emissor declarado nunca vira
// devedor: o rótulo diz o que a CDA declara.
import { competencia, competenciaValida, idDocumento, linkDocumento, linkPagina } from './devedores.mjs';

const duas = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

/** Reais da API (até 8 casas) em R$ milhões com duas casas: 1645126021.13 → "1.645,13". */
export function emMilhoes(valor) {
  return Number.isFinite(valor) ? duas.format(valor / 1e6) : '–';
}

/** %PL que a API já calcula (duas casas): 26.29 → "26,29%". */
export function pct(valor) {
  return Number.isFinite(valor) ? duas.format(valor) + '%' : '–';
}

export function cnpjFormatado(cnpj) {
  if (typeof cnpj !== 'string' || !/^\d{14}$/.test(cnpj)) return cnpj ?? '';
  return cnpj.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, '$1.$2.$3/$4-$5');
}

/** Resumo mínimo para a tela não mostrar número sem fonte nem uma soma que não feche. */
export function resumoValido(r) {
  return !!r && competenciaValida(r.competencia) && Number.isFinite(r.patrimonioLiquido)
    && ['direta', 'indiretaDetalhada', 'indiretaNaoDetalhada'].every(c => Number.isFinite(r[c]?.valor)
      && Array.isArray(r[c]?.fonte?.documentos));
}

const PARTES = [
  ['direta', 'Direta', 'Posições da própria CDA do RURA11, exceto cotas de outros fundos'],
  ['indiretaDetalhada', 'Indireta detalhada', 'Carteira dos fundos investidos, na proporção do RURA11 (valor da cota ÷ PL do investido)'],
  ['indiretaNaoDetalhada', 'Indireta não detalhada', 'Cotas ou parcelas que não puderam ser abertas, com o motivo'],
];

/** As três parcelas que somam o PL, na ordem da tela, com a fonte de cada uma. */
export function partesDoResumo(r) {
  return PARTES.map(([campo, nome, texto]) => ({ campo, nome, texto, valor: r[campo]?.valor ?? null,
    percentualDoPl: r[campo]?.percentualDoPl ?? null, documentos: r[campo]?.fonte?.documentos ?? [],
    coletadoEm: r[campo]?.fonte?.coletadoEmAte ?? null }));
}

/** Soma das partes conferida aqui também, ao centavo: a tela diz "igual ao PL" só se as duas contas concordam. */
export function somaConfere(r) {
  if (!resumoValido(r)) return false;
  const soma = PARTES.reduce((s, [c]) => s + r[c].valor, 0);
  return r.somaIgualAoPl === true && Math.abs(soma - r.patrimonioLiquido) < 0.01;
}

/**
 * Linhas da tabela de emissores: uma por emissor declarado e, logo abaixo, uma por fundo investido de onde vem a
 * indireta. A soma das linhas de fundo é conferida com a indireta do emissor.
 */
export function linhasDeEmissores(resposta) {
  const linhas = [];
  for (const e of resposta?.emissores ?? []) {
    if (!e || !Number.isFinite(e.total)) continue;
    const via = (e.indiretaPorFundo ?? []).filter(f => f && Number.isFinite(f.valor));
    const somaVia = via.reduce((s, f) => s + f.valor, 0);
    linhas.push({ tipo: 'emissor', chave: e.emissorDeclaradoCnpj, nome: e.emissorDeclaradoNome || 'Nome não declarado',
      cnpj: e.emissorDeclaradoCnpj, direta: e.direta, indireta: e.indireta, total: e.total,
      percentualDoPl: e.percentualDoPl, documentos: e.fonte?.documentos ?? [],
      viaConfere: via.length === 0 ? e.indireta === 0 : Math.abs(somaVia - e.indireta) < 0.01 });
    for (const f of via) linhas.push({ tipo: 'via', chave: e.emissorDeclaradoCnpj + ':' + f.cnpjFundo,
      nome: f.nomeFundo || 'Fundo CNPJ ' + cnpjFormatado(f.cnpjFundo), cnpj: f.cnpjFundo, indireta: f.valor });
  }
  return linhas;
}

/** "RURA11 → Itaúba (LISTA_ATIV/COTAS[3]) → …": o caminho de cotas até o fundo da parcela. */
export function descreverCaminho(caminho, nomes = {}) {
  if (!Array.isArray(caminho) || caminho.length === 0) return 'Na própria CDA do RURA11';
  return caminho.map(p => (nomes[p.investido] ?? 'CNPJ ' + cnpjFormatado(p.investido))).join(' → ');
}

/** Parcelas do não detalhado, maior primeiro, com os links de origem (CDA onde está o nó e CDA do investido). */
export function linhasNaoDetalhadas(resposta) {
  return [...(resposta?.parcelas ?? [])].filter(p => p && Number.isFinite(p.valor))
    .sort((a, b) => b.valor - a.valor || a.ordem - b.ordem)
    .map(p => ({ ...p, linkOrigem: linkDocumento(p.documentoId), linkInvestido: linkDocumento(p.documentoInvestidoId),
      fundo: p.nomeFundo || (p.cnpjFundo ? 'CNPJ ' + cnpjFormatado(p.cnpjFundo) : 'Fundo não identificado') }));
}

const motivosCurtos = {
  PL_INCOERENTE: 'PL do investido incoerente',
  CARTEIRA_NAO_DIVULGADA: 'Sem CDA na competência',
  NAO_COLETADO: 'CDA não coletada',
  CDA_ILEGIVEL: 'CDA ilegível',
  POSICOES_RESTRITAS: 'Posições restritas, agregadas',
  CICLO: 'Ciclo entre fundos',
  LIMITE_DE_NIVEIS: 'Abaixo do último nível',
  ITEM_NAO_CLASSIFICADO: 'Posição não classificada',
  DIFERENCA_SALDO_PL: 'Diferença entre PL e posições',
};

/** Rótulo curto do motivo para a tabela; a descrição inteira da API fica no resumo por motivo. */
export function motivoCurto(motivo, descricao) {
  return motivosCurtos[motivo] ?? descricao ?? String(motivo ?? 'Motivo não informado');
}

const reaisDoDetalhe = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

/**
 * O detalhe vem do cálculo com valores em reais no formato da máquina ("152333764.44"). Só esses números (ponto e
 * duas casas) são reescritos em pt-BR, com o prefixo R$; o texto e os percentuais ("29.9%") ficam como vieram.
 */
export function detalheLegivel(texto) {
  if (typeof texto !== 'string' || !texto) return '–';
  return texto.replace(/(?<![\w./])(-?\d+)\.(\d{2})\b(?![\d.%])/g, (_, inteiro, dec) =>
    'R$ ' + reaisDoDetalhe.format(Number(inteiro + '.' + dec)));
}

/** Soma do não detalhado por motivo, para conferir com o resumo (a API agrupa do mesmo jeito). */
export function totalPorMotivo(linhas) {
  const mapa = new Map();
  for (const l of linhas) mapa.set(l.motivo, (mapa.get(l.motivo) ?? 0) + l.valor);
  return mapa;
}

const situacoes = {
  ABERTO: 'Aberto: a carteira do veículo entra na indireta detalhada',
  AUSENTE_NA_CARTEIRA: 'Ausente da CDA do RURA11 nesta competência',
  PL_INCOERENTE: 'Não detalhado: o PL do veículo não sustenta a divisão',
  CARTEIRA_NAO_DIVULGADA: 'Não detalhado: o veículo não tem CDA na competência',
  POSICOES_RESTRITAS: 'Não detalhado: posições com restrição na CDA',
};

export function situacaoDoVeiculo(s) {
  return situacoes[s] ?? (s ? 'Não detalhado: ' + String(s).toLowerCase().replaceAll('_', ' ') : 'Não informada');
}

/** Evidências de uma ligação de recuperação com o link do documento na página citada, quando há documento. */
export function evidencias(ligacao) {
  return (ligacao?.evidencias ?? []).map(e => ({ ...e,
    link: idDocumento(e.documentoId) ? linkPagina({ documentoId: e.documentoId, pagina: e.pagina }) : null,
    onde: [idDocumento(e.documentoId) ? 'documento ' + e.documentoId : null,
      Number.isSafeInteger(e.pagina) ? 'p. ' + e.pagina : null].filter(Boolean).join(', ') || 'sem documento (cadastro)' }));
}

/** Competências publicadas, a mais recente primeiro; a pedida vale só se estiver na lista. */
export function escolherCompetencia(lista, pedida) {
  const meses = (Array.isArray(lista) ? lista : []).map(c => c?.competencia).filter(competenciaValida)
    .sort((a, b) => b.localeCompare(a));
  return { meses, selecionada: meses.includes(pedida) ? pedida : meses[0] ?? null };
}

/**
 * Exposição por devedor que soma direta e indireta (endpoint futuro `lookthrough/{AAAA-MM}/devedores`). Enquanto o
 * backend não o serve, a API responde 404 e a seção não aparece. Aqui só se aceita uma lista com nome e valor de
 * cada devedor; qualquer outra forma é tratada como ausente, sem preencher nada.
 */
export function devedoresLookThroughValidos(r) {
  return !!r && Array.isArray(r.devedores) && r.devedores.length > 0
    && r.devedores.every(d => d && typeof d.nome === 'string' && Number.isFinite(d.total ?? d.valor));
}

export { competencia };
