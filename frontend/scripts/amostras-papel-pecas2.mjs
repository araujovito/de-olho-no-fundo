// Exclusivo para testes de interface: respostas FICTÍCIAS, com valores, códigos, documentos, trechos e hashes
// inventados. Não é fonte de investimento, não é usado pelas páginas nem pelo build de produção, e nunca deve ser
// importado num ambiente público. Só o FORMATO é o real: o dos endpoints
//   GET /api/v1/fundos/papel/{ticker}/dividendos/trimestral   (backend/.../ResultadosTrimestraisFii.java, record Serie)
//   GET /api/fundos/papel/{ticker}/radar-credito/eventos      (backend/.../EventosCreditoFiiPapel.java, record Consulta)
//   GET /api/fundos/papel/{ticker}/conciliacao/{competencia}  (backend/.../ConciliacaoMxrf11.java, record Consulta)
//
// Cada fundo exercita um estado diferente das peças (app/componentes/papel):
// - resultado trimestral: MXRF11 com três trimestres declarados (um campo em branco, um valor negativo) e um sem
//   informe; KNCR11 com um declarado e um trimestre cuja versão vigente não traz o resultado; os demais do cadastro,
//   quatro trimestres sem informe (nenhum número); fundo fora do cadastro, 404 (null);
// - eventos: KNCR11 com evento previsto, ocorrido retificado, cancelado e um com fonte divergente (declaração oculta);
//   KNSC11 sem informe trimestral; os demais do cadastro, com informe e nenhum evento; fora do cadastro, 404 (null);
// - conciliação por competência: MXRF11 REVISADO em 2026-06 e PENDENTE_REVISAO em 2026-09; qualquer outro fundo ou
//   mês, 404 (null), como a API responde hoje.
import { amostraPecasPapel } from './amostras-fiis-papel-pecas.mjs';
import { FUNDOS_PAPEL } from '../app/fundos-papel.mjs';

const sha = letra => letra.repeat(64);
const coletadoEm = '2026-12-28T17:58:00Z';
const URL_FII = 'https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip';
const URL_CRI = 'https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRI/DADOS/inf_mensal_cri_2026.zip';
const URL_CRA = 'https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRA/DADOS/inf_mensal_cra_2026.zip';
const fnet = id => 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=' + id;
const cadastrado = ticker => FUNDOS_PAPEL.some(f => f.ticker === ticker);

/* ------------------------------------------------------------------ resultado trimestral */
const fonteTrimestral = registro => ({ url: URL_FII, arquivo: 'inf_trimestral_fii_resultado_contabil_financeiro_2026.csv', sha256: sha('a'), registro, coletadoEm });
const semInforme = dataReferencia => ({ dataReferencia, versao: null, situacao: 'SEM_INFORME', valores: null, fonte: null });
const TRIMESTRES = ['2026-03-31', '2026-06-30', '2026-09-30', '2026-12-31'];
const TRIMESTRAIS = {
  MXRF11: [
    { dataReferencia: '2026-03-31', versao: 2, situacao: 'DECLARADO', fonte: fonteTrimestral(118), valores: {
      resultadoContabilTrimestralReais: 9100000.55, resultadoFinanceiroTrimestralReais: 9000000.1, resultadoFinanceiroAcumuladoReais: 9000000.1,
      parcelaRendimentoRetidoReais: 450000, rendimentosDeclaradosReais: 8550000.1, rendimentosPagosAntecipadamenteReais: 5700000,
      rendimentoLiquidoAPagarReais: 2850000.1 } },
    { dataReferencia: '2026-06-30', versao: 1, situacao: 'DECLARADO', fonte: fonteTrimestral(431), valores: {
      resultadoContabilTrimestralReais: 9900000, resultadoFinanceiroTrimestralReais: 9700000.64, resultadoFinanceiroAcumuladoReais: 18700000.74,
      parcelaRendimentoRetidoReais: null, rendimentosDeclaradosReais: 18250000.86, rendimentosPagosAntecipadamenteReais: -15400000,
      rendimentoLiquidoAPagarReais: 2850000.86 } },
    { dataReferencia: '2026-09-30', versao: 1, situacao: 'DECLARADO', fonte: fonteTrimestral(702), valores: {
      resultadoContabilTrimestralReais: -1250000.4, resultadoFinanceiroTrimestralReais: 8800000, resultadoFinanceiroAcumuladoReais: 8800000,
      parcelaRendimentoRetidoReais: 0, rendimentosDeclaradosReais: 8800000, rendimentosPagosAntecipadamenteReais: 5900000,
      rendimentoLiquidoAPagarReais: 2900000 } },
    semInforme('2026-12-31')],
  KNCR11: [
    semInforme('2026-03-31'),
    { dataReferencia: '2026-06-30', versao: 1, situacao: 'DECLARADO', fonte: fonteTrimestral(388), valores: {
      resultadoContabilTrimestralReais: 21000000, resultadoFinanceiroTrimestralReais: 20500000, resultadoFinanceiroAcumuladoReais: 40100000,
      parcelaRendimentoRetidoReais: null, rendimentosDeclaradosReais: 39800000, rendimentosPagosAntecipadamenteReais: 26500000,
      rendimentoLiquidoAPagarReais: 13300000 } },
    // retificação (versão 2) sem linha no CSV de resultado: o número da versão 1 não é reaproveitado
    { dataReferencia: '2026-09-30', versao: 2, situacao: 'SEM_RESULTADO_NA_VERSAO_VIGENTE', valores: null, fonte: null },
    semInforme('2026-12-31')],
};
function amostraTrimestral(ticker) {
  if (!cadastrado(ticker)) return null;
  return { ticker, unidade: 'BRL', trimestres: structuredClone(TRIMESTRAIS[ticker] ?? TRIMESTRES.map(semInforme)) };
}

/* ------------------------------------------------------------------ eventos de crédito */
// O aviso é o texto fixo do backend (EventosCreditoFiiPapel.AVISO), reproduzido aqui para a tela ser conferida com ele.
export const AVISO_EVENTOS = 'Eventos declarados nas fontes, com classificação documental do operador. '
  + 'Previsão não demonstra execução. Exposição, quando disponível, é a posição trimestral do fundo. '
  + 'Ausência de evento no cadastro não indica ausência de risco.';
const fontePosicoes = { dataReferencia: '2026-09-30', versao: 1, dataEntrega: '2026-11-14', fonteUrl: URL_FII,
  arquivosCsv: 'inf_trimestral_fii_geral_2026.csv;inf_trimestral_fii_ativo_2026.csv', arquivoSha256: sha('a'), coletadoEm };
const filtro = { codigo: null, categoria: null, de: null, ate: null, pagina: 1, tamanhoPagina: 50 };
const ativo = (codigo, tipo, serie) => ({ codigo, tipo, cnpjEmissora: '11222333000181', certificado: 'CERTIFICADO-FICTICIO-' + serie, emissao: '10', serie: String(serie) });
const prova = tipo => ({ competencia: '2026-09-01', url: tipo === 'CRA' ? URL_CRA : URL_CRI, sha256: sha('e'), registroGeral: 12, registroClasse: 34 });
const evento = (id, versao, acao, at, declaracao, documentoId, pagina, trecho, verificabilidade = 'TRECHO_E_IDENTIDADE_CONFERIDOS') => ({
  id, versao, acao, ativo: at, provaIdentidade: prova(at.tipo), declaracao, verificabilidade,
  evidencia: { documentoId, url: fnet(documentoId), sha256: sha('d'), coletadoEm: '2026-12-20T13:00:00Z', pagina, trecho },
  registradoEm: '2026-12-20T13:00:00Z' });
const EVENTOS_KNCR11 = [
  { evento: evento(4, 1, 'REGISTRO', ativo('CRA099000F4', 'CRA', 1),
      { categoria: 'RESGATE', data: '2026-12-16', natureza: 'PREVISTO', escopo: 'CLASSE', lastro: null },
      9000104, 1, 'Exemplo fictício: o resgate desta classe está previsto para dezembro, conforme o plano aprovado.'),
    posicoesTrimestrais: [{ ordem: 7, registroCsv: 208, valorFii: 61250000.5 }] },
  { evento: evento(3, 2, 'RETIFICACAO', ativo('99F0000103', 'CRI', 2),
      { categoria: 'WAIVER', data: '2026-11-05', natureza: 'OCORRIDO', escopo: 'EMISSAO', lastro: 'Contrato fictício de locação do Galpão Exemplo' },
      9000103, 3, 'Exemplo fictício: a assembleia de titulares aprovou a dispensa do índice financeiro do trimestre.'),
    posicoesTrimestrais: [{ ordem: 12, registroCsv: 213, valorFii: 39900000.55 }, { ordem: 13, registroCsv: 214, valorFii: 20100000 }] },
  { evento: evento(2, 2, 'CANCELAMENTO', ativo('99F0000102', 'CRI', 3),
      { categoria: 'ATRASO', data: '2026-10-20', natureza: 'OCORRIDO', escopo: 'LASTRO', lastro: null },
      9000102, 2, 'Exemplo fictício: o comunicado anterior foi cancelado por erro na identificação da série.'),
    posicoesTrimestrais: [{ ordem: 21, registroCsv: 222, valorFii: 15000000 }] },
  // Documento que mudou depois da coleta: o backend oculta a declaração e o trecho (FONTE_DIVERGENTE).
  { evento: evento(1, 1, 'REGISTRO', ativo('99F0000101', 'CRI', 4), null, 9000101, 5, null, 'FONTE_DIVERGENTE'),
    posicoesTrimestrais: [{ ordem: 30, registroCsv: 231, valorFii: 8700000 }] },
];
function amostraEventos(ticker) {
  if (!cadastrado(ticker)) return null;
  if (ticker === 'KNSC11') return { ticker, fontePosicoes: null, cobertura: null, filtro, totalEventos: 0, totalPaginas: 0, eventos: [],
    lacunas: ['SEM_INFORME_TRIMESTRAL_NA_REFERENCIA', 'SEM_EVENTO_VIGENTE_VERIFICADO_NO_RECORTE'], aviso: AVISO_EVENTOS };
  const comEventos = ticker === 'KNCR11';
  const radar = amostraPecasPapel('/api/fundos/papel/' + ticker + '/radar-credito');
  const eventos = structuredClone(EVENTOS_KNCR11);
  if (comEventos) for (const [indice, ordens] of [[1, [1, 10]], [2, [4]], [3, [6]]]) {
    const linhas = ordens.map(ordem => radar.posicoes.find(p => p.ordem === ordem)), p = linhas[0];
    const e = eventos[indice].evento, ev = p.evidencia;
    e.ativo = { codigo: p.codigo, tipo: 'CRI', cnpjEmissora: ev.cnpjEmissora, certificado: ev.certificado, emissao: ev.emissao, serie: ev.serie };
    e.provaIdentidade = { competencia: '2026-09-01', url: radar.fonteCri.fonteUrl, sha256: radar.fonteCri.arquivoSha256,
      registroGeral: ev.registroGeral, registroClasse: ev.classe.registroCsv };
    eventos[indice].posicoesTrimestrais = linhas.map(l => ({ ordem: l.ordem, registroCsv: l.registroCsv, valorFii: l.valorFii }));
  }
  // O evento de CRA é um exemplo isolado que não consta da carteira vinculada: a ficha deve descartá-lo,
  // mesmo que seu documento e prova próprios sejam válidos. As três linhas restantes têm vínculo demonstrável.
  return structuredClone({ ticker, fontePosicoes,
    cobertura: radar.cobertura,
    filtro, totalEventos: comEventos ? EVENTOS_KNCR11.length : 0, totalPaginas: comEventos ? 1 : 0, eventos: comEventos ? eventos : [],
    lacunas: comEventos ? ['POSICOES_SEM_VINCULO_CONFIRMADO', 'EVENTO_COM_FONTE_DIVERGENTE']
      : ['POSICOES_SEM_VINCULO_CONFIRMADO', 'SEM_EVENTO_VIGENTE_VERIFICADO_NO_RECORTE'],
    aviso: AVISO_EVENTOS });
}

/* ------------------------------------------------------------------ conciliação por competência */
const CONCILIACOES_POR_MES = {
  'MXRF11/2026-06': { ticker: 'MXRF11', dataReferencia: '2026-06-30', situacao: 'REVISADO', resumo: {
    conteudoSha256: sha('c'), revisadoEm: '2026-12-01T15:00:00Z',
    informe: { url: URL_FII, sha256: sha('a'), documentoId: null, versao: 1, competencia: '2026-06-30' },
    relatorio: { url: fnet(9000201), sha256: sha('b'), documentoId: 9000201, versao: 1,
      competencia: '2026-06-30' },
    cadastroCri: { url: URL_CRI, sha256: sha('e'), documentoId: null, versao: null, competencia: '2026-06-01' },
    lotesInforme: 20, lotesLigados: 12, lotesSemVinculo: 8, linhasRelatorio: 18, linhasRelatorioSemVinculo: 5,
    totalInformeReais: 800000000, valorInformeLigadoReais: 520000000, valorInformeSemVinculoReais: 280000000, fracaoInformeLigada: 0.65,
    totalRelatorioMilhoes: 799.4,
    lotesPorEstado: { associacao_inequivoca: 12, sem_linha_relatorio: 3, chave_fii_incompleta: 2, colisao_registro: 2, divergencia_registro: 1 },
    valorInformePorEstadoReais: { associacao_inequivoca: 520000000, sem_linha_relatorio: 110000000.25, chave_fii_incompleta: 64999999.75,
      colisao_registro: 80000000, divergencia_registro: 25000000 } } },
  'MXRF11/2026-09': { ticker: 'MXRF11', dataReferencia: '2026-09-30', situacao: 'PENDENTE_REVISAO', resumo: null },
};

/**
 * Resposta fictícia para um caminho da API: o objeto, null para 404, ou undefined quando o caminho não é destas três
 * rotas (confira `!== undefined`: null é resposta).
 */
export function amostraPecas2(caminho) {
  let m;
  if ((m = /^\/api\/v1\/fundos\/papel\/([A-Za-z0-9]{6})\/dividendos\/trimestral(?:\?.*)?$/.exec(caminho ?? ''))) return amostraTrimestral(m[1].toUpperCase());
  if ((m = /^\/api\/fundos\/papel\/([A-Za-z0-9]{6})\/radar-credito\/eventos(?:\?.*)?$/.exec(caminho ?? ''))) return amostraEventos(m[1].toUpperCase());
  if ((m = /^\/api\/fundos\/papel\/([A-Za-z0-9]{6})\/conciliacao\/(\d{4}-\d{2})$/.exec(caminho ?? '')))
    return structuredClone(CONCILIACOES_POR_MES[m[1].toUpperCase() + '/' + m[2]] ?? null);
  return undefined;
}
