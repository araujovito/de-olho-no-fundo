// Exclusivo para testes de interface: respostas FICTÍCIAS, com valores inventados. Não é fonte de investimento, não é
// usado pelas páginas nem pelo build de produção. Só o FORMATO é o real: o dos endpoints
//   GET /api/v1/fundos/papel/{ticker}/carteira/competencias
//   GET /api/v1/fundos/papel/{ticker}/carteira?dataReferencia=AAAA-MM-DD[&versao=N][&tipo=...][&pagina=0&tamanho=50]
// (docs/api-carteira-historica-fiis-papel.md; records em backend/.../HistoricoCarteiraFiiPapel.java). Totais por tipo,
// cobertura de código e lacunas são derivados das linhas pela mesma regra do backend, para a amostra não se contradizer.
//
// A data mais recente de cada fundo é a carteira que amostras-fiis-papel.mjs já serve na ficha (30/09/2026, mesmas
// linhas e mesmos totais). O que cada fundo exercita:
// - KNCR11: quatro datas, uma com duas versões (30/06/2026, retificada) e um trimestre sem informe (31/12/2025);
// - MXRF11: duas datas, com CRI/CRA sem código (todas as linhas em 30/09; parte delas em 30/06);
// - KNSC11: nenhum informe trimestral (SEM_INFORMES_TRIMESTRAIS), coerente com a ficha dele;
// - HCTR11: 30/06/2026 é um informe importado sem posições (INFORME_TRIMESTRAL_SEM_POSICOES);
// - IRIM11: em 30/06/2026 as linhas divergem do informe e uma está sem registro de origem
//   (POSICOES_DIVERGENTES_DO_INFORME e POSICOES_SEM_REGISTRO_CSV);
// - os demais do cadastro: só a data da ficha;
// - fundo fora do cadastro (FICT11): 404, como o backend responde para ticker fora do catálogo dele.
import { FUNDOS_PAPEL } from '../app/fundos-papel.mjs';
import { amostraFiisPapel } from './amostras-fiis-papel.mjs';

const sha = letra => letra.repeat(64);
const URL_2026 = 'https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip';
const URL_2025 = 'https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2025.zip';
const TIPOS_CREDITO = ['CRI', 'CRA', 'CRI/CRA'];

const ficha = ticker => amostraFiisPapel('/api/fundos/papel/' + ticker);
/** Linhas de uma data anterior: as da ficha, por um fator, só as `quantas` primeiras; `comCodigo` dá código às de crédito. */
function linhasAnteriores(ticker, fator, quantas, comCodigo = null) {
  return ficha(ticker).ativos.slice(0, quantas).map((a, i) => ({ ...a, valor: Math.round(a.valor * fator), quantidade: Math.round(a.valor * fator) / 1000,
    codigoTitulo: comCodigo && TIPOS_CREDITO.includes(a.tipo) && comCodigo.includes(i) ? '25L' + String(2000000 + i * 4801).slice(0, 7) : a.codigoTitulo }));
}
const informe = (dataReferencia, versao, dataEntrega, linhas, ajuste = {}) => {
  const base = { dataReferencia, versao, dataEntrega, nomeInformado: 'Amostra fictícia', posicoes: linhas.length,
    valorTotal: linhas.reduce((s, a) => s + a.valor, 0), fonteUrl: dataReferencia.startsWith('2025') ? URL_2025 : URL_2026,
    arquivosCsv: 'amostra-ficticia-geral.csv;amostra-ficticia-ativo.csv', arquivoSha256: sha('a'), coletadoEm: '2026-12-28T17:58:00Z',
    conteudoSha256: sha(String(versao)) };
  return { informe: { ...base, ...ajuste }, linhas };
};
/** O informe da ficha (30/09/2026), com os dois campos do contrato que a amostra da ficha não traz. */
function daFicha(ticker) {
  const f = ficha(ticker);
  return f.trimestral ? [{ informe: { nomeInformado: 'Amostra fictícia', conteudoSha256: sha('1'), ...f.trimestral }, linhas: f.ativos }] : [];
}

const ANTERIORES = {
  KNCR11: () => {
    const retificada = linhasAnteriores('KNCR11', 0.96, 11);
    // a primeira entrega de 30/06 tinha uma linha a menos e um valor diferente: é o que a retificação corrigiu
    const original = retificada.slice(0, 10).map((a, i) => (i === 1 ? { ...a, valor: a.valor - 18e6, quantidade: (a.valor - 18e6) / 1000 } : a));
    return [informe('2026-06-30', 2, '2026-08-20', retificada), informe('2026-06-30', 1, '2026-08-14', original),
      informe('2026-03-31', 1, '2026-05-15', linhasAnteriores('KNCR11', 0.91, 10)),
      informe('2025-09-30', 1, '2025-11-14', linhasAnteriores('KNCR11', 0.84, 9))];
  },
  MXRF11: () => [informe('2026-06-30', 1, '2026-08-14', linhasAnteriores('MXRF11', 0.95, 8, [0, 4]))],
  HCTR11: () => [informe('2026-06-30', 1, '2026-08-14', [])],
  IRIM11: () => {
    const linhas = linhasAnteriores('IRIM11', 0.9, 7).map((a, i) => (i === 3 ? { ...a, registroCsv: null } : a));
    return [informe('2026-06-30', 1, '2026-08-14', linhas, { posicoes: linhas.length + 1, valorTotal: linhas.reduce((s, a) => s + a.valor, 0) + 1500000 })];
  },
};
const versoesDe = ticker => [...daFicha(ticker), ...(ANTERIORES[ticker]?.() ?? [])]
  .sort((a, b) => b.informe.dataReferencia.localeCompare(a.informe.dataReferencia) || b.informe.versao - a.informe.versao);

const pagina = (itens, numero, tamanho) => {
  const corte = itens.slice(numero * tamanho, (numero + 1) * tamanho);
  return { pagina: numero, tamanho, totalItens: itens.length, temProxima: numero * tamanho + corte.length < itens.length, itens: corte };
};

function competencias(fundo, numero, tamanho) {
  const informes = versoesDe(fundo.ticker).map(v => v.informe);
  return { ticker: fundo.ticker, cnpjClasse: fundo.cnpjClasse, informes: pagina(informes, numero, tamanho),
    lacunas: informes.length ? [] : ['SEM_INFORMES_TRIMESTRAIS'] };
}

function carteira(fundo, data, versao, tipo, numero, tamanho) {
  const comum = { ticker: fundo.ticker, cnpjClasse: fundo.cnpjClasse, dataReferenciaSolicitada: data, versaoSolicitada: versao, tipoSolicitado: tipo, moeda: 'BRL' };
  const achado = versoesDe(fundo.ticker).find(v => v.informe.dataReferencia === data && (versao === null || v.informe.versao === versao));
  if (!achado) return { ...comum, informe: null, totaisPorTipo: [], coberturaCriCra: null, ativos: pagina([], numero, tamanho),
    lacunas: ['SEM_INFORME_TRIMESTRAL_NO_RECORTE'] };
  const { informe: i, linhas } = achado;
  // mesma regra de HistoricoCarteiraFiiPapel: grupos por tipo em ordem de bytes, cobertura só das linhas de crédito
  const tipos = [...new Set(linhas.map(a => a.tipo))].sort((a, b) => (a < b ? -1 : a > b ? 1 : 0));
  const totaisPorTipo = tipos.map(t => ({ tipo: t, posicoes: linhas.filter(a => a.tipo === t).length,
    valorReais: linhas.filter(a => a.tipo === t).reduce((s, a) => s + a.valor, 0) }));
  const credito = linhas.filter(a => TIPOS_CREDITO.includes(a.tipo.toUpperCase()));
  const comCodigo = credito.filter(a => a.codigoTitulo !== null);
  const soma = lista => lista.reduce((s, a) => s + a.valor, 0);
  const coberturaCriCra = { posicoes: credito.length, posicoesComCodigo: comCodigo.length, posicoesSemCodigo: credito.length - comCodigo.length,
    valorReais: soma(credito), valorComCodigoReais: soma(comCodigo), valorSemCodigoReais: soma(credito) - soma(comCodigo) };
  const lacunas = [];
  if (i.posicoes === 0) lacunas.push('INFORME_TRIMESTRAL_SEM_POSICOES');
  if (i.posicoes !== linhas.length || i.valorTotal !== soma(linhas)) lacunas.push('POSICOES_DIVERGENTES_DO_INFORME');
  if (coberturaCriCra.posicoesSemCodigo > 0) lacunas.push('CRI_CRA_SEM_CODIGO_IDENTIFICADO');
  if (linhas.some(a => a.registroCsv === null)) lacunas.push('POSICOES_SEM_REGISTRO_CSV');
  return { ...comum, informe: i, totaisPorTipo, coberturaCriCra, ativos: pagina(tipo === null ? linhas : linhas.filter(a => a.tipo === tipo), numero, tamanho), lacunas };
}

/**
 * Resposta para um caminho COM a consulta ("/api/v1/.../carteira?dataReferencia=2026-06-30"). undefined: não é rota
 * destas; null: 404 do contrato (ticker fora do cadastro) ou pedido que o backend recusaria com 400.
 */
export function amostraHistoricoPapel(caminhoComConsulta) {
  const u = new URL(caminhoComConsulta ?? '', 'http://amostra');
  const m = /^\/api\/v1\/fundos\/papel\/([A-Za-z0-9]{6})\/carteira(\/competencias)?$/.exec(u.pathname);
  if (!m) return undefined;
  const fundo = FUNDOS_PAPEL.find(f => f.ticker === m[1].toUpperCase());
  const q = u.searchParams, numero = Number(q.get('pagina') ?? 0), tamanho = Number(q.get('tamanho') ?? 50);
  if (!fundo || !Number.isInteger(numero) || numero < 0 || !Number.isInteger(tamanho) || tamanho < 1 || tamanho > 200) return null;
  if (m[2]) return competencias(fundo, numero, tamanho);
  const data = q.get('dataReferencia'), versao = q.has('versao') ? Number(q.get('versao')) : null;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(data ?? '') || (versao !== null && !(Number.isInteger(versao) && versao > 0))) return null;
  return carteira(fundo, data, versao, q.get('tipo'), numero, tamanho);
}
