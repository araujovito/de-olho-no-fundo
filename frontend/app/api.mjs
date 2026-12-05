// Consulta à API Spring feita pelo servidor Next. Sem FUNDO_API_URL não há dado de devedor: nada é estimado.
export async function consultar(caminho, { tempo = 4000 } = {}) {
  const base = process.env.FUNDO_API_URL;
  if (!base) return { modo: 'sem-api' };
  try {
    const resposta = await fetch(new URL(caminho, base), { cache: 'no-store', signal: AbortSignal.timeout(tempo) });
    if (resposta.status === 404) return { modo: 'ausente' };
    if (!resposta.ok) throw new Error('Falha de consulta');
    return { modo: 'api', dados: await resposta.json() };
  } catch {
    return { modo: 'erro' };
  }
}
