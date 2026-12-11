const DATA = /^\d{4}-\d{2}-\d{2}$/;
/** AAAA-MM-DD que existe no calendário, ou null. */
export function dataValida(texto) {
  if (typeof texto !== 'string' || !DATA.test(texto)) return null;
  const d = new Date(texto + 'T00:00:00Z');
  return Number.isNaN(d.getTime()) || d.toISOString().slice(0, 10) !== texto ? null : texto;
}

export const dataBR = iso => (typeof iso === 'string' && DATA.test(iso.slice(0, 10))
  ? iso.slice(0, 10).split('-').reverse().join('/') : null);

