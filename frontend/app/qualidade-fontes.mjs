// Indicadores de atualização de recortes, não classificação de crédito.
// Rejeitar a resposta inteira em vez de exibir um estado positivo de um recorte
// cuja identidade, competência, fonte ou flags não puderam ser interpretadas.
import { FUNDOS_PAPEL, tickerValido } from './fundos-papel.mjs';

export const ROTA_QUALIDADE_FONTES = '/api/v1/operacao/qualidade';
export const FONTES = Object.freeze({
  mensal: 'CVM_INFORME_FII_MENSAL',
  trimestral: 'CVM_INFORME_FII_TRIMESTRAL',
  resultadoTrimestral: 'CVM_RESULTADO_FII_TRIMESTRAL',
  cri: 'CVM_INFORME_CRI_MENSAL',
  cra: 'CVM_INFORME_CRA_MENSAL',
});
export const ROTULOS_ESTADO = Object.freeze({
  SEM_DADOS: 'Sem dados importados',
  SEM_POSICOES: 'Informe sem posições',
  DATA_FUTURA: 'Data de referência futura',
  FONTE_CONTESTADA: 'Fonte contestada',
  DEFASADO: 'Competência anterior à meta',
  NA_META: 'Competência na meta',
});
const SITUACOES = Object.freeze({
  SEM_DADOS: 'Recortes sem dados',
  ATENCAO: 'Recortes exigem atenção',
  RECORTES_NA_META: 'Recortes na meta de competência',
});
export const ROTULOS_EVIDENCIA_LOCAL = Object.freeze({
  SEM_REGISTRO_LOCAL: 'Sem registro local',
  EVIDENCIA_LOCAL_PARCIAL: 'Evidência local parcial',
  INCONSISTENTE_LOCAL: 'Registros locais inconsistentes',
  FONTE_CONTESTADA: 'Fonte contestada',
});
export const ROTULOS_VIGENCIA_LOCAL = Object.freeze({
  SEM_LOTE: 'Sem lote registrado',
  VIGENTE: 'Arquivo local vigente',
  FONTE_DIVERGENTE: 'Arquivo divergente',
  FONTE_PENDENTE: 'Leitura do arquivo pendente',
});
const objeto = d => d !== null && typeof d === 'object' && !Array.isArray(d);
const margemValida = n => Number.isInteger(n) && n >= 1 && n <= 12;
const foraDoEscopo = new Set(['KNIP11', 'KNHY11', 'CVBI11', 'RURA11']);

// Não deixar Date.parse normalizar silenciosamente, por exemplo, 31/02.
function diaValido(d) {
  if (typeof d !== 'string' || !/^[1-9]\d{3}-(?:0[1-9]|1[0-2])-(?:0[1-9]|[12]\d|3[01])$/.test(d)) return false;
  const ms = Date.parse(d + 'T00:00:00Z');
  return Number.isFinite(ms) && new Date(ms).toISOString().slice(0, 10) === d;
}
function instanteValido(d) {
  if (typeof d !== 'string' || !/^\d{4}-\d{2}-\d{2}T(?:[01]\d|2[0-3]):[0-5]\d(?::[0-5]\d(?:\.\d{1,9})?)?(?:Z|[+-](?:0\d|1[0-7]):[0-5]\d|[+-]18:00)$/.test(d)) return false;
  return diaValido(d.slice(0, 10)) && Number.isFinite(Date.parse(d));
}
function alvo(hoje, margem, trimestral = false) {
  const [ano, mes] = hoje.split('-').map(Number);
  let m = ano * 12 + mes - margem - 1;
  if (trimestral) m -= (m % 12 + 1) % 3;
  return `${String(Math.floor(m / 12)).padStart(4, '0')}-${String(m % 12 + 1).padStart(2, '0')}`;
}

function indicador(d, chave, hoje, alvoEsperado) {
  if (!objeto(d) || d.fonte !== FONTES[chave] || typeof d.estado !== 'string' || !Object.hasOwn(ROTULOS_ESTADO, d.estado)
      || d.competenciaAlvo !== alvoEsperado || typeof d.fonteContestada !== 'boolean') return null;
  const { fonte, estado, dataReferencia, coletadoEm, competenciaAlvo, fonteContestada, defasado } = d;
  if (dataReferencia === null) {
    if (coletadoEm !== null || defasado !== null) return null;
  } else {
    if (!diaValido(dataReferencia) || !instanteValido(coletadoEm)
        || defasado !== (dataReferencia.slice(0, 7) < competenciaAlvo)) return null;
  }
  // Mesma precedência da API. Uma fonte contestada pode não ter dado e
  // também pode estar defasada; ambas as condições ficam visíveis.
  const esperado = fonteContestada ? 'FONTE_CONTESTADA'
    : dataReferencia === null ? 'SEM_DADOS'
    : dataReferencia > hoje ? 'DATA_FUTURA'
    : estado === 'SEM_POSICOES' && chave === 'trimestral' ? 'SEM_POSICOES'
    : defasado ? 'DEFASADO' : 'NA_META';
  if (estado !== esperado) return null;
  return { fonte, estado, dataReferencia, coletadoEm, competenciaAlvo, fonteContestada, defasado };
}

// Contadores SQL chegam como números JSON. Valores fora da faixa de inteiros
// exatos, negativos, ausentes ou contraditórios não podem virar zeros.
const contador = n => Number.isSafeInteger(n) && n >= 0;
const chavesRadar = [
  'emissoesDeclaradasNoLote', 'emissoesPersistidas', 'emissoesSemRegistroAtivoPassivo',
  'emissoesSemRegistroCreditos', 'classesDeclaradasNoLote', 'classesPersistidas', 'classesSemCodigoCetip',
];
const chavesEventos = [
  'eventosRegistrados', 'eventosSemVersao', 'eventosUltimaVersaoCancelada', 'eventosSemMesmoArquivoDeIdentidade',
  'eventosComFonteMensalBloqueada', 'eventosComPdfFonteDivergente', 'arquivosFonteVersionados', 'documentosFonteComMultiplosHashes',
];
const chavesPdfs = ['pdfsAtivosGuardados', 'pdfsAtivosIlegiveis', 'pdfsAtivosSemTextoExtraido', 'pdfsAtivosSemNenhumaVerificacao'];
const selecionar = (d, ks) => Object.fromEntries(ks.map(k => [k, d[k]]));
const estadoValido = d => objeto(d) && typeof d.estado === 'string' && Object.hasOwn(ROTULOS_EVIDENCIA_LOCAL, d.estado);

function evidenciaRadar(d, recorte) {
  if (!estadoValido(d) || typeof d.vigenciaFonte !== 'string' || !Object.hasOwn(ROTULOS_VIGENCIA_LOCAL, d.vigenciaFonte)
      || d.competencia !== recorte.dataReferencia) return null;
  const { estado, competencia, vigenciaFonte, hashSemanticoRegistrado } = d;
  const campos = selecionar(d, chavesRadar);
  if (competencia === null) {
    if (estado !== 'SEM_REGISTRO_LOCAL' || vigenciaFonte !== 'SEM_LOTE' || hashSemanticoRegistrado !== null
      || !chavesRadar.every(k => d[k] === null) || recorte.fonteContestada) return null;
  } else {
    const contestada = vigenciaFonte === 'FONTE_DIVERGENTE' || vigenciaFonte === 'FONTE_PENDENTE';
    if (!diaValido(competencia) || vigenciaFonte === 'SEM_LOTE' || contestada !== recorte.fonteContestada
      || typeof hashSemanticoRegistrado !== 'boolean' || !chavesRadar.every(k => contador(d[k]))
      || d.emissoesSemRegistroAtivoPassivo > d.emissoesPersistidas || d.emissoesSemRegistroCreditos > d.emissoesPersistidas
      || d.classesSemCodigoCetip > d.classesPersistidas) return null;
    const esperado = contestada ? 'FONTE_CONTESTADA'
      : d.emissoesDeclaradasNoLote !== d.emissoesPersistidas || d.classesDeclaradasNoLote !== d.classesPersistidas
        ? 'INCONSISTENTE_LOCAL' : 'EVIDENCIA_LOCAL_PARCIAL';
    if (estado !== esperado) return null;
  }
  return { estado, competencia, vigenciaFonte, ...campos, hashSemanticoRegistrado };
}

function evidenciaEventos(d) {
  if (!estadoValido(d) || !chavesEventos.every(k => contador(d[k]))) return null;
  const { estado, eventosRegistrados: n, eventosSemVersao: sem, eventosUltimaVersaoCancelada: canc,
    eventosSemMesmoArquivoDeIdentidade: identidade, eventosComFonteMensalBloqueada: bloqueada,
    eventosComPdfFonteDivergente: pdf, arquivosFonteVersionados: arquivos, documentosFonteComMultiplosHashes: multiplos,
    ultimoRegistroEm } = d;
  // Os subconjuntos podem se sobrepor. Somente sem versão e versão
  // cancelada são necessariamente disjuntos. PDF divergente tem versão.
  if (sem > n || canc > n - sem || identidade > n || bloqueada > n || pdf > n - sem
      || multiplos > Math.floor(arquivos / 2)
      || (n === sem ? ultimoRegistroEm !== null : !instanteValido(ultimoRegistroEm))) return null;
  const esperado = bloqueada || identidade || multiplos ? 'FONTE_CONTESTADA'
    : sem ? 'INCONSISTENTE_LOCAL' : n === 0 && arquivos === 0 ? 'SEM_REGISTRO_LOCAL' : 'EVIDENCIA_LOCAL_PARCIAL';
  if (estado !== esperado) return null;
  return { estado, ...selecionar(d, chavesEventos), ultimoRegistroEm };
}

function evidenciaPdfs(d) {
  if (!estadoValido(d) || !chavesPdfs.every(k => contador(d[k]))) return null;
  const { estado, pdfsAtivosGuardados: n, pdfsAtivosIlegiveis: ileg, pdfsAtivosSemTextoExtraido: vazios,
    pdfsAtivosSemNenhumaVerificacao: semVerificacao, ultimoDownloadEm } = d;
  if (ileg > n || vazios > n - ileg || semVerificacao > n
      || (n === 0 ? ultimoDownloadEm !== null : !instanteValido(ultimoDownloadEm))) return null;
  if (estado !== (n === 0 ? 'SEM_REGISTRO_LOCAL' : 'EVIDENCIA_LOCAL_PARCIAL')) return null;
  return { estado, ...selecionar(d, chavesPdfs), ultimoDownloadEm };
}

function evidenciasLocais(d, cri, cra) {
  if (!Object.hasOwn(d, 'evidenciasLocais')) return { modo: 'ausente' };
  const e = d.evidenciasLocais;
  const invalido = { modo: 'invalido' };
  if (!objeto(e) || e.coberturaExternaNaoVerificada !== true || e.falhasAntesDeRegistroNaoMedidas !== true) return invalido;
  const rCri = evidenciaRadar(e.cri, cri), rCra = evidenciaRadar(e.cra, cra);
  const eventos = evidenciaEventos(e.eventos), pdfsAlertas = evidenciaPdfs(e.pdfsAlertas);
  if (!rCri || !rCra || !eventos || !pdfsAlertas) return invalido;
  return { modo: 'api', dados: { coberturaExternaNaoVerificada: true, falhasAntesDeRegistroNaoMedidas: true,
    cri: rCri, cra: rCra, eventos, pdfsAlertas } };
}

export function qualidadeDasFontes(resposta) {
  const invalida = { modo: 'indisponivel' };
  if (resposta?.modo !== 'api') return invalida;
  const d = resposta.dados;
  if (!objeto(d) || !diaValido(d.avaliadoEm) || !margemValida(d.atrasoMensalMeses)
      || !margemValida(d.atrasoTrimestralMeses) || typeof d.situacao !== 'string' || !Object.hasOwn(SITUACOES, d.situacao)
      || d.coberturaIntegralNaoVerificada !== true || d.coberturaEventos !== 'NAO_MEDIDA'
      || d.coberturaDividendosGerenciais !== 'NAO_MEDIDA' || !Array.isArray(d.fundos)
      || !d.fundos.length) return invalida;
  const mensal = alvo(d.avaliadoEm, d.atrasoMensalMeses);
  const trimestral = alvo(d.avaliadoEm, d.atrasoTrimestralMeses, true);
  const fundos = [];
  const tickers = new Set();
  for (const f of d.fundos) {
    if (!objeto(f) || !tickerValido(f.ticker) || foraDoEscopo.has(f.ticker) || tickers.has(f.ticker)) return invalida;
    tickers.add(f.ticker);
    const indicadores = [
      indicador(f.mensal, 'mensal', d.avaliadoEm, mensal),
      indicador(f.trimestral, 'trimestral', d.avaliadoEm, trimestral),
      indicador(f.resultadoTrimestral, 'resultadoTrimestral', d.avaliadoEm, trimestral),
    ];
    if (indicadores.includes(null)) return invalida;
    fundos.push({ ticker: f.ticker, mensal: indicadores[0], trimestral: indicadores[1], resultadoTrimestral: indicadores[2] });
  }
  // Não aceitar resumo otimista de lista truncada: o catálogo conhecido
  // deve estar presente; futuros fundos podem ser adicionados pela API.
  if (!FUNDOS_PAPEL.every(f => tickers.has(f.ticker))) return invalida;
  const cri = indicador(d.cri, 'cri', d.avaliadoEm, mensal);
  const cra = indicador(d.cra, 'cra', d.avaliadoEm, mensal);
  if (!cri || !cra) return invalida;
  const indicadores = fundos.flatMap(f => [f.mensal, f.trimestral, f.resultadoTrimestral]).concat(cri, cra);
  const situacao = indicadores.every(i => i.estado === 'SEM_DADOS') ? 'SEM_DADOS'
    : indicadores.every(i => i.estado === 'NA_META') ? 'RECORTES_NA_META' : 'ATENCAO';
  if (situacao !== d.situacao) return invalida;
  return { modo: 'api', dados: { avaliadoEm: d.avaliadoEm, atrasoMensalMeses: d.atrasoMensalMeses,
    atrasoTrimestralMeses: d.atrasoTrimestralMeses, situacao,
    rotuloSituacao: SITUACOES[situacao], coberturaIntegralNaoVerificada: true,
    coberturaEventos: 'NAO_MEDIDA', coberturaDividendosGerenciais: 'NAO_MEDIDA',
    fundos: fundos.sort((a, b) => a.ticker.localeCompare(b.ticker)), cri, cra,
    evidenciasLocais: evidenciasLocais(d, cri, cra) } };
}
