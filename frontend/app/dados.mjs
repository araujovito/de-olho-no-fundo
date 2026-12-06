export const fontes = {
  outubro: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1379676',
  setembro: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1349782',
  cda: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1348746',
  csv: 'https://dados.cvm.gov.br/dataset/fi-doc-cda',
};
export const amostra = [
  { competencia: '2026-10-01', patrimonioLiquido: 1637532924.20, valorPatrimonialCota: 10.23, numeroCotistas: 112101, fonteUrl: fontes.outubro },
  { competencia: '2026-09-01', patrimonioLiquido: 1645126021.12, valorPatrimonialCota: 10.28, numeroCotistas: 111826, fonteUrl: fontes.setembro },
];
export const plCarteira = 1645126021.13;
export const posicoes = [
  { id: 'true-1', nome: 'True Securitizadora', tipo: 'CRA', valor: 62281137.58, papel: 'Emissor informado', devedor: 'Não confirmado nesta ficha', vencimento: '2029-10-18' },
  { id: 'vert-1', nome: 'VERT Securitizadora', tipo: 'CRA', valor: 2040039.69, papel: 'Emissor informado', devedor: 'Não confirmado nesta ficha', vencimento: '2027-12-28' },
  { id: 'vert-2', nome: 'VERT Securitizadora', tipo: 'CRA', valor: 1883901.26, papel: 'Emissor informado', devedor: 'Não confirmado nesta ficha', vencimento: '2027-12-28' },
];
export const ptInt = new Intl.NumberFormat('pt-BR');
export const brl = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
export const percentual = new Intl.NumberFormat('pt-BR', { style: 'percent', minimumFractionDigits: 2, maximumFractionDigits: 2 });
export function mes(data) {
  const [y, m] = data.split('-');
  return m + '/' + y;
}
export function dia(data) { return data ? data.split('-').reverse().join('/') : 'Não informado'; }
export function selecionar(itens, busca, ordem) {
  const normalizar = v => v.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();
  const q = normalizar(busca.trim());
  // emissor e tipo; o campo devedor é sempre o aviso "Não confirmado nesta ficha" e casaria com qualquer "nao"
  return itens.filter(p => normalizar([p.nome, p.tipo].join(' ')).includes(q))
    .sort((a, b) => ordem === 'menor' ? a.valor - b.valor : b.valor - a.valor);
}
export function validos(informes) {
  return Array.isArray(informes) && informes.every(x => x && /^\d{4}-(0[1-9]|1[0-2])-01$/.test(x.competencia)
    && [x.patrimonioLiquido, x.valorPatrimonialCota, x.numeroCotistas].every(Number.isFinite)
    && typeof x.fonteUrl === 'string'
    && /^https:\/\/(dados\.cvm\.gov\.br|fnet\.bmfbovespa\.com\.br)\//.test(x.fonteUrl));
}

export function carteiraValida(dados) {
  return dados && typeof dados.competencia === 'string'
    && /^\d{4}-(0[1-9]|1[0-2])-01$/.test(dados.competencia)
    && Number.isSafeInteger(dados.documentoId) && dados.documentoId > 0
    && dados.fonteUrl === 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=' + dados.documentoId
    && Number.isSafeInteger(dados.versao) && dados.versao > 0
    && typeof dados.temRestricoes === 'boolean'
    && Number.isFinite(dados.patrimonioLiquido) && dados.patrimonioLiquido > 0
    && Array.isArray(dados.posicoes) && dados.posicoes.every(p => p && Number.isSafeInteger(p.ordem)
      && p.ordem > 0 && typeof p.caminhoXml === 'string' && p.caminhoXml.length > 0
      && (p.emissorNome === null || typeof p.emissorNome === 'string')
      && (p.emissorCnpj === null || (typeof p.emissorCnpj === 'string' && /^[0-9]{14}$/.test(p.emissorCnpj)))
      && (p.vencimento === null || (typeof p.vencimento === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(p.vencimento)))
      && (p.tipo == null || (typeof p.tipo === 'string' && p.tipo.length > 0))
      && Number.isFinite(p.valor) && p.estadoDevedor === 'NAO_CONFIRMADO')
    && new Set(dados.posicoes.map(p => p.ordem)).size === dados.posicoes.length;
}

/**
 * Tipo do título como a API devolve ({codigo, nome} pela Tabela C da CVM): o nome; sem nome, o próprio código; sem
 * código no documento, null. Nunca um tipo deduzido.
 */
export function tipoDoAtivo(tipoAtivo) {
  if (!tipoAtivo || !Number.isSafeInteger(tipoAtivo.codigo)) return null;
  return typeof tipoAtivo.nome === 'string' && tipoAtivo.nome ? tipoAtivo.nome : `código ${tipoAtivo.codigo}`;
}

export function adaptarCarteira(resposta) {
  const resumo = resposta?.resumo;
  const doc = resumo?.documento;
  if (doc?.status !== 'AC' || !/^\d{4}-(0[1-9]|1[0-2])$/.test(doc.competencia)
      || typeof doc.arquivoSha256 !== 'string' || !/^[a-f0-9]{64}$/.test(doc.arquivoSha256)
      || !Array.isArray(resposta.posicoes)
      || resposta.posicoes.some(p => !p || p.diasConfidencialidade !== 0)) return null;
  const dados = {
    competencia: doc.competencia + '-01', documentoId: doc.id,
    versao: doc.versao, fonteUrl: doc.fonteUrl, patrimonioLiquido: resumo.patrimonioLiquido,
    temRestricoes: resumo.temRestricoes,
    posicoes: resposta.posicoes.filter(p => p.bloco === 'TIT_AGRO_CRED_PRIV' && p.natureza === 'ATIVO').map(p => ({
      ordem: p.ordem, caminhoXml: p.caminhoXml, vencimento: p.vencimento, valor: p.valor,
      emissorNome: p.emissor?.nome ?? null, emissorCnpj: p.emissor?.cnpj ?? null,
      tipo: tipoDoAtivo(p.tipoAtivo),
      estadoDevedor: 'NAO_CONFIRMADO',
    })),
  };
  return carteiraValida(dados) ? dados : null;
}
