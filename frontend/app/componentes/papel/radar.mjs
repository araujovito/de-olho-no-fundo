// Radar documental de crédito de UM fundo de papel. `dados` é EXATAMENTE a resposta de
// GET /api/fundos/papel/{ticker}/radar-credito (docs/api-radar-credito-fiis-papel.md; DTO em
// backend/.../RadarCreditoFiiPapel.java). Lógica pura; o desenho está em RadarCredito.mjs. O que a tela usa de cada
// campo: docs/fundos-papel-pecas.md.
//
// Regras do contrato cumpridas aqui: as duas datas (trimestre do FII e competência mensal do CRI) saem juntas; `aviso`
// é obrigatório; montantes do lastro são da EMISSÃO e nunca são somados nem viram percentual; "sem sinal" não é
// adimplência; a situação do fundo é sempre "não verificado"; nada é agregado por emissor ou devedor; enum
// desconhecido vira "não verificado" ou "não reconhecido", nunca um estado bom.
import { cnpjValido } from '../../minha-lista.mjs';
import { conferirConsulta, contagem, dataValida, instanteValido, sha256Valido, textoOuNulo, textosComuns, urlDe } from './fontes.mjs';

/** Vínculo documental da posição com um registro de CRI. Só o primeiro é ligação confirmada. */
export const VINCULOS = Object.freeze({
  CONFIRMADO_CODIGO_CHAVE: { rotulo: 'Ligada por código e chave', textura: 'cheia' },
  SEM_CODIGO_DIRETO: { rotulo: 'Sem código direto no informe', textura: 'tracejada' },
  FORA_ESCOPO_CRA: { rotulo: 'Título do agronegócio, fora deste radar', textura: 'tracejada' },
  SEM_LOTE_CRI: { rotulo: 'Sem informes de CRI importados no mês', textura: 'tracejada' },
  SEM_REGISTRO_CRI: { rotulo: 'Código sem registro nos informes de CRI', textura: 'tracejada' },
  CODIGO_AMBIGUO: { rotulo: 'Código em mais de um registro', textura: 'hachura' },
  IDENTIDADE_DIVERGENTE: { rotulo: 'Identidade divergente entre os documentos', textura: 'hachura' },
});
export const VINCULO_NAO_RECONHECIDO = Object.freeze({ rotulo: 'Vínculo não reconhecido', textura: 'tracejada' });
export const LIGADA = 'CONFIRMADO_CODIGO_CHAVE';

/** O que a securitizadora declarou sobre a classe do título. Declaração, não prova de pagamento ao fundo. */
export const ESTADOS_DA_CLASSE = Object.freeze({
  ADIMPLENTE_DECLARADO: { rotulo: 'Declarada adimplente', textura: 'cheia' },
  EM_ATRASO_DECLARADO: { rotulo: 'Declarada em atraso', textura: 'hachura' },
  NAO_VERIFICADO: { rotulo: 'Não verificado', textura: 'tracejada' },
});
/** O que os campos do lastro da emissão trazem. "Sem sinal" não é adimplência. */
export const ESTADOS_DO_LASTRO = Object.freeze({
  SINAL_DECLARADO: { rotulo: 'Sinal declarado no lastro', textura: 'hachura' },
  SEM_SINAL_NOS_CAMPOS: { rotulo: 'Sem sinal nos campos consultados', textura: 'cheia' },
  NAO_VERIFICADO: { rotulo: 'Não verificado', textura: 'tracejada' },
  NAO_VERIFICADO_DIVERGENCIA: { rotulo: 'Não verificado: campos divergentes', textura: 'tracejada' },
});

/** Lacunas que a API lista, em frase. Código desconhecido aparece como veio, dito como não reconhecido. */
export const LACUNAS = Object.freeze({
  SEM_INFORME_TRIMESTRAL_NA_REFERENCIA: 'Não há informe trimestral importado para a data consultada.',
  SEM_LOTE_CRI_MES_CORRESPONDENTE: 'Os informes mensais de CRI desse mês não foram importados.',
  SEM_POSICOES_CRI_CRA_NO_INFORME: 'O informe trimestral não traz posições em CRI ou CRA.',
  POSICOES_SEM_VINCULO_CONFIRMADO: 'Há posições sem vínculo confirmado: sobre elas o radar não diz nada.',
  DECLARACOES_COM_DADOS_LIMITADOS_OU_DIVERGENTES: 'Há declarações com dados limitados ou divergentes, tratadas como não verificadas.',
});

/** Campos de montante do lastro, na ordem do DTO. Todos da emissão inteira, em reais. */
export const CAMPOS_DO_LASTRO = Object.freeze([
  ['creditos', 'Créditos'],
  ['creditosAVencerSemAtraso', 'A vencer, sem atraso'],
  ['creditosAVencerComAtraso', 'A vencer, com atraso'],
  ['creditosVencidos', 'Vencidos'],
  ['reducaoValorRecuperacao', 'Redução ao valor de recuperação'],
  ['parcelasAtraso', 'Parcelas em atraso'],
  ['naoPagos', 'Não pagos'],
]);

const numeroOuNulo = v => Number.isFinite(v) ? v : null;
const versao = v => Number.isSafeInteger(v) && v > 0;
const registro = v => Number.isSafeInteger(v) && v >= 2;
const numeroIdentico = (a, b) => typeof a === 'string' && typeof b === 'string' && /^[0-9]{1,30}$/.test(a)
  && /^[0-9]{1,30}$/.test(b) && BigInt(a) > 0n && BigInt(a) === BigInt(b);
// O código direto é único no texto do emissor. Não basta receber a enumeração de vínculo confirmado.
function codigoCriDireto(p) {
  if (typeof p.codigo !== 'string' || !/^\d{2}[A-L]\d{7}$/.test(p.codigo) || typeof p.emissor !== 'string') return false;
  const codigos = [...p.emissor.matchAll(/(?<![0-9A-Z])(\d{2}[A-L]\d{7}|CRA[0-9A-Z]{8})(?![0-9A-Z])/g)];
  return codigos.length === 1 && codigos[0][1] === p.codigo;
}
const proximoEmReais = (a, b) => Number.isFinite(a) && Number.isFinite(b)
  && Math.abs(a - b) <= Math.max(0.01, 8 * Number.EPSILON * Math.max(Math.abs(a), Math.abs(b)));
// Soma compensada para comparar valores de BigDecimal já convertidos em números JSON.
function somaPosicoes(posicoes) {
  let total = 0, erro = 0;
  for (const p of posicoes) { const y = p.valorFii - erro, t = total + y; erro = (t - total) - y; total = t; }
  return total;
}

function conferirFonteFii(f) {
  const url = urlDe(f?.fonteUrl, 'dados.cvm.gov.br');
  if (!url || !dataValida(f.dataReferencia) || !versao(f.versao) || !dataValida(f.dataEntrega)
    || f.dataEntrega < f.dataReferencia || !sha256Valido(f.arquivoSha256) || !instanteValido(f.coletadoEm)
    || !textoOuNulo(f.arquivosCsv)) return null;
  return { url, dataReferencia: f.dataReferencia, versao: f.versao, dataEntrega: dataValida(f.dataEntrega) ? f.dataEntrega : null,
    sha256: sha256Valido(f.arquivoSha256) ? f.arquivoSha256 : null, coletadoEm: instanteValido(f.coletadoEm) ? f.coletadoEm : null,
    arquivosCsv: textoOuNulo(f.arquivosCsv) };
}
function conferirFonteCri(f) {
  const url = urlDe(f?.fonteUrl, 'dados.cvm.gov.br');
  if (!url || !dataValida(f.competencia) || !f.competencia.endsWith('-01') || !sha256Valido(f.arquivoSha256)
    || !instanteValido(f.coletadoEm) || !versao(f.emissoes) || !versao(f.classes)
    || !Array.isArray(f.arquivosCsv) || f.arquivosCsv.length < 4 || !f.arquivosCsv.every(textoOuNulo)) return null;
  return { url, competencia: f.competencia.slice(0, 7), sha256: sha256Valido(f.arquivoSha256) ? f.arquivoSha256 : null,
    coletadoEm: instanteValido(f.coletadoEm) ? f.coletadoEm : null,
    emissoes: contagem(f.emissoes) ? f.emissoes : null, classes: contagem(f.classes) ? f.classes : null };
}

function conferirEvidencia(e, p, competencia) {
  if (!e || !codigoCriDireto(p) || !registro(p.registroCsv) || p.tipo?.toUpperCase() === 'CRA'
    || !cnpjValido(p.cnpjEmissor) || p.cnpjEmissor !== e.cnpjEmissora
    || !numeroIdentico(p.emissao, e.emissao) || !numeroIdentico(p.serie, e.serie)
    || !textoOuNulo(e.certificado) || !versao(e.versao) || !registro(e.registroGeral)
    || !dataValida(e.dataEntrega) || e.dataEntrega < competencia + '-01'
    || !e.classe || !registro(e.classe.registroCsv) || !e.lastro) return null;
  const classe = e.classe, lastro = e.lastro;
  const classeReconhecida = Object.hasOwn(ESTADOS_DA_CLASSE, classe.estado ?? '') ? classe.estado : 'NAO_VERIFICADO';
  const classeEsperada = { Adimplente: 'ADIMPLENTE_DECLARADO', 'Em atraso': 'EM_ATRASO_DECLARADO' }[classe.situacaoDeclarada] ?? 'NAO_VERIFICADO';
  // A enumeração não pode converter uma declaração incompatível em situação favorável.
  const estadoClasse = classeReconhecida === classeEsperada ? classeReconhecida : 'NAO_VERIFICADO';
  const valoresAp = ['creditos', 'creditosAVencerSemAtraso', 'creditosAVencerComAtraso', 'creditosVencidos'];
  const valoresCr = ['parcelasAtraso', 'naoPagos'];
  const lastroReconhecido = Object.hasOwn(ESTADOS_DO_LASTRO, lastro.estado ?? '') ? lastro.estado : 'NAO_VERIFICADO';
  const completos = registro(lastro.registroAtivoPassivo) && registro(lastro.registroCreditos)
    && [...valoresAp, ...valoresCr].every(k => Number.isFinite(lastro[k]) && lastro[k] >= 0);
  const ap = lastro.creditosAVencerComAtraso > 0 || lastro.creditosVencidos > 0;
  const cr = lastro.parcelasAtraso > 0 || lastro.naoPagos > 0;
  const valido = completos && Math.abs(lastro.creditos - (lastro.creditosAVencerSemAtraso + lastro.creditosAVencerComAtraso + lastro.creditosVencidos))
    <= Math.max(0.02, 0.02 + 8 * Number.EPSILON * Math.abs(lastro.creditos));
  // Sem duplicar a classificação da API, impeça que zero, ausência ou sinais contrários sustentem carimbo positivo.
  const estadoLastro = lastroReconhecido === 'SINAL_DECLARADO' && !(valido && ap && cr)
    || lastroReconhecido === 'SEM_SINAL_NOS_CAMPOS' && !(valido && !ap && !cr && lastro.creditos > 0 && lastro.creditosAVencerSemAtraso > 0)
    ? 'NAO_VERIFICADO' : lastroReconhecido;
  return {
    cnpjEmissora: textoOuNulo(e?.cnpjEmissora), certificado: textoOuNulo(e?.certificado), emissao: textoOuNulo(e?.emissao), serie: textoOuNulo(e?.serie),
    versao: versao(e?.versao) ? e.versao : null, dataEntrega: dataValida(e?.dataEntrega) ? e.dataEntrega : null,
    classe: { estado: estadoClasse,
      situacaoDeclarada: textoOuNulo(classe.situacaoDeclarada), codigoIsin: textoOuNulo(classe.codigoIsin), nome: textoOuNulo(classe.classe) },
    lastro: { estado: estadoLastro,
      ...Object.fromEntries(CAMPOS_DO_LASTRO.map(([chave]) => [chave,
        (valoresCr.includes(chave) ? registro(lastro.registroCreditos) : registro(lastro.registroAtivoPassivo)) ? numeroOuNulo(lastro[chave]) : null])) },
  };
}

function conferirPosicao(p, competencia) {
  if (!p || !Number.isSafeInteger(p.ordem) || p.ordem < 1 || !Number.isFinite(p.valorFii) || typeof p.vinculo !== 'string'
    || typeof p.tipo !== 'string' || !['CRI', 'CRA', 'CRI/CRA'].includes(p.tipo.toUpperCase())) return null;
  const vinculo = Object.hasOwn(VINCULOS, p.vinculo) ? p.vinculo : null;
  const evidencia = vinculo === LIGADA ? conferirEvidencia(p.evidencia, p, competencia) : null;
  if (vinculo === LIGADA && !evidencia) return null;
  return { ordem: p.ordem, codigo: textoOuNulo(p.codigo), tipo: textoOuNulo(p.tipo), emissor: textoOuNulo(p.emissor),
    cnpjEmissor: textoOuNulo(p.cnpjEmissor), emissao: textoOuNulo(p.emissao), serie: textoOuNulo(p.serie), valorFii: p.valorFii, vinculo,
    // Evidência só vale para a posição ligada; em qualquer outro vínculo é descartada, mesmo que venha.
    evidencia };
}

function conferirCobertura(c, posicoes) {
  if (!c || !contagem(c.posicoesCriCra) || !contagem(c.posicoesLigadas) || !Number.isFinite(c.valorCriCra) || !Number.isFinite(c.valorLigado)) return null;
  const ligadas = posicoes.filter(p => p.vinculo === LIGADA);
  if (c.posicoesCriCra !== posicoes.length || c.posicoesLigadas !== ligadas.length
    || !proximoEmReais(c.valorCriCra, somaPosicoes(posicoes)) || !proximoEmReais(c.valorLigado, somaPosicoes(ligadas))) return null;
  const fracao = c.fracaoValorLigado === null || c.fracaoValorLigado === undefined ? null : c.fracaoValorLigado;
  if (fracao !== null && (!Number.isFinite(fracao) || fracao < 0 || fracao > 1 || c.valorCriCra <= 0
    || posicoes.some(p => p.valorFii < 0) || Math.abs(fracao - c.valorLigado / c.valorCriCra) > 1e-8)) return null;
  return { posicoes: c.posicoesCriCra, ligadas: c.posicoesLigadas, valorCriCra: c.valorCriCra, valorLigado: c.valorLigado, fracao };
}

const contarPor = (itens, chave, tabela, naoReconhecido) => {
  const mapa = new Map();
  for (const i of itens) mapa.set(chave(i), (mapa.get(chave(i)) ?? 0) + 1);
  const linhas = Object.keys(tabela).filter(k => mapa.has(k)).map(k => ({ chave: k, ...tabela[k], posicoes: mapa.get(k) }));
  if (mapa.has(null)) linhas.push({ chave: null, ...naoReconhecido, posicoes: mapa.get(null) });
  return linhas;
};

/**
 * Estado do radar:
 * - { estado: 'erro-consulta' | 'sem-api' | 'nao-disponivel' | 'invalido' } (ver conferirConsulta);
 * - { estado: 'sem-informe', aviso, lacunas }: a API respondeu sem informe trimestral; não há posições para ligar;
 * - { estado: 'com-dados', aviso, lacunas, fonteFii, fonteCri (ou null), cobertura, posicoes, ligadas, semVinculo,
 *   porVinculo, porClasse, porLastro }. As três contagens são de posições (lotes do informe), feitas pelo site sobre
 *   a lista servida; porClasse e porLastro contam só as ligadas. Nenhum valor é somado aqui.
 * Sem `aviso`, com fonte fora do domínio oficial, posição malformada ou cobertura que não bate com a lista → 'invalido'.
 */
export function validarRadar(dados, ticker, modo, ficha) {
  const semResposta = conferirConsulta(dados, ticker, modo);
  if (semResposta) return semResposta;
  if (!cnpjValido(dados.cnpjClasse) || (ficha && (ficha.ticker !== ticker || ficha.cnpjClasse !== dados.cnpjClasse)))
    return { estado: 'invalido', motivo: 'outro-fundo' };
  const aviso = textoOuNulo(dados.aviso);
  if (!aviso || !Array.isArray(dados.posicoes) || !Array.isArray(dados.lacunas)
    || (dados.dataReferenciaSolicitada != null && !dataValida(dados.dataReferenciaSolicitada))) return { estado: 'invalido', motivo: 'formato' };
  const lacunas = dados.lacunas.filter(l => typeof l === 'string' && /^[A-Z_]{3,80}$/.test(l))
    .map(l => ({ codigo: l, frase: LACUNAS[l] ?? 'Lacuna não reconhecida pela tela, informada pela fonte como ' + l + '.' }));
  if (dados.fonteFii === null || dados.fonteFii === undefined) {
    // Sem informe não há posição, cobertura nem fonte de CRI: qualquer um deles aqui é resposta fora do contrato.
    if (dados.posicoes.length || dados.cobertura || dados.fonteCri) return { estado: 'invalido', motivo: 'formato' };
    if (ficha?.trimestral) return { estado: 'invalido', motivo: 'fonte-da-ficha' };
    return { estado: 'sem-informe', aviso, lacunas };
  }
  const fonteFii = conferirFonteFii(dados.fonteFii);
  const fonteCri = dados.fonteCri === null || dados.fonteCri === undefined ? null : conferirFonteCri(dados.fonteCri);
  if (!fonteFii || (dados.fonteCri && !fonteCri)) return { estado: 'invalido', motivo: 'fonte' };
  // Consultas HTTP separadas podem atravessar uma retificação. Não combinar fontes de outra carteira/versão.
  if (dados.dataReferenciaSolicitada != null && fonteFii.dataReferencia !== dados.dataReferenciaSolicitada)
    return { estado: 'invalido', motivo: 'datas' };
  if (ficha && (!ficha.trimestral || fonteFii.dataReferencia !== ficha.trimestral.dataReferencia
    || fonteFii.versao !== ficha.trimestral.versao || fonteFii.sha256 !== ficha.trimestral.arquivoSha256
    || fonteFii.url !== urlDe(ficha.trimestral.fonteUrl, 'dados.cvm.gov.br')))
    return { estado: 'invalido', motivo: 'fonte-da-ficha' };
  // O contrato liga o trimestre ao informe de CRI do mesmo mês; outro mês é resposta fora do contrato.
  if (fonteCri && fonteCri.competencia !== fonteFii.dataReferencia.slice(0, 7)) return { estado: 'invalido', motivo: 'datas' };
  const posicoes = dados.posicoes.map(p => conferirPosicao(p, fonteCri?.competencia));
  if (posicoes.includes(null) || new Set(posicoes.map(p => p.ordem)).size !== posicoes.length) return { estado: 'invalido', motivo: 'posicoes' };
  if (!fonteCri && posicoes.some(p => p.vinculo === LIGADA)) return { estado: 'invalido', motivo: 'ligada-sem-fonte' };
  const cobertura = conferirCobertura(dados.cobertura, posicoes);
  if (!cobertura) return { estado: 'invalido', motivo: 'cobertura' };
  posicoes.sort((a, b) => a.ordem - b.ordem);
  const ligadas = posicoes.filter(p => p.vinculo === LIGADA), semVinculo = posicoes.filter(p => p.vinculo !== LIGADA);
  return { estado: 'com-dados', aviso, lacunas, fonteFii, fonteCri, cobertura, posicoes, ligadas, semVinculo,
    porVinculo: contarPor(posicoes, p => p.vinculo, VINCULOS, VINCULO_NAO_RECONHECIDO),
    porClasse: contarPor(ligadas, p => p.evidencia.classe.estado, ESTADOS_DA_CLASSE),
    porLastro: contarPor(ligadas, p => p.evidencia.lastro.estado, ESTADOS_DO_LASTRO) };
}

/** Texto dos estados sem posições: { carimbo, paragrafos }. Nenhum afirma que o fundo está "sem problemas". */
export function textosDoRadar(resultado) {
  if (resultado.motivo === 'fonte-da-ficha') return { carimbo: 'Informe diferente do exibido na ficha', paragrafos: [
    'O radar retornou dados de outra referência ou versão da carteira exibida.',
    'Isso pode ocorrer se o informe for atualizado entre as consultas. Nenhum número foi combinado. Atualize a página para conferir novamente.'] };
  if (resultado.estado === 'nao-disponivel') return { carimbo: 'Radar não disponível para este fundo', paragrafos: [
    'O radar documental de crédito não está disponível para este fundo.',
    'Ele cruza a carteira que o fundo declara à Comissão de Valores Mobiliários (CVM) com as declarações mensais dos títulos.',
    'A falta do radar não indica que os títulos estão em dia nem que deixaram de pagar.'] };
  if (resultado.estado === 'sem-informe') return { carimbo: 'Sem informe trimestral importado', paragrafos: [
    'Não há informe trimestral importado para este fundo, por isso o radar não tem posições para cruzar.',
    'O informe trimestral é a carteira que o fundo declara à Comissão de Valores Mobiliários (CVM).',
    'Nenhuma posição, cobertura ou declaração é exibida, e nada foi estimado.'] };
  return textosComuns(resultado.estado);
}
