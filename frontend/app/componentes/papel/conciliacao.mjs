// Conciliação de carteira de UM fundo de papel. `dados` é EXATAMENTE a resposta de
// GET /api/fundos/papel/{ticker}/conciliacao (docs/conciliacao-fii-papel-resumo-revisado.md):
// { ticker, dataReferencia, situacao, resumo }, com `resumo` nulo fora de REVISADO. Lógica pura; o desenho está em
// ConciliacaoCarteira.mjs. O que a tela usa de cada campo: docs/fundos-papel-pecas.md.
//
// Regras do contrato cumpridas aqui: nunca zero para situação sem resumo; relatório em MILHÕES de reais e informe em
// reais, sem somar nem comparar as duas unidades; fração de 0 a 1; `aviso` da API obrigatório; cobertura não é risco.
import { conferirConsulta, contagem, dataValida, dia, instanteValido, naoNegativo, sha256Valido, textoOuNulo, textosComuns, urlDe } from './fontes.mjs';

/** Situações do contrato, com a mensagem sugerida pelo backend e a textura do carimbo. */
export const SITUACOES_DA_CONCILIACAO = Object.freeze({
  SEM_INFORME: { rotulo: 'Sem informe trimestral importado', textura: 'tracejada' },
  SEM_CONCILIACAO: { rotulo: 'Conciliação ainda não importada para esta data', textura: 'tracejada' },
  PENDENTE_REVISAO: { rotulo: 'Conciliação aguardando revisão explícita', textura: 'tracejada' },
  REVOGADO: { rotulo: 'Revisão revogada; resumo indisponível', textura: 'hachura' },
  FONTES_DIVERGENTES_OU_DESATUALIZADAS: { rotulo: 'Fontes ou resultado alterados; nova verificação necessária', textura: 'hachura' },
  REVISADO: { rotulo: 'Resumo revisado das fontes coletadas', textura: 'cheia' },
});
/** Situação que a tela não conhece: nunca é tratada como revisada. */
export const SITUACAO_NAO_RECONHECIDA = Object.freeze({ rotulo: 'Situação não reconhecida; resumo não exibido', textura: 'tracejada' });

/** Classes de tranche do motor, na ordem do contrato. São descrições, não causas nem graus de risco. */
export const CLASSES_DE_TRANCHE = Object.freeze({
  IGUAL: 'Valor igual no arredondamento',
  DESLOCAMENTO_COMUM: 'Deslocamento comum (descrição, não prova de causa)',
  REPARTICAO_ENTRE_CODIGOS: 'Repartição entre códigos',
  DIVERGE: 'Diverge',
  SEM_LOTE_NO_INFORME: 'Sem lote no informe',
  NAO_REPARTIDA: 'Não repartida (comparada só pela soma)',
});

/** A frase que acompanha qualquer número da conciliação, além do aviso que vem da API. */
export const LIMITE_DA_LIGACAO = 'Ligação por código não confirma igualdade de valor nem ausência de risco.';

const versao = v => Number.isSafeInteger(v) && v > 0;

/** Resumo conferido ou null. Qualquer campo fora do contrato recusa o resumo inteiro: nenhum número é desenhado. */
function conferirResumo(r, ticker, dataReferencia) {
  if (!r || typeof r !== 'object' || r.ticker !== ticker || r.dataReferencia !== dataReferencia) return null;
  const aviso = textoOuNulo(r.aviso);
  const urlInforme = urlDe(r.informe?.url, 'dados.cvm.gov.br'), urlRelatorio = urlDe(r.relatorio?.url, 'fnet.bmfbovespa.com.br');
  if (!aviso || !urlInforme || !urlRelatorio) return null;
  if (!versao(r.versaoConciliacao) || !sha256Valido(r.conteudoSha256) || !instanteValido(r.revisadoEm)) return null;
  if (!versao(r.informe.versao) || !sha256Valido(r.informe.sha256) || !sha256Valido(r.informe.conteudoSha256) || !instanteValido(r.informe.coletadoEm)) return null;
  if (!versao(r.relatorio.versao) || !versao(r.relatorio.documentoId) || !sha256Valido(r.relatorio.sha256) || !instanteValido(r.relatorio.coletadoEm)) return null;
  const reais = [r.totalInformeReais, r.valorInformeLigadoReais, r.valorInformeNaoLigadoReais];
  const milhoes = [r.totalRelatorioMilhoes, r.valorLinhasAgrupadasMilhoes];
  if (![...reais, ...milhoes].every(naoNegativo)) return null;
  if (!Number.isFinite(r.fracaoInformeLigada) || r.fracaoInformeLigada < 0 || r.fracaoInformeLigada > 1) return null;
  // Coerência dentro da mesma unidade (reais do informe): as partes fecham o total e a fração bate com elas.
  if (Math.abs(r.valorInformeLigadoReais + r.valorInformeNaoLigadoReais - r.totalInformeReais) > 0.01) return null;
  if (r.totalInformeReais <= 0 || Math.abs(r.valorInformeLigadoReais / r.totalInformeReais - r.fracaoInformeLigada) > 1e-6) return null;
  if (r.valorLinhasAgrupadasMilhoes > r.totalRelatorioMilhoes) return null;
  if (![r.lotesLigados, r.lotesSemChave, r.lotesSemLinha, r.linhasAgrupadas].every(contagem)) return null;
  const mapa = r.tranchesPorClasse;
  if (!mapa || typeof mapa !== 'object' || Array.isArray(mapa) || !Object.values(mapa).every(contagem)) return null;
  if (!Array.isArray(r.divergencias) || !r.divergencias.every(d => d && textoOuNulo(d.codigo) && Number.isSafeInteger(d.ordemRelatorio)
    && d.ordemRelatorio > 0 && naoNegativo(d.relatorioMilhoes) && naoNegativo(d.informeReais))) return null;
  // A lista de divergências traz só as tranches DIVERGE: tem de bater com a contagem dessa classe.
  if ((mapa.DIVERGE ?? 0) !== r.divergencias.length) return null;
  const conhecidas = Object.keys(CLASSES_DE_TRANCHE).filter(k => Object.hasOwn(mapa, k)).map(k => ({ classe: k, rotulo: CLASSES_DE_TRANCHE[k], tranches: mapa[k] }));
  const naoReconhecidas = Object.keys(mapa).filter(k => !Object.hasOwn(CLASSES_DE_TRANCHE, k)).reduce((s, k) => s + mapa[k], 0);
  return {
    aviso, versaoConciliacao: r.versaoConciliacao, conteudoSha256: r.conteudoSha256, revisadoEm: r.revisadoEm,
    informe: { url: urlInforme, versao: r.informe.versao, sha256: r.informe.sha256, conteudoSha256: r.informe.conteudoSha256, coletadoEm: r.informe.coletadoEm },
    relatorio: { url: urlRelatorio, documentoId: r.relatorio.documentoId, versao: r.relatorio.versao, sha256: r.relatorio.sha256, coletadoEm: r.relatorio.coletadoEm },
    totalInformeReais: r.totalInformeReais, valorInformeLigadoReais: r.valorInformeLigadoReais, valorInformeNaoLigadoReais: r.valorInformeNaoLigadoReais,
    fracaoInformeLigada: r.fracaoInformeLigada, totalRelatorioMilhoes: r.totalRelatorioMilhoes, valorLinhasAgrupadasMilhoes: r.valorLinhasAgrupadasMilhoes,
    lotesLigados: r.lotesLigados, lotesSemChave: r.lotesSemChave, lotesSemLinha: r.lotesSemLinha, linhasAgrupadas: r.linhasAgrupadas,
    tranches: naoReconhecidas ? [...conhecidas, { classe: null, rotulo: 'Classe não reconhecida', tranches: naoReconhecidas }] : conhecidas,
    divergencias: r.divergencias.map(d => ({ codigo: d.codigo.trim(), ordemRelatorio: d.ordemRelatorio, relatorioMilhoes: d.relatorioMilhoes, informeReais: d.informeReais }))
      .sort((a, b) => a.ordemRelatorio - b.ordemRelatorio || a.codigo.localeCompare(b.codigo)),
  };
}

/**
 * Estado da conciliação:
 * - { estado: 'erro-consulta' | 'sem-api' | 'nao-disponivel' | 'invalido' } (ver conferirConsulta);
 * - { estado: 'sem-resumo', situacao, rotulo, textura, dataReferencia }: a API respondeu, mas não há resumo revisado.
 *   Situação fora do contrato cai aqui como "não reconhecida"; um `resumo` que venha junto é ignorado;
 * - { estado: 'com-dados', situacao: 'REVISADO', rotulo, textura, dataReferencia, resumo }.
 * REVISADO com resumo ausente, de outro fundo, de outra data ou fora do formato → 'invalido' (nunca desenha número).
 */
export function validarConciliacao(dados, ticker, modo, ficha) {
  const semResposta = conferirConsulta(dados, ticker, modo);
  if (semResposta) return semResposta;
  const dataReferencia = dados.dataReferencia === null || dados.dataReferencia === undefined ? null : dados.dataReferencia;
  if (dataReferencia !== null && !dataValida(dataReferencia)) return { estado: 'invalido', motivo: 'formato' };
  const conhecida = typeof dados.situacao === 'string' && Object.hasOwn(SITUACOES_DA_CONCILIACAO, dados.situacao);
  if (!conhecida) return { estado: 'sem-resumo', situacao: null, ...SITUACAO_NAO_RECONHECIDA, dataReferencia };
  const s = SITUACOES_DA_CONCILIACAO[dados.situacao];
  if (dados.situacao !== 'REVISADO') return { estado: 'sem-resumo', situacao: dados.situacao, ...s, dataReferencia };
  const resumo = dataReferencia ? conferirResumo(dados.resumo, ticker, dataReferencia) : null;
  if (!resumo) return { estado: 'invalido', motivo: 'resumo-fora-do-contrato' };
  // O resumo revisado precisa pertencer à mesma versão da carteira mostrada nesta ficha.
  if (ficha && (ficha.ticker !== ticker || !ficha.trimestral || dataReferencia !== ficha.trimestral.dataReferencia
    || resumo.informe.versao !== ficha.trimestral.versao || resumo.informe.sha256 !== ficha.trimestral.arquivoSha256
    || resumo.informe.conteudoSha256 !== ficha.trimestral.conteudoSha256
    || resumo.informe.url !== urlDe(ficha.trimestral.fonteUrl, 'dados.cvm.gov.br')))
    return { estado: 'invalido', motivo: 'fonte-da-ficha' };
  return { estado: 'com-dados', situacao: 'REVISADO', ...s, dataReferencia, resumo };
}

/** Definição que abre a peça em todos os estados: o título da seção traz o termo, e a explicação vem logo depois. */
export const O_QUE_E = 'Conciliação é a ligação de cada linha do relatório do gestor a um título da carteira que o fundo declara à Comissão de Valores Mobiliários (CVM).';

/** Texto dos estados sem números: { carimbo, paragrafos }. Nenhum deles mostra zero nem soa como "sem problemas". */
export function textosDaConciliacao(resultado) {
  if (resultado.motivo === 'fonte-da-ficha') return { carimbo: 'Informe diferente do exibido na ficha', paragrafos: [
    'A conciliação retornou dados de outra referência ou versão da carteira exibida.',
    'Isso pode ocorrer se o informe for atualizado entre as consultas. Nenhum número foi combinado. Atualize a página para conferir novamente.'] };
  if (resultado.estado === 'nao-disponivel') return { carimbo: 'Conciliação não disponível para este fundo', paragrafos: [
    'A conciliação da carteira não está disponível para este fundo.',
    'Ela depende de um leitor próprio para o relatório de cada gestor, que ainda não existe para este fundo.',
    'Sem ela, esta seção não diz quanto da carteira declarada aparece no relatório.'] };
  if (resultado.estado === 'sem-resumo') return { carimbo: resultado.rotulo, paragrafos: [
    resultado.dataReferencia ? `Data de referência: ${dia(resultado.dataReferencia)}.` : 'Não há data de referência: falta o informe trimestral.',
    'O resumo só aparece depois de uma revisão explícita das fontes. Nesta situação, nenhum número é exibido nem estimado.'] };
  return textosComuns(resultado.estado);
}
