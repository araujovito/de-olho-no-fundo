// Regras puras da ficha de cada empresa da camada funda (/itausa/[empresa], fase I9): qual CNPJ cada ficha consulta,
// os filtros da demonstração (lidos da URL e validados antes de ir à API), a tabela de contas por período e a ponte
// entre a última versão e as outras publicações do mesmo período. Sem React, sem fetch: o teste importa direto.
// Ausente nunca vira zero: valor null continua null até a tela, que escreve "não informado".
import { EMPRESAS } from './dados.mjs';
import { dataBR, dataValida } from './datas.mjs';
export { dataBR, dataValida } from './datas.mjs';

export const CNPJ_ITAUSA = '61532644000115';

/** Demonstrações que a API serve (docs/itausa-demonstracoes.md), na ordem do formulário da CVM. */
export const DEMONSTRACOES = Object.freeze([
  ['BPA', 'Balanço patrimonial, ativo'],
  ['BPP', 'Balanço patrimonial, passivo e patrimônio líquido'],
  ['DRE', 'Demonstração do resultado'],
  ['DRA', 'Demonstração do resultado abrangente'],
  ['DFC_MD', 'Fluxo de caixa, método direto'],
  ['DFC_MI', 'Fluxo de caixa, método indireto'],
  ['DMPL', 'Mutações do patrimônio líquido'],
  ['DVA', 'Demonstração do valor adicionado'],
]);
export const ESCOPOS = Object.freeze([['ind', 'Individual'], ['con', 'Consolidado']]);

// CNPJ e escopo padrão de cada ficha. O escopo padrão é o que a ficha lê primeiro: a holding pelo individual (é nele
// que está a equivalência patrimonial, conta 3.04.06); a NTS também, porque só entrega o individual à CVM; as
// demais pelo consolidado. A Copa Energia não tem registro na CVM: lacuna declarada, com o motivo da camada funda.
const CADASTRO = Object.freeze({
  holding: { cnpj: CNPJ_ITAUSA, escopo: 'ind', papel: 'holding' },
  'itau-unibanco': { cnpj: '60872504000123', escopo: 'con', papel: 'investida' },
  aegea: { cnpj: '08827501000158', escopo: 'con', papel: 'investida' },
  motiva: { cnpj: '02846056000197', escopo: 'con', papel: 'investida' },
  alpargatas: { cnpj: '61079117000105', escopo: 'con', papel: 'investida' },
  dexco: { cnpj: '97837181000147', escopo: 'con', papel: 'investida' },
  nts: { cnpj: '04992714000184', escopo: 'ind', papel: 'investida' },
  'copa-energia': { cnpj: '03237583000167', escopo: 'con', papel: 'investida', semRegistro: true },
});

/**
 * A lacuna da Copa Energia como a camada funda do backend a declara (backend/src/main/resources/itausa/camada-funda.json).
 * A API devolve o mesmo motivo com estado "nao-localizado"; o texto daqui só aparece quando a API não responde.
 */
export const LACUNA_COPA = Object.freeze({
  motivo: 'Sem registro de companhia aberta na CVM: o CNPJ não está no cadastro de companhias abertas nem nos índices '
    + 'da DFP (2021 a 2025) e do ITR (2021 a 2026). O balanço anual que a empresa publica entra como fonte de empresa, '
    + 'com página, em fase própria (I8 do roteiro).',
  arquivo: 'cad_cia_aberta.csv',
  sha256: '0aa3e3ee51068406686160681762de63421d304ae53bfb7e985ac0044f14de80',
  url: 'https://dados.cvm.gov.br/dados/CIA_ABERTA/CAD/DADOS/cad_cia_aberta.csv',
});

const HOLDING = Object.freeze({
  id: 'holding', nome: 'Itaúsa', setor: 'Holding', codigo: 'ITSA3 / ITSA4',
  tese: 'As demonstrações da própria holding: no individual, o resultado vem quase todo da equivalência patrimonial, a parte do lucro das investidas que entra no resultado da holding.',
});

/** As oito fichas: a holding e as sete investidas da análise, na ordem da página da Itaúsa. */
export const FICHAS = Object.freeze([HOLDING, ...EMPRESAS].map(e => Object.freeze({ ...e, ...CADASTRO[e.id] })));

export const procurarFicha = id => (typeof id === 'string' && Object.hasOwn(CADASTRO, id)
  ? FICHAS.find(f => f.id === id) ?? null : null);

const um = v => (Array.isArray(v) ? v[0] : v);

/**
 * Filtros da URL (?demonstracao=&escopo=&periodo=&corte=) validados. O que não vale volta ao padrão e entra em
 * `ignorados`, para a tela dizer o que deixou de usar (nada vai à API sem passar por aqui).
 */
export function lerFiltros(busca = {}, ficha) {
  const ignorados = [];
  const dem = String(um(busca.demonstracao) ?? '').toUpperCase();
  const esc = String(um(busca.escopo) ?? '').toLowerCase();
  const demonstracao = DEMONSTRACOES.some(([c]) => c === dem) ? dem : 'DRE';
  if (dem && dem !== demonstracao) ignorados.push('demonstração');
  const escopo = ESCOPOS.some(([c]) => c === esc) ? esc : ficha?.escopo ?? 'con';
  if (esc && esc !== escopo) ignorados.push('escopo');
  const periodo = dataValida(um(busca.periodo));
  if (um(busca.periodo) && !periodo) ignorados.push('período');
  const corte = dataValida(um(busca.corte));
  if (um(busca.corte) && !corte) ignorados.push('data de corte');
  return { demonstracao, escopo, periodo, corte, ignorados };
}

/** Caminho da API, só com os parâmetros escolhidos (período e corte vazios ficam de fora: a API usa o padrão). */
export function caminhoDemonstracoes(cnpj, { demonstracao, escopo, periodo, corte }) {
  const q = new URLSearchParams({ demonstracao, escopo });
  if (periodo) q.set('periodo', periodo);
  if (corte) q.set('corte', corte);
  return `/api/companhias/${cnpj}/demonstracoes?${q}`;
}

/** Link da própria ficha com outros filtros (para "como divulgado na época" e "voltar à última versão"). */
export function linkDaFicha(id, filtros, ancora = '#demonstracoes') {
  const q = new URLSearchParams();
  for (const k of ['demonstracao', 'escopo', 'periodo', 'corte']) if (filtros[k]) q.set(k, filtros[k]);
  return `/itausa/${id}?${q}${ancora}`;
}

/** Resposta da rota de demonstrações no formato que a ficha lê; o resto vira aviso, não tela quebrada. */
export function validarDemonstracoes(d) {
  return !!d && typeof d === 'object' && typeof d.estado === 'string' && Array.isArray(d.contas)
    && Array.isArray(d.versoes) && Array.isArray(d.periodosDisponiveis) && !!d.companhia
    && d.contas.every(c => c && typeof c.codigo === 'string' && !!dataValida(c.fim)
      && (c.inicio == null || !!dataValida(c.inicio)) && (c.valor === null || Number.isFinite(c.valor)) && !!c.origem);
}

/** A ficha só mostra dados da empresa, demonstração, escopo e recorte escolhidos. */
export function respostaDasDemonstracoes(resposta, ficha, filtros) {
  if (resposta.modo !== 'api') return resposta;
  const d = resposta.dados;
  if (!validarDemonstracoes(d)) return { modo: 'erro' };
  if (d.companhia.cnpj !== ficha.cnpj || d.demonstracao !== filtros.demonstracao || d.escopo !== filtros.escopo
    || (filtros.periodo && d.periodo !== filtros.periodo) || (d.corte ?? null) !== filtros.corte) return { modo: 'ausente' };
  return resposta;
}

const chave = c => (c.inicio ?? '') + '|' + c.fim;
const chaveDaLinha = c => JSON.stringify([c.codigo, c.colunaDf ?? null]);
const nivel = codigo => codigo.split('.').length;
const compararCodigo = (a, b) => {
  const x = a.split('.').map(Number), y = b.split('.').map(Number);
  for (let i = 0; i < Math.max(x.length, y.length); i++) {
    if ((x[i] ?? -1) !== (y[i] ?? -1)) return (x[i] ?? -1) - (y[i] ?? -1);
  }
  return 0;
};

/** Colunas da tabela: um período por coluna (trimestre e acumulado no ITR, saldo na data no balanço). */
export function colunasDasContas(contas) {
  const vistas = new Map();
  for (const c of contas) if (!vistas.has(chave(c))) vistas.set(chave(c), { chave: chave(c), inicio: c.inicio ?? null, fim: c.fim });
  // o período mais curto primeiro (o trimestre antes do acumulado), e o mais recente antes do anterior
  return [...vistas.values()].sort((a, b) => b.fim.localeCompare(a.fim) || (b.inicio ?? '').localeCompare(a.inicio ?? ''))
    .map(c => ({ ...c, rotulo: c.inicio ? `${dataBR(c.inicio)} a ${dataBR(c.fim)}` : `Em ${dataBR(c.fim)}`,
      curto: c.inicio ? intervaloCurto(c.inicio, c.fim) : dataBR(c.fim) }));
}

const MESES = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez'];
/** "jul–set/2026" (mesmo ano) ou "out/2025–set/2026": o rótulo do bloco no celular, onde o intervalo inteiro não cabe. */
export function intervaloCurto(inicio, fim) {
  const [ai, mi] = inicio.split('-'), [af, mf] = fim.split('-');
  const m = x => MESES[Number(x) - 1];
  return ai === af ? `${m(mi)}–${m(mf)}/${af}` : `${m(mi)}/${ai}–${m(mf)}/${af}`;
}

/** Uma linha por conta e componente da DMPL; a mesma conta pode ter vários componentes no mesmo período. */
export function linhasDasContas(contas, colunas = colunasDasContas(contas)) {
  const porConta = new Map();
  for (const c of contas) {
    const id = chaveDaLinha(c);
    const l = porConta.get(id) ?? { chave: id, codigo: c.codigo, colunaDf: c.colunaDf ?? null,
      descricao: c.descricao, nivel: nivel(c.codigo), celulas: {} };
    l.celulas[chave(c)] = c;
    porConta.set(id, l);
  }
  return [...porConta.values()].sort((a, b) => compararCodigo(a.codigo, b.codigo))
    .map(l => ({ ...l, celulas: colunas.map(col => l.celulas[col.chave] ?? null) }));
}

/**
 * Ponte da reapresentação: as contas em que outra publicação do mesmo período trouxe valor diferente do da leitura
 * escolhida. A diferença é cálculo (leitura − outra publicação) e só existe com os dois valores informados.
 */
export function ponteDasVersoes(contas) {
  const itens = [];
  for (const c of contas) {
    for (const o of c.outrasVersoes ?? []) {
      if (o.valor === c.valor) continue;
      const diferenca = Number.isFinite(c.valor) && Number.isFinite(o.valor) ? c.valor - o.valor : null;
      itens.push({ chave: JSON.stringify([chaveDaLinha(c), chave(c), o.origem?.documento, o.origem?.versao, o.origem?.coluna]),
        codigo: c.codigo, colunaDf: c.colunaDf ?? null, descricao: c.descricao, inicio: c.inicio ?? null, fim: c.fim,
        leitura: { valor: c.valor, origem: c.origem }, outra: { valor: o.valor, origem: o.origem, descricao: o.descricao },
        diferenca: { valor: diferenca, estado: diferenca === null ? 'nao-localizado' : 'calculado',
          formula: 'valor da leitura escolhida − valor da outra publicação' } });
    }
  }
  return itens.sort((a, b) => compararCodigo(a.codigo, b.codigo) || b.fim.localeCompare(a.fim));
}

/**
 * "Como divulgado na época": a data de entrega da primeira publicação do próprio período (não a coluna comparativa de
 * um documento posterior). Com ela como data de corte, a API devolve a versão vigente naquele dia.
 */
export function primeiraEntrega(versoes, periodo) {
  const doPeriodo = versoes.filter(v => v.dataReferenciaDocumento === periodo && dataValida(v.entregaEm));
  return doPeriodo.map(v => v.entregaEm).sort()[0] ?? null;
}

const mil = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 3 });
/** Valor em reais escrito em R$ mil, como a CVM recebe, sem arredondar o que veio; null é null. */
export function emMil(valor) {
  if (!Number.isFinite(valor)) return null;
  const texto = mil.format(Math.abs(valor) / 1000);
  return valor < 0 ? '−' + texto : texto;
}

/** Nome da coluna do arquivo da CVM: a coluna do próprio exercício ou a comparativa de um documento posterior. */
export const COLUNA = Object.freeze({ ULTIMO: 'exercício do documento', PENULTIMO: 'comparativo de documento posterior' });
