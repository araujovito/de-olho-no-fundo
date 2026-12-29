// Conciliação documental de UM fundo de papel numa competência. `dados` é EXATAMENTE a resposta de
// GET /api/fundos/papel/{ticker}/conciliacao/{competencia} (docs/conciliacao-mxrf-por-competencia.md; DTO em
// backend/.../ConciliacaoMxrf11.java, records Consulta, Resumo e Fonte). Lógica pura; o desenho está em
// ConciliacaoCompetencia.mjs. O que a tela usa de cada campo: docs/fundos-papel-pecas.md.
//
// É peça irmã de conciliacao.mjs, e não extensão dela: o resumo desta rota tem outro formato (três fontes, lotes por
// estado da associação, sem `aviso`, sem tranches nem lista de divergências). As situações de revisão são as mesmas e
// vêm de lá. Hoje o backend só responde para um fundo; nada aqui fixa ticker.
//
// Regras cumpridas: fora de REVISADO nenhum número (um `resumo` que venha junto é ignorado); nunca zero para situação
// sem resumo; informe em reais e relatório em milhões de reais, sem somar nem comparar as duas unidades; a fração é
// a do backend, só conferida contra as parcelas da mesma unidade; cobertura mede identificação documental, não risco.
import { competenciaValida, conferirConsulta, contagem, dataValida, dia, instanteValido, mes, naoNegativo, sha256Valido, textosComuns, urlDe } from './fontes.mjs';
import { documentoFnet, fonteMes, mesmaFonteFicha, reaisIguais, somaReais, textoFonteDiferente } from './prova-papel.mjs';
import { SITUACOES_DA_CONCILIACAO, SITUACAO_NAO_RECONHECIDA } from './conciliacao.mjs';

/** Estado de cada lote do informe na associação, na ordem em que o algoritmo decide. São descrições, não graus de risco. */
export const ESTADOS_DO_LOTE = Object.freeze({
  associacao_inequivoca: 'Ligado sem ambiguidade',
  chave_fii_incompleta: 'Chave incompleta no informe',
  colisao_fii: 'Chave repetida em mais de um lote do informe',
  colisao_relatorio: 'Chave repetida em mais de uma linha do relatório',
  sem_linha_relatorio: 'Sem linha no relatório do gestor',
  sem_chave_registro: 'Chave sem registro no cadastro mensal',
  colisao_registro: 'Mais de um código no cadastro para a mesma chave',
  divergencia_registro: 'Código do cadastro diferente do código do relatório',
});
export const LIGADO = 'associacao_inequivoca';

const positivo = v => Number.isSafeInteger(v) && v > 0;
const mapa = (m, valor) => m && typeof m === 'object' && !Array.isArray(m) && Object.values(m).every(valor);

function conferirFonte(f, dominio, competencia) {
  const url = urlDe(f?.url, dominio);
  if (!url || !sha256Valido(f.sha256) || f.competencia !== competencia) return null;
  return { url, sha256: f.sha256, competencia: f.competencia, versao: positivo(f.versao) ? f.versao : null,
    documentoId: positivo(f.documentoId) ? f.documentoId : null };
}

/** Resumo conferido ou null. Qualquer campo fora do contrato recusa o resumo inteiro: nenhum número é desenhado. */
function conferirResumo(r, dataReferencia) {
  if (!r || typeof r !== 'object' || !sha256Valido(r.conteudoSha256) || !instanteValido(r.revisadoEm)) return null;
  // Informe e relatório são da data de referência; o cadastro mensal de CRI, do primeiro dia do mesmo mês.
  const informe = conferirFonte(r.informe, 'dados.cvm.gov.br', dataReferencia), relatorio = conferirFonte(r.relatorio, 'fnet.bmfbovespa.com.br', dataReferencia);
  const cadastroCri = conferirFonte(r.cadastroCri, 'dados.cvm.gov.br', dataReferencia.slice(0, 7) + '-01');
  if (!informe || !relatorio || !cadastroCri || !informe.versao || !relatorio.versao
    || !documentoFnet(relatorio.url, relatorio.documentoId) || !fonteMes(cadastroCri.url, 'CRI', cadastroCri.competencia)) return null;
  if (![r.lotesInforme, r.lotesLigados, r.lotesSemVinculo, r.linhasRelatorio, r.linhasRelatorioSemVinculo].every(contagem)) return null;
  if (r.lotesLigados + r.lotesSemVinculo !== r.lotesInforme || r.linhasRelatorioSemVinculo > r.linhasRelatorio) return null;
  if (![r.totalInformeReais, r.valorInformeLigadoReais, r.valorInformeSemVinculoReais, r.totalRelatorioMilhoes].every(naoNegativo)) return null;
  if (!Number.isFinite(r.fracaoInformeLigada) || r.fracaoInformeLigada < 0 || r.fracaoInformeLigada > 1) return null;
  // Coerência dentro da mesma unidade (reais do informe): as parcelas fecham o total e a fração bate com elas.
  if (!reaisIguais(r.valorInformeLigadoReais + r.valorInformeSemVinculoReais, r.totalInformeReais)) return null;
  if (r.totalInformeReais <= 0 || Math.abs(r.valorInformeLigadoReais / r.totalInformeReais - r.fracaoInformeLigada) > 1e-6) return null;
  const lotes = r.lotesPorEstado, valores = r.valorInformePorEstadoReais;
  if (!mapa(lotes, positivo) || !mapa(valores, naoNegativo)) return null;
  // Os dois mapas descrevem os mesmos lotes: as contagens fecham o total, e o estado "ligado" é o número de ligados.
  if (Object.values(lotes).reduce((s, n) => s + n, 0) !== r.lotesInforme || (lotes[LIGADO] ?? 0) !== r.lotesLigados) return null;
  if (Object.keys(valores).length !== Object.keys(lotes).length || Object.keys(valores).some(k => !Object.hasOwn(lotes, k))
    || !reaisIguais(valores[LIGADO] ?? 0, r.valorInformeLigadoReais)
    || !reaisIguais(somaReais(Object.values(valores)), r.totalInformeReais)
    || !reaisIguais(somaReais(Object.entries(valores).filter(([k]) => k !== LIGADO).map(([, v]) => v)), r.valorInformeSemVinculoReais)) return null;
  const linha = k => ({ estado: k, lotes: lotes[k], valor: Object.hasOwn(valores, k) ? valores[k] : null });
  const conhecidos = Object.keys(ESTADOS_DO_LOTE).filter(k => Object.hasOwn(lotes, k)).map(k => ({ ...linha(k), rotulo: ESTADOS_DO_LOTE[k] }));
  const outros = Object.keys(lotes).filter(k => !Object.hasOwn(ESTADOS_DO_LOTE, k)).sort()
    .map(k => ({ ...linha(k), rotulo: 'Estado não reconhecido pela tela' }));
  return {
    conteudoSha256: r.conteudoSha256, revisadoEm: r.revisadoEm, informe, relatorio, cadastroCri,
    lotesInforme: r.lotesInforme, lotesLigados: r.lotesLigados, lotesSemVinculo: r.lotesSemVinculo,
    linhasRelatorio: r.linhasRelatorio, linhasRelatorioSemVinculo: r.linhasRelatorioSemVinculo,
    totalInformeReais: r.totalInformeReais, valorInformeLigadoReais: r.valorInformeLigadoReais, valorInformeSemVinculoReais: r.valorInformeSemVinculoReais,
    fracaoInformeLigada: r.fracaoInformeLigada, totalRelatorioMilhoes: r.totalRelatorioMilhoes, estados: [...conhecidos, ...outros],
  };
}

/**
 * Estado da conciliação da competência pedida ("AAAA-MM"):
 * - { estado: 'erro-consulta' | 'sem-api' | 'nao-disponivel' | 'invalido' } (ver conferirConsulta). 404 é tanto
 *   "fundo fora deste contrato" quanto "competência sem fontes validadas": a API não distingue, e a tela também não;
 * - { estado: 'sem-resumo', situacao, rotulo, textura, competencia, dataReferencia }: a API respondeu sem resumo
 *   revisado. Situação fora do contrato cai aqui como "não reconhecida"; um `resumo` que venha junto é ignorado;
 * - { estado: 'com-dados', situacao: 'REVISADO', rotulo, textura, competencia, dataReferencia, resumo }.
 * Competência pedida malformada, resposta de outro mês, ou REVISADO com resumo fora do formato → 'invalido'.
 */
export function validarConciliacaoDaCompetencia(dados, ticker, competencia, modo, ficha) {
  if (!competenciaValida(competencia)) return { estado: 'invalido', motivo: 'competencia-malformada' };
  const semResposta = conferirConsulta(dados, ticker, modo);
  if (semResposta) return semResposta;
  const dataReferencia = dados.dataReferencia;
  if (!dataValida(dataReferencia)) return { estado: 'invalido', motivo: 'formato' };
  if (ficha && (ficha.ticker !== ticker || ficha.trimestral?.dataReferencia !== dataReferencia))
    return { estado: 'invalido', motivo: 'fonte-da-ficha' };
  // Conciliação de um mês nunca é apresentada como a de outro.
  if (dataReferencia.slice(0, 7) !== competencia) return { estado: 'invalido', motivo: 'outra-competencia' };
  const conhecida = typeof dados.situacao === 'string' && Object.hasOwn(SITUACOES_DA_CONCILIACAO, dados.situacao);
  if (!conhecida) return { estado: 'sem-resumo', situacao: null, ...SITUACAO_NAO_RECONHECIDA, competencia, dataReferencia };
  const s = SITUACOES_DA_CONCILIACAO[dados.situacao];
  if (dados.situacao !== 'REVISADO') return { estado: 'sem-resumo', situacao: dados.situacao, ...s, competencia, dataReferencia };
  const resumo = conferirResumo(dados.resumo, dataReferencia);
  if (!resumo) return { estado: 'invalido', motivo: 'resumo-fora-do-contrato' };
  if (!mesmaFonteFicha({ ...resumo.informe, dataReferencia }, ficha, ticker))
    return { estado: 'invalido', motivo: 'fonte-da-ficha' };
  return { estado: 'com-dados', situacao: 'REVISADO', ...s, competencia, dataReferencia, resumo };
}

/** Definição que abre a peça em todos os estados (o termo vem no título da seção). Não cita sigla de documento. */
export const O_QUE_E_NA_COMPETENCIA = 'Conciliação é a ligação de cada linha do relatório do gestor a um título da carteira que o fundo declara à Comissão de Valores Mobiliários (CVM).';

/** O que cada situação sem resumo quer dizer, em uma frase. Nenhuma soa como "está tudo certo". */
const EXPLICACAO = Object.freeze({
  SEM_INFORME: 'Falta o informe trimestral deste mês.',
  SEM_CONCILIACAO: 'O resultado desta conciliação ainda não foi importado.',
  PENDENTE_REVISAO: 'O resultado foi importado e aguarda a revisão de uma pessoa.',
  REVOGADO: 'A revisão que liberava este resumo foi revogada.',
  FONTES_DIVERGENTES_OU_DESATUALIZADAS: 'Um dos documentos mudou, foi substituído ou ganhou versão nova depois da conferência.',
});

/** Texto dos estados sem números: { carimbo, paragrafos }. O mês pedido não entra no texto do 404 nem dos erros. */
export function textosDaConciliacaoDaCompetencia(resultado) {
  if (resultado.motivo === 'fonte-da-ficha') return textoFonteDiferente();
  if (resultado.estado === 'nao-disponivel') return { carimbo: 'Conciliação não disponível para este mês', paragrafos: [
    'Não há conciliação deste fundo para o mês consultado.',
    'Ela depende de fontes validadas mês a mês e de um leitor próprio para o relatório de cada gestor.',
    'Sem ela, esta seção não diz quanto da carteira declarada aparece no relatório.'] };
  if (resultado.estado === 'sem-resumo') return { carimbo: resultado.rotulo, paragrafos: [
    `Competência (mês a que os números se referem): ${mes(resultado.competencia)}. Data de referência: ${dia(resultado.dataReferencia)}.`,
    EXPLICACAO[resultado.situacao] ?? 'A tela não reconhece a situação informada e a trata como não revisada.',
    'O resumo só aparece depois de uma revisão explícita das fontes. Nesta situação, nenhum número é exibido nem estimado.'] };
  return textosComuns(resultado.estado);
}

/** Caminho da consulta para a ficha: consultar(caminhoDaConciliacaoDaCompetencia(ticker, '2026-09')). */
export function caminhoDaConciliacaoDaCompetencia(ticker, competencia) {
  return competenciaValida(competencia) ? `/api/fundos/papel/${ticker}/conciliacao/${competencia}` : null;
}
