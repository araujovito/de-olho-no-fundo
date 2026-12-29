// Exclusivo para testes de interface: respostas FICTÍCIAS, com valores inventados, das rotas que o comparador de FIIs
// de papel consulta para as comparações alinhadas. Não é fonte de investimento, não é usado pelas páginas nem pelo
// build de produção. Só o FORMATO é o real (records em backend/.../HistoricoCarteiraFiiPapel.java e
// DividendosFiiPapel.java; docs/openapi-carteira-fiis-papel.yaml e docs/openapi-dividendos-fiis-papel.yaml):
//   GET /api/v1/fundos/papel/{ticker}/carteira/competencias
//   GET /api/v1/fundos/papel/comparacao-carteira?dataReferencia=AAAA-MM-DD&tickers=A,B
//   GET /api/v1/fundos/papel/comparacao-dividendos?competencia=AAAA-MM&tickers=A,B
//
// O catálogo destas rotas é o cadastro conferido (app/fundos-papel.mjs), como o InformesFiiPapel.CLASSES do backend:
// o fundo de fora do cadastro que a amostra do catálogo serve (FICT11) NÃO existe aqui: 404 nas datas e 400 nas
// comparações, como a API faria. Casos que cada fundo exercita:
// - carteira em 30/09/2026: todos têm informe, menos KNSC11 (sem informe trimestral nenhum, como na amostra da
//   ficha); os números são os da carteira fictícia da ficha (amostras-fiis-papel.mjs). KNCR11 tem v1 e v2: vale a v2;
// - carteira em 30/06/2026: MXRF11 não tem informe (a data em que um fundo falta);
// - carteira em 31/03/2026: só KNCR11 tem métricas; HCTR11 tem informe sem posições e IRIM11 tem posições que
//   divergem do informe; os demais não têm informe: qualquer seleção fica com comparacaoDisponivel false;
// - dividendos: KNCR11 e KNUQ11 por cota (COMPARAVEL em 08 e 09/2026; em 07/2026 a distribuição de KNUQ11 vale só
//   para um grupo de cotistas: DADOS_INSUFICIENTES); MXRF11 em reais (com um fundo por cota: BASES_INCOMPATIVEIS);
//   os demais sem série (DADOS_INSUFICIENTES). A série de KNUQ11 existe só aqui: na rota /dividendos da ficha
//   (amostras-fiis-papel-pecas.mjs) esse fundo responde sem meses.
import { FUNDOS_PAPEL } from '../app/fundos-papel.mjs';
import { amostraFiisPapel } from './amostras-fiis-papel.mjs';
import { amostraDistribuicao } from './amostras-fiis-papel-pecas.mjs';

const sha = letra => letra.repeat(64);
const coletadoEm = '2026-12-28T17:58:00Z';
const FONTE = 'https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip';
export const DATAS_DA_AMOSTRA = Object.freeze(['2026-09-30', '2026-06-30', '2026-03-31']);
const ENTREGA = { '2026-09-30': '2026-10-01', '2026-06-30': '2026-08-14', '2026-03-31': '2026-05-15' };
const ESCALA = { '2026-09-30': 1, '2026-06-30': 0.9, '2026-03-31': 0.8 };
const TIPOS_CREDITO = ['CRI', 'CRA', 'CRI/CRA'];
const cadastro = ticker => FUNDOS_PAPEL.find(f => f.ticker === ticker);
const centavos = v => Math.round(v * 100) / 100;

/** As linhas da carteira fictícia do fundo numa data: as da ficha, com o valor na escala da data. */
function linhas(ticker, data) {
  const ativos = amostraFiisPapel('/api/fundos/papel/' + ticker)?.ativos ?? [];
  const lista = data === '2026-09-30' ? ativos : ativos.slice(0, -1);
  return lista.map(a => ({ tipo: a.tipo, valor: centavos(a.valor * ESCALA[data]), comCodigo: a.codigoTitulo !== null }));
}
const semInformeEm = (ticker, data) => !DATAS_DA_AMOSTRA.includes(data) || ticker === 'KNSC11' || (data === '2026-06-30' && ticker === 'MXRF11')
  || (data === '2026-03-31' && !['KNCR11', 'HCTR11', 'IRIM11'].includes(ticker));

/** O informe (record Trimestral) da maior versão do fundo na data, ou null. */
function informe(ticker, data, versao = ticker === 'KNCR11' && data === '2026-09-30' ? 2 : 1) {
  if (semInformeEm(ticker, data)) return null;
  const l = data === '2026-03-31' && ticker === 'HCTR11' ? [] : linhas(ticker, data);
  // IRIM11 em março: o informe declara uma posição a mais do que as linhas importadas (a divergência do contrato)
  const divergente = data === '2026-03-31' && ticker === 'IRIM11';
  return { dataReferencia: data, versao, dataEntrega: ENTREGA[data], nomeInformado: 'Amostra fictícia ' + ticker,
    posicoes: l.length + (divergente ? 1 : 0), valorTotal: centavos(l.reduce((s, a) => s + a.valor, 0)), fonteUrl: FONTE,
    arquivosCsv: 'amostra-ficticia-ativo.csv', arquivoSha256: sha('a'), coletadoEm, conteudoSha256: sha('e') };
}

function competencias(ticker) {
  const f = cadastro(ticker);
  if (!f) return null;
  const itens = DATAS_DA_AMOSTRA.flatMap(data => {
    const i = informe(ticker, data);
    return !i ? [] : i.versao === 2 ? [i, informe(ticker, data, 1)] : [i];
  });
  return { ticker, cnpjClasse: f.cnpjClasse, informes: { pagina: 0, tamanho: 200, totalItens: itens.length, temProxima: false, itens },
    lacunas: itens.length ? [] : ['SEM_INFORMES_TRIMESTRAIS'] };
}

/** Uma linha da comparação (record LinhaComparacao), pelas mesmas regras de Recorte.metricasComparaveis(). */
function linhaDaComparacao(ticker, data) {
  const f = cadastro(ticker), i = informe(ticker, data);
  if (!i) return { ticker, cnpjClasse: f.cnpjClasse, informe: null, metricas: null, lacunas: ['SEM_INFORME_TRIMESTRAL_NO_RECORTE'] };
  const l = i.valorTotal === 0 ? [] : linhas(ticker, data);
  const tipos = [...new Set(l.map(a => a.tipo))].sort();
  const totaisPorTipo = tipos.map(tipo => ({ tipo, posicoes: l.filter(a => a.tipo === tipo).length,
    valorReais: centavos(l.filter(a => a.tipo === tipo).reduce((s, a) => s + a.valor, 0)) }));
  const credito = l.filter(a => TIPOS_CREDITO.includes(a.tipo)), comCodigo = credito.filter(a => a.comCodigo);
  const soma = lista => centavos(lista.reduce((s, a) => s + a.valor, 0));
  const coberturaCriCra = { posicoes: credito.length, posicoesComCodigo: comCodigo.length, posicoesSemCodigo: credito.length - comCodigo.length,
    valorReais: soma(credito), valorComCodigoReais: soma(comCodigo), valorSemCodigoReais: centavos(soma(credito) - soma(comCodigo)) };
  const lacunas = [];
  if (i.posicoes === 0) lacunas.push('INFORME_TRIMESTRAL_SEM_POSICOES');
  if (i.posicoes !== l.length) lacunas.push('POSICOES_DIVERGENTES_DO_INFORME');
  if (coberturaCriCra.posicoesSemCodigo > 0) lacunas.push('CRI_CRA_SEM_CODIGO_IDENTIFICADO');
  const apto = l.length > 0 && !lacunas.includes('POSICOES_DIVERGENTES_DO_INFORME');
  return { ticker, cnpjClasse: f.cnpjClasse, informe: i, lacunas,
    metricas: apto ? { posicoesDeclaradas: l.length, valorDeclaradoReais: i.valorTotal, totaisPorTipo, coberturaCriCra } : null };
}

/** A seleção como o controlador a lê: dois ou mais tickers distintos do catálogo, senão null (HTTP 400). */
function selecao(texto) {
  const lista = String(texto ?? '').split(',').map(t => t.trim().toUpperCase());
  return lista.length >= 2 && lista.length <= FUNDOS_PAPEL.length && new Set(lista).size === lista.length && lista.every(cadastro) ? lista : null;
}
const dataIso = v => typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v) && !Number.isNaN(Date.parse(v + 'T00:00:00Z'));
const mesIso = v => typeof v === 'string' && /^\d{4}-(0[1-9]|1[0-2])$/.test(v);

export function comparacaoCarteira(tickers, dataReferencia) {
  const fundos = [...tickers].sort().map(t => linhaDaComparacao(t, dataReferencia));
  const comparaveis = fundos.filter(f => f.metricas).length;
  return { dataReferencia, moeda: 'BRL', comparacaoDisponivel: comparaveis >= 2, fundosComparaveis: comparaveis, fundos };
}

/* ------------------------------------------------------------------ dividendos */
const SEGUNDO_POR_COTA = 'KNUQ11';
const fnet = id => 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=' + id;
const LACUNAS_POR_COTA = ['SEM_RESULTADO_CONTABIL_MENSAL', 'SEM_DECLARACAO_SEPARADA_VERIFICADA', 'SEM_CAIXA_OPERACIONAL_DFC',
  'SEM_ITENS_NAO_RECORRENTES_ISOLADOS', 'SEM_EVENTO_DE_PAGAMENTO_VERIFICADO'];
function mesDoSegundo(competencia) {
  const i = ['2026-07', '2026-08', '2026-09'].indexOf(competencia);
  if (i < 0) return null;
  const restrita = i === 0;
  const publicado = { competencia, resultadoPublicadoPorCota: [0.98, 1.04, 1.1][i], distribuicaoPublicadaPorCota: [1, 1, 1.05][i],
    distribuicaoRestritaAoGrupoDaNota: restrita, reservaAcumuladaPublicadaPorCota: [0.12, 0.16, 0.21][i] };
  return { competencia, declaradoNoRelatorio: null, resultadoFinanceiroPorCotaEncerramento: null, coberturaFinanceira: null, diferencaFinanceiraReais: null,
    porCotaKinea: { publicado, fonte: { documentoId: 960, versao: 1, dataEntrega: '2026-10-16', sha256: sha('f'), pagina: 3, url: fnet(960) },
      coberturaPorCotaPublicada: restrita ? null : Math.round(publicado.resultadoPublicadoPorCota / publicado.distribuicaoPublicadaPorCota * 1e8) / 1e8,
      diferencaPorCotaPublicada: restrita ? null : centavos(publicado.resultadoPublicadoPorCota - publicado.distribuicaoPublicadaPorCota) },
    lacunas: [...LACUNAS_POR_COTA, ...(restrita ? ['DISTRIBUICAO_COM_GRUPO_DE_COTISTAS_ESPECIFICO'] : [])] };
}

/** Comparação mensal (record Comparacao), pela mesma regra de DividendosFiiPapel.comparar(). Ordem: a do pedido. */
export function comparacaoDividendos(tickers, competencia) {
  const fundos = tickers.map(ticker => {
    if (ticker === SEGUNDO_POR_COTA) return { ticker, baseResultado: 'RESULTADO_GERENCIAL_KINEA_POR_COTA', mes: mesDoSegundo(competencia) };
    const serie = amostraDistribuicao(ticker);
    return { ticker, baseResultado: serie.baseResultado, mes: serie.meses.find(m => m.competencia === competencia) ?? null };
  });
  const bases = [...new Set(fundos.filter(f => f.mes).map(f => f.baseResultado))];
  if (bases.length > 1) return { competencia, situacao: 'BASES_INCOMPATIVEIS', baseComum: null, fundos };
  const completo = fundos.every(f => f.mes && (f.mes.coberturaFinanceira !== null
    || (f.mes.porCotaKinea !== null && f.mes.porCotaKinea.coberturaPorCotaPublicada !== null)));
  return { competencia, situacao: completo ? 'COMPARAVEL' : 'DADOS_INSUFICIENTES', baseComum: bases[0] ?? null, fundos };
}

/**
 * Resposta fictícia para um pedido: { status, corpo } ou undefined quando o caminho não é destas rotas (para quem
 * chama passar adiante). `busca` é o URLSearchParams do pedido: as duas comparações dependem dele, por isso esta
 * amostra é ligada no servidor de api-amostras.mjs, e não em responder(), que só recebe o caminho.
 * A rota de datas tem nome próprio aqui (competenciasParaComparar) para não colidir com a amostra do histórico.
 */
export function amostraPapelComparar(caminho, busca = new URLSearchParams()) {
  const c = /^\/api\/v1\/fundos\/papel\/([A-Za-z0-9]{6})\/carteira\/competencias$/.exec(caminho ?? '');
  if (c) { const corpo = competenciasParaComparar(c[1].toUpperCase()); return corpo ? { status: 200, corpo } : { status: 404, corpo: {} }; }
  const recusa = mensagem => ({ status: 400, corpo: { status: 400, error: 'Bad Request', message: mensagem } });
  if (caminho === '/api/v1/fundos/papel/comparacao-carteira') {
    const tickers = selecao(busca.get('tickers')), data = busca.get('dataReferencia');
    if (!tickers) return recusa('Selecione dois ou mais tickers distintos do catálogo, separados por vírgula');
    return dataIso(data) ? { status: 200, corpo: comparacaoCarteira(tickers, data) } : recusa('Data inválida');
  }
  if (caminho === '/api/v1/fundos/papel/comparacao-dividendos') {
    const tickers = selecao(busca.get('tickers')), competencia = busca.get('competencia');
    if (!tickers) return recusa('Selecione dois ou mais tickers distintos do catálogo');
    return mesIso(competencia) ? { status: 200, corpo: comparacaoDividendos(tickers, competencia) } : recusa('Competência deve ter formato AAAA-MM');
  }
  return undefined;
}
export const competenciasParaComparar = competencias;
