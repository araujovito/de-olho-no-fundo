// Comparador de FIIs de papel, comparações ALINHADAS: todos os fundos lidos na mesma data-base (carteira trimestral)
// ou no mesmo mês (resultado e distribuição). Lógica pura, para node:test. As seções do informe mais recente de cada
// fundo continuam em comparar.mjs; aqui a tela só mostra o que duas rotas do backend respondem:
//   GET /api/v1/fundos/papel/comparacao-carteira?dataReferencia=AAAA-MM-DD&tickers=A,B
//       (docs/api-carteira-historica-fiis-papel.md; records em backend/.../HistoricoCarteiraFiiPapel.java)
//   GET /api/v1/fundos/papel/comparacao-dividendos?competencia=AAAA-MM&tickers=A,B
//       (docs/api-dividendos-fiis-papel.md; records em backend/.../DividendosFiiPapel.java)
// Regras:
// - nada é recalculado: contagens, valores, cobertura de código e cobertura do resultado são os do backend;
// - fundo sem métricas tem o motivo por extenso (a lacuna que a API mandou), nunca zero;
// - resposta que não bate com o pedido (outra data, outro mês, outro conjunto de fundos) ou que se contradiz
//   (diz "comparável" e não traz os números) é recusada inteira: antes nenhuma coluna do que uma coluna errada;
// - nenhum fundo é citado aqui: as colunas são os fundos que a URL escolhe e a API aceita.
import { lacunasEmFrase } from '../componentes/papel/fontes.mjs';
import { competencia as mesCurto, dataCurta, numeroFixo } from '../componentes/formato.mjs';
import { reaisEmMilhoes } from '../graficos/base.mjs';
import { MODOS, competenciaValida, contagem, dataValida, naoNegativo, sha256Valido, urlDe } from '../componentes/papel/fontes.mjs';
import { BASES, validarDistribuicao } from '../componentes/papel/distribuicao.mjs';
import { ANCORA_DO_INFORME } from '../componentes/papel/HistoricoCarteira.mjs';
import { fundoPapel, paginaFundoPapel } from '../fundos-papel.mjs';

const objeto = v => v !== null && typeof v === 'object' && !Array.isArray(v);
const tickerBemFormado = t => typeof t === 'string' && /^[A-Z]{4}\d{2}$/.test(t);
const cvm = url => urlDe(url, 'dados.cvm.gov.br');
const plural = (n, um, varios) => numeroFixo(n, 0) + ' ' + (n === 1 ? um : varios);
export const enumerar = itens => (itens.length <= 1 ? itens.join('') : itens.slice(0, -1).join(', ') + ' e ' + itens.at(-1));

/**
 * Onde a ficha do fundo mostra o informe trimestral de UMA data: o caderno "Histórico", aberto nessa data. A ficha
 * sem o parâmetro mostra o informe mais recente, que pode ser de outra data.
 */
export const enderecoDoInformeNaFicha = (ticker, data) => paginaFundoPapel(ticker) + '?historico=' + data + '#' + ANCORA_DO_INFORME;

/** Rotas consultadas. Os tickers vão na ordem pedida; a data e o mês já passaram por lerParametro. */
export const rotaDatasDaCarteira = ticker => '/api/v1/fundos/papel/' + ticker + '/carteira/competencias?tamanho=200';
export const rotaSerieDeDividendos = ticker => '/api/v1/fundos/papel/' + ticker + '/dividendos';
export const rotaComparacaoCarteira = (tickers, data) =>
  '/api/v1/fundos/papel/comparacao-carteira?dataReferencia=' + data + '&tickers=' + tickers.join(',');
export const rotaComparacaoDividendos = (tickers, mes) =>
  '/api/v1/fundos/papel/comparacao-dividendos?competencia=' + mes + '&tickers=' + tickers.join(',');

/**
 * Parâmetro da URL (?data=2026-09-30, ?mes=2026-09). { valor, recusado }: valor é o texto aceito ou null; recusado é
 * o que veio e não passou (cortado em 12 caracteres, para a tela poder dizer o que recusou). Repetido: vale o primeiro.
 */
export function lerParametro(parametro, valida) {
  const bruto = (Array.isArray(parametro) ? parametro[0] : parametro);
  const texto = typeof bruto === 'string' ? bruto.trim() : '';
  if (!texto) return { valor: null, recusado: null };
  return valida(texto) ? { valor: texto, recusado: null } : { valor: null, recusado: texto.slice(0, 12) };
}
export const dataDaUrl = parametro => lerParametro(parametro, dataValida);
export const mesDaUrl = parametro => lerParametro(parametro, competenciaValida);

/** Endereço do comparador com a seleção e, quando existem, a data-base e o mês escolhidos. */
export function enderecoDoComparador(tickers, { data = null, mes = null } = {}) {
  const partes = [tickers.length ? 'fundos=' + tickers.join(',') : null, data ? 'data=' + data : null, mes ? 'mes=' + mes : null].filter(Boolean);
  return '/fundos-papel/comparar' + (partes.length ? '?' + partes.join('&') : '');
}

const estadoDaConsulta = resposta => {
  const modo = resposta?.modo;
  if (!MODOS.includes(modo)) return 'invalido';
  return modo === 'erro' ? 'erro-consulta' : modo === 'sem-api' ? 'sem-api' : modo === 'ausente' ? 'nao-disponivel' : null;
};

/* ------------------------------------------------------------------ datas-base disponíveis */

/**
 * As datas de informe trimestral de cada fundo escolhido, pela resposta de /carteira/competencias de cada um.
 * `respostas[i]` é o que consultar() devolveu para `tickers[i]`. Devolve:
 * - fundos: [{ ticker, estado, datas, parcial }], estado: 'com-datas' | 'sem-informes' (a API conhece o fundo e não
 *   tem informe importado) | 'fora-do-catalogo' (404: a API de carteira histórica não tem este fundo) |
 *   'erro-consulta' | 'sem-api' | 'invalido'; parcial: a API avisou que há mais datas além das listadas;
 * - participantes: os tickers que a comparação pode pedir (todos menos os fora do catálogo), na ordem escolhida;
 * - foraDoCatalogo: os que a API não conhece: pedir a comparação com eles faria a API recusar a seleção inteira;
 * - opcoes: [{ data, com, sem, incertos, todos }], da data mais recente para a mais antiga; `todos` só é true quando
 *   a lista de cada participante foi lida e todos têm a data. Fundo cuja lista não pôde ser lida fica em `incertos`.
 */
export function datasDosFundos(tickers, respostas) {
  const fundos = tickers.map((ticker, i) => {
    const r = respostas[i], semResposta = estadoDaConsulta(r);
    if (semResposta) return { ticker, estado: semResposta === 'nao-disponivel' ? 'fora-do-catalogo' : semResposta, datas: [], parcial: false };
    const d = r.dados, itens = d?.informes?.itens;
    if (!objeto(d) || d.ticker !== ticker || !Array.isArray(itens) || !itens.every(i2 => dataValida(i2?.dataReferencia)))
      return { ticker, estado: 'invalido', datas: [], parcial: false };
    const datas = [...new Set(itens.map(i2 => i2.dataReferencia))].sort().reverse();
    return { ticker, estado: datas.length ? 'com-datas' : 'sem-informes', datas, parcial: d.informes.temProxima === true };
  });
  const participantes = fundos.filter(f => f.estado !== 'fora-do-catalogo');
  const lidos = participantes.filter(f => f.estado === 'com-datas' || f.estado === 'sem-informes');
  const incertos = participantes.filter(f => !lidos.includes(f)).map(f => f.ticker);
  const todas = [...new Set(lidos.flatMap(f => f.datas))].sort().reverse();
  const opcoes = todas.map(data => {
    const com = lidos.filter(f => f.datas.includes(data)).map(f => f.ticker);
    const sem = lidos.filter(f => !f.datas.includes(data)).map(f => f.ticker);
    return { data, com, sem, incertos, todos: sem.length === 0 && incertos.length === 0 && com.length >= 2 };
  });
  return { fundos, participantes: participantes.map(f => f.ticker), foraDoCatalogo: fundos.filter(f => f.estado === 'fora-do-catalogo').map(f => f.ticker), opcoes };
}

/** Texto de uma opção de data: diz quem tem informe naquele dia, sem deixar a falta implícita. */
export function rotuloDaData(opcao) {
  const partes = [dataCurta(opcao.data)];
  if (opcao.todos) partes.push('todos os ' + opcao.com.length + ' têm informe');
  else {
    if (opcao.sem.length) partes.push('sem informe: ' + enumerar(opcao.sem));
    if (opcao.incertos.length) partes.push('não confirmado: ' + enumerar(opcao.incertos));
    if (!opcao.sem.length && !opcao.incertos.length) partes.push('só ' + enumerar(opcao.com) + ' tem informe');
  }
  return partes.join(' · ');
}

/* ------------------------------------------------------------------ carteiras na mesma data-base */

/** Lacunas do contrato da carteira histórica, em frase. `impede`: com ela a API não manda métricas do fundo. */
export const LACUNAS_DA_CARTEIRA = Object.freeze({
  SEM_INFORMES_TRIMESTRAIS: { frase: 'nenhum informe trimestral importado', curto: 'sem informe trimestral', impede: true },
  SEM_INFORME_TRIMESTRAL_NO_RECORTE: { frase: 'não há informe trimestral importado exatamente nesta data', curto: 'sem informe nesta data', impede: true },
  INFORME_TRIMESTRAL_SEM_POSICOES: { frase: 'o informe desta data foi importado sem linhas de posição: isso não prova carteira vazia',
    curto: 'informe sem posições', impede: true },
  POSICOES_DIVERGENTES_DO_INFORME: { frase: 'as posições importadas divergem da contagem ou do valor do próprio informe',
    curto: 'posições divergem do informe', impede: true },
  CRI_CRA_SEM_CODIGO_IDENTIFICADO: { frase: 'há linha de CRI/CRA sem código identificado no informe', curto: null, impede: false },
  FONTE_TRIMESTRAL_CONTESTADA: { frase: 'há divergência ou versão posterior observada para esta fonte; os totais comparáveis estão suspensos', curto: 'fonte contestada', impede: true },
  POSICOES_SEM_REGISTRO_CSV: { frase: 'há posição sem o número de registro do arquivo de origem', curto: null, impede: false },
});
const FRASES_DA_CARTEIRA = Object.fromEntries(Object.entries(LACUNAS_DA_CARTEIRA).map(([codigo, l]) => [codigo, l.frase]));
const lacunasDaCarteira = lista => lacunasEmFrase(lista, FRASES_DA_CARTEIRA, c => 'lacuna não reconhecida pela tela' + (c ? ' (' + c + ')' : ''))
  .map(l => ({ ...l, curto: LACUNAS_DA_CARTEIRA[l.codigo]?.curto ?? null, impede: LACUNAS_DA_CARTEIRA[l.codigo]?.impede === true }));

function informeDaComparacao(i, data) {
  if (i === null || i === undefined) return null;
  if (!objeto(i) || i.dataReferencia !== data || !Number.isSafeInteger(i.versao) || i.versao < 1) return undefined;
  return { dataReferencia: i.dataReferencia, versao: i.versao, dataEntrega: dataValida(i.dataEntrega) ? i.dataEntrega : null, url: cvm(i.fonteUrl) };
}
function metricasDaComparacao(m) {
  if (m === null || m === undefined) return null;
  const c = m?.coberturaCriCra;
  const tipos = Array.isArray(m?.totaisPorTipo) ? m.totaisPorTipo : null;
  const ok = objeto(m) && contagem(m.posicoesDeclaradas) && m.posicoesDeclaradas > 0 && naoNegativo(m.valorDeclaradoReais) && tipos
    // o backend agrupa pelo texto do tipo como veio no informe: "CRI" e "CRI " são dois grupos legítimos e um tipo em
    // branco também é um grupo; a unicidade é pelo texto cru
    && tipos.every(t => typeof t?.tipo === 'string' && contagem(t.posicoes) && Number.isFinite(t.valorReais))
    && new Set(tipos.map(t => t.tipo)).size === tipos.length
    && objeto(c) && [c.posicoes, c.posicoesComCodigo, c.posicoesSemCodigo].every(contagem)
    && [c.valorReais, c.valorComCodigoReais, c.valorSemCodigoReais].every(Number.isFinite);
  if (!ok) return undefined;
  return { posicoes: m.posicoesDeclaradas, valor: m.valorDeclaradoReais,
    tipos: tipos.map(t => ({ tipo: t.tipo, posicoes: t.posicoes, valor: t.valorReais })),
    credito: { posicoes: c.posicoes, comCodigo: c.posicoesComCodigo, semCodigo: c.posicoesSemCodigo,
      valor: c.valorReais, valorComCodigo: c.valorComCodigoReais, valorSemCodigo: c.valorSemCodigoReais } };
}

/**
 * Confere a resposta de comparacao-carteira contra o pedido (`tickers`, `data`). Estados:
 * - 'erro-consulta' (a consulta falhou ou a API recusou a seleção: consultar() não distingue o 400), 'sem-api',
 *   'nao-disponivel' (404), 'invalido' (com `motivo`);
 * - 'com-resposta': { data, disponivel, comparaveis, fundos, tipos }. `disponivel` é o comparacaoDisponivel da API.
 *   fundos, na ordem da API (alfabética): { ticker, informe, metricas, lacunas, motivo, curto }. Sem métricas,
 *   `motivo` é a frase da lacuna que impede (ou a falta de motivo, dita) e `curto` é o que cabe numa célula.
 *   tipos: os tipos de ativo declarados por algum fundo com métricas, na ordem em que a API os manda.
 * Número sem fonte não entra: métricas sem informe, ou com informe sem arquivo oficial da CVM, recusam a resposta.
 */
export function validarComparacaoCarteira(resposta, tickers, data) {
  const semResposta = estadoDaConsulta(resposta);
  if (semResposta) return { estado: semResposta };
  const d = resposta.dados;
  if (!objeto(d) || !Array.isArray(d.fundos) || typeof d.comparacaoDisponivel !== 'boolean' || !contagem(d.fundosComparaveis))
    return { estado: 'invalido', motivo: 'formato' };
  if (d.dataReferencia !== data) return { estado: 'invalido', motivo: 'outra-data' };
  if (d.moeda !== 'BRL') return { estado: 'invalido', motivo: 'moeda' };
  const pedidos = [...tickers].sort(), vindos = d.fundos.map(f => f?.ticker);
  if (!vindos.every(tickerBemFormado) || [...vindos].sort().join() !== pedidos.join()) return { estado: 'invalido', motivo: 'outros-fundos' };
  const fundos = [];
  for (const f of d.fundos) {
    const conhecido = fundoPapel(f.ticker);
    if (conhecido && conhecido.cnpjClasse !== f.cnpjClasse) return { estado: 'invalido', motivo: 'outra-classe' };
    const informe = informeDaComparacao(f.informe, data), metricas = metricasDaComparacao(f.metricas);
    if (informe === undefined || metricas === undefined) return { estado: 'invalido', motivo: 'formato' };
    if (metricas && (!informe?.url || !sha256Valido(f.informe.arquivoSha256)
      || !sha256Valido(f.informe.conteudoSha256))) return { estado: 'invalido', motivo: 'numero-sem-fonte' };
    if (!Array.isArray(f.lacunas)) return { estado: 'invalido', motivo: 'formato' };
    const lacunas = lacunasDaCarteira(f.lacunas);
    const impede = lacunas.find(l => l.impede);
    if (metricas && (impede || f.informe?.fonteContestada === true)) return { estado: 'invalido', motivo: 'metricas-contestadas' };
    if (metricas) {
      const perto = (a, b) => Number.isFinite(a) && Number.isFinite(b)
        && Math.abs(a - b) <= Math.max(0.01, Number.EPSILON * Math.max(Math.abs(a), Math.abs(b)) * 8);
      const c = metricas.credito;
      if (metricas.posicoes !== f.informe.posicoes || !perto(metricas.valor, f.informe.valorTotal)
        || metricas.tipos.reduce((n, t) => n + t.posicoes, 0) !== metricas.posicoes
        || !perto(metricas.tipos.reduce((n, t) => n + t.valor, 0), metricas.valor)
        || c.comCodigo + c.semCodigo !== c.posicoes || c.posicoes > metricas.posicoes
        || !perto(c.valorComCodigo + c.valorSemCodigo, c.valor)) return { estado: 'invalido', motivo: 'totais-incoerentes' };
    }
    fundos.push({ ticker: f.ticker, informe, metricas, lacunas,
      motivo: metricas ? null : impede?.frase ?? 'a API não mandou as métricas deste fundo nem o motivo',
      curto: metricas ? null : impede?.curto ?? 'métricas não enviadas' });
  }
  const comparaveis = fundos.filter(f => f.metricas).length;
  if (d.fundosComparaveis !== comparaveis || d.comparacaoDisponivel !== (comparaveis >= 2)) return { estado: 'invalido', motivo: 'contagem' };
  const tipos = [];
  for (const f of fundos) for (const t of f.metricas?.tipos ?? []) if (!tipos.includes(t.tipo)) tipos.push(t.tipo);
  return { estado: 'com-resposta', data, disponivel: d.comparacaoDisponivel, comparaveis, fundos, tipos };
}

const posicoes = n => plural(n, 'posição', 'posições');
const valorCelula = (texto, detalhe = null) => ({ estado: 'valor', texto, detalhe });

/**
 * Linhas da tabela "mesma data-base": [{ chave, rotulo, nota, celulas: [{ ticker, estado, texto, detalhe }] }].
 * estado: 'valor' | 'lacuna' (o fundo não tem métricas; texto é o motivo curto) | 'sem-tipo' (o fundo tem métricas e
 * não declarou posição daquele tipo: é o que a lista de tipos da API diz, não uma estimativa).
 */
export function linhasDaCarteira(r) {
  const linha = (chave, rotulo, nota, de) => ({ chave, rotulo, nota, celulas: r.fundos.map(f => ({ ticker: f.ticker,
    ...(f.metricas ? de(f.metricas) : { estado: 'lacuna', texto: f.curto, detalhe: null }) })) });
  return [
    linha('posicoes', 'Posições declaradas', 'linhas do informe', m => valorCelula(numeroFixo(m.posicoes, 0))),
    linha('valor', 'Valor declarado', 'soma dos saldos do informe', m => valorCelula(reaisEmMilhoes(m.valor))),
    ...r.tipos.map((tipo, i) => linha('tipo-' + i, 'Tipo: ' + (tipo.trim() ? tipo : 'em branco no informe'), 'como o informe declara', m => {
      const t = m.tipos.find(x => x.tipo === tipo);
      return t ? valorCelula(reaisEmMilhoes(t.valor), posicoes(t.posicoes)) : { estado: 'sem-tipo', texto: 'nenhuma posição deste tipo', detalhe: null };
    })),
    linha('credito', 'CRI/CRA', 'linhas declaradas como CRI, CRA ou CRI/CRA', m => valorCelula(reaisEmMilhoes(m.credito.valor), posicoes(m.credito.posicoes))),
    linha('com-codigo', 'CRI/CRA com código', 'código escrito no próprio informe',
      m => valorCelula(reaisEmMilhoes(m.credito.valorComCodigo), posicoes(m.credito.comCodigo))),
    linha('sem-codigo', 'CRI/CRA sem código', 'o informe não traz o código', m => valorCelula(reaisEmMilhoes(m.credito.valorSemCodigo), posicoes(m.credito.semCodigo))),
  ];
}

/**
 * Barras de uma métrica da data-base, para o gráfico Comparar (mesma escala): 'valor' ou 'posicoes'. Fundo sem
 * métricas fica com a palavra do motivo e sem barra. Todos estão na mesma data: nenhum leva a marca de outra data.
 */
export function barrasDaDataBase(r, chave) {
  return r.fundos.map(f => ({ ticker: f.ticker, estado: f.metricas ? 'valor' : 'nao-se-aplica',
    texto: f.metricas ? (chave === 'valor' ? reaisEmMilhoes(f.metricas.valor) : numeroFixo(f.metricas.posicoes, 0)) : f.curto, motivo: null,
    valor: f.metricas ? f.metricas[chave] : null, data: f.informe ? dataCurta(f.informe.dataReferencia) : null, outra: false }));
}

/* ------------------------------------------------------------------ resultado e distribuição no mesmo mês */

/** Quantos meses a lista de escolha oferece, no máximo. */
export const MAXIMO_DE_MESES = 36;
/** Os meses de `de` a `ate`, em ordem; de um intervalo maior que o máximo ficam os mais recentes, contados de `ate`. */
const mesesDoIntervalo = (de, ate) => {
  const lista = [];
  let [a, m] = ate.split('-').map(Number);
  for (let i = 0; i < MAXIMO_DE_MESES; i++) {
    const c = a + '-' + String(m).padStart(2, '0');
    if (c < de) break;
    lista.unshift(c);
    if (--m < 1) { m = 12; a--; }
  }
  return lista;
};

/**
 * Os meses que o leitor pode escolher: os do intervalo que a série de dividendos de cada fundo cobre (o `de` e o
 * `ate` de /dividendos), do mais recente para o mais antigo. A lista não diz quais meses são comparáveis: isso só a
 * resposta de comparacao-dividendos diz. Fundo sem série (404, erro) não contribui com meses.
 */
export function mesesDosFundos(tickers, respostas) {
  const meses = new Set();
  tickers.forEach((ticker, i) => {
    const r = validarDistribuicao(respostas[i]?.dados ?? null, ticker, respostas[i]?.modo);
    if (competenciaValida(r.de) && competenciaValida(r.ate)) for (const c of mesesDoIntervalo(r.de, r.ate)) meses.add(c);
  });
  return [...meses].sort().reverse();
}

export const SITUACOES_DE_DIVIDENDOS = Object.freeze(['COMPARAVEL', 'BASES_INCOMPATIVEIS', 'DADOS_INSUFICIENTES']);
// Lacunas pelas quais a fonte deixa de calcular a cobertura do mês (as demais são avisos de contexto).
const SEM_COBERTURA_POR = ['BASE_DISTRIBUICAO_DIVERGENTE', 'SEM_DISTRIBUICAO_POSITIVA', 'DISTRIBUICAO_COM_GRUPO_DE_COTISTAS_ESPECIFICO', 'FONTE_COTAS_CVM_CONTESTADA'];

/**
 * O que a API diz de UM fundo no mês, conferido pela mesma regra da ficha (validarDistribuicao sobre uma série de um
 * mês só). { ticker, estado, base, rotuloDaBase, mes, fato }:
 * - 'com-cobertura': mês com os dois números, documento oficial e cobertura calculada pela fonte;
 * - 'sem-cobertura': mês com números e documento, e a fonte não sustenta a cobertura (fato diz por quê);
 * - 'sem-mes': a API não tem resultado e distribuição validados do fundo neste mês;
 * - 'descartado': o mês veio sem documento oficial ou sem os dois números, e não é mostrado;
 * - 'invalido': mês de outra competência ou base que a tela não reconhece.
 */
function fundoNoMes(f, competencia) {
  const ticker = f.ticker;
  const semMes = f.mes === null || f.mes === undefined;
  if (!semMes && (!objeto(f.mes) || f.mes.competencia !== competencia)) return { ticker, estado: 'invalido', base: null, rotuloDaBase: null, mes: null, fato: null };
  const base = typeof f.baseResultado === 'string' && Object.hasOwn(BASES, f.baseResultado) ? BASES[f.baseResultado] : null;
  if (!semMes && !base) return { ticker, estado: 'invalido', base: null, rotuloDaBase: null, mes: null, fato: null };
  const r = validarDistribuicao({ ticker, de: competencia, ate: competencia, baseResultado: f.baseResultado,
    meses: semMes ? [] : [f.mes], competenciasSemDados: semMes ? [competencia] : [] }, ticker, 'api');
  const comum = { ticker, base: base?.chave ?? null, rotuloDaBase: base?.rotulo ?? null, mes: null };
  if (r.estado === 'invalido') return { ...comum, estado: 'invalido', fato: null };
  if (r.estado === 'sem-serie') return r.descartados
    ? { ...comum, estado: 'descartado', fato: 'o mês veio sem documento oficial ou sem os dois números, e não é mostrado' }
    : { ...comum, estado: 'sem-mes', fato: 'sem resultado e distribuição validados neste mês' };
  const mes = r.meses[0];
  if (mes.cobertura !== null) return { ...comum, mes, estado: 'com-cobertura', fato: 'tem o mês validado, com cobertura calculada pela fonte' };
  const causas = mes.lacunas.filter(l => SEM_COBERTURA_POR.includes(l.codigo)).map(l => l.frase);
  return { ...comum, mes, estado: 'sem-cobertura',
    fato: 'a fonte não calculou a cobertura' + (causas.length ? ': ' + causas.join('; ') : ' e não informou o motivo') };
}

/**
 * Confere a resposta de comparacao-dividendos contra o pedido (`tickers`, na ordem pedida, e `competencia`). Estados:
 * - 'erro-consulta', 'sem-api', 'nao-disponivel', 'invalido' (com `motivo`);
 * - 'comparavel': { competencia, base: 'reais' | 'cota', rotuloDaBase, fundos }: todos com mês, documento e cobertura,
 *   na mesma base. Só aqui a tela põe números lado a lado;
 * - 'bases-incompativeis' e 'dados-insuficientes': { competencia, rotuloDaBase, fundos }: cada fundo com o `fato` que
 *   explica a recusa, sem número;
 * - 'nao-reconhecida': { situacao }: a API mandou uma situação que a tela não conhece; não vira estado bom.
 * Resposta que diz COMPARAVEL sem os números de todos, ou BASES_INCOMPATIVEIS sem duas bases, é recusada.
 */
export function validarComparacaoDividendos(resposta, tickers, competencia) {
  const semResposta = estadoDaConsulta(resposta);
  if (semResposta) return { estado: semResposta };
  const d = resposta.dados;
  if (!objeto(d) || !Array.isArray(d.fundos) || typeof d.situacao !== 'string') return { estado: 'invalido', motivo: 'formato' };
  if (d.competencia !== competencia) return { estado: 'invalido', motivo: 'outro-mes' };
  if (!d.fundos.every(f => tickerBemFormado(f?.ticker)) || d.fundos.map(f => f.ticker).sort().join() !== [...tickers].sort().join())
    return { estado: 'invalido', motivo: 'outros-fundos' };
  if (!SITUACOES_DE_DIVIDENDOS.includes(d.situacao)) return { estado: 'nao-reconhecida', situacao: d.situacao.slice(0, 60) };
  const fundos = d.fundos.map(f => fundoNoMes(f, competencia));
  if (fundos.some(f => f.estado === 'invalido')) return { estado: 'invalido', motivo: 'mes-de-fundo' };
  const baseComum = typeof d.baseComum === 'string' && Object.hasOwn(BASES, d.baseComum) ? BASES[d.baseComum] : null;
  if (d.baseComum !== null && d.baseComum !== undefined && !baseComum) return { estado: 'invalido', motivo: 'base' };
  const todosComCobertura = fundos.every(f => f.estado === 'com-cobertura');
  // bases dos fundos que a API mandou com mês (inclusive mês que esta tela descartou por falta de documento)
  const basesComMes = new Set(d.fundos.filter(f => f.mes).map(f => f.baseResultado));
  if (d.situacao === 'COMPARAVEL') {
    if (!baseComum || !todosComCobertura || d.fundos.some(f => f.baseResultado !== d.baseComum)) return { estado: 'invalido', motivo: 'comparavel-sem-numeros' };
    return { estado: 'comparavel', competencia, base: baseComum.chave, rotuloDaBase: baseComum.rotulo, fundos };
  }
  if (d.situacao === 'BASES_INCOMPATIVEIS') {
    if (baseComum || basesComMes.size < 2) return { estado: 'invalido', motivo: 'bases' };
    return { estado: 'bases-incompativeis', competencia, rotuloDaBase: null, fundos };
  }
  if (todosComCobertura) return { estado: 'invalido', motivo: 'insuficiente-com-tudo' };
  return { estado: 'dados-insuficientes', competencia, rotuloDaBase: baseComum?.rotulo ?? null, fundos };
}

/** Carimbo e parágrafos dos estados sem números lado a lado da comparação mensal. */
export function textosDoMes(r) {
  const mes = r.competencia ? mesCurto(r.competencia) : null;
  if (r.estado === 'bases-incompativeis') return { carimbo: 'Bases diferentes', paragrafos: [
    'Não há comparação em ' + mes + ': os fundos publicam o resultado em bases diferentes.',
    'Mesmo quando usam a mesma unidade, bases de resultado diferentes não são postas lado a lado. Nada é convertido.'] };
  if (r.estado === 'dados-insuficientes') return { carimbo: 'Dados insuficientes', paragrafos: [
    'Não há comparação em ' + mes + ': falta o mês validado ou a cobertura de pelo menos um fundo.',
    'Nenhum número aparece lado a lado, e nada foi estimado no lugar do que falta.'] };
  if (r.estado === 'nao-reconhecida') return { carimbo: 'Situação não reconhecida', paragrafos: [
    'A API respondeu com uma situação que esta tela não reconhece (' + r.situacao + ').',
    'Por isso nenhum número aparece lado a lado.'] };
  return textosDaConsulta(r.estado, 'mensal');
}

/** Carimbo e parágrafos dos estados em que não há resposta para ler (as duas comparações). */
export function textosDaConsulta(estado, qual) {
  if (estado === 'erro-consulta') return { carimbo: 'Consulta sem resposta', paragrafos: [
    'A consulta desta comparação falhou ou foi recusada pela API.',
    'A API recusa a seleção inteira quando um dos fundos não está no catálogo dela.', 'Nenhum valor foi estimado.'] };
  if (estado === 'sem-api') return { carimbo: 'Consulta não configurada', paragrafos: [
    'A consulta a esta comparação não está configurada neste ambiente.', 'Nenhum valor foi estimado.'] };
  if (estado === 'nao-disponivel') return { carimbo: 'Comparação não disponível', paragrafos: [
    qual === 'mensal' ? 'A API não tem a comparação mensal alinhada.' : 'A API não tem a comparação de carteiras por data.',
    'Nenhum valor foi estimado.'] };
  return { carimbo: 'Dados recusados', paragrafos: [
    'A resposta desta comparação não passou na conferência de data, de fundos e de formato.',
    'Por isso nada é exibido, e nenhum número foi estimado no lugar.'] };
}
