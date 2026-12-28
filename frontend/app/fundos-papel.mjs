// Catálogo piloto: identidade explícita, não inferida pelo ticker/ISIN. Ausência não vira zero.
const PILOTOS = Object.freeze([
  Object.freeze({ ticker: 'HCTR11', cnpjClasse: '30248180000196' }),
  Object.freeze({ ticker: 'IRIM11', cnpjClasse: '41076564000195' }),
  Object.freeze({ ticker: 'KNCR11', cnpjClasse: '16706958000132' }),
  Object.freeze({ ticker: 'KNSC11', cnpjClasse: '35864448000138' }),
  Object.freeze({ ticker: 'KNUQ11', cnpjClasse: '42754362000118' }),
  Object.freeze({ ticker: 'MCCI11', cnpjClasse: '23648935000184' }),
  Object.freeze({ ticker: 'MXRF11', cnpjClasse: '97521225000125' }),
  Object.freeze({ ticker: 'PCIP11', cnpjClasse: '28729197000113' }),
  Object.freeze({ ticker: 'RECR11', cnpjClasse: '28152272000126' }),
]);
export const FUNDOS_PAPEL = PILOTOS;
export const fundoPapel = ticker => PILOTOS.find(f => f.ticker === ticker);
export const paginaFundoPapel = ticker => '/fundos-papel/' + ticker;
export function fonteCvm(url) {
  try {
    const u = new URL(url);
    return u.protocol === 'https:' && u.hostname === 'dados.cvm.gov.br' && !u.username && !u.password ? u.href : null;
  } catch { return null; }
}
const validoData = v => typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v);
const fonteValida = (v, dia) => v && validoData(v[dia]) && Number.isInteger(v.versao) && v.versao > 0
  && fonteCvm(v.fonteUrl) && /^[0-9a-f]{64}$/i.test(v.arquivoSha256 ?? '');
function resumoValido(item, piloto) {
  return item && piloto && item.ticker === piloto.ticker && item.cnpjClasse === piloto.cnpjClasse
    && (item.mensal === null || fonteValida(item.mensal, 'competencia'))
    && (item.trimestral === null || fonteValida(item.trimestral, 'dataReferencia'));
}

/** Rejeita identidade, versão ou fonte inesperada. Retorna catálogo conhecido sem números quando a API falha. */
export function catalogoPapel(resposta) {
  if (resposta?.modo !== 'api') return { modo: resposta?.modo ?? 'erro', itens: PILOTOS };
  const itens = resposta.dados;
  if (!Array.isArray(itens) || itens.length !== PILOTOS.length
      || new Set(itens.map(i => i?.ticker)).size !== PILOTOS.length
      || itens.some(i => !resumoValido(i, fundoPapel(i?.ticker)))) return { modo: 'erro', itens: PILOTOS };
  return { modo: 'api', itens: PILOTOS.map(f => itens.find(i => i.ticker === f.ticker)) };
}

export function fichaPapel(ticker, resposta) {
  const piloto = fundoPapel(ticker);
  if (!piloto) return { modo: 'ausente', ficha: null };
  if (resposta?.modo !== 'api') return { modo: resposta?.modo ?? 'erro', ficha: piloto };
  const f = resposta.dados;
  if (!resumoValido(f, piloto) || !Array.isArray(f.ativos)
      || f.ativos.length !== (f.trimestral?.posicoes ?? 0)
      || new Set(f.ativos.map(a => a?.ordem)).size !== f.ativos.length
      || f.ativos.some(a => !a || !Number.isSafeInteger(a.ordem) || a.ordem < 1 || !Number.isFinite(a.valor)))
    return { modo: 'erro', ficha: piloto };
  return { modo: 'api', ficha: f };
}

export function filtrarFundosPapel(itens, busca) {
  const q = String(busca ?? '').trim().normalize('NFD').replace(/\p{Diacritic}/gu, '').toUpperCase();
  return itens.filter(f => [f.ticker, f.nome, f.cnpjClasse].some(v =>
    typeof v === 'string' && v.normalize('NFD').replace(/\p{Diacritic}/gu, '').toUpperCase().includes(q)));
}

export function tipoCredito(tipo) {
  return ['CRI/CRA', 'CRI', 'CRA'].includes(tipo);
}
export function resumoPosicoes(ativos) {
  const credito = ativos.filter(a => tipoCredito(a.tipo));
  const semCodigo = credito.filter(a => !a.codigoTitulo);
  return { credito: credito.length, semCodigo: semCodigo.length,
    valorCredito: credito.reduce((s, a) => s + a.valor, 0),
    valorSemCodigo: semCodigo.reduce((s, a) => s + a.valor, 0) };
}


/** O recorte afeta apenas linhas exibidas; não altera totais da carteira e não identifica devedores. */
export function filtrarPosicoesPapel(ativos, { busca = '', recorte = 'todos', ordem = 'declarada' } = {}) {
  const normal = v => String(v ?? '').normalize('NFD').replace(/\p{Diacritic}/gu, '').toUpperCase();
  const q = normal(busca.trim());
  const filtrados = ativos.filter(a => {
    if (recorte === 'credito' && !tipoCredito(a.tipo)) return false;
    if (recorte === 'sem-codigo' && (!tipoCredito(a.tipo) || a.codigoTitulo)) return false;
    return !q || [a.codigoTitulo, a.codigoAcao, a.emissor, a.cnpjEmissor, a.cnpjEmissorInformado,
      a.nomeAtivo].some(v => normal(v).includes(q));
  });
  if (ordem === 'valor') filtrados.sort((a, b) => b.valor - a.valor || a.ordem - b.ordem);
  return filtrados;
}
