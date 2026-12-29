// Inventário sintético separado da amostra legada. Não contém ativos,
// devedores, documentos identificáveis ou valores de investimento.
import { amostraQualidadeFontes } from './amostras-qualidade-fontes.mjs';

function radar(competencia, extras = {}) {
  return { estado: 'EVIDENCIA_LOCAL_PARCIAL', competencia, vigenciaFonte: 'VIGENTE',
    emissoesDeclaradasNoLote: 150, emissoesPersistidas: 150, emissoesSemRegistroAtivoPassivo: 5,
    emissoesSemRegistroCreditos: 7, classesDeclaradasNoLote: 225, classesPersistidas: 225,
    classesSemCodigoCetip: 8, hashSemanticoRegistrado: true, ...extras };
}
function semRadar() {
  return { estado: 'SEM_REGISTRO_LOCAL', competencia: null, vigenciaFonte: 'SEM_LOTE',
    emissoesDeclaradasNoLote: null, emissoesPersistidas: null, emissoesSemRegistroAtivoPassivo: null,
    emissoesSemRegistroCreditos: null, classesDeclaradasNoLote: null, classesPersistidas: null,
    classesSemCodigoCetip: null, hashSemanticoRegistrado: null };
}

export function amostraEvidenciasLocais(modo = 'mista') {
  const d = amostraQualidadeFontes(modo === 'vazia' ? 'vazia' : 'mista');
  const vazio = modo === 'vazia';
  const parcial = modo === 'parcial';
  const registro = '2026-12-28T12:30:45.123456Z';
  // A base real usa o primeiro dia do mês para CRI/CRA.
  if (!vazio) {
    d.cri.dataReferencia = '2027-01-01';
    d.cra.dataReferencia = '2026-09-01';
    if (!parcial) Object.assign(d.cra, { estado: 'FONTE_CONTESTADA', fonteContestada: true });
  }
  d.evidenciasLocais = {
    coberturaExternaNaoVerificada: true, falhasAntesDeRegistroNaoMedidas: true,
    cri: vazio ? semRadar() : radar(d.cri.dataReferencia, parcial ? {} : {
      estado: 'INCONSISTENTE_LOCAL', emissoesPersistidas: 148,
    }),
    cra: vazio ? semRadar() : radar(d.cra.dataReferencia, parcial ? {} : {
      estado: 'FONTE_CONTESTADA', vigenciaFonte: 'FONTE_PENDENTE', hashSemanticoRegistrado: false,
    }),
    eventos: { estado: vazio ? 'SEM_REGISTRO_LOCAL' : parcial ? 'EVIDENCIA_LOCAL_PARCIAL' : 'FONTE_CONTESTADA',
      eventosRegistrados: vazio ? 0 : 12, eventosSemVersao: vazio || parcial ? 0 : 1,
      eventosUltimaVersaoCancelada: vazio ? 0 : 2, eventosSemMesmoArquivoDeIdentidade: vazio || parcial ? 0 : 3,
      eventosComFonteMensalBloqueada: vazio || parcial ? 0 : 2,
      eventosComPdfFonteDivergente: vazio || parcial ? 0 : 1, arquivosFonteVersionados: vazio ? 0 : 18,
      documentosFonteComMultiplosHashes: vazio || parcial ? 0 : 1,
      ultimoRegistroEm: vazio ? null : registro },
    pdfsAlertas: { estado: vazio ? 'SEM_REGISTRO_LOCAL' : 'EVIDENCIA_LOCAL_PARCIAL',
      pdfsAtivosGuardados: vazio ? 0 : 24, pdfsAtivosIlegiveis: vazio ? 0 : 2,
      pdfsAtivosSemTextoExtraido: vazio ? 0 : 3, pdfsAtivosSemNenhumaVerificacao: vazio ? 0 : 5,
      ultimoDownloadEm: vazio ? null : registro },
  };
  return d;
}
