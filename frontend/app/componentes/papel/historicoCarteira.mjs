// Histórico da carteira trimestral de UM fundo de papel. Lógica pura; o desenho está em HistoricoCarteira.mjs.
// Lê EXATAMENTE as respostas de
//   GET /api/v1/fundos/papel/{ticker}/carteira/competencias        (datas e versões importadas)
//   GET /api/v1/fundos/papel/{ticker}/carteira?dataReferencia=...  (totais e cobertura de uma data)
// (docs/api-carteira-historica-fiis-papel.md; records em backend/.../HistoricoCarteiraFiiPapel.java e
// CatalogoFiiPapel.Trimestral).
//
// O que é do backend fica como veio: totais por tipo, cobertura de código e lacunas não são recalculados aqui. A única
// conta do site é a soma das linhas quando a API avisa que elas divergem do informe, e ela sai marcada como cálculo.
// Datas sem informe não são preenchidas, versões antigas não somem da lista, e nada depende do ticker.
import { conferirConsulta, contagem, dataValida, instanteValido, sha256Valido, textoOuNulo, urlDe } from './fontes.mjs';

/** Quantos informes a ficha pede de uma vez: o máximo do contrato (tamanho entre 1 e 200). */
export const TAMANHO_DA_LISTA = 200;
export const rotaDasDatas = ticker => '/api/v1/fundos/papel/' + ticker + '/carteira/competencias?pagina=0&tamanho=' + TAMANHO_DA_LISTA;
/** A ficha só usa os totais e a cobertura: pede uma posição por página para a resposta ficar pequena. */
export const rotaDaData = (ticker, data) => '/api/v1/fundos/papel/' + ticker + '/carteira?dataReferencia=' + data + '&pagina=0&tamanho=1';

/** Lacunas do contrato, em frase. Código que a tela não conhece aparece como veio, dito como não reconhecido. */
export const LACUNAS_DO_HISTORICO = Object.freeze({
  SEM_INFORMES_TRIMESTRAIS: 'nenhum informe trimestral foi importado para este fundo',
  SEM_INFORME_TRIMESTRAL_NO_RECORTE: 'não há informe trimestral importado exatamente nesta data e versão',
  INFORME_TRIMESTRAL_SEM_POSICOES: 'o informe foi importado, mas não traz linhas de posições; isso não prova carteira vazia',
  POSICOES_DIVERGENTES_DO_INFORME: 'a quantidade ou a soma das linhas disponíveis difere do total gravado no informe; os dois ficam à vista',
  CRI_CRA_SEM_CODIGO_IDENTIFICADO: 'ao menos uma linha de CRI ou CRA está sem código identificado no informe',
  FONTE_TRIMESTRAL_CONTESTADA: 'há divergência ou versão posterior observada para esta fonte; os números são somente uma declaração histórica, sem comparação vigente',
  POSICOES_SEM_REGISTRO_CSV: 'ao menos uma linha está sem o número de registro do arquivo de origem',
});

const cvm = url => urlDe(url, 'dados.cvm.gov.br');
const objeto = v => v !== null && typeof v === 'object' && !Array.isArray(v);
const lacunas = lista => lista.filter(l => typeof l === 'string' && /^[A-Z_]{3,80}$/.test(l))
  .map(l => ({ codigo: l, frase: LACUNAS_DO_HISTORICO[l] ?? 'lacuna não reconhecida pela tela (' + l + ')' }));

/**
 * Um informe trimestral do contrato (CatalogoFiiPapel.Trimestral), ou null se faltar o que o banco garante: data,
 * versão, entrega, contagem, valor e o arquivo oficial de onde saiu. Número sem fonte oficial não entra na tela.
 */
export function conferirInforme(i) {
  if (!objeto(i) || !dataValida(i.dataReferencia) || !Number.isSafeInteger(i.versao) || i.versao < 1 || !dataValida(i.dataEntrega)
    || !contagem(i.posicoes) || !Number.isFinite(i.valorTotal) || !cvm(i.fonteUrl)) return null;
  return { dataReferencia: i.dataReferencia, versao: i.versao, dataEntrega: i.dataEntrega, nomeInformado: textoOuNulo(i.nomeInformado),
    posicoes: i.posicoes, valorTotal: i.valorTotal, fonteUrl: cvm(i.fonteUrl), arquivosCsv: textoOuNulo(i.arquivosCsv),
    arquivoSha256: sha256Valido(i.arquivoSha256) ? i.arquivoSha256 : null, conteudoSha256: sha256Valido(i.conteudoSha256) ? i.conteudoSha256 : null,
    coletadoEm: instanteValido(i.coletadoEm) ? i.coletadoEm : null, ...(i.fonteContestada === true && { fonteContestada: true }) };
}

/**
 * Lista de datas e versões importadas:
 * - { estado: 'erro-consulta' | 'sem-api' | 'nao-disponivel' | 'invalido' } (ver conferirConsulta);
 * - { estado: 'sem-informes', lacunas }: a API respondeu e não há informe trimestral importado;
 * - { estado: 'com-dados', informes, datas, totalItens, temMais, descartados, lacunas }.
 *
 * informes: todas as versões, da data mais recente para a mais antiga e, na mesma data, da maior versão para a menor.
 * Cada uma leva versoesDaData, vigente (é a maior versão importada daquela data) e substituidaPor (a versão vigente,
 * quando não é ela). datas: uma entrada por data de referência, com o informe vigente.
 */
export function validarCompetencias(dados, ticker, modo) {
  const semResposta = conferirConsulta(dados, ticker, modo);
  if (semResposta) return semResposta;
  const p = dados.informes;
  if (!objeto(p) || !Array.isArray(p.itens) || !contagem(p.totalItens) || typeof p.temProxima !== 'boolean' || !Array.isArray(dados.lacunas))
    return { estado: 'invalido', motivo: 'formato' };
  const faltas = lacunas(dados.lacunas);
  if (p.itens.length === 0)
    return p.totalItens === 0 ? { estado: 'sem-informes', lacunas: faltas } : { estado: 'invalido', motivo: 'pagina-vazia' };
  if (p.totalItens < p.itens.length) return { estado: 'invalido', motivo: 'total' };
  const conferidos = p.itens.map(conferirInforme).filter(Boolean)
    .sort((a, b) => b.dataReferencia.localeCompare(a.dataReferencia) || b.versao - a.versao);
  const descartados = p.itens.length - conferidos.length;
  if (conferidos.length === 0) return { estado: 'invalido', motivo: 'informes' };
  if (new Set(conferidos.map(i => i.dataReferencia + ' ' + i.versao)).size !== conferidos.length) return { estado: 'invalido', motivo: 'versao-repetida' };
  const porData = new Map();
  for (const i of conferidos) porData.set(i.dataReferencia, [...(porData.get(i.dataReferencia) ?? []), i]);
  const informes = conferidos.map(i => {
    const versoes = porData.get(i.dataReferencia), maior = versoes[0].versao;
    return { ...i, versoesDaData: versoes.length, vigente: i.versao === maior, substituidaPor: i.versao === maior ? null : maior };
  });
  const datas = [...porData.keys()].map(data => ({ dataReferencia: data, versoes: porData.get(data).length,
    vigente: informes.find(i => i.dataReferencia === data && i.vigente) }));
  return { estado: 'com-dados', informes, datas, totalItens: p.totalItens, temMais: p.temProxima || p.totalItens > p.itens.length,
    descartados, lacunas: faltas };
}

/** Data pedida em ?historico=, quando é uma data de calendário bem formada; senão null. Só serve para a consulta. */
export const dataDoParametro = parametro => (dataValida(parametro) ? parametro : null);

/**
 * Qual data a ficha detalha. Sem parâmetro: a mais recente. Parâmetro que não é uma data, ou data sem informe
 * importado: cai na mais recente e diz por quê (aviso 'invalido' ou 'inexistente'); a página nunca quebra por isso.
 * `datas` é a lista de validarCompetencias, já da mais recente para a mais antiga.
 */
export function escolherData(parametro, datas) {
  const recente = datas?.[0]?.dataReferencia ?? null;
  if (parametro === undefined || parametro === null || parametro === '') return { data: recente, aviso: null, pedido: null };
  if (!dataValida(parametro)) return { data: recente, aviso: 'invalido', pedido: null };
  if (!(datas ?? []).some(d => d.dataReferencia === parametro)) return { data: recente, aviso: 'inexistente', pedido: parametro };
  return { data: parametro, aviso: null, pedido: parametro };
}

function conferirCobertura(c) {
  if (!objeto(c) || ![c.posicoes, c.posicoesComCodigo, c.posicoesSemCodigo].every(contagem)
    || ![c.valorReais, c.valorComCodigoReais, c.valorSemCodigoReais].every(Number.isFinite)
    || c.posicoesComCodigo + c.posicoesSemCodigo !== c.posicoes) return null;
  return { posicoes: c.posicoes, comCodigo: c.posicoesComCodigo, semCodigo: c.posicoesSemCodigo, valor: c.valorReais,
    valorComCodigo: c.valorComCodigoReais, valorSemCodigo: c.valorSemCodigoReais };
}

/**
 * Totais e cobertura do informe de UMA data:
 * - os estados de conferirConsulta;
 * - { estado: 'sem-informe-na-data', lacunas }: a API diz que não há informe exatamente nessa data;
 * - { estado: 'com-dados', informe, totais, cobertura, lacunas, semPosicoes, divergente, linhas }.
 *
 * totais: [{ tipo, posicoes, valor }] na ordem da API. cobertura: linhas declaradas como CRI, CRA ou CRI/CRA, com e
 * sem código identificado no próprio informe (não é a medida da conciliação). linhas: quantidade e soma das linhas
 * disponíveis, a única conta do site, usada só quando `divergente` (a API avisa que elas não batem com o informe).
 * Resposta de outra data, noutra moeda ou com contagens que não fecham é 'invalido': nada é desenhado.
 */
export function validarCarteiraDaData(dados, ticker, modo, data) {
  const semResposta = conferirConsulta(dados, ticker, modo);
  if (semResposta) return semResposta;
  if (!dataValida(data) || dados.dataReferenciaSolicitada !== data) return { estado: 'invalido', motivo: 'outra-data' };
  if (dados.moeda !== 'BRL' || !Array.isArray(dados.totaisPorTipo) || !Array.isArray(dados.lacunas)) return { estado: 'invalido', motivo: 'formato' };
  const faltas = lacunas(dados.lacunas);
  if (dados.informe?.fonteContestada === true && !faltas.some(l => l.codigo === 'FONTE_TRIMESTRAL_CONTESTADA'))
    faltas.push(...lacunas(['FONTE_TRIMESTRAL_CONTESTADA']));
  const tem = codigo => faltas.some(l => l.codigo === codigo);
  if (dados.informe === null || dados.informe === undefined)
    return tem('SEM_INFORME_TRIMESTRAL_NO_RECORTE') ? { estado: 'sem-informe-na-data', lacunas: faltas } : { estado: 'invalido', motivo: 'sem-informe-sem-lacuna' };
  const informe = conferirInforme(dados.informe);
  if (!informe || informe.dataReferencia !== data) return { estado: 'invalido', motivo: 'informe' };
  const totais = dados.totaisPorTipo.map(t => (objeto(t) && contagem(t.posicoes) && Number.isFinite(t.valorReais)
    ? { tipo: textoOuNulo(t.tipo), posicoes: t.posicoes, valor: t.valorReais } : null));
  if (totais.includes(null) || new Set(totais.map(t => t.tipo)).size !== totais.length) return { estado: 'invalido', motivo: 'totais' };
  const cobertura = conferirCobertura(dados.coberturaCriCra);
  if (!cobertura) return { estado: 'invalido', motivo: 'cobertura' };
  const divergente = tem('POSICOES_DIVERGENTES_DO_INFORME');
  const linhas = { posicoes: totais.reduce((s, t) => s + t.posicoes, 0), valor: totais.reduce((s, t) => s + t.valor, 0) };
  // A contagem é inteira e exata: se não fecha com o informe e a API não avisou a divergência, a resposta não é confiável.
  if (!divergente && linhas.posicoes !== informe.posicoes) return { estado: 'invalido', motivo: 'totais-incoerentes' };
  if (cobertura.posicoes > linhas.posicoes) return { estado: 'invalido', motivo: 'cobertura-maior-que-linhas' };
  return { estado: 'com-dados', informe, totais, cobertura, lacunas: faltas, divergente, linhas,
    semPosicoes: tem('INFORME_TRIMESTRAL_SEM_POSICOES') || (informe.posicoes === 0 && linhas.posicoes === 0) };
}

/** Número do trimestre de uma data de fim de trimestre (ano × 4 + trimestre − 1); outra data → null. */
export function trimestreDe(data) {
  if (!dataValida(data)) return null;
  const [ano, mes, dia] = data.split('-').map(Number);
  const ultimoDia = new Date(Date.UTC(ano, mes, 0)).getUTCDate();
  return mes % 3 === 0 && dia === ultimoDia ? ano * 4 + mes / 3 - 1 : null;
}
const dataDoTrimestre = n => {
  const ano = Math.floor(n / 4), mes = (n % 4 + 1) * 3;
  return ano + '-' + String(mes).padStart(2, '0') + '-' + new Date(Date.UTC(ano, mes, 0)).getUTCDate();
};
const LIMITE_TRIMESTRES = 80;

/**
 * Pontos do gráfico "valor total declarado por data de referência", do mais antigo para o mais recente: um por data,
 * com o informe vigente dela. Trimestre do intervalo sem informe entra como { dataReferencia, informe: null }: fica
 * sem barra, nunca interpolado. Data fora de fim de trimestre, ou intervalo longo demais: só as datas que existem,
 * sem lugares vazios. Menos de duas datas com informe: [] (um ponto só não é série).
 */
export function pontosDoHistorico(datas) {
  const lista = [...(datas ?? [])].filter(d => d?.vigente).sort((a, b) => a.dataReferencia.localeCompare(b.dataReferencia));
  if (lista.length < 2) return [];
  const pontos = lista.map(d => ({ dataReferencia: d.dataReferencia, informe: d.vigente, versoes: d.versoes }));
  const trimestres = lista.map(d => trimestreDe(d.dataReferencia));
  if (trimestres.includes(null) || trimestres.at(-1) - trimestres[0] >= LIMITE_TRIMESTRES) return pontos;
  const porTrimestre = new Map(trimestres.map((t, i) => [t, pontos[i]]));
  const saida = [];
  for (let t = trimestres[0]; t <= trimestres.at(-1); t++) saida.push(porTrimestre.get(t) ?? { dataReferencia: dataDoTrimestre(t), informe: null });
  return saida;
}
