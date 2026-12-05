const dataPt = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'America/Sao_Paulo' });

/** A coleta mais recente entre as datas recebidas (ISO), em dd/mm/aaaa; nenhuma válida → null. */
export function ultimaColeta(...datas) {
  const validas = datas.flat().filter(d => typeof d === 'string' && !Number.isNaN(Date.parse(d)));
  if (!validas.length) return null;
  return dataPt.format(new Date(Math.max(...validas.map(d => Date.parse(d)))));
}
