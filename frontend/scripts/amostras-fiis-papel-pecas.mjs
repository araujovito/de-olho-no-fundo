// Exclusivo para testes de interface: respostas FICTÍCIAS, com valores, códigos, emissores e hashes inventados.
// Não é fonte de investimento, não é usado pelas páginas nem pelo build de produção, e nunca deve ser importado num
// ambiente público. Só o FORMATO é o real: o dos endpoints
//   GET /api/fundos/papel/{ticker}/conciliacao    (docs/conciliacao-fii-papel-resumo-revisado.md)
//   GET /api/fundos/papel/{ticker}/radar-credito  (docs/api-radar-credito-fiis-papel.md)
//
// Cada fundo exercita um estado diferente das peças (app/componentes/papel):
// - conciliação: KNCR11 REVISADO, com divergências e linhas agrupadas; KNSC11 PENDENTE_REVISAO (sem resumo); os
//   demais, 404 (null), como a API responde para fundo fora do conjunto conciliável;
// - radar: KNCR11 com mistura de vínculos e de estados de classe e de lastro; MXRF11 com todas as posições sem código
//   direto (nenhuma ligada); KNSC11 sem informe trimestral (lacuna); os demais do cadastro, com informe trimestral e
//   sem os informes de CRI do mês (posições SEM_LOTE_CRI); fundo fora do cadastro, 404 (null).
import { FUNDOS_PAPEL } from '../app/fundos-papel.mjs';

const sha = letra => letra.repeat(64);
const coletadoEm = '2026-12-28T17:58:00Z';
const DATA = '2026-09-30';
const URL_FII = 'https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip';
const URL_CRI = 'https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRI/DADOS/inf_mensal_cri_2026.zip';
export const AVISO_RADAR = 'A posição do fundo é trimestral; a declaração CRI é do mesmo mês. '
  + 'Vínculo documental exige código direto e chave confirmada. Classe e lastro têm escopos distintos. '
  + 'Valores do lastro não são exposição, atraso, pagamento ou perda do fundo. Sem sinal não significa ausência de risco.';
export const AVISO_CONCILIACAO = 'Ligação por código não comprova igualdade de valores, titularidade, garantia, '
  + 'devedor final, atraso ou risco. Divergências e lacunas permanecem; vigência apenas nas fontes coletadas.';

/* ------------------------------------------------------------------ conciliação */
const CONCILIACOES = {
  KNCR11: { ticker: 'KNCR11', dataReferencia: DATA, situacao: 'REVISADO', resumo: {
    ticker: 'KNCR11', dataReferencia: DATA, versaoConciliacao: 2, conteudoSha256: sha('c'), revisadoEm: '2026-12-20T14:30:00-03:00',
    informe: { versao: 1, url: URL_FII, sha256: sha('a'), conteudoSha256: sha('b'), coletadoEm },
    relatorio: { documentoId: 9000001, versao: 1, url: 'https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=9000001', sha256: sha('d'),
      coletadoEm: '2026-12-18T10:00:00-03:00' },
    totalInformeReais: 1500000000, totalRelatorioMilhoes: 1498.7, valorInformeLigadoReais: 1230000000, valorInformeNaoLigadoReais: 270000000,
    fracaoInformeLigada: 0.82, lotesLigados: 31, lotesSemChave: 4, lotesSemLinha: 5, linhasAgrupadas: 2, valorLinhasAgrupadasMilhoes: 61.25,
    tranchesPorClasse: { IGUAL: 14, DESLOCAMENTO_COMUM: 6, REPARTICAO_ENTRE_CODIGOS: 2, DIVERGE: 3, SEM_LOTE_NO_INFORME: 1, NAO_REPARTIDA: 1 },
    divergencias: [
      { codigo: '99A0000101', ordemRelatorio: 7, relatorioMilhoes: 104.5, informeReais: 103650000 },
      { codigo: '99A0000102', ordemRelatorio: 12, relatorioMilhoes: 41.7, informeReais: 39900000.55 },
      { codigo: '99A0000101', ordemRelatorio: 8, relatorioMilhoes: 22.3, informeReais: 20100000 }],
    aviso: AVISO_CONCILIACAO } },
  // a amostra da ficha diz que este fundo não tem informe trimestral: o backend responderia SEM_INFORME, sem data
  KNSC11: { ticker: 'KNSC11', dataReferencia: null, situacao: 'SEM_INFORME', resumo: null },
};

/* ------------------------------------------------------------------ radar */
const fonteFii = { dataReferencia: DATA, versao: 1, dataEntrega: '2026-11-14', fonteUrl: URL_FII,
  arquivosCsv: 'inf_trimestral_fii_geral_2026.csv;inf_trimestral_fii_ativo_2026.csv', arquivoSha256: sha('a'), coletadoEm };
const fonteCri = { competencia: '2026-09-01', fonteUrl: URL_CRI, arquivoSha256: sha('e'), coletadoEm, emissoes: 2490, classes: 5036,
  arquivosCsv: ['inf_mensal_cri_geral_2026.csv', 'inf_mensal_cri_classe_2026.csv', 'inf_mensal_cri_ativo_passivo_2026.csv', 'inf_mensal_cri_creditos_2026.csv'] };
const SECURITIZADORA = ['Securitizadora Fictícia Alfa S.A.', '11222333000181'];

const LASTROS = {
  SINAL_DECLARADO: { creditos: 121931408.35, creditosAVencerSemAtraso: 0, creditosAVencerComAtraso: 97330081.4, creditosVencidos: 24601326.95,
    reducaoValorRecuperacao: 0, parcelasAtraso: 1250000, naoPagos: 800000 },
  SEM_SINAL_NOS_CAMPOS: { creditos: 314637432.01, creditosAVencerSemAtraso: 314637432.01, creditosAVencerComAtraso: 0, creditosVencidos: 0,
    reducaoValorRecuperacao: 0, parcelasAtraso: 0, naoPagos: 0 },
  NAO_VERIFICADO: { creditos: 0, creditosAVencerSemAtraso: 0, creditosAVencerComAtraso: 0, creditosVencidos: 0, reducaoValorRecuperacao: null,
    parcelasAtraso: 0, naoPagos: 0 },
  NAO_VERIFICADO_DIVERGENCIA: { creditos: 50000000, creditosAVencerSemAtraso: 50000000, creditosAVencerComAtraso: 0, creditosVencidos: 0,
    reducaoValorRecuperacao: 0, parcelasAtraso: 300000, naoPagos: 0 },
};
const SITUACAO_DECLARADA = { ADIMPLENTE_DECLARADO: 'Adimplente', EM_ATRASO_DECLARADO: 'Em atraso', NAO_VERIFICADO: null };

function posicao(ordem, vinculo, valorFii, { classe = null, lastro = null, tipo = 'CRI/CRA', semCodigo = false } = {}) {
  const codigo = semCodigo ? null : tipo === 'CRA' ? 'CRA99' + String(ordem).padStart(6, '0') : '99B' + String(ordem).padStart(7, '0');
  const [nome, cnpj] = SECURITIZADORA;
  return { ordem, registroCsv: ordem + 1, codigo, tipo, emissor: codigo ? `${nome} (${codigo})` : nome, cnpjEmissor: cnpj,
    emissao: String(100 + ordem), serie: '1', valorFii, vinculo, tipoInforme: tipo === 'CRA' ? 'CRA' : 'CRI', conciliacaoRevisada: null,
    evidencia: vinculo !== 'CONFIRMADO_CODIGO_CHAVE' ? null : { cnpjEmissora: cnpj, certificado: 'CERT-FICTICIO-' + ordem, emissao: String(100 + ordem),
      serie: '1', versao: 1, dataEntrega: '2026-10-20', registroGeral: ordem + 10,
      classe: { estado: classe, situacaoDeclarada: SITUACAO_DECLARADA[classe], classe: 'Sênior', codigoIsin: 'BRFICT' + String(100000 + ordem), registroCsv: ordem + 20 },
      lastro: { estado: lastro, ...LASTROS[lastro], registroAtivoPassivo: ordem + 30, registroCreditos: ordem + 40 } } };
}

function radar(ticker, cnpjClasse, posicoes, { cri = fonteCri, lacunas } = {}) {
  const ligadas = posicoes.filter(p => p.vinculo === 'CONFIRMADO_CODIGO_CHAVE');
  const soma = lista => Math.round(lista.reduce((s, p) => s + p.valorFii, 0) * 100) / 100;
  const total = soma(posicoes), ligado = soma(ligadas);
  const faltas = [...(cri ? [] : ['SEM_LOTE_CRI_MES_CORRESPONDENTE']),
    ...(posicoes.some(p => p.tipoInforme === 'CRA') ? ['SEM_LOTE_CRA_MES_CORRESPONDENTE'] : []), ...(posicoes.length ? [] : ['SEM_POSICOES_CRI_CRA_NO_INFORME']),
    ...(ligadas.length < posicoes.length ? ['POSICOES_SEM_VINCULO_CONFIRMADO'] : []),
    ...(ligadas.some(p => /NAO_VERIFICADO/.test(p.evidencia.classe.estado + p.evidencia.lastro.estado)) ? ['DECLARACOES_COM_DADOS_LIMITADOS_OU_DIVERGENTES'] : [])];
  // fonteCra nulo: nenhuma amostra tem o lote de CRA importado (o recorte oficial conferido pelo backend também não trouxe ligação real)
  return { ticker, cnpjClasse, dataReferenciaSolicitada: null, fonteFii, fonteCri: cri, fonteCra: null, situacaoFundo: 'NAO_VERIFICADO',
    cobertura: { posicoesCriCra: posicoes.length, posicoesLigadas: ligadas.length, valorCriCra: total, valorLigado: ligado,
      fracaoValorLigado: total > 0 ? Math.round(ligado / total * 1e8) / 1e8 : null },
    posicoes, lacunas: lacunas ?? faltas, aviso: AVISO_RADAR, paginacao: null };
}

// Mistura de vínculos e de estados, em ordem fora de qualquer agrupamento (como no informe). Valores inventados.
const MISTURA = [
  ['CONFIRMADO_CODIGO_CHAVE', 420e6, { classe: 'ADIMPLENTE_DECLARADO', lastro: 'SEM_SINAL_NOS_CAMPOS' }],
  ['CONFIRMADO_CODIGO_CHAVE', 180e6, { classe: 'ADIMPLENTE_DECLARADO', lastro: 'SINAL_DECLARADO' }],
  ['IDENTIDADE_DIVERGENTE', 95e6],
  ['CONFIRMADO_CODIGO_CHAVE', 60e6, { classe: 'EM_ATRASO_DECLARADO', lastro: 'NAO_VERIFICADO' }],
  ['SEM_CODIGO_DIRETO', 75e6, { semCodigo: true }],
  ['CONFIRMADO_CODIGO_CHAVE', 130e6, { classe: 'NAO_VERIFICADO', lastro: 'NAO_VERIFICADO_DIVERGENCIA' }],
  ['CODIGO_AMBIGUO', 55e6],
  ['SEM_REGISTRO_CRI', 48e6],
  ['SEM_LOTE_CRA', 12e6, { tipo: 'CRA' }],
  ['CONFIRMADO_CODIGO_CHAVE', 310e6, { classe: 'ADIMPLENTE_DECLARADO', lastro: 'SEM_SINAL_NOS_CAMPOS' }],
];
// O caso misto repetido com valores decrescentes, para a lista passar de uma tela (40 posições).
const posicoesMistas = () => { const posicoes = Array.from({ length: 40 }, (_, i) => {
  const [vinculo, valor, extra] = MISTURA[i % MISTURA.length];
  return posicao(i + 1, vinculo, Math.round(valor / (1 + Math.floor(i / MISTURA.length)) * 100) / 100, extra);
});
  // Duas posições distintas do mesmo título para testar eventos sem confundir lote e emissão.
  const a = posicoes[0], b = posicoes[9];
  Object.assign(b, { codigo: a.codigo, emissor: a.emissor, emissao: a.emissao, serie: a.serie, evidencia: structuredClone(a.evidencia) });
  return posicoes;
};
const posicoesSemCodigo = () => [90e6, 210e6, 64e6, 120e6, 33e6, 18.5e6].map((v, i) => posicao(i + 1, 'SEM_CODIGO_DIRETO', v, { semCodigo: true }));
const posicoesSemLote = () => [150e6, 80e6, 45e6].map((v, i) => posicao(i + 1, 'SEM_LOTE_CRI', v));

function amostraRadar(fundo) {
  if (fundo.ticker === 'KNCR11') return radar(fundo.ticker, fundo.cnpjClasse, posicoesMistas());
  if (fundo.ticker === 'MXRF11') return radar(fundo.ticker, fundo.cnpjClasse, posicoesSemCodigo());
  if (fundo.ticker === 'KNSC11') return { ticker: fundo.ticker, cnpjClasse: fundo.cnpjClasse, dataReferenciaSolicitada: null, fonteFii: null, fonteCri: null, fonteCra: null,
    situacaoFundo: 'NAO_VERIFICADO', cobertura: null, posicoes: [], lacunas: ['SEM_INFORME_TRIMESTRAL_NA_REFERENCIA'], aviso: AVISO_RADAR, paginacao: null };
  return radar(fundo.ticker, fundo.cnpjClasse, posicoesSemLote(), { cri: null });
}

/**
 * Resposta fictícia para um caminho da API: o objeto, null para 404, ou undefined quando o caminho não é destas duas
 * rotas (para quem chama passar adiante: `amostraPecasPapel(c) ?? outraAmostra(c)` não serve, porque null é resposta;
 * confira `!== undefined`).
 */
export function amostraPecasPapel(caminho) {
  const d = /^\/api\/v1\/fundos\/papel\/([A-Za-z0-9]{6})\/dividendos(?:\?.*)?$/.exec(caminho ?? '');
  if (d) return amostraDistribuicao(d[1].toUpperCase());
  const m = /^\/api\/fundos\/papel\/([A-Za-z0-9]{6})\/(conciliacao|radar-credito)(?:\?.*)?$/.exec(caminho ?? '');
  if (!m) return undefined;
  const ticker = m[1].toUpperCase(), fundo = FUNDOS_PAPEL.find(f => f.ticker === ticker);
  if (m[2] === 'conciliacao') return CONCILIACOES[ticker] ?? null;
  return fundo ? amostraRadar(fundo) : null;
}

/* ------------------------------------------------------------------ dividendo: formato PROPOSTO, sem endpoint */
// A qualidade do dividendo ainda NÃO tem endpoint nem contrato do backend (docs/fundos-papel-pecas.md traz a proposta).
// Estes dados fictícios existem só para o teste e para a página de conferência visual da peça; amostraPecasPapel não
// os serve em rota nenhuma. O fundo "TSTE11" não existe.
const TICKER_FICTICIO = 'TSTE11';
const fnet = id => 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=' + id;
const cvm = 'https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip';
const doc = (titulo, id, extra = {}) => ({ titulo, url: fnet(id), ...extra });
export const ENVELOPE_FICTICIO = { ticker: TICKER_FICTICIO, publicado: true, lidoAte: '2026-12-15',
  fontesLidas: [doc('Relatório gerencial fictício de novembro', 9000001, { dataDocumento: '2026-12-10' })] };

export const DIVIDENDO_FICTICIO = { ...ENVELOPE_FICTICIO, competencias: [
  { competencia: '2026-09', resultadoContabil: { valor: 0.95, fonte: doc('Demonstração fictícia de setembro', 9000011, { pagina: 8 }) },
    caixa: { valor: 0.91, fonte: doc('Demonstração fictícia de setembro', 9000011, { pagina: 9 }) },
    proventoDeclarado: { valor: 1.0, fonte: doc('Aviso de rendimentos fictício de setembro', 9000012) } },
  { competencia: '2026-10', resultadoContabil: { valor: 1.1234, fonte: doc('Demonstração fictícia de outubro', 9000013) },
    proventoDeclarado: { valor: 1.05, fonte: doc('Aviso de rendimentos fictício de outubro', 9000014) } },
  { competencia: '2026-11', resultadoContabil: { valor: -0.12, fonte: doc('Demonstração fictícia de novembro', 9000015) },
    caixa: { valor: 0.4, fonte: { titulo: 'Planilha fictícia sem fonte', url: 'https://exemplo.invalid/caixa' } } },
  { competencia: '2026-08', proventoDeclarado: { valor: 0.98, fonte: { titulo: 'Site fictício', url: 'https://exemplo.invalid/aviso' } } },
] };


/* ------------------------------------------------------------------ distribuição mensal: contrato real */
// Formato de GET /api/v1/fundos/papel/{ticker}/dividendos (docs/api-dividendos-fiis-papel.md). Números inventados.
// MXRF11: base em reais, com um mês em que a fonte não sustenta a cobertura. KNCR11: base por cota, com reserva.
// Os demais fundos do cadastro respondem sem meses (todos em competenciasSemDados); fora do cadastro, 404.
const MESES_DA_SERIE = ['2026-06', '2026-07', '2026-08', '2026-09'];
const LACUNAS_FIXAS = ['SEM_RESULTADO_CONTABIL_MENSAL', 'SEM_DECLARACAO_SEPARADA_VERIFICADA', 'SEM_CAIXA_OPERACIONAL_DFC', 'SEM_RESERVAS_VERIFICADAS',
  'SEM_ITENS_NAO_RECORRENTES_ISOLADOS'];
function mesEmReais(competencia, i) {
  const resultado = [50e6, 42e6, 53e6, 56e6][i], distribuicao = [46e6, 46.5e6, 56.5e6, 56.7e6][i], divergente = i === 1;
  const declaradoNoRelatorio = { competencia, resultadoFinanceiroReais: resultado, distribuicaoTabelaReais: distribuicao,
    distribuicaoMediaTabelaPorCota: 0.1, pagamentoReportadoPorCota: 0.1, dataBaseCotas: competencia + '-28', dataPagamentoReportado: null,
    cotasEncerramento: 460e6, fonteRelatorio: { documentoId: 900 + i, versao: 1, dataEntrega: '2026-10-1' + i, sha256: sha('b'),
      url: fnet(900 + i), paginaResultado: 4, paginaCotas: 2 },
    fonteCotasCvm: { versao: 1, sha256: sha('c'), url: URL_FII, arquivo: 'inf_mensal_fii_geral_2026.csv' } };
  return { competencia, declaradoNoRelatorio, resultadoFinanceiroPorCotaEncerramento: Math.round(resultado / 460e6 * 1e8) / 1e8,
    coberturaFinanceira: divergente ? null : Math.round(resultado / distribuicao * 1e8) / 1e8,
    diferencaFinanceiraReais: divergente ? null : resultado - distribuicao, porCotaKinea: null,
    lacunas: [...LACUNAS_FIXAS, ...(divergente ? ['BASE_DISTRIBUICAO_DIVERGENTE'] : [])] };
}
function mesPorCota(competencia, i) {
  const publicado = { competencia, resultadoPublicadoPorCota: [1.21, 1.18, 1.25, 1.3][i], distribuicaoPublicadaPorCota: [1.2, 1.2, 1.22, 1.25][i],
    distribuicaoRestritaAoGrupoDaNota: false, reservaAcumuladaPublicadaPorCota: [0.31, 0.29, 0.32, 0.37][i] };
  return { competencia, declaradoNoRelatorio: null, resultadoFinanceiroPorCotaEncerramento: null, coberturaFinanceira: null, diferencaFinanceiraReais: null,
    porCotaKinea: { publicado, fonte: { documentoId: 950, versao: 1, dataEntrega: '2026-10-15', sha256: sha('d'), pagina: 3, url: fnet(950) },
      coberturaPorCotaPublicada: Math.round(publicado.resultadoPublicadoPorCota / publicado.distribuicaoPublicadaPorCota * 1e8) / 1e8,
      diferencaPorCotaPublicada: Math.round((publicado.resultadoPublicadoPorCota - publicado.distribuicaoPublicadaPorCota) * 100) / 100 },
    lacunas: [...LACUNAS_FIXAS.filter(l => l !== 'SEM_RESERVAS_VERIFICADAS'), 'SEM_EVENTO_DE_PAGAMENTO_VERIFICADO'] };
}
export function amostraDistribuicao(ticker) {
  if (!FUNDOS_PAPEL.some(f => f.ticker === ticker)) return null;
  const serie = (baseResultado, meses) => ({ ticker, de: MESES_DA_SERIE[0], ate: MESES_DA_SERIE.at(-1), baseResultado, meses,
    competenciasSemDados: MESES_DA_SERIE.filter(c => !meses.some(m => m.competencia === c)) });
  if (ticker === 'MXRF11') return serie('RESULTADO_FINANCEIRO_GERENCIAL_REPORTADO', MESES_DA_SERIE.map(mesEmReais));
  if (ticker === 'KNCR11') return serie('RESULTADO_GERENCIAL_KINEA_POR_COTA', MESES_DA_SERIE.slice(1).map((c, i) => mesPorCota(c, i + 1)));
  return serie(null, []);
}
