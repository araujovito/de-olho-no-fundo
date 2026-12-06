export const cnpjCompanhia = c => typeof c === 'string' && /^\d{14}$/.test(c);

export function dataDfp(data) {
  const dataIso = typeof data === 'string' && /^(\d{4})-(\d{2})-(\d{2})$/.exec(data);
  return dataIso ? `${dataIso[3]}/${dataIso[2]}/${dataIso[1]}` : '–';
}

export function urlCvm(url) {
  try {
    const u = new URL(url);
    if (!['https:', 'http:'].includes(u.protocol) || u.username || u.password || u.port
        || !['www.rad.cvm.gov.br', 'rad.cvm.gov.br', 'dados.cvm.gov.br'].includes(u.hostname)) return null;
    u.protocol = 'https:';
    return u.toString();
  } catch {
    return null;
  }
}

const termo = s => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim();
export function buscarCompanhias(lista, busca) {
  const q = termo(busca);
  const digitos = q.replace(/[./\-\s]/g, '');
  return lista.filter(({ companhia: c }) => cnpjCompanhia(c?.cnpj) && typeof c.denominacaoSocial === 'string'
    && (!q || termo(c.denominacaoSocial).includes(q) || (/^\d+$/.test(digitos) && c.cnpj.includes(digitos))));
}

/** As datas da referência e da entrega não substituem uma à outra; a versão é comparada só no mesmo exercício. */
export function resumoDfp({ ultimaEntregaIndexada: entrega, exercicios = [] }) {
  const numeros = [...exercicios].sort((a, b) => b.dataReferencia.localeCompare(a.dataReferencia) || b.versao - a.versao)[0] ?? null;
  const pendente = !!entrega && (!numeros || entrega.dataReferencia > numeros.dataReferencia
    || (entrega.dataReferencia === numeros.dataReferencia && entrega.versao > numeros.versao));
  return { entrega: entrega ?? null, numeros, pendente };
}
