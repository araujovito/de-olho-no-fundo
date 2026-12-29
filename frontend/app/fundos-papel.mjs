// Catálogo de FIIs de papel. A lista de fundos vem da API: um fundo novo que a API passe a servir aparece no catálogo,
// na ficha e no comparador sem mudança aqui. O que este arquivo garante é a identidade: ticker e CNPJ bem formados,
// sem repetição, e, para os fundos do cadastro conferido abaixo, o CNPJ que foi conferido nos documentos. Ausência não
// vira zero, e resposta que não passa na conferência não é exibida.
import { cnpjValido } from './minha-lista.mjs';

// Cadastro conferido (docs/expansao-fiis-papel-nove.md): não é a lista do que o site mostra, é a conferência de
// identidade dos fundos já verificados e o que aparece, sem números, quando a API não responde.
const CONFERIDOS = Object.freeze([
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
export const FUNDOS_PAPEL = CONFERIDOS;
// Fora do escopo por decisão documentada (docs/expansao-fiis-papel-nove.md): fundos para investidor qualificado, o
// ticker antigo do PCIP11 (alias histórico, sem ficha própria) e o RURA11, que tem as suas páginas. A API já responde
// 404 para eles; a recusa aqui é a segunda barreira, para uma resposta indevida não virar página.
const FORA_DO_ESCOPO = Object.freeze(['KNIP11', 'KNHY11', 'CVBI11', 'RURA11']);
/** O fundo do cadastro conferido com este ticker, se houver. */
export const fundoPapel = ticker => CONFERIDOS.find(f => f.ticker === ticker);
export const paginaFundoPapel = ticker => '/fundos-papel/' + ticker;
/** Código de negociação no formato da B3 para cotas de fundo: quatro letras e dois algarismos. */
export const tickerValido = t => typeof t === 'string' && /^[A-Z]{4}\d{2}$/.test(t);
/** Ticker da rota: aceita minúsculas, devolve em maiúsculas ou null. */
export function tickerDaRota(valor) {
  const t = String(valor ?? '').toUpperCase();
  return tickerValido(t) ? t : null;
}
export function fonteCvm(url) {
  try {
    const u = new URL(url);
    return u.protocol === 'https:' && u.hostname === 'dados.cvm.gov.br' && !u.username && !u.password ? u.href : null;
  } catch { return null; }
}
const validoData = v => typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v);
const fonteValida = (v, dia) => v && validoData(v[dia]) && Number.isInteger(v.versao) && v.versao > 0
  && fonteCvm(v.fonteUrl) && /^[0-9a-f]{64}$/i.test(v.arquivoSha256 ?? '');
/** Identidade aceitável: formato certo e, se o ticker ou o CNPJ está no cadastro conferido, o par inteiro confere. */
function identidadeValida(item) {
  if (!item || !tickerValido(item.ticker) || !cnpjValido(item.cnpjClasse) || FORA_DO_ESCOPO.includes(item.ticker)) return false;
  const porTicker = fundoPapel(item.ticker), porCnpj = CONFERIDOS.find(f => f.cnpjClasse === item.cnpjClasse);
  return porTicker === porCnpj && (!porTicker || porTicker.cnpjClasse === item.cnpjClasse);
}
function resumoValido(item) {
  return identidadeValida(item)
    && (item.mensal === null || fonteValida(item.mensal, 'competencia'))
    && (item.trimestral === null || fonteValida(item.trimestral, 'dataReferencia'));
}

/**
 * Catálogo servido pela API, na ordem do ticker. Rejeita a resposta inteira se um item tiver identidade, versão ou
 * fonte inesperada, ou se ticker ou CNPJ se repetir: melhor nenhum número do que um número de outro fundo. Quando a
 * API falha, devolve o cadastro conferido, sem números.
 */
export function catalogoPapel(resposta) {
  if (resposta?.modo !== 'api') return { modo: resposta?.modo ?? 'erro', itens: CONFERIDOS };
  const itens = resposta.dados;
  if (!Array.isArray(itens) || itens.some(i => !resumoValido(i))
      || new Set(itens.map(i => i.ticker)).size !== itens.length
      || new Set(itens.map(i => i.cnpjClasse)).size !== itens.length) return { modo: 'erro', itens: CONFERIDOS };
  return { modo: 'api', itens: [...itens].sort((a, b) => a.ticker.localeCompare(b.ticker)) };
}

/**
 * Ficha de um fundo. 'ausente' com ficha nula é "esta página não existe": ticker malformado, fundo que a API não
 * conhece e não está no cadastro conferido, ou fundo fora do cadastro cuja existência não pôde ser confirmada (API
 * fora do ar ou resposta de outra identidade). Fundo do cadastro conferido sempre tem página, com aviso e sem números.
 */
export function fichaPapel(ticker, resposta) {
  const conferido = fundoPapel(ticker);
  if (!tickerValido(ticker)) return { modo: 'ausente', ficha: null };
  if (resposta?.modo !== 'api') return { modo: resposta?.modo ?? 'erro', ficha: conferido ?? null };
  const f = resposta.dados;
  if (!resumoValido(f) || f.ticker !== ticker) return conferido ? { modo: 'erro', ficha: conferido } : { modo: 'ausente', ficha: null };
  if (!Array.isArray(f.ativos)
      || f.ativos.length !== (f.trimestral?.posicoes ?? 0)
      || new Set(f.ativos.map(a => a?.ordem)).size !== f.ativos.length
      || f.ativos.some(a => !a || !Number.isSafeInteger(a.ordem) || a.ordem < 1 || !Number.isFinite(a.valor)))
    return { modo: 'erro', ficha: { ticker: f.ticker, cnpjClasse: f.cnpjClasse } };
  return { modo: 'api', ficha: f };
}

/** A página da ficha existe? Não, quando não há ficha para mostrar (ver fichaPapel). */
export const fichaExiste = resultado => resultado.ficha !== null;

export function filtrarFundosPapel(itens, busca) {
  const q = String(busca ?? '').trim().normalize('NFD').replace(/\p{Diacritic}/gu, '').toUpperCase();
  return itens.filter(f => [f.ticker, f.nome, f.cnpjClasse].some(v =>
    typeof v === 'string' && v.normalize('NFD').replace(/\p{Diacritic}/gu, '').toUpperCase().includes(q)));
}

export function tipoCredito(tipo) {
  // sem diferenciar maiúsculas, como o backend faz no radar (upper(tipo)): as duas contas da ficha têm de bater
  return typeof tipo === 'string' && ['CRI/CRA', 'CRI', 'CRA'].includes(tipo.trim().toUpperCase());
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
