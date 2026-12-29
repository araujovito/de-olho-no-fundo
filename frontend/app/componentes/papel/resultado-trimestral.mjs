// Resultado trimestral oficial de UM fundo de papel. `dados` é EXATAMENTE a resposta de
// GET /api/v1/fundos/papel/{ticker}/dividendos/trimestral?de=AAAA-MM&ate=AAAA-MM (docs/api-dividendos-fiis-papel.md,
// seção "Resultado trimestral CVM dos nove FIIs"; DTO em backend/.../ResultadosTrimestraisFii.java, com os valores de
// ResultadoFiiCvm.Valores). Lógica pura; o desenho está em ResultadoTrimestral.mjs. O que a tela usa de cada campo:
// docs/fundos-papel-pecas.md.
//
// Regras do contrato cumpridas aqui: a série é a do informe trimestral da CVM e não se mistura com a série mensal do
// relatório do gestor (distribuicao.mjs); nenhuma cobertura é calculada, porque as rubricas do mesmo informe podem
// cobrir períodos diferentes; campo em branco no informe vem nulo e continua nulo; o sinal publicado é preservado;
// trimestre sem informe ou sem resultado na versão vigente não reaproveita número de versão anterior.
import { competenciaValida, conferirConsulta, dataValida, instanteValido, sha256Valido, textoOuNulo, urlDe } from './fontes.mjs';

/** Rubricas do informe, na ordem do DTO. Todas em reais, do fundo inteiro (não por cota). */
export const CAMPOS_DO_TRIMESTRE = Object.freeze([
  ['resultadoContabilTrimestralReais', 'Resultado contábil do trimestre'],
  ['resultadoFinanceiroTrimestralReais', 'Resultado financeiro do trimestre'],
  ['resultadoFinanceiroAcumuladoReais', 'Resultado financeiro acumulado'],
  ['parcelaRendimentoRetidoReais', 'Parcela de rendimento retida'],
  ['rendimentosDeclaradosReais', 'Rendimentos declarados'],
  ['rendimentosPagosAntecipadamenteReais', 'Rendimentos pagos antecipadamente'],
  ['rendimentoLiquidoAPagarReais', 'Rendimento líquido a pagar'],
]);

export const DECLARADO = 'DECLARADO';
/** Situações sem número, em frase. Situação que a tela não conhece nunca é tratada como declarada. */
export const LACUNAS_DO_TRIMESTRE = Object.freeze({
  SEM_INFORME: 'sem informe trimestral importado',
  FONTE_TRIMESTRAL_CONTESTADA: 'fonte do informe contestada; resultados da versão antiga suspensos',
  DATAS_DIVERGENTES_NO_MES: 'mais de uma data de referência no mês; nenhum resultado foi escolhido ou somado',
  SEM_RESULTADO_NA_VERSAO_VIGENTE: 'a versão vigente do informe não traz o resultado, e o de versão anterior não é reaproveitado',
});
export const SITUACAO_NAO_RECONHECIDA = 'situação não reconhecida pela tela; nenhum número é exibido';

const versao = v => Number.isSafeInteger(v) && v > 0;
const MESES_DE_FECHAMENTO = ['03', '06', '09', '12'];
/** Data válida em março, junho, setembro ou dezembro; o dia publicado é preservado. */
export function fimDeTrimestre(data) {
  return dataValida(data) && MESES_DE_FECHAMENTO.includes(data.slice(5, 7));
}

function conferirFonte(f) {
  const url = urlDe(f?.url, 'dados.cvm.gov.br');
  if (!url) return null;
  return { url, arquivo: textoOuNulo(f.arquivo), sha256: sha256Valido(f.sha256) ? f.sha256 : null,
    registro: versao(f.registro) ? f.registro : null, coletadoEm: instanteValido(f.coletadoEm) ? f.coletadoEm : null };
}

/** Os sete campos, cada um número finito ou nulo. Campo ausente ou de outro tipo recusa o trimestre. */
function conferirValores(v) {
  if (!v || typeof v !== 'object' || Array.isArray(v)) return null;
  const saida = {};
  for (const [chave] of CAMPOS_DO_TRIMESTRE) {
    if (v[chave] === null) saida[chave] = null;
    else if (Number.isFinite(v[chave])) saida[chave] = v[chave];
    else return null;
  }
  return saida;
}

/**
 * Trimestre conferido: { dataReferencia, tipo: 'declarado', versao, valores, fonte } | { tipo: 'lacuna', situacao,
 * versao, frase } | { tipo: 'descartado' } (declarado sem arquivo oficial ou com valores fora do formato), ou null
 * quando nem a data de referência serve (a resposta inteira é recusada).
 */
function conferirTrimestre(t) {
  if (!t || typeof t !== 'object' || !fimDeTrimestre(t.dataReferencia)) return null;
  const base = { dataReferencia: t.dataReferencia };
  if (t.situacao === DECLARADO) {
    const valores = conferirValores(t.valores), fonte = conferirFonte(t.fonte);
    // Número sem o arquivo oficial de onde saiu, ou sem versão, não entra na tela.
    if (!valores || !fonte || !versao(t.versao)) return { ...base, tipo: 'descartado' };
    return { ...base, tipo: 'declarado', versao: t.versao, valores, fonte };
  }
  const conhecida = typeof t.situacao === 'string' && Object.hasOwn(LACUNAS_DO_TRIMESTRE, t.situacao);
  // `valores` e `fonte` que venham junto de uma situação sem resultado são ignorados: nunca viram número.
  return { ...base, tipo: 'lacuna', situacao: conhecida ? t.situacao : null, versao: versao(t.versao) ? t.versao : null,
    frase: conhecida ? LACUNAS_DO_TRIMESTRE[t.situacao] : SITUACAO_NAO_RECONHECIDA };
}

/**
 * Estado da série trimestral:
 * - { estado: 'erro-consulta' | 'sem-api' | 'nao-disponivel' | 'invalido' } (ver conferirConsulta);
 * - { estado: 'sem-resultado', de, ate, lacunas, descartados }: a API respondeu e nenhum trimestre tem resultado
 *   declarado com arquivo oficial; a tela lista os trimestres e o motivo, sem número;
 * - { estado: 'com-dados', de, ate, declarados, lacunas, descartados, arquivos }.
 * `de` e `ate` são a primeira e a última data de referência que vieram (a resposta não repete o intervalo pedido).
 * Unidade diferente de BRL, lista vazia, data fora de mês de fechamento ou mês repetido → 'invalido'.
 */
export function validarResultadoTrimestral(dados, ticker, modo) {
  const semResposta = conferirConsulta(dados, ticker, modo);
  if (semResposta) return semResposta;
  // A tela escreve "R$": outra unidade, ou nenhuma, e ela não sabe o que os números são.
  if (dados.unidade !== 'BRL') return { estado: 'invalido', motivo: 'unidade' };
  if (!Array.isArray(dados.trimestres) || dados.trimestres.length === 0) return { estado: 'invalido', motivo: 'formato' };
  const conferidos = dados.trimestres.map(conferirTrimestre);
  if (conferidos.includes(null)) return { estado: 'invalido', motivo: 'trimestres' };
  if (new Set(conferidos.map(t => t.dataReferencia.slice(0, 7))).size !== conferidos.length) return { estado: 'invalido', motivo: 'trimestres' };
  conferidos.sort((a, b) => a.dataReferencia.localeCompare(b.dataReferencia));
  const declarados = conferidos.filter(t => t.tipo === 'declarado'), lacunas = conferidos.filter(t => t.tipo === 'lacuna');
  const intervalo = { de: conferidos[0].dataReferencia, ate: conferidos.at(-1).dataReferencia, lacunas,
    descartados: conferidos.filter(t => t.tipo === 'descartado').length };
  if (declarados.length === 0) return { estado: 'sem-resultado', ...intervalo };
  const arquivos = [...new Map(declarados.map(t => [t.fonte.url + ' ' + t.fonte.sha256, t.fonte])).values()];
  return { estado: 'com-dados', ...intervalo, declarados, arquivos };
}

/**
 * Intervalo da consulta, sem relógio: os `quantos` trimestres fechados que terminam no trimestre de `referencia`
 * ("AAAA-MM" ou "AAAA-MM-DD", por exemplo a data do informe trimestral que a ficha já mostra). O backend aceita de 1 a
 * 12 trimestres e só meses de fechamento. Devolve { de, ate } em "AAAA-MM", ou null se a referência não serve.
 */
export function intervaloTrimestral(referencia, quantos = 8) {
  const mesRef = typeof referencia === 'string' ? referencia.slice(0, 7) : null;
  if (!competenciaValida(mesRef) || !Number.isSafeInteger(quantos) || quantos < 1 || quantos > 12) return null;
  const ano = Number(mesRef.slice(0, 4)), trimestre = Math.floor((Number(mesRef.slice(5)) - 1) / 3);
  // Mês que ainda não fechou o trimestre (janeiro, fevereiro, abril...) recua para o fechamento anterior.
  const fechado = Number(mesRef.slice(5)) % 3 === 0 ? ano * 4 + trimestre : ano * 4 + trimestre - 1;
  const texto = indice => Math.floor(indice / 4) + '-' + String((indice % 4) * 3 + 3).padStart(2, '0');
  return { de: texto(fechado - quantos + 1), ate: texto(fechado) };
}

/** Caminho da consulta para a ficha: consultar(caminhoDoResultadoTrimestral(ticker, dataDoInforme)). */
export function caminhoDoResultadoTrimestral(ticker, referencia, quantos = 8) {
  const i = intervaloTrimestral(referencia, quantos);
  return i ? `/api/v1/fundos/papel/${ticker}/dividendos/trimestral?de=${i.de}&ate=${i.ate}` : null;
}
