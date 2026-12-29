// Radar documental de crédito de UM fundo de papel. `dados` é EXATAMENTE a resposta de
// GET /api/fundos/papel/{ticker}/radar-credito (docs/api-radar-credito-fiis-papel.md; DTO em
// backend/.../RadarCreditoFiiPapel.java). Lógica pura; o desenho está em RadarCredito.mjs. O que a tela usa de cada
// campo: docs/fundos-papel-pecas.md.
//
// Regras do contrato cumpridas aqui: as datas (trimestre do FII e competência mensal dos lotes de CRI e de CRA) saem juntas; `aviso`
// é obrigatório; montantes do lastro são da EMISSÃO e nunca são somados nem viram percentual; "sem sinal" não é
// adimplência; a situação do fundo vem do campo da API e só é escrita se for a do contrato ("não verificado"); nada é agregado por emissor ou devedor; enum
// desconhecido vira "não verificado" ou "não reconhecido", nunca um estado bom.
import { conferirConsulta, contagem, dataValida, instanteValido, sha256Valido, textoOuNulo, textosComuns, urlDe } from './fontes.mjs';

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

function conferirFonteFii(f) {
  const url = urlDe(f?.fonteUrl, 'dados.cvm.gov.br');
  if (!url || !dataValida(f.dataReferencia) || !versao(f.versao)) return null;
  return { url, dataReferencia: f.dataReferencia, versao: f.versao, dataEntrega: dataValida(f.dataEntrega) ? f.dataEntrega : null,
    sha256: sha256Valido(f.arquivoSha256) ? f.arquivoSha256 : null, coletadoEm: instanteValido(f.coletadoEm) ? f.coletadoEm : null,
    arquivosCsv: textoOuNulo(f.arquivosCsv) };
}
// Lote mensal de declarações (FonteMensal no backend): o de CRI e o de CRA têm o mesmo formato.
function conferirFonteMensal(f) {
  const url = urlDe(f?.fonteUrl, 'dados.cvm.gov.br');
  if (!url || !dataValida(f.competencia)) return null;
  return { url, competencia: f.competencia.slice(0, 7), sha256: sha256Valido(f.arquivoSha256) ? f.arquivoSha256 : null,
    coletadoEm: instanteValido(f.coletadoEm) ? f.coletadoEm : null,
    emissoes: contagem(f.emissoes) ? f.emissoes : null, classes: contagem(f.classes) ? f.classes : null };
}

function conferirEvidencia(e) {
  const classe = e?.classe ?? {}, lastro = e?.lastro ?? {};
  return {
    cnpjEmissora: textoOuNulo(e?.cnpjEmissora), certificado: textoOuNulo(e?.certificado), emissao: textoOuNulo(e?.emissao), serie: textoOuNulo(e?.serie),
    versao: versao(e?.versao) ? e.versao : null, dataEntrega: dataValida(e?.dataEntrega) ? e.dataEntrega : null,
    classe: { estado: Object.hasOwn(ESTADOS_DA_CLASSE, classe.estado ?? '') ? classe.estado : 'NAO_VERIFICADO',
      situacaoDeclarada: textoOuNulo(classe.situacaoDeclarada), codigoIsin: textoOuNulo(classe.codigoIsin), nome: textoOuNulo(classe.classe) },
    lastro: { estado: Object.hasOwn(ESTADOS_DO_LASTRO, lastro.estado ?? '') ? lastro.estado : 'NAO_VERIFICADO',
      ...Object.fromEntries(CAMPOS_DO_LASTRO.map(([chave]) => [chave, numeroOuNulo(lastro[chave])])) },
  };
}

/**
 * Posição ligada pelo código que a conciliação revisada do fundo comprovou, quando o informe trimestral não imprime
 * o código (campo opcional conciliacaoRevisada). Só o que a tela mostra: página e linha do relatório, e o link https.
 */
function conferirRevisada(c) {
  if (!c || typeof c !== 'object') return null;
  return { url: urlDe(c.relatorioUrl, 'fnet.bmfbovespa.com.br'), pagina: contagem(c.pagina) && c.pagina > 0 ? c.pagina : null,
    linha: contagem(c.linha) && c.linha > 0 ? c.linha : null };
}

function conferirPosicao(p) {
  if (!p || !Number.isSafeInteger(p.ordem) || p.ordem < 1 || !Number.isFinite(p.valorFii) || typeof p.vinculo !== 'string') return null;
  const vinculo = Object.hasOwn(VINCULOS, p.vinculo) ? p.vinculo : null;
  return { ordem: p.ordem, codigo: textoOuNulo(p.codigo), tipo: textoOuNulo(p.tipo), emissor: textoOuNulo(p.emissor),
    cnpjEmissor: textoOuNulo(p.cnpjEmissor), emissao: textoOuNulo(p.emissao), serie: textoOuNulo(p.serie), valorFii: p.valorFii, vinculo,
    // De qual lote mensal veio a declaração: 'CRI' ou 'CRA'. Resposta do contrato anterior não traz o campo (só havia CRI).
    informe: p.tipoInforme === 'CRA' ? 'CRA' : p.tipoInforme === 'CRI' || p.tipoInforme === null || p.tipoInforme === undefined ? 'CRI' : null,
    // Evidência só vale para a posição ligada; em qualquer outro vínculo é descartada, mesmo que venha.
    evidencia: vinculo === LIGADA ? conferirEvidencia(p.evidencia) : null,
    revisada: vinculo === LIGADA ? conferirRevisada(p.conciliacaoRevisada) : null };
}

function conferirCobertura(c, posicoes) {
  if (!c || !contagem(c.posicoesCriCra) || !contagem(c.posicoesLigadas) || !Number.isFinite(c.valorCriCra) || !Number.isFinite(c.valorLigado)) return null;
  const ligadas = posicoes.filter(p => p.vinculo === LIGADA).length;
  if (c.posicoesCriCra !== posicoes.length || c.posicoesLigadas !== ligadas) return null;
  const fracao = c.fracaoValorLigado === null || c.fracaoValorLigado === undefined ? null : c.fracaoValorLigado;
  if (fracao !== null && (!Number.isFinite(fracao) || fracao < 0 || fracao > 1)) return null;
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
export function validarRadar(dados, ticker, modo) {
  const semResposta = conferirConsulta(dados, ticker, modo);
  if (semResposta) return semResposta;
  const aviso = textoOuNulo(dados.aviso);
  if (!aviso || !Array.isArray(dados.posicoes) || !Array.isArray(dados.lacunas)) return { estado: 'invalido', motivo: 'formato' };
  const lacunas = dados.lacunas.filter(l => typeof l === 'string' && /^[A-Z_]{3,80}$/.test(l))
    .map(l => ({ codigo: l, frase: LACUNAS[l] ?? 'Lacuna não reconhecida pela tela, informada pela fonte como ' + l + '.' }));
  if (dados.fonteFii === null || dados.fonteFii === undefined) {
    // Sem informe não há posição, cobertura nem fonte de CRI: qualquer um deles aqui é resposta fora do contrato.
    if (dados.posicoes.length || dados.cobertura || dados.fonteCri || dados.fonteCra) return { estado: 'invalido', motivo: 'formato' };
    return { estado: 'sem-informe', aviso, lacunas };
  }
  const fonteFii = conferirFonteFii(dados.fonteFii);
  // A resposta paginada ou filtrada (campo paginacao) traz só um recorte das posições: a peça mostra o informe
  // inteiro e não pede recorte; se vier um, as contagens da tela não valeriam.
  if (dados.paginacao !== null && dados.paginacao !== undefined) return { estado: 'invalido', motivo: 'recorte' };
  const mensal = f => (f === null || f === undefined ? null : conferirFonteMensal(f));
  const fonteCri = mensal(dados.fonteCri), fonteCra = mensal(dados.fonteCra);
  if (!fonteFii || (dados.fonteCri && !fonteCri) || (dados.fonteCra && !fonteCra)) return { estado: 'invalido', motivo: 'fonte' };
  // O contrato liga o trimestre aos informes de CRI e de CRA do mesmo mês; outro mês é resposta fora do contrato.
  for (const f of [fonteCri, fonteCra])
    if (f && f.competencia !== fonteFii.dataReferencia.slice(0, 7)) return { estado: 'invalido', motivo: 'datas' };
  const posicoes = dados.posicoes.map(conferirPosicao);
  if (posicoes.includes(null) || new Set(posicoes.map(p => p.ordem)).size !== posicoes.length) return { estado: 'invalido', motivo: 'posicoes' };
  // Posição ligada exige o lote mensal de onde a declaração saiu (o de CRI ou o de CRA).
  if (posicoes.some(p => p.informe === null)) return { estado: 'invalido', motivo: 'posicoes' };
  if (posicoes.some(p => p.vinculo === LIGADA && !(p.informe === 'CRA' ? fonteCra : fonteCri))) return { estado: 'invalido', motivo: 'ligada-sem-fonte' };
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
