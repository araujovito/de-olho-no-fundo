// Exposição por devedor, linha do tempo e divergências como a API serve (docs/conciliacao.md, "Persistência e API").
// Nenhum número é recalculado para exibição: R$ e %PL são os impressos no Relatório Gerencial; as contas daqui só
// ordenam, agrupam e conferem.
const FNET = 'https://fnet.bmfbovespa.com.br/fnet/publico/';
const competenciaApi = /^\d{4}-(0[1-9]|1[0-2])$/;

const umaCasa = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 2 });
const reais = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

/** R$ milhões como o relatório imprime: "R$ 62,3 mi". */
export function milhoes(valor) {
  return Number.isFinite(valor) ? 'R$ ' + umaCasa.format(valor) + ' mi' : 'Não informado';
}

/** Percentual já em pontos (1.7 → "1,7%"). */
export function pontos(valor) {
  return Number.isFinite(valor) ? umaCasa.format(valor) + '%' : 'Não informado';
}

export function reaisCda(valor) {
  return Number.isFinite(valor) ? reais.format(valor) : 'Não informado';
}

/** "2026-09" → "09/2026". */
export function competencia(valor) {
  if (typeof valor !== 'string' || !competenciaApi.test(valor)) return 'Não informada';
  return valor.slice(5) + '/' + valor.slice(0, 4);
}

export function idDocumento(id) {
  return Number.isSafeInteger(id) && id > 0 ? id : null;
}

/** Documento oficial no Fundos.NET (visualização). */
export function linkDocumento(id) {
  return idDocumento(id) ? FNET + 'exibirDocumento?id=' + id : null;
}

/** PDF no Fundos.NET aberto na página da linha; o arquivo continua lá, não é servido por aqui. */
export function linkPagina(origem) {
  if (!origem || !idDocumento(origem.documentoId)) return null;
  const pagina = Number.isSafeInteger(origem.pagina) && origem.pagina > 0 ? '#page=' + origem.pagina : '';
  return FNET + 'downloadDocumento?id=' + origem.documentoId + pagina;
}

/** Página e retângulo da linha no PDF, em pontos a partir do canto da página. */
export function trecho(origem) {
  if (!origem || !Number.isSafeInteger(origem.pagina)) return 'Página não informada';
  const n = v => Math.round(v);
  const caixa = [origem.x0, origem.y0, origem.x1, origem.y1].every(Number.isFinite)
    ? `, retângulo x ${n(origem.x0)}–${n(origem.x1)}, y ${n(origem.y0)}–${n(origem.y1)} (pontos do PDF)` : '';
  return 'página ' + origem.pagina + caixa;
}

/** Posição curta da linha na página, para caber numa célula: "x 16–524 · y 167–171". */
export function posicaoNoPdf(origem) {
  if (!origem || ![origem.x0, origem.y0, origem.x1, origem.y1].every(Number.isFinite)) return '';
  const n = v => Math.round(v);
  return `x ${n(origem.x0)}–${n(origem.x1)} · y ${n(origem.y0)}–${n(origem.y1)}`;
}

/** Situação de um item da linha do tempo em palavras (a tela não depende só de cor). */
export function situacaoNoMes(item) {
  if (item.situacao === 'PRESENTE') return item.marco === 'entrada' ? 'Entrada'
    : item.marco === 'desde-o-inicio' ? 'No primeiro relatório lido' : 'No relatório';
  if (item.situacao === 'AUSENTE') return item.marco === 'saida' ? 'Saída' : 'Fora do relatório';
  return 'Sem relatório aceito';
}

/** Maior primeiro; empate pelo nome, para a ordem não depender da resposta. */
export function ordenar(devedores) {
  return [...devedores].sort((a, b) => (b.valorMilhoes ?? -Infinity) - (a.valorMilhoes ?? -Infinity)
    || String(a.nome).localeCompare(String(b.nome), 'pt-BR'));
}

/** Os n maiores e a soma do que foi impresso, para conferir com a concentração da API. */
export function maiores(devedores, n) {
  const lista = ordenar(devedores).slice(0, n);
  const soma = campo => Math.round(lista.reduce((s, d) => s + (d[campo] ?? 0), 0) * 100) / 100;
  return { devedores: lista, valorMilhoes: soma('valorMilhoes'), percentualPl: soma('percentualPl') };
}

/** A concentração da API e a conta feita aqui com os mesmos devedores precisam bater. */
export function concentracaoConfere(api, devedores) {
  if (!api || !Number.isSafeInteger(api.maiores)) return false;
  const conta = maiores(devedores, api.maiores);
  return Math.abs(conta.valorMilhoes - api.valorMilhoes) < 0.051;
}

/** Securitizadora/emissor declarado na CDA de cada ativo ligado, sem repetir. Nunca é o devedor. */
export function emissores(devedor) {
  const vistos = new Map();
  for (const a of devedor?.ativosNaCda ?? []) {
    const e = a.securitizadora ?? a.posicao?.emissorDeclarado;
    if (e?.nome || e?.cnpj) vistos.set(e.cnpj ?? e.nome, e.nome ?? 'CNPJ ' + e.cnpj);
  }
  return [...vistos.values()];
}

/** Divergências do livro que citam uma linha do relatório deste devedor, na mesma competência. */
export function divergenciasDoDevedor(livro, devedor, competenciaExposicao) {
  if (!livro || livro.competencia !== competenciaExposicao) return [];
  const ordens = new Set((devedor?.linhas ?? []).map(l => l.ordem));
  return (livro.divergencias ?? []).filter(d => (d.relatorio?.linhas ?? []).some(l => ordens.has(l.ordem)));
}

const tipos = {
  VALOR_DIVERGE: 'Valor diferente entre as fontes',
  TAXA_DIVERGE: 'Taxa diferente entre as fontes',
  PERCENTUAL_INCOERENTE: '%PL impresso diferente de R$ ÷ total',
  LINHAS_SOMADAS: 'Várias linhas do relatório, uma posição na CDA',
  NOME_TROCADO_ENTRE_TRIMESTRES: 'Nome diferente entre trimestres',
  PAR_MUDOU_POR_DESEMPATE_HISTORICO: 'Par decidido pelo histórico',
};
export function tipoDivergencia(tipo) {
  return tipos[tipo] ?? String(tipo ?? 'Divergência').toLowerCase().replaceAll('_', ' ');
}

function mesSeguinte(c) {
  const [a, m] = c.split('-').map(Number);
  return m === 12 ? `${a + 1}-01` : `${a}-${String(m + 1).padStart(2, '0')}`;
}

/**
 * Linha do tempo para a tela: um item por mês com relatório; meses seguidos sem relatório aceito (ou com o devedor
 * ausente) viram um intervalo, com o motivo. Entrada e saída vêm dos períodos da API, nunca deduzidas aqui.
 */
export function montarLinhaDoTempo(resposta) {
  const pontos = [...(resposta?.pontos ?? [])].sort((a, b) => a.competencia.localeCompare(b.competencia));
  const entradas = new Set(), saidas = new Set(), primeiro = new Set();
  for (const p of resposta?.periodos ?? []) {
    if (p.entrada && p.entradaObservada) entradas.add(p.entrada);
    if (p.entrada && !p.entradaObservada) primeiro.add(p.entrada);
    if (p.saida) saidas.add(p.saida);
  }
  const itens = [];
  for (const p of pontos) {
    const ultimo = itens.at(-1);
    if (p.situacao !== 'PRESENTE') {
      const marco = saidas.has(p.competencia) ? 'saida' : null;
      if (!marco && ultimo && ultimo.situacao === p.situacao && ultimo.motivo === (p.motivo ?? null)
          && mesSeguinte(ultimo.ate) === p.competencia && !ultimo.marco) {
        ultimo.ate = p.competencia; ultimo.meses++;
        continue;
      }
      itens.push({ situacao: p.situacao, de: p.competencia, ate: p.competencia, meses: 1,
        motivo: p.motivo ?? null, relatorio: p.relatorio ?? null, marco });
      continue;
    }
    itens.push({ situacao: 'PRESENTE', de: p.competencia, ate: p.competencia, meses: 1,
      valorMilhoes: p.valorMilhoes, percentualPl: p.percentualPl, linhas: p.linhas ?? [],
      relatorio: p.relatorio ?? null,
      marco: entradas.has(p.competencia) ? 'entrada' : primeiro.has(p.competencia) ? 'desde-o-inicio' : null });
  }
  return itens;
}

/** Só o essencial para a tela não mostrar número sem fonte. */
export function exposicaoValida(r) {
  return !!r && typeof r.competencia === 'string' && competenciaApi.test(r.competencia)
    && idDocumento(r.relatorio?.documentoId) !== null
    && Array.isArray(r.devedores) && r.devedores.every(d => d && typeof d.chave === 'string'
      && typeof d.nome === 'string' && Number.isFinite(d.valorMilhoes)
      && Array.isArray(d.linhas) && d.linhas.length > 0
      && d.linhas.every(l => idDocumento(l.origem?.documentoId) !== null))
    && new Set(r.devedores.map(d => d.chave)).size === r.devedores.length;
}

/**
 * Sem conciliação liberada (por exemplo, logo depois da migração V12 e antes da reimportação), a API manda uma ligação
 * com competência, versão e CDA nulas e só o aviso. As páginas tratam "sem ligação" como ligacao === null; uma ligação
 * sem CDA e sem competência válidas vira null aqui, em vez de quebrar a página ao ler a CDA.
 */
export function normalizarExposicao(r) {
  const l = r?.ligacao;
  const completa = !!l && competenciaApi.test(l.competenciaCda ?? '') && typeof l.cda?.url === 'string';
  return !r || !l || completa ? r : { ...r, ligacao: null };
}

export function chaveValida(chave) {
  return typeof chave === 'string' && /^[a-z0-9]{1,200}$/.test(chave);
}

export function competenciaValida(valor) {
  return typeof valor === 'string' && competenciaApi.test(valor);
}
