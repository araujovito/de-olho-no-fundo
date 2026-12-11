// Regras puras de /itausa/governanca (fase I9 sobre as rotas de I1 e I5): que companhia a página consulta, a posição
// acionária com pessoa física só agregada, a remuneração por órgão lado a lado por exercício, o VLMO somado por cargo
// e classe e o texto do CGVN em parágrafos. Sem React, sem fetch: o teste importa direto.
// Ausente nunca vira zero: uma soma com parcela ausente fica null, com o motivo.
import { CNPJ_ITAUSA, dataBR } from '../ficha-modelo.mjs';

/** As companhias da camada funda com registro na CVM (as que têm FRE, CGVN e VLMO), na ordem da página da Itaúsa. */
export const COMPANHIAS = Object.freeze([
  { cnpj: CNPJ_ITAUSA, nome: 'Itaúsa', ficha: 'holding' },
  { cnpj: '60872504000123', nome: 'Itaú Unibanco', ficha: 'itau-unibanco' },
  { cnpj: '08827501000158', nome: 'Aegea', ficha: 'aegea' },
  { cnpj: '02846056000197', nome: 'Motiva', ficha: 'motiva' },
  { cnpj: '61079117000105', nome: 'Alpargatas', ficha: 'alpargatas' },
  { cnpj: '97837181000147', nome: 'Dexco', ficha: 'dexco' },
  { cnpj: '04992714000184', nome: 'NTS', ficha: 'nts' },
]);

const um = v => (Array.isArray(v) ? v[0] : v);

/** ?companhia=<cnpj>&meses=1..24, validados; o que não vale volta ao padrão (Itaúsa, 3 meses) e é dito na tela. */
export function lerFiltrosGovernanca(busca = {}) {
  const ignorados = [];
  const pedida = String(um(busca.companhia) ?? '').replace(/\D/g, '');
  const companhia = COMPANHIAS.find(c => c.cnpj === pedida) ?? COMPANHIAS[0];
  if (um(busca.companhia) && companhia.cnpj !== pedida) ignorados.push('companhia');
  const textoMeses = um(busca.meses);
  const n = /^\d{1,2}$/.test(String(textoMeses ?? '')) ? Number(textoMeses) : NaN;
  const meses = n >= 1 && n <= 24 ? n : 3;
  if (textoMeses && meses !== n) ignorados.push('meses');
  return { companhia, meses, ignorados };
}

/** Caminhos da API; meses só vai quando difere do padrão da API (3). */
export function caminhosGovernanca({ companhia, meses }) {
  return {
    governanca: `/api/companhias/${companhia.cnpj}/governanca` + (meses === 3 ? '' : `?meses=${meses}`),
    controle: `/api/companhias/${companhia.cnpj}/controle`,
  };
}

export const validarGovernanca = d => !!d && typeof d === 'object' && !!d.companhia && Array.isArray(d.classes)
  && !!d.partesRelacionadas && !!d.remuneracao && !!d.cgvn && !!d.vlmo && !!d.recompras;
export const validarControle = d => !!d && typeof d === 'object' && Array.isArray(d.acionistas) && !!d.vigente;

const CNPJ = /^\d{14}$/;
const PF = 'Pessoas físicas (somadas)';

/**
 * Posição acionária em linhas, com o nível de cada uma (1 = acionista da companhia; 2 = composição do acionista de
 * cima). Pessoa física só agregada: o nome vem fixo, o CNPJ nunca, e a composição abaixo dela não é lida. Um CNPJ fora
 * do formato não é mostrado (o campo da CVM também guarda CPF; a API já descarta, e esta é a segunda barreira).
 */
export function linhasDoControle(acionistas = [], nivel = 1, de = null) {
  const linhas = [];
  for (const a of acionistas) {
    const pf = a.tipo === 'pessoas-fisicas';
    linhas.push({
      nivel, de, tipo: a.tipo, pf,
      nome: pf ? PF : a.nome,
      cnpj: !pf && CNPJ.test(a.cnpj ?? '') ? a.cnpj : null,
      pessoas: pf ? a.pessoas : null,
      ordinarias: a.ordinarias?.percentual ?? null,
      preferenciais: a.preferenciais?.percentual ?? null,
      total: a.total?.percentual ?? null,
      quantidade: a.total?.quantidade ?? null,
      controladores: a.controladores, participantesAcordo: a.participantesAcordo,
    });
    if (!pf && a.composicao?.length) linhas.push(...linhasDoControle(a.composicao, nivel + 1, a.nome));
  }
  return linhas;
}

const zerada = l => [l.ordinarias, l.preferenciais, l.total].every(n => n?.valor === 0);
/**
 * Para a tabela: as linhas de tesouraria e "outros" de uma composição com as três classes em 0% saem (o FRE repete
 * as duas em toda composição). Saem só as informadas como zero; ausente fica. Devolve as linhas e quantas saíram.
 */
export function controleParaTabela(linhas) {
  const mostradas = linhas.filter(l => !(l.nivel > 1 && ['tesouraria', 'outros'].includes(l.tipo) && zerada(l)));
  return { linhas: mostradas, omitidas: linhas.length - mostradas.length };
}

/**
 * Observação neutra sobre o que o FRE declara: quando a soma das quantidades das pessoas físicas na composição de um
 * acionista é igual à soma das ações ordinárias das pessoas físicas no primeiro nível. Devolve o nome do acionista e
 * a quantidade, ou null.
 */
export function quantidadeRepetidaNaComposicao(acionistas = []) {
  const qtd = a => a?.ordinarias?.quantidade?.valor;
  const topo = acionistas.find(a => a.tipo === 'pessoas-fisicas');
  if (!Number.isFinite(qtd(topo))) return null;
  for (const a of acionistas) {
    const pf = (a.composicao ?? []).find(c => c.tipo === 'pessoas-fisicas');
    if (a !== topo && pf && qtd(pf) === qtd(topo)) return { acionista: a.nome, quantidade: qtd(topo) };
  }
  return null;
}

const ORDEM_ORGAOS = ['Conselho de Administração', 'Diretoria Estatutária', 'Conselho Fiscal'];
const posicao = orgao => (ORDEM_ORGAOS.includes(orgao) ? ORDEM_ORGAOS.indexOf(orgao) : ORDEM_ORGAOS.length);

/**
 * Remuneração lado a lado: uma coluna por exercício (a previsão do ano corrente marcada) e uma linha por órgão, mais
 * o total declarado, a soma dos órgãos (cálculo da API) e a conferência entre os dois.
 */
export function remuneracaoPorOrgao(remuneracao) {
  const exercicios = [...(remuneracao?.exercicios ?? [])].sort((a, b) => a.fim.localeCompare(b.fim));
  const nomes = [...new Set(exercicios.flatMap(e => e.orgaos.map(o => o.orgao)))]
    .sort((a, b) => posicao(a) - posicao(b) || a.localeCompare(b));
  return {
    exercicios: exercicios.map(e => ({ fim: e.fim, ano: e.fim.slice(0, 4), previsao: !!e.previsao,
      conferencia: e.conferencia, motivo: e.motivo, totalDeclarado: e.totalDeclarado, somaOrgaos: e.somaOrgaos })),
    orgaos: nomes.map(orgao => ({ orgao, celulas: exercicios.map(e => {
      const o = e.orgaos.find(x => x.orgao === orgao);
      return o ? { total: o.total, membros: o.numeroMembros } : null;
    }) })),
  };
}

const soma = valores => (valores.every(Number.isFinite) ? valores.reduce((a, b) => a + b, 0) : null);

/**
 * VLMO de um mês somado por empresa, cargo e classe: saldo inicial (informado), entradas e saídas (soma dos
 * movimentos, cálculo) e saldo final (cálculo da API). `confere` diz se inicial + entradas − saídas dá o final.
 */
export function vlmoPorCargo(mes) {
  return (mes?.grupos ?? []).map(g => {
    const entradas = soma(g.movimentos.filter(m => m.operacao === 'CREDITO').map(m => m.quantidade?.valor));
    const saidas = soma(g.movimentos.filter(m => m.operacao === 'DEBITO').map(m => m.quantidade?.valor));
    const inicial = g.saldoInicial?.valor, final = g.saldoFinalCalculado?.valor;
    const confere = [inicial, entradas, saidas, final].every(Number.isFinite) ? inicial + entradas - saidas === final : null;
    return {
      empresa: g.empresa, tipoEmpresa: g.tipoEmpresa, cargo: g.tipoCargo, ativo: g.tipoAtivo, classe: g.classe,
      codigo: g.codigoNegociacao ?? null, saldoInicial: g.saldoInicial, entradas, saidas, saldoFinal: g.saldoFinalCalculado,
      movimentos: g.movimentos.map(m => ({ tipo: m.tipoMovimentacao, operacao: m.operacao, quantidade: m.quantidade?.valor ?? null })),
      confere,
    };
  });
}

/**
 * Texto do CGVN em parágrafos: o arquivo da CVM troca a quebra de linha por "#" ("# #" ou "##" entre parágrafos), e
 * o texto da prática recomendada traz "\n" escrito como dois caracteres.
 */
export function paragrafos(texto) {
  return String(texto ?? '').split(/#\s*#|#|(?:\\n\s*)+/).map(p => p.replace(/\s+/g, ' ').trim()).filter(Boolean);
}

export const ADOCAO = Object.freeze({
  ADOTADA: 'Adotada', PARCIAL: 'Adotada em parte', NAO_ADOTADA: 'Não adotada', NAO_SE_APLICA: 'Não se aplica',
  NAO_INFORMADA: 'Não informada',
});

/** Práticas não adotadas ou adotadas em parte, com a explicação da companhia; as demais ficam na lista completa. */
export const praticasComExplicacao = praticas => (praticas ?? [])
  .filter(p => p.adocao === 'PARCIAL' || p.adocao === 'NAO_ADOTADA');

const inteiro = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 });
const reais = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const reaisInteiros = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 });
const pct = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 3 });

/** Número da API ({ valor, unidade, estado }) em texto; ausente é null, nunca "0". */
export function texto(n, unidade = n?.unidade) {
  const v = n && typeof n === 'object' ? n.valor : n;
  if (!Number.isFinite(v)) return null;
  const sinal = v < 0 ? '−' : '';
  if (unidade === 'BRL') return `${sinal}R$ ${(Number.isInteger(v) ? reaisInteiros : reais).format(Math.abs(v))}`;
  if (unidade === '%') return `${sinal}${pct.format(Math.abs(v))}%`;
  if (unidade === 'pessoas (média anual)') return pct.format(v);
  return sinal + inteiro.format(Math.abs(v));
}

/** "out/2026" a partir de "2026-10-01". */
export function mesCurto(iso) {
  const nomes = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez'];
  const [a, m] = String(iso ?? '').split('-');
  return nomes[Number(m) - 1] ? `${nomes[Number(m) - 1]}/${a}` : null;
}

export { dataBR };
