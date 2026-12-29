// Eventos documentais de crédito ligados à carteira de UM fundo de papel. `dados` é EXATAMENTE a resposta de
// GET /api/fundos/papel/{ticker}/radar-credito/eventos (docs/api-eventos-credito-fiis-papel.md; DTO em
// backend/.../EventosCreditoFiiPapel.java, record Consulta). Lógica pura; o desenho está em EventosCredito.mjs. O que
// a tela usa de cada campo: docs/fundos-papel-pecas.md.
//
// Regras do contrato cumpridas aqui: evento é um ato ou comunicado com documento oficial, classificado por quem o
// cadastrou, e não o estado declarado no informe mensal do título (isso é o radar, radar.mjs); previsto não é
// ocorrido; a posição do fundo é a do informe trimestral, foto histórica; lista vazia não diz que nada ocorreu;
// evento cujo documento mudou depois da coleta (FONTE_DIVERGENTE) vem sem declaração e sem trecho, e assim fica;
// versão cancelada é dita como cancelada; `aviso` é obrigatório; enum desconhecido vira "não reconhecido".
import { conferirConsulta, contagem, dataValida, instanteValido, lacunasEmFrase, sha256Valido, textoOuNulo, textosComuns, urlDe } from './fontes.mjs';

const NAO_RECONHECIDA = c => 'Lacuna não reconhecida pela tela' + (c ? ', informada pela fonte como ' + c : '') + '.';
import { LACUNAS as LACUNAS_DO_RADAR } from './radar.mjs';

/** Categoria que o cadastro atribuiu ao que o documento descreve. É classificação documental, não grau de risco. */
export const CATEGORIAS = Object.freeze({
  ATRASO: 'Atraso',
  WAIVER: 'Dispensa de obrigação contratual',
  RENEGOCIACAO: 'Renegociação',
  RECUPERACAO_JUDICIAL: 'Recuperação judicial',
  RECUPERACAO_EXTRAJUDICIAL: 'Recuperação extrajudicial',
  VENCIMENTO: 'Vencimento',
  VENCIMENTO_ANTECIPADO: 'Vencimento antecipado',
  PAGAMENTO: 'Pagamento',
  AMORTIZACAO: 'Amortização',
  RESGATE: 'Resgate',
});
/** O documento descreve algo que já ocorreu ou algo previsto. Previsão não demonstra execução. */
export const NATUREZAS = Object.freeze({
  OCORRIDO: { rotulo: 'Ocorrido, segundo o documento', textura: 'cheia' },
  PREVISTO: { rotulo: 'Previsto no documento', textura: 'tracejada' },
});
export const NATUREZA_NAO_RECONHECIDA = Object.freeze({ rotulo: 'Natureza não reconhecida', textura: 'tracejada' });
/** A que o documento se refere. */
export const ESCOPOS = Object.freeze({
  CLASSE: 'a classe do título (a série que o fundo detém)',
  EMISSAO: 'a emissão inteira',
  LASTRO: 'o lastro (os créditos que pagam o título)',
});
/** Ação da versão vigente do registro: é a situação de revisão do evento, dita por palavra. */
export const ACOES = Object.freeze({
  REGISTRO: { rotulo: 'Registro original', textura: 'cheia' },
  RETIFICACAO: { rotulo: 'Retificado', textura: 'tracejada' },
  CANCELAMENTO: { rotulo: 'Cancelado', textura: 'hachura' },
});
export const ACAO_NAO_RECONHECIDA = Object.freeze({ rotulo: 'Revisão não reconhecida', textura: 'tracejada' });
export const CONFERIDO = 'TRECHO_E_IDENTIDADE_CONFERIDOS';
export const FONTE_DIVERGENTE = 'FONTE_DIVERGENTE';

/** Lacunas que a API lista: as do radar (a consulta parte das mesmas posições) e as duas próprias dos eventos. */
export const LACUNAS_DOS_EVENTOS = Object.freeze({
  ...LACUNAS_DO_RADAR,
  SEM_EVENTO_VIGENTE_VERIFICADO_NO_RECORTE: 'Não há evento vigente e verificado nesta consulta.',
  EVENTO_COM_FONTE_DIVERGENTE: 'Há evento cujo documento mudou depois da coleta: a declaração e o trecho ficam ocultos.',
});

const positivo = v => Number.isSafeInteger(v) && v > 0;
const enumOuNulo = (tabela, v) => (typeof v === 'string' && Object.hasOwn(tabela, v) ? v : null);

function conferirFontePosicoes(f) {
  const url = urlDe(f?.fonteUrl, 'dados.cvm.gov.br');
  if (!url || !dataValida(f.dataReferencia) || !positivo(f.versao)) return null;
  return { url, dataReferencia: f.dataReferencia, versao: f.versao, dataEntrega: dataValida(f.dataEntrega) ? f.dataEntrega : null,
    sha256: sha256Valido(f.arquivoSha256) ? f.arquivoSha256 : null, coletadoEm: instanteValido(f.coletadoEm) ? f.coletadoEm : null };
}

function conferirDeclaracao(d) {
  if (!d || typeof d !== 'object' || !dataValida(d.data) || typeof d.categoria !== 'string') return null;
  return { data: d.data, categoria: enumOuNulo(CATEGORIAS, d.categoria),
    rotuloDaCategoria: CATEGORIAS[d.categoria] ?? 'Categoria não reconhecida',
    natureza: enumOuNulo(NATUREZAS, d.natureza), escopo: enumOuNulo(ESCOPOS, d.escopo), lastro: textoOuNulo(d.lastro) };
}

/**
 * Evento conferido ou null (descartado e contado). Sem documento oficial no Fundos.NET, sem identidade do título ou
 * sem número de versão, o evento não entra: fato sem prova documental não é mostrado.
 * `oculto` é true quando a declaração não pode ser exibida (fonte divergente ou verificação não reconhecida).
 */
export function conferirEvento(e) {
  if (!e || typeof e !== 'object' || !positivo(e.id) || !positivo(e.versao)) return null;
  const a = e.ativo ?? {}, v = e.evidencia ?? {}, p = e.provaIdentidade ?? {};
  const url = urlDe(v.url, 'fnet.bmfbovespa.com.br'), codigo = textoOuNulo(a.codigo);
  if (!url || !positivo(v.documentoId) || !codigo) return null;
  const conferido = e.verificabilidade === CONFERIDO;
  const declaracao = conferido ? conferirDeclaracao(e.declaracao) : null, trecho = conferido ? textoOuNulo(v.trecho) : null;
  // Conferido tem de trazer a declaração e o trecho literal que a sustenta; sem um deles, não é mostrado.
  if (conferido && (!declaracao || !trecho)) return null;
  return {
    id: e.id, versao: e.versao, acao: enumOuNulo(ACOES, e.acao), cancelado: e.acao === 'CANCELAMENTO',
    oculto: !conferido, motivoOculto: conferido ? null : e.verificabilidade === FONTE_DIVERGENTE ? 'fonte-divergente' : 'nao-reconhecida',
    declaracao, trecho,
    ativo: { codigo, tipo: a.tipo === 'CRI' || a.tipo === 'CRA' ? a.tipo : null, cnpjEmissora: /^\d{14}$/.test(a.cnpjEmissora ?? '') ? a.cnpjEmissora : null,
      certificado: textoOuNulo(a.certificado), emissao: textoOuNulo(a.emissao), serie: textoOuNulo(a.serie) },
    documento: { documentoId: v.documentoId, url, pagina: positivo(v.pagina) ? v.pagina : null,
      sha256: sha256Valido(v.sha256) ? v.sha256 : null, coletadoEm: instanteValido(v.coletadoEm) ? v.coletadoEm : null },
    // De onde veio a identidade do título: o lote de informes mensais de CRI ou de CRA de uma competência.
    identidade: { competencia: dataValida(p.competencia) ? p.competencia.slice(0, 7) : null, url: urlDe(p.url, 'dados.cvm.gov.br') },
    registradoEm: instanteValido(e.registradoEm) ? e.registradoEm : null,
  };
}

function conferirLinha(l) {
  const evento = conferirEvento(l?.evento);
  if (!evento || !Array.isArray(l.posicoesTrimestrais)) return null;
  const posicoes = l.posicoesTrimestrais.filter(p => p && positivo(p.ordem) && Number.isFinite(p.valorFii))
    .map(p => ({ ordem: p.ordem, valorFii: p.valorFii })).sort((x, y) => x.ordem - y.ordem);
  // Na consulta por fundo todo evento vem com ao menos uma posição do informe; sem ela, não há ligação com a carteira.
  return posicoes.length ? { ...evento, posicoes } : null;
}

function conferirFiltro(f) {
  if (!f || typeof f !== 'object' || !positivo(f.pagina) || !positivo(f.tamanhoPagina)) return null;
  return { pagina: f.pagina, tamanhoPagina: f.tamanhoPagina, codigo: textoOuNulo(f.codigo),
    categoria: f.categoria === null || f.categoria === undefined ? null : (CATEGORIAS[f.categoria] ?? 'categoria não reconhecida'),
    de: dataValida(f.de) ? f.de : null, ate: dataValida(f.ate) ? f.ate : null };
}

/**
 * Estado dos eventos:
 * - { estado: 'erro-consulta' | 'sem-api' | 'nao-disponivel' | 'invalido' } (ver conferirConsulta);
 * - { estado: 'sem-informe', aviso, lacunas }: a API respondeu sem informe trimestral; não há posições para ligar;
 * - { estado: 'sem-eventos', aviso, lacunas, fonte, cobertura, filtro, descartados }: há informe e nenhum evento
 *   exibível nesta consulta. Não quer dizer que nada ocorreu;
 * - { estado: 'com-dados', ...os mesmos, total, datados, ocultos }: `datados` são os eventos com declaração, do mais
 *   recente para o mais antigo; `ocultos`, os que vieram sem declaração (fonte divergente ou verificação desconhecida).
 * Sem `aviso`, com informe fora do domínio oficial, sem filtro ou com mais eventos que o total → 'invalido'.
 */
export function validarEventos(dados, ticker, modo) {
  const semResposta = conferirConsulta(dados, ticker, modo);
  if (semResposta) return semResposta;
  const aviso = textoOuNulo(dados.aviso), filtro = conferirFiltro(dados.filtro);
  if (!aviso || !filtro || !Array.isArray(dados.eventos) || !Array.isArray(dados.lacunas) || !contagem(dados.totalEventos)
    || dados.eventos.length > dados.totalEventos) return { estado: 'invalido', motivo: 'formato' };
  const lacunas = lacunasEmFrase(dados.lacunas, LACUNAS_DOS_EVENTOS, NAO_RECONHECIDA);
  if (dados.fontePosicoes === null || dados.fontePosicoes === undefined) {
    // Sem informe não há posição: evento ou cobertura aqui é resposta fora do contrato.
    if (dados.eventos.length || dados.cobertura) return { estado: 'invalido', motivo: 'formato' };
    return { estado: 'sem-informe', aviso, lacunas };
  }
  const fonte = conferirFontePosicoes(dados.fontePosicoes), c = dados.cobertura;
  if (!fonte) return { estado: 'invalido', motivo: 'fonte' };
  if (!c || !contagem(c.posicoesCriCra) || !contagem(c.posicoesLigadas) || c.posicoesLigadas > c.posicoesCriCra) return { estado: 'invalido', motivo: 'cobertura' };
  const linhas = dados.eventos.map(conferirLinha), validas = linhas.filter(Boolean);
  if (new Set(validas.map(e => e.id)).size !== validas.length) return { estado: 'invalido', motivo: 'eventos' };
  const comum = { aviso, lacunas, fonte, cobertura: { posicoes: c.posicoesCriCra, ligadas: c.posicoesLigadas }, filtro,
    descartados: linhas.length - validas.length };
  // a API mandou eventos (ou diz que há) e nenhum passou na conferência: não é o mesmo que não haver evento cadastrado
  if (validas.length === 0) return { estado: 'sem-eventos', ...comum, haNaoExibidos: linhas.length > 0 || dados.totalEventos > 0 };
  const datados = validas.filter(e => !e.oculto).sort((x, y) => y.declaracao.data.localeCompare(x.declaracao.data) || y.id - x.id);
  return { estado: 'com-dados', ...comum, total: dados.totalEventos, datados, ocultos: validas.filter(e => e.oculto) };
}

/** Texto dos estados sem lista: { carimbo, paragrafos }. Nenhum afirma que nada ocorreu com os títulos. */
export function textosDosEventos(resultado) {
  if (resultado.estado === 'nao-disponivel') return { carimbo: 'Eventos não disponíveis para este fundo', paragrafos: [
    'O cadastro de eventos documentais de crédito não está disponível para este fundo.',
    'A falta do cadastro não diz que os títulos estão em dia nem que deixaram de pagar.'] };
  if (resultado.estado === 'sem-informe') return { carimbo: 'Sem informe trimestral importado', paragrafos: [
    'Não há informe trimestral importado para este fundo, por isso não há posições a que ligar eventos.',
    'O informe trimestral é a carteira que o fundo declara à Comissão de Valores Mobiliários (CVM).',
    'Nenhum evento é exibido, e nada foi presumido.'] };
  if (resultado.estado === 'sem-eventos' && resultado.haNaoExibidos) return { carimbo: 'Nenhum evento exibível nesta consulta', paragrafos: [
    'A fonte informou eventos nesta consulta, mas nenhum pôde ser exibido com documento oficial conferido.',
    'Isso não quer dizer que nada ocorreu com os títulos.'] };
  if (resultado.estado === 'sem-eventos') return { carimbo: 'Nenhum evento cadastrado nesta consulta', paragrafos: [
    'Nenhum ato ou comunicado está cadastrado para os títulos ligados desta carteira.',
    'Isso não quer dizer que nada ocorreu com os títulos.',
    'O cadastro só tem documentos coletados e conferidos um a um, e só olha as posições com vínculo confirmado.'] };
  return textosComuns(resultado.estado);
}
