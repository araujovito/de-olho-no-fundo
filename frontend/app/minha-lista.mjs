// Minha lista (Fase 9, regra 9 do ROTEIRO): os itens que quem usa marcou ficam só no navegador (localStorage), como
// a quantidade de cotas da Fase 6. Nada daqui vai ao servidor, à URL, a cookie ou a log; o armazenamento é recebido
// como parâmetro para os testes usarem um simulado. A página /minha-lista recebe do servidor o painel de TODOS os
// itens cobertos e escolhe no navegador quais mostrar: nenhuma consulta depende do que está na lista.
//
// Item: { tipo: 'fundo' | 'companhia', cnpj: 14 caracteres sem pontuação, rotulo: texto curto }. Os painéis de
// companhia são montados por paineisDeCompanhias (companhias.mjs), com o universo inteiro, do mesmo jeito.
export const CHAVE = 'deolho-fundo:minha-lista';
export const VERSAO = 1;
export const TIPOS = ['fundo', 'companhia'];
export const MAXIMO_ITENS = 200;
const MAXIMO_ROTULO = 80;
// Acima disso o conteúdo guardado não é uma lista deste site: é descartado sem ser lido.
const MAXIMO_TEXTO = 64 * 1024;

/** Fundos que o site cobre hoje e onde o botão de marcar aparece. rotulo é o código de negociação. */
export const FUNDOS_COBERTOS = [
  { tipo: 'fundo', cnpj: '42479593000160', rotulo: 'RURA11', nome: 'Itaú Asset Rural Fiagro', pagina: '/' },
  { tipo: 'fundo', cnpj: '41745701000137', rotulo: 'KNCA11', nome: 'Kinea Crédito Agro Fiagro', pagina: '/comparador' },
  { tipo: 'fundo', cnpj: '43741189000186', rotulo: 'XPAG11', nome: 'XP Crédito Agro Fiagro', pagina: '/comparador' },
];

/**
 * CNPJ com dígitos verificadores corretos, numérico ou alfanumérico (Receita Federal, a partir de 07/2026: as 12
 * primeiras posições aceitam letras maiúsculas, cada uma valendo o código ASCII menos 48; os dois DV seguem numéricos).
 * Recebe só os 14 caracteres, sem pontuação.
 */
export function cnpjValido(cnpj) {
  if (typeof cnpj !== 'string' || !/^[0-9A-Z]{12}\d{2}$/.test(cnpj) || /^(.)\1{13}$/.test(cnpj)) return false;
  const dv = n => {
    let soma = 0;
    for (let i = 0; i < n; i++) soma += (cnpj.charCodeAt(i) - 48) * [6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2][i + 13 - n];
    const r = soma % 11;
    return r < 2 ? 0 : 11 - r;
  };
  return dv(12) === Number(cnpj[12]) && dv(13) === Number(cnpj[13]);
}

/** Item válido, normalizado (CNPJ sem pontuação e em maiúsculas, rótulo aparado); qualquer outra coisa → null. */
export function normalizarItem(x) {
  if (!x || typeof x !== 'object' || Array.isArray(x)) return null;
  const { tipo, cnpj, rotulo } = x;
  if (!TIPOS.includes(tipo) || typeof cnpj !== 'string' || typeof rotulo !== 'string') return null;
  const c = cnpj.replace(/[./-]/g, '').toUpperCase();
  const r = rotulo.trim();
  // rótulo: texto simples, sem caractere de controle nem os sinais de marcação < e >
  if (!cnpjValido(c) || !r || r.length > MAXIMO_ROTULO || /[\p{Cc}<>]/u.test(r)) return null;
  return { tipo, cnpj: c, rotulo: r };
}

export const chaveDoItem = item => item.tipo + ':' + item.cnpj;

/**
 * Lê o texto guardado (ou importado): { versao: 1, itens: [...] }. JSON quebrado, versão desconhecida ou formato
 * estranho → lista vazia; item inválido é descartado e contado; repetido (mesmo tipo e CNPJ) fica só o primeiro.
 */
export function lerLista(texto) {
  const vazio = { itens: [], descartados: 0 };
  if (typeof texto !== 'string' || !texto || texto.length > MAXIMO_TEXTO) return vazio;
  let dados;
  try { dados = JSON.parse(texto); } catch { return vazio; }
  if (!dados || typeof dados !== 'object' || dados.versao !== VERSAO || !Array.isArray(dados.itens)) return vazio;
  const itens = [];
  const vistos = new Set();
  let descartados = 0;
  for (const bruto of dados.itens) {
    const item = normalizarItem(bruto);
    if (!item || vistos.has(chaveDoItem(item)) || itens.length >= MAXIMO_ITENS) { descartados++; continue; }
    vistos.add(chaveDoItem(item));
    itens.push(item);
  }
  return { itens, descartados };
}

/** Texto guardado: só tipo, CNPJ e rótulo de cada item, sem data, sem identificação de quem usa. */
export function serializarLista(itens) {
  return JSON.stringify({ versao: VERSAO, itens: itens.map(({ tipo, cnpj, rotulo }) => ({ tipo, cnpj, rotulo })) });
}

export function carregarLista(armazenamento) {
  try {
    return lerLista(armazenamento?.getItem(CHAVE) ?? '').itens;
  } catch {
    return [];
  }
}

/** Grava a lista (vazia remove a chave). Devolve se conseguiu: o navegador pode recusar. */
export function guardarLista(armazenamento, itens) {
  const validos = lerLista(serializarLista(itens)).itens;
  try {
    if (validos.length === 0) armazenamento.removeItem(CHAVE);
    else armazenamento.setItem(CHAVE, serializarLista(validos));
    return true;
  } catch {
    return false;
  }
}

export const estaNaLista = (itens, item) => itens.some(i => chaveDoItem(i) === chaveDoItem(item));

/**
 * Marca ou desmarca. Relê o armazenamento antes de gravar: outro botão da mesma página (ou outra aba) pode ter
 * mudado a lista, e gravar uma cópia velha apagaria o que ele marcou.
 */
export function alternarItem(armazenamento, bruto) {
  const item = normalizarItem(bruto);
  const atual = carregarLista(armazenamento);
  if (!item) return { itens: atual, marcado: false, guardado: false };
  const marcado = !estaNaLista(atual, item);
  if (marcado && atual.length >= MAXIMO_ITENS) return { itens: atual, marcado: false, guardado: false };
  const itens = marcado ? [...atual, item] : atual.filter(i => chaveDoItem(i) !== chaveDoItem(item));
  return { itens, marcado, guardado: guardarLista(armazenamento, itens) };
}

export function apagarLista(armazenamento) {
  try {
    armazenamento?.removeItem(CHAVE);
    return true;
  } catch {
    return false;
  }
}

/** Importação de arquivo local: junta aos itens atuais, sem duplicar; o que não valida é descartado e contado. */
export function importarLista(texto, atuais) {
  const lido = lerLista(texto);
  const juntos = lerLista(serializarLista([...atuais, ...lido.itens]));
  return { itens: juntos.itens, aceitos: juntos.itens.length - atuais.length, descartados: lido.descartados };
}

const competenciaValida = c => typeof c === 'string' && /^\d{4}-(0[1-9]|1[0-2])/.test(c);
const urlOficial = u => typeof u === 'string' && /^https:\/\/(dados\.cvm\.gov\.br|fnet\.bmfbovespa\.com\.br)\//.test(u) ? u : null;

/**
 * Painel resumido de cada fundo coberto, montado no servidor com o que já existe (independe da lista): para o RURA11,
 * PL e cota do Informe Mensal mais recente; para os três, o PL da CDA e o % do PL rastreável da última competência
 * com número no comparador. Cada dado leva a sua competência e o documento. Chave: chaveDoItem.
 * informes: séries do Informe Mensal do RURA11 (mais recente primeiro); comparador: resposta da API do comparador.
 */
export function montarPaineis({ informes = [], comparador = null } = {}) {
  const competencias = [...(Array.isArray(comparador?.competencias) ? comparador.competencias : [])]
    .filter(c => competenciaValida(c?.competencia) && Array.isArray(c.fundos))
    .sort((a, b) => b.competencia.localeCompare(a.competencia));
  const paineis = {};
  for (const f of FUNDOS_COBERTOS) {
    const dados = [];
    if (f.rotulo === 'RURA11' && informes[0] && competenciaValida(informes[0].competencia)) {
      const i = informes[0];
      const fonte = { documento: 'Informe Mensal (CVM)', url: urlOficial(i.fonteUrl) };
      if (Number.isFinite(i.patrimonioLiquido)) dados.push({ rotulo: 'Patrimônio líquido', tipo: 'reais',
        valor: i.patrimonioLiquido, competencia: i.competencia.slice(0, 7), ...fonte });
      if (Number.isFinite(i.valorPatrimonialCota)) dados.push({ rotulo: 'Cota patrimonial', tipo: 'reais',
        valor: i.valorPatrimonialCota, competencia: i.competencia.slice(0, 7), nota: 'Não é preço de bolsa', ...fonte });
    }
    const ultima = competencias.map(c => ({ c, x: c.fundos.find(x => x?.ticker === f.rotulo) }))
      .find(({ x }) => Number.isFinite(x?.percentualDoPl));
    if (ultima) {
      const { c, x } = ultima;
      if (Number.isFinite(x.plCdaMilhoes)) dados.push({ rotulo: 'Patrimônio líquido na CDA', tipo: 'milhoes',
        valor: x.plCdaMilhoes, competencia: c.competencia.slice(0, 7), documento: 'CDA (Fundos.NET)', url: urlOficial(x.cdaUrl) });
      dados.push({ rotulo: '% do PL rastreável até o devedor', tipo: 'percentual', valor: x.percentualDoPl,
        competencia: c.competencia.slice(0, 7), documento: 'CDA e Relatório Gerencial (Fundos.NET)', url: urlOficial(x.cdaUrl) });
    }
    paineis[chaveDoItem(f)] = { rotulo: f.rotulo, nome: f.nome, pagina: f.pagina, dados };
  }
  return paineis;
}
