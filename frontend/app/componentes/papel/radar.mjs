// Radar documental de crédito de UM fundo de papel. `dados` é EXATAMENTE a resposta de
// GET /api/fundos/papel/{ticker}/radar-credito (docs/api-radar-credito-fiis-papel.md; DTO em
// backend/.../RadarCreditoFiiPapel.java). Lógica pura; o desenho está em RadarCredito.mjs. O que a tela usa de cada
// campo: docs/fundos-papel-pecas.md.
//
// Regras do contrato cumpridas aqui: as datas (trimestre do FII e competência mensal dos lotes de CRI e de CRA) saem juntas; `aviso`
// é obrigatório; montantes do lastro são da EMISSÃO e nunca são somados nem viram percentual; "sem sinal" não é
// adimplência; a situação do fundo vem do campo da API e só é escrita se for a do contrato ("não verificado"); nada é agregado por emissor ou devedor; enum
// desconhecido vira "não verificado" ou "não reconhecido", nunca um estado bom.
import { conferirConsulta, contagem, dataValida, instanteValido, lacunasEmFrase, sha256Valido, textoOuNulo, textosComuns, urlDe } from './fontes.mjs';

import { cnpjValido } from '../../minha-lista.mjs';
import { codigoDireto, tipoCodigo, numeroIdentico, registroValido, reaisIguais, somaReais, fonteTrimestral,
  mesmaFonteFicha, fonteMes, semFragmento, textoFonteDiferente } from './prova-papel.mjs';

const NAO_RECONHECIDA = c => 'Lacuna não reconhecida pela tela' + (c ? ', informada pela fonte como ' + c : '') + '.';

/** Vínculo documental da posição com um registro de CRI ou de CRA. Só o primeiro é ligação confirmada. */
export const VINCULOS = Object.freeze({
  CONFIRMADO_CODIGO_CHAVE: { rotulo: 'Ligada por código e chave', textura: 'cheia' },
  SEM_CODIGO_DIRETO: { rotulo: 'Sem código direto no informe', textura: 'tracejada' },
  SEM_LOTE_CRI: { rotulo: 'Sem informes de CRI importados no mês', textura: 'tracejada' },
  SEM_REGISTRO_CRI: { rotulo: 'Código sem registro nos informes de CRI', textura: 'tracejada' },
  SEM_LOTE_CRA: { rotulo: 'Sem informes de CRA importados no mês', textura: 'tracejada' },
  SEM_REGISTRO_CRA: { rotulo: 'Código sem registro nos informes de CRA', textura: 'tracejada' },
  CODIGO_AMBIGUO: { rotulo: 'Código em mais de um registro', textura: 'hachura' },
  IDENTIDADE_DIVERGENTE: { rotulo: 'Identidade divergente entre os documentos', textura: 'hachura' },
  FONTE_CONTESTADA: { rotulo: 'Fonte contestada: vínculo suspenso', textura: 'hachura' },
});
export const VINCULO_NAO_RECONHECIDO = Object.freeze({ rotulo: 'Vínculo não reconhecido', textura: 'tracejada' });
export const LIGADA = 'CONFIRMADO_CODIGO_CHAVE';
/**
 * Situação do fundo no radar (campo situacaoFundo). O contrato só tem NAO_VERIFICADO. Valor que a tela não conhece
 * é dito como não reconhecido, com a mesma textura: nunca vira um estado bom por omissão.
 */
export const SITUACOES_DO_FUNDO = Object.freeze({ NAO_VERIFICADO: 'Não verificado' });
export const situacaoDoFundo = v => SITUACOES_DO_FUNDO[v] ?? 'Situação não reconhecida pela tela';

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
  SEM_LOTE_CRA_MES_CORRESPONDENTE: 'Há posição em CRA, e os informes mensais de CRA desse mês não foram importados.',
  FONTE_TRIMESTRAL_CONTESTADA: 'A fonte trimestral está contestada. A carteira arquivada é histórica e os vínculos ficam suspensos.',
  FONTE_CRI_CONTESTADA: 'A fonte mensal de CRI está contestada. Não confirma a identidade ou declaração dos títulos.',
  FONTE_CRA_CONTESTADA: 'A fonte mensal de CRA está contestada. Não confirma a identidade ou declaração dos títulos.',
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

// Lote mensal de CRI ou de CRA: são fontes distintas e do primeiro dia da competência.
function conferirFonteMensal(f, tipo) {
  const url = fonteMes(f?.fonteUrl, tipo, f?.competencia);
  if (!url || !sha256Valido(f.arquivoSha256) || !instanteValido(f.coletadoEm) || !versao(f.emissoes) || !versao(f.classes)
    || !Array.isArray(f.arquivosCsv) || f.arquivosCsv.length < 4 || !f.arquivosCsv.every(textoOuNulo)) return null;
  return { url, competencia: f.competencia.slice(0, 7), sha256: f.arquivoSha256, coletadoEm: f.coletadoEm,
    emissoes: f.emissoes, classes: f.classes };
}

function conferirEvidencia(e, p, fonte) {
  if (!fonte || !e || !registroValido(p.registroCsv) || !cnpjValido(p.cnpjEmissor) || p.cnpjEmissor !== e.cnpjEmissora
    || !numeroIdentico(p.emissao, e.emissao) || !numeroIdentico(p.serie, e.serie) || !textoOuNulo(e.certificado)
    || !versao(e.versao) || !registroValido(e.registroGeral) || !dataValida(e.dataEntrega) || e.dataEntrega < fonte.competencia + '-01'
    || !e.classe || !registroValido(e.classe.registroCsv) || !e.lastro) return null;
  const classe = e.classe, lastro = e.lastro;
  const classeReconhecida = Object.hasOwn(ESTADOS_DA_CLASSE, classe.estado ?? '') ? classe.estado : 'NAO_VERIFICADO';
  const classeEsperada = { Adimplente: 'ADIMPLENTE_DECLARADO', 'Em atraso': 'EM_ATRASO_DECLARADO' }[classe.situacaoDeclarada] ?? 'NAO_VERIFICADO';
  const estadoClasse = classeReconhecida === classeEsperada ? classeReconhecida : 'NAO_VERIFICADO';
  const apCampos = ['creditos', 'creditosAVencerSemAtraso', 'creditosAVencerComAtraso', 'creditosVencidos'];
  const crCampos = ['parcelasAtraso', 'naoPagos'];
  const estado = Object.hasOwn(ESTADOS_DO_LASTRO, lastro.estado ?? '') ? lastro.estado : 'NAO_VERIFICADO';
  const completo = registroValido(lastro.registroAtivoPassivo) && registroValido(lastro.registroCreditos)
    && [...apCampos, ...crCampos].every(k => Number.isFinite(lastro[k]) && lastro[k] >= 0);
  const ap = lastro.creditosAVencerComAtraso > 0 || lastro.creditosVencidos > 0;
  const cr = lastro.parcelasAtraso > 0 || lastro.naoPagos > 0;
  const coerente = completo && Math.abs(lastro.creditos - (lastro.creditosAVencerSemAtraso + lastro.creditosAVencerComAtraso + lastro.creditosVencidos))
    <= 0.02 + 8 * Number.EPSILON * Math.abs(lastro.creditos);
  const estadoLastro = (estado === 'SINAL_DECLARADO' && !(coerente && ap && cr)
    || estado === 'SEM_SINAL_NOS_CAMPOS' && !(coerente && !ap && !cr && lastro.creditos > 0 && lastro.creditosAVencerSemAtraso > 0))
    ? 'NAO_VERIFICADO' : estado;
  return {
    cnpjEmissora: e.cnpjEmissora, certificado: e.certificado, emissao: e.emissao, serie: e.serie,
    versao: e.versao, dataEntrega: e.dataEntrega, registroGeral: e.registroGeral,
    classe: { estado: estadoClasse, registroCsv: classe.registroCsv, situacaoDeclarada: textoOuNulo(classe.situacaoDeclarada),
      codigoIsin: textoOuNulo(classe.codigoIsin), nome: textoOuNulo(classe.classe) },
    lastro: { estado: estadoLastro, ...Object.fromEntries(CAMPOS_DO_LASTRO.map(([chave]) => [chave,
      registroValido(crCampos.includes(chave) ? lastro.registroCreditos : lastro.registroAtivoPassivo) ? numeroOuNulo(lastro[chave]) : null])) },
  };
}

/**
 * Posição ligada pelo código que a conciliação revisada do fundo comprovou, quando o informe trimestral não imprime
 * o código (campo opcional conciliacaoRevisada). Só o que a tela mostra: página e linha do relatório, e o link https.
 */
function conferirRevisada(c, p, e, fonte, conciliacao) {
  const url = urlDe(c?.relatorioUrl, 'fnet.bmfbovespa.com.br');
  if (!url || p.tipoInforme !== 'CRI' || c.codigo !== p.codigo || tipoCodigo(c.codigo) !== 'CRI'
    || !sha256Valido(c.snapshotSha256) || !versao(c.pagina) || !versao(c.linha)
    || new URL(url).hash !== '#page=' + c.pagina || !Array.isArray(c.registrosClasseCri)
    || !c.registrosClasseCri.every(registroValido) || !c.registrosClasseCri.includes(e.classe.registroCsv)) return null;
  // Na ficha, o endpoint de revisão deve confirmar o MESMO snapshot e lote, não apenas a competência.
  if (conciliacao !== undefined) {
    const r = conciliacao?.resumo;
    const urlRevisada = urlDe(r?.relatorio?.url, 'fnet.bmfbovespa.com.br');
    if (conciliacao?.estado !== 'com-dados' || c.snapshotSha256 !== r?.conteudoSha256 || !urlRevisada || !r?.cadastroCri
      || semFragmento(url) !== semFragmento(urlRevisada)
      || fonte.sha256 !== r.cadastroCri.sha256 || fonte.url !== r.cadastroCri.url
      || fonte.competencia + '-01' !== r.cadastroCri.competencia) return null;
  }
  return { url, pagina: c.pagina, linha: c.linha };
}

function conferirPosicao(p, fonteCri, fonteCra, conciliacao) {
  if (!p || !Number.isSafeInteger(p.ordem) || p.ordem < 1 || !Number.isFinite(p.valorFii) || typeof p.vinculo !== 'string'
    || typeof p.tipo !== 'string' || !['CRI', 'CRA', 'CRI/CRA'].includes(p.tipo.toUpperCase())) return null;
  const vinculo = Object.hasOwn(VINCULOS, p.vinculo) ? p.vinculo : null;
  if (vinculo === LIGADA) {
    const tipo = p.tipoInforme ?? 'CRI'; // compatibilidade com o contrato anterior, quando só havia CRI
    const fonte = tipo === 'CRA' ? fonteCra : tipo === 'CRI' ? fonteCri : null;
    const e = conferirEvidencia(p.evidencia, p, fonte);
    if (!e || tipoCodigo(p.codigo) !== tipo || !['CRI/CRA', tipo].includes(p.tipo.toUpperCase())) return null;
    const revisada = p.conciliacaoRevisada == null ? null : conferirRevisada(p.conciliacaoRevisada, { ...p, tipoInforme: tipo }, e, fonte, conciliacao);
    if (p.conciliacaoRevisada != null ? !revisada : !codigoDireto(p)) return null;
    return { ordem: p.ordem, registroCsv: p.registroCsv, codigo: p.codigo, tipo: p.tipo, emissor: textoOuNulo(p.emissor),
      cnpjEmissor: p.cnpjEmissor, emissao: p.emissao, serie: p.serie, valorFii: p.valorFii, vinculo, informe: tipo, evidencia: e, revisada };
  }
  if (vinculo === 'FONTE_CONTESTADA' && (p.evidencia != null || p.conciliacaoRevisada != null
    || p.tipoInforme != null || p.codigo != null && !codigoDireto(p))) return null;
  // tipoInforme é nulo no DTO vigente sem evidência; não inventar tipo nem exigir o lote nessas lacunas.
  return { ordem: p.ordem, registroCsv: registroValido(p.registroCsv) ? p.registroCsv : null,
    codigo: textoOuNulo(p.codigo), tipo: p.tipo, emissor: textoOuNulo(p.emissor), cnpjEmissor: textoOuNulo(p.cnpjEmissor),
    emissao: textoOuNulo(p.emissao), serie: textoOuNulo(p.serie), valorFii: p.valorFii, vinculo,
    informe: null, evidencia: null, revisada: null };
}

function conferirCobertura(c, posicoes) {
  if (!c || !contagem(c.posicoesCriCra) || !contagem(c.posicoesLigadas) || !Number.isFinite(c.valorCriCra) || !Number.isFinite(c.valorLigado)) return null;
  const ligadas = posicoes.filter(p => p.vinculo === LIGADA);
  if (c.posicoesCriCra !== posicoes.length || c.posicoesLigadas !== ligadas.length
    || !reaisIguais(c.valorCriCra, somaReais(posicoes.map(p => p.valorFii)))
    || !reaisIguais(c.valorLigado, somaReais(ligadas.map(p => p.valorFii)))) return null;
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
 * - { estado: 'com-dados', aviso, lacunas, fonteFii, fonteCri (ou null), fonteCra (ou null), cobertura, posicoes, ligadas, semVinculo,
 *   porVinculo, porClasse, porLastro }. As três contagens são de posições (lotes do informe), feitas pelo site sobre
 *   a lista servida; porClasse e porLastro contam só as ligadas. Nenhum valor é somado aqui.
 * Sem `aviso`, com fonte fora do domínio oficial, posição malformada ou cobertura que não bate com a lista → 'invalido'.
 */
export function validarRadar(dados, ticker, modo, ficha, conciliacao) {
  const semResposta = conferirConsulta(dados, ticker, modo);
  if (semResposta) return semResposta;
  if (!cnpjValido(dados.cnpjClasse) || ficha && ficha.cnpjClasse !== dados.cnpjClasse)
    return { estado: 'invalido', motivo: 'outro-fundo' };
  const aviso = textoOuNulo(dados.aviso);
  if (!aviso || !Array.isArray(dados.posicoes) || !Array.isArray(dados.lacunas) || (dados.dataReferenciaSolicitada != null && !dataValida(dados.dataReferenciaSolicitada))) return { estado: 'invalido', motivo: 'formato' };
  const lacunas = lacunasEmFrase(dados.lacunas, LACUNAS, NAO_RECONHECIDA);
  if (dados.fonteFii === null || dados.fonteFii === undefined) {
    // Sem informe não há posição, cobertura nem fonte de CRI: qualquer um deles aqui é resposta fora do contrato.
    if (dados.posicoes.length || dados.cobertura || dados.fonteCri || dados.fonteCra) return { estado: 'invalido', motivo: 'formato' };
    if (!mesmaFonteFicha(null, ficha, ticker)) return { estado: 'invalido', motivo: 'fonte-da-ficha' };
    return { estado: 'sem-informe', aviso, lacunas };
  }
  const fonteFii = fonteTrimestral(dados.fonteFii);
  // A resposta paginada ou filtrada (campo paginacao) traz só um recorte das posições: a peça mostra o informe
  // inteiro e não pede recorte; se vier um, as contagens da tela não valeriam.
  if (dados.paginacao !== null && dados.paginacao !== undefined) return { estado: 'invalido', motivo: 'recorte' };
  const mensal = (f, tipo) => f == null ? null : conferirFonteMensal(f, tipo);
  const fonteCri = mensal(dados.fonteCri, 'CRI'), fonteCra = mensal(dados.fonteCra, 'CRA');
  if (!fonteFii || (dados.fonteCri && !fonteCri) || (dados.fonteCra && !fonteCra)) return { estado: 'invalido', motivo: 'fonte' };
  if (dados.dataReferenciaSolicitada != null && dados.dataReferenciaSolicitada !== fonteFii.dataReferencia) return { estado: 'invalido', motivo: 'datas' };
  if (!mesmaFonteFicha(fonteFii, ficha, ticker)) return { estado: 'invalido', motivo: 'fonte-da-ficha' };
  // O contrato liga o trimestre aos informes de CRI e de CRA do mesmo mês; outro mês é resposta fora do contrato.
  for (const f of [fonteCri, fonteCra])
    if (f && f.competencia !== fonteFii.dataReferencia.slice(0, 7)) return { estado: 'invalido', motivo: 'datas' };
  // O informe ausente não sustenta um vínculo. Diga essa lacuna antes de conferir os demais campos.
  if (dados.posicoes.some(p => p?.vinculo === LIGADA && !(p.tipoInforme === 'CRA' ? fonteCra : fonteCri)))
    return { estado: 'invalido', motivo: 'ligada-sem-fonte' };
  const contestada = tipo => dados.lacunas.includes('FONTE_TRIMESTRAL_CONTESTADA')
    || dados.lacunas.includes(tipo === 'CRA' ? 'FONTE_CRA_CONTESTADA' : 'FONTE_CRI_CONTESTADA');
  if (dados.posicoes.some(p => p?.vinculo === LIGADA && contestada(p.tipoInforme ?? 'CRI')))
    return { estado: 'invalido', motivo: 'ligada-fonte-contestada' };
  const posicoes = dados.posicoes.map(p => conferirPosicao(p, fonteCri, fonteCra, conciliacao));
  if (posicoes.includes(null) || new Set(posicoes.map(p => p.ordem)).size !== posicoes.length)
    return { estado: 'invalido', motivo: 'posicoes' };
  const cobertura = conferirCobertura(dados.cobertura, posicoes);
  if (!cobertura) return { estado: 'invalido', motivo: 'cobertura' };
  posicoes.sort((a, b) => a.ordem - b.ordem);
  const ligadas = posicoes.filter(p => p.vinculo === LIGADA), semVinculo = posicoes.filter(p => p.vinculo !== LIGADA);
  return { estado: 'com-dados', situacao: situacaoDoFundo(dados.situacaoFundo), aviso, lacunas, fonteFii, fonteCri, fonteCra, cobertura, posicoes, ligadas, semVinculo,
    porVinculo: contarPor(posicoes, p => p.vinculo, VINCULOS, VINCULO_NAO_RECONHECIDO),
    porClasse: contarPor(ligadas, p => p.evidencia.classe.estado, ESTADOS_DA_CLASSE),
    porLastro: contarPor(ligadas, p => p.evidencia.lastro.estado, ESTADOS_DO_LASTRO) };
}

/** Texto dos estados sem posições: { carimbo, paragrafos }. Nenhum afirma que o fundo está "sem problemas". */
export function textosDoRadar(resultado) {
  if (resultado.motivo === 'fonte-da-ficha') return textoFonteDiferente();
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
