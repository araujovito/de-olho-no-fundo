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
export function dia(data) { return data.split('-').reverse().join('/'); }
export function selecionar(itens, busca, ordem) {
  const normalizar = v => v.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();
  const q = normalizar(busca.trim());
  return itens.filter(p => normalizar([p.nome, p.tipo, p.devedor].join(' ')).includes(q))
    .sort((a, b) => ordem === 'menor' ? a.valor - b.valor : b.valor - a.valor);
}
export function validos(informes) {
  return Array.isArray(informes) && informes.every(x => x && /^\d{4}-(0[1-9]|1[0-2])-01$/.test(x.competencia)
    && [x.patrimonioLiquido, x.valorPatrimonialCota, x.numeroCotistas].every(Number.isFinite)
    && typeof x.fonteUrl === 'string'
    && /^https:\/\/(dados\.cvm\.gov\.br|fnet\.bmfbovespa\.com\.br)\//.test(x.fonteUrl));
}
