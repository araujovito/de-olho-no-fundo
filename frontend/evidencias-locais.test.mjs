import { test } from 'node:test';
import assert from 'node:assert/strict';
import { qualidadeDasFontes } from './app/qualidade-fontes.mjs';
import { amostraEvidenciasLocais } from './scripts/amostras-evidencias-locais.mjs';
import { amostraQualidadeFontes } from './scripts/amostras-qualidade-fontes.mjs';

const validar = dados => qualidadeDasFontes({ modo: 'api', dados });
const inventario = dados => validar(dados).dados.evidenciasLocais;

test('extensão opcional distingue API antiga de inventário válido ou inválido', () => {
  assert.deepEqual(inventario(amostraQualidadeFontes()), { modo: 'ausente' });
  const d = amostraEvidenciasLocais();
  const r = inventario(d);
  assert.equal(r.modo, 'api');
  assert.equal(r.dados.cri.estado, 'INCONSISTENTE_LOCAL');
  assert.equal(r.dados.cra.estado, 'FONTE_CONTESTADA');
  assert.equal(r.dados.cra.hashSemanticoRegistrado, false);
  assert.equal(r.dados.eventos.estado, 'FONTE_CONTESTADA');
  assert.equal(r.dados.pdfsAlertas.estado, 'EVIDENCIA_LOCAL_PARCIAL');
  assert.equal(r.dados.coberturaExternaNaoVerificada, true);
  assert.equal(r.dados.falhasAntesDeRegistroNaoMedidas, true);
  d.evidenciasLocais = null;
  assert.deepEqual(inventario(d), { modo: 'invalido' });
  // Preserva indicadores legados já validados, sem inventar contagens.
  assert.equal(validar(d).dados.cri.estado, 'DATA_FUTURA');
});

test('zero registrado e null sem lote são distintos', () => {
  const e = inventario(amostraEvidenciasLocais('vazia')).dados;
  assert.equal(e.cri.estado, 'SEM_REGISTRO_LOCAL');
  assert.equal(e.cri.emissoesDeclaradasNoLote, null);
  assert.equal(e.cri.hashSemanticoRegistrado, null);
  assert.equal(e.eventos.eventosRegistrados, 0);
  assert.equal(e.eventos.ultimoRegistroEm, null);
  assert.equal(e.pdfsAlertas.pdfsAtivosGuardados, 0);
  const p = inventario(amostraEvidenciasLocais('parcial')).dados;
  assert.ok(Object.values(p).filter(x => x?.estado).every(x => x.estado === 'EVIDENCIA_LOCAL_PARCIAL'));
});

test('eventos com e sem registros/versionamento seguem estado e precedência do backend', () => {
  const d = amostraEvidenciasLocais('parcial');
  const e = d.evidenciasLocais.eventos;
  Object.assign(e, { eventosSemVersao: 1, estado: 'INCONSISTENTE_LOCAL' });
  assert.equal(inventario(d).dados.eventos.estado, 'INCONSISTENTE_LOCAL');
  Object.assign(e, { eventosSemMesmoArquivoDeIdentidade: 1, estado: 'FONTE_CONTESTADA' });
  assert.equal(inventario(d).dados.eventos.estado, 'FONTE_CONTESTADA');
  Object.assign(e, { eventosRegistrados: 0, eventosSemVersao: 0, eventosSemMesmoArquivoDeIdentidade: 0,
    eventosUltimaVersaoCancelada: 0, ultimoRegistroEm: null, estado: 'EVIDENCIA_LOCAL_PARCIAL' });
  assert.equal(inventario(d).dados.eventos.estado, 'EVIDENCIA_LOCAL_PARCIAL');
  assert.equal(inventario(d).dados.eventos.arquivosFonteVersionados, 18);
  Object.assign(e, { documentosFonteComMultiplosHashes: 1, estado: 'FONTE_CONTESTADA' });
  assert.equal(inventario(d).dados.eventos.estado, 'FONTE_CONTESTADA');
});

test('campo inválido não vira zero ou inventário com aparência de completo', () => {
  for (const mudar of [
    d => d.evidenciasLocais.coberturaExternaNaoVerificada = false,
    d => d.evidenciasLocais.falhasAntesDeRegistroNaoMedidas = undefined,
    d => d.evidenciasLocais.cri.competencia = '2026-09-01',
    d => d.evidenciasLocais.cri.vigenciaFonte = 'SEM_LOTE',
    d => d.evidenciasLocais.cri.estado = 'EVIDENCIA_LOCAL_PARCIAL',
    d => d.evidenciasLocais.cri.classesPersistidas = '225',
    d => d.evidenciasLocais.cri.emissoesSemRegistroCreditos = 149,
    d => d.evidenciasLocais.cri.classesSemCodigoCetip = 226,
    d => d.evidenciasLocais.cri.emissoesPersistidas = -1,
    d => d.evidenciasLocais.cri.hashSemanticoRegistrado = null,
    d => d.evidenciasLocais.cra.vigenciaFonte = 'VIGENTE',
    d => d.evidenciasLocais.eventos.eventosSemVersao = 11,
    d => d.evidenciasLocais.eventos.eventosComPdfFonteDivergente = 12,
    d => d.evidenciasLocais.eventos.eventosComFonteMensalBloqueada = 13,
    d => d.evidenciasLocais.eventos.arquivosFonteVersionados = 1,
    d => d.evidenciasLocais.eventos.ultimoRegistroEm = null,
    d => d.evidenciasLocais.pdfsAlertas.pdfsAtivosSemNenhumaVerificacao = 25,
    d => d.evidenciasLocais.pdfsAlertas.pdfsAtivosSemTextoExtraido = 23,
    d => d.evidenciasLocais.pdfsAlertas.ultimoDownloadEm = 'data inválida',
    d => d.evidenciasLocais.pdfsAlertas.pdfsAtivosGuardados = Number.MAX_SAFE_INTEGER + 1,
    d => d.evidenciasLocais.pdfsAlertas.estado = { toString: null },
    d => delete d.evidenciasLocais.pdfsAlertas.pdfsAtivosIlegiveis,
  ]) {
    const d = amostraEvidenciasLocais();
    mudar(d);
    assert.deepEqual(inventario(d), { modo: 'invalido' }, String(mudar));
  }
});

test('não divulga campos desconhecidos e rejeita zeros inventados para lote ausente', () => {
  const d = amostraEvidenciasLocais();
  d.evidenciasLocais.eventos.documentos = [{ nome: 'sigilo-ficticio', hash: 'ficticio' }];
  d.evidenciasLocais.cri.valor = 100;
  assert.ok(!JSON.stringify(inventario(d)).includes('ficticio'));
  assert.equal(Object.hasOwn(inventario(d).dados.cri, 'valor'), false);
  const vazio = amostraEvidenciasLocais('vazia');
  vazio.evidenciasLocais.cri.emissoesPersistidas = 0;
  assert.deepEqual(inventario(vazio), { modo: 'invalido' });
});
