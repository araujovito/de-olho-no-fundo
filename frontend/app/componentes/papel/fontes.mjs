// Regras comuns das três peças reutilizáveis dos FIIs de papel (radar de crédito, qualidade do dividendo e conciliação
// de carteira). Tudo puro: nenhuma função aqui lê relógio, rede ou lista de fundos. A regra dura é a do site: número
// sem fonte oficial não é exibido, ausência não vira zero e dado de outro fundo nunca é desenhado.

/**
 * Domínios aceitos como fonte oficial: o Portal de Dados Abertos da CVM e o Fundos.NET (o sistema de entrega de
 * documentos de fundos). Página de securitizadora, de gestora ou de imprensa não entra: nas telas do primeiro fundo
 * coberto essas páginas são citadas com revisão editorial, caso a caso, e essa revisão não existe aqui.
 */
export const DOMINIOS_OFICIAIS = Object.freeze(['dados.cvm.gov.br', 'fnet.bmfbovespa.com.br']);
const ORIGEM = Object.freeze({ 'dados.cvm.gov.br': 'Portal de Dados Abertos da CVM', 'fnet.bmfbovespa.com.br': 'Fundos.NET' });

export const dataValida = v => typeof v === 'string' && /^\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$/.test(v)
  && new Date(v + 'T00:00:00Z').toISOString().slice(0, 10) === v;
export const competenciaValida = v => typeof v === 'string' && /^\d{4}-(0[1-9]|1[0-2])$/.test(v);
const tickerBemFormado = t => typeof t === 'string' && /^[A-Z]{4}\d{2}$/.test(t);
const texto = v => typeof v === 'string' && v.trim() ? v.trim() : null;

/** Endereço https, sem usuário nem senha, num dos domínios oficiais; outro endereço → null. */
export function urlOficial(url) {
  try {
    const u = new URL(url);
    return u.protocol === 'https:' && !u.username && !u.password && DOMINIOS_OFICIAIS.includes(u.hostname) ? u.href : null;
  } catch { return null; }
}

/**
 * Fonte aceita: { titulo, url } com título e endereço oficial. Devolve { titulo, url, origem, dataDocumento, pagina }
 * ou null. dataDocumento e pagina são opcionais; se vierem malformados, ficam null (a tela diz "não divulgado").
 */
export function fonteOficial(fonte) {
  const titulo = texto(fonte?.titulo), url = urlOficial(fonte?.url);
  if (!titulo || !url) return null;
  return { titulo, url, origem: ORIGEM[new URL(url).hostname],
    dataDocumento: dataValida(fonte.dataDocumento) ? fonte.dataDocumento : null,
    pagina: Number.isSafeInteger(fonte.pagina) && fonte.pagina > 0 ? fonte.pagina : null };
}

/**
 * Número com a sua fonte: { valor, fonte } → { valor, fonte } quando o valor é finito e a fonte é oficial.
 * Devolve { ausente: true } quando o campo não veio (a tela escreve "não divulgado") e { semFonte: true } quando veio
 * um número sem fonte aceita ou malformado (não é exibido e entra na contagem de descartados).
 */
export function numeroComFonte(campo, { minimo = -Infinity } = {}) {
  if (campo === null || campo === undefined) return { ausente: true };
  const fonte = fonteOficial(campo.fonte);
  if (!Number.isFinite(campo.valor) || campo.valor < minimo || !fonte) return { semFonte: true };
  return { valor: campo.valor, fonte };
}

/**
 * Conferência comum do envelope { ticker, publicado, lidoAte, fontesLidas, ... }. Devolve o estado final quando a
 * peça não pode desenhar dados, ou { lidoAte, fontesLidas } quando pode seguir para os itens.
 *
 * - dados nulo → 'sem-fonte': ainda não há coleta para este fundo;
 * - ticker pedido malformado, dados que não são objeto ou dados de outro fundo → 'invalido' (nunca desenha);
 * - publicado diferente de true → 'nao-publicado': existe coleta, mas ela não foi liberada; nenhum número aparece;
 * - sem data de leitura ou sem ao menos um documento lido com fonte oficial → 'invalido': não há como dizer "lido
 *   até tal data" sem dizer o que foi lido.
 */
export function conferirEnvelope(dados, ticker) {
  if (!tickerBemFormado(ticker)) return { estado: 'invalido', motivo: 'ticker-malformado' };
  if (dados === null || dados === undefined) return { estado: 'sem-fonte' };
  if (typeof dados !== 'object' || Array.isArray(dados)) return { estado: 'invalido', motivo: 'formato' };
  if (dados.ticker !== ticker) return { estado: 'invalido', motivo: 'outro-fundo' };
  if (dados.publicado !== true) return { estado: 'nao-publicado' };
  const fontesLidas = Array.isArray(dados.fontesLidas) ? dados.fontesLidas.map(fonteOficial).filter(Boolean) : [];
  if (!dataValida(dados.lidoAte) || fontesLidas.length === 0) return { estado: 'invalido', motivo: 'leitura-sem-data-ou-fonte' };
  return { lidoAte: dados.lidoAte, fontesLidas };
}

export const textoOuNulo = texto;

/** Endereço oficial num domínio específico (o informe vem do portal da CVM; o relatório, do Fundos.NET). */
export function urlDe(url, dominio) {
  const u = urlOficial(url);
  return u && new URL(u).hostname === dominio ? u : null;
}
export const sha256Valido = v => typeof v === 'string' && /^[0-9a-f]{64}$/i.test(v);
export const instanteValido = v => typeof v === 'string' && /^\d{4}-\d{2}-\d{2}T/.test(v) && !Number.isNaN(Date.parse(v));
export const naoNegativo = v => Number.isFinite(v) && v >= 0;
export const contagem = v => Number.isSafeInteger(v) && v >= 0;

/** Modos de consultar() em app/api.mjs. Sem `modo`, vale o que os dados dizem: nulo é 'ausente'. */
export const MODOS = Object.freeze(['api', 'ausente', 'erro', 'sem-api']);

/**
 * Conferência comum das peças alimentadas por um endpoint (radar e conciliação). Devolve o estado final quando não há
 * resposta para ler, ou null quando há uma resposta deste fundo para conferir.
 *
 * - modo 'erro' ou 'sem-api' → 'erro-consulta' / 'sem-api': a consulta falhou; não é o mesmo que "não disponível";
 * - modo 'ausente' (a API respondeu 404) ou dados nulos → 'nao-disponivel': a API não tem isto para este fundo;
 * - ticker pedido malformado, modo desconhecido, resposta que não é objeto ou resposta de outro fundo → 'invalido'.
 */
export function conferirConsulta(dados, ticker, modo) {
  if (!tickerBemFormado(ticker)) return { estado: 'invalido', motivo: 'ticker-malformado' };
  const m = modo ?? (dados === null || dados === undefined ? 'ausente' : 'api');
  if (!MODOS.includes(m)) return { estado: 'invalido', motivo: 'modo-desconhecido' };
  if (m === 'erro') return { estado: 'erro-consulta' };
  if (m === 'sem-api') return { estado: 'sem-api' };
  if (m === 'ausente' || dados === null || dados === undefined) return { estado: 'nao-disponivel' };
  if (typeof dados !== 'object' || Array.isArray(dados)) return { estado: 'invalido', motivo: 'formato' };
  if (dados.ticker !== ticker) return { estado: 'invalido', motivo: 'outro-fundo' };
  return null;
}

/**
 * Lista de lacunas da API em frase. Nenhum item some: código que a tela não conhece, ou que nem tem formato de
 * código, vira "lacuna não reconhecida" (com o código só quando ele é texto simples). Assim a tela nunca afirma
 * "nenhuma lacuna" tendo recebido uma. `desconhecida(codigo|null)` monta a frase do caso não reconhecido.
 */
export function lacunasEmFrase(lista, tabela, desconhecida) {
  return (Array.isArray(lista) ? lista : []).map((l, i) => {
    const codigo = typeof l === 'string' && /^[A-Za-z0-9_]{1,80}$/.test(l) ? l : null;
    const reconhecida = Boolean(codigo && Object.hasOwn(tabela, codigo) && typeof tabela[codigo] === 'string');
    return { codigo: codigo ?? 'nao-reconhecida-' + i, reconhecida, frase: reconhecida ? tabela[codigo] : desconhecida(codigo) };
  });
}

/* ---------- Formatação (só apresenta; nada é recalculado) ---------- */
const formatos = new Map();
const formato = (minimo, maximo = minimo) => {
  const chave = minimo + ':' + maximo;
  if (!formatos.has(chave)) formatos.set(chave, new Intl.NumberFormat('pt-BR', { minimumFractionDigits: minimo, maximumFractionDigits: maximo }));
  return formatos.get(chave);
};
/** "2026-09-30" → "30/09/2026". */
export const dia = data => data.split('-').reverse().join('/');
/** "2026-09" → "09/2026". */
export const mes = competencia => competencia.slice(5) + '/' + competencia.slice(0, 4);
/** Reais com centavos: 1234.5 → "R$ 1.234,50". */
export const reais = valor => 'R$ ' + formato(2).format(valor);
/** Reais por cota, com as casas que o valor traz (de duas a quatro): 0.105 → "R$ 0,105". */
export const reaisPorCota = valor => 'R$ ' + formato(2, 4).format(valor);
/** Fração (0 a 1) em porcentagem com duas casas: 0.9671 → "96,71%". */
export const porcento = fracao => formato(2).format(fracao * 100) + '%';
export const inteiro = valor => formato(0).format(valor);
/** Milhões de reais, como o relatório do gestor publica: 104.5 → "R$ 104,50 mi". */
export const reaisEmMilhoes = valor => 'R$ ' + formato(2, 6).format(valor) + ' mi';
/** "2026-12-28T17:58:00Z" → "28/12/2026" (data no fuso de São Paulo). */
const dataSp = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'America/Sao_Paulo' });
export const diaDoInstante = instante => dataSp.format(new Date(instante));
/** "1 evento" / "2 eventos". */
export const plural = (n, um, varios) => inteiro(n) + ' ' + (n === 1 ? um : varios);

/* ---------- Textos dos estados sem dados que são iguais nas três peças ---------- */
/** { carimbo, paragrafos } dos estados iguais em todas as peças; os outros têm texto próprio em cada uma. */
export function textosComuns(estado) {
  if (estado === 'erro-consulta') return { carimbo: 'Consulta não respondeu', paragrafos: [
    'Não foi possível consultar esta seção agora.',
    'Nenhum valor foi estimado, e nenhuma amostra substituiu a fonte.'] };
  if (estado === 'sem-api') return { carimbo: 'Consulta não configurada', paragrafos: [
    'A consulta a esta seção não está configurada neste ambiente.',
    'Nenhum valor foi estimado.'] };
  if (estado === 'nao-publicado') return { carimbo: 'Em conferência, não publicado', paragrafos: [
    'Existe coleta para este fundo, mas ela ainda está em conferência e não foi publicada.',
    'Nenhum número aparece aqui antes da revisão das fontes, e nada foi estimado no lugar.'] };
  return { carimbo: 'Dados recusados', paragrafos: [
    'Os dados recebidos para esta seção não passaram na conferência de identidade e de formato.',
    'Por isso nada é exibido, e nenhum número foi estimado no lugar.'] };
}
