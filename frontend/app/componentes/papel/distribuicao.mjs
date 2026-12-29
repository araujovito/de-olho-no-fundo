// Série mensal de resultado e distribuição de UM fundo de papel. `dados` é EXATAMENTE a resposta de
// GET /api/v1/fundos/papel/{ticker}/dividendos (docs/api-dividendos-fiis-papel.md; DTO em
// backend/.../DividendosFiiPapel.java). Lógica pura; o desenho está em DistribuicaoMensal.mjs.
//
// O contrato tem duas bases que não se misturam: resultado financeiro em reais, do relatório do gestor, e resultado
// por cota publicado na tabela da gestora. A cobertura e a diferença são calculadas pelo backend e vêm nulas quando
// ele não as sustenta: aqui nada é recalculado, somado entre meses nem convertido de uma base para a outra. Não há
// preço de bolsa, rendimento percentual nem projeção.
import { competenciaValida, conferirConsulta, dataValida, lacunasEmFrase, sha256Valido, textoOuNulo, urlDe } from './fontes.mjs';

export const BASES = Object.freeze({
  RESULTADO_FINANCEIRO_GERENCIAL_REPORTADO: { chave: 'reais', rotulo: 'resultado financeiro do relatório do gestor, em reais' },
  RESULTADO_GERENCIAL_KINEA_POR_COTA: { chave: 'cota', rotulo: 'resultado por cota publicado na tabela da gestora' },
  RESULTADO_DISTRIBUIVEL_PATRIA_REAIS: { chave: 'reais', rotulo: 'resultado distribuível do demonstrativo da Pátria, em reais', multigestor: true },
  RESULTADO_DISTRIBUIVEL_IRIDIUM_POR_COTA: { chave: 'cota', rotulo: 'resultado distribuível da Iridium por cota', multigestor: true },
  RENDIMENTO_FINAL_MAUA_REAIS: { chave: 'reais', rotulo: 'rendimento final do demonstrativo da Mauá, em reais', multigestor: true },
  DISTRIBUICAO_PREVISTA_REC_POR_COTA: { chave: 'cota', rotulo: 'distribuição prevista no relatório da REC por cota', multigestor: true },

});

/** Lacunas que a API lista em cada mês, em frase. Código desconhecido aparece como veio, dito como não reconhecido. */
export const LACUNAS_DA_DISTRIBUICAO = Object.freeze({
  SEM_RESULTADO_CONTABIL_MENSAL: 'sem resultado contábil do mês',
  SEM_DECLARACAO_SEPARADA_VERIFICADA: 'sem declaração de distribuição verificada à parte',
  SEM_CAIXA_OPERACIONAL_DFC: 'sem caixa operacional da demonstração de fluxos de caixa',
  SEM_RESERVAS_VERIFICADAS: 'sem reservas verificadas',
  SEM_ITENS_NAO_RECORRENTES_ISOLADOS: 'sem separação dos itens que não se repetem',
  BASE_DISTRIBUICAO_DIVERGENTE: 'o total distribuído da tabela não bate com o pagamento descrito',
  SEM_DISTRIBUICAO_POSITIVA: 'sem distribuição positiva no mês',
  SEM_EVENTO_DE_PAGAMENTO_VERIFICADO: 'sem evento de pagamento verificado independentemente do gestor',
  FONTE_COTAS_CVM_CONTESTADA: 'fonte de cotas da CVM contestada ou superada; cálculos derivados suspensos',
  SEM_RESULTADO_GERENCIAL_COMPARAVEL: 'sem resultado gerado separado e comparável à distribuição',
  DISTRIBUICAO_COM_GRUPO_DE_COTISTAS_ESPECIFICO: 'a distribuição publicada vale só para um grupo de cotistas',
});

const numero = v => (Number.isFinite(v) ? v : null);
const fnet = url => urlDe(url, 'fnet.bmfbovespa.com.br');
const fonte = (f, pagina) => (f && fnet(f.url) ? { url: fnet(f.url), versao: Number.isSafeInteger(f.versao) && f.versao > 0 ? f.versao : null,
  dataEntrega: dataValida(f.dataEntrega) ? f.dataEntrega : null, pagina: Number.isSafeInteger(pagina) && pagina > 0 ? pagina : null } : null);
const lacunas = lista => lacunasEmFrase(lista, LACUNAS_DA_DISTRIBUICAO, c => 'lacuna não reconhecida pela tela' + (c ? ' (' + c + ')' : ''));

function conferirMes(m, perfil, de, ate) {
  const base = perfil.chave;
  // o mês precisa estar no intervalo da resposta; os números de dentro, ser desse mesmo mês
  if (!competenciaValida(m?.competencia) || m.competencia < de || m.competencia > ate) return null;
  const comum = { competencia: m.competencia, lacunas: lacunas(m.lacunas) };
  if (perfil.multigestor) {
    const g = m.demonstrativoGestor, p = g?.publicado;
    const origem = fonte(p?.fonte, p?.fonte?.pagina);
    const contexto = fnet(p?.fonte?.urlContexto);
    if (!p || p.competencia !== m.competencia || !origem || !contexto || !sha256Valido(p.fonte.sha256)
        || !dataValida(p.fonte.dataReferenciaDocumento) || !origem.dataEntrega || !origem.versao || !origem.pagina
        || !Number.isSafeInteger(p.fonte.paginaContexto) || p.fonte.paginaContexto < 1
        || !Number.isSafeInteger(p.fonte.documentoId) || p.fonte.documentoId < 1
        || numero(p.distribuicao) === null || p.distribuicao < 0) return null;
    const resultado = numero(p.resultado);
    const situacao = p.situacaoDistribuicao;
    if (!['PAGAMENTO_REPORTADO_GESTOR','DISTRIBUICAO_REPORTADA_GESTOR','DISTRIBUICAO_TABELA','DISTRIBUICAO_PREVISTA'].includes(situacao)) return null;
    // Cobertura só da base publicada e comparável no mês. Uma resposta contraditória não cria cobertura.
    const cobertura = situacao !== 'DISTRIBUICAO_PREVISTA' && resultado !== null && p.distribuicao > 0 ? numero(g.cobertura) : null;
    const pagamento = situacao === 'PAGAMENTO_REPORTADO_GESTOR' && dataValida(p.pagamentoReportadoEm)
        && numero(p.pagamentoReportadoPorCota) !== null && p.pagamentoReportadoPorCota >= 0;
    return { ...comum, resultado, distribuicao: p.distribuicao, cobertura,
      diferenca: cobertura === null ? null : numero(g.diferenca), restrita: false,
      reserva: null, fonte: origem, demonstrativo: {
        situacao, saldo: numero(p.saldoResultadoPublicadoPorCota), pagamentoPorCota: pagamento ? p.pagamentoReportadoPorCota : null,
        dataPagamento: pagamento ? p.pagamentoReportadoEm : null, extraordinario: numero(p.receitaExtraordinariaReais),
        ganhoCapitalCredito: numero(p.ganhoCapitalCreditoReais), ganhoCapitalFii: numero(p.ganhoCapitalFiiReais),
        nota: textoOuNulo(p.contexto), urlContexto: contexto, paginaContexto: p.fonte.paginaContexto,
        dataReferenciaDocumento: p.fonte.dataReferenciaDocumento, sha256: p.fonte.sha256,
      } };
  }
  if (base === 'reais') {
    const d = m.declaradoNoRelatorio;
    const origem = fonte(d?.fonteRelatorio, d?.fonteRelatorio?.paginaResultado);
    // Sem o relatório oficial de onde o número saiu, o mês não é mostrado: número sem fonte não entra na tela.
    if (!d || d.competencia !== m.competencia || !origem || numero(d.resultadoFinanceiroReais) === null || numero(d.distribuicaoTabelaReais) === null) return null;
    return { ...comum, resultado: d.resultadoFinanceiroReais, distribuicao: d.distribuicaoTabelaReais,
      pagamentoPorCota: numero(d.pagamentoReportadoPorCota), dataPagamento: dataValida(d.dataPagamentoReportado) ? d.dataPagamentoReportado : null,
      cobertura: comum.lacunas.some(l => l.codigo === 'FONTE_COTAS_CVM_CONTESTADA') ? null : numero(m.coberturaFinanceira),
      diferenca: comum.lacunas.some(l => l.codigo === 'FONTE_COTAS_CVM_CONTESTADA') ? null : numero(m.diferencaFinanceiraReais),
      reserva: null, restrita: false, fonte: origem };
  }
  const k = m.porCotaKinea, p = k?.publicado;
  const origem = fonte(k?.fonte, k?.fonte?.pagina);
  if (!p || p.competencia !== m.competencia || !origem || numero(p.resultadoPublicadoPorCota) === null || numero(p.distribuicaoPublicadaPorCota) === null) return null;
  return { ...comum, resultado: p.resultadoPublicadoPorCota, distribuicao: p.distribuicaoPublicadaPorCota, pagamentoPorCota: null, dataPagamento: null,
    cobertura: numero(k.coberturaPorCotaPublicada), diferenca: numero(k.diferencaPorCotaPublicada),
    reserva: numero(p.reservaAcumuladaPublicadaPorCota), restrita: p.distribuicaoRestritaAoGrupoDaNota === true, fonte: origem };
}

/**
 * Estado da série:
 * - { estado: 'erro-consulta' | 'sem-api' | 'nao-disponivel' | 'invalido' } (ver conferirConsulta);
 * - { estado: 'sem-serie', de, ate, semDados }: a API respondeu e não há mês com fonte validada no intervalo;
 * - { estado: 'com-dados', base: 'reais' | 'cota', rotuloDaBase, de, ate, meses, semDados, descartados }.
 * Mês sem fonte oficial ou sem os dois números da base é descartado e contado; cobertura nula continua nula.
 */
export function validarDistribuicao(dados, ticker, modo) {
  const semResposta = conferirConsulta(dados, ticker, modo);
  if (semResposta) return semResposta;
  if (!competenciaValida(dados.de) || !competenciaValida(dados.ate) || !Array.isArray(dados.meses) || !Array.isArray(dados.competenciasSemDados))
    return { estado: 'invalido', motivo: 'formato' };
  const semDados = dados.competenciasSemDados.filter(competenciaValida);
  const intervalo = { de: dados.de, ate: dados.ate, semDados };
  if (dados.meses.length === 0) return { estado: 'sem-serie', ...intervalo };
  const base = typeof dados.baseResultado === 'string' && Object.hasOwn(BASES, dados.baseResultado) ? BASES[dados.baseResultado] : null;
  // Há meses e a base não é uma das bases conhecidas: a tela não sabe em que unidade os números estão.
  if (!base) return { estado: 'invalido', motivo: 'base' };
  const conferidos = dados.meses.map(m => conferirMes(m, base, dados.de, dados.ate));
  const meses = conferidos.filter(Boolean).sort((a, b) => a.competencia.localeCompare(b.competencia));
  // mês repetido, ou mês que a própria resposta lista como sem dados: a resposta se contradiz
  if (new Set(meses.map(m => m.competencia)).size !== meses.length || meses.some(m => semDados.includes(m.competencia)))
    return { estado: 'invalido', motivo: 'meses' };
  const descartados = conferidos.length - meses.length;
  if (meses.length === 0) return { estado: 'sem-serie', ...intervalo, descartados };
  return { estado: 'com-dados', base: base.chave, multigestor: !!base.multigestor, rotuloDaBase: base.rotulo, ...intervalo, meses, descartados };
}
